# Planes

What differs from a ground vehicle. `scripts/bf_109/` is the example: 36 versions of one aircraft from eight models. Its scripts run in this order: `build.py` (model, skins,
icons), `stores.py` (bombs, ammunition, parts), `definitions.py`, `categories.py`, `machine_guns.py`, and `sounds.py` when the recordings change. Start the next plane from
`scripts/fw_190/`, which builds on the shared modules `plane_*.py`. After a change to one of them, run the scripts of the finished planes again: their files must stay the same.

## Model

- `plane_kit.py` has the sections of `ModelPlane`, lofted hulls and wings, and the writer of the class. The builder uses the frame of the type file: x forward, y up, z right.
  The class is its half turn, which the writer does.
- Control surfaces turn about their hinge, propeller blades about the hub. Gear, landing flaps and canopy move about the point of their section: draw them in both end positions
  over the model before building.
- A hull of lofted rings has many faces between two boxes. `hide` leaves them out of the texture, or the sheet doubles in size.
- Versions that share a hull are states of one model (`only`), shown by the skin. Parts packed first with a grid of their own keep their place in the texture of every
  family, so one painter serves all.
- Racks, tanks, pods and filters are attachments with a class per family, since the belly differs. They use free areas of the plane's texture.
- In the animation values of the type file backward is positive x, since the game turns the class round. The right wheel takes the values of the left one with X and Y rotation negated.
- Look at every icon of an attachment. Upright or wide parts need a smaller `fill`, or the frame cuts them off. A rack on both wings shrinks to a few pixels, so its icon shows one piece only.

## Definition

- `AttachmentShootPoint` puts the guns, racks and tubes of an attachment on the plane. `GunsFireIndependently` lets guns with different rates of fire share the trigger.
- Each gun point is one ammunition slot. A row of rockets is one point per wing with a round item of several rockets, not one point per rocket.
- Measure the gun points against the model: distance to the nearest corner of a barrel, and of an attachment for its own points.
- Categories of other packs may already hold the version. Add the item there and take over its values, or the same aircraft differs between packs.
- Each attachment needs a recipe unlike that of every other one, those of the other planes included. A unit test checks it.
- A gunner is a `Passenger` with limits of his own and a gun item that players can carry too. The round leaves 1.35 blocks above the gun's origin.
- `FixedSecondary` with `SecondaryAngle` turns the whole second bank, so a plane whose guns fire upwards carries no bombs.
- A twin gun fed from two belts is one gun with `NumBullets 2`: one round of the belt stands for one from each side.
- The bank of bombs fires only rounds of the type `MISSILE` from rocket tubes, and drops everything else.
- `FuelTankSize` is 15 units per litre. Mass and lost speed of an attachment are real values.
- Weight and performance belong to one state: clean, full fuel, with the engine rating named. Sources mix 1.3 ata and 1.42 ata, emergency power and climb power.
- One table feeds definitions and categories. Values typed in twice drift apart.

## Sounds

- Aircraft guns fire so fast that each round plays its own short sound: cut a single trigger pull, not a burst.
- War Thunder has one engine recording for several types. Its unit file names it; say in the report which aircraft it really is.

## Aircraft guns for the hand

- `machine_guns.py` builds them in the frame of `ModelGun`: x forward, y up, z right, 20 units per metre, one texture pixel per box unit.
- Draw the view from the eye too, with everything nearer than the eye left out. It shows notch, post and horizon without a game.
- Conversions for use on the ground are documented for the MG 15, MG 81 and MG 131. Fittings of other guns are our own: say so.
