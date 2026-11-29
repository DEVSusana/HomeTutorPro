from typing import Any, Dict, List

from core.system_tools import SYSTEM_TOOLS, execute_system_tool
from providers.base import BaseLLMProvider

READ_ONLY_TOOL_NAMES = {"read_file", "list_files"}


class SubagentRunner:
    """
    Lightweight, read-only subagent runner with an isolated message history.
    Used for codebase exploration during planning (SpecInterviewer) or task analysis
    inside AgenticEngine without polluting the parent agent's context window.
    """

    def __init__(self, provider: BaseLLMProvider, max_iterations: int = 8):
        self.provider = provider
        self.max_iterations = max_iterations
        self.tools = [t for t in SYSTEM_TOOLS if t["name"] in READ_ONLY_TOOL_NAMES]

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
                if tc.name not in READ_ONLY_TOOL_NAMES:
                    output = f"ERROR: Subagent is read-only; tool '{tc.name}' is not allowed."
                else:
                    output = execute_system_tool(tc.name, tc.args)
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
