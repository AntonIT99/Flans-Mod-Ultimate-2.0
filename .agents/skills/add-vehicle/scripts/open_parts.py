"""Parts of open self-propelled guns: what to take from a finished tank, and the equipment of a fighting compartment. They draw on a Mount of at_guns.py."""
import numpy as np

LR = (-1, 1)


def strip(t, *names, where=None):
    """Removes the parts with these notes from the model of a finished tank, and the parts that follow each of them without a note of their own. where: note -> test of a
    part's lower and upper corner in metres, for a name of which only some parts go. Every name has to exist, so that a change of the tank is noticed here."""
    found, where = set(), where or {}
    for section, parts in t.sections.items():
        note, left = None, []
        for p in parts:
            note = p.note or note
            if note in names:
                q = (p.P - (0, t.G, 0)) / t.U
                if note not in where or where[note](q.min(0), q.max(0)):
                    found.add(note)
                    continue
            p.note = note  # the first part of the rest may have lost the one that named it
            left.append(p)
        t.sections[section] = left
    assert found == set(names), set(names) - found


def keep(t, section, *names, where=None):
    """The opposite of strip, for one section: only the named parts stay, and with where only those that pass its test."""
    note, left, found = None, [], set()
    for p in t.sections[section]:
        note = p.note or note
        q = (p.P - (0, t.G, 0)) / t.U
        if note in names and (note not in (where or {}) or where[note](q.min(0), q.max(0))):
            p.note = note
            found.add(note)
            left.append(p)
    assert found == set(names), set(names) - found
    t.sections[section] = left


def clear(t, *sections):
    for name in sections:
        t.sections[name] = []


def round_lying(m, c, d, length=.96, r=.05, note="Ready rounds"):
    """A cartridge with its shell, the base at c, pointing along d."""
    c, d = np.array(c, float), np.array(d, float) / np.linalg.norm(d)
    m.rod(c, c + d * length * .72, r * 1.8, "case", note)
    m.rod(c + d * length * .72, c + d * length * .92, r * 1.45, "shell")
    m.rod(c + d * length * .92, c + d * length, r * .8, "shell")


def seat(m, c, back=(-1, 0, 0), floor=None, note="Seats of the crew"):
    """A round seat on a post with a backrest towards back. c: middle of its upper side; floor: where the post stands."""
    c, b = np.array(c, float), np.array(back, float)
    m.cyl(c - (0, .05, 0), c, .17, .18, 8, "leather", note, flat=1)
    if floor is not None:
        m.rod((c[0], floor, c[2]), c - (0, .05, 0), .045, "steel")
    m.rod(c + b * .15 - (0, .03, 0), c + b * .25 + (0, .22, 0), .035, "steel")
    m.rod(c + b * .25 + (0, .19, 0), c + b * .27 + (0, .34, 0), .26, "leather", h=.035, up=b)


def can(m, c, yaw=0., note="Jerrycans"):
    """A 20 l can, c: middle of its lower side. yaw 0: its broad side faces z."""
    x, y, z = c
    w, d = (.17, .08) if not yaw else (.08, .17)
    m.box(x - w, x + w, y, y + .40, z - d, z + d, "can", note)
    m.box(x - w * .6, x + w * .6, y + .40, y + .455, z - d * .35, z + d * .35, "can")


def wireless(m, x0, x1, y0, y1, z0, z1, front):
    """Radio set; front: side with the dials, +-1 along z."""
    m.box(x0, x1, y0, y1, z0, z1, "radio", "Radio set", dials=front)
    m.box(x0 - .012, x1 + .012, y0 - .02, y0, z0, z1, "steel")


def bin_(m, x0, x1, y0, y1, z0, z1, note="Ammunition bins"):
    m.box(x0, x1, y0, y1, z0, z1, "ammobin", note)
    m.box(x0 - .012, x1 + .012, y1, y1 + .022, z0 - .012, z1 + .012, "ammolid", lid=1)
