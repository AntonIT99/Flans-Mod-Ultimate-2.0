#!/usr/bin/env python3
import json
import os
from pathlib import Path
import runpy
import tempfile
import unittest
from unittest.mock import Mock, patch


publish_target = runpy.run_path(str(Path(__file__).with_name("publish-release.py")))["publish_target"]
workflow = publish_target.__globals__


class ReleaseUploads(unittest.TestCase):
    def publish(self, *, status=None, lines=(), legacy=None, overrides=None,
                initialized=True, dry_run=False, skip_large_curseforge=False):
        if status:
            self.state.latest[self.key] = status
        with patch.dict(os.environ, {"CURSEFORGE_API_TOKEN": "fixture"}), patch.dict(
            workflow, {"download": self.download, "gradle": self.gradle},
        ):
            self.gradle.return_value = (1, lines)
            return publish_target(
                self.target, self.asset, self.state, legacy, overrides or {},
                initialized, dry_run, "owner/repository", gradle_project=":forge-1.20.1", skip_large_curseforge=skip_large_curseforge,
            )

    def setUp(self):
        self.state = Mock(latest={})
        self.state.save.side_effect = lambda key, status, _: self.state.latest.update({key: status})
        self.asset = {"id": 8, "name": "mod-1.20.1-2.4.jar", "created_at": "2026-12-15T22:32:39Z"}
        self.target = ("publishCurseForgeMod", "CurseForge", "1641166", self.asset["name"])
        self.key = workflow["upload_context"](self.target[0], self.target[2], self.asset)
        self.download = Mock()
        self.gradle = Mock()

    def test_a_release_without_started_uploads_can_be_resumed(self):
        initialize = workflow["initialize_uploads"]
        started = "release-upload/started/mod-1.20.1-2.4"
        self.assertFalse(initialize(self.state, "mod-1.20.1-2.4", "plan", "", False))
        self.state.latest[started] = "pending"
        self.assertTrue(initialize(self.state, "mod-1.20.1-2.4", "plan", "", True))
        self.state.save.assert_not_called()
        self.assertTrue(initialize(self.state, "mod-1.20.1-2.4", "plan", "", False))
        self.assertEqual(self.state.latest, {started: "success", "plan": "success"})
        # A changed set of targets is held for review once uploads have started.
        self.assertFalse(initialize(self.state, "mod-1.20.1-2.4", "other plan", "", False))

    def test_existing_receipts_are_never_uploaded_again(self):
        legacy = next(iter(workflow["LEGACY_RELEASES"].values()))
        self.assertTrue(self.publish(legacy=legacy, initialized=False)[0])
        self.assertTrue(self.publish(overrides={self.target[0]: "missing"})[0])
        self.assertEqual(self.state.latest[self.key], "success")
        self.gradle.assert_not_called()

    def test_pending_requires_dashboard_reconciliation(self):
        self.assertFalse(self.publish(status="pending")[0])
        self.assertTrue(self.publish(overrides={self.target[0]: "published"})[0])
        self.assertEqual(self.state.latest[self.key], "success")
        self.gradle.assert_not_called()

    def test_retry_after_rejected_request_and_skip_after_acceptance(self):
        self.assertFalse(self.publish(lines=["> CurseForge upload returned HTTP 413."])[0])
        self.assertEqual(self.state.latest[self.key], "failure")
        self.assertTrue(self.publish(lines=[f"CurseForge accepted {self.asset['name']}: file ID 9."])[0])
        self.assertTrue(self.publish()[0])
        self.assertEqual(self.gradle.call_count, 2)
        self.assertEqual(self.gradle.call_args.args[0], ":forge-1.20.1:publishCurseForgeMod")
        # Records name the task without its project, as the releases before the single branch did.
        self.assertEqual(list(self.state.latest), ["release-upload/publishCurseForgeMod/1641166/8"])

    def test_the_tag_selects_the_version_project(self):
        project = workflow["version_project"]
        settings = Path(__file__).resolve().parents[1] / "settings.gradle"
        self.assertEqual(project("flansmodultimate-1.20.1-2.4", settings), ":forge-1.20.1")
        self.assertEqual(project("wolffsmodnpcs-1.21.1-2.5.0", settings), ":neoforge-1.21.1")
        for tag in ("flansmodultimate-1.7.10-2.4", "nightly"):
            with self.assertRaises(ValueError):
                project(tag, settings)

    def test_dry_run_does_not_download_or_register_state(self):
        self.assertTrue(self.publish(dry_run=True)[0])
        self.download.assert_not_called()
        self.state.save.assert_not_called()

    def test_large_curseforge_asset_is_skipped_at_decimal_threshold(self):
        self.asset["size"] = 499_999_999
        self.assertEqual(self.publish(dry_run=True, skip_large_curseforge=True)[1], "Would upload")
        self.asset["size"] = 500_000_000
        for dry_run in (True, False):
            self.assertIn("Open for dashboard upload", self.publish(
                dry_run=dry_run, skip_large_curseforge=True,
            )[1])
        self.assertEqual(self.publish(dry_run=True)[1], "Would upload")
        self.download.assert_not_called()
        self.state.save.assert_not_called()
        self.assertTrue(self.publish(overrides={self.target[0]: "published"}, skip_large_curseforge=True)[0])
        self.assertEqual(self.state.latest[self.key], "success")

    def test_large_modrinth_asset_remains_eligible(self):
        self.asset["size"] = 600_000_000
        self.target = ("publishModrinthMod", "Modrinth", "lUaUdY0j", self.asset["name"])
        self.assertEqual(self.publish(dry_run=True, skip_large_curseforge=True)[1], "Would upload")

    def test_unconfirmed_result_is_never_retried_automatically(self):
        self.assertFalse(self.publish()[0])
        self.assertEqual(self.state.latest[self.key], "error")
        self.assertFalse(self.publish()[0])
        self.assertEqual(self.gradle.call_count, 1)

    def test_run_continues_after_an_upload_failure(self):
        release = {"draft": False, "assets": [{**self.asset, "state": "uploaded"}]}
        plan = [
            f"FMU_RELEASE_TARGET publishCurseForgeMod 1641166 {self.asset['name']}",
            f"FMU_RELEASE_TARGET publishModrinthMod lUaUdY0j {self.asset['name']}",
        ]
        gradle = Mock(return_value=(0, plan))
        publish = Mock(side_effect=[(False, "Rejected (HTTP 413)"), (True, "Accepted")])
        with tempfile.TemporaryDirectory() as directory:
            summary = Path(directory, "summary")
            with patch.dict(os.environ, {
                "GITHUB_REPOSITORY": "owner/repository", "RESUME_RELEASE": "mod-1.21.1-2.4",
                "NEW_RELEASE": "", "UPLOAD_OVERRIDES": "", "DRY_RUN": "false", "GITHUB_STEP_SUMMARY": str(summary),
            }), patch.dict(workflow, {
                "command": Mock(side_effect=[json.dumps(release), "commit"]),
                "gradle": gradle, "version_project": Mock(return_value=":neoforge-1.21.1"), "UploadState": Mock(return_value=self.state),
                "publish_target": publish, "subprocess": Mock(),
            }):
                self.assertEqual(workflow["main"](), 1)
            self.assertIn("publishModrinthMod", summary.read_text(encoding="utf-8"))
            self.assertEqual(publish.call_count, 2)
            self.assertEqual(gradle.call_args.args[:2], (":neoforge-1.21.1:publishCurseForge", ":neoforge-1.21.1:publishModrinth"))
            self.assertEqual(publish.call_args.kwargs["gradle_project"], ":neoforge-1.21.1")


if __name__ == "__main__":
    unittest.main()
