"""Parts that the Pz.Kpfw. 35(t) and 38(t) share: their machine gun and rows of spare track links."""
import numpy as np

LR = (-1, 1)


def machine_gun(t, p):
    """Ball and barrel of an MG 37(t) at p, in metres, like the handheld one of the pack: cooling fins, a flash cone, and a trough of armour below."""
    t.cyl(p, p + (.035, 0, 0), .10, .092, 8, "cast", "Ball")
    t.cyl(p + (.035, 0, 0), p + (.075, 0, 0), .092, .055, 8, "cast")
    t.side([(p[0] + .06, p[1] - .055), (p[0] + .27, p[1] - .045), (p[0] + .31, p[1] - .005), (p[0] + .06, p[1] - .005)], p[2] - .04, p[2] + .04, "paint", "MG 37(t)")
    t.cyl(p + (.05, .012, 0), p + (.33, .012, 0), .022, .022, 6, "fins", flat=1)
    t.cyl(p + (.33, .012, 0), p + (.43, .012, 0), .016, .016, 6, "fins", flat=1)
    t.cyl(p + (.43, .012, 0), p + (.495, .012, 0), .012, .019, 6, "blued", flat=1)
    t.rod(p + (.365, .012, 0), p + (.365, .066, 0), .014, "blued")


def spare_links(t, c, along, out, n, wide=.293, step=.104, horns=.085, **extra):
    """A row of n spare links with the middle c: along is the direction of the row, out points away from the armour."""
    c, along, out = (np.array(v, float) / (1 if i == 0 else np.linalg.norm(v)) for i, v in enumerate((c, along, out)))
    across = np.cross(along, out)
    t.rod(c - along * n * step / 2 + out * .02, c + along * n * step / 2 + out * .02, wide, "links38", "Spare links", up=out, h=.03, row=along, across=across, middle=c,
          step=step, count=n, **extra)
    for i in range(n):
        q = c + along * step * (i - (n - 1) / 2)
        for z in LR if horns else (0,):
            t.rod(q + across * z * horns + out * .035, q + across * z * horns + out * .10, .022 if horns else .05, "sparehorn", up=along, h=.05, **extra)
