"""Gun barrels that several vehicles share. Mantlet, sleeve and muzzle brake differ and stay with the vehicle."""


def barrel_l48(t, muzzle, y, z, root, note, **extra):
    """Barrel of the 7.5 cm KwK 40, StuK 40 and Pak 39 L/48 from root to the muzzle, or to the muzzle brake where there is one, in metres. extra: for the front part."""
    step = round(muzzle - .83, 3)
    t.cyl((root, y, z), (step, y, z), .076, .071, 8, "barrel", note)
    t.cyl((step, y, z), (muzzle, y, z), .071, .066, 8, "barrel", **extra)
