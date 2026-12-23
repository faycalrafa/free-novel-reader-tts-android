#!/usr/bin/env python3
"""Decide whether the release builds Phonon Voices or copies the last published build.

The module is rebuilt only when its committed files changed, so a BookReader-only release stays quick.
Run from anywhere:
    python3 -I android-app/phonon/tools/release_plan.py --repo OWNER/NAME
    python3 -I android-app/phonon/tools/release_plan.py --self-test
Needs git, and for --repo an authenticated `gh`. Prints one JSON object; in GitHub Actions the same
values go to $GITHUB_OUTPUT. Standard library only.
"""
import argparse
import hashlib
import json
import os
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
MODULE = "android-app/phonon"
INFO = "phonon-engine.json"
APK = "phonon-engine.apk"


def run(*command):
    result = subprocess.run(command, cwd=ROOT, capture_output=True, text=True)
    if result.returncode != 0:
        raise ValueError(f"{command[0]} failed: {result.stderr.strip()}")
    return result.stdout


def is_built_from(path):
    """Whether a change to this committed file changes the APK."""
    relative = path[len(MODULE) + 1:]
    return not (
        relative.endswith(".md")
        or relative.startswith(("src/test/", "src/androidTest/"))
        or relative == "tools/release_plan.py"
    )


def fingerprint():
    listing = run("git", "ls-tree", "-r", "HEAD", MODULE).splitlines()
    lines = [line for line in listing if is_built_from(line.split("\t", 1)[1])]
    if not lines:
        raise ValueError(f"No committed files under {MODULE}: commit the module first")
    return hashlib.sha256("".join(line + "\n" for line in lines).encode()).hexdigest()


def version():
    text = (ROOT / MODULE / "build.gradle.kts").read_text(encoding="utf-8")
    code = re.search(r"^\s*versionCode\s*=\s*(\d+)\s*$", text, re.M)
    name = re.search(r'^\s*versionName\s*=\s*"([0-9A-Za-z._-]+)"\s*$', text, re.M)
    if not code or not name:
        raise ValueError(f"Cannot read versionCode and versionName from {MODULE}/build.gradle.kts")
    return int(code.group(1)), name.group(1)


def previous_release(repo):
    """The description of the newest release that carries the engine, with its tag, or None."""
    releases = json.loads(run("gh", "api", f"repos/{repo}/releases?per_page=100"))
    for release in releases:
        assets = {asset["name"] for asset in release["assets"]}
        if not release["draft"] and {INFO, APK} <= assets:
            tag = release["tag_name"]
            info = json.loads(run("gh", "release", "download", tag, "--repo", repo, "-p", INFO, "--output", "-"))
            return {**info, "tag": tag}
    return None


def decide(current, version_code, previous):
    if previous is None:
        return {"action": "build"}
    if previous.get("fingerprint") == current:
        return {"action": "reuse", "tag": previous["tag"]}
    published = int(previous["versionCode"])
    if version_code <= published:
        raise ValueError(
            f"Phonon Voices changed: raise versionCode above {published} in {MODULE}/build.gradle.kts"
        )
    return {"action": "build"}


def self_test():
    old = {"fingerprint": "a", "versionCode": 2, "tag": "v1"}
    assert decide("a", 1, None) == {"action": "build"}
    assert decide("a", 2, old) == {"action": "reuse", "tag": "v1"}
    assert decide("b", 3, old) == {"action": "build"}
    try:
        decide("b", 2, old)
    except ValueError as error:
        assert "above 2" in str(error)
    else:
        raise AssertionError("a changed module with the same versionCode was accepted")
    return {"self_test": "pass", "cases": 4}


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument("--repo", help="OWNER/NAME on GitHub")
    group.add_argument("--self-test", action="store_true")
    args = parser.parse_args()
    try:
        if args.self_test:
            print(json.dumps(self_test()))
            return 0
        current = fingerprint()
        version_code, version_name = version()
        plan = decide(current, version_code, previous_release(args.repo))
        plan.update(fingerprint=current, version_code=version_code, version_name=version_name)
        output = os.environ.get("GITHUB_OUTPUT")
        if output:
            with open(output, "a", encoding="utf-8") as handle:
                for key in ("action", "tag", "fingerprint", "version_code", "version_name"):
                    value = str(plan.get(key, ""))
                    if "\n" in value or "\r" in value:
                        raise ValueError(f"{key} holds a line break")
                    handle.write(f"{key}={value}\n")
        print(json.dumps(plan))
        return 0
    except (ValueError, KeyError, OSError) as error:
        print(json.dumps({"error": str(error)}))
        return 1


if __name__ == "__main__":
    sys.exit(main())
