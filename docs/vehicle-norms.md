# Vehicle and plane models of Wolff's packs

These norms hold for every new or reworked vehicle, ship, towed gun and plane of Wolff's packs, except the Star Wars pack, which has its own
in `src/wolffstarwarspack/docs/model-norms.md`. Finished models stay as they are until one is picked for a rework.

## Names and tooltips

Names and tooltips of real vehicles are historically accurate.

- **Name**: the full official designation with its variant and, if it had one, its surname: "Panzerkampfwagen IV Ausf. H", "Panzerkampfwagen V Panther
  Ausf. A". Panther and Tiger lost their number by an order of 27 February 1944, so later variants go without it: "Panzerkampfwagen Panther Ausf. G". Write "Sd.Kfz." and "Ausf." with their dots.
- **Tooltip** (`Description`): `_` begins a new line, which should stay below about 60 characters.
  1. What it is and what sets this variant apart
  2. All other designations: short forms, Sd.Kfz. number, VK and factory designations, later renamings, and the name players search for, such as "Panzer IV"
  3. When it was built and how many: "Built May 1943 to February 1944: about 2,300"
- Production figures differ between sources. Check at least two, write "about" where they disagree, and leave out what no source supports. Say
  "prototype", "design only" or "none finished" where that is the truth.
- A designation belongs to its variant: Sd.Kfz. numbers changed with the gun, and VK numbers only fit what grew out of that project.

Example: `Description Medium tank with the 7.5 cm KwK 40 L/48 and 80 mm front_Pz.Kpfw. IV Ausf. H, Panzer IV, 9./B.W., Sd.Kfz. 161/2_Built May 1943 to February 1944: about 2,300`

## Variants of one vehicle

- All variants grow out of one base model. Edit it through the development history and change only what really changed; do not rebuild it.
- Same engine, same engine sounds. Same gun, same gun sounds and the same shells. This also holds between different vehicles, so look first for
  what the pack already has.
- Side skirts (Schürzen) and similar plates are vehicle attachments with their own hitboxes, as on the Panzer IV and the Panther, and the creative
  tab lists the vehicle with and without them. Give them only to variants that carried them.
- Every set of skirts has its `RealMassKg`, which its health comes from: a published value, else the area of the modelled plates × their real
  thickness × 7,850 kg/m³, with the rails and holders.

## Scale

- 1 block = 1 m, so a model unit (1/16 block) is 62.5 mm. Build at that size and keep `ModelScale 1`.
- Take length, width and height from historical sources and check the finished model against them. Do not measure other packs: many of
  their vehicles are drawn clearly larger than the original.

## Boxes

Track links and mounted weapons are not counted here, they have their own sections below. So do [ships and submarines](#ships-and-submarines).

| Kind | Boxes |
| --- | --- |
| Car, motorcycle, towed gun | 200-400 |
| Half-track, armoured car, light tank | 350-650 |
| Medium tank | 450-800 |
| Heavy tank | 500-900 |
| Single-engine plane | 450-800 |
| Twin-engine plane | 600-1100 |
| Bomber | 900-1400 |

- The upper figures are limits, not goals. Warfare 44 is already heavy on performance, so its Tiger, at about 910 boxes, is the ceiling for
  heavy tanks, and every other kind stays below it in proportion. The Tiger Ausf. H1 of the Germany pack needs about 500, the Ausf. E with
  the parts of two production states about 690, of which each skin shows about 490.
- Spend boxes on the silhouette, running gear, hatches, weapons, and on interiors and cockpits that players see into.
- Paint rivets, panel lines, weld seams and other flat details. Closed interiors that nobody can see stay empty.
- Vehicles of one series share their parts: the same road wheel, hatch or tool looks the same on all of them, and round parts are built
  the same way.
- Check the frame rate with several of them in view before a model above 700 boxes is finished.

## Textures

| Kind | Pixels per unit | Pixels per block |
| --- | --- | --- |
| Vehicle, towed gun, plane | 4 | 64 |
| Bomber | 2 | 32 |

- Keep one fineness across a model. Only markings may be finer.
- No file is larger than 4096 pixels on a side. Split the texture before that.
- `ModelSdKfz251D` of the Germany pack is the yardstick for fineness and painting style.

## Tracks

Tracks are separate links that run along a path, not solid blocks with a moving texture.

- **Link**: 3-6 boxes in `fancyTrackModel`, with the real width and pitch. Pitch is the length of one link, and `TrackLinkLength` is the
  pitch in model units: 130 mm is 2.08. Every link shows the same piece of the texture, so paint it carefully.
- **Path**: `LeftLinkPoint` and `RightLinkPoint` follow sprocket, idler and road wheels, with enough points that no link cuts through a
  wheel. The upper run sags between its supports if it does so on the original.
- **Ground**: the links rest on the ground and do not sink in. The game measures only wheels and hull, so the model states the underside of
  its links in `groundContactDepth`.
- **Check**: path length divided by pitch gives about the number of links of the original. The Tiger I has 725 mm wide links with 130 mm
  pitch, and 96 to 98 of them per side.
- **Wheels** that touch the track go into `leftTrackWheelModels` and `rightTrackWheelModels`, so that they turn while driving.
- Links with 2-32 rigid boxes are simplified at a distance by themselves. Alternating links (`alternateFancyTrackModels`) are not merged
  into groups there, so use them only if the original has two clearly different links.
- Warfare 44 shows the technique. Build our own links and do not copy its models.

## Mounted weapons

- **Open mounts**, such as those of the SdKfz 251, a Kübelwagen or a cupola, show the handheld weapon of the pack, for example the MG 34:
  its own model and texture at its real size, without the bipod. A change to the weapon then shows on every vehicle.
- **Ball and coaxial mounts** show only what is visible from outside, in the vehicle model: the mount and the barrel. The tank version of
  the MG 34 has a heavier, armoured barrel jacket, so it does not look like the infantry weapon.
- The weapon's 7 texture pixels per unit next to the vehicle's 4 are fine. Do not paint either one to match the other.
- The definition names such a mount with `HandheldGun`, `HandheldGunAxis`, `HandheldGunGrip` and `HandheldGunScale` (wiki, `ConfigReference.md`). The vehicle
  model holds only the fork or arm, in `mountModel` if it turns with the gun. The roof gun of the Panzer IV Ausf. J is the example. Planes cannot do this yet.

## Ships and submarines

Ships have their real size like everything else. Their detail follows the distance to the player, not the size of the ship: fine where the
crew stands, plain on the hull. The boxes include the weapons.

| Class, by length | Boxes | Pixels per unit |
| --- | --- | --- |
| Up to 15 m: assault boat, dinghy | 150-400 | 4 |
| 15-45 m: S-boat, submarine Type II and XXIII | 500-900 | 2 |
| 45-80 m: submarine Type VII, IX and XXI, minesweeper | 700-1200 | 2 |
| 80-130 m: torpedo boat, destroyer | 1200-2000 | 1 |
| 130-215 m: cruiser | 2000-3500 | 1 |
| Above 215 m: battleship | 3000-4500 | 1 |

- A submarine somewhat longer than 80 m, such as the Type IX D, stays in the row of its relatives.
- Measured with the Bismarck of about 2600 boxes, whole ships in view at 1280 x 800, on a fast PC limited to 120 fps. Without shaders 24 of them still
  reach the limit. With a shader pack (BSL), which the GPU model cache does not work with, one reaches the limit, two give about 110 fps, four 62, twelve 24.
  So aim for the lower end of the ranges above 1200 boxes, and check a ship that exceeds the Bismarck with two and four in view under a shader pack.
- The pixels per unit are the minimum and hold for the hull. One pixel per unit is as fine as a vanilla block. Unlike on other vehicles, the
  near zone may be finer. Split long hulls into sections, so that no texture exceeds 4096 pixels.

| Zone | What is modelled | Smallest modelled part | Pixels per unit |
| --- | --- | --- | --- |
| Near: bridge, conning tower, gun stations | Railings, sights, hatches, instruments | About 6 cm (1 unit) | 2-4 |
| Middle: deck, superstructure | Main shapes | About 12 cm (2 units) | As the hull |
| Far: hull sides, keel, mast tops | Large plain shapes | About 25 cm (4 units) | As the hull |

- **Paint** whatever is smaller, and always portholes, rivets, planks, weld seams and most free-flooding slots of a submarine.
- **Share of the boxes**: about 40% weapons, 35% bridge and superstructure, 25% hull and deck. Submarines put most into the tower and the deck gun.
- **Shared parts**: build each gun, torpedo tube, boat, raft and searchlight once and use it on every ship that carried it.
- **Moving parts** cost more to draw than the fixed hull, so turrets and anti-aircraft guns use their boxes sparingly.
- **Railings and rigging**: posts with one or two rails where players walk, and only the main cables.
- **Interiors**: none by default, only an open bridge or a visible wheelhouse.
- **Variants** of a class share one hull, such as the Type VII B, C and C/41, and differ in towers, guns and other parts.
