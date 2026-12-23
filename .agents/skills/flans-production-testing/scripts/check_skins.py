#!/usr/bin/env python3
"""List skins and icons that a pack's definitions name but its JAR (or the main mod) does not contain.

Run from the repository root after building: check_skins.py <minecraft version>
In the game such a skin is the magenta placeholder. "other JAR" means the file only ships elsewhere. Not every line is a
fault: some legacy packs never shipped the file, and some models bind their own texture. Compare with the original pack.
"""
import collections
import glob
import os
import re
import sys
import zipfile

NOT_RELEASED = ("-api-", "packs_manager")


def sanitize(name):
    """Same result as ResourceUtils.sanitize: a folder in the name is joined to it, without a separator."""
    return re.sub(r"[^a-z0-9._-]", "_", re.sub(r'[:*?"<>|/\\]', "", name.lower()))


def references(text, armor):
    for line in text.splitlines():
        words = line.split("//")[0].split()
        if len(words) < 2 or words[1].lower() in ("none", "null"):
            continue
        key = words[0].lower()
        if key == "texture" and not armor:  # Armor uses ArmourTexture instead
            yield key, words[1], "skins/" + sanitize(words[1])
        elif key == "icon":
            yield key, words[1], "item/" + sanitize(words[1])
        elif key == "paintjob" and len(words) > 2:
            yield key, words[2], "skins/" + sanitize(words[2])


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    jars = {os.path.basename(p).split("-")[0]: zipfile.ZipFile(p) for p in glob.glob(f"versions/{sys.argv[1]}/build/libs/*.jar")
            if not any(part in p for part in NOT_RELEASED)}
    if "flansmodultimate" not in jars:
        sys.exit("The main JAR is missing; build it first")
    textures = {name: {entry.lower().split("/textures/", 1)[1][:-4] for entry in jar.namelist() if "/textures/" in entry.lower() and entry.lower().endswith(".png")}
                for name, jar in jars.items()}
    everywhere = set().union(*textures.values())
    missing = collections.defaultdict(list)
    for name, jar in jars.items():
        for entry in jar.namelist():
            match = re.match(r"flans_content/([^/]+)/.*\.txt$", entry)
            if not match:
                continue
            for key, value, path in references(jar.read(entry).decode("utf-8", "replace"), "/armor" in entry.lower()):
                if path not in textures[name] and path not in textures["flansmodultimate"]:
                    missing[name, match[1], key, "other JAR" if path in everywhere else "nowhere"].append(value)
    for group, values in sorted(missing.items()):
        print(*group, f"{len(values)} uses:", ", ".join(sorted(set(values))[:6]))


if __name__ == "__main__":
    main()
