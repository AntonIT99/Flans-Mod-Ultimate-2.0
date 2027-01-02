# Model

## Coordinates

- Write in metres: x forward, y up from the ground, z to the right. `Model(units, ground)` turns them into model units: 16 per metre, ground at
  y = -10, so that the usual definition values for wheels stay usable.
- z = 0 is the middle of the hull, x = 0 the axis of the turret if there is one. `turretModel` turns about it.
- `barrelModel` pitches about the trunnions, `animBarrelModel` recoils, and its origin is the trunnion (`barrelAttach`).

## Geometry with the kit

| Call | For |
| --- | --- |
| `section(name)` | All following parts go into this array of the model |
| `box`, `side`, `plan` | Plain box, plate given by its outline from the side, plate given by its outline from above |
| `rod`, `cyl` | Rods and cables between points, wheels and tubes with an axis |
| `links(path, pitch, offset)` | The track as the game places it, for pictures, size and ground |
| `report()` | Boxes per section and size in metres: run it after every step |

- A **round part is two or three crossed boxes** (`cyl`), which looks like 8 to 12 sides. Holes in wheels are painted.
- Build plates with their real slope as one box with moved corners. Neighbouring plates share their corners, or gaps shine through.
- Raise flat details at least 0.01 m above the plate below, or both flicker.
- Keep parts closed towards the player and leave the inside empty.
- Wheels go into `leftTrackWheelModels` and `rightTrackWheelModels`, each with its axle as rotation point, or they wobble when they turn.
- Canisters, boxes and tools beside a **sloped plate**: check their whole height, not only the foot. The plate widens downwards, so a part that is clear at the
  top may stand in it below. Measure from outside how far the plate reaches at each corner of the part.
- Hatches: `turretDoorCloseModel` and `turretDoorOpenModel`, two poses of the same hatch.
- Doors: `bodyDoorCloseModel` and `bodyDoorOpenModel`, also two poses of the same part. The hatches of a vehicle without a turret are doors too. With
  `SetPlayerInvisibleOnDoorClose true` a commander with his head out is seen only while they are open.
- Parts that turn about a point of their own, such as steered front wheels and the steering wheel, carry it as `pivot`.
- A part in a wheel section that is no `cyl`, such as a rib or spoke, needs `pivot` too: the axle in units. Without it `write_class` fails.
- A whole line of variants: put the dimensions that differ into tables, and let one function build hull, running gear and turret from them. New versions keep the order
  of the parts of finished ones, or the texture layout of these changes.
- A bow gun is `registerGunModel("PassengerGun1", …)`. The ball belongs to the gun, its armoured collar to the hull.

## Tracks

- The path runs from the front over the ground to the rear and back on top. The upper run lies on the wheels and sags between them.
- **Direction**: on a vehicle in the world, the +x end of a link points to the next point of the path. With this path the ground is at +y of the link
  and the wheels are at -y. The still picture in menus turns links the other way round, so check guide horns on a placed vehicle.
- `flipLeftFancyTrack = true` turns the links of the **right** track, despite its name. It is needed when a link is not symmetrical.
- **Resting height**: the game measures wheels and hull, not links. Without `groundContactDepth` the links sink into the ground by their thickness.
- Path length divided by the pitch should give the real number of links. Deviations over one link mean a wrong axle or wheel.

## Production states as paintjobs

Two states of one variant can share a model and a definition, such as the Tiger Ausf. E of December 1943 and April 1944:

- Set `only` of a part to the name of its state. `paint(…, variant)` leaves the parts of the other state fully transparent, and the game does not show them, neither
  in the world nor in the hand. `scene(…, variant=…)` and `compare_reference.py --variant` show one state.
- A part of several states takes a tuple: `only=("early", "spring")`.
- It fits wheels, hatches, muzzle brakes and stowage. All paintjobs share armour, hitboxes, seats, muzzle and tracks: if these differ, make a second definition.
- Hidden boxes still cost performance and count towards the limit. Skins without the transparent areas show both states at once, so every paintjob needs its own.

## Parts that can come off

- Skirts and the like are a vehicle attachment with a class of its own. `Model.attachment(name, arrays)` takes their sections out of the tank's class, and
  `write_attachment(…)` writes theirs. They share frame, texture and skins of the vehicle, so every scheme covers them.
- `scene(…)` shows the vehicle with or without them. Paint what lies behind them too: it is seen on a bare vehicle.
- Turret skirts stayed on the Panzer IV when the hull skirts came off, so they belong to the tank.

## Open mounts for handheld weapons

- The weapon itself is not modelled again: the definition places it with the `HandheldGun` keys (wiki, `ConfigReference.md`). The model holds only the mount.
- `write_class(…, mount=(<name of the seat gun>, <point of the traverse axis in metres>))` and the section `mountModel` for what turns with the weapon, such as
  the ring and the fork on a cupola. For several mounts use `mounts={section: (seat gun, point, name of the array)}`.
- The rest pose of a mount looks forward (+x), also for a gunner who aims to the rear: the game turns it by the yaw of the seat, 180 degrees at rest. Model a
  long arm with the hull and let only the fork turn, or the arm swings out of the vehicle.
- The fork point is where the weapon rests, the grip the same point in pixels of the weapon's model. Take both from the finished model, not by eye.

## Small turrets with a gunner of their own

- A gun that is towed has both positions in one class: sections `POSITIONS["firing"]` and `POSITIONS["travelling"]` for what differs, `TRAILER_WHEELS` for the wheels of a trailer. Draw the
  twins with the same code in the same order, so that `share_texture()` gives them the same skin; parts of the trailer come after them. A trailer stands `TowLift` lower than the gun.
- `write_class(…, turrets={section: (<name of the seat gun>, <pivot in metres>, <section of what also pitches>)})`: the first section only traverses, the second one
  also pitches. Add both sections to `tank.sections` and `METHODS`.
- Both look forward (+x) in the class, also for a turret that faces the rear: the yaw range of the seat turns it, such as `core 105 335` around 180.

## Class file

`write_class` writes the arrays, checks every box by reading its numbers back, and checks that each box gets exactly one shape. The last check exists because a
writer that always used index 0 compiled, passed all tests, and would have drawn a heap of boxes.

## Compare

`compare_reference.py model.py reference.npz out --cut side=0 --cut top=2.2` prints how much of the silhouettes overlaps, and writes pictures and sections.

- The Tiger reaches 0.97 from above and 0.90 from the front and side, where aerial, tools and the missing links of the reference count as differences.
- `--skip <section or material>` leaves out what the reference does not have, such as an aerial or a gun shield.
- Look at the pictures too. Overlap hides a wrong hatch, and sections show plate angles that silhouettes do not.
- In an open vehicle, check the view from the eyes of every seat as well, about 18 units above its y value: roof and visors must not block it.
- Meshes of games have their own scale. Check length, width and height against published figures before taking coordinates, each axis by itself.
- Then compare with photos: the reference may be another month of production.
