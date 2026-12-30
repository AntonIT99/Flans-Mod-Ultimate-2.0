# Modular lightsabers and the lightsaber forge: plan

Written on 2026-12-29. **Status: steps 0 to 8 are done, but the new colours of step 5, the new shapes and lenses of step 7 and the famous
hilts of step 8 were not looked at in the game yet.** Delete this file once the feature is complete and the wiki
describes it.

Lightsabers become weapons that are put together from parts: a kyber crystal, an emitter, a grip and a pommel. Parts are
exchanged at a lightsaber forge. The lightsabers of today stay as ready-made presets, and more are added.

The keys in the examples are those the main mod reads since step 1; the names of parts are those of the pack since step 2. Points that need a decision are collected in [Decisions](#decisions).

## Goals

- Free combination of blade colour, hilt shapes and metals instead of fixed lightsabers.
- **No diversity is lost.** Every colour, hilt and metal of today can still be had, and every lightsaber of today is a preset
  that looks the same as before, apart from the two faults that the trial found.
- Players who ignore the forge notice no difference: creative tab, classes and commands still give complete lightsabers.
- Old worlds, loadouts and packs that name the old lightsabers keep working.
- The mechanism is open to other packs. The main mod knows weapon parts, not lightsabers.
- Both Minecraft versions behave the same.

## What exists today

The Star Wars pack has 20 lightsabers. Within the 14 single and the 6 double-bladed ones all combat values are the same. They
differ only in three things, and each of them has to survive:

| Property | Today | Where it is |
| --- | --- | --- |
| Blade colour | 14 colours | Painted into each texture, plus the glow, trail and spark colours in the definition |
| Hilt shape | 5 single, 3 double | One Java model each |
| Metal and grip | 14 finishes, such as silver and brass, gold, white, gunmetal, leather | Also painted into the texture. Every colour has its own |

The third is easy to miss: the hilts of the blue and the green lightsaber share a model but not a metal. **Turning the lightsabers into
"8 hilts × 14 colours" would lose the 14 finishes.** So finishes become part of the plan, as paintjobs of the parts.

What can be reused:

| Part | State | Consequence |
| --- | --- | --- |
| Gun attachments | `AttachmentType` has a model, paintjobs and multipliers for melee damage. Fitted ones are kept in the data of the item | Parts are attachments with a new kind of slot |
| Gun workbench | Menu, slots and screen with a turning preview | Base for the forge |
| Class syntax | `AddItem <gun>+<attachment>+<attachment>`, and `@<paintjob>` | Can name parts |
| Old names | `Replaces` keeps merged armour as hidden items that convert themselves | Needs a counterpart for weapons |
| Blade effects | `BladeEffects`: glow, trail, lightning, sparks, held light, flicker | Read per weapon type today, must become per item |
| Kyber crystals | The pack has crystal blocks in blue, green, purple and red | Natural source of crystals |

What stands in the way:

- **Slots.** The slot kinds are a fixed list, and weapons accept every attachment of a fitting kind unless told otherwise. A crystal of an
  existing kind could end up in a blaster.
- **Drawing.** A `GENERIC` attachment is not drawn. Attachments are drawn outside the scaled space of the weapon and do not extend
  like a blade.
- **Blade positions.** `bladeBase` and `bladeTip` belong to the model of the weapon. The glow, the trail and Saber Throw read
  them there, and Saber Throw also decides from the model whether a weapon has two blades.
- **Icons.** Weapons use a flat 32×32 image in the inventory, one per lightsaber.
- **Recipes.** The Star Wars pack shipped none until step 6, so its lightsabers were for creative mode, classes and boxes only.

## Design

### Weapon parts

A weapon lists its part slots. The names are free, and a part only fits a slot with the same name, whatever
`AllowAllAttachments` or the server option `forceAllowAllAttachments` say. So no blaster takes a crystal and no
lightsaber takes a scope.

```
# on the weapon
PartSlot grip
PartSlot emitter Top
PartSlot pommel Bottom
PartSlot crystal Required
PartSlot lens Optional

# on the part, in the attachments folder
Name Blue Kyber Crystal
ShortName saberCrystalBlue
PartSlot crystal
```

- `Top` and `Bottom` put a part at the upper or lower end of the part in the middle; all others sit in the middle. A missing part of an
  `Optional` slot is not mentioned in the tooltip.
- Parts are kept in the data of the weapon under their own key `parts`, as whole items including their paintjob. The existing entry
  `attachments` is filled with empty slots as soon as something reads it, so it could not tell "untouched" from "emptied".
- **No part data means the default parts. Part data means exactly what it says.** This is the rule armour attachments use.
- `getCurrentAttachments` also returns the parts, so multipliers and tooltips work without further code.
- A weapon with an empty `Required` slot counts as switched off. A lightsaber without a crystal does not ignite, and the toggle key
  shows a message. The hilt may miss other parts; it is then drawn without them.

### How the hilt is put together

The hilts of today are stacks of tubes on one axis and nearly break at the same heights already:

| Hilt | Emitter ends, grip begins | Grip ends, pommel begins |
| --- | --- | --- |
| Classic | 1.75 | -1.75 |
| Consular | 1.8 | -1.7 |
| Sentinel | 1.95 | -1.8 |
| Sith | 1.7 | -1.8 |
| Dark (flat, for the black blade) | 2.1 | -1.75 |
| Double Jedi / Guard / Sith | 3.25 / 3.0 / 2.5 | none, a second emitter |

- The grip is the fixed point, because the hand holds it. It names the heights of its two ends. Emitter and pommel are drawn from
  their own joint and moved to these ends. Long, short and curved grips then need no special case.
- The emitter names where the blade begins and which **blade shape** and length it makes.
- One emitter fits single and double-bladed weapons, which draw it a second time upside down. This works because the emitters have
  the same scale: 1.55 units long on the classic hilt, 1.6 on the double one of the guards.
- The double-bladed hilts have slightly shorter blades today, 15.7 instead of 16.9. So the weapon has a factor for the blade length, 0.93 for
  the double-bladed one, and an emitter needs only one length.
- At the joints the radii run from about 0.6 to 1.0. The trial showed no gap in any mix of the Classic and the Sith hilt,
  because their emitters and pommels already end in collars that are wider than the grips. Only a part without such a collar gets one of 0.85. The
  dark hilt is flat and gets an adapter from flat to round.
- A curved grip also names an angle for each end, `JointAngle` and `JointBottomAngle`.
- An emitter may have `SideBlades <height> <length> [<distance from the axis>]`: two thin blades in the plane of the swing. They glow but leave no trail.

The weapon itself has `DoubleBladed true`, `BladeLengthFactor 0.93` and, if its axis is not that of the model, `PartAxis <x> <z>`. It may name
`JointTop` and `JointBottom` too, for the time without a grip.

The weapon keeps a model class of its own, which may be without boxes. Its `tipHeight` above 0 says that the weapon is held and thrown like a
lightsaber; how high the tip really is follows from the parts.

These values are in the definitions and not in the models, because the server needs the length and the number of blades too.

```
# a grip                    # an emitter
PartSlot grip               PartSlot emitter
JointTop 1.75               BladeStart 1.25
JointBottom -1.75           BladeShape round
JointAngle 0                BladeLength 16.9
```

A small class `WeaponAssembly` in the shared code works out the result for an item: parts with their offsets, blades with start, tip and
shape. It is cached per combination. The renderer, the glow, the trail and Saber Throw all ask it instead of the weapon model.

### Crystal and blade

The crystal owns everything that has a colour; the weapon keeps the times and sizes.

```
Name Blue Kyber Crystal
ShortName saberCrystalBlue
PartSlot crystal
BladeColor 40 95 255
BladeCoreColor 255 255 255
BladeGlowColor 0.1 0.28 1.0
BladeFlicker 0.1
HeldLight 11
```

- The blade texture becomes neutral, and shell and core are tinted. They are drawn in different passes already, so each can have
  its own colour. All 20 textures use the same transparency for the shell, so the result is the same as today.
- **A dark core does not glow.** Shader mods brighten everything that glows, black included. The core of a black crystal is therefore drawn as a
  solid part like the hilt; see the result of the trial.
- `GunType.getBladeEffects(stack)` lays the values of the crystal over those of the weapon. Everything that reads `getBladeEffects()` today
  moves to it: toggle times, held light, glow and trail, melee sparks and the colour of Saber Throw.
- **Colour comes from the crystal, shape from the emitter.** The black blade of today is a black crystal in a flat emitter. The black
  crystal in a round emitter gives a round black blade, and a blue one in the flat emitter a flat blue blade. The lore supports this: the
  Darksaber has a slit-shaped emitter, and other black blades exist.

### Finishes

Parts use the normal paintjobs, so dyes, the paintjob table and `@<paintjob>` work at once.

1. Each family keeps exactly the finishes it has today: Classic 3, Consular 5, Sentinel 2, Sith 3, Dark 1.
2. Later, a common palette for all families: silver and brass, silver and copper, electrum (gold), white, gunmetal, black, bronze, and
   leather for the grips.

The three parts of a family can share one texture sheet per finish, because they come from one model today. That is 14 sheets for the single hilts
and 6 for the double ones, as many as now.

### Presets

A preset is a named combination in the definition of the weapon. The first one is the default of the weapon.

```
Preset lightsaberblue saberCrystalBlue saberEmitterClassic@SilverBrass saberGripClassic@SilverBrass saberPommelClassic@SilverBrass
PresetName lightsaberblue Blue Lightsaber
Replaces LightSaberBlue lightsaberblue
```

- The creative tab shows every preset as a finished lightsaber, and a tab entry for each single part.
- An item that matches a preset has its name, translated under `item.flansmod.<preset>`. Any other is named after its crystal, whose definition says
  `WeaponName Blue %s` (translated under `item.flansmod.<crystal>.weapon`). A name from an anvil wins.
- `AddItem Lightsaber@lightsaberblue+saberPommelSith` names a preset and exchanges a part.

### Old items

Two weapons remain: `Lightsaber` and `LightsaberDouble`. The 20 old names become hidden items through `Replaces`, as with armour:

- An old item turns into the new one with the matching preset when it is seen in an inventory. Its name, enchantments and on/off state stay.
- `/give`, recipes, loadouts, `AddItem` in 17 classes of the pack and category files accept the old names. The category manager already looks up
  the names in `Replaces` for every type.
- `Replaces <old name> [preset or paintjob]` works for every weapon since step 1, also for one without parts.
- A weapon pool lists presets, as `Lightsaber@lightsaberblue`. It does not accept a combination that is no preset.

The `lightsaber_a` to `lightsaber_c` of another pack share the balance category. They are left as they are.

### The lightsaber forge

A block of the pack, built in step 3. `Opens PartWorkbench` in the definition of a block with a 3D model opens the screen. Neither the key nor the
screen names lightsabers, so other packs can use them for their own weapons.

```
+----------------------------------------------+
| Lightsaber Forge              [Switch Off][?]|
| +------------------------------------------+ |
| | name        ~~~ turning preview ~~~      | |
| +------------------------------------------+ |
| [Weapon] (Grip)(Emitter)(Pommel)(Crystal)  [Take Apart] |
| ready-made combinations, 11 x 2, scroll bar  |
| Inventory                                    |
+----------------------------------------------+
```

- The part slots are a view of the weapon's own data and hold nothing themselves, so a part is never in two places. Parts are put in and taken
  out like any item. A shift-click on a part in the inventory exchanges it at once, and the replaced part goes back to the player.
- **Take Apart** returns every part without loss, also from a preset. Defaults become real items at that moment. The server writes the part data
  first and then hands out the items, so nothing can be doubled.
- **Presets** are a grid instead of pages. A click fits one if the player carries the parts, in the right paintjob; the tooltip shows missing ones in
  red. In creative mode the parts are free.
- The preview shows the part or preset under the mouse. "Switch Off" pulls the blade in, so that the hilt can be seen up close.
- A lightsaber starts from an empty hilt core or from any existing lightsaber. The core is a slim power cell inside the grip with an own name and icon.
- The gun workbench does not offer the part slots, and names the block that does.
- Every change is checked on the server, including era restrictions.

An own dismantling machine that takes time and may lose parts, as in Advanced Lightsabers, is left out. It would punish trying things.

### Inventory icons

With thousands of combinations there cannot be one image each. The icon is put together from layers of 32×32: the blade, its core, and one
image per finish of each part. The layers were cut from the 20 icons of today at the same places along the hilt, so mixed hilts fit together.

- `IconLayers <name>` in the definition of the weapon switches this on. The images are in `textures/item/layers`: `<icon of the part>_<name>`,
  `<name>_blade`, `<name>_bladecore`, and both again with `_flat` for a flat blade. The crystal tints the blade.
- `BladeIcon <name>` on an emitter picks blade layers of its own instead, such as `_short` and `_crossguard`.
- `<name>_inside` is the power cell, which is seen while there is no grip. Without a crystal or an emitter there is no blade.
- A preset with an icon of its own keeps it, and so does the bare core. A test compares the layers of every preset with its icon.
- An emitter has one image per weapon, since it is drawn at both ends of the double-bladed one.
- The model is put together once per combination and kept until the resources are loaded again. If an image is missing, the weapon shows the icon
  of the first preset with the same crystal, which the item property `flansmod:preset` picks.

The alternative is to draw the 3D model in the inventory. It needs no images, but thin hilts are hard to read at that size, and it costs
more in full chests. It is the fallback if layers fail with the icon atlas.

### Balance

Parts change the look only. All crystals, hilts and blades have the values of their weapon, as today. StarWCraft gives every crystal and hilt small
bonuses; the result is one best combination, which works against variety. The electrostaff and the two categories in
`gun_categories.json` stay unchanged.

## Diversity

### Crystals

All 14 colours of today, with their exact values:

| Crystal | Blade | Glow | From |
| --- | --- | --- | --- |
| Blue | 40 95 255 | 0.1 0.28 1.0 | `LightSaberBlue` |
| Green | 30 215 50 | 0.08 0.85 0.12 | `LightSaberGreen` |
| Cyan | 35 240 205 | 0.04 0.95 0.74 | `LightSaberCyan` |
| Light Blue | 90 205 255 | 0.22 0.68 1.0 | `LightSaberBluelight` |
| Light Green | 130 255 90 | 0.38 1.0 0.22 | `LightSaberGreenlight` |
| White | 225 235 255 | 0.62 0.68 0.8 | `LightSaberWhite` |
| Indigo | 80 45 245 | 0.27 0.1 1.0 | `LightSaberIndigo` |
| Purple | 150 50 255 | 0.52 0.12 1.0 | `LightSaberPurple` |
| Yellow | 255 220 40 | 1.0 0.72 0.08 | `LightSaberYellow` |
| Grey | 165 172 185 | 0.42 0.45 0.52 | `LightSaberGrey` |
| Red | 255 30 25 | 1.0 0.06 0.04, flicker 0.18 | `LightSaberRed` |
| Orange | 255 120 15 | 1.0 0.36 0.03 | `LightSaberOrange` |
| Magenta | 255 45 225 | 1.0 0.1 0.75 | `LightSaberMagenta` |
| Black | black core, white edge | 0.7 0.74 0.85, flicker 0.25, light 7 | `LightSaberBlack` |

Five new ones since step 5, each with a source in the lore. The blade values still have to be checked in the game. The distance to the nearest other colour is a
difference in CIELAB; the two closest colours of today, Indigo and Purple, are 15 apart.

| Crystal | Blade | Nearest | Lore |
| --- | --- | --- | --- |
| Pink | 255 140 190 | Grey, 49 | Seeker crystals. Also in three of the mods looked at |
| Crimson | 150 0 25 | Red, 43 | Listed next to red for bled crystals. Darker than red |
| Ember | 255 90 45 | Red, 18 | Reddish orange, as carried by Baylan Skoll and Shin Hati |
| Gold | 255 170 0 | Yellow, 28 | Legends. Deeper than yellow |
| Viridian | 0 125 85 | Cyan, 43 | Legends. A dark, cool green |

Turquoise and yellow-green of other mods are left out, because Cyan and Light Green are nearly the same. Ahsoka Tano's yellow-green shoto is Light Green.

Every colour has two glowing blocks, the grown crystals and the full block. Four colours had them before, step 5 added the 30 of the other 15.

### Hilt parts

From the models of today, 21 parts:

| Slot | Parts |
| --- | --- |
| Emitter | Classic, Consular, Sentinel (prongs), Sith (shroud), Dark (flat blade), Double Jedi, Double Guard, Double Sith |
| Grip, single | Classic, Consular, Sentinel, Sith, Dark |
| Grip, double | Jedi (hinge), Guard (wrapped), Sith (finned) |
| Pommel | Classic, Consular, Sentinel, Sith, Dark |

General parts since step 7, 20 in number. They come from what famous hilts have in common, not from single hilts, so that players can put together
something of their own. The famous hilts themselves have [parts of their own](#famous-hilts). "Old Republic" means that the shape is frequent among the hilts of that game.

| Slot | Part | Shape | Seen on |
| --- | --- | --- | --- |
| Emitter | Crossguard | Two vents at the sides with short side blades | Kylo Ren, Stellan Gios, Malachor |
| | Short | Notched tube, blade of 60 % length | Yoda, Ahsoka Tano's second lightsaber |
| | Duelist | Slim neck with a long lip on one side | Dooku |
| | Disc | Round guard plate below the opening | Shin Hati, Old Republic |
| | Claw | Two long prongs beside the blade | Cal Kestis, Old Republic (its most frequent shape) |
| | Crown | Ring of short ribs that close in on the blade | Plo Koon, Luminara Unduli |
| | Noble | Smooth, with a narrow gold collar | Sidious, High Republic |
| | Scrap | Rough gear wheel on a pipe | Rey |
| Grip, single | Curved | Bent by about 25 degrees | Dooku, Ventress, Ahsoka Tano's white pair |
| | Short | About half as long | Yoda: 15 cm instead of the usual 28 |
| | Long | Half as long again, for two hands | Legends |
| | Ribbed | Close rings over the whole length | Qui-Gon Jinn, Kit Fisto, Luke Skywalker |
| | Finned | Three long fins that reach past the emitter joint | Revan, Old Republic |
| | Noble | Smooth body with a slight waist and an inlay | Sidious, Leia Organa, High Republic |
| | Scrap | Two pipes tied together with cloth | Rey, Starkiller, Old Republic |
| Grip, double | Ring | Round guard around the hand, open at two sides | Inquisitors |
| Pommel | Duelist | Slanted, heavy end | Dooku |
| | Ring | Loose ring to hang it up | Leia Organa, Old Republic |
| | Noble | Rounded gold cap | Sidious, Mace Windu |
| | Scrap | Bolt and gear | Rey |

- The hilts of today cover the rest already: Classic for the thin neck of Luke Skywalker and Obi-Wan Kenobi, Sith for the slanted shroud of Anakin
  Skywalker and Vader, Consular for Mace Windu, Dark for the Darksaber, Double Guard for the Temple Guard and Double Sith for Maul.
- **Finishes.** Silver and black is the most common one on famous hilts and was missing before. Every new part has four finishes: silver and
  black, electrum (gold), white, and gunmetal and black. Curved, Long, Noble and Scrap grips have brown leather or cloth in addition. The older families got
  those of the four that they lacked. All new parts share one texture per finish.
- **Icons:** all grips keep the same two joints in the icon, so that layers still fit together. A long or short grip is hinted at by its drawing, not by its
  length. Short and side blades have blade layers of their own.
- **Recipes:** see [Survival](#survival).

Seen, but left out: the knuckle bow of several Old Republic hilts (the hand model would cut through it), hilts with a visible crystal chamber (hidden by the hand),
and the blaster in Ezra Bridger's first lightsaber, the light whip and the folding double hilt of Pong Krell, which are new weapons rather than parts.

#### Famous hilts

Since step 8, 30 famous hilts have an emitter, a grip and, unless they are double-bladed, a pommel of their own, 88 parts in all. They are modelled after
pictures of the originals, in the level of detail of the other parts, and are named after their owners. The classes of Darth Vader, Darth Malgus, Emperor
Palpatine, Pre Vizsla and the Jedi Temple Guard carry them; Valkorion, whose hilt is not known, and the classes without a named character keep the general ones.

| Hilt | Crystal | What makes it recognisable |
| --- | --- | --- |
| Skywalker | Blue | Side box at the mouth, brown clamp band, black grip bars |
| Darth Vader | Red | Slanted black shroud, black clamp box, raised black bars |
| Luke Skywalker | Green | Flared mouth on a thin copper neck, ribbed upper grip |
| Obi-Wan Kenobi | Blue | Wide mouth on a copper neck, black grip above a silver bulb |
| Count Dooku | Red | Bent hilt with a hooked claw over the mouth |
| Mace Windu | Purple | Silver and gold with black inlays |
| Yoda | Green | Short hilt and short blade, black bars |
| Qui-Gon Jinn | Green | Black ribbed head, pale green body with long ridges |
| Darth Sidious | Red | Slim, smooth, gold ends |
| Ahsoka Tano | White | Smooth white, slightly bent; a second emitter with a short blade for her shoto |
| Kylo Ren | Red, Cracked lens | Crossguard with side blades, rough dark body |
| Stellan Gios | Blue | Golden arms with side blades, black and gold body |
| Rey | Yellow | Two staff pieces tied with cloth, gear at the mouth |
| Cal Kestis | Blue | Long open claw, leather grip, brass band |
| Revan | Purple | Fins that reach past the ringed mouth |
| Darth Malgus | Red | Two axe blades of unequal length beside the mouth, worn black body, clawed pommel |
| Arcann | Yellow | Ringed chrome lips, tall dark bronze guard at the front, leather grip, chrome studs |
| Thexan | Yellow | The guard in pale metal with gold veins, engraved sleeve, waisted leather grip above an open frame |
| Vaylin | Yellow | Black guard blade with a golden edge, flared mouth, black neck, dark back framed in gold |
| Senya Tirall | Blue | The guard in bronze, plain grey sleeve, slanted silver rim, black neck |
| Shin Hati | Ember | Round plate below four prongs, wrapped grip |
| Plo Koon | Blue | Ribbed crown, blue pommel |
| Kit Fisto | Green | Ribbed, in a purple metal |
| Leia Organa | Blue | Copper body between silver rings, hanging ring |
| Asajj Ventress | Red | Bent grip in a black and silver check |
| Kanan Jarrus | Blue | Round plate and half-open emitter, bronze body |
| Mandalorian Darksaber | Black, flat blade | Square black hilt, slanted hand guard, close ribs |
| Darth Maul | Red, double | Long, grey, even rows of notches |
| Inquisitor | Red, double | Closed ring around the hand |
| Jedi Temple Guard | Yellow, double | White and gold |

- Each part has the finish of the original, called Original, and the four common ones as paintjobs, so a famous shape can also be had in gold or white.
- Where no source names the blade colour, as for Revan, it follows how the owner is usually shown.
- The general parts and their presets stay. The Dark hilt of the first black lightsaber stays too, because old worlds have it; the Mandalorian Darksaber is
  the accurate one.

### Lenses

An optional fifth slot that changes the character of the blade without changing its colour. Advanced Lightsabers and Original
Trilogy have the same idea. A lens is a part like the crystal, whose values are laid over the blade after it: Cracked has `BladeFlicker`, `BladeLightning` and
`BladeLightningSize`, Fine has `BladeWidth` and Inverting has `InvertBladeCore True`, which turns a light core dark and the dark one of a black crystal light.

| Lens | Effect |
| --- | --- |
| none | Steady blade, as today |
| Cracked | Restless edge, strong flicker and small arcs, using the blade lightning that exists |
| Fine | Thin blade |
| Inverting | Dark core with an edge in the colour of the crystal |

### What this gives

| | Before | After the conversion | After step 8 |
| --- | --- | --- | --- |
| Single | 14 | 20 emitters × 14 grips × 14 pommels × 14 crystals = 54,880 | 242 emitters × 199 grips × 183 pommels × 19 crystals × 4 lenses = 669,781,464 |
| Double-bladed | 6 | 20 emitters × 6 grips × 14 crystals = 1,680 | 242 emitters × 42 grips × 19 crystals × 4 lenses = 772,464 |

Each finish of a part counts as one here, and "no lens" as one of the lenses.

### Presets

87 instead of 20:

| Group | Step | Count | Presets |
| --- | --- | --- | --- |
| Those of today | done | 20 | Unchanged in look and name |
| Double-bladed in the missing colours | done | 8 | Cyan, Light Blue, Light Green, Indigo, Grey, Orange, Magenta, Black |
| New colours | done | 10 | Pink, Crimson, Ember, Gold, Viridian, single and double |
| New shapes | done | 18 | See below |
| Famous lightsabers | done | 31 | One for each of the [famous hilts](#famous-hilts), two for Ahsoka Tano |

The hilts of the 18 presets of step 5 use the parts of today, each colour with a family and a finish that suit it:

| Colour | Single | Double |
| --- | --- | --- |
| Pink | Classic, silver and copper | Double Jedi, silver and copper |
| Crimson | Sith, gunmetal and black | Double Sith, gunmetal and black |
| Ember | Sith, bronze | Double Guard, sand and leather |
| Gold | Consular, gunmetal and gold | Double Jedi, gunmetal and gold |
| Viridian | Sentinel, gunmetal | Double Guard, sand and leather |
| Cyan, Light Blue, Light Green, Indigo | today | Double Jedi, in the finish of the single one |
| Grey, Black | today | Double Sith, gunmetal and black |
| Orange, Magenta | today | Double Sith, in the finish of the single one |

The double hilts lacked six of these finishes, so step 5 painted them: pale brass, pale steel, silver and green, blue and gold for Double Jedi, bronze and violet
for Double Sith.

The 18 new shapes of step 7. The last column says which lightsaber the look reminds of:

| Preset | Crystal | Emitter, grip, pommel | Finish | Reminds of |
| --- | --- | --- | --- | --- |
| Shrouded Blue | Blue | Sith, Sith, Sith | Silver and black | Anakin Skywalker |
| Ribbed Green | Green | Classic, Ribbed, Classic | Silver and black | Qui-Gon Jinn |
| Green Shoto | Green | Short, Short, Sith | Silver and black | Yoda |
| Curved Red | Red | Duelist, Curved, Duelist | Silver and black | Dooku |
| Curved Blue | Blue | Duelist, Curved, Duelist | Electrum | Dooku as a Jedi |
| Curved White | White | Consular, Curved, Consular | White | Ahsoka Tano |
| White Shoto | White | Short, Curved, Consular | White | Ahsoka Tano, second one |
| Cracked Red Crossguard | Red, Cracked lens | Crossguard, Sith, Scrap | Gunmetal and black | Kylo Ren |
| Blue Crossguard | Blue | Crossguard, Noble, Noble | Electrum | Stellan Gios, High Republic |
| Noble Red | Red | Noble, Noble, Noble | Electrum | Sidious |
| Finned Red | Red | Sentinel, Finned, Sith | Gunmetal and black | Revan |
| Crowned Blue | Blue | Crown, Ribbed, Classic | Silver and black | Plo Koon |
| Clawed Blue | Blue | Claw, Scrap, Classic | Gunmetal and black | Cal Kestis |
| Guarded Ember | Ember | Disc, Long, Ring | White, white cloth | Shin Hati |
| Yellow Scrap | Yellow | Scrap, Scrap, Scrap | Gunmetal, brown cloth | Rey |
| Long Yellow | Yellow | Disc, Long, Ring | Electrum, leather | Old Republic |
| Round Black | Black | Classic, Classic, Classic | Gunmetal and black | Black blades other than the Darksaber |
| Double Red with Ring Grip | Red | Double Sith, Ring | Gunmetal and black | Inquisitors |

With the first three groups every colour exists as a single and as a double-bladed lightsaber. The first four groups
are named by their look, the famous lightsabers after their owners. Classes of characters, such as Darth Vader, may later get the lightsaber of their own.

## Survival

The pack had no recipes before, so this is a new offer and does not take anything away.

- **Crystals:** an amethyst shard, glowstone dust and the dye of the colour. Indigo takes blue and purple dye, Ember red and orange, Gold yellow
  and orange, Viridian green and cyan. A red crystal is a bled one (any other crystal, redstone and a fermented spider eye), a Crimson one is bled a second
  time, and a white one is purified (a red or crimson crystal and a ghast tear).
- **Crystal blocks:** kyber crystals are made from a crystal and an amethyst shard and drop the crystal. The full block is made from four crystals
  and drops them. Silk Touch takes the block itself.
- **Hilt parts:** four iron ingots for an emitter, two for a grip and two iron nuggets for a pommel, around one ingredient for the shape: copper
  ingot (Classic), quartz (Consular), leather (Sentinel), charcoal (Sith), obsidian (Dark), chain (Double Jedi), gold ingot (Double Guard), flint
  (Double Sith), blaze powder (Crossguard), iron nugget (Short), bamboo (Duelist, Curved), white wool (Disc, Long, Ring pommel), bone (Claw), gold nugget (Crown),
  lapis lazuli (Noble), raw iron (Scrap), ink sac (Ribbed), prismarine shard (Finned) or iron bars (Ring grip). Finishes are made with dyes at the paintjob table, so they need no recipe.
  Each famous hilt has one ingredient for all its parts, mostly a hint at its owner: sand (Skywalker), blackstone (Vader), kelp (Kit Fisto), lily pad (Yoda).
- **Lenses:** a glass pane, an iron nugget and flint (Cracked), an amethyst shard (Fine) or an ink sac (Inverting).
- **Empty hilt core:** two copper ingots and redstone, twice as much for the double-bladed one. It is the weapon with an empty list of parts. Without
  it nobody could start from single parts.
- **Forge:** four iron ingots, a smithing table and any kyber crystal.
- The recipe book shows crystals after an amethyst shard is found, forge and cores after a crystal, and parts after a core or the forge.
- The recipes are written as files only, in `recipes/` for 1.20.1 and in `recipe/` for 1.21.1, because the `Recipe` key of a definition knows neither
  a choice of ingredients nor an empty hilt. A test compares both folders and makes sure that every part can be made.
- Crystals in caves are left for later. World generation changes worlds and would need an own option.

## Sounds

All colours share the sounds of today, and that stays. The forge uses sounds of Minecraft for fitting a part, for
completing a weapon and for taking it apart, and the weapon's own ones for the blade of the preview. The Darksaber is described as higher and more like a screech, and a cracked crystal should crackle; both are optional and come last. New
sounds are our own, measured against known ones and never copied.

## Other mods

Looked at in the local collection, only for ideas and proportions:

| Mod | Idea | Taken over |
| --- | --- | --- |
| Advanced Lightsabers 1.2.2 | Emitter, switch section, body and pommel from 16 hilts, 18 colours, focusing crystals. Each part has a height and is stacked | Parts with lengths, lenses, colour range |
| | Disassembly station: 2,400 ticks, fuel, parts can be lost. Hilts below 19 cm are refused | Not taken over |
| Original Trilogy 0.12.13 | Emitter, activator, grip, pommel. Forge, dismantle and merge screens. At most two crystal effects, only one of them on the core | Presets, dismantling at the forge |
| StarWCraft 2.0.0 | Hilt, crystal and emitter with bonuses. Name made from colour and kind | Naming, crossguard and curved hilts. Not the bonuses |
| SWGC 1.0.3.1 | Two lightsabers and a connector make a double one. Colours tied to the light and the dark side | Idea for later |
| Legends 8.6.2 | Mixes the sections of 18 designs | Confirms that sections of different hilts look right together |
| Parzi's Star Wars Mod | Forge block, many character hilts | None |

**References for steps 5, 7 and 8**, looked at on 2026-12-30: about 35 lightsabers with pictures and measures in Wookieepedia, the hilts of eleven mods of the local
collection, and about 280 hilts of The Old Republic (149 single, 129 double-bladed) from the local game. The mods agree on which designs are famous: most have
Luke and Anakin Skywalker, Obi-Wan Kenobi, Vader, Dooku, Maul, Mace Windu, Yoda, Ahsoka Tano, Kylo Ren and the Darksaber.

**Rights:** no code, model, texture or sound is copied from any of them, whatever their licence says. The permission for the Fury ship
does not cover hilts from The Old Republic, so their models and textures are never used. Revan's and Darth Malgus's hilts are our own models after
pictures in Wookieepedia. Those of Arcann, Thexan, Vaylin and Senya Tirall are too; for the last three, the game's own models were also looked at for
their sections and colours. Pictures or models of that game never get into a repository.

## Steps

Each step ends with both versions compiled and their unit tests passed. Steps 1 to 4 are released together, because the old lightsabers are replaced in
step 2.

0. **Trial, done.** Classic and Sith hilt cut into three parts, neutral blade with tint. Compare pictures of the blue, red and black blades with
   today, with and without shader mods, and look at a mixed hilt. If the blade or the joints do not convince, the design changes here.
1. **Engine, done.** `PartSlot`, storage, default parts, `WeaponAssembly`, blade effects per item, drawing, `Preset` and `Replaces` for weapons, class
   syntax, tooltips. Nothing changes for packs without these keys. Parts are drawn through `GpuModelCache` like the weapon itself; the present
   drawing of attachments does not use it.
2. **Conversion of the pack, done.** Solid tubes and a dark core without glow, see [Result of the trial](#result-of-the-trial). 21 parts, 14 finishes, 14 crystals, two weapons, 20 presets with their old names. Classes and category files name them.
3. **Forge, done.** Block, menu, screen, sounds, translations, look of the empty core.
4. **Icons, done.** The layers and the model that combines them.
5. **More presets and colours, done.** 5 new crystals with recipes, 18 presets from the parts of today, 6 finishes for double hilts, 30 crystal blocks in the 15 missing colours. No new model
   and no engine work.
6. **Survival, done.** 192 recipes with those of steps 5, 7 and 8, drops of the crystal blocks.
7. **New parts, done.** 20 parts, 3 lenses, 18 presets and the four common finishes. New in the engine: side blades, an angle for the lower joint, blade width, inverted core,
   lightning from a part and blade layers by name.
8. **Famous hilts, done.** 88 parts for 30 famous hilts, 31 presets with the names of their owners. No engine work.
9. **Documentation.** Wiki pages on config keys, categories and abilities, changelogs, and removal of this file.

Possible later: joining two lightsabers to a double-bladed one, a second crystal for a blade of another colour, crystals in caves, a rack for
display, an own switch section, parts for the electrostaff and for blasters.

## Result of the trial

Done on 2026-12-29 with the Classic and the Sith hilt, in a separate copy of the project. Pictures were taken of today's lightsabers and of the trial
at the same place, on 1.20.1 without shaders, with Complementary Reimagined and with BSL, and on 1.21.1 without shaders and with Complementary.

| Question | Result |
| --- | --- |
| Is the tinted blade the same as today? | **Yes.** Blue, red and black (flat) stay within the flicker of today's glow, on both versions and with both shader packs. Only a handful of single pixels at blade edges differ more |
| Do the parts fit? | **Yes.** All 8 combinations of the two hilts are free of gaps and steps. No tube or box crosses a joint |
| Does a black crystal work in a round emitter? | **Only with two corrections**, see below |

Two faults showed up that the lightsabers have today already. Step 2 has to correct them, and both corrections were tried:

1. **The tubes are inside out.** `addCylinder` winds upright and sideways tubes the other way round than lengthwise ones. Weapons leave out faces that
   look away, so one sees the inner back wall of each tube instead of its outside. `part.flip = true` before `addCylinder` corrects it, and
   the hilts look clearly more solid. On a round black blade the glow shines through the missing front and turns it grey; with solid
   tubes it is black. The hilts then no longer look exactly as today, but better.
2. **The black blade is white with shaders.** They brighten all glowing parts, also a black core. Drawn as a solid part without glow, the
   core is black without shaders and with Complementary. With BSL it is only light grey, because the light of the white edge spreads over it. That is
   better than today; a dimmer edge may improve it further and is tried in step 2.

## Result of the conversion

Looked at on 1.20.1 and 1.21.1, next to three of the old lightsabers in the same picture.

- All 20 presets have the blade of their predecessor. The hilts are solid now. Mixed shapes have no gaps or steps, also the flat emitter on a round grip.
- **The shell has to be drawn before the core.** The other way round it colours the core: white cores took on the blade colour and the black one
  turned grey. Shader mods draw everything opaque first whatever the order, so the dark core counts as see-through too, although it is not.
  `PartBladeRendererTest` guards both.
- Old items that no player has touched yet, such as those in item frames, are drawn from their parts as well.
- 400 lightsabers in view: 50 frames per second with the old models, 42 with parts and 40 with 140 different combinations.
- The black blade is black without shaders and with Complementary, and dark grey between white edges with BSL. The old one is white with both shader packs.
  Dimmer edges hardly darken it further, so the edge stays white.

## Tests

Unit tests:

- **Solid tubes:** the faces of every tube of a part look outwards.
- **No diversity lost:** each of the 20 old names leads to a preset with the colour values, hilt parts and finishes written down in a fixed table.
- Side blades, bent grips and lenses are worked out right.
- Every crystal has a single and a double-bladed preset. Every part and paintjob that a preset names exists and fits its slot.
- No data gives the defaults, empty data gives an empty hilt, and an empty required slot keeps the weapon switched off.
- Fitting, exchanging and taking apart keep the number of items, also with a full inventory and when the screen is closed.
- A part is refused by a weapon without its slot, also with `forceAllowAllAttachments`.
- Old items convert once and keep name, enchantments and on/off state.
- Recipe files exist for both versions.

In the game, when the user asks for it: looks in first and third person, Saber Throw, blocking, held light, soldiers with lightsabers, two players at
one forge, a copy of an old world. Drawing and items are version sensitive, so the sensitive part is checked on both versions.

## Risks

| Risk | Answer |
| --- | --- |
| Old lightsabers vanish or change colour | Hidden old items, the fixed table in the tests, a trial with a copy of a real world |
| Parts are doubled or lost at the forge | Only the server changes items, with tests for each path |
| Mixed hilts show gaps or steps | Collars at the joints, and a picture of all 5 × 5 × 5 shapes to check by eye |
| Tinted blades look different with shaders | Settled by the trial: they do not |
| Three models instead of one per hilt slow down crowds | Measured in step 2: about 0.01 ms per lightsaber and frame, so the parts are not joined |
| Icon layers do not line up | Settled: they are cut at the same place for all hilts |
| The creative tab gets crowded | Parts in the attachments tab, presets in the weapons tab |
| Other changes to blades happen at the same time | Lightning and the electrostaff are new. Rebase on them before step 1 |

## Decisions

| # | Question | Proposal |
| --- | --- | --- |
| 1 | How far can a hilt be taken apart? | Emitter, grip and pommel. The switch stays on the grip. Other mods have a fourth section, and the models could be cut there at about 0.35, but it is hardly visible in the hand |
| 2 | Do the 20 old lightsabers stay as own items? | No, they become presets of two weapons, and hidden items keep the old names |
| 3 | Do parts change combat values? | No, only the look |
| 4 | Does a short blade have less reach? | No. The reach stays as shown by the weapon, although the blade looks shorter |
| 5 | Does taking apart cost anything? | No, always without loss |
| 6 | Must red be bled and white be purified? | Yes in recipes, as a nod to the lore. No link to Force powers |
| 7 | Are crystals tied to the light or the dark side? | No, everyone may use every colour |
| 8 | How many presets? | 87, after step 8 |
| 9 | Do players choose parts in the class menu? | Not at first. Classes hand out presets |
| 10 | Are presets named after famous owners? | Only those of step 8, whose parts are modelled after the original. All others are named by their look |

## Sources

- Colours and their owners, bleeding and purifying, kinds of crystals: [Kyber crystal](https://starwars.fandom.com/wiki/Kyber_crystal)
- Components, construction and variants: [Lightsaber](https://starwars.fandom.com/wiki/Lightsaber)
- Hilt and blade variants, gold and viridian blades, electrum: [Lightsaber, Legends](https://starwars.fandom.com/wiki/Lightsaber/Legends)
- Flat blade, slit-shaped emitter, sound: [Darksaber](https://starwars.fandom.com/wiki/Darksaber)
- Measures and looks of famous ones: [Skywalker](https://starwars.fandom.com/wiki/Skywalker_lightsaber), [Yoda](https://starwars.fandom.com/wiki/Yoda's_lightsaber),
  [Dooku](https://starwars.fandom.com/wiki/Dooku's_lightsaber), [Sidious](https://starwars.fandom.com/wiki/Darth_Sidious'_lightsabers),
  [Kylo Ren](https://starwars.fandom.com/wiki/Kylo_Ren's_lightsaber), [Shin Hati](https://starwars.fandom.com/wiki/Shin_Hati's_lightsaber),
  [Leia Organa](https://starwars.fandom.com/wiki/Leia's_lightsaber), [Rey](https://starwars.fandom.com/wiki/Rey's_lightsaber)
- Kinds of hilts: [curved](https://starwars.fandom.com/wiki/Curved-hilt_lightsaber), [crossguard](https://starwars.fandom.com/wiki/Crossguard_lightsaber),
  [shoto](https://starwars.fandom.com/wiki/Shoto_lightsaber), [spinning](https://starwars.fandom.com/wiki/Double-bladed_spinning_lightsaber)
- Hilts of The Old Republic: the local game. [Jedipedia](https://swtor.jedipedia.net/en) lists its items too
- Reference mods: decompiled classes in the gitignored `decompiled/` folder.
