"""The 15 cm Sturmhaubitze 43 L/12 of the Sturmpanzer IV: ball mantlet, armoured sleeve and barrel, in metres. Call ball and sleeve in barrelModel, tube in animBarrelModel."""
RADIUS = .33  # of the ball, whose middle is the trunnion


def ball(t, x, y, z):
    """The ball in the front plate. x, y, z: its middle."""
    note = "Ball of the 15 cm StuH 43"
    for (a, r), (b, q) in zip(((-.14, .300), (.02, .330), (.14, .300), (.23, .238), (.30, .165)), ((.02, .330), (.14, .300), (.23, .238), (.30, .165))):
        t.cyl((x + a, y, z), (x + b, y, z), r, q, 12, "ball", note)


def sleeve(t, x, y, z, length, **extra):
    """Armoured sleeve, .27 long on the StuH 43 and .55 on the StuH 43/1, whose front is a cone."""
    a, b = x + .20, x + .20 + length
    t.cyl((a, y, z), (b, y, z), .165, .165, 12, "sleeve", "Armoured sleeve", flat=1, **extra)
    if length > .4:
        t.cyl((b, y, z), (b + .06, y, z), .165, .132, 12, "sleeve", **extra)


def tube(t, x, y, z):
    """The barrel, 1.07 m of it before the middle of the ball. Returns the x of its muzzle."""
    t.cyl((x + .25, y, z), (x + .93, y, z), .124, .120, 10, "howitzer", "15 cm StuH 43 L/12")
    t.cyl((x + .93, y, z), (x + 1.07, y, z), .112, .112, 10, "howitzer", flat=1)
    return x + 1.07
