import json
import os
import time
import uuid
from dataclasses import asdict, dataclass, field
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple

from core.system_tools import PROJECT_ROOT

DEFAULT_LEDGER_PATH = Path(PROJECT_ROOT) / "agents_dev" / ".telemetry" / "runs.jsonl"

# Approximate USD per 1M tokens: (input, output, cached_input)
MODEL_PRICING_PER_1M: Dict[str, Tuple[float, float, float]] = {
    "gemini-2.5-flash": (0.15, 0.60, 0.0375),
    "gemini-2.5-pro": (1.25, 10.00, 0.3125),
    "gemini-3.1-flash-lite": (0.10, 0.40, 0.025),
    "claude-3-5-sonnet": (3.00, 15.00, 0.30),
    "claude-3-7-sonnet": (3.00, 15.00, 0.30),
    "claude-3-5-haiku": (0.80, 4.00, 0.08),
}
DEFAULT_PRICING = (0.50, 2.00, 0.125)


def estimate_cost_usd(
    model: str,
    input_tokens: int,
    output_tokens: int,
    cached_tokens: int = 0,
) -> float:
    """Estimates run cost in USD from token counts and model pricing tier."""
    lower_model = (model or "").lower()
    in_price, out_price, cache_price = DEFAULT_PRICING
    for key, pricing in MODEL_PRICING_PER_1M.items():
        if key in lower_model:
            in_price, out_price, cache_price = pricing
            break

    billable_uncached = max(0, input_tokens - cached_tokens)
    cost = (
        (billable_uncached / 1_000_000) * in_price
        + (cached_tokens / 1_000_000) * cache_price
        + (output_tokens / 1_000_000) * out_price
    )
    return round(cost, 6)


@dataclass
class RunRecord:
    """Structured FinOps and execution telemetry for a single agentic run."""

    goal: str
    spec_file: Optional[str] = None
    model: str = ""
    run_id: str = field(default_factory=lambda: uuid.uuid4().hex[:12])
    timestamp: str = field(default_factory=lambda: datetime.now(timezone.utc).isoformat())
    iterations: int = 0
    tool_calls: int = 0
    input_tokens: int = 0
    output_tokens: int = 0
    cached_tokens: int = 0
    blind_review_passed: Optional[bool] = None
    outcome: str = "unknown"
    duration_sec: float = 0.0

    def record_response(self, response: Any) -> None:
        """Accumulates token and model metadata from an LLMResponse (or mock)."""
        in_tok = int(getattr(response, "input_tokens", 0) or 0)
        out_tok = int(getattr(response, "output_tokens", 0) or 0)
        cache_tok = int(getattr(response, "cached_tokens", 0) or 0)
        resp_model = getattr(response, "model", "") or ""
        if resp_model and not self.model:
            self.model = resp_model
        self.input_tokens += in_tok
        self.output_tokens += out_tok
        self.cached_tokens += cache_tok

    @property
    def cache_hit_rate(self) -> float:
        if self.input_tokens <= 0:
            return 0.0
        return round((self.cached_tokens / self.input_tokens) * 100.0, 1)

    @property
    def estimated_cost_usd(self) -> float:
        return estimate_cost_usd(
            model=self.model,
            input_tokens=self.input_tokens,
            output_tokens=self.output_tokens,
            cached_tokens=self.cached_tokens,
        )

    def to_dict(self) -> Dict[str, Any]:
        data = asdict(self)
        data["cache_hit_rate"] = self.cache_hit_rate
        data["estimated_cost_usd"] = self.estimated_cost_usd
        return data

    def format_summary_line(self) -> str:
        return (
            f"📊 FinOps [{self.outcome}] | iters={self.iterations} | tools={self.tool_calls} | "
            f"tokens={self.input_tokens}in/{self.output_tokens}out (cache {self.cache_hit_rate}%) | "
            f"~${self.estimated_cost_usd:.4f} | {self.duration_sec:.1f}s"
        )


class RunLedger:
    """Append-only JSONL ledger for AI Factory FinOps and observability."""

    def __init__(self, ledger_path: Optional[Path] = None):
        self.ledger_path = Path(ledger_path) if ledger_path else DEFAULT_LEDGER_PATH

    def append(self, record: RunRecord) -> None:
        self.ledger_path.parent.mkdir(parents=True, exist_ok=True)
        with open(self.ledger_path, "a", encoding="utf-8") as f:
            f.write(json.dumps(record.to_dict(), ensure_ascii=False) + "\n")

    def read_all(self) -> List[Dict[str, Any]]:
        if not self.ledger_path.exists():
            return []
        records: List[Dict[str, Any]] = []
        with open(self.ledger_path, "r", encoding="utf-8") as f:
            for line in f:
                line = line.strip()
                if line:
                    records.append(json.loads(line))
        return records

    def summarize(self) -> Dict[str, Any]:
        records = self.read_all()
        if not records:
            return {
                "total_runs": 0,
                "approved_runs": 0,
                "total_cost_usd": 0.0,
                "avg_cost_usd": 0.0,
                "total_input_tokens": 0,
                "total_output_tokens": 0,
            }
        total = len(records)
        approved = sum(1 for r in records if r.get("outcome") == "approved")
        total_cost = round(sum(float(r.get("estimated_cost_usd", 0.0)) for r in records), 6)
        return {
            "total_runs": total,
            "approved_runs": approved,
            "approval_rate": round((approved / total) * 100.0, 1),
            "total_cost_usd": total_cost,
            "avg_cost_usd": round(total_cost / total, 6),
            "total_input_tokens": sum(int(r.get("input_tokens", 0)) for r in records),
            "total_output_tokens": sum(int(r.get("output_tokens", 0)) for r in records),
        }
