"""Check issue patches against a Git tree, without applying them.

From the repository root, supply a JSON array of {"number": ..., "body": ...}
objects, e.g. python3 tools/check_issue_patches.py origin/dev issues.json
Use --shared to group paths that only apply in reverse in multiple issues.
These are review hints, not proof that a change was accepted.
"""
import argparse
from collections import defaultdict
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile


def blocks(body):
    # Accept one complete Git text patch only. Never guess between alternatives.
    text = (body or "").replace("\r\n", "\n")
    starts = list(re.finditer(r"^(`{3,}|~{3,})(?:diff|patch)[ \t]*\n", text, re.M))
    if len(starts) != 1:
        return []
    mark = starts[0].group(1)
    rest = text[starts[0].end():]
    end = re.search("^" + mark + mark[0] + r"*[ \t]*$", rest, re.M)
    if not end:
        return []
    patch = rest[:end.start()]
    if patch.startswith("--- a/"):  # single unified diff without a Git header
        one = re.match(r"--- a/([\w./-]+)\n\+\+\+ b/\1\n", patch)
        if not one or re.search(r"^diff --git ", patch, re.M):
            return []
        patch = "diff --git a/{0} b/{0}\n".format(one.group(1)) + patch
    if not patch.startswith("diff --git "):
        return []
    parts = []
    seen = set()
    for chunk in re.split(r"(?m)(?=^diff --git )", patch):
        if not chunk:
            continue
        header = re.match(r"diff --git a/([\w./-]+) b/\1\n", chunk)
        if not header or "\n@@ " not in chunk:
            return []
        path = header.group(1)
        if set(path.split("/")) & {"", ".", ".."} or path in seen:
            return []
        seen.add(path)
        parts.append((path, chunk.encode("utf-8")))
    return parts


def git(*args, env=None, data=None, check=True):
    return subprocess.run(["git", *args], input=data, env=env,
                          capture_output=True, check=check)


def inspect(parts, env):
    def passes(patch, reverse=False):
        opts = ["--reverse"] if reverse else []
        r = git("apply", "--cached", "--check", "--whitespace=nowarn",
                *opts, "-", env=env, data=patch, check=False)
        if r.returncode not in (0, 1):
            raise ValueError("git apply failed")
        return r.returncode == 0

    for name, chunk in parts:
        stat = git("apply", "--numstat", "-z", "-", env=env, data=chunk, check=False)
        if stat.returncode or stat.stdout.count(b"\0") != 1 or not stat.stdout.endswith(
                b"\t" + name.encode("utf-8") + b"\0"):
            return "SKIP", []
    if not parts:
        return "SKIP", []
    if passes(b"".join(chunk for _, chunk in parts)):
        return "OK", []
    checks = []
    for name, chunk in parts:
        pair = passes(chunk), passes(chunk, True)
        label = {(True, False): "forward", (False, True): "reverse",
                 (False, False): "neither", (True, True): "both"}[pair]
        checks.append((name, label))
    return "REVIEW", checks


def report(base, issues, shared=False):
    if git("rev-parse", "--show-prefix").stdout.strip():
        raise SystemExit("Run from the repository root")
    tree = git("rev-parse", "--verify", "--end-of-options",
               base + "^{tree}").stdout.decode().strip()
    reverse_only = defaultdict(set)
    with tempfile.TemporaryDirectory() as tmp:
        env = dict(os.environ, GIT_INDEX_FILE=str(Path(tmp).resolve() / "index"))
        git("read-tree", tree, env=env)
        for issue in issues:
            number = int(issue["number"])
            try:
                result, checks = inspect(blocks(issue.get("body")), env)
            except ValueError:
                result, checks = "ERROR", []
            print(f"#{number} {result}")
            for path, label in checks:
                print(f"  {label}  {path}")
                if shared and label == "reverse":
                    reverse_only[path].add(number)
    for path, numbers in sorted(reverse_only.items()):
        if len(numbers) > 1:
            refs = " ".join(f"#{n}" for n in sorted(numbers))
            print(f"SHARED reverse  {path}  {refs}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("base")
    parser.add_argument("issues", type=Path)
    parser.add_argument("--shared", action="store_true",
                        help="also list reverse-only paths shared by multiple issues")
    args = parser.parse_args()
    report(args.base, json.loads(args.issues.read_text(encoding="utf-8-sig")), args.shared)
