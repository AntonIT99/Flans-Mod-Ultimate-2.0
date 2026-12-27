#!/usr/bin/env python3
"""Copy a Prism Launcher instance or update an earlier copy, and put the freshly built JARs in, leaving the original untouched.

Usage, from the repository root:
  prepare_instance.py <instances folder> <version> <new instance> --copy-from <source instance>
  prepare_instance.py <instances folder> <version> <existing copy>        (only replaces our JARs)
  prepare_instance.py <instances folder> <version> <existing copy> --mods-from <source instance>
                                                      (also takes over the source's other mods)
"""
import argparse
import glob
import os
import re
import shutil
import subprocess
import sys

OURS = ("flansmodultimate*.jar", "wolffsmodnpcs*.jar")
# The launcher's records of our published files, with which it could replace the built ones
OUR_RECORDS = ("flans-*.pw.toml", "wolffs-*.pw.toml")


def game_folder(instance):
    for name in ("minecraft", ".minecraft"):
        if os.path.isdir(os.path.join(instance, name)):
            return os.path.join(instance, name)
    sys.exit("No game folder in " + instance)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("instances")
    parser.add_argument("version", choices=("1.20.1", "1.21.1"))
    parser.add_argument("target")
    source_options = parser.add_mutually_exclusive_group()
    source_options.add_argument("--copy-from")
    source_options.add_argument("--mods-from")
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
        result = subprocess.run(["robocopy", source, target, "/E", "/MT:16", "/NFL", "/NDL", "/NJH", "/NP", "/XD", "logs", "crash-reports", "/XF", *OURS, *OUR_RECORDS, "hs_err*"], check=False)
        if result.returncode >= 8:
            sys.exit("Copy failed")
        config = os.path.join(target, "instance.cfg")
        with open(config, encoding="utf-8") as file:
            text = re.sub(r"(?m)^(uuid|lastTimePlayed|totalTimePlayed)=.*\n?", "", file.read())
        with open(config, "w", encoding="utf-8") as file:
            file.write(re.sub(r"(?m)^name=.*", lambda _: "name=" + args.target, text))
        # Marks the folder as a copy: only marked instances are changed below.
        with open(os.path.join(target, "flans-test-copy.txt"), "w", encoding="utf-8") as file:
            file.write("Copied from " + args.copy_from + " for a production test\n")
    elif not os.path.isfile(os.path.join(target, "flans-test-copy.txt")):
        sys.exit("Not a test copy made by this script: " + target)
    game = game_folder(target)
    mods = os.path.join(game, "mods")
    if args.mods_from:
        source_mods = os.path.join(game_folder(os.path.join(args.instances, args.mods_from)), "mods")
        if not glob.glob(os.path.join(glob.escape(source_mods), "*.jar")):
            sys.exit("No mods in " + source_mods)  # Mirroring an empty folder would empty the copy
        if os.path.samefile(source_mods, mods):
            sys.exit("The source is the copy itself")
        result = subprocess.run(["robocopy", source_mods, mods, "/MIR", "/NDL", "/NJH", "/NJS", "/NP", "/XF", *OURS, *OUR_RECORDS], check=False)
        if result.returncode >= 8:
            sys.exit("Updating the mods failed")
    for pattern in (*OURS, *(os.path.join(".index", record) for record in OUR_RECORDS)):
        for old in glob.glob(os.path.join(glob.escape(mods), pattern)):
            os.remove(old)  # Fails while the game runs, which is right: it would keep the old code
    for jar in built:
        shutil.copy2(jar, mods)
    # Players start a new version without this cache, and only then do the shipped measurements get checked
    shutil.rmtree(os.path.join(game, ".flansmod-cache"), ignore_errors=True)
    log = os.path.join(game, "logs", "latest.log")
    if os.path.exists(log):
        os.remove(log)  # A later check must not read the previous run
    print(f"{args.target}: {len(built)} JARs installed; worlds: {os.listdir(os.path.join(game, 'saves'))}")


if __name__ == "__main__":
    main()
