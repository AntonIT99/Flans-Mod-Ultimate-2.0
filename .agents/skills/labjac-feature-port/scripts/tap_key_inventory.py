"""List the content-pack keys a pack authors that the target sources never name.

Usage: python3 -I tap_key_inventory.py <pack.zip> <output.tsv> [target_src] [reference_src]

Defaults: target_src is the repository's src/main/java and reference_src the Labjac fork,
both resolved from this script's location. Each output row is
  files  occurrences  type_folder  key  in_reference  target_prefix_hint
sorted by file count. A row only means no string literal matches the key (case-insensitive);
readers that build key names at run time, aliases and category values still need checking.
"""
import collections
import pathlib
import re
import sys
import zipfile

HERE = pathlib.Path(__file__).resolve().parent
REPO = HERE.parents[3]
KEY = re.compile(r"^[A-Za-z][A-Za-z0-9_]*$")
LITERAL = re.compile(r'"([A-Za-z][A-Za-z0-9_]*)"')


def decode(raw):
    try:
        return raw.decode("utf-8-sig")
    except UnicodeDecodeError:
        return raw.decode("cp1252")


def literals(root):
    found = set()
    for path in root.rglob("*.java"):
        for match in LITERAL.finditer(path.read_text(encoding="utf-8", errors="replace")):
            found.add(match.group(1).lower())
    return found


def main():
    if len(sys.argv) < 3:
        sys.exit(__doc__)
    pack = zipfile.ZipFile(sys.argv[1])
    target = pathlib.Path(sys.argv[3]) if len(sys.argv) > 3 else REPO / "src/main/java"
    reference = pathlib.Path(sys.argv[4]) if len(sys.argv) > 4 else REPO.parent / "Flan's Mod Sources/Mr-Monorisu-Brazila-master/src/main/java"

    occurrences = collections.Counter()
    files = collections.defaultdict(set)
    spelling = {}
    for name in pack.namelist():
        parts = name.split("/")
        if len(parts) < 2 or not name.lower().endswith(".txt"):
            continue
        lines = decode(pack.read(name)).splitlines()
        skip = set()
        for index, line in enumerate(lines):
            stripped = line.strip()
            if not stripped or stripped.startswith("//") or index in skip:
                continue
            key = stripped.split(None, 1)[0]
            # Recipe shape lines follow their key and are not keys themselves.
            if key.lower() == "recipe":
                skip.update(range(index + 1, index + 4))
            if not KEY.match(key):
                continue
            pair = (parts[0], key.lower())
            occurrences[pair] += 1
            files[pair].add(name)
            spelling.setdefault(pair, key)

    ours = literals(target)
    theirs = literals(reference) if reference.exists() else set()
    prefixes = sorted((literal for literal in ours if len(literal) >= 5), key=len, reverse=True)
    rows = []
    for pair, count in occurrences.items():
        folder, key = pair
        if key in ours:
            continue
        hint = next((prefix for prefix in prefixes if key.startswith(prefix)), "")
        rows.append((len(files[pair]), count, folder, spelling[pair], key in theirs, hint))
    rows.sort(key=lambda row: (-row[0], -row[1]))
    with open(sys.argv[2], "w", encoding="utf-8") as out:
        out.write("files\toccurrences\ttype_folder\tkey\tin_reference\ttarget_prefix_hint\n")
        for row in rows:
            out.write("%d\t%d\t%s\t%s\t%s\t%s\n" % row)
    print(f"{len(occurrences)} (folder, key) pairs; {len(rows)} without a target literal; written to {sys.argv[2]}")


if __name__ == "__main__":
    main()
