# Force powers: specification and work plan

Handover document, written on 2026-12-27. It holds everything needed to continue without the earlier conversation.

**Status: nothing is implemented.** The specification is still under review. The user asked to review it before
any implementation starts, and has not yet answered all [open decisions](#open-decisions). Get those answers first.

How to read the statements below:

- **Decided**: the user said so.
- **Proposed**: suggested to the user, not confirmed. Numbers are starting values for balancing.
- **Open**: needs the user's answer.

Update this file when a decision is made or a phase is finished. Delete it once the feature is complete and the wiki
describes it.

## What the user wants (decided)

- Force powers, available with the Star Wars pack.
- Powers are **not** tied to armour. An earlier proposal to enable them through armour keys was rejected.
- Each power has its own **item**. Right-clicking it adds the power to the player's **abilities**.
- Abilities sit in new, distinct slots. Each slot has its own key binding, and the number of slots is limited.
- With no ability the HUD shows nothing. With at least one, it shows them.
- Abilities can be removed and switched ("maybe in the E menu?").
- Abilities have levels ("maybe something like dark side or light side points in the case of star wars?"). Each level
  gives better stats and more spectacular effects.
- The highest level of Force Lightning should be comparable to Palpatine's in Episode 9: a storm that rises into the
  sky and strikes a whole fleet.
- There are 4 slots by default, and the number is configurable.
- In team rounds, powers start at levels fixed by the class. Players can still level up during the round for as long as
  they survive, as a reward for surviving. Dying in the round resets the levels.
- Dying outside a team round keeps the levels. A config option, off by default, resets them there too.
- How to get the items in survival is a later topic. Do not design it now.
- The special effects should be as good as possible, so the techniques of other Star Wars mods were studied (see
  [Effects](#effects)).

## Open decisions

**1. How levels are gained.** Spend points on chosen powers, or let all powers of a side level up together from a total?
Recommendation: spend points. The user asked for an explanation of the two before choosing.

**2. How light and dark limit each other.** The user wants a restriction that keeps Jedi and Sith different, without
making grey Jedi impossible, and wants to review options. Options:

- **A. Alignment limits the top levels** (recommended). An alignment value from -100 (dark) to +100 (light) moves with the
  light and dark powers a player uses. Levels 1 to 3 are open to everyone. Level 4 of a side needs 40 points of alignment
  to that side, level 5 needs 75. Grey Jedi can use both sides up to level 3, but never the strongest form. Neutral
  powers are not limited. A player who changes sides keeps the bought levels, but they work only up to the allowed level.
- **B. Alignment changes the energy cost.** All levels are open to everyone, but powers of the opposite side cost up to
  twice the energy.
- **C. Choice of a path.** The player picks Jedi, Sith or Grey, which sets the allowed powers and levels. Changing it
  costs something.

The user was also shown, without objecting so far: a separate Abilities screen opened from the inventory, using up the
item, and one shared energy bar. Treat these as proposed, not decided.

## Specification (proposed)

### Learning and slots

- A power is an item, defined by a text file in a pack's new `abilities` folder.
- Right-clicking learns the power at level 1 and uses up the item, except in Creative. If the power is already known,
  nothing happens and the item stays.
- A learned power goes into the first free slot. With all slots full it is still learned, and a message says so.
- Emptying a slot does not unlearn the power, and its level stays.
- Learned powers, slots, levels and points are saved with the world and survive death. With the config option for losing
  levels on death, levels go back to 1 and unspent points are lost, but powers stay learned.
- The number of slots is a server setting, 4 by default and at most 8. Lowering it only hides the extra slots.
- If a pack is removed, keep the saved data of its unknown powers and hide them, so that adding the pack back restores
  them.

### Keys

- One key binding per slot, by default V, H, J and Y. The main mod uses these four only while driving, and vanilla does
  not use them by default. Powers do not work while driving, so the driving keys keep their meaning.
- Key bindings are registered when the game starts, so register all 8 and leave the last 4 unbound.
- **Tap** powers act once. **Hold** powers run while the key is held and energy lasts.

### Abilities screen

- A small button in the survival inventory (E) opens it. An unbound key binding can open it too.
- It lists the learned powers with icon, side, level, description and upgrade cost, shows the slots to assign, swap
  and clear, and shows the light and dark points.
- Do not add real slots to the inventory: that risks clashes with other mods and needs changes to the vanilla menu.

### HUD

- Nothing is drawn until a slot is filled. Then only the filled slots are shown, each with icon, key, level and
  cooldown, plus one shared energy bar.
- Place it at the left edge. The jetpack bar already sits below the crosshair. Check it against the existing HUD
  elements and follow the HUD options of the mod.

### Energy and cooldown

- One energy pool for all powers, 100 points, refilling over about 20 seconds after a short pause.
- Each power also has a short cooldown, so that tap powers cannot be spammed.

### Levels and points

- Every power has levels 1 to 5.
- Using powers on valid targets earns light or dark points, which the player spends in the Abilities screen.
- Dark powers earn and cost dark points, light powers earn and cost light points.
- Neutral powers can be paid with either. They earn light points against hostile targets and dark points against
  peaceful ones.
- What one target can give is capped by its maximum health, so that farming one target is useless. Healing counts only
  health that was really missing.
- Upgrade costs, first values: 50, 150, 400 and 1000 points for levels 2 to 5.
- The two sides are generic in the code (a pack names its own point types), so that another pack can use the system.

### First powers

| Level | Force Lightning (dark, hold) | Force Push (neutral, tap) |
| --- | --- | --- |
| 1 | Thin arc from one hand, one target, 8 blocks | Shoves one target |
| 2 | Both hands, 12 blocks | Narrow cone |
| 3 | Jumps to 2 more targets | Wide cone, turns grenades back |
| 4 | Wide cone, 5 targets, knockback | Turns projectiles back |
| 5 | Hold 3 seconds: sky storm over about 48 blocks | Shockwave in all directions |

The level 5 storm:

- Below 3 seconds of holding it behaves like level 4. After that, a column of lightning rises from the caster's hands,
  spreads in the sky and strikes many targets.
- It also disables vehicles and aircraft for a few seconds.
- It uses all energy and breaks no blocks. A server option turns it off.

**Force Heal** (light) is the first light power. Its hold effect heals the caster, and higher levels also heal allies
nearby. Later candidates: Leap, Pull, Choke, Shield, Speed.

A blocking lightsaber should stop lightning, with a splash of small arcs on the blade.

### Rules

- The server decides every hit, cost, cooldown and level. The client only sends key presses.
- Friendly fire rules, spawn protection and the limits for flag carriers apply.
- In team rounds the player class grants powers at starting levels, for example `AddAbility forceLightning 2`. The
  player's own abilities are set aside for the round and come back afterwards, so veterans gain no advantage.
- During the round, a power levels up by itself when it has earned enough, so that nobody has to open a screen in a
  fight. This needs its own, lower costs, because rounds are short. Dying puts all powers back to the class levels.
  Nothing earned in a round carries over to the player's own abilities.
- For testing before survival acquisition exists: the items are in a creative tab, and an operator command gives
  powers, levels and points.

### Example definition

A sketch, to be settled while writing the parser. Per-level values are lists, and the last value applies to all higher
levels.

```
Name Force Lightning
ShortName forceLightning
Icon ForceLightning
Behaviour Lightning
Side dark
MaxLevel 5
Range 8 12 14 16 48
Damage 3 4 5 6 10
Targets 1 1 3 5 24
EnergyPerSecond 15 18 20 22 0
Cooldown 1
Colour 120 150 255
```

`Behaviour` selects an effect programmed in the main mod. Packs supply names, icons, sounds, colours and numbers.

## Implementation notes

Verified in the code on 2026-12-27, at commit `58494dcd2`.

### Content type

- `common/types/EnumType.java` is a fixed list with one entry per content type, so a pack cannot add its own type.
  Add `ABILITY` with folder `abilities`, a new `AbilityType` and a new `AbilityItem`. An earlier proposal avoided a new
  type, but one item per power now justifies it.
- Its load order must be below 12, the order of `PLAYER_CLASS`, because classes will refer to abilities. Bots have 16.
- `FlansMod` (one per version), `FlansModCreativeTabs` and `config/CategoryManager` loop over or list the types. Check
  each of them, and every other place that lists types.
- `GloveType` with `GloveItem`, and `ToolType` with `ToolItem`, are small examples of a type with an item.

### Saving

- `common/PlayerData.java` is only a map in memory and is lost when the server stops. Do not store learned powers there.
- Use `platform/world/FlanSavedData` with `SavedDataPlatform.computeIfAbsent`, keyed by player UUID. `EraSavedData` and
  `TeamsSavedData` are examples. This works the same on both versions, unlike Forge capabilities and NeoForge
  attachments.
- Round abilities stay in memory next to the round state, separate from the saved ones. They must also disappear when
  the player leaves, dies out of the round or the server stops during a round.
- Send the state to the client on login, respawn, dimension change and every change. The handlers `onPlayerLogin`,
  `onPlayerRespawn` and `onPlayerChangedDimension` are in each version's `CommonEventHandler`.

### Closest existing feature: jetpacks

They already solve key input, server state, sync, HUD and use by NPCs:

- `common/types/JetpackType`, `common/entity/JetpackState` and `JetpackSupport`
- `network/server/PacketJetpackRequest`, `network/client/PacketJetpackState` and `PacketMobJetpack`, registered in
  `network/PacketHandler`
- `client/jetpack/JetpackHud` and `JetpackClient`; HUD layers are registered in `client/render/hud/ClientHudOverlays`
- `api/equipment/FlansJetpacks`, used by the NPC module

### Input and screen

- `client/input/KeyInputHandler.java` holds the key bindings. Lines 111 to 139 have the driving uses of V, H, J and Y.
  Add translation keys for the new bindings in every locale.
- `onScreenInit` in each version's `ClientEventHandler` already adds buttons to vanilla screens. Add the Abilities
  button for the inventory screen there.

### Rules and combat

- `common/entity/FriendlyFireRules` (`spares`, `sparesDamage`), `common/teams/TeamsSpawnProtection.spares`,
  `TeamsManager.isFlagFlightRestricted`.
- `TeamsManager` clears the inventory when it applies a class (near line 2306), and `common/types/PlayerClass.java`
  reads the class keys. The new `AddAbility` key belongs there, and later in `BotType`.
- `Bullet.applyDeflection` with `PacketBulletDeflect`, and `common/guns/MeleeBlocking` (one per version), already turn
  projectiles back from a blocking lightsaber. Reuse them for Push and for blocking lightning.
- **No existing way to disable a vehicle was found.** The storm needs a new timed "engine disabled" state in the
  driveables, synced to clients. Plan it as its own step, and look at how fuel and engine damage stop a vehicle.

### Star Wars pack

- `src/wolffstarwarspack` is its **own published git repository**. Commit there separately. Ask the user before pushing
  it. On 2026-12-27 it had one unpushed commit and uncommitted model changes of the user: leave those alone.
- Definitions are in `resources/flans_content/wolffstarwars/definitions/`. The new files go into `abilities/`.
- Jedi and Sith already exist as teams (`JediOrder`, `SithOrder`, `SithEmpire`) and classes (`JediKnight*`,
  `JediMasterPurple`, `SithLord`, `SithMarauder`, `DarthVader` and others).
- `armorFiles/JediCoat.txt` already gives Resistance IV and Regeneration I, which will be too strong together with
  powers. Review it in phase 3.
- The pack's version is 4.0. Packs use two-figure versions. The pack then needs the main mod version that knows
  abilities, so raise that requirement in both `mods.toml` files.

## Effects

The effects will be our own code, inspired by techniques found in six mods. They were read as decompiled code and never
seen running, so judge the look in our own game.

### What other mods do

| Mod | Technique | Use for us |
| --- | --- | --- |
| Original Trilogy 0.12.13 | A render layer attaches arcs to both hand bones. 12 segments per arc, each drawn as two square tubes: a coloured glow (half-width 0.085, alpha 0.22) and a core mixed half with white (0.03, alpha 0.9). Without a target, a free branch with up to one fork. On a blocking lightsaber, 3 small arcs spray from the blade. | Best base |
| StarWCraft 2.0.0 | 10 segments, sideways jitter that is zero at both ends and largest in the middle (sine curve), 9 % of the length. Three widths over each other. 1 in 4 segments grows a short branch. Push draws 6 widening rings of particles along the view. | Shape, branching, Push |
| Advanced Lightsabers 1.2.2 | Computes the bolt of the last and the current tick from their seeds and blends between them, so bolts writhe instead of flickering. Adds bolts per level. | Smooth motion, level scaling |
| SWGC 1.0.3.1 | Arcs for the first-person hands too. A looping sound follows the caster and fades out over 10 ticks. | First person, sound |
| Legends 8.6.2 | A storm effect: bolts from the caster to random points 10 blocks above, plus one to the target. Another ability strikes everything in a radius. | Starting point for level 5 |
| Parzi 1.3.7 | Repeated midpoint splitting with plain lines in three widths. | Outdated |

Other useful details: Original Trilogy's Force shield is a curved disc in front of the player that is almost clear in
the middle and brighter towards the edge. Its shockwave grows by 0.75 blocks per tick and hits each target once when the
ring reaches it.

### Our recipe

1. **One bolt**: a jagged line from hand to target with the sine-shaped jitter, blended between ticks. Draw it as
   camera-facing strips with a soft falloff instead of square tubes. `client/render/effects/BladeEffectRenderer` already
   does this for lightsaber glow with `CustomRenderType.entityEmissiveAdditiveNoDepthWrite` and `WhiteTexture`, which
   also skips the shadow pass of shaders. Take the strip and falloff code out into a shared helper.
2. **Branches**: 1 to 3 thinner forks that end in the air, more with the level.
3. **Attachment**: start at the hand bones in third person (`addLayer` in each version's `ModClientEventHandler`) and at
   a matching point in first person.
4. **Impact**: sparks from `client/particle`, small arcs crawling over the target, a scorch flash.
5. **Light and shake**: `client/DynamicLightUpdates` at the hands and the impact, `client/render/effects/GunScreenShake`
   for the caster. None of the lightning code read in the other mods uses either.
6. **Sound**: start, loop and end. `client/sound/EntitySoundInstance` can follow the caster.
7. **Level 5**: a charge phase with arcs gathering around the caster and rising wind, then a thick column of many
   bolts into the sky, a branching web at height, and strikes down to each target. Add a sky flash and strong shake for
   players nearby.

Technical rules:

- Do **not** create an entity per bolt, as StarWCraft does. The server sends a small "casting" message with caster,
  power, level and target ids when something changes, and each client draws the bolts from a shared seed.
- Limit the number of segments per frame, draw less at a distance, and add a client option that reduces flashing for
  photosensitive players.
- Rendering code must work on both versions and with shader mods.

### Rights

- **Do not copy** code, sounds or textures from these mods. Original Trilogy is marked all rights reserved, and no
  licence was found in the metadata of the three 1.7.10 mods (Advanced Lightsabers, Parzi, Legends). StarWCraft names MIT
  and SWGC names CC0-1.0, but SWGC also ships its own `LICENSE_swgc` that was not reviewed.
- Icons and sounds must be our own or have a licence that allows them. **Where they come from is still unsolved.**

### Reference sources

- The JARs are in the folder `../Minecraft-Star-Wars-Project` next to this repository, on the user's PC only.
- Decompiled classes are in the gitignored `decompiled/` folder on the same PC: `original-trilogy-0.12.13`,
  `original-trilogy-0.12.13-render`, `starwcraft-2.0.0`, `advanced-lightsabers-1.2.2`, `swgc-1.0.3.1`, `legends-8.6.2`,
  `parzi-1.3.7`. `decompiled/INVENTORY.txt` names the JAR of each class.
- To decompile more, follow `.agents/skills/mod-class-decompilation/SKILL.md`.

Best files to read first: `ForceLightningDrawer` (Original Trilogy), `ForceLightningRenderer` and `ForceFx` (StarWCraft),
`RenderForceLightning` (Advanced Lightsabers), `UNLIMITEDPOWERRenderer` (SWGC), `RenderForceStorm` (Legends).

## Work plan

Each phase ends in a working state on both Minecraft versions and gets its own commits.

### Phase 1: abilities and Force Push

1. `AbilityType`, `AbilityItem`, the `EnumType` entry, creative tab, parser tests.
2. Player ability state with saving, unknown-power handling and sync, with tests for saving and loading.
3. Slot keys, request packet, energy and cooldown, checked on the server.
4. HUD.
5. Abilities screen with assign, swap and clear.
6. Operator command for powers, levels and points.
7. Force Push at all 5 levels with its effects, and its item in the Star Wars pack.

Done when: a player can learn Push from the item, move it between slots, use it at every level set by command, and still
has it after death and a server restart. Without abilities, the HUD shows nothing.

### Phase 2: points, Lightning and Heal

1. Earning and spending points, with the cap per target, and the upgrade part of the screen.
2. The bolt renderer and Force Lightning levels 1 to 4.
3. Timed engine disabling for vehicles and aircraft.
4. The level 5 storm with its server option.
5. Force Heal.

Done when: all three powers can be raised to level 5 with earned points, and the storm runs smoothly with many targets.

### Phase 3: teams and bots

1. `AddAbility` for player classes, setting aside and restoring the player's own abilities, levelling up within a round
   and the reset on death.
2. Powers for the Jedi and Sith classes, and a balance review including `JediCoat`.
3. Use by bots and NPCs, through a public API like `FlansJetpacks`. An API change needs a version bump, see
   `docs/changelogs.md`.
4. More powers: Leap and Pull first.

### Phase 4: survival

How players find or make the items. Needs its own design talk with the user.

## Working rules

`AGENTS.md` in the repository root is binding. The points that matter most here:

- Shared code goes into `src/` and uses Java 17 features only. Loader classes only in `platform/` or `mixin/`.
- A phase is finished when it compiles and passes its unit tests on both versions.
- Run Gradle only through `scripts/validate.ps1` or `scripts/run-validation.ps1`.
- Start a game, server or bot only when the user asks for it. The look of the effects can only be judged in game, so
  ask for a test run at the end of phase 1 and during phase 2.
- Other sessions may work in the same checkout. Stage explicit paths and leave foreign changes alone.
- Commit messages carry no AI attribution of any kind.
- New options and keys need translations in every locale. Changelogs follow `docs/changelogs.md`. The wiki gets a page
  for abilities and the new definition keys once phase 1 works.

## First steps for whoever continues

1. Get the user's answers to the remaining [open decisions](#open-decisions) and note them here.
2. Read `AGENTS.md`, then the jetpack classes listed above.
3. Check that the implementation notes still match the code, then start with phase 1, step 1.
