# Item icons of Wolff's packs

These norms hold for every new or reworked item icon of Wolff's packs. They follow the best finished icons of each type.
Finished icons stay as they are until one is picked for a rework.

## Rules for every icon

- **Readable at 16 GUI pixels**: an inventory slot is that small, so shape and main colours must identify the item. Check the icon at
  16, 32 and 64 screen pixels, on a light and on a dark background.
- **Format**: square PNG with a transparent background, 16, 32 or 64 pixels wide. Pixels are either opaque or fully transparent. Only
  see-through things such as shields, glass or a glow may have half-transparent pixels.
- **Real pixels**: draw at the size of the file. Do not enlarge a smaller icon, except to add finer details to it, and do not scale a
  photo down. An image rendered from the model gets its edges, outline and contrast cleaned up by hand or script.
- **Outline**: closed, 1 pixel wide on the grid of the outline, black or a very dark shade of the item. Types without one are marked below.
- **Light** comes from the upper left or from above. Use 2-4 shades per material and no soft gradients.
- **From the finished item**: take shape, colours and markings from its model and texture. Leave out what is not visible at slot size, and
  enlarge the one detail that tells it apart from its relatives.
- **Same set, same template**: pieces of one type and series share outline, position, size, angle and shading. Start from the file of the
  nearest relative and change only what differs. An exception holds for the whole set.
- **No text**, unless it is on the real item. Variants differ by a visible detail or colour.
- **Compare first**: put the new icon next to three or more relatives before it goes into the pack.

## Position and angle by type

"Fill" is the share of the icon's longer side that the item covers.

| Type | View | Fill |
| --- | --- | --- |
| Firearm, launcher | Side view on the diagonal, muzzle at the upper left, grip at the bottom | 90-100 % |
| Weapon worn on the arm | Side view, lying flat or on the same diagonal as firearms; one series the same way | 90-100 % |
| Sword, knife, axe, lightsaber | Diagonal, blade or head at the upper right, handle at the lower left | 90-100 % |
| Spear, staff, bow | Diagonal, spearhead at the upper right | 95-100 % |
| Shield | Front, upright | 90-100 % |
| Magazine | Side view, upright or slightly tilted, cartridges on top | 90-100 % |
| Shell, rocket, arrow, energy cell | Diagonal; all of one series point the same way | 90-100 % |
| Grenade, mine | Upright or seen slightly from above, fuse or button visible; stick grenades diagonal, head at the upper right | 80-95 % |
| Helmet, headgear | See the pack | 65-100 % |
| Chest piece, tunic, coat | Front, empty, without head or hands | 75-90 % |
| Pants | Front, both legs apart | 80-95 % |
| Boots | Pair side by side, toes pointing outwards | 85-90 % |
| Insignia, badge, medal | Front, flat; pairs side by side | 90-95 % |
| Weapon attachment, small part | Three-quarter view; all parts of one slot at the same angle | 65-75 % |
| Block | Three-quarter view from above, like a vanilla block; flat ones from the front | 90-100 % |
| Vehicle, aircraft | Three-quarter view from above, or side view; nose or gun to the right | 95-100 % |

Boots and pants of one series also stand at the same height, so that a full set lines up in the inventory.

## Star Wars pack

32x32 is the standard. Where the outline grid is 16, silhouette and outline are drawn in blocks of 2x2 pixels, and only markings use single
pixels.

| Type | File | Outline grid | Special | Compare with |
| --- | --- | --- | --- | --- |
| Blaster, melee weapon | 32 | 32 | | `blastere1r`, `blasterdc17` |
| Lightsaber | 32, layers | as the layers | Every part needs its layer, see [Inventory icons](lightsaber-customization-plan.md#inventory-icons) | Finished layers |
| Lightsaber part, crystal | 32 | none | Edges in a dark shade of the part itself | `saberemitterahsoka_original` |
| Ammunition, grenade | 32 | 32 | Lights and glow in the colour of the variant | `itemgasdetonator` |
| Helmet | 32 | 16, or 32 for complex shapes | Front, 65-70 % wide. Antennas may reach beyond it, the helmet itself does not shrink for them | `cloneheavytangohelmet` |
| Chest piece, pants, boots | 32 | 16 | Unit colours and markings at the same place as on the armor | `cloneheavy327iiarmor` |
| Droid or creature worn as a whole | 32 | 32 | Whole figure from the front or side; relatives in the same pose | Its relatives |
| Species feature, such as eyes | 32 | 32 | Only the feature, enlarged, not the whole head | Finished eyes |
| Block | 32 | none | | Finished blocks |
| Ship part | 32 | 32 | | Finished ship parts |
| Vehicle, ship | 32, or 64 above 12 blocks | file | Side view for walkers, three-quarter view for the rest | `atrt`, `tx130`, `furyinterceptor` |
| Force power | 32 | round frame | One bright symbol on a dark disc; the colour shows the kind of power | Finished powers |

## Germany Pack

Every new icon has a 64x64 file. Clothing keeps the plain look of the finished uniforms: silhouette, outline and folds in blocks of 4x4
pixels, and single pixels only for camouflage patterns, insignia and lacing. A clothing icon that needs none of these may stay at 16x16.

| Type | File | Outline grid | Special | Compare with |
| --- | --- | --- | --- | --- |
| Weapon | 64 | 64 | Wood, metal and grip in clearly different colours | `wolffgermany_pistole08` |
| Magazine, ammunition | 64 | 64 | At least one cartridge visible | `wolffgermany_pistole08ammo` |
| Grenade, mine | 64 | 64 | | `wolffgermany_stielhandgranate24`, `wolffgermany_smine` |
| Helmet, cap | 64 or 16 | 16 | Side view, turned the same way as the finished ones of its kind | `wolffgermany_germansplittermusterhelmet` |
| Tunic, coat | 64 or 16 | 16 | Closed, with collar, buttons and pockets; belt only if it is part of the item | `wolffgermany_germaneichenlaubmuster2coat` |
| Pants, boots | 64 or 16 | 16 | Piping and gaiters visible | Finished pants and boots |
| Insignia, badge, medal, armband | 64 | none, or thin and dark | Exact colours and proportions of the original; medals with their ribbon | Finished attachments of the same slot |
| Belt, pouch, equipment | 64 | thin and dark | Three-quarter or front view | Finished attachments |
| Vehicle | 64 | 64 | Side view, gun to the right; the camouflage of the paintjob is visible | The model itself |

An icon on which a sensitive symbol is visible needs a normal and an encrypted version, see "Encrypted textures" in the `AGENTS.md` of the pack.

## Other packs

| Pack | File | Special |
| --- | --- | --- |
| Rome | 32 | Armor and clothing in three-quarter view, weapons diagonal, dark brown outline instead of black |
| Modern Technology | 16 | Like the finished armor and equipment: headgear from the front, dark outline |
| Flags | 64 | The template of the finished flags: pole from the lower left to the upper right, only the cloth changes |

## Before it goes into the pack

1. The size is right, and the edges have no half-transparent pixels left over from scaling.
2. Position, height and angle match the relatives.
3. The item can be told apart from its nearest relative at 16 GUI pixels.
4. The file name is lowercase, the definition and the item model name it, and a paintjob with its own icon has a model override.
