"""Writes the projectile of the 8.8 cm KwK 36 into the Germany pack: one model at real size and a skin for each kind of round.

Colours after the Tigerfibel: Pzgr. 39 black with a white tip, older Pzgr. and Pzgr. 40 black, Gr. 39 Hl grey, Sprgr. yellow. The armour piercing
rounds have a tracer, a glowing tail that the skins of the others leave transparent.
Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/shells_88mm.py
"""
from pathlib import Path

import numpy as np
from PIL import Image

from vehicle_kit import Model, fbm, pack, paint, shape_box

ASSETS = Path("src/wolffgermanypack/resources/assets/flansmod/textures")
JAVA = Path("src/wolffgermanypack/java/com/flansmod/client/model/wolffgermany/ModelShellGerman88mm.java")
W, R = 64, .044
# colour, colour of the tip, tracer
ROUNDS = {"ap": ((40, 42, 48), (226, 226, 220), True), "ap_early": ((40, 42, 48), None, True), "apcr": ((34, 36, 42), None, True),
          "heat": ((122, 130, 130), None, False), "he": ((206, 164, 54), None, False)}

shell = Model(16., 0.)
# y points forward; the middle of the shell flies along the path
shell.cyl((0, -.185, 0), (0, .035, 0), R, R, 8, "body", "Shell")
shell.cyl((0, .035, 0), (0, .125, 0), R, .030, 8, "body")
shell.cyl((0, .125, 0), (0, .185, 0), .030, .010, 8, "tip")
shell.cyl((0, -.55, 0), (0, -.186, 0), .022, .036, 4, "tracer", "Tracer: glows, only the skins of the armour piercing rounds show it")
shell.cyl((0, -1.35, 0), (0, -.55, 0), .004, .022, 4, "tracer")
parts = shell.parts()
H = -(-pack(parts, W) // 32) * 32


def colour(body, tip):
    def f(p, X, N, e):
        y, o = X[..., 1] / 16, np.ones(X.shape)
        if p.mat == "tracer":
            t = np.clip((y + 1.35) / 1.15, 0, 1)[..., None]
            return o * (255, 92, 24) * (1 - t) + np.array((255, 226, 150)) * t
        C = o * (tip or body if p.mat == "tip" else body) * (.9 + .2 * fbm(X, .9))[..., None]
        # copper driving bands
        band = (np.abs(y + .135) < .010) | (np.abs(y + .105) < .010)
        C = np.where(band[..., None], np.array((176, 108, 62)), C)
        return C * .6 if N[1] < -.8 else C
    return f


def main():
    for name, (body, tip, tracer) in ROUNDS.items():
        T = paint(parts, W, H, colour(body, tip))
        if not tracer:
            T[paint([p for p in parts if p.mat == "tracer"], W, H, colour(body, tip))[..., 3] > 0] = 0
        Image.fromarray(T).save(ASSETS / f"skins/wolffgermany_shell_88mm_{name}.png", optimize=True)
    o = ["package com.flansmod.client.model.wolffgermany;", "", "import com.flansmod.client.tmt.ModelRendererTurbo;", "import com.flansmodultimate.client.model.ModelBase;", "",
         "/**", " * Projectile of the 8.8 cm KwK 36 at real size, with y forward. The skin tells the kinds of round apart.", " */", "public class ModelShellGerman88mm extends ModelBase", "{",
         f"    private static final int TEXTURE_X = {W};", f"    private static final int TEXTURE_Y = {H};", "",
         f"    public final ModelRendererTurbo[] shellModel = new ModelRendererTurbo[{len(parts)}];", "", "    public ModelShellGerman88mm()", "    {"]
    note = None
    for i, p in enumerate(parts):
        if p.note and p.note != note:
            o.append("        // " + p.note)
        note = p.note or note
        o += [f"        shellModel[{i}] = new ModelRendererTurbo(this, {p.uv[0]}, {p.uv[1]}, TEXTURE_X, TEXTURE_Y);", f"        shellModel[{i}].addShapeBox({shape_box(p)});"]
        if p.mat == "tracer":
            o.append(f"        shellModel[{i}].glow = true;")
    JAVA.write_text("\n".join(o + ["    }", "}", ""]), encoding="utf8", newline="\n")
    # icon of the older Pzgr.: that of the Pzgr. 39 without its white tip
    a = np.array(Image.open(ASSETS / "item/wolffgermany_shell_88mmkwk36ap.png").convert("RGBA")).astype(float)
    light = (a[..., :3].min(-1) > 105) & (a[..., 3] > 0)
    light[20:] = False
    a[light, :3] = a[light, :3] / 255 * np.array((62, 64, 78))
    Image.fromarray(a.astype("uint8")).save(ASSETS / "item/wolffgermany_shell_88mmkwk36ap_early.png", optimize=True)


if __name__ == "__main__":
    main()
