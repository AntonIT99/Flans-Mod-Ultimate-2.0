"""Flame guns that vehicles carry, as functions that only need a vehicle_kit.Model."""


def flame_tube(t, root, y, z, length=1.5):
    """Flame gun of the Flammpanzer III, a nozzle of 14 mm in a straight tube of 12 cm that looked like a tank gun from a distance. Returns the muzzle.

    root: where the sleeve ends and the tube begins, in metres. A captured tank had a muzzle piece of its own with four slots, see SLOTS.
    """
    end = root + length - .30  # the rest lies inside the sleeve
    t.cyl((root, y, z), (end - .18, y, z), .060, .060, 8, "barrel", "Flame gun")
    t.cyl((end - .18, y, z), (end, y, z), .070, .070, 8, "barrel", "Muzzle piece of the flame gun", flat=1)
    t.cyl((end - .002, y, z), (end + .004, y, z), .054, .054, 8, "nozzle", "Nozzle", flat=1)
    return round(end, 3)


SLOTS = .155, .030  # of the muzzle piece: from and to, in metres behind the muzzle
