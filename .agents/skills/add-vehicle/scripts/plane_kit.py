"""What planes need beyond vehicle_kit: lofted hulls and wings, the sections of ModelPlane and the writer of its class.

Builder and type file: x forward, y up, z to the right. The model of a plane has its nose at -x and is the half turn of that: (-x, y, -z).
Control surfaces turn about their hinge, propeller blades about the hub, and the gear, the landing flaps and the canopy about the point of their section.
"""
import copy

import numpy as np

from vehicle_kit import Model, Part, disc, frame, number, read_back, save_class, shape_box

TURN = np.array((-1, 1, -1.))
PLAIN = ("bodyModel", "noseModel", "leftWingModel", "rightWingModel", "tailModel", "leftWingWheelModel", "rightWingWheelModel")
HINGED = ("yawFlapModel", "pitchFlapLeftModel", "pitchFlapRightModel", "pitchFlapLeftWingModel", "pitchFlapRightWingModel")
# section -> field of its point in ModelPlane
ANIMATED = {"leftAnimWingWheelModel": "leftWingWheelAttach", "rightAnimWingWheelModel": "rightWingWheelAttach", "tailAnimWheelModel": "tailWheelAttach",
            "leftAnimWingFlapModel": "leftWingFlapAttach", "rightAnimWingFlapModel": "rightWingFlapAttach", "doorAnimModel": "doorAttach",
            "bodyAnimCoverModel1": "bodyCover1Attach", "bodyAnimCoverModel2": "bodyCover2Attach"}  # covers of the left and the right wheel bay
PROPELLER = "propellerModels"
GUN = "gunTurnModel", "gunRaiseModel"  # gun of a passenger: the parts that only turn, and those that are also raised
LONGEST_METHOD = 380  # boxes; the bytecode of a method ends at 64 KB


class Plane(Model):
    """A model with the sections of ModelPlane. Points of hinges and of animated sections are in metres of the builder."""

    def __init__(self, units=16., ground=0.):
        super().__init__(units, ground)
        self.sections = {k: [] for k in (*PLAIN, *HINGED, *ANIMATED, PROPELLER, *GUN)}
        self.points = {}
        self.blades, self.hub, self.hubs, self.gun = 0, None, [], None

    def at(self, section, point=None):
        """Goes on in a section; point: its hinge or the point about which the game moves it."""
        self.current = section
        if point is not None:
            self.points[section] = self.units([point])[0]

    def propeller(self, hub, blades, *others):
        """Boxes of the section propellerModels belong to the spinner, unless they have the attribute blade: these stand on every blade.

        others: hubs of further engines, which get copies of the propeller at the first hub."""
        self.at(PROPELLER)
        self.hubs = list(self.units([hub, *others]))
        self.hub, self.blades = self.hubs[0], blades

    def passenger_gun(self, name, pivot):
        """Goes on in the gun that a passenger aims, drawn aiming backwards. gunTurnModel holds its mount, gunRaiseModel the gun."""
        self.gun = name, self.units([pivot])[0]
        self.at(GUN[0])

    def hexa(self, a, b, material, note=None, hide=(), flat="", **extra):
        """Box between two quads of four points, each in the order low left, low right, high right, high left.

        Faces: left is the side of the second and third point, right that of the first and fourth, top the low side, bottom the high side,
        front the quad a and back the quad b.
        """
        return self.add(Part(self.units([*a, *b]), material, hide=hide, flat=flat), note, **extra)

    def loft(self, x0, ring0, x1, ring1, material, note=None, ends=(), top=True, bottom=True, **extra):
        """Hull between two cross-sections. A ring is a list of (height, half width) from the lowest to the highest level, as many in both.

        ends: "front" for the cap at x0 and "back" for that at x1 where they show; top, bottom: whether the lid of the highest and the lowest slab shows.
        """
        n = len(ring0) - 1
        for i in range(n):
            quads = [[(x, r[i][0], -r[i][1]), (x, r[i][0], r[i][1]), (x, r[i + 1][0], r[i + 1][1]), (x, r[i + 1][0], -r[i + 1][1])] for x, r in ((x0, ring0), (x1, ring1))]
            hide = [k for k in ("front", "back") if k not in ends] + ["top"] * (i > 0 or not bottom) + ["bottom"] * (i < n - 1 or not top)
            self.hexa(*quads, material, note, hide=hide, flat="w" if len(hide) == 4 else "", **extra)

    def skin(self, x0, ring0, x1, ring1, thickness, material, note=None, **extra):
        """The same as loft, but only its two side walls, open at the top and seen from both sides."""
        for i in range(len(ring0) - 1):
            for s in (-1, 1):
                quads = []
                for x, r in ((x0, ring0), (x1, ring1)):
                    (ya, wa), (yb, wb) = r[i], r[i + 1]
                    q = [(x, ya, s * (wa - thickness)), (x, ya, s * wa), (x, yb, s * wb), (x, yb, s * (wb - thickness))]
                    quads.append(q if s > 0 else [q[1], q[0], q[3], q[2]])
                self.hexa(*quads, material, note, hide=("front", "back", "top") + (("bottom",) if i < len(ring0) - 2 else ()), flat="w", **extra)

    def wing(self, a, b, material, note=None, ends=(), hide=(), **extra):
        """Piece of a wing between two profiles. A profile holds two columns of the airfoil: ((x, top, bottom), (x, top, bottom), z), the first one in front.

        ends: "front" and "back" for the faces at the profiles a and b where they show. hide: "left" for the rear face, "right" for the front face.
        """
        quads = [[(q[0], q[2], z), (r[0], r[2], z), (r[0], r[1], z), (q[0], q[1], z)] for q, r, z in (a, b)]
        return self.hexa(*quads, material, note, hide=[k for k in ("front", "back") if k not in ends] + list(hide), **extra)

    def round(self, rings, sides, material, note=None, up=(0, 1, 0), caps=(False, False), **extra):
        """Body of revolution through (point, radius) pairs on one line."""
        points = [np.array(p, float) for p, _ in rings]
        axis = points[-1] - points[0]
        axis /= np.linalg.norm(axis)
        u = np.array(up, float) if abs(axis @ np.array(up, float)) < .98 else np.array((1., 0, 0))
        for i in range(len(rings) - 1):
            length = np.linalg.norm(points[i + 1] - points[i])
            slabs = disc(frame(points[i], axis, u), sides, rings[i][1], 0, rings[i + 1][1], length)
            for q in slabs:
                # around a slab: two points of the first circle edge at the near end, then at the far end; the faces between the slabs are its ends
                caps_hidden = ([] if caps[0] and i == 0 else ["top"]) + ([] if caps[1] and i == len(rings) - 2 else ["bottom"])
                inner = [k for k, j in (("front", 0), ("back", 4)) if not self._rim(q, j, points[i], axis, rings[i][1], sides)]
                self.add(Part(self.units(q), material, hide=caps_hidden + inner), note, **extra)

    @staticmethod
    def _rim(q, j, centre, axis, radius, sides):
        """Whether the end of a slab lies on the border of the round body and not between two slabs."""
        mid = (np.array(q[j]) + np.array(q[j + 1])) / 2 - centre
        mid -= axis * (mid @ axis)
        return np.linalg.norm(mid) > radius * np.cos(np.pi / sides) * .98

    def standing(self):
        """Blades as the game places them at rest, in units of the builder."""
        out = []
        for i in range(self.blades):
            t = 2 * np.pi * i / self.blades
            R = np.array([[1, 0, 0], [0, np.cos(t), -np.sin(t)], [0, np.sin(t), np.cos(t)]])
            for p in self.sections[PROPELLER]:
                if getattr(p, "blade", False):
                    q = copy.copy(p)
                    q.P = (p.P - self.hub) @ R.T + self.hub
                    out.append(q)
        out += [p for p in self.sections[PROPELLER] if not getattr(p, "blade", False)]
        first = list(out)
        for hub in self.hubs[1:]:
            for p in first:
                q = copy.copy(p)
                q.P = p.P + hub - self.hub
                out.append(q)
        return out

    def turned(self, section, angles, shift=(0, 0, 0)):
        """Parts of an animated section as the game shows them after RotationX, Y, Z and the position shift of the definition (in units of the model)."""
        a, b, c = np.radians(angles)
        rx = np.array([[1, 0, 0], [0, np.cos(a), -np.sin(a)], [0, np.sin(a), np.cos(a)]])
        ry = np.array([[np.cos(b), 0, np.sin(b)], [0, 1, 0], [-np.sin(b), 0, np.cos(b)]])
        rz = np.array([[np.cos(c), -np.sin(c), 0], [np.sin(c), np.cos(c), 0], [0, 0, 1]])
        R, o = rx @ ry @ rz, self.points[section]
        out = []
        for p in self.sections[section]:
            q = copy.copy(p)
            q.P = ((((p.P - o) * TURN) @ R.T) + shift) * TURN + o
            out.append(q)
        return out

    def scene(self, links=(), variant=None, attached=(), moved=None):
        """The parked plane. links: unused, planes have no tracks. moved: section -> parts that replace it, such as the retracted gear from turned()."""
        moved = moved or {}
        skip = {k for name, arrays in self.attachments.items() if name not in attached for k in arrays} | {PROPELLER}
        parts = [p for k in self.sections if k not in skip for p in moved.get(k, self.sections[k])] + self.standing()
        return [p for p in parts if p.shown(variant)]

    def report(self, variants=(None,)):
        print({k: len(v) for k, v in self.sections.items() if v})
        for v in variants:
            q = self.scene(variant=v)
            P = np.concatenate([p.P for p in q])
            print(v, "boxes drawn", len(q), "size in m", ((P.max(0) - P.min(0)) / self.U).round(3))


def write_plane(model, path, name, package, doc, texture):
    """Writes the ModelPlane class of a plane. texture: width and height in units."""
    _write(model, {k: k for k, v in model.sections.items() if v and not any(k in a for a in model.attachments.values())}, path, name, package, doc, texture)


def write_plane_attachment(model, attachment, path, name, package, doc, texture):
    """Writes the class of an attachment in the frame and with the texture of its plane. Its sections must name plain or animated arrays."""
    _write(model, model.attachments[attachment], path, name, package, doc, texture)


def _write(model, fields, path, name, package, doc, texture):
    body, calls, attach, statistics = [], [], [], [0, 0.]

    def lines(array, i, boxes, origin):
        out = []
        for n, p in enumerate(boxes):
            q = copy.copy(p)
            q.P = (p.P * TURN - origin).round(3)
            arguments = shape_box(q)
            statistics[0], statistics[1] = statistics[0] + 1, max(statistics[1], np.abs(read_back(arguments) - q.P).max())
            out += [f"        {array}[{i}] = new ModelRendererTurbo(this, {p.uv[0]}, {p.uv[1]}, TEXTURE_X, TEXTURE_Y);"] if n == 0 \
                else [f"        {array}[{i}].setTextureOffset({p.uv[0]}, {p.uv[1]});"]
            out.append(f"        {array}[{i}].addShapeBox({arguments});")
        return out + [f"        {array}[{i}].setRotationPoint({', '.join(map(number, origin))});"]

    for section, field in fields.items():
        parts, base = model.sections[section], f"init{field[0].upper()}{field[1:].replace('Model', '')}"
        if field == PROPELLER:
            blade, spinner, hub = [p for p in parts if getattr(p, "blade", False)], [p for p in parts if not getattr(p, "blade", False)], model.hub * TURN
            calls.append(f"        propellerModels = new ModelRendererTurbo[{len(model.hubs)}][{model.blades}];")
            several = len(model.hubs) > 1
            calls += [f"        initPropeller({i}, {number((h * TURN)[2])});" for i, h in enumerate(model.hubs)] if several else ["        initPropeller();"]
            body += ["", "    /** One element per blade; the first one also holds the spinner, so that it turns with the blades. */",
                     "    private void initPropeller(int engine, float z)" if several else "    private void initPropeller()", "    {",
                     f"        ModelRendererTurbo[] blades = propellerModels[{'engine' if several else 0}];"]
            for i in range(model.blades):
                body += lines("blades", i, blade + (spinner if i == 0 else []), hub.round(3))
                if several:
                    body[-1] = f"        blades[{i}].setRotationPoint({number(hub.round(3)[0])}, {number(hub.round(3)[1])}, z);"
            body.append("    }")
            continue
        if field in GUN:
            if field == GUN[0]:  # both rows at once
                title, pivot = model.gun[0], (model.gun[1] * TURN).round(3)
                rows = [model.sections[k] for k in GUN]
                calls.append(f"        init{title}();")
                body += ["", "    /** Aims backwards at rest: mount, then gun. */", f"    private void init{title}()", "    {"]
                for row, boxes in zip(("mount", "gun"), rows):
                    body.append(f"        ModelRendererTurbo[] {row} = new ModelRendererTurbo[{len(boxes)}];")
                    for i, p in enumerate(boxes):
                        body += lines(row, i, [p], pivot)
                body += [f'        registerGunModel("{title}", new ModelRendererTurbo[][]{{mount, gun}});', "    }"]
            continue
        point = model.points.get(section)
        if field in ANIMATED:
            o = point * (-1, 1, 1) / 16  # the game negates z of these points
            attach.append(f"        {ANIMATED[field]} = new Vector3f({', '.join(number(v) for v in o)});")
        calls.append(f"        {field} = new ModelRendererTurbo[{len(parts)}];")
        for start in range(0, len(parts), LONGEST_METHOD):
            method, note = base + ("" if start == 0 else str(start // LONGEST_METHOD + 1)), None
            calls.append(f"        {method}();")
            body += ["", f"    private void {method}()", "    {"]
            for i, p in enumerate(parts[start:start + LONGEST_METHOD], start):
                if p.note != note and p.note:
                    body.append("        // " + p.note)
                note = p.note
                if field in HINGED:
                    body += lines(field, i, [p], (getattr(p, "pivot", point) * TURN).round(3))  # twin rudders have an axis each
                elif field in ANIMATED:
                    q = copy.copy(p)
                    q.P = p.P - point
                    body += lines(field, i, [q], (q.P * TURN).min(0).round(3))
                else:
                    body += lines(field, i, [p], (p.P * TURN).min(0).round(3))
            body.append("    }")
    o = [f"package {package};", "", "import com.flansmod.client.model.ModelPlane;", "import com.flansmod.client.tmt.ModelRendererTurbo;",
         *(["import com.flansmod.common.vector.Vector3f;"] if attach else []), "", "/**"] + [" * " + line for line in doc] + [" */", f"public class {name} extends ModelPlane", "{",
         f"    private static final int TEXTURE_X = {texture[0]};", f"    private static final int TEXTURE_Y = {texture[1]};", "", f"    public {name}()", "    {"]
    save_class(path, name, o + calls + attach + ["    }"] + body, *statistics)
