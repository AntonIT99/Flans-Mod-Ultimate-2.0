"""Writes the German torpedoes of 53.3 cm into the Germany pack: one model at real size (7.186 m), a skin and an icon for each.

G7a (T1): bare steel, driven by steam with a visible wake. G7e (T2): electric, dark grey body. G7es (T5) "Zaunkönig": electric and acoustic, with a blunt dark nose for its
receivers. No colour plate was found: body colours after photographs of museum torpedoes, warheads dark.
Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/torpedoes.py
"""
import numpy as np
from PIL import Image

from shells import ASSETS, JAVA
from vehicle_kit import Model, fbm, icon, pack, paint, shape_box

W, R, FRONT, REAR = 128, .2665, 3.593, -3.593
KINDS = {"g7a": ((168, 172, 174), (84, 82, 76), (196, 158, 84)), "g7e": ((112, 120, 122), (66, 68, 68), (164, 166, 162)), "g7es": ((112, 120, 122), (38, 40, 42), (196, 158, 84))}


def torpedo():
    m = Model(16., 0.)
    # y points forward; the middle of the torpedo runs along the path
    for a, b, ra, rb, material in ((FRONT - .12, FRONT, R * .84, R * .45, "nose"), (FRONT - .35, FRONT - .12, R, R * .84, "head"), (FRONT - 1.45, FRONT - .35, R, R, "head"),
                                   (-.40, FRONT - 1.45, R, R, "body"), (REAR + 1.35, -.40, R, R, "body"), (REAR + .55, REAR + 1.35, R * .58, R, "body"), (REAR + .12, REAR + .55, R * .22, R * .58, "tail")):
        m.cyl((0, a, 0), (0, b, 0), ra, rb, 10, material, "Torpedo")
    for k in range(2):
        c, s = (1, 0) if k == 0 else (0, 1)
        for d in (-1, 1):
            p = lambda y, r: (c * d * r, y, s * d * r)
            m.rod(p(REAR + .42, R * .80), p(REAR + .90, R * .80), .03, "tail", "Fins", up=(s, 0, c), h=.14)
    for y in (REAR + .05, REAR + .17):
        m.cyl((0, y - .02, 0), (0, y + .02, 0), R * .80, R * .80, 8, "screw", "Two propellers turning against each other")
    return m.parts()


def colour(body, head, screw):
    def f(p, X, N, e):
        C = np.ones(X.shape) * {"body": body, "tail": body, "head": head, "nose": head, "screw": screw}[p.mat]
        C = C * (.90 + .20 * fbm(X, .6))[..., None]
        y = X[..., 1] / 16
        for seam in (FRONT - 1.45, .9, -.40, REAR + 1.35):
            C = np.where((np.abs(y - seam) < .035)[..., None], C * .68, C)
        if p.mat == "nose" and N[1] > .8:
            C = C * 0 + np.array(screw) * .85
        return C
    return f


def main():
    parts = torpedo()
    height = -(-pack(parts, W) // 32) * 32
    for name, colours in KINDS.items():
        T = paint(parts, W, height, colour(*colours))
        Image.fromarray(T).save(ASSETS / f"skins/wolffgermany_torpedo_{name}.png", optimize=True)
        # the icon shows it in the diagonal of the shells, thicker than it is, or it would be three pixels high
        big = torpedo()
        for p, q in zip(big, parts):
            x, y, z = p.P.T.copy()
            x, z = x * 1.9, z * 1.9
            p.uv, p.P = q.uv, np.stack([(-y - x) * .7071, (y - x) * .7071, z], 1)
        icon(big, T, fill=60).save(ASSETS / f"item/wolffgermany_torpedo_{name}.png", optimize=True)
    name = "ModelTorpedoGerman533mm"
    o = ["package com.flansmod.client.model.wolffgermany;", "", "import com.flansmod.client.tmt.ModelRendererTurbo;", "import com.flansmodultimate.client.model.ModelBase;", "",
         "/**", " * German torpedo of 53.3 cm at real size, with y forward. The skin tells G7a, G7e and G7es apart.", " */", f"public class {name} extends ModelBase", "{",
         f"    private static final int TEXTURE_X = {W};", f"    private static final int TEXTURE_Y = {height};", "",
         f"    public final ModelRendererTurbo[] torpedoModel = new ModelRendererTurbo[{len(parts)}];", "", f"    public {name}()", "    {"]
    note = None
    for i, p in enumerate(parts):
        if p.note and p.note != note:
            o.append("        // " + p.note)
        note = p.note or note
        o += [f"        torpedoModel[{i}] = new ModelRendererTurbo(this, {p.uv[0]}, {p.uv[1]}, TEXTURE_X, TEXTURE_Y);", f"        torpedoModel[{i}].addShapeBox({shape_box(p)});"]
    (JAVA / f"{name}.java").write_text("\n".join(o + ["    }", "}", ""]), encoding="utf8", newline="\n")
    print(len(parts), "boxes, texture", W, height)


if __name__ == "__main__":
    main()
