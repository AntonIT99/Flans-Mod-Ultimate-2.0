"""Writes the update JSON files the mod loaders read for their update check.

One file per mod, in the update JSON format Forge and NeoForge share: "promos" names the newest version for each
Minecraft version, and each Minecraft version maps its versions to the GitHub release page that ships the jar. The
mods name these files in the updateJSONURL of their mods.toml; the release workflow publishes them on the update-json
branch, where the CDN behind raw.githubusercontent.com serves them without the API's rate limit.

Everything is derived from the release tags, <mod id>-<Minecraft version>-<version>, so any run writes the same files
from the same tags. Usage: python scripts/write_update_json.py --out <directory> [--repo <checkout>]
"""

import argparse
import json
import re
import subprocess
from pathlib import Path

REPOSITORY = "https://github.com/AntonIT99/Flans-Mod-Ultimate-2.0"
MAIN_MOD = "flansmodultimate"
# The mods this repository releases that carry an updateJSONURL; content packs have no update check of their own.
MODULES = (MAIN_MOD, "wolffsmodnpcs")
TAG = re.compile(r"^(?P<module>[a-z0-9_]+)-(?P<minecraft>\d+(?:\.\d+)+)-(?P<version>\d+(?:\.\d+)*)$")


def version_key(version):
    return tuple(int(part) for part in version.split("."))


def read_tags(repo):
    """Every tag of the checkout with the commit it points to, annotated or not."""
    listing = subprocess.run(["git", "-C", str(repo), "for-each-ref", "refs/tags", "--format=%(refname:strip=2) %(objectname) %(*objectname)"],
                             check=True, capture_output=True, text=True).stdout
    tags = []
    for line in listing.splitlines():
        parts = line.split()
        if len(parts) >= 2:
            tags.append((parts[0], parts[2] if len(parts) > 2 else parts[1]))
    return tags


def build(tags):
    """The update JSON of each module, from (tag, commit) pairs."""
    releases = []
    for name, commit in tags:
        match = TAG.match(name)
        if match:
            releases.append((name, match["module"], match["minecraft"], match["version"], commit))

    # A combined release is published under the main mod's tag, which points at the same commit as the others.
    main_release = {(minecraft, commit): name for name, module, minecraft, _, commit in releases if module == MAIN_MOD}

    files = {}
    for wanted in MODULES:
        pages = {}
        for name, module, minecraft, version, commit in releases:
            if module == wanted:
                release = main_release.get((minecraft, commit), name)
                pages.setdefault(minecraft, {})[version] = f"{REPOSITORY}/releases/tag/{release}"

        minecraft_versions = sorted(pages, key=version_key)
        promos = {}
        for minecraft in minecraft_versions:
            newest = max(pages[minecraft], key=version_key)
            promos[f"{minecraft}-latest"] = newest
            promos[f"{minecraft}-recommended"] = newest

        data = {"homepage": f"{REPOSITORY}/releases", "promos": promos}
        for minecraft in minecraft_versions:
            data[minecraft] = {version: pages[minecraft][version] for version in sorted(pages[minecraft], key=version_key, reverse=True)}
        files[wanted] = data
    return files


def main():
    parser = argparse.ArgumentParser(description="Write the update JSON files of the mods from the release tags.")
    parser.add_argument("--out", required=True, type=Path, help="directory to write <mod id>.json into")
    parser.add_argument("--repo", default=".", type=Path, help="checkout whose tags are read")
    args = parser.parse_args()

    args.out.mkdir(parents=True, exist_ok=True)
    for module, data in build(read_tags(args.repo)).items():
        target = args.out / f"{module}.json"
        target.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8", newline="\n")
        print(f"{target}: {json.dumps(data['promos'])}")


if __name__ == "__main__":
    main()
