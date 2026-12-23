#!/usr/bin/env python3
"""Group the warnings and errors of a Minecraft log, those naming this mod first.

Usage: audit_log.py <latest.log> [--width 200] [--own REGEX]
"""
import argparse
import collections
import gzip
import re
import sys

LINE = re.compile(r"\[[^\]]*\] \[([^\]]*)/(WARN|ERROR|FATAL|INFO|DEBUG)\] \[([^\]]*)\]: (.*)")
TRACE = re.compile(r"\s*(Caused by|[\w.]+(Exception|Error)\b)")
IDENTIFIER = re.compile(r"(?<=[ '\"\[(/:])[\w:./-]*[:/][\w:./-]*")
SEVERITY = {"FATAL": 0, "ERROR": 1, "TRACE": 2, "WARN": 3}


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("log")
    parser.add_argument("--width", type=int, default=200)
    parser.add_argument("--own", default="flan|wolff")
    args = parser.parse_args()
    sys.stdout.reconfigure(encoding="utf-8")
    own = re.compile(args.own, re.I)
    kinds, examples, sources = collections.Counter(), {}, collections.Counter()
    opener = gzip.open if args.log.endswith(".gz") else open
    with opener(args.log, "rt", encoding="utf-8", errors="replace") as log:
        for line in log:
            match = LINE.match(line)
            if match:
                level, logger, text = match[2], match[3], match[4]
                sources[(level, logger[-40:])] += 1
                if level in ("INFO", "DEBUG"):
                    continue
                key = (level, logger[-34:], IDENTIFIER.sub("<id>", re.sub(r"\d+", "#", text))[:70])
            elif TRACE.match(line):
                text = line.strip()
                key = ("TRACE", "", re.sub(r"\d+", "#", text)[:110])
            else:
                continue
            kinds[key] += 1
            examples.setdefault(key, text[:args.width])
    print("Most lines:", sources.most_common(5))
    print("Kinds of warnings and errors:", len(kinds))
    for key, count in sorted(kinds.items(), key=lambda item: (not own.search(examples[item[0]] + item[0][1]), SEVERITY[item[0][0]], -item[1])):
        print(f"{count:6} {key[0]:5} {key[1]:34} {examples[key]}")


if __name__ == "__main__":
    main()
