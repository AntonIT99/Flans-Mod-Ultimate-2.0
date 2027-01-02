"""Writes the categories of the Bf 110, its guns and its ammunition from the tables in definitions.py, so that both always say the same.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/bf_110/categories.py
"""
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from definitions import AREA, BELTS, PENALTY, PLANES, SPAN  # noqa: E402
from plane_categories import Categories, natural, rounds_of  # noqa: E402

SERVICE = {"b1": ("1938", "~1940"), "b2": ("1938", "~1940"), "b3": ("1939", "~1942"), "c1": ("1939-01", "~1941"), "c2": ("1940", "~1941"), "c3": ("1940", "~1942"), "c4": ("1940", "~1942"),
           "c4b": ("1940", "~1942"), "c5": ("1940", "~1942"), "c6": ("1940", "~1941"), "c7": ("1940", "~1942"), "d0": ("1940", "~1941"), "d1": ("1940", "~1941"), "d2": ("1940", "~1942"),
           "d3": ("1940", "~1943"), "d4": ("1941", "~1943"), "e1": ("1940-08", "~1943"), "e2": ("1940-10", "~1943"), "e3": ("1941", "~1943"), "f1": ("1941-12", "~1943"), "f2": ("1942", "~1943"),
           "f3": ("1942", "~1944"), "f4": ("1942", "~1944"), "g2": ("1942-05", "~1944"), "g2r3": ("1943", "~1944"), "g3": ("1943", "~1945"), "g4": ("1942", "1945-05")}
# the same aircraft is already in these categories, with items of other packs
SHARED = {"c1": "Messerschmitt Bf 110 C-1/C-2", "c2": "Messerschmitt Bf 110 C-1/C-2", "g2": "Messerschmitt Bf 110 G-2", "g4": "Messerschmitt Bf 110 G-4"}


def planes():
    c = Categories("plane")
    for kind, (designation, mass, power, dry, speed, climb, *_) in PLANES.items():
        p = {"IssueDate": SERVICE[kind][0], "RetirementDate": SERVICE[kind][1], "RealTurnRateDegPerSec": round(265.2 / SPAN, 2), "RealMassKg": mass, "RealEnginePowerPS": power}
        if dry:
            p |= {"RealDryPowerPS": dry, "HasAfterBurner": "true", "AfterBurnFuelPenalty": PENALTY}
        p |= {"RealMaxSpeedKmh": speed, "RealWingSpanM": SPAN, "RealWingAreaM2": AREA, "RealClimbRateMs": climb, "ReadWeaponsFromGunTypes": "true", "UseRealisticVehicleHealth": "true"}
        item = f"wolffgermany_bf110{kind}"
        if kind in SHARED:
            if kind == "c2":  # the category begins with the C-1
                p |= {"IssueDate": SERVICE["c1"][0]}
            c.change(SHARED[kind], p, [item])
            continue
        title = f"Messerschmitt Bf 110 {designation}"
        relatives = re.findall(r'\n    "(Messerschmitt Bf 110 [A-Z]-\d[^"]*)": \{', c.text)
        before = [r for r in relatives if natural(r) < natural(title)]
        c.put(title, {"properties": p, "items": [item]}, max(before, key=natural) if before else first(c))
    c.save()


def first(c):
    """The category in front of the first Bf 110."""
    return re.findall(r'\n    "([^"\n]+)": \{\n', c.text[:c.text.index('\n    "Messerschmitt Bf 110 ')] + "\n")[-1]


STEADY = {"CounterRecoilForce": .8, "CounterRecoilForceSneaking": .7, "CounterRecoilForceProne": .49, "CounterRecoilForceSprinting": .9, "DecreaseRecoil": 0, "DecreaseRecoilYaw": 0,
          "RecoilSneakingMultiplier": .75, "RecoilSneakingMultiplierYaw": .65, "RecoilWalkingMultiplier": 1.15, "RecoilWalkingMultiplierYaw": 1.1, "RecoilSprintingMultiplier": 1.35,
          "RecoilSprintingMultiplierYaw": 1.2}
# carried by hand, recoil from calculate_recoil.py: category, behind, item, issue, retirement, recoil, m/s, rounds per minute, reload in ticks, dispersion
CARRIED = [("MG 15 (carried)", "MG 15", "maschinengewehr15", "1932", "1945", 2.9, 755, 1000, 90, .26), ("MG 81 (carried)", "MG 81", "maschinengewehr81", "1940", "1945", 3.4, 745, 1500, 110, .26),
           ("MG 81Z (carried)", "MG 81 (carried)", "maschinengewehr81z", "1942", "1945", 4.8, 745, 1500, 140, .32)]


def guns():
    c = Categories("gun")
    for title, after, item, issue, retirement, recoil, velocity, rate, reload, dispersion in CARRIED:
        c.put(title, {"properties": {"IssueDate": issue, "RetirementDate": retirement, "Recoil": recoil, "RecoilYaw": 0, "RandomRecoilRange": round(recoil * .1, 3), "RandomRecoilYawRange": round(recoil * .4, 3),
                                     **STEADY, "TacticalReloadMultiplier": 1.0, "MuzzleVelocity": velocity, "RoundsPerMin": rate, "ReloadTime": reload, "Dispersion": dispersion,
                                     **({"NumBullets": 2} if item.endswith("z") else {})}, "items": [item]}, after)
    c.put("30mm MK 101 Cannon", {"properties": {"IssueDate": "1940", "RetirementDate": "1945", "Recoil": .4, "RecoilYaw": 0, "RandomRecoilRange": .032, "RandomRecoilYawRange": .04, **STEADY,
                                                "MuzzleVelocity": 900, "RoundsPerMin": 260, "Dispersion": .2}, "items": ["wolffgermany_mk101"]}, "30mm MK 103 Cannon")
    c.change("Bordkanone BK 3,7", items=["wolffgermany_bk37"])
    c.save()


# category, behind, belt
MIXED = [("7.92x57mm Mauser defensive belt", "7.92x57mm Mauser aircraft belt", ("WolffGermany_Drum_German79mmMG15", "WolffGermany_Belt_German79mmMG81")),
         ("30x184mmB MK 101 mine shell drum", "30x184mmB MK 103 tungsten core belt", ("WolffGermany_Magazine_German30mmMK101Mine",)),
         ("30x184mmB MK 101 tungsten core drum", "30x184mmB MK 101 mine shell drum", ("WolffGermany_Magazine_German30mmMK101APCR",)),
         ("37x263mmB Sprgr. 18 clip (BK 3.7)", "37x263mmB Hartkern Pzgr.40 (BK 3.7)", ("WolffGermany_Clip_German37mmBK37HE",)),
         ("37x263mmB Hartkern clip (BK 3.7)", "37x263mmB Sprgr. 18 clip (BK 3.7)", ("WolffGermany_Clip_German37mmBK37APCR",))]


def ammunition():
    c = Categories("bullet")
    for title, after, belts in MIXED:
        c.put(title, {"properties": {"AddRound": rounds_of(BELTS[belts[0]]), "FallSpeed": 1.0, **({"FlakParticles": 0} if "79mm" in belts[0] else {})}, "propertyModes": {"AddRound": "replace"},
                      "items": [b.lower() for b in belts]}, after)
    c.save()


if __name__ == "__main__":
    planes()
    guns()
    ammunition()
