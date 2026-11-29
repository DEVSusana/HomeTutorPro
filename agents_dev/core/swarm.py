import re
import subprocess
import sys
from concurrent.futures import ThreadPoolExecutor, as_completed
from dataclasses import dataclass
from pathlib import Path
from typing import Dict, List, Optional

from core.blind_reviewer import BlindReviewer
from core.system_tools import PROJECT_ROOT


@dataclass
class SwarmWorkerResult:
    """Outcome of a single swarm worker executing a spec in an isolated worktree."""

    spec_file: str
    slug: str
    passed: bool
    message: str


class SwarmOrchestrator:
    """
    Parallel Swarm Coordinator:
    1. Validates that all target specs have disjoint ## 2. Alcance (Scope) paths.
    2. Creates one sibling git worktree per spec via scripts/worktree.py.
    3. Runs each worker in its own isolated subprocess/worktree up to max_workers concurrently.
    """

    def __init__(self, max_workers: int = 2, max_iterations: int = 25, max_subagents: int = 2):
        self.max_workers = max(1, max_workers)
        self.max_iterations = max_iterations
        self.max_subagents = max(0, max_subagents)

    def _derive_slug(self, spec_path: Path) -> str:
        return re.sub(r"[^a-z0-9]+", "-", spec_path.stem.lower()).strip("-")[:32] or "feature"

    def detect_scope_overlaps(self, spec_files: List[str]) -> List[str]:
        """Returns human-readable overlap warnings if any two specs share Scope path prefixes."""
        helper = BlindReviewer(provider=None)  # Only uses pure-Python _extract_allowed_scope_paths
        scopes: Dict[str, List[str]] = {}
        for spec in spec_files:
            p = Path(spec) if Path(spec).is_absolute() else Path(PROJECT_ROOT) / spec
            if not p.exists():
                continue
            scopes[spec] = helper._extract_allowed_scope_paths(p.read_text(encoding="utf-8"))

        overlaps: List[str] = []
        spec_list = list(scopes.keys())
        for i in range(len(spec_list)):
            for j in range(i + 1, len(spec_list)):
                s1, s2 = spec_list[i], spec_list[j]
                for p1 in scopes[s1]:
                    for p2 in scopes[s2]:
                        if p1 == p2 or p1.startswith(p2) or p2.startswith(p1):
                            overlaps.append(f"{s1} ({p1}) <-> {s2} ({p2})")
        return overlaps

    def _run_worker(self, spec_file: str, provider_name: Optional[str], model: Optional[str]) -> SwarmWorkerResult:
        spec_path = Path(spec_file) if Path(spec_file).is_absolute() else Path(PROJECT_ROOT) / spec_file
        if not spec_path.exists():
            return SwarmWorkerResult(spec_file, "", False, f"Spec not found: {spec_file}")

        slug = self._derive_slug(spec_path)
        wt_path = Path(PROJECT_ROOT).parent / f"{Path(PROJECT_ROOT).name}-wt-{slug}"
        worktree_script = Path(PROJECT_ROOT) / "scripts" / "worktree.py"

        if not wt_path.exists():
            wt_proc = subprocess.run(
                [sys.executable, str(worktree_script), "create", slug],
                cwd=PROJECT_ROOT,
                capture_output=True,
                text=True,
            )
            if wt_proc.returncode != 0:
                return SwarmWorkerResult(spec_file, slug, False, f"Worktree creation failed: {wt_proc.stderr.strip()}")

        cmd = [sys.executable, "-m", "agents_dev"]
        if provider_name:
            cmd.extend(["--provider", provider_name])
        if model:
            cmd.extend(["--model", model])
        cmd.extend(
            [
                "run",
                "--spec",
                str(spec_path.resolve()),
                "--iterations",
                str(self.max_iterations),
                "--max-subagents",
                str(self.max_subagents),
            ]
        )

        proc = subprocess.run(cmd, cwd=wt_path, capture_output=True, text=True)
        passed = proc.returncode == 0
        summary = f"worktree={wt_path.name}, exit={proc.returncode}"
        return SwarmWorkerResult(spec_file, slug, passed, summary)

    def run(
        self,
        spec_files: List[str],
        provider_name: Optional[str] = None,
        model: Optional[str] = None,
    ) -> List[SwarmWorkerResult]:
        """Validates disjoint scopes and executes specs concurrently up to max_workers."""
        overlaps = self.detect_scope_overlaps(spec_files)
        if overlaps:
            details = "\n".join(f"  - {o}" for o in overlaps)
            raise ValueError(f"Scope overlap detected; cannot run safely in parallel:\n{details}")

        results: List[SwarmWorkerResult] = []
        with ThreadPoolExecutor(max_workers=self.max_workers) as pool:
            futures = {
                pool.submit(self._run_worker, spec, provider_name, model): spec
                for spec in spec_files
            }
            for fut in as_completed(futures):
                results.append(fut.result())

        return results
