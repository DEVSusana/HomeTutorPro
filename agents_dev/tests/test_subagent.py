import unittest
from types import SimpleNamespace
from unittest.mock import MagicMock

from core.engine import AgenticEngine
from core.subagent import READ_ONLY_SKILL_NAMES, READ_ONLY_TOOL_NAMES, SubagentRunner


class TestSubagentRunner(unittest.TestCase):
    def test_subagent_exposes_only_read_only_tools_by_default_and_audit_skills_when_enabled(self):
        explorer = SubagentRunner(provider=MagicMock())
        self.assertEqual({t["name"] for t in explorer.tools}, READ_ONLY_TOOL_NAMES)

        auditor = SubagentRunner(provider=MagicMock(), allow_audit_skills=True)
        auditor_tools = {t["name"] for t in auditor.tools}
        self.assertEqual(auditor_tools, READ_ONLY_TOOL_NAMES | READ_ONLY_SKILL_NAMES)
        self.assertNotIn("scaffold_test", auditor_tools)
        self.assertNotIn("patch_file", auditor_tools)

    def test_subagent_blocks_write_tool_if_model_requests_it(self):
        mock_provider = MagicMock()
        mock_provider.chat.side_effect = [
            SimpleNamespace(
                has_tool_calls=True,
                content="",
                tool_calls=[SimpleNamespace(id="1", name="patch_file", args={})],
                raw=None,
            ),
            SimpleNamespace(
                has_tool_calls=False,
                content="Summary: read-only check done.",
                tool_calls=[],
                raw=None,
            ),
        ]

        runner = SubagentRunner(provider=mock_provider, max_iterations=3)
        result = runner.run(role="Explorer", task="Inspect files")
        self.assertEqual(result, "Summary: read-only check done.")

    def test_engine_enforces_max_subagents_limit(self):
        mock_provider = MagicMock()
        mock_provider.chat.return_value = SimpleNamespace(
            has_tool_calls=False,
            content="Explorer findings",
            tool_calls=[],
            raw=None,
        )
        engine = AgenticEngine(provider=mock_provider, max_subagents=1)

        first = engine._dispatch_tool("delegate_subagent", {"role": "Explorer", "task": "Find A"})
        second = engine._dispatch_tool("delegate_subagent", {"role": "Explorer", "task": "Find B"})

        self.assertEqual(first, "Explorer findings")
        self.assertIn("Subagent limit reached (1/1)", second)


if __name__ == "__main__":
    unittest.main()
