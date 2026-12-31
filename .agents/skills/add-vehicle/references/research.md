# Research and references

## Sources, in this order

1. **Surveys of preserved vehicles** and works on one type, such as tiger1.info for the Tiger I. They give plates, axles and gaps to the millimetre
   and tell in which month a detail changed.
2. **Photos of one dated vehicle.** Tiger 131 (chassis 250122) fixes the look of February 1943. One vehicle is better than an average.
3. **Encyclopedias**: weight, engine, speed, armour, ammunition, crew.
4. **Games**: Forgotten Hope 2 and War Thunder for overall shape, running gear and sound. Good at volumes, often wrong in single measures.
5. Hobby forums for camouflage. Two independent mentions, or call it uncertain.

Pages that refuse a plain fetch often open in the browser tool. Give links in the report.

## Write down before modelling

| Topic | What |
| --- | --- |
| Hull | Length, width, height, plate angles, ground clearance, height of the roof |
| Running gear | Axle positions, wheel diameters and widths, overlap, sprocket and idler, track width, pitch, number of links, sag |
| Turret | Position of its axis, outline, **asymmetries**, height of the trunnions, position of cupola and hatches |
| Gun | Length from the trunnion, muzzle brake, mantlet, limits of elevation, traverse and elevation speed |
| Dated details | Exhausts, headlights, tools, smoke dischargers, stowage bin, aerial, escape hatch or pistol port |
| Armour | Thickness **and angle** per plate, material |
| Performance | Top speed, reverse, turning, power, weight, ammunition and its split, reload time |
| Paint | Colour (RAL), pattern, unit and number of a real vehicle, period |

Vehicles are rarely symmetrical. The Tiger's turret is wider at the left front, its bow gun sits right and its cupola left.

## Reference meshes

Reading the installed games of the user is fine for measuring. Copy what you need into a git-ignored folder, run readers of foreign files
with `python -I` where they do not need numpy, and keep the extracted meshes for the next variant.

- **War Thunder**: models are in `.grp` archives, their meshes compressed with Oodle. Take the detailed level, leave out the damage, X-ray and collision
  models, and place each part with the matrix of its bone. Track links are not part of the mesh.
- **Forgotten Hope 2**: `.bundledmesh` files in zip archives, in metres. The names of the parts are in the `.con` files.
- Save triangles in metres with our axes (x forward, y up from the ground, z right) as `T` in an `.npz` for `compare_reference.py`.
- Bring both to the same ground and turret axis first. War Thunder's Tiger stands 35 mm lower than ours: a shift, not an error of shape.

Where a survey and a game disagree, the survey wins. On the Tiger that was so for the axle spacing (515, not 520 mm), sprocket position, turret
outline, the gun being on the turret's axis, and the angle of the side skirts.
