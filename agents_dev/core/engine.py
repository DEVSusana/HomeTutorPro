import os
import sys
import time
from typing import List, Dict, Any, Optional

from providers.base import BaseLLMProvider
from core.system_tools import (
    SYSTEM_TOOLS,
    execute_system_tool,
    extract_allowed_scope_paths,
    get_workspace_root,
    set_allowed_scope,
)
from core.skill_tools import SKILL_TOOLS, execute_skill_tool
from core.interactive import INTERACTIVE_TOOLS, execute_interactive_tool, show_diff_and_confirm
from core.blind_reviewer import BlindReviewer
from core.subagent import SubagentRunner
from core.telemetry import RunLedger, RunRecord

DELEGATE_SUBAGENT_TOOL = {
    "name": "delegate_subagent",
    "description": (
        "Launch an isolated read-only subagent to explore files, usages, or tests during task analysis "
        "without cluttering the main context window."
    ),
    "parameters": {
        "type": "object",
        "properties": {
            "role": {
                "type": "string",
                "description": "Short role title, e.g. 'Codebase Explorer' or 'Test Inspector'.",
            },
            "task": {
                "type": "string",
                "description": "Specific read-only research task and what file paths/facts to return.",
            },
        },
        "required": ["role", "task"],
    },
}


class AgenticEngine:
    """
    Universal Autonomous Agentic Engine based on the ReAct (Reason + Act) loop.
    Governs autonomous execution, read-only subagent delegation, Gradle self-healing,
    independent Blind Reviewer verification, and final human confirmation.
    """

    def __init__(
        self,
        provider: BaseLLMProvider,
        max_iterations: int = 30,
        enable_blind_review: bool = True,
        review_provider: Optional[BaseLLMProvider] = None,
        max_review_rounds: int = 1,
        max_subagents: int = 3,
    ):
        self.provider = provider
        self.max_iterations = max_iterations
        self.enable_blind_review = enable_blind_review
        self.review_provider = review_provider or provider
        self.max_review_rounds = max_review_rounds
        self.max_subagents = max(0, max_subagents)
        self._subagents_used = 0
        self.tools = SYSTEM_TOOLS + SKILL_TOOLS + INTERACTIVE_TOOLS
        if self.max_subagents > 0:
            self.tools = self.tools + [DELEGATE_SUBAGENT_TOOL]

    def _load_project_guidelines(self) -> str:
        """Loads the stable root project constitution (AGENTS.md) for prompt-cache friendliness."""
        agents_md = os.path.join(get_workspace_root(), "AGENTS.md")
        if os.path.exists(agents_md):
            try:
                with open(agents_md, "r", encoding="utf-8") as f:
                    return f"### MANDATORY CODING & ARCHITECTURE GUIDELINES (AGENTS.md):\n{f.read()}"
            except Exception:
                pass
        return ""

    def _select_jit_rule_files(self, spec_content: Optional[str] = None) -> List[str]:
        """Selects relevant .agents/rules/*.md and BUSINESS_RULES.md files Just-in-Time from spec scope."""
        all_rules = [
            "BUSINESS_RULES.md",
            os.path.join(".agents", "rules", "domain.md"),
            os.path.join(".agents", "rules", "data.md"),
            os.path.join(".agents", "rules", "presentation.md"),
            os.path.join(".agents", "rules", "testing.md"),
        ]
        if not spec_content:
            return all_rules

        lower_spec = spec_content.lower()
        selected: List[str] = []

        if any(tok in lower_spec for tok in ("domain/", "usecase", "entity", "entities", "business_rules")):
            selected.append("BUSINESS_RULES.md")
            selected.append(os.path.join(".agents", "rules", "domain.md"))
        if any(tok in lower_spec for tok in ("data/", "room", "dao", "firestore", "mapper", "repositoryimpl")):
            selected.append(os.path.join(".agents", "rules", "data.md"))
        if any(tok in lower_spec for tok in ("presentation/", "compose", "screen", "viewmodel", "navigation", "ui/")):
            selected.append(os.path.join(".agents", "rules", "presentation.md"))
        if any(tok in lower_spec for tok in ("test/", "androidtest/", "unit test", "ui test", "junit", "mockk")):
            selected.append(os.path.join(".agents", "rules", "testing.md"))

        if not selected:
            selected.append("BUSINESS_RULES.md")

        # Preserve order while deduplicating
        return list(dict.fromkeys(selected))

    def _load_jit_rules(self, spec_content: Optional[str] = None) -> str:
        """Loads selected Just-in-Time rule files to append after the cached prompt prefix."""
        sections = []
        workspace_root = get_workspace_root()
        for rel_path in self._select_jit_rule_files(spec_content):
            full_path = os.path.join(workspace_root, rel_path)
            if os.path.exists(full_path):
                try:
                    with open(full_path, "r", encoding="utf-8") as f:
                        sections.append(f"### JUST-IN-TIME RULE ({rel_path}):\n{f.read()}")
                except Exception:
                    pass
        return "\n\n".join(sections)

    def _build_system_prompt(self, spec_content: Optional[str] = None) -> str:
        """Constructs the agent's behavior and system directives with a cache-stable prefix."""
        base_prompt = f"""You are Antigravity Core, a Senior Android Staff Engineer operating as an autonomous development agent.
You are running directly inside the user's project workspace.

{self._load_project_guidelines()}

### STRICT AGENTIC OPERATING PROTOCOL:
1. **Spec-Driven & ReAct Execution:**
   - Review the user's goal or specification thoroughly before taking any action.
   - Plan your steps, inspect files using `read_file` or `list_files`, apply changes, and verify.

2. **SURGICAL PRECISION & MINIMAL BLAST RADIUS (CRITICAL):**
   - NEVER regenerate or overwrite an entire class when refactoring or fixing errors.
   - Use `patch_file` to modify ONLY the exact faulty statement, function, or declaration and its directly affected references.
   - Leave all other working methods, imports, comments, and structure 100% untouched.
   - Only use `write_new_file` when creating an entirely brand new class or interface.

3. **HONESTY & NO GUESSWORK:**
   - If a business requirement or architectural decision is ambiguous, immediately call `ask_human` to consult the developer. Never guess or assume requirements.

4. **MANDATORY VERIFICATION & QUALITY GATES:**
   - **SECURITY AUDIT (NON-NEGOTIABLE):** After modifying or adding any Kotlin file, you MUST invoke `audit_security` on it. Ensure zero hardcoded secrets/API keys, zero unconfined coroutine scopes (e.g. no GlobalScope), and strict English naming. If security issues are found, fix them immediately.
   - **ARCHITECTURE AUDIT:** Run `audit_architecture` on modified files to verify compliance with Clean Architecture and BUSINESS_RULES.md.
   - **COMPILATION & SELF-HEALING:** Run `./gradlew compileDebugKotlin` using `run_command`. If it fails, locate the compiler error and patch it surgically.
   - **UNIT TESTS:** Run `./gradlew test` (or the specific test file) using `run_command`. If you created new production logic, invoke `scaffold_test` or `design_tests` to scaffold test coverage.
   - **REFACTORING & CODE SMELLS:** Run `audit_refactoring` on modified complex classes to verify maintainability.
   - **HILT BINDINGS:** Verify any new UseCase or Repository interface with `check_hilt_bindings`.

5. **TERMINATION CRITERIA (CRITICAL):**
   - When you have inspected the code, verified architecture, security, and tests, and applied any needed fixes:
   - STOP calling tools immediately.
   - Do NOT repeatedly call audit tools if you already obtained their output.
   - Output your comprehensive final evaluation report in plain text to the user explaining what was audited, the findings, and the verified status.
"""
        jit_rules = self._load_jit_rules(spec_content)
        if jit_rules:
            base_prompt += f"\n\n{jit_rules}"

        if spec_content:
            base_prompt += f"\n\n### ACTIVE FEATURE SPECIFICATION:\n{spec_content}"

        return base_prompt

    def _dispatch_tool(self, name: str, args: Dict[str, Any]) -> str:
        """Dispatches tool execution to the appropriate layer."""
        if name == "delegate_subagent":
            if self._subagents_used >= self.max_subagents:
                return (
                    f"Subagent limit reached ({self._subagents_used}/{self.max_subagents}). "
                    "Proceed directly with your own tools."
                )
            self._subagents_used += 1
            role = args.get("role", "Codebase Explorer")
            task = args.get("task", "")
            print(f"    🛰️ Launching subagent [{self._subagents_used}/{self.max_subagents}] ({role})...")
            return SubagentRunner(provider=self.provider, allow_audit_skills=True).run(role=role, task=task)
        if any(t["name"] == name for t in SYSTEM_TOOLS):
            return execute_system_tool(name, args)
        elif any(t["name"] == name for t in SKILL_TOOLS):
            return execute_skill_tool(name, args)
        elif any(t["name"] == name for t in INTERACTIVE_TOOLS):
            return execute_interactive_tool(name, args)
        else:
            return f"ERROR: Tool '{name}' is not registered."

    def run(self, goal: str, spec_file: Optional[str] = None) -> bool:
        """
        Executes the autonomous agentic loop until the goal is achieved.
        """
        self._subagents_used = 0
        workspace_root = get_workspace_root()
        spec_content = None
        if spec_file:
            full_spec_path = os.path.join(workspace_root, spec_file) if not os.path.isabs(spec_file) else spec_file
            if os.path.exists(full_spec_path):
                with open(full_spec_path, "r", encoding="utf-8") as f:
                    spec_content = f.read()
                print(f"📄 Spec loaded: {os.path.basename(full_spec_path)}")
            else:
                print(f"⚠️ Spec file '{spec_file}' not found. Proceeding with direct goal.")

        set_allowed_scope(extract_allowed_scope_paths(spec_content))
        record = RunRecord(
            goal=goal,
            spec_file=spec_file,
            model=getattr(self.provider, "model", ""),
        )
        start_time = time.monotonic()
        try:
            return self._run_loop(
                goal=goal,
                spec_content=spec_content,
                workspace_root=workspace_root,
                record=record,
            )
        finally:
            record.duration_sec = round(time.monotonic() - start_time, 2)
            try:
                RunLedger().append(record)
                print(record.format_summary_line())
            except Exception:
                pass
            set_allowed_scope(None)

    def _run_loop(
        self,
        goal: str,
        spec_content: Optional[str],
        workspace_root: str,
        record: RunRecord,
    ) -> bool:
        """Executes the inner ReAct loop with write-time scope guard active."""

        system_prompt = self._build_system_prompt(spec_content)
        messages: List[Dict[str, Any]] = [
            {"role": "user", "content": goal}
        ]

        print("\n" + "🚀" + "═" * 70)
        print(f"🤖 [STARTING AUTONOMOUS AGENTIC LOOP]")
        print(f"🎯 Goal: {goal}")
        print("═" * 72)

        iteration = 0
        review_round = 0
        current_limit = self.max_iterations

        while iteration < current_limit:
            print(f"\n🧠 [Iteration {iteration + 1}/{current_limit}] Thinking...")
            try:
                response = self.provider.chat(
                    messages=messages,
                    tools=self.tools,
                    system_prompt=system_prompt
                )
                record.record_response(response)
            except Exception as e:
                print(f"❌ Error in LLM call: {e}")
                record.iterations = iteration
                record.outcome = "error"
                return False

            # If the model requests no tools, hand off to the independent Blind Reviewer
            if not response.has_tool_calls:
                print("\n" + "🎯" + "═" * 70)
                print("✅ [BUILDER FINISHED IMPLEMENTATION]")
                print("═" * 72)
                print(f"\n{response.content}\n")

                if self.enable_blind_review:
                    print("\n" + "🔍" + "═" * 70)
                    print("🕵️ [PHASE 2B: INDEPENDENT BLIND REVIEWER]")
                    print("═" * 72)
                    reviewer = BlindReviewer(provider=self.review_provider, repo_root=workspace_root)
                    review_result = reviewer.review(goal=goal, spec_content=spec_content)
                    record.blind_review_passed = review_result.passed
                    print(f"\n{review_result.report}\n")

                    if not review_result.passed and review_round < self.max_review_rounds:
                        review_round += 1
                        print(f"🔁 Blind Reviewer rejected changes (round {review_round}/{self.max_review_rounds}). Returning findings to Builder...")
                        messages.append({"role": "assistant", "content": response.content or ""})
                        messages.append({
                            "role": "user",
                            "content": (
                                "An independent Blind Reviewer inspected your git diff against the spec and REJECTED it.\n"
                                "Fix ONLY the issues listed below, re-run verification, and stop when resolved:\n\n"
                                f"{review_result.report}"
                            ),
                        })
                        iteration += 1
                        continue

                # Final Human-in-the-Loop phase
                approved = show_diff_and_confirm()
                record.iterations = iteration + 1
                record.outcome = "approved" if approved else "rejected"
                return approved

            # Append assistant message with its tool calls and raw content to history
            messages.append({
                "role": "assistant",
                "content": response.content,
                "tool_calls": [
                    {"id": tc.id, "name": tc.name, "args": tc.args} for tc in response.tool_calls
                ],
                "raw": response.raw
            })

            # If the LLM outputted explanatory text, display it
            if response.content:
                print(f"💬 {response.content}")

            # Execute each tool call and aggregate responses for the provider
            tool_responses = []
            for tool_call in response.tool_calls:
                print(f"🛠️  Executing: {tool_call.name}({tool_call.args})")
                record.tool_calls += 1
                tool_output = self._dispatch_tool(tool_call.name, tool_call.args)

                # Show a clean snippet of the result
                first_line = tool_output.strip().split("\n")[0] if tool_output else "Empty output"
                print(f"    ↳ Result: {first_line[:90]}")

                tool_responses.append({
                    "tool_call_id": tool_call.id,
                    "tool_name": tool_call.name,
                    "content": tool_output
                })

            messages.append({
                "role": "tool_results",
                "tools": tool_responses
            })

            iteration += 1

            # If iteration limit is reached but the agent is still requesting tools, offer interactive extension
            if iteration >= current_limit:
                print("\n" + "⚠️" + "═" * 70)
                print(f"⚠️ Reached limit of {current_limit} iterations, but the agent is still actively working.")
                print("═" * 72)
                try:
                    user_input = input("👉 Do you want to grant 10 additional steps to complete the task? (y/n) [y]: ").strip().lower()
                except (EOFError, KeyboardInterrupt):
                    user_input = "n"

                if user_input in ("", "y", "yes", "s", "si", "sí"):
                    current_limit += 10
                    print(f"⏩ Extension granted (+10 steps). New limit: {current_limit} iterations.")
                else:
                    break

        print(f"\n⚠️ Agentic loop finished after {iteration} iterations.")
        approved = show_diff_and_confirm()
        record.iterations = iteration
        record.outcome = "approved" if approved else "max_iterations_rejected"
        return approved
