"""Writes the projectiles of the 8.8 cm KwK 36 and the 7.5 cm KwK 40 into the Germany pack: one model per calibre at real size and a skin for
each kind of round.

Colours after the Tigerfibel: Pzgr. 39 black with a white tip, older Pzgr. and Pzgr. 40 black, Gr. 39 Hl grey, Sprgr. yellow. Those of the KwK 40 follow
the icons that its rounds already have: Pzgr. 39 with a red ring, Sprgr. 34 green with a white tip; Gr. 38 Hl grey, Nbgr. green with a white ring.
The armour piercing rounds have a tracer, a glowing tail that the skins of the others leave transparent.
Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/shells.py
"""
from pathlib import Path

import numpy as np
from PIL import Image

from vehicle_kit import Model, fbm, pack, paint, shape_box

ASSETS = Path("src/wolffgermanypack/resources/assets/flansmod/textures")
JAVA = Path("src/wolffgermanypack/java/com/flansmod/client/model/wolffgermany")
W = 64
BLACK, TIP = (40, 42, 48), (226, 226, 220)
# name of the gun, size relative to the 8.8 cm shell, rounds: colour, colour of the tip, tracer, colour of a ring
GUNS = {
    "88": ("8.8 cm KwK 36", 1., {"ap": (BLACK, TIP, True, None), "ap_early": (BLACK, None, True, None), "apcr": ((34, 36, 42), None, True, None),
                                 "heat": ((122, 130, 130), None, False, None), "he": ((206, 164, 54), None, False, None)}),
    "75": ("7.5 cm KwK 40", 75 / 88, {"ap": (BLACK, TIP, True, (150, 40, 34)), "apcr": ((34, 36, 42), None, True, None), "heat": ((122, 130, 130), None, False, None),
                                      "he": ((92, 120, 62), TIP, False, None), "smoke": ((92, 120, 62), None, False, TIP)}),
}


def shell(k):
    m, r = Model(16., 0.), .044 * k
    # y points forward; the middle of the shell flies along the path
    m.cyl((0, -.185 * k, 0), (0, .035 * k, 0), r, r, 8, "body", "Shell")
    m.cyl((0, .035 * k, 0), (0, .125 * k, 0), r, .030 * k, 8, "body")
    m.cyl((0, .125 * k, 0), (0, .185 * k, 0), .030 * k, .010 * k, 8, "tip")
    m.cyl((0, -.55 * k, 0), (0, -.186 * k, 0), .022 * k, .036 * k, 4, "tracer", "Tracer: glows, only the skins of the armour piercing rounds show it")
    m.cyl((0, -1.35 * k, 0), (0, -.55 * k, 0), .004, .022 * k, 4, "tracer")
    return m.parts()


def colour(k, body, tip, ring):
    def f(p, X, N, e):
        y, o = X[..., 1] / 16 / k, np.ones(X.shape)
        if p.mat == "tracer":
            t = np.clip((y + 1.35) / 1.15, 0, 1)[..., None]
            return o * (255, 92, 24) * (1 - t) + np.array((255, 226, 150)) * t
        C = o * (tip or body if p.mat == "tip" else body) * (.9 + .2 * fbm(X, .9))[..., None]
        # copper driving bands
        band = (np.abs(y + .135) < .010) | (np.abs(y + .105) < .010)
        C = np.where(band[..., None], np.array((176, 108, 62)), C)
        if ring:
            C = np.where((np.abs(y + .02) < .016)[..., None], np.array(ring), C)
        return C * .6 if N[1] < -.8 else C
    return f


def write(calibre):
    gun, k, rounds = GUNS[calibre]
    parts = shell(k)
    height = -(-pack(parts, W) // 32) * 32
    for name, (body, tip, tracer, ring) in rounds.items():
        T = paint(parts, W, height, colour(k, body, tip, ring))
        if not tracer:
            T[paint([p for p in parts if p.mat == "tracer"], W, height, colour(k, body, tip, ring))[..., 3] > 0] = 0
        Image.fromarray(T).save(ASSETS / f"skins/wolffgermany_shell_{calibre}mm_{name}.png", optimize=True)
    name = f"ModelShellGerman{calibre}mm"
    o = ["package com.flansmod.client.model.wolffgermany;", "", "import com.flansmod.client.tmt.ModelRendererTurbo;", "import com.flansmodultimate.client.model.ModelBase;", "",
         "/**", f" * Projectile of the {gun} at real size, with y forward. The skin tells the kinds of round apart.", " */", f"public class {name} extends ModelBase", "{",
         f"    private static final int TEXTURE_X = {W};", f"    private static final int TEXTURE_Y = {height};", "",
         f"    public final ModelRendererTurbo[] shellModel = new ModelRendererTurbo[{len(parts)}];", "", f"    public {name}()", "    {"]
    note = None
    for i, p in enumerate(parts):
        if p.note and p.note != note:
            o.append("        // " + p.note)
        note = p.note or note
        o += [f"        shellModel[{i}] = new ModelRendererTurbo(this, {p.uv[0]}, {p.uv[1]}, TEXTURE_X, TEXTURE_Y);", f"        shellModel[{i}].addShapeBox({shape_box(p)});"]
        if p.mat == "tracer":
            o.append(f"        shellModel[{i}].glow = true;")
    (JAVA / f"{name}.java").write_text("\n".join(o + ["    }", "}", ""]), encoding="utf8", newline="\n")


def recoloured(source, target, change):
    a = np.array(Image.open(ASSETS / f"item/{source}.png").convert("RGBA")).astype(float)
    change(a)
    Image.fromarray(a.clip(0, 255).astype("uint8")).save(ASSETS / f"item/{target}.png", optimize=True)


def without_tip(a):
    light = (a[..., :3].min(-1) > 105) & (a[..., 3] > 0)
    light[20:] = False
    a[light, :3] = a[light, :3] / 255 * np.array((62, 64, 78))


def green(a):
    return (a[..., 1] > a[..., 0] * 1.08) & (a[..., 1] > a[..., 2] * 1.25) & (a[..., 3] > 0)


def grey_shell(a):
    g = green(a)
    a[g, :3] = a[g, :3].mean(-1, keepdims=True) * np.array((1.28, 1.36, 1.36))


def white_ring(a):
    """Moves the white of the tip to a ring round the shell: the smoke shell has no light tip."""
    g = green(a)
    light = (a[..., :3].min(-1) > 105) & (a[..., 3] > 0)
    light[20:] = False
    a[light, :3] = a[light, :3] / 255 * np.array((104, 138, 70))
    y, x = np.nonzero(g)
    along = x + y
    ring = np.abs(along - np.percentile(along, 62)) < 3
    a[y[ring], x[ring], :3] = a[y[ring], x[ring], :3].mean(-1, keepdims=True) * 2.1 + 20


def main():
    for calibre in GUNS:
        write(calibre)
    recoloured("wolffgermany_shell_88mmkwk36ap", "wolffgermany_shell_88mmkwk36ap_early", without_tip)
    recoloured("wolffgermany_shell_75mmkwk40he", "wolffgermany_shell_75mmkwk40heat", grey_shell)
    recoloured("wolffgermany_shell_75mmkwk40he", "wolffgermany_shell_75mmkwk40smoke", white_ring)


if __name__ == "__main__":
    main()
