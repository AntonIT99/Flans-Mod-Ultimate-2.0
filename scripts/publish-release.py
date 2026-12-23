#!/usr/bin/env python3
"""Publish the platform targets of a GitHub release using its archived JARs."""

import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile


RELEASE_TAG = re.compile(r"[a-z0-9_]+-(\d+(?:\.\d+)+)-\d+(?:\.\d+)*")
TARGET = re.compile(r"(publish(CurseForge|Modrinth)\w+) (\S+) ([\w.+-]+\.jar)")
CURSEFORGE_DASHBOARD_THRESHOLD = 500_000_000

# The first two partial releases predate recording upload state. Job logs for
# #7 (152963840773) and #8 (152963987930) confirm these three accepted uploads
# and that the job stopped at ArchiveModern before submitting the other packs.
LEGACY_RELEASES = {
    ("flansmodultimate-1.20.1-2.4", "72d3b8cc17e753c113265b114ea0a52373d42676"):
        ("2026-12-15T22:34:15Z", {"1641166": "10342348", "lUaUdY0j": "EwCkqOgj", "1872821": "10342355"}),
    ("flansmodultimate-1.21.1-2.4", "ba6108157544ded67420a8eca22ff9f752733077"):
        ("2026-12-15T22:39:57Z", {"1641166": "10342507", "lUaUdY0j": "7kon3vbm", "1872821": "10342518"}),
}
LEGACY_MISSING = {
    "ArchiveModern": "1872830", "ArchiveSurvival": "1872834", "ManusPacks": "1709082",
    "Npcs": "1771194", "OfficialPacks": "1707900", "TapArchivePacks": "1872837",
    "Warfare44Pack": "1709050", "WolffFlagPack": "1708946", "WolffgermanyPack": "1708879",
    "WolffModernTechPack": "1719986", "WolffRomePack": "1771222", "WolffStarWarsPack": "383191",
}


def command(*args):
    return subprocess.check_output(args, text=True, encoding="utf-8").strip()


def version_project(tag, settings=Path("settings.gradle")):
    """The Gradle project of the Minecraft version a release tag names."""
    version = RELEASE_TAG.fullmatch(tag)
    declared = version and re.search(
        rf"^project\('(:[^']+)'\)\.projectDir = file\('versions/{re.escape(version[1])}'\)", settings.read_text(encoding="utf-8"), re.M)
    if not declared:
        raise ValueError(f"The tag {tag} names no Minecraft version of this checkout.")
    return declared[1]


def gradle(*args):
    lines = []
    with subprocess.Popen(
        ["bash", "./gradlew", "--console=plain", "--no-configuration-cache", *args],
        stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, encoding="utf-8", errors="replace",
    ) as process:
        for line in process.stdout:
            print(line, end="", flush=True)
            lines.append(line.rstrip())
    return process.returncode, lines


class UploadState:
    def __init__(self, repository, commit):
        self.endpoint = f"repos/{repository}/statuses/{commit}"
        pages = json.loads(command("gh", "api", "--paginate", "--slurp",
                                   f"repos/{repository}/commits/{commit}/statuses?per_page=100"))
        self.latest = {}
        for page in pages:
            for entry in page:
                self.latest.setdefault(entry["context"], entry["state"])

    def save(self, context, state, description):
        subprocess.run(["gh", "api", "--silent", "--method", "POST", self.endpoint,
                        "-f", f"context={context}", "-f", f"state={state}",
                        "-f", f"description={description}"], check=True)
        self.latest[context] = state


def upload_context(task, project, asset):
    return f"release-upload/{task}/{project}/{asset['id']}"


def initialize_uploads(state, tag, plan, new_release, dry_run):
    """Whether a target without a record is known not to have been uploaded."""
    started = f"release-upload/started/{tag}"
    # Set by create-release.sh, for a release whose run ended before the first upload.
    untouched = state.latest.get(started) == "pending"
    if (new_release or untouched) and not dry_run:
        if plan not in state.latest:
            state.save(plan, "success", "Upload targets initialized before submission")
        if untouched:
            state.save(started, "success", "Platform uploads started")
    return untouched or state.latest.get(plan) == "success"


def previous_upload(legacy, task, project, asset):
    if not legacy or asset["created_at"] > legacy[0]:
        return None, None
    expected = {"publishCurseForgeMod": "1641166", "publishModrinthMod": "lUaUdY0j",
                "publishCurseForgeArchiveHistorical": "1872821"}
    if expected.get(task) == project:
        return "success", legacy[1][project]
    if LEGACY_MISSING.get(task.removeprefix("publishCurseForge")) == project:
        return "failure", None
    return None, None


def download(repository, asset, directory):
    path = Path(directory, asset["name"])
    with path.open("wb") as file:
        subprocess.run(["gh", "api", "-H", "Accept: application/octet-stream",
                        f"repos/{repository}/releases/assets/{asset['id']}"], stdout=file, check=True)
    if path.stat().st_size != asset["size"]:
        raise ValueError(f"{asset['name']}: unexpected download size.")
    if asset.get("digest"):
        with path.open("rb") as file:
            digest = hashlib.file_digest(file, "sha256").hexdigest()
        if asset["digest"] != f"sha256:{digest}":
            raise ValueError(f"{asset['name']}: GitHub asset checksum mismatch.")


def publish_target(target, asset, state, legacy, overrides, initialized, dry_run, repository,
                   *, gradle_project, skip_large_curseforge=False):
    task, platform, project, _ = target
    valid_id = r"[1-9][0-9]*" if platform == "CurseForge" else r"[A-Za-z0-9]{8}"
    if not re.fullmatch(valid_id, project):
        return False, "Invalid destination project ID"
    context = upload_context(task, project, asset)
    previous = state.latest.get(context)
    legacy_state, receipt = previous_upload(legacy, task, project, asset)
    override = overrides.get(task)
    if previous == "success" or (previous is None and legacy_state == "success"):
        if not dry_run and previous is None:
            state.save(context, "success", f"Accepted in the original run ({receipt})")
        return True, "Already accepted"
    if override == "published":
        if not dry_run:
            state.save(context, "success", "Confirmed on the destination by the operator")
        return True, "Confirmed published by operator"
    if skip_large_curseforge and platform == "CurseForge" and asset["size"] >= CURSEFORGE_DASHBOARD_THRESHOLD:
        return True, "Skipped (500 MB or more). Open for dashboard upload"
    if override != "missing" and (
        previous in ("pending", "error") or (previous is None and not initialized and legacy_state is None)
    ):
        return False, "Check the destination, then set the override to published or missing"
    if dry_run:
        return True, "Would upload"
    if not os.environ.get(f"{platform.upper()}_API_TOKEN"):
        return False, f"{platform} upload token missing"
    with tempfile.TemporaryDirectory(prefix="release-asset-") as directory:
        download(repository, asset, directory)
        # A canceled runner or a lost response may have reached the platform.
        state.save(context, "pending", "Upload started. Verify the destination if interrupted.")
        _, lines = gradle(f"{gradle_project}:{task}", f"-PfmuReleaseAssets={directory}")
    accepted = f"{platform} accepted {asset['name']}: "
    if any(line.startswith(accepted) for line in lines):
        state.save(context, "success", "Destination confirmed acceptance")
        return True, "Accepted"
    if any(f"{platform} upload returned HTTP 413." in line for line in lines):
        state.save(context, "failure", "HTTP 413: destination rejected the request size")
        return False, "Rejected (HTTP 413)"
    state.save(context, "error", "Result unconfirmed. Verify the destination before retrying.")
    return False, "Upload unconfirmed. Check the destination before retrying"


def main():
    repository = os.environ["GITHUB_REPOSITORY"]
    new_release = os.environ.get("NEW_RELEASE", "")
    resume = os.environ.get("RESUME_RELEASE", "").strip()
    tag = resume or new_release
    dry_run = os.environ["DRY_RUN"] == "true"
    skip_large_curseforge = os.environ.get("SKIP_LARGE_CURSEFORGE_UPLOADS") == "true"
    if not re.fullmatch(r"[\w.+-]+", tag):
        raise ValueError("Enter the existing GitHub release tag.")

    # Upload records and overrides use the plain task names, so they stay valid whatever the project is called.
    gradle_project = version_project(tag)

    release = json.loads(command("gh", "api", f"repos/{repository}/releases/tags/{tag}"))
    if release["draft"]:
        raise ValueError("Publish the GitHub release before resuming platform uploads.")
    commit = command("git", "rev-parse", "--verify", f"refs/tags/{tag}^{{commit}}")
    subprocess.run(["git", "merge-base", "--is-ancestor", commit, "HEAD"], check=True)
    assets = {asset["name"]: asset for asset in release["assets"]
              if asset["name"].endswith(".jar") and asset["state"] == "uploaded"}
    if not assets:
        raise ValueError("The GitHub release has no uploaded JARs.")

    code, lines = gradle(f"{gradle_project}:publishCurseForge", f"{gradle_project}:publishModrinth", "-PfmuReleasePlan=true")
    if code:
        raise ValueError("Gradle could not list the configured upload targets.")
    targets = []
    for line in lines:
        if line.startswith("FMU_RELEASE_TARGET "):
            entry = TARGET.fullmatch(line.removeprefix("FMU_RELEASE_TARGET "))
            if not entry:
                raise ValueError(f"Invalid upload target: {line}")
            if entry[4] in assets:
                targets.append(entry.groups())
    overrides = {}
    task_names = {target[0] for target in targets}
    for item in os.environ.get("UPLOAD_OVERRIDES", "").replace(",", " ").split():
        task, _, decision = item.partition("=")
        if task not in task_names or decision not in ("published", "missing") or task in overrides:
            raise ValueError(f"Invalid or duplicate upload override: {item}")
        overrides[task] = decision

    state = UploadState(repository, commit)
    contexts = sorted(upload_context(task, project, assets[name]) for task, _, project, name in targets)
    plan_hash = hashlib.sha256("\n".join(contexts).encode()).hexdigest()
    plan = f"release-upload/plan/{plan_hash}"
    initialized = initialize_uploads(state, tag, plan, new_release, dry_run)
    legacy = LEGACY_RELEASES.get((tag, commit))
    summary = [f"### Platform uploads for `{tag}`", "",
               "| Task | File | Result |", "| --- | --- | --- |"]
    failed = False
    for name in sorted(assets.keys() - {target[3] for target in targets}):
        summary.append(f"| | {name} | No matching platform target in this checkout |")
        failed |= bool(resume)
    for target in targets:
        task, _, _, name = target
        try:
            success, result = publish_target(
                target, assets[name], state, legacy, overrides, initialized, dry_run, repository,
                gradle_project=gradle_project, skip_large_curseforge=skip_large_curseforge,
            )
        except (OSError, ValueError, subprocess.SubprocessError) as error:
            print(f"{task}: {error}", flush=True)
            success, result = False, "Could not complete the upload check. See log"
        summary.append(f"| {task} | {name} | {result} |")
        failed |= not success
    with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as file:
        file.write("\n".join(summary) + "\n")
    return int(failed)


if __name__ == "__main__":
    raise SystemExit(main())
