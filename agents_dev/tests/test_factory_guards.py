import os
import tempfile
import unittest
from types import SimpleNamespace
from unittest.mock import MagicMock, patch

from core.blind_reviewer import BlindReviewer
from core.system_tools import (
    patch_file,
    set_allowed_scope,
    set_workspace_root,
    write_new_file,
)


class TestFactoryGuards(unittest.TestCase):
    def tearDown(self):
        set_allowed_scope(None)
        set_workspace_root(None)

    def test_write_time_scope_blocks_out_of_scope_files(self):
        with tempfile.TemporaryDirectory() as tmpdir:
            set_workspace_root(tmpdir)
            allowed_file = os.path.join(tmpdir, "domain", "Sample.kt")
            os.makedirs(os.path.dirname(allowed_file), exist_ok=True)
            with open(allowed_file, "w", encoding="utf-8") as f:
                f.write("val x = 1\n")

            set_allowed_scope(["domain/"])

            blocked_write = write_new_file("data/Forbidden.kt", "class Forbidden")
            self.assertTrue(blocked_write.startswith("SCOPE VIOLATION:"))
            self.assertFalse(os.path.exists(os.path.join(tmpdir, "data", "Forbidden.kt")))

            blocked_patch = patch_file("AGENTS.md", "foo", "bar")
            self.assertTrue(blocked_patch.startswith("SCOPE VIOLATION:"))

            ok_patch = patch_file("domain/Sample.kt", "val x = 1", "val x = 2")
            self.assertTrue(ok_patch.startswith("SUCCESS:"))

    def test_blind_reviewer_uses_custom_repo_root_for_git_commands(self):
        with tempfile.TemporaryDirectory() as tmpdir:
            reviewer = BlindReviewer(provider=MagicMock(), repo_root=tmpdir)
            with patch("core.blind_reviewer.subprocess.check_output") as mock_git:
                mock_git.return_value = ""
                reviewer._get_changed_files()
                reviewer._get_git_diff()

            self.assertEqual(mock_git.call_count, 2)
            for call in mock_git.call_args_list:
                self.assertEqual(os.path.abspath(call.kwargs["cwd"]), os.path.abspath(tmpdir))


if __name__ == "__main__":
    unittest.main()
