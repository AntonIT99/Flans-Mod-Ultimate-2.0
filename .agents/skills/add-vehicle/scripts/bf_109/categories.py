"""Writes the categories of the Bf 109, its guns and its ammunition from the tables in definitions.py, so that both always say the same.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/bf_109/categories.py
Categories that exist are written again, items are added to categories of other packs where the same aircraft or bomb is already there.
"""
import json
import re
from pathlib import Path

from definitions import BELTS, PLANES, WINGS, family_of

CONFIG = Path("src/main/resources/config")
SERVICE = {"a0": ("1937", "~1939"), "b1": ("1937", "~1941"), "b2": ("1937", "~1941"), "c1": ("1938", "~1941"), "d1": ("1938", "~1942"), "e1": ("1939", "~1942"), "e3": ("1939", "1949"),
           "e4": ("1940", "~1943"), "e5": ("1940", "~1942"), "e6": ("1940", "~1942"), "e7": ("1940-08", "~1943"), "e8": ("1940", "~1942"), "e9": ("1940", "~1943"), "f1": ("1940", "~1942"),
           "f2": ("1940-10", "~1943"), "f3": ("1941", "~1943"), "f4": ("1941-05", "~1944"), "f5": ("1941", "~1943"), "f6": ("1941", "~1943"), "g1": ("1942-02", "~1944"), "g2": ("1942-05", "1945-05"),
           "g3": ("1943-01", "~1944"), "g4": ("1942", "1945-05"), "g5": ("1943", "1945-05"), "g6": ("1943", "1945-05"), "g6u4": ("1943", "1945-05"), "g6as": ("1944", "1945-05"),
           "g8": ("1943", "1945-05"), "g10": ("1944-10", "1945-05"), "g10u4": ("1944-10", "1945-05"), "g12": ("1943-12", "1945-05"), "g14": ("1944-07", "1945-05"), "g14u4": ("1944-07", "1945-05"),
           "g14as": ("1944-07", "1945-05"), "h1": ("1943", "~1944"), "k4": ("1944-08", "1945-05")}
# the same aircraft is already in these categories, with items of other packs
SHARED = {"e3": "Messerschmitt Bf 109 E-3", "g6": "Messerschmitt Bf 109 G-6", "g10": "Messerschmitt Bf 109 G-10"}


def natural(text):
    return [int(t) if t.isdigit() else t for t in re.split(r"(\d+)", text.lower())]


class Categories:
    """Changes single blocks of a category file and leaves every other line alone."""

    def __init__(self, name):
        self.path = CONFIG / f"{name}_categories.json"
        raw = self.path.read_bytes().decode("utf8")
        self.end = "\r\n" if "\r\n" in raw else "\n"
        self.text = raw.replace("\r\n", "\n")

    def span(self, name):
        start = self.text.find(f"\n    {json.dumps(name, ensure_ascii=False)}: {{\n")
        return None if start < 0 else (start + 1, self.text.index("\n    }", start) + 6)

    def block(self, name, data):
        body = json.dumps({name: data}, indent=4, ensure_ascii=False)
        return body[2:-2]

    def put(self, name, data, after=None):
        """Writes a category, a new one behind `after` or behind the last of its name's relatives that sorts before it."""
        at = self.span(name)
        if at:
            self.text = self.text[:at[0]] + self.block(name, data) + self.text[at[1]:]
            return
        end = self.span(after)[1]
        comma = self.text[end] == ","
        self.text = self.text[:end] + ",\n\n" + self.block(name, data) + ("," if comma else "") + self.text[end + comma:]

    def change(self, name, properties=None, items=()):
        at = self.span(name)
        data = json.loads("{" + self.text[at[0]:at[1]] + "}")[name]
        data["properties"].update(properties or {})
        data["items"] += [i for i in items if i not in data["items"]]
        self.put(name, data)

    def save(self):
        json.loads(self.text)
        self.path.write_bytes(self.text.replace("\n", self.end).encode("utf8"))


def planes():
    c = Categories("plane")
    for kind, (designation, mass, power, dry, speed, climb, *_) in PLANES.items():
        span, area = WINGS[family_of(kind)]
        p = {"IssueDate": SERVICE[kind][0], "RetirementDate": SERVICE[kind][1], "RealTurnRateDegPerSec": round(265.2 / span, 2), "RealMassKg": mass, "RealEnginePowerPS": power}
        if dry:
            p |= {"RealDryPowerPS": dry, "HasAfterBurner": "true", "AfterBurnFuelPenalty": 1.3 if power >= 1800 else 1.2}
        p |= {"RealMaxSpeedKmh": speed, "RealWingSpanM": span, "RealWingAreaM2": area, "RealClimbRateMs": climb, "ReadWeaponsFromGunTypes": "true", "UseRealisticVehicleHealth": "true"}
        item = f"wolffgermany_bf109{kind}"
        if kind in SHARED:
            c.change(SHARED[kind], p, [item])
            continue
        name = f"Messerschmitt Bf 109 {designation}"
        relatives = re.findall(r'\n    "(Messerschmitt Bf 109 [A-Z]-\d[^"]*)": \{', c.text)
        before = [r for r in relatives if natural(r) < natural(name)]
        c.put(name, {"properties": p, "items": [item]}, max(before, key=natural) if before else FIRST(c))
    c.save()


def FIRST(c):
    """The category in front of the first Bf 109."""
    return re.findall(r'\n    "([^"\n]+)": \{\n', c.text[:c.text.index('\n    "Messerschmitt Bf 109 ')] + "\n")[-1]


COMMON = {"CounterRecoilForce": .8, "CounterRecoilForceSneaking": .7, "CounterRecoilForceProne": .49, "CounterRecoilForceSprinting": .9, "DecreaseRecoil": 0, "DecreaseRecoilYaw": 0,
          "RecoilSneakingMultiplier": .75, "RecoilSneakingMultiplierYaw": .65, "RecoilWalkingMultiplier": 1.15, "RecoilWalkingMultiplierYaw": 1.1, "RecoilSprintingMultiplier": 1.35,
          "RecoilSprintingMultiplierYaw": 1.2}
# carried by hand, recoil from calculate_recoil.py: category, behind, item, issue, retirement, recoil, m/s, rounds per minute, reload in ticks, dispersion
CARRIED = [("MG 17 (carried)", "MG 17", "maschinengewehr17", "~1934", "1945-05", 3.6, 895, 1200, 110, .22), ("MG 131 (carried)", "MG 131", "maschinengewehr131", "1940", "1945-05", 6.0, 750, 900, 120, .23),
           ("MG 151/15 (carried)", "MG 151/15", "maschinengewehr151", "1940", "1945", 10.0, 850, 740, 130, .3),
           ("MG 151/20 (carried)", "MG 151/20", "maschinengewehr151_20", "1940", "1945", 10.4, 725, 750, 130, .25),
           ("MG FF (carried)", "MG 151/20 (carried)", "maschinengewehrff", "~1936", "1945-05", 12.5, 600, 540, 120, .3), ("MG FF/M (carried)", "MG FF/M", "maschinengewehrffm", "1940", "1945-05", 11.4, 640, 530, 120, .3)]


def guns():
    c = Categories("gun")
    for name, after, item, issue, retirement, recoil, velocity, rate, reload, dispersion in CARRIED:
        c.put(name, {"properties": {"IssueDate": issue, "RetirementDate": retirement, "Recoil": recoil, "RecoilYaw": 0, "RandomRecoilRange": round(recoil * .1, 3), "RandomRecoilYawRange": round(recoil * .4, 3),
                                    **COMMON, "TacticalReloadMultiplier": 1.0, "MuzzleVelocity": velocity, "RoundsPerMin": rate, "ReloadTime": reload, "Dispersion": dispersion}, "items": [item]}, after)
    c.change("30mm MK 108 Cannon", items=["wolffgermany_mk108"])
    c.save()


# category, behind, belts
MIXED = [("7.92x57mm Mauser aircraft belt", "7.92x57mm Mauser s.S.-Patrone", ("WolffGermany_Belt_German79mmMG17",)),
         ("13x64mmB MG 131 mixed belt", "13x64mmB MG 131", ("WolffGermany_Box_German13mmMG131", "WolffGermany_Belt_German13mmMG131")),
         ("15x96mm Mauser belt", "15x96mm Mauser", ("WolffGermany_Box_German15mmMG151", "WolffGermany_Belt_German15mmMG151")),
         ("20x80mmRB MG FF/M mixed drum", "20x80mmRB MG FF", ("WolffGermany_Drum_German20mmMGFFM",)), ("20x80mmRB MG FF mixed drum", "20x80mmRB MG FF", ("WolffGermany_Drum_German20mmMGFF",)),
         ("20x82mm mixed belt", "20x82mm", ("WolffGermany_Box_German20mmMG151", "WolffGermany_Belt_German20mmMG151")), ("30x90mmRB MK 108 belt", "30x90mmRB MK 108", ("WolffGermany_Belt_German30mmMK108",))]


def ammunition():
    c = Categories("bullet")
    for name, after, belts in MIXED:
        rounds = [" ".join(f"{v:g}" if isinstance(v, (int, float)) else v.replace(" ", "_") for v in r if v != "") for r in BELTS[belts[0]][6]]
        c.put(name, {"properties": {"AddRound": rounds, "FallSpeed": 1.0, **({"FlakParticles": 0} if "79mm" in belts[0] else {})}, "propertyModes": {"AddRound": "replace"}, "items": [b.lower() for b in belts]}, after)
    c.change("SC 50 General-Purpose Bomb", items=["wolffgermany_bomb_sc50"])
    c.change("SC 250 General-Purpose Bomb", items=["wolffgermany_bomb_sc250"])
    c.change("210mm Werfer-Granate 21", items=["wolffgermany_rocket_wurfgranate42"])
    c.save()


if __name__ == "__main__":
    planes()
    guns()
    ammunition()
