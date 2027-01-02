"""Writes the projectiles of the German guns of 38, 15, 12.8, 10.5, 8.8, 8, 7.5, 5, 4.7, 3.7, 3 and 2 cm into the Germany pack: one model per calibre at real size and a skin for
each kind of round. The KwK 42 fires the same 7.5 cm shells from a longer case and the KwK 37 from a shorter one, and the KwK 43 those of the KwK 36 from a longer case, so
that they only get icons of their own.

Colours after the Tigerfibel: Pzgr. 39 black with a white tip, older Pzgr. and Pzgr. 40 black, Gr. 39 Hl grey, Sprgr. yellow. Those of the KwK 40 follow
the icons that its rounds already have: Pzgr. 39 with a red ring, Sprgr. 34 green with a white tip; Gr. 38 Hl grey, Nbgr. green with a white ring. Those of the
howitzer: Pzgr. rot with a red tip, hollow charges green with a red ring and the letter of their version on the shell. Those of the heavy infantry gun were all
olive green with a fuze of bare metal: the ring of the smoke shell stands for its white "Nb", the letter of the hollow charge for its version Hl/A.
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
                                 "heat": ((122, 130, 130), None, False, None), "he": ((206, 164, 54), None, False, None),
                                 # the anti-aircraft shell of the 8.8 cm Flak with its clockwork fuze of bare aluminium
                                 "he_time": ((206, 164, 54), (176, 178, 174), False, None)}),
    # 2 cm after the German marks: armour piercing with tracer black with a yellow ring, Pzgr. 40 black, high explosive yellow
    "20": ("2 cm KwK 30 and KwK 38", 20 / 88, {"ap": (BLACK, None, True, (214, 176, 52)), "apcr": ((34, 36, 42), None, True, None), "he": ((206, 164, 54), None, False, None),
                                              # more rounds of the Flak 30 and 38: yellow high explosive with the red band of a day tracer, blue for incendiary, a white
                                              # band for the mine shell, black with blue for phosphorus and with a yellow tip for the explosive armour piercing shell
                                              "flak_he": ((206, 164, 54), None, True, (196, 70, 52)), "flak_hei": ((206, 164, 54), (64, 104, 168), True, (196, 70, 52)),
                                              "flak_mine": ((206, 164, 54), None, True, TIP), "flak_api": (BLACK, None, True, (64, 104, 168)),
                                              "flak_aphe": (BLACK, (214, 176, 52), True, (214, 176, 52))}),
    # 3 cm after L.Dv. 4000/10 of 1944, chapter E: high explosive yellow, armour piercing black, incendiary blue; a light red ring for the tracer, a green one for shells that
    # destroy themselves, a blue one for additional fire
    "30": ("3 cm MK 103", 30 / 88, {"mine": ((206, 164, 54), None, True, (70, 128, 62)), "he": ((206, 164, 54), None, True, (196, 70, 52)), "incendiary": ((64, 104, 168), None, False, None),
                                    "aphe": (BLACK, None, True, (196, 70, 52)), "api": (BLACK, None, False, (64, 104, 168)), "apcr": ((34, 36, 42), (104, 108, 116), True, (196, 70, 52))}),
    "75": ("7.5 cm KwK 40", 75 / 88, {"ap": (BLACK, TIP, True, (150, 40, 34)), "apcr": ((34, 36, 42), None, True, None), "heat": ((122, 130, 130), None, False, None),
                                      "he": ((92, 120, 62), TIP, False, None), "smoke": ((92, 120, 62), None, False, TIP)}),
    "50": ("5 cm KwK 38 and KwK 39", 50 / 88, {"ap": (BLACK, TIP, True, None), "ap_early": (BLACK, None, True, None), "apcr": ((34, 36, 42), None, True, None),
                                               "apcr_heavy": ((34, 36, 42), (104, 108, 116), True, None), "he": ((92, 120, 62), None, False, None)}),
    # the handbook OP 1666 describes black shells with a tracer; the white tip of the rebuilt Pzgr. 36(t) umg., which got a cap, follows the general rule
    "47": ("4.7 cm Pak(t)", 47 / 88, {"ap": (BLACK, None, True, None), "ap_capped": (BLACK, TIP, True, None), "apcr": ((34, 36, 42), None, True, None),
                                      "he": ((92, 120, 62), None, False, None)}),
    "105": ("10.5 cm StuH 42 and K 18", 105 / 88, {"ap": (BLACK, (164, 40, 32), True, None), "ap_early": (BLACK, None, False, None), "heat": ((92, 120, 62), None, False, (164, 40, 32)),
                                          "he": ((92, 120, 62), (168, 170, 166), False, None), "smoke": ((92, 120, 62), None, False, TIP),
                                          # the 10.5 cm SK C/33 of the navy; for the colours of all naval shells see the 38 cm SK C/34
                                          "navy_ap": (BLACK, TIP, True, None), "navy_he": ((206, 164, 54), (168, 170, 166), False, None),
                                          "navy_incendiary": ((206, 164, 54), (168, 170, 166), False, (196, 70, 52))}),
    "150": ("15 cm sIG 33 and sFH 18", 149.1 / 88, {"he": ((84, 96, 58), (168, 170, 166), False, None), "heat": ((84, 96, 58), (168, 170, 166), True, None),
                                         "smoke": ((84, 96, 58), (168, 170, 166), False, TIP),
                                         # the shell against concrete has its fuze in the base
                                         "concrete": ((84, 96, 58), None, False, None),
                                         "navy_ap": (BLACK, TIP, True, None), "navy_he": ((206, 164, 54), (168, 170, 166), False, None), "navy_hebase": ((206, 164, 54), TIP, False, None),
                                         "navy_incendiary": ((206, 164, 54), (168, 170, 166), False, (196, 70, 52))}),
    # the Pzgr. 43 has the ballistic cap that the older Pzgr. 39 lacks. No colour plate of the L/5.0 was found: green like the other shells of the army
    "128": ("12.8 cm Pak 44 and KwK 44", 128 / 88, {"ap": (BLACK, TIP, True, None), "ap_early": (BLACK, None, True, None), "he": ((92, 120, 62), None, False, None)}),
    # the Czechoslovak guns: D 435/3 gives black shells for the KwK 34(t) and a red tip to those of the stronger cartridge for the KwK 38(t); the first ones had no tracer
    "37": ("3.7 cm KwK 36, KwK 34(t), KwK 38(t) and Flak 43", 37 / 88, {"ap": (BLACK, None, True, None), "ap_plain": (BLACK, None, False, None), "ap_red": (BLACK, (164, 40, 32), True, None),
                                                              "ap_red_plain": (BLACK, (164, 40, 32), False, None),
                                                              "apcr": ((34, 36, 42), (104, 108, 116), True, None), "he": ((92, 120, 62), None, False, None),
                                                              # the same shells of the Flak 43 in the yellow of the air force: blue for incendiary, light blue for the
                                                              # larger charge, a white band for the mine shell; the one without tracer has no band
                                                              "flak_he": ((206, 164, 54), None, True, (196, 70, 52)),
                                                              "flak_hei": ((206, 164, 54), (64, 104, 168), True, (196, 70, 52)),
                                                              "flak_heiheavy": ((206, 164, 54), (126, 168, 214), True, (196, 70, 52)),
                                                              "flak_heinotracer": ((206, 164, 54), (64, 104, 168), False, None),
                                                              "flak_mine": ((206, 164, 54), None, True, TIP)}),
    # the rocket of the Sturmtiger: the "tracer" is the fire of its motor. No colour plate was found: olive like the 15 cm shells, grey for the hollow charge like Gr. 39 Hl
    # naval guns: no colour plate was found, so they follow the other shells. Black with the white tip of the ballistic cap, yellow for high explosive, with bare metal for the fuze
    # in the nose and a white tip for the cap of the shell with its fuze in the base
    "380mm_skc34": ("38 cm SK C/34", 380 / 88, {"ap": (BLACK, TIP, True, None), "he": ((206, 164, 54), (168, 170, 166), False, None), "hebase": ((206, 164, 54), TIP, False, None)}),
    "380": ("38 cm RW 61", 380 / 88, {"he": ((84, 96, 58), (168, 170, 166), True, None), "heat": ((122, 130, 130), (168, 170, 166), True, None)}),
    # bombs of the mortar: red brown, those for smoke with a white ring for their "Nb"
    "80": ("8 cm GrW 34", 1., {"he": ((126, 62, 46), (168, 170, 166), False, None), "smoke": ((126, 62, 46), (168, 170, 166), False, TIP)}),
}


def bomb():
    """The 8 cm Wurfgranate 34, 329 mm long: a drop with a tail tube and ten fins, which six boxes stand for."""
    m = Model(16., 0.)
    m.cyl((0, .115, 0), (0, .165, 0), .019, .010, 8, "tip", "Fuze")
    m.cyl((0, .035, 0), (0, .115, 0), .0407, .019, 8, "body", "Mortar bomb")
    m.cyl((0, .005, 0), (0, .035, 0), .0407, .0407, 8, "body")
    m.cyl((0, -.085, 0), (0, .005, 0), .015, .0407, 8, "body")
    m.cyl((0, -.164, 0), (0, -.085, 0), .013, .013, 6, "fins", "Tail with the fins")
    for a in range(3):
        d = np.array((np.cos(a * np.pi / 3), 0, np.sin(a * np.pi / 3))) * .039
        m.rod((0, -.160, 0) - d, (0, -.160, 0) + d, .005, "fins", h=.05, up=(0, 1, 0))
    return m.parts()


def rocket(k):
    """The round of the 38 cm RW 61, 1.49 m long: blunt body with the nozzles in its base and a short flame that widens behind them."""
    m, r = Model(16., 0.), .0435 * k
    m.cyl((0, -.172 * k, 0), (0, .050 * k, 0), r, r, 12, "body", "Rocket")
    m.cyl((0, .050 * k, 0), (0, .135 * k, 0), r, .026 * k, 12, "body")
    m.cyl((0, .135 * k, 0), (0, .172 * k, 0), .026 * k, .009 * k, 12, "tip", "Fuze")
    m.cyl((0, -.28 * k, 0), (0, -.173 * k, 0), .030 * k, .036 * k, 6, "tracer", "Fire of the motor: glows")
    m.cyl((0, -.62 * k, 0), (0, -.28 * k, 0), .006, .030 * k, 6, "tracer")
    return m.parts()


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
        if p.mat == "fins":
            C = o * (92, 94, 98) * (.9 + .2 * fbm(X, .9))[..., None]
        return C * .6 if N[1] < -.8 else C
    return f


def write(calibre):
    gun, k, rounds = GUNS[calibre]
    parts = rocket(k) if calibre == "380" else bomb() if calibre == "80" else shell(k)
    label = calibre if "mm" in calibre else calibre + "mm"
    height = -(-pack(parts, W) // 32) * 32
    for name, (body, tip, tracer, ring) in rounds.items():
        T = paint(parts, W, height, colour(k, body, tip, ring))
        if not tracer:
            T[paint([p for p in parts if p.mat == "tracer"], W, height, colour(k, body, tip, ring))[..., 3] > 0] = 0
        Image.fromarray(T).save(ASSETS / f"skins/wolffgermany_shell_{label}_{name}.png", optimize=True)
    projectile_class(f"ModelShellGerman{label.replace('_skc', 'SKC')}", f"Projectile of the {gun} at real size, with y forward. The skin tells the kinds of round apart.", parts, height)


def projectile_class(name, doc, parts, height, width=W):
    """Writes the model of a projectile, bomb or rocket, whose y points forward."""
    o = ["package com.flansmod.client.model.wolffgermany;", "", "import com.flansmod.client.tmt.ModelRendererTurbo;", "import com.flansmodultimate.client.model.ModelBase;", "",
         "/**", f" * {doc}", " */", f"public class {name} extends ModelBase", "{",
         f"    private static final int TEXTURE_X = {width};", f"    private static final int TEXTURE_Y = {height};", "",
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


LETTERS = {"A": ("0110", "1001", "1111", "1001", "1001"), "B": ("1110", "1001", "1110", "1001", "1110"), "C": ("0111", "1000", "1000", "1000", "0111")}


def round_icon(target, body, tip=None, ring=None, core=False, short=False, size=None, ogive=.80, letter=None, case_colour=(226, 180, 88)):
    """Icon of a round with the bottle-necked case of 75 x 640 mm, in the diagonal and the colours of the others. core: the slim shell with a hard core.
    short: the straight case of 75 x 243 mm, drawn larger, so that the round fills the icon as well.
    size: any other round in mm: whole length, length of the case, of its neck and of its shoulder, diameter of the shell and of the case.
    ogive: pointed part of the shell in front of the case. letter: stencilled on the shell."""
    S, N = 8, 64
    along, width = np.meshgrid((np.arange(N * S) + .5) / S, (np.arange(N * S) + .5) / S)
    # a from the tip to the base, b across
    a, b = (along + width - 4) / 2 ** .5, (along - width) / 2 ** .5
    K = 80 / 893  # pixels per mm
    nose, neck, shoulder, base = 290 * K, 395 * K, 470 * K, 80.
    r = np.select([a < 0, a < nose, a < neck, a < shoulder, a < base - 2, a <= base], [
        -1, 3.7 * np.clip(a / (nose * (.80 if not core else .92)), 0, 1) ** (.62 if not core else 1.25) + .55, 3.9, 3.9 + (a - neck) / (shoulder - neck) * 1.5, 5.4, 6.0], -1)
    if short:
        K = 78 / 500
        nose, base = 257 * K, 78.
        r = np.select([a < 0, a < nose, a < base - 2, a <= base], [-1, 5.5 * np.clip(a / (nose * .80), 0, 1) ** .62 + .5, 6.3, 7.0], -1)
    if size:
        whole, case, neck, shoulder, shell_width, case_width = size
        K = 76 / whole
        nose, neck, shoulder, base, R0, R1 = (whole - case) * K, (whole - case + neck) * K, (whole - case + neck + shoulder) * K, 76., shell_width * K / 2, case_width * K / 2
        r = np.select([a < 0, a < nose, a < neck, a < shoulder, a < base - 2, a <= base], [
            -1, (R0 - .45) * np.clip(a / (nose * (ogive if not core else .95)), 0, 1) ** (.62 if not core else 1.1) + .5, R0 + .25, R0 + .25 + (a - neck) / (shoulder - neck) * (R1 - R0 - .25), R1, R1 + .6], -1)
    elif core:
        r = np.where((a > nose * .62) & (a < nose * .74), 3.9, r)
    inside = np.abs(b) < r
    t = np.clip(b / np.maximum(r, .1), -1, 1)  # light from the upper right
    light = (.62 + .50 * np.clip(1 - np.abs(t - .5) / 1.3, 0, 1) ** 1.2)[..., None]
    C = np.where((a < nose)[..., None], np.array(tip if tip else body) * 1., np.array(case_colour))
    C = np.where(((a > nose * .28) & (a < nose))[..., None], np.array(body), C)
    if ring:
        C = np.where(((a > nose * .62) & (a < nose * .74))[..., None], np.array(ring), C)
    C = np.where(((a > nose * .88) & (a < nose * .98))[..., None], np.array((206, 120, 58)), C) * light * 1.05
    small = inside.reshape(N, S, N, S).mean((1, 3)) > .5
    weight = inside.reshape(N, S, N, S).sum((1, 3))[..., None].clip(1)
    C = (C * inside[..., None]).reshape(N, S, N, S, 3).sum((1, 3)) / weight
    pad = np.pad(small, 1)
    edge = (pad[:-2, 1:-1] | pad[2:, 1:-1] | pad[1:-1, :-2] | pad[1:-1, 2:]) & ~small
    out = np.zeros((N, N, 4))
    out[small] = np.c_[C[small], np.full(small.sum(), 255)]
    out[edge] = (18, 18, 22, 255)
    if letter:
        m = np.array([[c == "1" for c in row] for row in LETTERS[letter]])
        y = int((nose * .80 * 2 ** .5 + 4) / 2) - 3
        out[y:y + 5, y:y + 4][m] = (232, 230, 220, 255)
    Image.fromarray(out.clip(0, 255).astype("uint8")).save(ASSETS / f"item/{target}.png", optimize=True)


def bomb_icon(target, body, ring=None):
    """Icon of the 8 cm Wurfgranate 34 in the diagonal of the other rounds."""
    S, N = 8, 64
    along, width = np.meshgrid((np.arange(N * S) + .5) / S, (np.arange(N * S) + .5) / S)
    a, b = (along + width - 5) / 2 ** .5 * 329 / 78, (along - width) / 2 ** .5 * 329 / 78  # mm from the tip and across
    r = np.interp(a, (0, 8, 50, 75, 105, 130, 160, 200, 250, 268, 268.1, 329), (9, 11, 20, 32, 40, 40.7, 38, 28, 15, 13, 40, 40), left=-1, right=-1)
    inside = np.abs(b) < r
    light = (.62 + .50 * np.clip(1 - np.abs(np.clip(b / np.maximum(r, .1), -1, 1) - .5) / 1.3, 0, 1) ** 1.2)[..., None]
    C = np.where((a < 50)[..., None], np.array((176, 178, 174)) * 1., np.array(body))
    C = np.where((a > 250)[..., None], np.array((128, 132, 140)), C)
    if ring:
        C = np.where((np.abs(a - 165) < 11)[..., None], np.array(ring), C)
    C = C * light * 1.05
    C[(a > 268) & (np.abs((np.abs(b) + 9) % 18 - 9) < 2.6)] *= .35  # between the fins
    C[(np.abs(a - 50) < 2) | (np.abs(a - 118) < 2)] *= .6
    small = inside.reshape(N, S, N, S).mean((1, 3)) > .5
    weight = inside.reshape(N, S, N, S).sum((1, 3))[..., None].clip(1)
    C = (C * inside[..., None]).reshape(N, S, N, S, 3).sum((1, 3)) / weight
    pad = np.pad(small, 1)
    edge = (pad[:-2, 1:-1] | pad[2:, 1:-1] | pad[1:-1, :-2] | pad[1:-1, 2:]) & ~small
    out = np.zeros((N, N, 4))
    out[small] = np.c_[C[small], np.full(small.sum(), 255)]
    out[edge] = (18, 18, 22, 255)
    Image.fromarray(out.clip(0, 255).astype("uint8")).save(ASSETS / f"item/{target}.png", optimize=True)


def magazine_icon(target, body, ring=None, slim=False):
    """Icon of the ten-round box magazine of the 2 cm KwK 30 and 38, seen from the side with two rounds on top. slim: the rounds with a hard core."""
    S, N = 8, 64
    x, y = np.meshgrid((np.arange(N * S) + .5) / S, (np.arange(N * S) + .5) / S)
    C, inside, lines = np.zeros((N * S, N * S, 3)), np.zeros((N * S, N * S), bool), np.zeros((N * S, N * S), bool)

    def put(mask, colour, light):
        C[mask] = (np.array(colour) * light[..., None])[mask]
        inside[mask] = True

    # box with a pressed rim, two ribs and the grip at the bottom, leaning a little like the real one
    lean = (y - 20) * .07
    u = x - 4.5 - lean
    box = (u > 0) & (u < 53) & (y > 17) & (y < 57)
    light = .80 + .28 * np.clip(1 - u / 53, 0, 1)
    for a in (14, 36):
        light = np.where((u > a) & (u < a + 2.2), light * 1.28, np.where((u >= a + 2.2) & (u < a + 3.6), light * .66, light))
    light = np.where((y > 52) | (y < 19.5), light * 1.18, light)
    put(box, (78, 84, 92), light)
    put((u > 18) & (u < 35) & (y >= 57) & (y < 62) & ~((u > 22) & (u < 31) & (y < 60)), (66, 70, 78), np.ones_like(u))
    for row, top in ((1, 9.6), (0, 2.2)):
        a, b = x - 2 - row * .6, y - top - 3.7  # a from the tip to the base of the cartridge
        r = np.select([a < 0, a < 20, a < 25, a < 30, a < 55, a < 58], [
            -1, 2.5 * np.clip(a / (18 if slim else 14), 0, 1) ** (1.1 if slim else .62) + .35, 2.7, 2.7 + (a - 25) / 5 * .8, 3.5, 3.7], -1)
        t = np.clip(b / np.maximum(r, .1), -1, 1)
        light = .62 + .52 * np.clip(1 - np.abs(t + .45) / 1.3, 0, 1) ** 1.2
        colour = np.where((a < 20)[..., None], np.array(body) * 1., np.array((226, 180, 88)))
        if ring:
            colour = np.where(((a > 11) & (a < 14))[..., None], np.array(ring), colour)
        colour = np.where(((a > 17.5) & (a < 20))[..., None], np.array((206, 120, 58)), colour)
        m = np.abs(b) < r
        C[m] = (colour * light[..., None])[m]
        inside[m] = True
        lines |= (np.abs(b - r - .2) < .55) & (r > 0)
    C[lines & inside] *= .35
    small = inside.reshape(N, S, N, S).mean((1, 3)) > .5
    weight = inside.reshape(N, S, N, S).sum((1, 3))[..., None].clip(1)
    C = (C * inside[..., None]).reshape(N, S, N, S, 3).sum((1, 3)) / weight
    pad = np.pad(small, 1)
    edge = (pad[:-2, 1:-1] | pad[2:, 1:-1] | pad[1:-1, :-2] | pad[1:-1, 2:]) & ~small
    out = np.zeros((N, N, 4))
    out[small] = np.c_[C[small], np.full(small.sum(), 255)]
    out[edge] = (18, 18, 22, 255)
    Image.fromarray(out.clip(0, 255).astype("uint8")).save(ASSETS / f"item/{target}.png", optimize=True)


def curved_magazine_icon(target, body, tip=None, ring=None, slim=False):
    """Icon of two curved magazines with 20 rounds of the 2 cm Flak 30 and 38, one behind the other, with two rounds on top of the front one."""
    S, N = 8, 64
    x, y = np.meshgrid((np.arange(N * S) + .5) / S, (np.arange(N * S) + .5) / S)
    C, inside = np.zeros((N * S, N * S, 3)), np.zeros((N * S, N * S), bool)
    for dx, dy, shade in ((8, -6, .72), (0, 0, 1.)):
        t = np.clip((y - 15 - dy) / 47, 0, 1)
        u, low = x - 11.5 - dx + 11 * t ** 1.9, 61 + dy - .09 * (x - dx)  # the magazine bends to the side of the tips
        line = (np.abs(u) < .7) | (np.abs(u - 43) < .7) | (np.abs(y - low) < .7) | (np.abs(y - 15 - dy) < .7)
        box = (u > -.7) & (u < 43.7) & (y > 14.3 + dy) & (y < low + .7)
        light = .84 + .26 * np.clip(1 - u / 43, 0, 1)
        for a in (11, 30):
            light = np.where((u > a) & (u < a + 2.2), light * 1.28, np.where((u >= a + 2.2) & (u < a + 3.6), light * .66, light))
        light = np.where((y > low - 4) | (y < 17.5 + dy), light * 1.20, light)
        C[box] = (np.array((78, 84, 92)) * (light * shade * np.where(line, .25, 1))[..., None])[box]
        inside |= box
    for row, top in ((1, 8.2), (0, 1.2)):
        a, b = (x - 4 - row * .6) / .86, y - top - 3.7  # a from the tip to the base of the cartridge
        r = np.select([a < 0, a < 20, a < 25, a < 30, a < 55, a < 58], [
            -1, 2.5 * np.clip(a / (18 if slim else 14), 0, 1) ** (1.1 if slim else .62) + .35, 2.7, 2.7 + (a - 25) / 5 * .8, 3.5, 3.7], -1)
        light = .62 + .52 * np.clip(1 - np.abs(np.clip(b / np.maximum(r, .1), -1, 1) + .45) / 1.3, 0, 1) ** 1.2
        colour = np.where((a < 20)[..., None], np.array(body) * 1., np.array((226, 180, 88)))
        if tip:
            colour = np.where((a < 7)[..., None], np.array(tip), colour)
        if ring:
            colour = np.where(((a > 11) & (a < 14.5))[..., None], np.array(ring), colour)
        colour = np.where(((a > 17.5) & (a < 20))[..., None], np.array((206, 120, 58)), colour)
        m, edge = np.abs(b) < r, (np.abs(b) < r + .9) & (r > 0)
        C[edge] = (24, 24, 28)
        C[m] = (colour * light[..., None])[m]
        inside |= edge
    small = inside.reshape(N, S, N, S).mean((1, 3)) > .5
    weight = inside.reshape(N, S, N, S).sum((1, 3))[..., None].clip(1)
    C = (C * inside[..., None]).reshape(N, S, N, S, 3).sum((1, 3)) / weight
    pad = np.pad(small, 1)
    edge = (pad[:-2, 1:-1] | pad[2:, 1:-1] | pad[1:-1, :-2] | pad[1:-1, 2:]) & ~small
    out = np.zeros((N, N, 4))
    out[small] = np.c_[C[small], np.full(small.sum(), 255)]
    out[edge] = (18, 18, 22, 255)
    Image.fromarray(out.clip(0, 255).astype("uint8")).save(ASSETS / f"item/{target}.png", optimize=True)


def clip_icon(target, body, tip=None, ring=None, slim=False):
    """Icon of a clip with the eight rounds of 37 x 263 mm of the Flak 43, one above the other with their bases in the strip."""
    S, N = 8, 64
    x, y = np.meshgrid((np.arange(N * S) + .5) / S, (np.arange(N * S) + .5) / S)
    C, inside = np.zeros((N * S, N * S, 3)), np.zeros((N * S, N * S), bool)
    for i in range(8):
        a, b = x - 1.5, y - 4.5 - 7.85 * i  # a from the tip to the base of the cartridge
        r = np.select([a < 0, a < 17, a < 22, a < 26, a < 56], [-1, 2.4 * np.clip(a / (16 if slim else 12), 0, 1) ** (1.1 if slim else .62) + .3, 2.5, 2.5 + (a - 22) / 4 * .8, 3.35], -1)
        light = .62 + .52 * np.clip(1 - np.abs(np.clip(b / np.maximum(r, .1), -1, 1) + .45) / 1.3, 0, 1) ** 1.2
        colour = np.where((a < 17)[..., None], np.array(body) * 1., np.array((226, 180, 88)))
        if tip:
            colour = np.where((a < 6)[..., None], np.array(tip), colour)
        if ring:
            colour = np.where(((a > 9) & (a < 12))[..., None], np.array(ring), colour)
        colour = np.where(((a > 14.5) & (a < 17))[..., None], np.array((206, 120, 58)), colour)
        m, edge = np.abs(b) < r, (np.abs(b) < r + .8) & (r > 0)
        C[edge & ~inside] = (24, 24, 28)
        C[m] = (colour * light[..., None])[m]
        inside |= edge
    strip = (x > 53) & (x < 61.5) & (y > 1.5) & (y < 62.5)
    light = np.where(x < 54.2, 1.3, np.where(x > 60, .6, 1.)) * np.where(np.abs((y - 4.5) % 7.85 - 3.9) < .6, .55, 1)
    C[strip] = (np.array((78, 84, 92)) * light[..., None])[strip]
    inside |= strip
    small = inside.reshape(N, S, N, S).mean((1, 3)) > .5
    weight = inside.reshape(N, S, N, S).sum((1, 3))[..., None].clip(1)
    C = (C * inside[..., None]).reshape(N, S, N, S, 3).sum((1, 3)) / weight
    pad = np.pad(small, 1)
    edge = (pad[:-2, 1:-1] | pad[2:, 1:-1] | pad[1:-1, :-2] | pad[1:-1, 2:]) & ~small
    out = np.zeros((N, N, 4))
    out[small] = np.c_[C[small], np.full(small.sum(), 255)]
    out[edge] = (18, 18, 22, 255)
    Image.fromarray(out.clip(0, 255).astype("uint8")).save(ASSETS / f"item/{target}.png", optimize=True)


def belt_icon(target, body, rounds=5):
    """Icon of a belt with the rounds of 7.92 x 94 mm of the EW 141, standing side by side in their links."""
    S, N = 8, 64
    x, y = np.meshgrid((np.arange(N * S) + .5) / S, (np.arange(N * S) + .5) / S)
    C, inside = np.zeros((N * S, N * S, 3)), np.zeros((N * S, N * S), bool)
    step = 60 / rounds
    for i in range(rounds):
        middle = 2 + step * (i + .5)
        a, b = y - 2, x - middle  # a from the tip to the base, 118 mm are 60 pixels
        # long tapering case with a sharp shoulder; the thin bullet is drawn wider than it is, or it would vanish
        r = np.select([a < 0, a < 12, a < 17, a < 23, a < 57, a < 60], [-1, 1.9 * np.clip(a / 10, 0, 1) ** .7 + .2, 2.3, 2.3 + (a - 17) / 6 * 2.1, 4.4 + (a - 23) / 34 * .5, 5.2], -1)
        light = .62 + .52 * np.clip(1 - np.abs(np.clip(b / np.maximum(r, .1), -1, 1) + .45) / 1.3, 0, 1) ** 1.2
        colour = np.where((a < 12)[..., None], np.array(body) * 1., np.array((226, 180, 88)))
        link = ((a > 29) & (a < 34)) | ((a > 43) & (a < 48))
        m = np.abs(b) < np.where(link, np.maximum(r, step / 2 + .1), r)
        colour = np.where(link[..., None], np.array((112, 118, 128)), colour)
        C[m] = (colour * light[..., None])[m]
        inside |= m
        C[(np.abs(np.abs(b) - r) < .5) & (r > 0) & inside] *= .5
    small = inside.reshape(N, S, N, S).mean((1, 3)) > .5
    weight = inside.reshape(N, S, N, S).sum((1, 3))[..., None].clip(1)
    C = (C * inside[..., None]).reshape(N, S, N, S, 3).sum((1, 3)) / weight
    pad = np.pad(small, 1)
    edge = (pad[:-2, 1:-1] | pad[2:, 1:-1] | pad[1:-1, :-2] | pad[1:-1, 2:]) & ~small
    out = np.zeros((N, N, 4))
    out[small] = np.c_[C[small], np.full(small.sum(), 255)]
    out[edge] = (18, 18, 22, 255)
    Image.fromarray(out.clip(0, 255).astype("uint8")).save(ASSETS / f"item/{target}.png", optimize=True)


def drum_icon(target, body, tip=None, ring=None, slim=False):
    """Icon of a drum of the 3 cm Flakvierling 103/38 with the end of its belt of 30 x 184 mm rounds on top."""
    S, N = 8, 64
    x, y = np.meshgrid((np.arange(N * S) + .5) / S, (np.arange(N * S) + .5) / S)
    C, inside = np.zeros((N * S, N * S, 3)), np.zeros((N * S, N * S), bool)

    def lay(mask, colour, light):
        C[mask] = (np.broadcast_to(np.array(colour) * 1., (*x.shape, 3)) * (light if np.ndim(light) else np.full(x.shape, light))[..., None])[mask]
        inside[mask] = True

    # the drum from the side and a little from its end: long as a round, 28 cm across
    cx, cy, rx, ry = 50., 42.5, 9., 20.
    end = ((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2
    hull = (np.abs(y - cy) < ry) & (x > 11) & (x < cx) | (((x - 11) / rx) ** 2 + ((y - cy) / ry) ** 2 < 1) | (end < 1)
    grown = (np.abs(y - cy) < ry + .9) & (x > 11) & (x < cx) | (((x - 11) / (rx + .9)) ** 2 + ((y - cy) / (ry + .9)) ** 2 < 1) | (((x - cx) / (rx + .9)) ** 2 + ((y - cy) / (ry + .9)) ** 2 < 1)
    lay(grown, (24, 24, 28), 1.)
    sand = (186, 162, 108)
    k = (y - cy) / ry
    bow = x - rx * np.sqrt(np.clip(1 - k ** 2, 0, 1))  # the bands follow the curve of the end
    light = .50 + .62 * np.clip(1 - np.abs(k + .45) / 1.4, 0, 1)
    light = np.where((np.abs(bow - 10) < 1.1) | (np.abs(bow - 32) < 1.1), light * .62, light)
    lay(hull, sand, light)
    lay(end < 1, sand, np.where(end > .80, 1.12, np.where((end > .58) & (end < .70), .62, .86)))
    lay(end < .05, (40, 40, 44), 1.)
    for i, top in enumerate((1.0, 9.2)):
        a, b = x - 3 - 2 * i, y - top - 4.2  # a from the tip to the base of the cartridge, 299 mm are 56 pixels
        r = np.select([a < 0, a < 20, a < 24, a < 28, a < 53, a < 56], [
            -1, 2.9 * np.clip(a / (17 if slim else 11), 0, 1) ** (1.1 if slim else .62) + .3, 3.1, 3.1 + (a - 24) / 4 * .8, 3.9, 4.1], -1)
        light = .62 + .52 * np.clip(1 - np.abs(np.clip(b / np.maximum(r, .1), -1, 1) + .45) / 1.3, 0, 1) ** 1.2
        lay((np.abs(b) < r + .9) & (r > 0), (24, 24, 28), 1.)
        colour = np.where((a < 20)[..., None], np.array(body) * 1., np.array((226, 180, 88)))
        for on, paint_ in ((a < 6, tip), ((a > 12) & (a < 15), ring), ((a > 17.5) & (a < 20), (206, 120, 58))):
            if paint_:
                colour = np.where(on[..., None], np.array(paint_), colour)
        link = ((a > 31) & (a < 36)) | ((a > 44) & (a < 49))
        lay((np.abs(b) < np.where(link, 4.3, r)) & (r > 0), np.where(link[..., None], np.array((112, 118, 128)), colour), light)
    small = inside.reshape(N, S, N, S).mean((1, 3)) > .5
    weight = inside.reshape(N, S, N, S).sum((1, 3))[..., None].clip(1)
    C = (C * inside[..., None]).reshape(N, S, N, S, 3).sum((1, 3)) / weight
    pad = np.pad(small, 1)
    edge = (pad[:-2, 1:-1] | pad[2:, 1:-1] | pad[1:-1, :-2] | pad[1:-1, 2:]) & ~small
    out = np.zeros((N, N, 4))
    out[small] = np.c_[C[small], np.full(small.sum(), 255)]
    out[edge] = (18, 18, 22, 255)
    Image.fromarray(out.clip(0, 255).astype("uint8")).save(ASSETS / f"item/{target}.png", optimize=True)


def main():
    for calibre in GUNS:
        write(calibre)
    recoloured("wolffgermany_shell_88mmkwk36ap", "wolffgermany_shell_88mmkwk36ap_early", without_tip)
    recoloured("wolffgermany_shell_75mmkwk40he", "wolffgermany_shell_75mmkwk40heat", grey_shell)
    recoloured("wolffgermany_shell_75mmkwk40he", "wolffgermany_shell_75mmkwk40smoke", white_ring)
    dark = (52, 54, 66)
    round_icon("wolffgermany_shell_75mmkwk42ap", dark, TIP, (196, 44, 38))
    round_icon("wolffgermany_shell_75mmkwk42apcr", dark, core=True)
    round_icon("wolffgermany_shell_75mmkwk42he", (104, 138, 70), TIP)
    round_icon("wolffgermany_shell_75mmkwk37ap", dark, TIP, (196, 44, 38), short=True)
    round_icon("wolffgermany_shell_75mmkwk37he", (104, 138, 70), TIP, short=True)
    round_icon("wolffgermany_shell_75mmkwk37heat", (134, 142, 142), short=True)
    round_icon("wolffgermany_shell_75mmkwk37smoke", (104, 138, 70), ring=TIP, short=True)
    # case of 88 x 822 mm
    size = (1130, 822, 100, 60, 88, 145)
    round_icon("wolffgermany_shell_88mmkwk43ap", dark, TIP, size=size)
    round_icon("wolffgermany_shell_88mmkwk43apcr", dark, core=True, size=size)
    round_icon("wolffgermany_shell_88mmkwk43he", (230, 186, 62), size=size)
    round_icon("wolffgermany_shell_88mmkwk43heat", (134, 142, 142), size=size)
    # naval gun of the submarines, case of 88 x 385 mm
    size = (760, 385, 60, 30, 88, 100)
    round_icon("wolffgermany_shell_88mmskc35ap", dark, TIP, size=size)
    round_icon("wolffgermany_shell_88mmskc35he", (230, 186, 62), size=size)
    round_icon("wolffgermany_shell_88mmskc35incendiary", (230, 186, 62), ring=(206, 46, 38), size=size)
    # case of 88 x 571 mm, clockwork fuze of aluminium
    round_icon("wolffgermany_shell_88mmflak36hetime", (230, 186, 62), (176, 178, 174), size=(932, 571, 95, 50, 88, 112))
    # the Bismarck: fixed rounds of 105 x 769 and 37 x 380 mm; shell and main cartridge of the larger guns, whose cases are 865 and 900 mm long. The slim rounds
    # are drawn a little thicker than they are
    size = (1163, 769, 90, 60, 115, 138)
    round_icon("wolffgermany_shell_105mmskc33ap", dark, TIP, size=size)
    round_icon("wolffgermany_shell_105mmskc33he", (230, 186, 62), (176, 178, 174), size=size)
    round_icon("wolffgermany_shell_105mmskc33incendiary", (230, 186, 62), (176, 178, 174), (206, 46, 38), size=size)
    size = (1555, 865, 90, 50, 155, 180)
    round_icon("wolffgermany_shell_150mmskc28ap", dark, TIP, size=size)
    round_icon("wolffgermany_shell_150mmskc28hebase", (230, 186, 62), TIP, size=size)
    round_icon("wolffgermany_shell_150mmskc28he", (230, 186, 62), (176, 178, 174), size=size)
    round_icon("wolffgermany_shell_150mmskc28incendiary", (230, 186, 62), (176, 178, 174), (206, 46, 38), size=size)
    size = (2600, 900, 1, 1, 380, 420)
    round_icon("wolffgermany_shell_380mmskc34ap", dark, TIP, size=size)
    round_icon("wolffgermany_shell_380mmskc34hebase", (230, 186, 62), TIP, size=size)
    round_icon("wolffgermany_shell_380mmskc34he", (230, 186, 62), (176, 178, 174), size=size)
    size = (516, 380, 40, 30, 44, 60)
    round_icon("wolffgermany_shell_37mmskc30ap", dark, size=size)
    round_icon("wolffgermany_shell_37mmskc30he", (230, 186, 62), ring=(206, 62, 44), size=size)
    # case of 105 x 155 mm, loaded after the shell
    howitzer = dict(size=(600, 155, 1, 1, 105, 118), ogive=.58)
    round_icon("wolffgermany_shell_105mmstuh42ap", dark, (206, 46, 38), **howitzer)
    round_icon("wolffgermany_shell_105mmstuh42apearly", dark, **howitzer)
    round_icon("wolffgermany_shell_105mmstuh42he", (104, 138, 70), (176, 178, 174), **howitzer)
    round_icon("wolffgermany_shell_105mmstuh42smoke", (104, 138, 70), ring=TIP, **howitzer)
    for version in "ABC":
        round_icon(f"wolffgermany_shell_105mmstuh42heat{version.lower()}", (104, 138, 70), ring=(206, 46, 38), letter=version, **howitzer)
    # short case of 158 x 113 mm, loaded after the shell
    infantry = dict(size=(773, 113, 1, 1, 149, 158), ogive=.62)
    olive, fuze = (94, 110, 62), (176, 178, 174)
    round_icon("wolffgermany_shell_150mmsig33he", olive, fuze, **infantry)
    round_icon("wolffgermany_shell_150mmsig33smoke", olive, fuze, TIP, **infantry)
    round_icon("wolffgermany_shell_150mmsig33heat", olive, fuze, letter="A", size=(685, 113, 1, 1, 149, 158), ogive=.50)
    # rocket of 380 x 1489 mm; what is the case of the others is its ring of nozzles
    rocket_size = dict(size=(1489, 130, 1, 1, 372, 372), ogive=.50, case_colour=(104, 106, 108))
    round_icon("wolffgermany_shell_380mmrw61he", olive, fuze, **rocket_size)
    round_icon("wolffgermany_shell_380mmrw61heat", (134, 142, 142), fuze, letter="A", **rocket_size)
    # case of 128 x 869 mm, loaded after the shell
    size = (1300, 869, 118, 62, 128, 192)
    round_icon("wolffgermany_shell_128mmpak44ap", dark, TIP, size=size)
    round_icon("wolffgermany_shell_128mmpak44apearly", dark, size=size)
    round_icon("wolffgermany_shell_128mmpak44he", (104, 138, 70), size=size)
    # case of 158 x 260 mm, loaded after the shell: letters for the concrete piercing shell and the hollow charge, a second light ring tells Gr. 36 from Gr. 19
    field = dict(size=(930, 260, 1, 1, 149, 158), ogive=.66)
    round_icon("wolffgermany_shell_150mmsfh18he", olive, fuze, **field)
    round_icon("wolffgermany_shell_150mmsfh18hefes", olive, fuze, (118, 122, 126), **field)
    round_icon("wolffgermany_shell_150mmsfh18concrete", olive, letter="B", **field)
    round_icon("wolffgermany_shell_150mmsfh18heat", olive, fuze, letter="A", size=(840, 260, 1, 1, 149, 158), ogive=.55)
    round_icon("wolffgermany_shell_150mmsfh18smoke", olive, fuze, TIP, **field)
    round_icon("wolffgermany_shell_150mmsfh18smokeearly", (122, 128, 104), fuze, TIP, **field)
    # case of 105 x 445 mm, and of 128 x 958 mm of the K 40: shell and cartridge apart as well
    gun = dict(size=(900, 445, 1, 1, 105, 118), ogive=.62)
    round_icon("wolffgermany_shell_105mmk18ap", dark, (206, 46, 38), **gun)
    round_icon("wolffgermany_shell_105mmk18he", (104, 138, 70), (176, 178, 174), **gun)
    flak = dict(size=(1440, 958, 110, 70, 128, 170))
    round_icon("wolffgermany_shell_128mmk40ap", dark, **flak)
    round_icon("wolffgermany_shell_128mmk40he", (104, 138, 70), (176, 178, 174), **flak)
    # cases of 37 x 249, 50 x 289 and 50 x 420 mm
    green_shell = (104, 138, 70)
    for name, size in (("37mmkwk36", (340, 249, 28, 14, 37, 50)), ("50mmkwk38", (455, 289, 42, 26, 50, 73)), ("50mmkwk39", (590, 420, 48, 34, 50, 73))):
        long = name != "37mmkwk36"
        round_icon(f"wolffgermany_shell_{name}ap", dark, TIP if long else None, size=size)
        round_icon(f"wolffgermany_shell_{name}apcr", dark, None if long else (122, 126, 136), core=True, size=size)
        round_icon(f"wolffgermany_shell_{name}he", green_shell, size=size)
        if long:
            round_icon(f"wolffgermany_shell_{name}apearly", dark, size=size)
    # case of 47 x 405 mm
    size = (535, 405, 50, 54, 47, 64)
    round_icon("wolffgermany_shell_47mmpaktap", dark, size=size)
    round_icon("wolffgermany_shell_47mmpaktapumg", dark, TIP, size=size)
    round_icon("wolffgermany_shell_47mmpaktapcr", dark, core=True, size=(481, 405, 50, 54, 47, 64))
    round_icon("wolffgermany_shell_47mmpakthe", green_shell, size=(570, 405, 50, 54, 47, 64))
    # cases of 37 x 268 mm with a rim; the first armour piercing shells had no ballistic cap
    for name, tip in (("37mmkwk34t", None), ("37mmkwk38t", (206, 46, 38))):
        size = (350, 268, 30, 20, 37, 49)
        round_icon(f"wolffgermany_shell_{name}ap", dark, tip, size=size)
        round_icon(f"wolffgermany_shell_{name}apearly", dark, tip, size=(335, 268, 30, 20, 37, 47))
        round_icon(f"wolffgermany_shell_{name}apcr", dark, (122, 126, 136), core=True, size=size)
        round_icon(f"wolffgermany_shell_{name}he", green_shell, size=size)
    round_icon("wolffgermany_shell_50mmkwk39apcrheavy", dark, (122, 126, 136), core=True, size=(590, 420, 48, 34, 50, 73))
    # cases of 75 x 714 mm with a rim, for the Pak 36(r) with a wider neck. Its rounds had a white tip to tell them from those of the Pak 40
    for name, tip, size in (("75mmpak40", None, (969, 714, 95, 65, 75, 100)), ("76mmpak36r", TIP, (990, 714, 95, 50, 76, 100))):
        round_icon(f"wolffgermany_shell_{name}ap", dark, tip, (196, 44, 38), size=size)
        round_icon(f"wolffgermany_shell_{name}apcr", dark, tip, core=True, size=size)
        round_icon(f"wolffgermany_shell_{name}he", green_shell, tip, size=size)
        round_icon(f"wolffgermany_shell_{name}heat", (134, 142, 142), tip, size=size)
    round_icon("wolffgermany_shell_75mmpak40smoke", green_shell, ring=TIP, size=(969, 714, 95, 65, 75, 100))
    bomb_icon("wolffgermany_shell_80mmgrw34he", (150, 76, 56))
    bomb_icon("wolffgermany_shell_80mmgrw34smoke", (150, 76, 56), TIP)
    magazine_icon("wolffgermany_shell_20mmkwk30ap", dark, (224, 184, 56))
    magazine_icon("wolffgermany_shell_20mmkwk30apcr", dark, slim=True)
    magazine_icon("wolffgermany_shell_20mmkwk30he", (230, 186, 62))
    yellow, red, blue = (230, 186, 62), (206, 62, 44), (62, 112, 196)
    for name, look in {"he": (yellow, None, red), "hei": (yellow, blue, red), "mine": (yellow, None, TIP), "heground": (yellow,), "ap": (dark, None, (224, 184, 56)),
                       "api": (dark, None, blue), "aphe": (dark, yellow, (224, 184, 56))}.items():
        curved_magazine_icon(f"wolffgermany_shell_20mmflak38{name}", *look)
    curved_magazine_icon("wolffgermany_shell_20mmflak38apcr", dark, slim=True)
    for name, look in {"he": (yellow, None, red), "hei": (yellow, blue, red), "heiheavy": (yellow, (126, 176, 226), red), "heinotracer": (yellow, blue), "mine": (yellow, None, TIP),
                       "aphe": (dark,)}.items():
        clip_icon(f"wolffgermany_shell_37mmflak43{name}", *look)
    clip_icon("wolffgermany_shell_37mmflak43apcr", dark, (122, 126, 136), slim=True)
    for name, look in {"mine": (yellow, None, (70, 150, 66)), "he": (yellow, None, red), "incendiary": (blue,), "aphe": (dark, None, red), "api": (dark, None, blue)}.items():
        drum_icon(f"wolffgermany_shell_30mmmk103{name}", *look)
    drum_icon("wolffgermany_shell_30mmmk103apcr", dark, (122, 126, 136), red, slim=True)
    belt_icon("wolffgermany_belt_79mmew141", dark)


if __name__ == "__main__":
    main()
