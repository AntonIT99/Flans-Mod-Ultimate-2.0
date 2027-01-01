"""Gun barrels that several vehicles share. Mantlet, sleeve and most muzzle brakes differ and stay with the vehicle."""
from cat_parts import light_brake


def barrel_l48(t, muzzle, y, z, root, note, **extra):
    """Barrel of the 7.5 cm KwK 40, StuK 40 and Pak 39 L/48 from root to the muzzle, or to the muzzle brake where there is one, in metres. extra: for the front part."""
    step = round(muzzle - .83, 3)
    t.cyl((root, y, z), (step, y, z), .076, .071, 8, "barrel", note)
    t.cyl((step, y, z), (muzzle, y, z), .071, .066, 8, "barrel", **extra)


def barrel_pak44(t, muzzle, y, z, root, note="Barrel of the 12.8 cm Pak 44 L/55"):
    """Barrel of the 12.8 cm Pak 44, Pak 80 and KwK 44 L/55 from root to the muzzle, which has no brake, in metres: the thick tube that carries
    the cradle up to 3.94 m before the muzzle, its step, the long taper and the reinforced end."""
    thick, thin = round(muzzle - 3.94, 3), round(muzzle - 3.65, 3)
    if root < thick:
        t.cyl((root, y, z), (thick, y, z), .163, .163, 10, "barrel", note)
        t.cyl((thick, y, z), (thin, y, z), .163, .119, 10, "barrel")
    t.cyl((max(thin, root), y, z), (muzzle - .17, y, z), .119, .087, 10, "barrel", note)
    t.cyl((muzzle - .17, y, z), (muzzle, y, z), .094, .094, 10, "barrel")
    t.cyl((muzzle, y, z), (muzzle + .003, y, z), .064, .064, 8, "hole", flat=1)


def barrel_pak43(t, muzzle, y, z, root, only=None, note="8.8 cm Pak 43/3 L/71, barrel of two pieces"):
    """Barrel of the 8.8 cm Pak 43/3 L/71 in two pieces from root to the muzzle, with the light brake of 1944, in metres."""
    a, b = round(muzzle - 3.37, 3), round(muzzle - 1.80, 3)
    t.cyl((root, y, z), (a, y, z), .112, .110, 8, "barrel", note, only=only)
    t.cyl((a, y, z), (b, y, z), .083, .076, 8, "barrel", only=only)
    t.cyl((b, y, z), (round(muzzle - .53, 3), y, z), .076, .065, 8, "barrel", only=only)
    members = t.sections["animBarrelModel"]
    before = len(members)
    light_brake(t, muzzle - .40, y, only)
    for p in members[before:]:  # the brake is drawn in the middle plane
        p.P = p.P + (0, 0, z * 16)
        if hasattr(p, "cen"):
            p.cen = p.cen + (0, 0, z * 16)


def barrel_kwk44_l36(t, muzzle, y, z, root, note="7.5 cm KwK 44 L/36.5"):
    """Barrel of the 7.5 cm KwK 44 L/36.5 from root to the muzzle in metres: rifled up to L/32, the rest a smooth extension that is screwed on."""
    joint = round(muzzle - .34, 3)
    t.cyl((root, y, z), (joint, y, z), .070, .064, 8, "barrel", note)
    t.cyl((joint, y, z), (muzzle, y, z), .068, .066, 8, "barrel", muzzle=1)
