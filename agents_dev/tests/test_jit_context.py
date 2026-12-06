import os
import unittest
from unittest.mock import MagicMock

from core.engine import AgenticEngine


class TestJitContextRouting(unittest.TestCase):
    def setUp(self):
        self.engine = AgenticEngine(provider=MagicMock(), max_review_rounds=0)

    def test_domain_spec_loads_only_domain_and_business_rules(self):
        spec = "## 2. Alcance\n- Modificar: `app/src/main/java/com/devsusana/hometutorpro/domain/usecases/SaveStudentUseCase.kt`"
        selected = self.engine._select_jit_rule_files(spec)
        self.assertIn("BUSINESS_RULES.md", selected)
        self.assertIn(os.path.join(".agents", "rules", "domain.md"), selected)
        self.assertNotIn(os.path.join(".agents", "rules", "presentation.md"), selected)
        self.assertNotIn(os.path.join(".agents", "rules", "data.md"), selected)

    def test_presentation_spec_loads_only_presentation_rules(self):
        spec = "## 2. Alcance\n- Modificar: `app/src/main/java/com/devsusana/hometutorpro/presentation/ui/screens/home/HomeScreen.kt`"
        selected = self.engine._select_jit_rule_files(spec)
        self.assertIn(os.path.join(".agents", "rules", "presentation.md"), selected)
        self.assertNotIn(os.path.join(".agents", "rules", "domain.md"), selected)
        self.assertNotIn("BUSINESS_RULES.md", selected)

    def test_no_spec_falls_back_to_all_rules(self):
        selected = self.engine._select_jit_rule_files(None)
        self.assertEqual(len(selected), 5)

    def test_system_prompt_keeps_cacheable_prefix_identical(self):
        domain_spec = "## 2. Alcance\n- `domain/usecases/FooUseCase.kt`"
        ui_spec = "## 2. Alcance\n- `presentation/ui/screens/FooScreen.kt`"
        prompt_domain = self.engine._build_system_prompt(domain_spec)
        prompt_ui = self.engine._build_system_prompt(ui_spec)

        marker = "### STRICT AGENTIC OPERATING PROTOCOL:"
        self.assertIn(marker, prompt_domain)
        self.assertIn(marker, prompt_ui)
        prefix_end = "Output your comprehensive final evaluation report in plain text to the user explaining what was audited, the findings, and the verified status."
        self.assertEqual(
            prompt_domain.split(prefix_end)[0],
            prompt_ui.split(prefix_end)[0],
        )


if __name__ == "__main__":
    unittest.main()
