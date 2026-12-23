#!/usr/bin/env python3
"""Write a datapack that shows guns, vehicles, planes and mechas of every pack in turn, without any input.

Usage: make_tour.py <minecraft version> <world folder of a test copy> [--guns 4] [--craft 1] [--seconds 5] [--only name,...]

Run it from the repository root after building the JARs and before the world is opened. The player becomes a
spectator above a platform at y 200. Each stage is announced as "fmu stage N" in the log; the tour repeats.
"""
import argparse
import glob
import json
import os
import re
import shutil
import zipfile

DEFINITION = re.compile(r"flans_content/([^/]+)/(?:.*/)?(guns|vehicles|planes|mechas)/[^/]+\.txt$")
ENTITIES = {"vehicles": "vehicle", "planes": "plane", "mechas": "mecha"}
GUNS_PER_STAGE, GUN_COLUMNS, CRAFT_PER_STAGE = 30, 6, 9


def key(text, name):
    match = re.search(rf"(?im)^\s*{name}\s+(\S+)", text)
    return match[1] if match else None


def item_id(short):
    """Same cleaning as ResourceUtils.sanitize; a second item with the same id is not covered."""
    return re.sub(r"[^a-z0-9._-]", "_", re.sub(r'[<>:"/\\|?*]', "", short.lower()))


def read_packs(version, only):
    packs = {}
    for jar in sorted(glob.glob(f"versions/{version}/build/libs/*.jar")):
        with zipfile.ZipFile(jar) as archive:
            for name in sorted(set(archive.namelist())):
                match = DEFINITION.match(name)
                if not match:
                    continue
                text = archive.read(name).decode("utf-8", "replace")
                short = key(text, "ShortName")
                if short and key(text, "Model") and (not only or only & {match[1], item_id(short)}):
                    packs.setdefault((os.path.basename(jar), match[1]), {}).setdefault(match[2], set()).add(item_id(short))
    return packs


def pick(items, count):
    items = sorted(items)
    step = max(1, len(items) / max(1, count))
    return [items[int(i * step)] for i in range(min(count, len(items)))]


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("version")
    parser.add_argument("world")
    parser.add_argument("--guns", type=int, default=4, help="guns per pack")
    parser.add_argument("--craft", type=int, default=1, help="vehicles, planes and mechas each per pack")
    parser.add_argument("--seconds", type=int, default=5, help="length of a stage")
    parser.add_argument("--only", default="", help="show only these packs or items, separated by commas; raise --guns and --craft to see all of them")
    args = parser.parse_args()
    if not os.path.isfile(os.path.join(args.world, "level.dat")):
        parser.error("not a world folder")

    old = args.version == "1.20.1"
    functions_name = "functions" if old else "function"
    count = "Count:1b" if old else "count:1"
    out = os.path.join(args.world, "datapacks", "fmu_tour")
    shutil.rmtree(out, ignore_errors=True)
    functions = os.path.join(out, "data", "fmu", functions_name)
    tags = os.path.join(out, "data", "minecraft", "tags", functions_name)
    os.makedirs(tags)

    def write(name, lines):
        path = os.path.join(functions, *name.split("/")) + ".mcfunction"
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w", encoding="utf-8", newline="\n") as file:
            file.write("\n".join(lines) + "\n")

    guns, craft = [], []
    for _, kinds in sorted(read_packs(args.version, set(filter(None, args.only.lower().split(",")))).items()):
        guns += pick(kinds.get("guns", ()), args.guns)
        for kind, entity in ENTITIES.items():
            craft += [(entity, short) for short in pick(kinds.get(kind, ()), args.craft)]

    # One function per object: an unknown item then fails alone, with its own line in the log.
    stages = []
    for start in range(0, len(guns), GUNS_PER_STAGE):
        calls = []
        for i, short in enumerate(guns[start:start + GUNS_PER_STAGE]):
            x, y = (i % GUN_COLUMNS - (GUN_COLUMNS - 1) / 2) * 3.2, 203 + i // GUN_COLUMNS * 1.5
            calls.append(f"g/{start + i}")
            write(calls[-1], [f'summon item_display {x:.2f} {y:.2f} 12 {{Tags:["fmu"],item_display:"thirdperson_righthand",brightness:{{sky:15,block:15}},'
                              f'transformation:{{left_rotation:[0f,0.7071f,0f,0.7071f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[1.6f,1.6f,1.6f]}},'
                              f'item:{{id:"flansmod:{short}",{count}}}}}'])
        stages.append((calls, "0 205.5 0 0 0"))
    for start in range(0, len(craft), CRAFT_PER_STAGE):
        calls = []
        for i, (entity, short) in enumerate(craft[start:start + CRAFT_PER_STAGE]):
            calls.append(f"v/{start + i}")
            write(calls[-1], [f'summon flansmodultimate:{entity} {(i % 3 - 1) * 16} 201 {20 + i // 3 * 20} {{Tags:["fmu"],driveable_type:"{short}",Type:"{short}"}}'])
        stages.append((calls, "0 211 0 0 18"))

    ticks = args.seconds * 20
    tick = ["scoreboard players add t fmu 1",
            "execute if score t fmu matches -150 run gamemode spectator @a",
            "execute if score t fmu matches -150 run tp @a 0 211 0 0 18",
            "execute if score t fmu matches -60 run fill -40 200 0 40 200 60 minecraft:light_gray_concrete"]
    for number, (calls, view) in enumerate(stages):
        write(f"stage/{number}", ["kill @e[tag=fmu]", "kill @e[type=item]"] + [f"function fmu:{call}" for call in calls] + [f"say fmu stage {number}"])
        tick.append(f"execute if score t fmu matches {number * ticks} run function fmu:stage/{number}")
        tick.append(f"execute if score t fmu matches {number * ticks}..{(number + 1) * ticks - 1} run tp @a {view}")
    tick.append(f"execute if score t fmu matches {len(stages) * ticks}.. run scoreboard players set t fmu -1")
    write("tick", tick)
    write("load", ["scoreboard objectives add fmu dummy", "scoreboard players set t fmu -200", "time set noon", "weather clear",
                   "gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule doMobSpawning false"])
    for tag in ("load", "tick"):
        with open(os.path.join(tags, tag + ".json"), "w", encoding="utf-8") as file:
            json.dump({"values": [f"fmu:{tag}"]}, file)
    with open(os.path.join(out, "pack.mcmeta"), "w", encoding="utf-8") as file:
        json.dump({"pack": {"pack_format": 15 if old else 48, "description": "Flan's Mod model tour"}}, file)
    print(f"{len(guns)} guns and {len(craft)} craft in {len(stages)} stages of {args.seconds} s")


if __name__ == "__main__":
    main()
