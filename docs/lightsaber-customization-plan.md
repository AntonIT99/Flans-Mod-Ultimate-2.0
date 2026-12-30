# Modular lightsabers and the lightsaber forge: plan

Written on 2026-12-29. **Status: steps 0 to 2 are done: all lightsabers of the Star Wars pack are put together from parts,
but players cannot exchange the parts yet. See [Result of the conversion](#result-of-the-conversion).** Delete this file once the feature is complete and the wiki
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
- A curved grip also names an angle for its upper end.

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

Five new ones, each with a source in the lore. Their values are chosen in the game, clearly apart from their neighbours:

| Crystal | Lore |
| --- | --- |
| Pink | Seeker crystals |
| Crimson | Listed next to red for bled crystals. Darker than red |
| Ember | Reddish orange, as carried by Baylan Skoll and Shin Hati |
| Gold | Legends. Deeper than yellow |
| Viridian | Legends. A dark, cool green |

### Hilt parts

From the models of today, 21 parts:

| Slot | Parts |
| --- | --- |
| Emitter | Classic, Consular, Sentinel (prongs), Sith (shroud), Dark (flat blade), Double Jedi, Double Guard, Double Sith |
| Grip, single | Classic, Consular, Sentinel, Sith, Dark |
| Grip, double | Jedi (hinge), Guard (wrapped), Sith (finned) |
| Pommel | Classic, Consular, Sentinel, Sith, Dark |

New parts, all of our own design, in the order of their worth:

| Part | What it does | Lore |
| --- | --- | --- |
| Crossguard emitter | Two short side blades | Kylo Ren; an old design from the time of Malachor |
| Short emitter | Shorter blade for a shoto | Yoda, Ahsoka Tano |
| Curved grip | Bent hilt for one-handed fencing | Dooku |
| Long grip | More room for two hands | Long-handle lightsabers of Legends |
| Ring grip, double | Round guard of the Inquisitors | Spinning lightsaber |
| Hilts of two more families | For example a slim early hilt and a rough hilt made of scrap | Hilts are made by their owners |

### Lenses

An optional fifth slot that changes the character of the blade without changing its colour. Advanced Lightsabers and Original
Trilogy have the same idea.

| Lens | Effect |
| --- | --- |
| none | Steady blade, as today |
| Cracked | Restless edge, strong flicker and small arcs, using the blade lightning that exists |
| Fine | Thin blade |
| Inverting | Dark core with an edge in the colour of the crystal |

### What this gives

| | Today | After the conversion, without any new part |
| --- | --- | --- |
| Single | 14 | 20 emitters × 14 grips × 14 pommels × 14 crystals = 54,880 |
| Double-bladed | 6 | 20 emitters × 6 grips × 14 crystals = 1,680 |

Each finish of a part counts as one here.

### Presets

46 instead of 20:

| Group | Count | Presets |
| --- | --- | --- |
| Those of today | 20 | Unchanged in look and name |
| Double-bladed in the missing colours | 8 | Cyan, Light Blue, Light Green, Indigo, Grey, Orange, Magenta, Black |
| New colours | 10 | Pink, Crimson, Ember, Gold, Viridian, single and double |
| New shapes | 8 | Red curved, blue curved, green shoto, white shoto, red cracked crossguard, round black blade, red double with ring grip, yellow long grip |

With the first three groups every colour exists as a single and as a double-bladed lightsaber. Presets are named by their look and not after a
person. Classes of characters, such as Darth Vader, may later get a combination of their own.

## Survival

The pack had no recipes before, so this is a new offer and does not take anything away.

- **Crystals:** an amethyst shard, glowstone dust and the dye of the colour. Indigo takes blue and purple dye. A red crystal is a bled one (any
  other crystal, redstone and a fermented spider eye), and a white one is a purified red one (red crystal and a ghast tear).
- **Crystal blocks:** kyber crystals are made from a crystal and an amethyst shard and drop the crystal. The full block is made from four crystals
  and drops them. Silk Touch takes the block itself.
- **Hilt parts:** four iron ingots for an emitter, two for a grip and two iron nuggets for a pommel, around one ingredient for the shape: copper
  ingot (Classic), quartz (Consular), leather (Sentinel), coal (Sith), obsidian (Dark), chain (Double Jedi), gold ingot (Double Guard) or flint
  (Double Sith). Finishes are made with dyes at the paintjob table, so they need no recipe.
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

Looked at in the local collection, only for ideas:

| Mod | Idea | Taken over |
| --- | --- | --- |
| Advanced Lightsabers 1.2.2 | Emitter, switch section, body and pommel from 16 hilts, 18 colours, focusing crystals. Each part has a height and is stacked | Parts with lengths, lenses, colour range |
| | Disassembly station: 2,400 ticks, fuel, parts can be lost. Hilts below 19 cm are refused | Not taken over |
| Original Trilogy 0.12.13 | Emitter, activator, grip, pommel. Forge, dismantle and merge screens. At most two crystal effects, only one of them on the core | Presets, dismantling at the forge |
| StarWCraft 2.0.0 | Hilt, crystal and emitter with bonuses. Name made from colour and kind | Naming, crossguard and curved hilts. Not the bonuses |
| SWGC 1.0.3.1 | Two lightsabers and a connector make a double one. Colours tied to the light and the dark side | Idea for later |
| Legends 8.6.2 | Mixes the sections of 18 designs | Confirms that sections of different hilts look right together |
| Parzi's Star Wars Mod | Forge block, many character hilts | None |

**Rights:** no code, model, texture or sound is copied from any of them, whatever their licence says. The permission for the Fury ship
does not cover hilts from The Old Republic, so these are not rebuilt either.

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
4. **Icons, done.** 84 layers and the model that combines them.
5. **More presets and colours.** 8 double-bladed ones, 5 new crystals with 10 presets, missing colours of the crystal blocks.
6. **Survival, done.** 46 recipes, drops of the crystal blocks.
7. **New parts.** Crossguard, short emitter, curved, long and ring grip, lenses, 8 presets, common palette of finishes.
8. **Documentation.** Wiki pages on config keys, categories and abilities, changelogs, and removal of this file.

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
| 8 | How many presets? | 46, after step 7 |
| 9 | Do players choose parts in the class menu? | Not at first. Classes hand out presets |

## Sources

- Colours and their owners, bleeding and purifying, kinds of crystals: [Kyber crystal](https://starwars.fandom.com/wiki/Kyber_crystal)
- Components, construction and variants: [Lightsaber](https://starwars.fandom.com/wiki/Lightsaber)
- Hilt and blade variants, gold and viridian blades, electrum: [Lightsaber, Legends](https://starwars.fandom.com/wiki/Lightsaber/Legends)
- Flat blade, slit-shaped emitter, sound: [Darksaber](https://starwars.fandom.com/wiki/Darksaber)
- Reference mods: decompiled classes in the gitignored `decompiled/` folder.
