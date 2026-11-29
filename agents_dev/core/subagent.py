from typing import Any, Dict, List

from core.skill_tools import SKILL_TOOLS, execute_skill_tool
from core.system_tools import SYSTEM_TOOLS, execute_system_tool
from providers.base import BaseLLMProvider

READ_ONLY_TOOL_NAMES = {"read_file", "list_files"}
READ_ONLY_SKILL_NAMES = {
    "check_hilt_bindings",
    "audit_architecture",
    "audit_security",
    "audit_refactoring",
    "design_tests",
    "audit_kdoc",
}


class SubagentRunner:
    """
    Lightweight, read-only subagent runner with an isolated message history.
    Used for codebase exploration during planning (SpecInterviewer) or task/audit
    analysis inside AgenticEngine without polluting the parent agent's context window.
    """

    def __init__(
        self,
        provider: BaseLLMProvider,
        max_iterations: int = 8,
        allow_audit_skills: bool = False,
    ):
        self.provider = provider
        self.max_iterations = max_iterations
        self.allow_audit_skills = allow_audit_skills
        self.tools = [t for t in SYSTEM_TOOLS if t["name"] in READ_ONLY_TOOL_NAMES]
        if allow_audit_skills:
            self.tools = self.tools + [t for t in SKILL_TOOLS if t["name"] in READ_ONLY_SKILL_NAMES]
        self._allowed_names = {t["name"] for t in self.tools}

    def _build_system_prompt(self, role: str) -> str:
        return (
            f"You are a focused read-only subagent acting as: {role}.\n"
            "Use `list_files` and `read_file` to inspect the repository and answer concisely.\n"
            "Report ONLY verified file paths, symbol names, and facts directly observed in tool outputs.\n"
            "When you have enough information, stop calling tools and return a crisp, structured summary."
        )

    def run(self, role: str, task: str) -> str:
        """Executes the read-only subagent loop and returns a concise summary."""
        system_prompt = self._build_system_prompt(role)
        messages: List[Dict[str, Any]] = [{"role": "user", "content": task}]

        for _ in range(self.max_iterations):
            response = self.provider.chat(
                messages=messages,
                tools=self.tools,
                system_prompt=system_prompt,
            )

            if not response.has_tool_calls:
                return (response.content or "").strip()

            messages.append(
                {
                    "role": "assistant",
                    "content": response.content,
                    "tool_calls": [
                        {"id": tc.id, "name": tc.name, "args": tc.args}
                        for tc in response.tool_calls
                    ],
                    "raw": response.raw,
                }
            )

            tool_responses = []
            for tc in response.tool_calls:
                if tc.name not in self._allowed_names:
                    output = f"ERROR: Subagent is read-only; tool '{tc.name}' is not allowed."
                elif tc.name in READ_ONLY_TOOL_NAMES:
                    output = execute_system_tool(tc.name, tc.args)
                else:
                    output = execute_skill_tool(tc.name, tc.args)
                tool_responses.append(
                    {
                        "tool_call_id": tc.id,
                        "tool_name": tc.name,
                        "content": output,
                    }
                )

            messages.append({"role": "tool_results", "tools": tool_responses})

        # Finalize without tools if max_iterations was reached
        messages.append(
            {
                "role": "user",
                "content": "Iteration limit reached. Summarize what you verified so far with exact file paths.",
            }
        )
        final_resp = self.provider.chat(messages=messages, tools=[], system_prompt=system_prompt)
        return (final_resp.content or "").strip()
