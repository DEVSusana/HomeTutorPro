import tempfile
import unittest
from pathlib import Path

from core.telemetry import RunLedger, RunRecord, estimate_cost_usd
from providers.base import LLMResponse


class TestTelemetry(unittest.TestCase):
    def test_estimate_cost_accounts_for_cached_tokens(self):
        uncached_cost = estimate_cost_usd("gemini-2.5-flash", input_tokens=1_000_000, output_tokens=0, cached_tokens=0)
        cached_cost = estimate_cost_usd("gemini-2.5-flash", input_tokens=1_000_000, output_tokens=0, cached_tokens=800_000)
        self.assertLess(cached_cost, uncached_cost)

    def test_run_record_accumulates_usage_and_ledger_summarizes(self):
        with tempfile.TemporaryDirectory() as tmpdir:
            ledger = RunLedger(ledger_path=Path(tmpdir) / "runs.jsonl")

            r1 = RunRecord(goal="Implement feature A", spec_file="specs/a.md", model="gemini-3.1-flash-lite")
            r1.record_response(LLMResponse(input_tokens=1000, output_tokens=200, cached_tokens=600, model="gemini-3.1-flash-lite"))
            r1.iterations = 2
            r1.outcome = "approved"
            ledger.append(r1)

            r2 = RunRecord(goal="Implement feature B", spec_file="specs/b.md", model="gemini-3.1-flash-lite")
            r2.record_response(LLMResponse(input_tokens=500, output_tokens=100, cached_tokens=0))
            r2.iterations = 1
            r2.outcome = "rejected"
            ledger.append(r2)

            summary = ledger.summarize()
            self.assertEqual(summary["total_runs"], 2)
            self.assertEqual(summary["approved_runs"], 1)
            self.assertEqual(summary["approval_rate"], 50.0)
            self.assertEqual(summary["total_input_tokens"], 1500)
            self.assertEqual(summary["total_output_tokens"], 300)
            self.assertEqual(r1.cache_hit_rate, 60.0)


if __name__ == "__main__":
    unittest.main()
