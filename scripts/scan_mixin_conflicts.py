#!/usr/bin/env python3
"""Finds mixin hooks of other mods that touch the same places as ours, without starting the game.

    python scripts/scan_mixin_conflicts.py fetch 1.20.1 --count 100
    python scripts/scan_mixin_conflicts.py scan 1.20.1 [--mods <folder or JAR> ...] [--ours <JAR or folder> ...]

`fetch` downloads the most popular mods from Modrinth into a cache outside the repository. `scan` reads that cache, or the
folders given with --mods, and never changes them. It compares annotations only, so a hit is a place to check, not a proven bug.
Our side is the compiled output of the version (compile first), or what --ours names. See docs/game-testing.md.
"""
import argparse
import concurrent.futures
import hashlib
import io
import json
import re
import struct
import sys
import urllib.parse
import urllib.request
import zipfile
from collections import defaultdict
from dataclasses import dataclass, field
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CACHE = Path.home() / ".cache" / "fmu-mixin-scan"
LOADERS = {"1.20.1": "forge", "1.21.1": "neoforge"}
OUR_MODULES = ("main", "npcs")
OUR_MODS = re.compile(r"flansmod|wolffsmodnpcs")
INDEX = "current.json"
API = "https://api.modrinth.com/v2"
AGENT = {"User-Agent": "mixin-conflict-scan"}

INJECTORS = {"Inject", "Redirect", "ModifyConstant", "ModifyArg", "ModifyArgs", "ModifyVariable", "WrapOperation", "WrapWithCondition", "WrapMethod",
             "ModifyExpressionValue", "ModifyReturnValue", "ModifyReceiver", "Overwrite"}
# Mixin lets only one mod have these on a call or constant.
EXCLUSIVE = {"Redirect", "ModifyConstant"}
# InjectionPoint.checkPriority of these always allows another mod's overwritten method.
ENDS = {"HEAD", "RETURN", "TAIL"}
# These can change what a call or method returns, so two of them may disagree.
DECIDING = {"Redirect", "WrapOperation", "WrapWithCondition", "ModifyExpressionValue", "ModifyReturnValue", "WrapMethod", "ModifyConstant", "Overwrite"}
CRASH, REVIEW, SHARED = "crash", "review", "shared"


# --- class files -------------------------------------------------------------------------------------------------------

class ClassFile:
    """The annotations of a class and its methods, which is all of a mixin the scan needs."""

    def __init__(self, data):
        self.data = data
        self.pos = 8
        self.pool = self._pool()
        _, this, _ = self._read(">HHH")
        self.name = self.pool[self.pool[this]]
        interfaces = self._read(">H")[0]
        self.pos += 2 * interfaces
        for _ in range(self._read(">H")[0]):
            self._member()
        self.methods = [self._member() for _ in range(self._read(">H")[0])]
        self.annotations = self._attributes()

    def _read(self, layout):
        values = struct.unpack_from(layout, self.data, self.pos)
        self.pos += struct.calcsize(layout)
        return values

    def _pool(self):
        count = self._read(">H")[0]
        pool = [None] * count
        index = 1
        while index < count:
            tag = self._read(">B")[0]
            if tag == 1:
                length = self._read(">H")[0]
                pool[index] = self.data[self.pos:self.pos + length].decode("utf-8", "replace")
                self.pos += length
            elif tag in (3, 4):
                pool[index] = self._read(">i" if tag == 3 else ">f")[0]
            elif tag in (5, 6):
                pool[index] = self._read(">q" if tag == 5 else ">d")[0]
                index += 1
            elif tag in (7, 8, 16, 19, 20):
                pool[index] = self._read(">H")[0]
            elif tag == 15:
                self.pos += 3
            else:
                self.pos += 4
            index += 1
        return pool

    def _member(self):
        _, name, desc = self._read(">HHH")
        return self.pool[name], self.pool[desc], self._attributes()

    def _attributes(self):
        found = []
        for _ in range(self._read(">H")[0]):
            name, length = self._read(">HI")
            end = self.pos + length
            if self.pool[name] in ("RuntimeVisibleAnnotations", "RuntimeInvisibleAnnotations"):
                found += [self._annotation() for _ in range(self._read(">H")[0])]
            self.pos = end
        return found

    def _annotation(self):
        kind, pairs = self._read(">HH")
        values = {}
        for _ in range(pairs):
            key = self.pool[self._read(">H")[0]]
            values[key] = self._value()
        return self.pool[kind].rstrip(";").rsplit("/", 1)[-1].rsplit("$", 1)[-1], values

    def _value(self):
        tag = chr(self._read(">B")[0])
        if tag == "e":
            return self.pool[self._read(">HH")[1]]
        if tag == "@":
            return self._annotation()
        if tag == "[":
            return [self._value() for _ in range(self._read(">H")[0])]
        return self.pool[self._read(">H")[0]]


# --- names -------------------------------------------------------------------------------------------------------------

def load_names(path):
    """Production names of 1.20.1 (m_123_, f_123_) to Mojang names, from the file ModDevGradle writes."""
    names = {}
    if path.is_file():
        for line in path.read_text(encoding="utf-8").splitlines():
            parts = line.split()
            if re.fullmatch(r"[mf]_\d+_", parts[-1]):
                names[parts[-1]] = parts[0]
    return names


@dataclass(frozen=True)
class Member:
    """A method or field as a mixin names it. Empty parts were not given and match everything."""
    owner: str
    name: str
    desc: str

    def matches(self, other):
        return all(not a or not b or a == b for a, b in ((self.owner, other.owner), (self.name, other.name), (self.desc, other.desc)))

    def __str__(self):
        return (self.owner.rsplit("/", 1)[-1] + "." if self.owner else "") + (self.name or "*")


def parse_member(text, names):
    text = re.sub(r"\s", "", text)
    if text.startswith("/") or text.startswith("@"):
        return Member("", "", "")
    owner, desc = "", ""
    head, bracket, tail = text.partition("(")
    if bracket:
        desc = bracket + tail
    elif ":" in head:
        head, _, desc = head.partition(":")
    if head.startswith("L") and ";" in head:
        owner, _, head = head[1:].partition(";")
    elif "." in head:
        owner, _, head = head.rpartition(".")
        owner = owner.replace(".", "/")
    head = re.sub(r"(\{[\d,]*\}|\*|\+)$", "", head)
    return Member(owner, names.get(head, head), desc)


# --- mods --------------------------------------------------------------------------------------------------------------

@dataclass(frozen=True)
class Hook:
    mod: str
    mixin: str
    handler: str
    kind: str
    target: str
    method: Member
    point: str
    call: Member
    constant: str
    ordinal: int
    priority: int
    required: bool
    cancels: bool
    optional: bool

    def decides(self):
        return self.kind in DECIDING or self.cancels

    def place(self):
        return self.point + (" " + str(self.call) if self.call.name else "") + (" " + self.constant if self.constant else "")


@dataclass
class Mod:
    name: str
    hooks: list = field(default_factory=list)
    transformers: list = field(default_factory=list)
    problems: list = field(default_factory=list)
    mixins: int = 0


class Files:
    """The entries of a JAR, or of compiled output folders laid over each other."""

    def __init__(self, source):
        self.zip = zipfile.ZipFile(source) if not isinstance(source, list) else None
        self.roots = source if isinstance(source, list) else []
        self.names = set(self.zip.namelist()) if self.zip else set()

    def read(self, name):
        if self.zip:
            return self.zip.read(name) if name in self.names else None
        return next((root.joinpath(name).read_bytes() for root in self.roots if root.joinpath(name).is_file()), None)

    def text(self, name):
        data = self.read(name)
        return data.decode("utf-8-sig", "replace") if data else ""

    def configs(self):
        found = set()
        # A long manifest line continues on the next one, which starts with a space.
        manifest = re.sub(r"\r?\n ", "", self.text("META-INF/MANIFEST.MF"))
        for line in re.findall(r"(?mi)^MixinConfigs:(.*)$", manifest):
            found.update(name.strip() for name in line.split(",") if name.strip())
        for toml in ("META-INF/neoforge.mods.toml", "META-INF/mods.toml"):
            found.update(re.findall(r"(?ms)^\s*\[\[mixins\]\][^\[]*?^\s*config\s*=\s*[\"']([^\"']+)", self.text(toml)))
        for root in self.roots:
            found.update(path.name for path in root.glob("*mixins.json"))
        return sorted(found)


def as_list(value):
    return value if isinstance(value, list) else [] if value is None else [value]


def lenient_json(text):
    try:
        return json.loads(text, strict=False)
    except json.JSONDecodeError:
        text = re.sub(r'("(?:\\.|[^"\\])*")|//[^\n]*|/\*.*?\*/', lambda match: match.group(1) or "", text, flags=re.S)
        return json.loads(re.sub(r",(\s*[\]}])", r"\1", text), strict=False)


def read_mixin(files, mod, path, config, refmap, names):
    data = files.read(path + ".class")
    if data is None:
        return
    mixin = ClassFile(data)
    mod.mixins += 1
    declared = next((values for kind, values in mixin.annotations if kind == "Mixin"), None)
    if declared is None:
        return
    resolved = refmap.get("mappings", {}).get(path, {})
    member = lambda text: parse_member(resolved.get(text, text), names)
    targets = [name[1:-1] for name in as_list(declared.get("value"))]
    targets += [resolved.get(name, name).replace(".", "/") for name in as_list(declared.get("targets"))]
    priority = declared.get("priority", config.get("mixinPriority", config.get("priority", 1000)))
    default = (config.get("injectors") or {}).get("defaultRequire", 0)
    for name, desc, annotations in mixin.methods:
        for kind, values in annotations:
            if kind not in INJECTORS:
                continue
            if kind == "Overwrite":
                methods, points = {Member("", names.get(name, name), desc)}, [("BODY", {})]
            else:
                methods = {member(text) for text in as_list(values.get("method"))} or {Member("", "", "")}
                points = [(at.get("value", ""), at) for _, at in as_list(values.get("at"))]
                points += [("CONSTANT", constant) for _, constant in as_list(values.get("constant"))]
                points = points or [("CONSTANT" if kind == "ModifyConstant" else "METHOD", {})]
            required = values.get("require", -1)
            for point, at in points:
                # An @At("CONSTANT") names its constant in args, a @Constant in a value of its own.
                constant = " ".join(sorted(f"{key}={value}" for key, value in at.items() if key.endswith("Value"))) if point == "CONSTANT" else ""
                constant = constant or (" ".join(as_list(at.get("args"))) if point == "CONSTANT" else "")
                point = {"INVOKE_ASSIGN": "INVOKE", "INVOKE_STRING": "INVOKE"}.get(point, point)
                call = member(at["target"]) if at.get("target") else Member("", "", "")
                for target in targets:
                    for method in methods:
                        mod.hooks.append(Hook(mod.name, path.rsplit("/", 1)[-1], name, kind, target, method, point, call, constant, at.get("ordinal", -1), priority,
                                              (default if required < 0 else required) > 0, bool(values.get("cancellable")),
                                              "plugin" in config or not config.get("required", False)))


def read_mod(files, label, names):
    mod = Mod(label)
    for name in files.configs():
        text = files.text(name)
        if not text:
            continue
        try:
            config = lenient_json(text)
            refmap = lenient_json(files.text(config["refmap"]) or "{}") if config.get("refmap") else {}
        except (json.JSONDecodeError, AttributeError) as error:
            mod.problems.append(f"{name}: {error}")
            continue
        package = config.get("package", "").replace(".", "/")
        for side in ("mixins", "client", "server"):
            for mixin in config.get(side) or []:
                path = package + "/" + mixin.replace(".", "/")
                try:
                    read_mixin(files, mod, path, config, refmap, names)
                except (struct.error, IndexError, TypeError, KeyError, ValueError) as error:
                    mod.problems.append(f"{path}: {error!r}")
    for name in sorted(files.names):
        # JavaScript coremods and transformers in Java change classes without mixins, so only their text can be searched.
        if name.endswith(".js") and "coremods.json" in "".join(files.names):
            mod.transformers.append((name, files.text(name).replace(".", "/")))
        elif name == "META-INF/services/cpw.mods.modlauncher.api.ITransformationService":
            mod.transformers.append((name, ""))
    return mod


def mod_label(files, fallback):
    for toml in ("META-INF/neoforge.mods.toml", "META-INF/mods.toml"):
        text = files.text(toml)
        block = text.partition("[[mods]]")[2]
        found = re.search(r"(?m)^\s*modId\s*=\s*[\"']([^\"']+)", block)
        if found:
            title = re.search(r"(?m)^\s*displayName\s*=\s*([\"'])(.+?)\1", block)
            return found.group(1), f"{title.group(2).strip() if title else found.group(1)} ({fallback})"
    return "", fallback


def read_jar(source, names):
    """All mods of a JAR, with those bundled inside it."""
    path, data, label = source
    mods = []
    try:
        files = Files(io.BytesIO(data) if data else path)
    except (zipfile.BadZipFile, OSError) as error:
        return [Mod(label, problems=[f"not readable: {error}"])]
    identity, title = mod_label(files, label)
    if not OUR_MODS.search(identity):
        mods.append(read_mod(files, title, names))
        for name in sorted(files.names):
            if name.endswith(".jar") and name.startswith("META-INF/"):
                mods += read_jar((None, files.read(name), f"{name.rsplit('/', 1)[-1]} in {label}"), names)
    return mods


# --- comparison --------------------------------------------------------------------------------------------------------

def loses_to_overwrite(hook, overwrite):
    return hook.kind not in ("Overwrite", "WrapMethod") and hook.point not in ENDS | {"METHOD"} and hook.priority <= overwrite.priority


def compare(ours, other):
    """The effect of two hooks on each other as (level, reason), or None when they do not meet."""
    if ours.target != other.target or not ours.method.matches(other.method):
        return None
    if other.kind == "Overwrite" or ours.kind == "Overwrite":
        if other.kind == ours.kind:
            return CRASH if ours.priority == other.priority else REVIEW, "both replace the whole method"
        hook, overwrite = (ours, other) if other.kind == "Overwrite" else (other, ours)
        if loses_to_overwrite(hook, overwrite):
            return CRASH, f"{'ours' if hook is ours else 'theirs'} cannot hook into the replaced method"
        return REVIEW, "hooks into a replaced method, so the hooked code may be gone"
    same = ours.point == other.point and ours.call.matches(other.call) and (ours.constant == other.constant or not ours.constant or not other.constant)
    # A hook without a target means every place of its kind, which is too vague to compare with a named one.
    if same and bool(ours.call.name or ours.call.owner) != bool(other.call.name or other.call.owner):
        same = False
    if same and min(ours.ordinal, other.ordinal) >= 0 and ours.ordinal != other.ordinal:
        same = False
    if same and ours.kind in EXCLUSIVE and other.kind == ours.kind:
        # The higher priority wins; with equal ones the load order decides, so either side can lose.
        losers = [hook for hook, rival in ((ours, other), (other, ours)) if hook.priority <= rival.priority]
        failing = [hook for hook in losers if hook.required or hook.kind == "ModifyConstant"]
        if failing:
            return CRASH, "only one can have this place; " + " or ".join("ours" if hook is ours else "theirs" for hook in failing) + " fails"
        return REVIEW, "only one can have this place; the other is skipped"
    if same and ours.point not in ENDS and ours.decides() and other.decides():
        return REVIEW, "both decide the same place"
    if ours.decides() and other.decides() and {ours.point, other.point} <= ENDS | {"METHOD"}:
        return REVIEW, "both can change the result of the method"
    return SHARED, "same method"


def find_hits(ours, mods):
    by_target = defaultdict(list)
    for hook in ours:
        by_target[hook.target].append(hook)
    hits = {}
    for mod in mods:
        for other in mod.hooks:
            for hook in by_target.get(other.target, ()):
                result = compare(hook, other)
                if result:
                    # Several names or points of one hook are still one hit; the worst counts.
                    key = (mod.name, hook.mixin, hook.handler, other.mixin, other.handler)
                    if key not in hits or (CRASH, REVIEW, SHARED).index(result[0]) < (CRASH, REVIEW, SHARED).index(hits[key][0][0]):
                        hits[key] = result, hook, other
        for name, text in mod.transformers:
            for target in by_target:
                if target in text:
                    hits[(mod.name, target, name)] = (REVIEW, "changed by a coremod, read it"), by_target[target][0], None
    return hits


# --- commands ----------------------------------------------------------------------------------------------------------

def get(url):
    with urllib.request.urlopen(urllib.request.Request(url, headers=AGENT), timeout=120) as response:
        return response.read()


def fetch(arguments):
    loader = LOADERS[arguments.version]
    folder = arguments.cache / arguments.version
    folder.mkdir(parents=True, exist_ok=True)
    facets = json.dumps([["project_type:mod"], [f"categories:{loader}"], [f"versions:{arguments.version}"]])
    query = urllib.parse.urlencode({"limit": min(arguments.count, 100), "index": "downloads", "facets": facets})
    projects = json.loads(get(f"{API}/search?{query}"))["hits"]
    versions = urllib.parse.urlencode({"loaders": json.dumps([loader]), "game_versions": json.dumps([arguments.version])})

    def download(project):
        try:
            releases = json.loads(get(f"{API}/project/{project['project_id']}/version?{versions}"))
            files = releases[0]["files"] if releases else []
            chosen = next((file for file in files if file["primary"]), files[0] if files else None)
            if not chosen or not chosen["filename"].endswith(".jar"):
                return f"{project['slug']}: no JAR for {loader}", None
            target = folder / re.sub(r"[^\w.+-]", "_", chosen["filename"])
            if not target.is_file() or hashlib.sha512(target.read_bytes()).hexdigest() != chosen["hashes"]["sha512"]:
                data = get(chosen["url"])
                if hashlib.sha512(data).hexdigest() != chosen["hashes"]["sha512"]:
                    return f"{project['slug']}: checksum differs", None
                target.write_bytes(data)
            return None, target.name
        except (OSError, KeyError, ValueError) as error:
            return f"{project['slug']}: {error}", None

    with concurrent.futures.ThreadPoolExecutor(6) as pool:
        results = list(pool.map(download, projects))
    kept = sorted({name for _, name in results if name})
    # Older releases stay in the folder, so the scan reads only the names listed here.
    (folder / INDEX).write_text(json.dumps(kept, indent=1), encoding="utf-8")
    print(f"{len(kept)} of {len(projects)} mods for {arguments.version} in {folder}")
    for problem, _ in results:
        if problem:
            print("  skipped", problem)


def our_files(version, given):
    if given:
        return [Files(path if path.is_file() else [path]) for path in given]
    build = ROOT / "versions" / version / "build"
    return [Files([build / "classes/java" / module, build / "resources" / module]) for module in OUR_MODULES]


def scan(arguments):
    names = load_names(ROOT / "versions/1.20.1/build/moddev/artifacts/namedToIntermediate.tsrg") if arguments.version == "1.20.1" else {}
    ours = [read_mod(files, "ours", names) for files in our_files(arguments.version, arguments.ours)]
    hooks = [hook for mod in ours for hook in mod.hooks]
    if not hooks or any(mod.problems for mod in ours):
        sys.exit(f"Our mixins could not be read; compile {arguments.version} first. {[mod.problems for mod in ours]}")
    jars = []
    for source in arguments.mods or [arguments.cache / arguments.version]:
        index = source / INDEX
        listed = [source / name for name in json.loads(index.read_text(encoding="utf-8"))] if index.is_file() else sorted(source.glob("*.jar"))
        jars += [source] if source.is_file() else listed
    if not jars:
        sys.exit("No JARs to scan; run fetch first or give a folder with --mods.")
    with concurrent.futures.ProcessPoolExecutor(min(8, len(jars))) as pool:
        found = pool.map(read_jar, [(jar, None, jar.name) for jar in jars], [names] * len(jars), chunksize=4)
        mods = [mod for part in found for mod in part]
    # Libraries are bundled by many mods, but the game loads each once.
    mods = list({mod.name.partition(" in ")[0]: mod for mod in reversed(mods)}.values())
    report(arguments, hooks, jars, mods, find_hits(hooks, mods))


def describe(hook):
    if hook is None:
        return "coremod"
    flags = "".join([", optional" if not hook.required and hook.kind != "Overwrite" else "", ", cancels" if hook.cancels else "", f", priority {hook.priority}" if hook.priority != 1000 else "",
                     ", may be switched off" if hook.optional and hook.mod != "ours" else ""])
    return f"`{hook.mixin}.{hook.handler}` @{hook.kind} {hook.place()}{flags}"


def report(arguments, hooks, jars, mods, hits):
    lines = [f"# Mixin hooks that meet ours, Minecraft {arguments.version}", "",
             f"{len(jars)} JARs, {len(mods)} mods with bundled ones, {sum(mod.mixins for mod in mods)} mixins, {sum(len(mod.hooks) for mod in mods)} hooks, against {len(hooks)} hooks of ours."]
    counts = {level: sum(result[0] == level for result, _, _ in hits.values()) for level in (CRASH, REVIEW, SHARED)}
    for level, title in ((CRASH, "Can crash"), (REVIEW, "Check by hand"), (SHARED, "Same method, no clash expected")):
        lines += ["", f"## {title}: {counts[level]}"]
        groups = defaultdict(list)
        for key, (result, ours, other) in hits.items():
            if result[0] == level:
                groups[key[0]].append((ours, other, result[1], key))
        for name in sorted(groups):
            lines += ["", f"### {name}", ""]
            if level == SHARED:
                lines.append(", ".join(sorted({f"{ours.target.rsplit('/', 1)[-1]}.{ours.method.name}" for ours, _, _, _ in groups[name]})))
                continue
            for ours, other, reason, key in sorted(groups[name], key=lambda group: (group[0].target, group[0].method.name)):
                lines.append(f"- **{ours.target.rsplit('/', 1)[-1]}{'.' + (ours.method.name or '*') if other else ''}**: {reason}. "
                             f"Ours {describe(ours) if other else 'mixes into this class'}; theirs {describe(other) if other else '`' + key[2] + '`'}")
    services = sorted(mod.name for mod in mods if any(not text for _, text in mod.transformers))
    lines += ["", f"## Not readable: Java transformers that may change any class: {len(services)}", "", ", ".join(services) or "none"]
    problems = [f"- {mod.name}: {problem}" for mod in mods for problem in mod.problems]
    lines += ["", f"## Read errors: {len(problems)}", ""] + problems
    output = arguments.output or ROOT / "reports" / "temp" / f"mixin-conflicts-{arguments.version}.md"
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(lines[2])
    print(f"can crash {counts[CRASH]}, check by hand {counts[REVIEW]}, same method {counts[SHARED]}, read errors {len(problems)}: {output}")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    commands = parser.add_subparsers(dest="command", required=True)
    for name, action in (("fetch", fetch), ("scan", scan)):
        command = commands.add_parser(name)
        command.set_defaults(action=action)
        command.add_argument("version", choices=LOADERS)
        command.add_argument("--cache", type=Path, default=CACHE)
        if name == "fetch":
            command.add_argument("--count", type=int, default=100, help="how many of the most downloaded mods, at most 100")
        else:
            command.add_argument("--mods", type=Path, nargs="+", help="mod folders or JARs instead of the cache")
            command.add_argument("--ours", type=Path, nargs="+", help="JARs or folders of ours instead of the compiled output")
            command.add_argument("--output", type=Path, help="report file, default reports/temp/mixin-conflicts-<version>.md")
    arguments = parser.parse_args()
    arguments.action(arguments)


if __name__ == "__main__":
    main()
