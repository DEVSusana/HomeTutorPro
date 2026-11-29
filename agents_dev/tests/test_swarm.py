import tempfile
import unittest
from pathlib import Path

from core.swarm import SwarmOrchestrator


class TestSwarmOrchestrator(unittest.TestCase):
    def test_detect_scope_overlaps_catches_shared_file(self):
        with tempfile.TemporaryDirectory() as tmpdir:
            s1 = Path(tmpdir) / "spec_a.md"
            s2 = Path(tmpdir) / "spec_b.md"
            s1.write_text("## 2. Alcance (Scope)\n- **Modificar:**\n  - `app/src/NavRoutes.kt`\n", encoding="utf-8")
            s2.write_text("## 2. Alcance (Scope)\n- **Modificar:**\n  - `app/src/NavRoutes.kt`\n", encoding="utf-8")

            swarm = SwarmOrchestrator(max_workers=2)
            overlaps = swarm.detect_scope_overlaps([str(s1), str(s2)])
            self.assertEqual(len(overlaps), 1)
            with self.assertRaises(ValueError):
                swarm.run([str(s1), str(s2)])

    def test_detect_scope_overlaps_allows_disjoint_specs(self):
        with tempfile.TemporaryDirectory() as tmpdir:
            s1 = Path(tmpdir) / "spec_a.md"
            s2 = Path(tmpdir) / "spec_b.md"
            s1.write_text("## 2. Alcance (Scope)\n- **Modificar:**\n  - `app/src/ScreenA.kt`\n", encoding="utf-8")
            s2.write_text("## 2. Alcance (Scope)\n- **Modificar:**\n  - `app/src/ScreenB.kt`\n", encoding="utf-8")

            swarm = SwarmOrchestrator(max_workers=2)
            overlaps = swarm.detect_scope_overlaps([str(s1), str(s2)])
            self.assertEqual(overlaps, [])


if __name__ == "__main__":
    unittest.main()
