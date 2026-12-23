"""Run with python -m unittest discover -s scripts -p test_create_release.py. Needs bash and git; gh is a stand-in."""

import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest


SCRIPT = Path(__file__).with_name("create-release.sh").resolve()
TITLE = "flansmodultimate-1.20.1-2.5"
TAGS = f"{TITLE} wolffsmodnpcs-1.20.1-2.5.0"
# Keeps draft ids in the file "drafts" and logs every call; FAIL names the calls that fail.
FAKE_GH = """#!/usr/bin/env bash
echo "$*" >> calls
call="$*"
case "$*" in
    *"--method DELETE"*) sed -i "/^${call##*/}$/d" drafts ;;
    "release create"*) [[ "$FAIL" == *create* ]] && exit 1; echo 77 >> drafts ;;
    *"--method PATCH"*) [[ "$FAIL" == *publish* ]] && exit 1; : > drafts; echo published > published ;;
    *"/statuses/"*) ;;
    *"--paginate"*) cat drafts ;;
    *) exit 2 ;;
esac
"""


class CreateRelease(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory(ignore_cleanup_errors=True)
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)
        self.work = self.root / "work"
        self.git(self.root, "init", "-q", "--bare", "remote.git")
        self.git(self.root, "clone", "-q", "remote.git", "work")
        for key, value in (("user.name", "Test"), ("user.email", "test@example.invalid")):
            self.git(self.work, "config", key, value)
        self.git(self.work, "commit", "-q", "--allow-empty", "-m", "Start")
        (self.work / "drafts").touch()
        tools = self.root / "tools"
        tools.mkdir()
        (tools / "gh").write_text(FAKE_GH, encoding="utf-8", newline="\n")
        (tools / "gh").chmod(0o755)
        self.path = f"{tools}{os.pathsep}{os.environ['PATH']}"

    @staticmethod
    def git(directory, *args):
        return subprocess.run(["git", *args], cwd=directory, check=True, capture_output=True, text=True).stdout

    def create(self, fail=""):
        environment = {**os.environ, "PATH": self.path, "FAIL": fail, "GITHUB_REPOSITORY": "owner/repository",
                       "RELEASE_NOTES_FILE": "notes.md", "RELEASE_RETRY_SECONDS": "0"}
        return subprocess.run([shutil.which("bash"), SCRIPT.as_posix(), TITLE, "true", TAGS, "a.jar b.jar"],
                              cwd=self.work, env=environment, capture_output=True, text=True)

    def remote_tags(self):
        return sorted(self.git(self.root / "remote.git", "tag").split())

    def calls(self):
        return (self.work / "calls").read_text(encoding="utf-8")

    def test_publishes_after_the_jars_are_uploaded(self):
        result = self.create()
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(self.remote_tags(), sorted(TAGS.split()))
        self.assertTrue((self.work / "published").exists())
        self.assertIn(f"release create {TITLE} a.jar b.jar --draft", self.calls())
        self.assertIn(f"context=release-upload/started/{TITLE} -f state=pending", self.calls())
        self.assertIn("releases/77 -F draft=false -f make_latest=true", self.calls())

    def test_failed_upload_leaves_no_tag_and_can_be_repeated(self):
        self.assertNotEqual(self.create("create").returncode, 0)
        self.assertEqual(self.remote_tags(), [])
        self.assertEqual(self.create().returncode, 0)

    def test_draft_of_a_cancelled_run_is_replaced(self):
        (self.work / "drafts").write_text("55\n", encoding="utf-8", newline="\n")
        self.assertEqual(self.create().returncode, 0)
        self.assertIn("--method DELETE repos/owner/repository/releases/55", self.calls())
        self.assertIn("releases/77 -F draft=false", self.calls())

    def test_unpublished_draft_names_the_way_on(self):
        result = self.create("publish")
        self.assertNotEqual(result.returncode, 0)
        self.assertEqual(self.calls().count("--method PATCH"), 3)
        self.assertEqual(self.remote_tags(), sorted(TAGS.split()))
        self.assertIn(f"resume_release={TITLE}", result.stdout)


if __name__ == "__main__":
    unittest.main()
