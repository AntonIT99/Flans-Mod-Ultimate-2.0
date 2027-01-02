# Species: design

Written on 2026-12-29. **Status: all five phases are built.** The first three have been tried in the
game, phases 4 and 5 have not.

A species is the body a player, bot or NPC has: its model, skins, size and traits. Content packs register their own. The Star
Wars pack is the first user, with a droid species that comes from the droid armors, but nothing here is specific to it.

The agreed points are in [Decisions](#decisions). Points that were assumed and not asked are in [Assumptions](#assumptions).
Names of definition keys, config options and commands are proposals.

## Goals

- Players, bots and NPCs can have a body other than the human one, and everyone sees the same body.
- Hits, eye height and look belong together: what is drawn is what is hit.
- Armor keeps working. A species says which pieces fit it.
- Packs, classes and worlds that use none of the new keys behave as before.
- Both Minecraft versions behave the same.

Not part of this: movement or attacks of mobs, as in a morph mod.

## What exists today

| Part | State | Consequence |
| --- | --- | --- |
| Droid armors | 61 pieces of the Star Wars pack. Each is one helmet-slot item whose model is the whole droid, with `Invisible True` | A droid is already a body in all but name. The species is derived from the worn piece |
| `Invisible` | Gives players and mobs the invisibility effect. `FlanBot` and the NPC module each have code of their own around it | The species hides the body itself. The key stays for packs that use it |
| Traits on armor | `Bloodless`, `HeadHitsAsBody`, `ProtectsAlone`, `NightVision`, `MoveSpeedModifier` | Stay on the armor. Species get the ones that describe a body |
| Class skins | `SkinOverride`, drawn at random with each class, sent by `PacketPlayerClassSkins`, drawn by `PlayerSkinOverrides` | The model for choosing and sending a species. Only works with the standard player model |
| Hitboxes | `PlayerSnapshot` builds limbs from a `HumanoidBody` with scales and offsets per part. Players always get the standard one | Humanoid species need a `HumanoidBody` of their own, no new hit test |
| Body size | No code changes a player's size. 1.21.1 has a scale attribute, 1.20.1 has none | Needs one solution for both versions, see [Size](#size) |
| Held items | `ArmorHands` moves them to an armor model's own arms | Can serve free species models |
| Item-less types | `ItemlessTypeRegistry` keeps classes, teams and loadout pools apart per pack | Species use it too |
| Uniform choice | `UniformChoices` lists what a player may pick in the class menu | The model for the species choice |

## Definition

A new folder `species` with one file per species, read by a new `SpeciesType` without an item.

```
Name Twi'lek
ShortName Twilek
Icon twilek

// Body
Body Humanoid
Model wolffstarwars.TwilekHead
Skin blue wolffstarwars_twilek_blue
Skin green wolffstarwars_twilek_green

// Size
Height 1.8
EyeHeight 1.62
PartScale Head 1.0 1.0 1.0

// Armor
HideArmor Head
ShowArmor SomeOpenHelmet

// Traits
MaxHealth 20
MoveSpeedModifier 1.0
```

- **`Body Humanoid`**: the player model with changed proportions (`PartScale`, `PartOffset`) and extra parts from `Model`,
  each fixed to the head, body, an arm or a leg. Armor, gun poses and hitboxes follow the same proportions.
- **`Body Free`**: any shape, from a model with its own animation and hand positions. Armor is not drawn. Hitboxes come from
  the definition, as simple boxes marked head or body.
- **`Body Armor`**: the species has no body of its own and is only available through a worn armor. This is the droid.
- **Skins** belong to the species and have names. They are picked at random or in the menu.
- **Human** is built in. It keeps the player's own Minecraft skin, and a class's `SkinOverride` applies to human only.
- **Traits** are health, speed, jump, knockback, step sounds, `Bloodless`, `HeadHitsAsBody`, `NightVision`, `WaterBreathing`,
  `FireResistance` and fall damage, under the names the armor already uses, and `NeedsAir`, off for droids. They always count, in rounds as well. Balancing
  is up to the pack.

### Armor that does not fit

Such a piece can be worn and protects as usual, but is not drawn. `HideArmor` names the slots, `ShowArmor` and `HideArmor`
with a short name make exceptions. This holds for armor of every mod, so it must cover the vanilla armor layer as well as
`CustomArmorLayer`.

## Droids

The Star Wars pack defines one species `droid` with `Body Armor`. Each droid armor names it:

```
Species droid
BodyHeight 0.96
BodyEyeHeight 0.9
DrawOtherArmor False
```

- **Wearing such an armor makes the wearer a droid**, whoever puts it on: player, bot, NPC or mob. Taking it off brings the
  earlier species back.
- The armor may set its own size and hitbox. T3-M4 becomes small, the B1 stays standard. Without the keys the species' size
  counts.
- Whether other pieces are drawn on the droid is set per armor.
- The droid armors lose `Invisible True`, because the species hides the body.

### Choosing a droid

Choosing "Droid" opens a second list with the droids. One of them must be picked, and picking it puts on its armor item.

| Player | Droids they can pick | What happens |
| --- | --- | --- |
| Creative, or may use the give command | All, whether carried or not | They get the item for free and it is put on |
| Everyone else | Only droids whose armor item is in their inventory | That item is put on |

- A droid that cannot be picked is greyed out. Its tooltip says that the armor item is needed.
- "Droid" itself is greyed out when no droid can be picked, with a tooltip that gives the reason. For a creative player this
  only happens if no pack has a droid armor.
- These are the defaults. The server config can also allow every droid for everyone, or require the item from everyone.
- The server checks the rule again when the choice arrives. The greyed-out entry is only a display.

## Changing species

Outside rounds there are three ways:

- **Command**: `/species set <species> [skin]`, with a target for operators and command blocks, and `/species get`.
- **Selection screen**: all species with a turning preview, their skins and traits, opened from the Flan's Mod menu and by a
  key without a default binding.
- **Block**: a right click opens the same screen, also where the server restricts the other two. Any pack block can do it with
  one key. The Star Wars pack gets a cloning machine.

The server config decides how often players may use the command and the screen:

| Setting | Meaning |
| --- | --- |
| Anytime | Default |
| After death | One change after every death |
| First join | One change, when joining the server for the first time. The screen opens by itself |
| Disabled | Only blocks, operators, classes and worn armor change the species |

In a round the class decides, and none of the three ways works.

## Classes and rounds

```
Species human 80
Species Twilek 20 blue green
Species droid 10 BattleDroid
```

- The number is a weight and optional. The names after it restrict the skins, or name the armor of a droid.
- The species is drawn at random at every spawn. The class menu also lets the player pick one, as it does with uniforms. A
  server option turns this choice off.
- A droid entry puts its armor in the helmet slot in place of the class's `Hat`. One class can mix humans and droids.
- Existing droid classes need no change, because their `Hat` already makes the wearer a droid.
- The deploy screen, the preview, `/tryclass` and the Teams editor show and set the species.

## Bots and NPCs

- **`FlanBot`** of a class draws a species from the class, like its skin today. A definition in `bots` may name one with
  `Species`.
- **Round bots and class soldiers of the NPC module** do the same and get the same traits as players.
- **Custom NPCs** get the species in two places: the model selection of the editor, and the soldier browser, which offers the
  species of the chosen class.
    - Picking a species sets the editor's health and speed to those of the species, once. They can be changed afterwards, and
      what the editor says counts.
    - Look, size, hitboxes and body traits such as `Bloodless` always come from the species.
    - Picking a droid opens the list of droids and puts the armor in the NPC's helmet slot.
- Custom NPCs' own size and part scales multiply those of the species.

## How it works

### Which species counts

One place answers this for every living entity, in this order:

1. the species of a worn armor
2. in a round, the species drawn or picked with the class
3. the species the player, bot or NPC has chosen
4. human

A `BodyState` holds the result: species, skin, size and hitboxes. Everything else asks for it instead of looking at the
armor or the class again.

### Saving and sending

- The chosen species of players and the number of changes used are saved with the overworld, as `AbilitySavedData` does. They
  survive death and logging out.
- Class species live in `PlayerData` next to the class skin, so the chosen one is untouched when the round ends.
- Clients get species and skin of every player at login and on change, like class skins. Armor needs no packet, because worn
  items are already sent.
- A species that is no longer installed is kept in the save and treated as human until it returns.

### Size

`SpeciesSize` hooks the dimensions of living entities themselves. The size events of the loaders do not suffice: vanilla checks
whether a pose has room with `getDimensions(pose)`, which never asks them. The scale attribute of 1.21.1 was left out because
it also changes reach, step height and more, and has no counterpart in 1.20.1. Only the height changes, the width stays that of
a player.

- **Tall species collide like a normal player**, so that doors and maps stay usable, but their limbs are hit at full height.
  `RealHeight True` lets a species collide at its real height.
- Small species collide at their real size and fit through small openings.
- Changing to a larger body where there is no room must not push the player into a block. Such a change is refused, or for
  armor the collision box stays small until there is room.
- Lying, crouching, swimming and sitting poses scale with the body.

Flan rounds test a player's limbs without looking at the box first, so a tall player is hit correctly. Two cases need work:

- `Raytracer` tests bots and NPCs by their box first. It needs a box that encloses the drawn body.
- Arrows, swords and other mods only know the collision box. They pass over the head of a tall species. `RealHeight` avoids
  this.

### Drawing

- Players: `PlayerRenderer` keeps drawing. The player itself reports the skin of the species, and wide arms, so previews and
  first person show it too. `CustomArmorLayer` draws the species' model below the armor: the extra parts of a humanoid, or
  the whole body of `Body Free`, for which the player model is left out as it is for a droid armor.
- Proportions are applied after the player model is posed, and taken back before the next entity. Armor copies them. Armor with
  joints of its own keeps the player model's joints on a body with resized parts.
- A humanoid is drawn at its `Height`. The models of `Body Free` and `Body Armor` are built at the size they have.
- First-person arms show the species' skin and arms.
- If another mod replaces the player renderer or model, the look is left to that mod, as class skins do today.
- `FlanBot` and Custom NPCs reuse the same model, not a copy.
- Species models go through the batched model cache like armor, because large battles spend most of their frame time there.

## Order of work

Each phase ends with unit tests and compilation for both versions, the wiki and the changelog. Game tests run when requested.

| Phase | Content | Finished when |
| --- | --- | --- |
| 1 | `SpeciesType`, which species counts, saving, sending, `/species`, size. `Species` on armor. Droid species with all 61 armors | Droids look as before without the invisibility effect, T3-M4 is small and is hit where it is drawn |
| 2 | Humanoid and free bodies: skins, proportions, extra parts, hitboxes, hidden armor, first-person arms | One humanoid and one free test species, not shipped, work with guns and armor |
| 3 | Selection screen, server config, block function, cloning machine | Every row of the two tables above holds for creative and survival players |
| 4 | Classes, weights, class menu, Teams editor, `FlanBot` | A class with humans and droids works in a round with players and bots |
| 5 | NPC module: model selection, soldier browser, round bots | An NPC keeps its species and edited values after a restart |
| Later | Vanilla and modded mobs as species, with look and size only | |

Customization came on top after phase 5: groups of options drawn over the skin (`OptionGroup`, `Option`, `OptionColor`), male and female
bodies (`FemaleBody`, `FemaleModel`) and a height of 5% more or less (`SizeRange`). Humans keep their own skin unless they make up a look. The keys are
in the wiki's `ConfigReference.md`.

The first release has human and droid. Twi'leks, Wookiees and the others of the Star Wars roadmaps follow one by one after
phase 2.

Phase 1 also updates two lines that no longer hold: "A droid worn as armor keeps the hitbox of a player" in the Star Wars
pack's droid roadmap, and `Invisible` in the wiki's `ConfigReference.md`.

## Risks

- **Droids become visible to mobs and sensors.** The invisibility effect made monsters notice droid players late and kept them
  out of the heat view. Both end with phase 1. This is intended, but players will notice it.
- **Size touches much code**: vehicle seats, prone, camera, ability poses and `Pose.STANDING` checks assume a normal
  player. Each has to be checked with one small and one tall body.
- **Player animation mods and shader packs** may expect the standard player model.
- **Smaller targets are harder to hit.** T3-M4 becomes much harder to hit than it is today. Its protection may need another
  look.
- **Free armor**: creative players and operators get droid armor for nothing by design. A survival player must not get there
  through the packet, a class change or the block.

## Decisions

Made on 2026-12-29.

1. There is one droid species, always tied to a worn droid armor. There is no bare droid body.
2. A species sets look, size and traits. Traits always count, also in rounds.
3. Packs can register humanoid and free models.
4. A droid armor may set its own size, and whether other armor is drawn with it.
5. Armor that does not fit protects but is not drawn.
6. Tall species use a normal player's collision box, unless the pack asks for the real height.
7. Species bring their own skins. Human keeps the player's skin.
8. In rounds the species is random with weights, or the player's pick unless the server forbids it.
9. Outside rounds players change by command and screen, anytime by default. A block can allow it where the server does not.
10. Creative players and those with the give command have every droid unlocked. Others need the item in their inventory.
11. For Custom NPCs, picking a species fills in health and speed once. The editor's values count.
12. Mobs come later, with look and size only.
13. The first release has only human and droid.

## Assumptions

Not asked, so correct them where they are wrong.

1. A broken droid armor no longer makes its wearer a droid.
2. The chosen species survives death and logging out, and returns after a round.
3. A helmet already worn goes to the inventory when a droid armor is put on. If the inventory is full, the change is refused. An unchanged
   droid armor of someone who has every droid anyway is discarded instead, or trying out droids would fill the inventory.
4. A class without `Species` makes its players human in a round, whatever they chose outside. Otherwise a chosen species would
   bring its traits into every class.
5. Players can turn class skins off, but not species, because the hitboxes must match what others see.
6. A droid armor already worn counts as carried.
7. The era restrictions grey out droids for everyone except creative players and those with the give command.
8. The block costs nothing and does nothing during a round.
9. Right to the give command means permission level 2, the level the command itself asks for. The same level is free of the limits
   on when to change. Creative mode alone is not.
10. Only a choice that changes something uses up a change. A death during a round brings no new one.
11. With "First join", the screen opens by itself once per player. Whoever closes it without choosing can still choose later.
12. A species chosen while wearing a droid armor is kept and counts once the armor is off. The screen says so.
