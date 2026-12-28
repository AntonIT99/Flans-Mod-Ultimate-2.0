# Force powers: specification and work plan

Handover document, written on 2026-12-27. It holds everything needed to continue without the earlier conversation.

**Status: phases 1 to 7 are implemented on both Minecraft versions and were tested in game** (2026-12-28). Phase 8 is only planned. The wiki pages `Abilities.md`,
`ConfigReference.md` (`AbilityType`, `AbilityBookType`), `Commands.md` and `API.md` describe what exists; where they
differ from the starting values below, they are right.

All numbers are approved starting values. Adjust them for balance after testing in game, and note the change here. Ask
the user before changing how something works.

Update this file when a decision is made or a phase is finished. Delete it once the feature is complete and the wiki
describes it.

## What the user wants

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
- There are 8 slots by default, and the number is configurable. The normal HUD does not show empty slots.
- Points are **spent** on chosen powers. Levels of a side do not rise together.
- **Alignment changes the cost** of powers. It is calculated from the powers a player has, not from past actions. All
  levels stay open to everyone.
- Players can voluntarily unlearn power levels to change their alignment, so a side is a commitment. Grey Jedi are
  possible but harder to play, because keeping the balance is difficult. Unlearning gives no points back.
- Energy, cooldowns and the lock between powers work as described in [Energy and cooldown](#energy-and-cooldown).
- Players can choose the level at which a power is used, up to the level they have, to save energy with a weaker version.
  A key binding changes that level quickly.
- In team rounds, powers start at levels fixed by the class. Players can still level up during the round for as long as
  they survive, as a reward for surviving. Dying in the round resets the levels.
- Dying outside a team round keeps the levels. A config option, off by default, resets them there too.
- Getting the items in survival was left for phase 4, see [below](#phase-4-survival).
- The special effects should be as good as possible, so the techniques of other Star Wars mods were studied (see
  [Effects](#effects)).

## Decided while building

- **Push damage only on impact**: a push or pull hurts nobody by itself, only what is thrown against something.
- **Icons and sounds are our own**, drawn and synthesized by script. Sounds of other mods, the films and Star Wars games
  were only measured (loudness, frequency range, rhythm), never copied.
- **Each level sounds different.** Definitions name one sound per level, from a thin crackle at Lightning level 1 to a
  deep roar at level 5. A new power should do the same.
- **Round levels** cost 15, 30, 50 and 80 points by default (`RoundUpgradeCosts`). Death clears them and the points.
- **Classes**: the more powerful the character, the higher the starting levels, never above 3 for normal classes.
  `JediCoat` and `SithCoat` went from Resistance IV with Regeneration I to Resistance II without regeneration.
- **NPCs and bots** get their powers from their player class or through `FlansAbilities`. They pay energy and wait for
  cooldowns like players. With Lightning at level 5 they use the storm against a group, or when they are in trouble.

- **Sounds should remind players of Star Wars** and not sound invented. For the six powers of phase 5 the matching sounds of
  The Old Republic and other mods were measured first, and our own were built after them.
- **A thrown blade never leaves the hand's slot.** It is hidden and cannot be used until it is back, so it cannot get lost.
- **Stopped projectiles** skip their ticks on both sides. The server announces the stop and the release by packet.

## Specification

### Learning and slots

- A power is an item, defined by a text file in a pack's new `abilities` folder.
- Right-clicking learns the power at level 1 and uses up the item, except in Creative. If the power is already known,
  nothing happens and the item stays.
- A learned power goes into the first free slot. With all slots full it is still learned, and a message says so.
- Emptying a slot does not unlearn the power, and its level stays.
- Learned powers, slots, levels and points are saved with the world and survive death. With the config option for losing
  levels on death, levels go back to 1 and unspent points are lost, but powers stay learned.
- The number of slots is a server setting, 8 by default, which is also the maximum. Lowering it only hides the extra
  slots.
- If a pack is removed, keep the saved data of its unknown powers and hide them, so that adding the pack back restores
  them.

### Keys

- One key binding per slot. Slots 1 to 4 use V, H, J and Y by default. The main mod uses these four only while driving,
  and vanilla does not use them by default. Powers do not work while driving, so the driving keys keep their meaning.
- Slots 5 to 8 have no default key, because too few free keys are left. A filled slot without a key says so in the
  Abilities screen and the HUD.
- Key bindings are registered when the game starts, so always register all 8.
- Left Alt is the default key for changing the level of a power, see [Choosing the level](#choosing-the-level). Vanilla
  does not use it, and the main mod uses it only for the afterburner of planes.
- **Tap** powers act once. **Hold** powers run while the key is held and energy lasts.

### Abilities screen

- A small button in the survival inventory (E) opens it. An unbound key binding can open it too.
- It lists the learned powers with icon, side, level, description and upgrade cost, shows the slots to assign, swap
  and clear, and shows the light and dark points.
- It shows the alignment as a bar between dark and light, and the real energy cost of each power. Before an upgrade or
  unlearning it shows how the costs of the other powers will change.
- Do not add real slots to the inventory: that risks clashes with other mods and needs changes to the vanilla menu.

### HUD

- Nothing is drawn until a slot is filled. Then only the filled slots are shown, each with icon, key, level and
  cooldown, plus one shared energy bar. The level is shown as chosen and highest level, for example 3/5.
- While the level key is held, the HUD also shows the energy cost of each power at its chosen level.
- Place it at the left edge. The jetpack bar already sits below the crosshair. Check it against the existing HUD
  elements and follow the HUD options of the mod.

### Energy and cooldown

Three limits work together: energy limits how much a player can do in total, cooldowns limit repeating one power, and a
short lock stops firing all 8 slots at once.

- One energy pool of 100 for all powers. Everyone has the same pool. It does not grow with levels.
- It refills by 5 per second, starting 2 seconds after the last use. From empty to full takes 22 seconds.
- After any power, no other can start for 0.5 seconds.
- A hold power stops when the energy runs out. After that, no hold power can start until there are 20 energy again.
- Higher levels cost more. An upgrade is still never a disadvantage, because the lower levels stay available. Lower levels
  do more damage per energy to a single target, higher levels bring range, more targets and more damage at once.
- Leaving and joining again does not refill energy or clear cooldowns. Respawning gives full energy.
- Creative mode costs no energy.
- Server options scale energy cost, refill speed and cooldowns.

| Power | Level 1 | 2 | 3 | 4 | 5 | Cooldown |
| --- | --- | --- | --- | --- | --- | --- |
| Push, per use | 8 | 11 | 14 | 17 | 20 | 2 s |
| Lightning, per second | 6 | 8 | 11 | 15 | storm | 1 s after release |
| Lightning storm | | | | | 45 while charging for 3 s, then 20 | 60 s |
| Heal, per second | 8 | 11 | 14 | 17 | 20 | 5 s, taking damage interrupts it |

From full energy, Lightning lasts about 16 seconds at level 1 and 6.5 seconds at level 4. Push works 12 times in a row at
level 1 and 5 times at level 5.

While the storm is on cooldown, or when the energy at the start is too low for charge and release together, holding the
key gives the level 4 stream. The HUD marks when the storm is ready.

### Choosing the level

- Every learned power has a chosen level between 1 and its own level. It sets strength, effects and cost.
- Hold the level key (Left Alt) and press the key of a slot: that power goes down one level, and from 1 back to its
  highest. The slot's power is not used while the level key is held.
- Hold the level key and scroll: the level of the last used or changed power goes up or down. The hotbar does not move
  meanwhile.
- The Abilities screen can set the level too.
- The chosen level is saved. If a power was at its highest level, it follows an upgrade. Unlearning lowers it if needed.
- A change while a hold power is running takes effect at its next use.
- With Lightning set to level 4, holding the key never triggers the storm.
- Alignment uses the learned levels, not the chosen ones. Otherwise a player could avoid it by choosing low levels.
- The client asks for the change, and the server limits it to the learned level.

### Alignment

- Alignment compares the light and dark levels of **all learned** powers, not only those in slots. Otherwise a player
  could avoid it by emptying a slot. Neutral powers do not count.
- Every light or dark power costs `base cost x (1 + share of the opposite side)`. The share is the levels of the other
  side divided by the light and dark levels together. Neutral powers always have their base cost.

| Player | Light / dark levels | Light powers cost | Dark powers cost |
| --- | --- | --- | --- |
| Pure Sith | 0 / 10 | none learned | x1.0 |
| Sith who learned a little healing | 2 / 8 | x1.8 | x1.2 |
| Grey Jedi | 5 / 5 | x1.5 | x1.5 |
| Jedi who tries lightning | 9 / 1 | x1.1 | x1.9 |

- A Lightning storm has a base cost of 65. It costs a balanced grey Jedi 97.5, nearly the whole pool, and is out of
  reach for a player whose levels are more than about 54 % light. This follows from the formula and needs no extra rule.
- **Unlearning** lowers a power by one level at a time in the Abilities screen, after a confirmation. The points are not
  returned. Unlearning level 1 forgets the power, and learning it again needs a new item.
- In team rounds the same formula applies to the powers the class granted.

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

- Below 3 seconds of holding it behaves like level 4, and those 3 seconds are the charge. After that, a column of
  lightning rises from the caster's hands, spreads in the sky and strikes many targets.
- It also disables vehicles and aircraft for a few seconds.
- It has a high cost and a long cooldown, see [Energy and cooldown](#energy-and-cooldown).
- It breaks no blocks. A server option turns it off.

**Force Heal** (light) is the first light power. Its hold effect heals the caster, and higher levels also heal allies
nearby. Later candidates: Leap, Pull, Choke, Shield, Speed.

A blocking lightsaber should stop lightning, with a splash of small arcs on the blade.

### More powers

Chosen by the user on 2026-12-27 after a look at the lore, other mods and The Old Republic. Two batches: Choke, Light and
Barrier first, then Stasis, Saber Throw and Drain. The user then chose six more, from Speed on, and another six, from
Telekinesis on. The user left the numbers to us.

| Power | Side | Use | Level 1 | Level 5 |
| --- | --- | --- | --- | --- |
| Force Choke | dark | hold | Lifts one target by the throat | Lifts five, crushes them and hurls them where the caster looks |
| Force Light | light | tap | Breaks off dark powers right in front | A pillar of light and a wave that reaches everyone around |
| Force Barrier | neutral | hold | A small shield in front that takes 4 hits | A dome over allies that takes 36 hits and bursts outwards |
| Force Stasis | neutral | tap | Slows one target | Everything around stands still, projectiles too, which then fly back |
| Saber Throw | neutral | tap | Straight out and back | Circles through many targets |
| Force Drain | dark | hold | Takes health from one target | A death field all around |
| Force Speed | neutral | tap | A short sprint | A blur with afterimages |
| Forcequake | light | hold | A tremor that trips a few | Cracks, flying rocks and shocks that throw a crowd |
| Battle Meditation | light | tap | Strengthens the caster | Strengthens the whole team and weakens all enemies near |
| Mind Trick | light | tap | One creature forgets the caster | A group fights for the caster |
| Force Scream | dark | tap | A short cone | Goes out all around, breaks off held powers and takes energy |
| Force Rage | dark | tap | Hits harder, weak afterwards | Also faster, tougher and impossible to throw or hold |
| Telekinesis | neutral | hold | Carries one light creature or item | Tears vehicles off the ground and hurls them |
| Tutaminis | light | hold | Catches three bolts by hand | Drinks in a barrage and lightning, and gives it back as a blast |
| Force Destruction | dark | tap | A small dark orb | A black sun that pulls everyone in and bursts |
| Force Projection | light | tap | One image that stands still | Five images that walk along and fight |
| Force Fear | dark | tap | One enemy flees | A crowd panics under a giant shadow |
| Force Cloak | neutral | hold | Hidden while standing still | Hidden while running, nearly without a shimmer |

- **Held victims** (Choke, Stasis) can look around, but not walk, shoot, strike or use anything. The only power left to
  them is Force Light. Nobody is held for longer than `HoldTime` or `Duration`, and whoever was let go cannot be held
  again for 5 seconds. Players in creative mode, pilots and spawn-protected players cannot be held.
- **Choke** ends when the caster is hurt, so that friends of the victim can help.
- **Light** breaks off the dark powers of everyone it reaches. It then takes energy from them, hurts them and closes their
  dark powers for a while, all in proportion to how dark their levels are. It also burns the undead and takes harmful
  effects from the caster and allies.
- **Barrier** stops what comes in from outside: shots, grenades, arrows, blasts and lightning. Shots from inside go out,
  and anybody can walk through. A shot counts as one hit, a shell or blast as more.
- **Gains and burdens** (Speed, Meditation, Rage) do not add up. Only the best gain and the worst burden count, for speed,
  damage and protection separately. Light breaks off a rage.
- **Mind Trick** ends when the caster hurts whoever was tricked. It never takes control of a player, whose sight only blurs.
- **Fear** never takes control of a player either: their view darkens for 7 seconds at most, and their blows are weaker.
  Nothing frightens somebody whom a rage makes unstoppable.
- **Projection** makes mobs that are after the caster go for an image, with a chance that grows the nearer it is to them.
- **Cloak** ends with any attack. The first blow within 1.5 seconds is stronger, also one that a bullet carries. Flag
  carriers cannot hide in a round. Friends and the caster see a clear shimmer.
- **Telekinesis** lifts vehicles by their mass (`VehicleMass`), whoever sits in them.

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
EnergyPerSecond 6 8 11 15 15
Cooldown 1
StormEnergy 20
StormCooldown 60
Colour 120 150 255
```

`Behaviour` selects an effect programmed in the main mod. Packs supply names, icons, sounds, colours and numbers.

## Implementation notes

Written before the work began, at commit `58494dcd2`. They explain why things are built the way they are; the code
is in `common/abilities`, `client/abilities` and, for NPCs, `npcs/sim/NpcAbilities`.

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
- Slot keys must still react while Left Alt is held. Bindings with the in-game context do; the comment in
  `EnumKeyConflictContext.conflictsWith` explains the trap with other contexts. Scrolling needs the loader's mouse wheel
  event in each version, cancelled while the level key is held.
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
- Icons and sounds must be our own or have a licence that allows them. So far all are our own.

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

### Phases 1 to 3: done

1. Abilities, saving, keys, HUD, screen, command and Force Push.
2. Points, alignment, Force Lightning with the storm, disabled engines and Force Heal.
3. Class powers and round levels, use by bots and NPCs with a public API, Force Leap and Force Pull.

### Phase 4: survival

Players find holocrons in chests, decided with the user on 2026-12-27.

- A holocron is an ability book (`AbilityBookType`, folder `abilityBooks`), a generic item type that any pack can use. It
  offers a choice of the powers of its side and the neutral ones, and learning one uses it up.
- It lies in the chests that already hold the content of Flan's packs, with a chance of its own per chest instead of a
  share of the common loot, which would be far too small. 5 % for each of the two is a first guess.
- Somebody who knows everything it teaches gets 50 points for its side instead.
- Not wanted: ruins or other new buildings, quests, a random "Force-sensitive" status, crystal ores, a crafting recipe.

### Phase 5: six more powers: done

1. Choke, Light, Barrier.
2. Stasis, Saber Throw, Drain.

### Phase 6: another six powers: done

Forcequake, Force Scream, Force Speed, Battle Meditation, Force Rage and Mind Trick.

### Phase 7: six more again: done

1. Telekinesis, Tutaminis, Force Destruction.
2. Force Projection, Force Fear, Force Cloak.

See [More powers](#more-powers). Force Stun and Repulse were left out, because Stasis and Push already do the same.

### Phase 8: four more powers: planned, not built

The user asked for a plan of these four on 2026-12-28. Nothing of it exists in code yet, and all numbers are first guesses.
Phase Walk and Rescue come from The Old Republic, Plant Surge and Force Sense from the lore and older mods.

| Power | Side | Use | Level 1 | Level 5 |
| --- | --- | --- | --- | --- |
| Phase Walk | neutral | tap twice | Marks a place and returns to it from close by | A rift over 60 blocks that throws enemies back on arrival |
| Rescue | light | tap | Pulls one ally out of danger | Pulls in the whole team, frees and shields it |
| Force Sense | neutral | tap | Shows living things near through walls | Shows a wide area to the whole team and warns of attacks |
| Plant Surge | light | tap | Roots slow one enemy | A forest breaks out of the ground, holds a crowd and heals allies |

Starting numbers, level 1 to 5. They all have five levels and the usual upgrade costs.

| Power | Energy | Cooldown (s) | Range (blocks) | Targets | Duration (s) |
| --- | --- | --- | --- | --- | --- |
| Phase Walk | 12 14 16 19 24 | 20 20 22 25 30 | 16 24 32 45 60 | caster | mark: 20 30 45 60 90 |
| Rescue | 10 13 16 20 28 | 12 14 16 20 30 | 12 16 20 25 30 | 1 1 2 3 8 | shield: 0 0 2 3 4 |
| Force Sense | 8 10 12 15 20 | 15 16 18 22 26 | 16 24 32 40 48 | all in range | 6 8 10 12 15 |
| Plant Surge | 12 15 19 24 32 | 12 13 14 17 22 | 8 10 12 10 14 | 1 2 5 10 20 | 3 3 3.5 4 5 |

#### Phase Walk

- The first press leaves a mark where the caster stands, the second one returns to it at once. Energy is paid and the
  cooldown starts on the return, as in The Old Republic. Its reach of 60 metres is our level 5.
- Level 2 and 3 reach farther. From level 4 the caster takes 30 % less damage for 3 seconds after the return. At level 5
  the arrival throws back every enemy within 5 blocks.
- Pressing while sneaking moves the mark. If the mark is too far away, a message says so and nothing is used up.
- The mark is gone after its time, on death, at the end of the round and on leaving the dimension.
- The server checks the place on return and takes the nearest free spot within 2 blocks, otherwise the return fails for
  free. It never loads chunks for it.
- Not possible while held, in a vehicle or while carrying a flag. Roots of Plant Surge do not stop it.
- Everybody can see the mark, faintly, so that enemies can wait there. The slot shows the time left.
- **Look:** the mark is a slowly turning ring of light with a pale figure of the caster in it. On the return the body
  dissolves into streaks that shoot to the mark, where they form the figure again. At level 5 both ends tear open into a
  rift with bent light, and a ring wave runs over the ground.

#### Rescue

- Pulls the ally nearest to the line of sight to the caster in a flat arc and lets them land in front of them unhurt,
  however deep the fall. Without an ally in sight nothing happens and nothing is used up.
- From level 2 it puts out fire. From level 3 a shield takes 30 % of the damage, up to 50 % at level 5. From level 4 it frees
  from Choke, Stasis, Telekinesis and roots, even during the 5 seconds in which nobody can be held again.
- At level 5 it reaches every ally in sight all around. Mobs that were after somebody rescued lose track of them.
- **An ally who sneaks stays where they are.** Outside of rounds every player without a fight counts as an ally, so this
  keeps strangers from dragging somebody around.
- Flag carriers, drivers and passengers are not pulled.
- It earns points only with an enemy near, so that two friends cannot farm it.
- **Look:** a ribbon of light winds around the ally, lifts them and draws a trail along the arc. At level 5 a column of
  light stands over the caster, a ribbon flies to every ally, and each landing sends a ring over the ground.

#### Force Sense

- Shows living things as figures of light through walls: red for enemies, blue for allies, white for the rest.
- From level 2 the caster also sees in the dark. From level 3 it shows whoever is hidden by Force Cloak or invisible and
  makes images of Force Projection look hollow. While it runs, Mind Trick and Fear do not darken the view.
- From level 4 it warns: a sign at the edge of the view points to incoming grenades and missiles and to whoever aims at
  the caster. At level 5 allies within 16 blocks see everything too.
- **Fair in rounds:** players of the other team show only as a pulse every 2 seconds (1 second at level 5), at the place
  where they were at that moment. The server decides who is shown and sends only that.
- **Look:** the world grows darker and loses colour, a wave runs out from the caster and lights up each figure as it
  passes. Figures beat like a heart. At level 5 the waves repeat, threads of light join the allies, and the paths of
  incoming grenades glow.

#### Plant Surge

- Roots break out of the ground. At level 1 and 2 they slow by 50 and 70 %, from level 3 they hold the feet. Whoever is
  rooted can still turn, shoot, strike and use powers, unlike a held victim. In the lore, too, victims cut themselves free.
- Level 3 reaches a cone of 60 degrees, level 4 everything around, with thorns that hurt a little every second. At level 5
  allies among the plants get back one health per second.
- Each strike with a blade while rooted takes a second off. Fire burns the roots at once. Force Leap does not get away,
  but Phase Walk and Rescue do. Afterwards nobody can be rooted or held again for 5 seconds.
- On earth, grass, sand and wood it lasts a quarter longer. Whoever is more than 2 blocks above the ground is missed.
  Vehicles, bosses and whoever a rage makes unstoppable are not caught.
- The plants are only an effect and leave no blocks behind.
- **Look:** cracks run to each target, then roots wind up the legs. At high levels thick vines rise 6 blocks high, bend
  over the crowd, open glowing flowers and fill the air with spores, then wither to dust.

#### Sounds

One own sound per level, made after measured references as the project rule says. To measure first:

| Power | References |
| --- | --- |
| Phase Walk | Phase Walk in The Old Republic, the measured `blink` and `ghostcast`, `force_travel` in Legends |
| Rescue | Rescue in The Old Republic, the measured `gust` and `tkcharge`, `force_pull` in Legends |
| Force Sense | `deadly_sight` in Legends, the measured `aura` and `meditation`; a start, a quiet loop with heartbeat and an end |
| Plant Surge | The measured `raiserock` and `tkrumble` for the ground, `force_net` in Legends; creaking wood is our own |

#### Bots, NPCs and classes

- NPCs mark a place when a fight starts and return when badly wounded, rescue a wounded ally, root those who crowd them,
  and use Force Sense when they have lost their target.
- Suggested classes: Phase Walk for Sith Assassin (3), Sith Apprentice (1) and Jedi Temple Guard (2), Rescue for Jedi
  Master (3) and the blue Knight (1), Force Sense for Jedi Wayfarer (3), Sith Assassin (2) and Darth Vader (3), Plant
  Surge for Jedi Wayfarer (3) and the green Knight (1).
- Only 8 powers fit into the slots. The Jedi Master (11), the Wayfarer (10) and Darth Vader (9) have more already, so
  their further powers have to be put into a slot by hand, or replace others in the class.
- Holocrons offer the new powers by themselves, since they go by side.

#### Building

1. **Phase Walk and Rescue.** Both move somebody. Rescue uses the throw of `AbilityPull` and the safe landing of
   `AbilityLeap`, both looks use `Afterimage`. New: the mark, which the server keeps and sends to the clients.
2. **Plant Surge and Force Sense.** Plant Surge uses the cracks of Forcequake and needs a rooted state of its own beside
   `AbilityVictims`, known to the client so that walking does not stutter. Force Sense needs a new render type for
   figures that shines through walls, checked with shader mods on both versions.

New definition keys: `MarkTime`, `RootsFromLevel`, `FreesFromLevel`, `SeesHiddenFromLevel`, `WarnsFromLevel`,
`PulseTime`. Everything else exists. The see-through figures and the roots are sensitive to the version and need a look
in both games.

#### To decide by the user

- May Force Sense show enemy players through walls in rounds? Suggested: yes, but only as pulses, as described.
- Is sneaking enough to refuse a Rescue? Suggested: yes.
- Should Plant Surge also make crops and saplings grow, as in the lore? Suggested: not at first, because it changes the
  world and works like free bone meal.

## Working rules

`AGENTS.md` in the repository root is binding. The points that matter most here:

- Shared code goes into `src/` and uses Java 17 features only. Loader classes only in `platform/` or `mixin/`.
- A phase is finished when it compiles and passes its unit tests on both versions.
- Run Gradle only through `scripts/validate.ps1` or `scripts/run-validation.ps1`.
- Start a game, server or bot only when the user asks for it. The look of the effects can only be judged in game, so
  ask for a test run before calling a new effect finished.
- Other sessions may work in the same checkout. Stage explicit paths and leave foreign changes alone.
- Commit messages carry no AI attribution of any kind.
- New options and keys need translations in every locale. Changelogs follow `docs/changelogs.md`. Keep the wiki
  pages named at the top up to date.
