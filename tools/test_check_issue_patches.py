import contextlib
import io
import os
from pathlib import Path
import tempfile
import unittest

from check_issue_patches import git, report


def change(path):
    return ("diff --git a/{0} b/{0}\n--- a/{0}\n+++ b/{0}\n"
            "@@ -1 +1 @@\n-old\n+new\n").format(path)


class PatchCheck(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.addCleanup(os.chdir, os.getcwd())
        os.chdir(temp.name)
        git("init", "-q")
        for name, value in [("a", "old"), ("b", "new"), ("c", "other")]:
            Path(name).write_bytes((value + "\n").encode())
        git("add", ".")
        self.base = git("write-tree").stdout.decode().strip()

    def run_one(self, body):
        output = io.StringIO()
        with contextlib.redirect_stdout(output):
            report(self.base, [{"number": 1, "body": body}])
        return output.getvalue()

    def test_mixed(self):
        patch = "".join(change(p) for p in "abc")
        self.assertEqual(self.run_one("```diff\n" + patch + "```"),
                         "#1 REVIEW\n  forward  a\n  reverse  b\n  neither  c\n")

    def test_index_and_worktree(self):
        Path("a").write_bytes(b"staged\n")
        git("add", "a")
        Path("a").write_bytes(b"local\n")
        staged = git("write-tree").stdout
        plain = change("a").split("\n", 1)[1]
        self.assertEqual(self.run_one("~~~~patch\r\n" + plain + "~~~~"), "#1 OK\n")
        self.assertEqual(git("write-tree").stdout, staged)
        self.assertEqual(Path("a").read_bytes(), b"local\n")

    def test_skip(self):
        valid = "```diff\n" + change("a") + "```\n"
        for body in (None, valid[:-4], valid * 2, valid.replace("+new\n", ""),
                     "```patch\n" + change("a") * 2 + "```"):
            with self.subTest(body=body):
                self.assertEqual(self.run_one(body), "#1 SKIP\n")

    def test_shared_groups_distinct_issues_in_numeric_order(self):
        # Only b is reverse-only. Repeated occurrences of #12 must count once.
        mixed = "~~~diff\n" + change("c") + change("b") + "~~~~\n"
        issues = [{"number": n, "body": mixed} for n in (12, 2, 12)]
        output = io.StringIO()
        with contextlib.redirect_stdout(output):
            report(self.base, issues, shared=True)
        rows = output.getvalue().splitlines()
        self.assertEqual([r for r in rows if r.startswith("SHARED")],
                         ["SHARED reverse  b  #2 #12"])

    def test_one_issue_does_not_make_a_shared_path(self):
        issue = {"number": 3, "body": "~~~diff\n" + change("b") + "~~~"}
        output = io.StringIO()
        with contextlib.redirect_stdout(output):
            report(self.base, [issue, issue], shared=True)
        self.assertEqual(output.getvalue(), "#3 REVIEW\n  reverse  b\n" * 2)
