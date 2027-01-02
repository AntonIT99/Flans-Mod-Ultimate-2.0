"""Writes the categories of the Fw 190, its guns and its ammunition from the tables in definitions.py, so that both always say the same.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/fw_190/categories.py
"""
import re

from definitions import AREA, BELTS, PLANES, SPAN
from plane_categories import Categories, natural, rounds_of

SERVICE = {"a1": ("1941-06", "~1942"), "a2": ("1941-10", "~1943"), "a3": ("1942", "~1943"), "a4": ("1942-06", "~1944"), "a5": ("1942-11", "~1944"), "a6": ("1943-07", "1945-05"), "a6r1": ("1943", "~1944"),
           "a7": ("1943-11", "1945-05"), "a8": ("1944-02", "1945-05"), "a8r2": ("1944", "1945-05"), "a9": ("1944-09", "1945-05"), "d9": ("1944-08", "1945-05"), "d11": ("1945", "1945-05"), "d13": ("1945", "1945-05"),
           "f1": ("1942", "~1943"), "f2": ("1943", "~1944"), "f3": ("1943", "~1944"), "f8": ("1944-03", "1945-05"), "f9": ("1944", "1945-05"), "g1": ("1942", "~1943"), "g2": ("1943", "~1944"),
           "g3": ("1943", "1945-05"), "g8": ("1943-09", "1945-05")}
# the same aircraft is already in these categories with items of other packs, and the table uses their values
SHARED = ("a4", "a5", "a8")


def planes():
    c = Categories("plane")
    for kind, (designation, mass, power, dry, speed, climb, *_) in PLANES.items():
        title, item = f"Focke-Wulf Fw 190 {designation}", f"wolffgermany_fw190{kind}"
        if kind in SHARED:
            c.change(title, items=[item])
            continue
        p = {"IssueDate": SERVICE[kind][0], "RetirementDate": SERVICE[kind][1], "RealTurnRateDegPerSec": round(265.2 / SPAN, 2), "RealMassKg": mass, "RealEnginePowerPS": power, "RealDryPowerPS": dry,
             "HasAfterBurner": "true", "AfterBurnFuelPenalty": 1.3, "RealMaxSpeedKmh": speed, "RealWingSpanM": SPAN, "RealWingAreaM2": AREA, "RealClimbRateMs": climb, "ReadWeaponsFromGunTypes": "true",
             "UseRealisticVehicleHealth": "true"}
        before = [r for r in re.findall(r'\n    "(Focke-Wulf Fw 190 [A-Z]-\d[^"]*)": \{', c.text) if natural(r) < natural(title)]
        c.put(title, {"properties": p, "items": [item]}, max(before, key=natural) if before else "Focke-Achgelis Fa 223 Drache")
    c.save()


def guns():
    c = Categories("gun")
    c.change("30mm MK 103 Cannon", items=["wolffgermany_mk103"])
    c.save()


def ammunition():
    c = Categories("bullet")
    after = "30x184mmB H-Pzgr. Lspur APCR-T (MK 103)"
    for title, belt in (("30x184mmB MK 103 mine shell belt", "WolffGermany_Belt_German30mmMK103Mine"), ("30x184mmB MK 103 tungsten core belt", "WolffGermany_Belt_German30mmMK103APCR")):
        c.put(title, {"properties": {"AddRound": rounds_of(BELTS[belt]), "FallSpeed": 1.0}, "propertyModes": {"AddRound": "replace"}, "items": [belt.lower()]}, after)
        after = title
    c.change("SC 500 General-Purpose Bomb", items=["wolffgermany_bomb_sc500"])
    # mass estimated from the 8 cm rocket below the warhead of the Panzerschreck
    c.put("Panzerblitz 1 HEAT Rocket", {"properties": {"Mass": 7000, "MuzzleVelocity": 410, "FallSpeed": 1.0, "PenetrationAt100m": 210, "HEAT": "true", "ExplosiveMassTNTg": 860}, "items": ["wolffgermany_rocket_panzerblitz1"]},
          "88mm RPzB.Gr. 4322 Panzerschreck HEAT Rocket")
    c.save()


if __name__ == "__main__":
    planes()
    guns()
    ammunition()
