"""Work out the recoil properties of a gun category from its cartridge and weight.

    python scripts/calculate_recoil.py rifle --cartridge 7.62x51 --velocity 800 --weight 5.0
    python scripts/calculate_recoil.py bolt --bullet 12.8 --powder 3.05 --velocity 760 --weight 4.0
    python scripts/calculate_recoil.py rifle --recoil 0.65        (value taken from a relative, only the ranges are worked out)

Rule: .agents/skills/flans-category-research/references/guns-ammunition-grenades.md, "Recoil".
"""
import argparse
import json

EXPONENT = 0.46
HIGHEST = 14.0

# class: (K, RandomRecoilRange / Recoil, RandomRecoilYawRange / Recoil)
CLASSES = {
    "bolt": (1.32, 0.10, 0.30),
    "shotgun": (1.26, 0.10, 0.30),
    "heavy": (0.87, 0.10, 0.30),
    "semi": (1.12, 0.10, 0.40),
    "rifle": (1.12, 0.10, 0.60),
    "smg": (1.08, 0.10, 0.70),
    "mg": (1.17, 0.10, 0.40),
    "pistol": (0.93, 0.15, 0.50),
    # Launchers, projectors and mounted weapons take a tier value; no formula fits them
    "launcher": (None, 0.10, 0.14),
    "mounted": (None, 0.08, 0.10),
}

# Metres per second at which the propellant gas leaves the muzzle
SMOKELESS, BLACK_POWDER = 1200, 600

# cartridge: (bullet or shot charge in grams, powder in grams, gas speed)
CARTRIDGES = {
    ".22 LR": (2.6, 0.08, SMOKELESS), ".25 ACP": (3.2, 0.1, SMOKELESS), ".32 ACP": (4.6, 0.15, SMOKELESS), ".380 ACP": (6.2, 0.22, SMOKELESS),
    "9x18": (6.0, 0.25, SMOKELESS), "9x19": (8.0, 0.4, SMOKELESS), "9x21": (7.5, 0.45, SMOKELESS), "7.62x25": (5.5, 0.5, SMOKELESS), "7.63x25": (5.5, 0.5, SMOKELESS),
    "8x22": (6.6, 0.3, SMOKELESS), ".38 Special": (10.2, 0.3, SMOKELESS), ".357 Magnum": (10.2, 0.95, SMOKELESS), ".40 S&W": (11.7, 0.42, SMOKELESS),
    "10mm Auto": (11.7, 0.6, SMOKELESS), ".45 ACP": (14.9, 0.35, SMOKELESS), ".45 Colt": (16.2, 0.55, SMOKELESS), ".455 Webley": (17.2, 0.4, SMOKELESS),
    "7.62x38R": (7.0, 0.35, SMOKELESS), ".44 Magnum": (15.6, 1.5, SMOKELESS), ".50 AE": (19.4, 1.8, SMOKELESS), ".454 Casull": (16.8, 2.2, SMOKELESS), ".500 S&W": (22.7, 2.5, SMOKELESS),
    "4.6x30": (2.0, 0.4, SMOKELESS), "5.7x28": (2.0, 0.45, SMOKELESS), "5.45x39": (3.4, 1.45, SMOKELESS), "5.56x45": (4.0, 1.7, SMOKELESS), "5.8x42": (4.6, 1.8, SMOKELESS),
    ".30 Carbine": (7.1, 0.95, SMOKELESS), ".300 Blackout": (8.0, 1.2, SMOKELESS), "7.62x39": (7.9, 1.6, SMOKELESS), "7.92x33": (8.1, 1.6, SMOKELESS), "9x39": (16.0, 0.6, SMOKELESS),
    "6.5 Grendel": (8.0, 1.9, SMOKELESS), "6.8 SPC": (7.5, 1.8, SMOKELESS), "6.8x51": (8.7, 2.9, SMOKELESS), "6.5 Creedmoor": (9.1, 2.7, SMOKELESS), ".50 Beowulf": (21.7, 2.6, SMOKELESS),
    "12.7x55": (33.0, 2.2, SMOKELESS), "6.5x50": (9.0, 2.1, SMOKELESS), "6.5x52": (10.5, 2.3, SMOKELESS), "6.5x55": (9.1, 2.9, SMOKELESS), "7x57": (9.0, 2.8, SMOKELESS), ".30-30": (9.7, 2.0, SMOKELESS),
    "7.5x54": (9.0, 2.9, SMOKELESS), "7.5x55": (11.3, 3.1, SMOKELESS), "7.62x51": (9.5, 3.0, SMOKELESS), "7.62x54R": (9.6, 3.2, SMOKELESS), "7.62x63": (9.8, 3.2, SMOKELESS), "7.7x58": (11.3, 2.8, SMOKELESS),
    ".303 British": (11.3, 2.4, SMOKELESS), "7.92x57": (12.8, 3.05, SMOKELESS), "8x50R": (12.8, 2.8, SMOKELESS), "8x56R": (13.3, 3.2, SMOKELESS), "7.65x53": (11.3, 2.9, SMOKELESS),
    ".300 Win Mag": (12.3, 4.7, SMOKELESS), ".338 Lapua": (16.2, 6.0, SMOKELESS), ".408 CheyTac": (27.2, 8.6, SMOKELESS), "12.7x99": (42.0, 15.0, SMOKELESS), "12.7x108": (48.0, 17.0, SMOKELESS),
    ".55 Boys": (60.0, 16.0, SMOKELESS), "14.5x114": (64.0, 30.0, SMOKELESS), "20x82": (117.0, 20.0, SMOKELESS), "20x110": (130.0, 32.0, SMOKELESS), "20x138B": (147.0, 38.0, SMOKELESS),
    ".410": (14.0, 1.0, SMOKELESS), "20 gauge": (25.0, 1.6, SMOKELESS), "16 gauge": (28.0, 1.8, SMOKELESS), "12 gauge": (32.0, 2.3, SMOKELESS), "10 gauge": (54.0, 3.2, SMOKELESS), "8 gauge": (64.0, 4.0, SMOKELESS), "23x75R": (40.0, 3.5, SMOKELESS),
    ".44 Henry": (13.0, 1.7, BLACK_POWDER), ".44-40": (13.0, 2.6, BLACK_POWDER), ".45-70": (26.2, 4.5, BLACK_POWDER), ".36 ball": (5.2, 1.3, BLACK_POWDER), ".44 ball": (9.1, 1.9, BLACK_POWDER),
    ".58 Minie": (32.0, 3.9, BLACK_POWDER), ".69 ball": (27.0, 7.1, BLACK_POWDER), ".75 ball": (32.0, 8.0, BLACK_POWDER), "11x59R": (25.0, 5.2, BLACK_POWDER), "11x60R": (25.0, 5.0, BLACK_POWDER),
}


def round_recoil(value):
    """Steps players can tell apart: a tenth from 1 upwards, a twentieth below."""
    value = min(value, HIGHEST)
    return round(value, 1) if value >= 1 else max(round(value * 20) / 20, 0.05)


def free_recoil_energy(bullet, velocity, powder, weight, gas=SMOKELESS):
    """Joules the free gun takes up; masses of bullet and powder in grams, of the loaded gun in kilograms."""
    speed = (bullet * velocity + powder * gas) / 1000 / weight
    return weight * speed ** 2 / 2


def vertical(gun_class, energy):
    factor = CLASSES[gun_class][0]
    if factor is None:
        raise ValueError(f"{gun_class} takes a tier value, not the formula")
    return round_recoil(factor * energy ** EXPONENT)


def properties(gun_class, recoil):
    """The three values that differ between categories."""
    _, pitch_share, yaw_share = CLASSES[gun_class]
    return {"Recoil": recoil, "RandomRecoilRange": round(recoil * pitch_share, 3), "RandomRecoilYawRange": round(recoil * yaw_share, 3)}


# The same for every gun, so that posture feels alike whatever is held
SHARED = {
    "CounterRecoilForce": 0.8, "CounterRecoilForceSneaking": 0.7, "CounterRecoilForceProne": 0.49, "CounterRecoilForceSprinting": 0.9,
    "DecreaseRecoil": 0, "DecreaseRecoilYaw": 0, "RecoilSneakingMultiplier": 0.75, "RecoilSneakingMultiplierYaw": 0.65,
    "RecoilWalkingMultiplier": 1.15, "RecoilWalkingMultiplierYaw": 1.1, "RecoilSprintingMultiplier": 1.35, "RecoilSprintingMultiplierYaw": 1.2,
}


def block(gun_class, recoil):
    """The whole recoil block of a category, in the order the file uses."""
    values = properties(gun_class, recoil)
    return {"Recoil": values["Recoil"], "RecoilYaw": 0, "RandomRecoilRange": values["RandomRecoilRange"], "RandomRecoilYawRange": values["RandomRecoilYawRange"], **SHARED}


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("gun_class", choices=CLASSES)
    parser.add_argument("--cartridge", choices=CARTRIDGES, metavar="NAME", help="one of: " + ", ".join(CARTRIDGES))
    parser.add_argument("--bullet", type=float, help="grams; whole shot charge for a shotgun")
    parser.add_argument("--powder", type=float, help="grams")
    parser.add_argument("--black-powder", action="store_true")
    parser.add_argument("--velocity", type=float, help="metres per second")
    parser.add_argument("--weight", type=float, help="kilograms of the loaded gun")
    parser.add_argument("--recoil", type=float, help="value taken over from a relative or a tier")
    args = parser.parse_args()
    if args.recoil is not None:
        recoil = args.recoil
    else:
        bullet, powder, gas = CARTRIDGES[args.cartridge] if args.cartridge else (None, None, BLACK_POWDER if args.black_powder else SMOKELESS)
        bullet, powder = args.bullet or bullet, args.powder or powder
        if None in (bullet, powder, args.velocity, args.weight):
            parser.error("needs --recoil, or a cartridge (or --bullet and --powder) with --velocity and --weight")
        energy = free_recoil_energy(bullet, args.velocity, powder, args.weight, gas)
        recoil = vertical(args.gun_class, energy)
        print(f"free recoil energy {energy:.1f} J")
    print(json.dumps(block(args.gun_class, recoil), indent=2))


if __name__ == "__main__":
    main()
