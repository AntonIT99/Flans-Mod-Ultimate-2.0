#!/usr/bin/env python3
"""Check the finished release JARs of both versions and list what differs between them.

Run from the repository root after building: check_jars.py [--pattern "versions/*/build/libs/*.jar"]
Exits with 1 when a JAR has a problem. Differences between the versions are only listed: judge them.
"""
import argparse
import collections
import glob
import json
import os
import re
import struct
import sys
import zipfile
from concurrent.futures import ProcessPoolExecutor

VERSIONS = {
    "1.20.1": ("META-INF/mods.toml", b"net/neoforged/"),
    "1.21.1": ("META-INF/neoforge.mods.toml", b"net/minecraftforge/"),
}
JUNK = re.compile(r"(\.java|\.DS_Store|Thumbs\.db|\.git/|\.bak|\.orig|\.log|\.kra|\.psd|\.blend|desktop\.ini)$", re.I)
TESTS = re.compile(r"(/gametest/|/testbridge/|Test\.class$)")
NOT_RELEASED = ("-api-", "packs_manager")


def check(path):
    name = os.path.basename(path)
    version = next(v for v in VERSIONS if v in name)
    descriptor, foreign_loader = VERSIONS[version]
    problems, notes, java = [], [], collections.Counter()
    with zipfile.ZipFile(path) as jar:
        names = jar.namelist()
        files = set(names)
        duplicates = [n for n, count in collections.Counter(names).items() if count > 1]
        if duplicates:
            problems.append(f"{len(duplicates)} duplicate entries: {duplicates[:3]}")
        folded = collections.defaultdict(set)
        for entry in files:
            folded[entry.lower()].add(entry)
        clashes = [sorted(group) for group in folded.values() if len(group) > 1]
        if clashes:
            problems.append(f"{len(clashes)} names differ only in case: {clashes[:3]}")
        junk = [n for n in files if JUNK.search(n) or (TESTS.search(n) and not n.startswith("flans_content/"))]  # Some pack models are named ...Test
        if junk:
            problems.append(f"{len(junk)} files that do not belong in a release: {junk[:3]}")
        for other, _ in VERSIONS.values():
            if (other in files) != (other == descriptor):
                problems.append(("missing " if other == descriptor else "wrong loader file ") + other)
        toml = jar.read(descriptor).decode() if descriptor in files else ""
        if "${" in toml:
            problems.append("unexpanded placeholder in " + descriptor)
        ids = re.findall(r'^\s*modId\s*=\s*"([^"]+)"', toml, re.M)
        foreign = 0
        for entry in files:
            if entry.endswith(".class"):
                data = jar.read(entry)
                java[struct.unpack(">H", data[6:8])[0]] += 1
                foreign += foreign_loader in data
            elif entry.endswith((".json", ".mcmeta")):
                try:
                    json.loads(jar.read(entry).decode("utf-8-sig"))
                except ValueError as error:
                    problems.append(f"invalid JSON {entry}: {str(error)[:60]}")
        if foreign:
            # Legacy pack models may name old Forge classes the mod remaps on load, so this needs a look rather than a failure.
            notes.append(f"{foreign} classes name the other loader")
        for config in (n for n in files if re.match(r"[^/]*mixins?[^/]*\.json$", n)):
            data = json.loads(jar.read(config))
            package = data["package"].replace(".", "/")
            for side in ("mixins", "client", "server"):
                for mixin in data.get(side, []):
                    if f"{package}/{mixin.replace('.', '/')}.class" not in files:
                        problems.append(f"{config}: missing {mixin}")
            if data.get("refmap") and data["refmap"] not in files:
                problems.append(f"{config}: missing {data['refmap']}")
        for service in (n for n in files if n.startswith("META-INF/services/") and not n.endswith("/")):
            for line in jar.read(service).decode().splitlines():
                provider = line.split("#")[0].strip()
                if provider and provider.replace(".", "/") + ".class" not in files:
                    problems.append(f"{service}: missing {provider}")
        packs = len({n.split("/")[1] for n in files if n.startswith("flans_content/") and n.count("/") > 1})
    summary = f"{name}: mod {ids[:1]}, names {sorted(set(ids[1:]))}, class versions {dict(java)}, {len(files)} entries, {packs} packs"
    return name, summary, problems, notes, {n for n in files if not n.endswith("/")}


def kinds(entries):
    return dict(collections.Counter("classes" if n.endswith(".class") else "/".join(n.split("/")[:3]) for n in entries).most_common(6))


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--pattern", default="versions/*/build/libs/*.jar")
    args = parser.parse_args()
    sys.stdout.reconfigure(encoding="utf-8")
    jars = [p for p in sorted(glob.glob(args.pattern)) if not any(part in p for part in NOT_RELEASED)]
    if not jars:
        sys.exit("No JARs found: " + args.pattern)
    contents, failed = {}, False
    with ProcessPoolExecutor(min(8, os.cpu_count() or 1)) as pool:
        for name, summary, problems, notes, files in pool.map(check, jars):
            contents[name] = files
            failed |= bool(problems)
            print(summary)
            for problem in problems[:10]:
                print("   PROBLEM", problem)
            for note in notes:
                print("   note:", note)
    print("\nDifferences between the versions:")
    for name in sorted(n for n in contents if "1.20.1" in n):
        other = contents.get(name.replace("1.20.1", "1.21.1"))
        if other is None:
            print(f"{name}: no counterpart for 1.21.1")
            continue
        print(f"{name}: only 1.20.1 {kinds(contents[name] - other)} | only 1.21.1 {kinds(other - contents[name])}")
    sys.exit(failed)


if __name__ == "__main__":
    main()
