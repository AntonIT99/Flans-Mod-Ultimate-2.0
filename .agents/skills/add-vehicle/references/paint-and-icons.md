# Paint and icons

## Painting

`paint.py` colours each texture pixel by its **place on the vehicle**, not by its place in the file. So camouflage, dust and shadows run across the edges
of boxes, and a new scheme needs no new layout.

- Order: base colour, camouflage, panel lines and rivets, shading by direction and at edges, rust and wear, dust from below, markings.
- Every box has a material (`steel`, `rubber`, `gun`, `wood`, `cable`, `lamp` …). The material decides about colour and wear.
- 4 pixels per unit, markings may be finer. No smooth gradients: noise with visible pixels, as on `ModelSdKfz251D`.
- Keep contrast low between neighbouring pixels: the game adds its own light. Check at a distance of 10 and 30 blocks.
- `pack` lays out all boxes. One layout serves all schemes, so paintjobs only exchange the texture.
- `camouflage.py` holds the patterns. Adjust scale and `shift` until the three colours have the intended shares, and measure them on the finished skin.
- **Glass**: the game draws skins as cutouts, without half transparency. Leave panes fully transparent and paint only a small glint in one corner, or the crew cannot see out.
- **Number plates** and other small text: put the edges of the box on whole units and give the letters a grid of four texture pixels per unit or a fraction of it. Half a pixel
  of offset makes them illegible.
- **Canvas tops, windscreens and the like** that were up or down on the same vehicle: model both states and let the skins show one (`only`). An attachment is worth it only for parts with
  their own hitbox.

## Schemes

- Only schemes the variant wore: period, theatre and factory paint must fit the month of production. Earlier variants may carry later repaints.
- The first paintjob is the default. Each one gets a real vehicle's number if known. Mark made-up numbers and uncertain patterns in the report.
- For German vehicles: only Balkenkreuz and tactical number, so no encrypted textures are needed. The pack's `AGENTS.md` has the rule.
- Whitewash is worn at edges, hatches and where the crew walks, with the base colour below.

## Pictures and icons

- `build.py <folder>` draws nine views per scheme. Judge shape and paint there before the game.
- `icon()` draws the item from the painted model: side view, outline, few shades. Leave out the aerial. All paintjobs share the view.
- The barrel of a small gun breaks up into single pixels. Draw it twice as thick for the icon only, and leave out headlights (`drawn` in `panzer_ii/build.py`).
- Compare the icons at 16, 32 and 64 pixels with three relatives of the pack: `docs/icon-norms.md`.
- Paintjob icons need an override in the item model besides their picture.
