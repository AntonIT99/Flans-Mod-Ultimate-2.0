#!/usr/bin/env python3
"""Copy a Prism Launcher instance and put the freshly built JARs in, leaving the original untouched.

Usage, from the repository root:
  prepare_instance.py <instances folder> <version> <new instance> --copy-from <source instance>
  prepare_instance.py <instances folder> <version> <existing copy>        (only replaces our JARs)
"""
import argparse
import glob
import os
import re
import shutil
import subprocess
import sys

OURS = ("flansmodultimate*.jar", "wolffsmodnpcs*.jar")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("instances")
    parser.add_argument("version", choices=("1.20.1", "1.21.1"))
    parser.add_argument("target")
    parser.add_argument("--copy-from")
    args = parser.parse_args()
    target = os.path.join(args.instances, args.target)
    built = [j for j in glob.glob(f"versions/{args.version}/build/libs/*.jar") if "-api-" not in j and "packs_manager" not in j]
    if not built:
        sys.exit("Build the JARs first")
    if args.copy_from:
        if os.path.exists(target):
            sys.exit("Already exists: " + target)
        source = os.path.join(args.instances, args.copy_from)
        if not os.path.isfile(os.path.join(source, "instance.cfg")):
            sys.exit("Not an instance: " + source)
        result = subprocess.run(["robocopy", source, target, "/E", "/MT:16", "/NFL", "/NDL", "/NJH", "/NP", "/XD", "logs", "crash-reports", "/XF", *OURS, "hs_err*"], check=False)
        if result.returncode >= 8:
            sys.exit("Copy failed")
        config = os.path.join(target, "instance.cfg")
        with open(config, encoding="utf-8") as file:
            text = re.sub(r"(?m)^(uuid|lastTimePlayed|totalTimePlayed)=.*\n?", "", file.read())
        with open(config, "w", encoding="utf-8") as file:
            file.write(re.sub(r"(?m)^name=.*", lambda _: "name=" + args.target, text))
        # Marks the folder as disposable: only marked instances are changed below.
        with open(os.path.join(target, "flans-test-copy.txt"), "w", encoding="utf-8") as file:
            file.write("Copied from " + args.copy_from + " for a production test\n")
    elif not os.path.isfile(os.path.join(target, "flans-test-copy.txt")):
        sys.exit("Not a test copy made by this script: " + target)
    game = next((g for g in (os.path.join(target, "minecraft"), os.path.join(target, ".minecraft")) if os.path.isdir(g)), None)
    if game is None:
        sys.exit("No game folder in " + target)
    mods = os.path.join(game, "mods")
    for pattern in OURS:
        for old in glob.glob(os.path.join(glob.escape(mods), pattern)):
            os.remove(old)  # Fails while the game runs, which is right: it would keep the old code
    for jar in built:
        shutil.copy2(jar, mods)
    log = os.path.join(game, "logs", "latest.log")
    if os.path.exists(log):
        os.remove(log)  # A later check must not read the previous run
    print(f"{args.target}: {len(built)} JARs installed; worlds: {os.listdir(os.path.join(game, 'saves'))}")


if __name__ == "__main__":
    main()
