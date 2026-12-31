# Vehicle and plane models of Wolff's packs

These norms hold for every new or reworked vehicle, towed gun and plane of Wolff's packs, except the Star Wars pack, which has its own
in `src/wolffstarwarspack/docs/model-norms.md`. Finished models stay as they are until one is picked for a rework.

## Scale

- 1 block = 1 m, so a model unit (1/16 block) is 62.5 mm. Build at that size and keep `ModelScale 1`.
- Take length, width and height from historical sources and check the finished model against them. Do not measure other packs: many of
  their vehicles are drawn clearly larger than the original.

## Boxes

Track links and mounted weapons are not counted here, they have their own sections below.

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
