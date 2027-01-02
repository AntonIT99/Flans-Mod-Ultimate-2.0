# On-demand game testing

Use the repository's [Flans Game Testing skill](../.agents/skills/flans-game-testing/SKILL.md)
when the user requests game testing, a reproduction in Minecraft, multiplayer
verification or runtime profiling. Ordinary implementation tasks do not trigger
this workflow or start clients, servers, bots, GameTests or profiler captures.
Required formatting, compilation and unit checks remain governed by `AGENTS.md`.
Documentation maintenance does not authorize a new live run or scheduled testing.

## Choose the evidence

Define what the player or server should observe, how the fixture triggers it,
and what constitutes completion or failure before operating the game. Separate
test-infrastructure readiness from the feature assertion.

| Evidence needed | Preferred route | What it does not prove |
| --- | --- | --- |
| Deterministic logic or parsing | Focused Gradle unit tests | Real entity lifecycle or client presentation |
| Entity lifecycle, server ticks and navigation | Headless GameTests | Client rendering, menus or multiplayer synchronization |
| GUI, rendering, animation, audio, riding and prediction | [Real client with the Test Bridge](test-bridge.md) | Server authority or a second client's observations |
| Dedicated-server multiplayer and packet outcomes | [Mineflayer](mineflayer.md), with real clients for Java client features | Modded-client rendering or custom physics from bot prediction |
| Finished JARs on an installed loader and in a modpack | [Production testing skill](../.agents/skills/flans-production-testing/SKILL.md) | Individual features beyond starting, joining and what is looked at |
| Performance under a repeatable workload | [spark](spark.md) | GPU time from Java stacks, or causal improvement from percentages alone |

Use the smallest combination covering the requested behavior. Successful UI
preflight proves the test controls work; it is not a general gameplay regression
suite. Opening an editor does not prove settings loaded, saved or reached the
server. Sending a packet does not prove its handler accepted or applied it.

## Prepare and reuse a scene

Check the actual checkout, pending changes, Java/loader configuration and target
files before reusing a process. Confirm matching status and PID. A process built
before a Java edit cannot validate that edit; installing an MCP tool does not
inject its mod into a running JVM. Do not launch a second copy just because a
new agent session cannot discover the existing tool connection: the documented
HTTP or stdio fallback may already provide access.

Use an isolated world or server. Arrange the feature's real prerequisites,
including equipment, permissions, ammunition, content packs and editing context.
Keep game mutations server-authoritative. Do not repurpose a user's save or
weaken normal gameplay/network validation to make a test pass. Check nested pack
repositories when identifying the source of a scene's items or models.

For follower tests, summon a Custom NPC with its default data.
Set `StartPosNew` to the test location, disable `ReturnToStart`, and teleport
the NPC there before assigning its role. Check its position and ground contact
before measuring movement. A role assigned to an NPC that returned to its spawn
can trigger a normal long-distance teleport and give a false regression result.

For scenes with Custom NPCs built by commands or a datapack:

- Merge data into an NPC a moment after `/summon`, which fills it with defaults. Clients
  only get the merged data when they load the NPC again: teleport the player away and back.
- `MovingState` 1 wanders and 2 follows `MovingPathNew`; `MovementType` only chooses
  between walking, flying and swimming. A spawner's job needs a `SpawnerId`.
- To photograph a walk, give a path of two `{Array:[I;x,y,z]}` points and `MovingPause:0b`, or the NPC stops while a player is near.
  Take each picture right after moving the spectator along: `execute as @e[tag=a,limit=1] at @s run tp @p ^-2.6 ^0.1 ^0.5 facing entity @s feet`.
- To see an NPC fire a rocket or another explosive round, put the target well beyond its blast radius, such as 35 blocks for a
  1 kg charge. Closer than about 85% of that radius it holds fire and keeps the gun lowered. Refill the ground between shots:
  a target that drops into the crater is out of sight.
- NPCs respawn after `/kill`. Merge `SpawnCycle:4` into all of them before clearing a scene,
  with the player near it: commands miss NPCs in chunks that are not loaded.
- To look at the wreck or body of an NPC, keep `SpawnCycle:0`, set `RespawnTime:900` and `HideBodyWhenKilled:0b`. `@e` and `data get` do not find a
  dead NPC, so judge it from a picture. An NPC with `SpawnCycle:4` is gone once the player has been far away.
- An ammunition fire is lit without a lucky hit with `data merge entity <vehicle> {ammo_fire:"core",ammo_fire_warning:100}`, for an NPC with the same
  values merged into its `WolffsModPartState`. Whether a wreck throws its turret depends on its UUID and load, so summon several with chosen UUIDs.
- `/noppes` is refused inside functions; send it as the player. `/noppes clone add` also
  saves the NPC's scoreboard tags, so select the source by position.
- Fighters must belong to hostile factions, and the player must stay within about 25 blocks.
  `FactionID:2` makes an NPC attack players, outside Peaceful and in survival mode.
  Without a player, as on a dedicated server, force-load the chunks and merge
  `WolffsModWeapons:{STAY_ACTIVE:1b}` and `AttackOtherFactions:1b` instead.
- For a vehicle fight, set `StartPosNew` of driver and gunners to the scene: far from home they stay idle, as the live status in their editor
  shows. A summoned vehicle faces west (-x), a plane east (+x). Its crew gets out without fuel or without an allied NPC at the wheel; to park it, seat a driver with `NoAI:1b`.
- A large ship summoned in the air glides on without a pilot, and flies away with fuel. Summon it without fuel, let it come to rest, force-load where it
  lies and read its `Pos` before every shot. The health of its parts is in `<part>_Health`, its deflector shield in `deflector`.
- Rounds that burst in the same tick push each other off course. Fire salvos at one target with a few blocks or ticks between the rounds.
- Keep a `run_commands` call to about 100 commands; 240 gave no answer.
- Several lanes can run at once in force-loaded chunks, but rounds that fly on into chunks that are not loaded do no damage. Force-load the ground
  behind the targets too, or judge that lane with the player beside it.
- For a melee duel, give two NPCs `WolffsModTuning:{DUTY:7}`, `AttackOtherFactions:1b`, `FactionID` 0 and 2 and a weapon in
  `Weapons` (slot 0 main hand, 2 off hand), then let each damage the other once.
- Check damage rules on a player and on a mob: players have their own damage code, so a hook can work for one only.
- To judge a grip, set `entityAimPose` to `ENFORCED` in the common config, rewritten in place: every armed NPC then keeps its
  gun raised. Give each NPC its own `StartPosNew`, and photograph it from all sides as a spectator.
  Where the config is out of reach, as on the second PC, let it shoot: `/teams faction hostile Friendly Aggressive`, an unarmed
  `FactionID:2` target 16 blocks away, and strong slowness for both, or the target walks into the picture.
- `MoveState:4` makes an NPC crouch. Its model does not know it, so check poses that depend on crouching on an NPC too.
- Worn armor is `Armor:[{Slot:1b,id:"flansmod:<short name>",...}]`, with slot 0 for the helmet and 3 for the boots.
- Look at new armor on a wide-armed and a slim-armed skin, walking and from behind. The skin of a dev player follows its name, so `runClient2`
  shows another one than `runClient`. Sleeves must also cover the outer skin layer, 0.25 pixels around the arm, and slim arms that hang 0.5 lower.
- Bots with a team's real loadouts need no map or round: `/teams faction create A from <team>` for two teams,
  `/teams faction hostile A B`, then `/teams skirmish quick A B <soldiers> <distance>`. A distance of 300 keeps them out of
  each other's fire.
- To see one class only, first run `/teams faction branch A <team> class <class shortname> 100`: classes without a weight then stay out.
- `summon flansmodultimate:bot` needs an existing `PlayerClass:"<class shortname>"`: without one, or with a wrong name, the command
  succeeds but the soldier is gone on the next tick. Count them before a measurement, and check that the frame rate is below the limit.
- The class menu opens only during a round: `/teams on`, `/teams admin start <round index> force`, then `/teams join <team>`.
- A summoned soldier with a 64x32 skin of a pack needs `NpcModelData:{EntityName:"customnpcs:customnpc64x32"}`,
  otherwise its face is blank and its arms cover the sleeves. Empty both hands of the player to hide the NPC outlines.
- A vehicle NPC is `NpcModelData:{EntityName:"wolffsmodnpcs:model/<short name>"}` in lower case;
  Flan items use the `flansmod:` namespace, for example in `Weapons`.

To test another value of an addon's `serverconfig` option, leave the world, edit the
file in the save and reopen the world. An edit made while the world was running
did not take effect for CNPCPlus-Fix, although the file showed it.

For GUI tests, use the [screen tools of the Test Bridge](test-bridge.md#tools-for-agents).
The client respects the saved GUI scale; choose a representative window
size and report actual dimensions. `open_world` keeps the edits of earlier runs
unless it gets `recreate`.

Poll readiness rather than sending clicks during startup or sleeping for an
assumed duration. Preserve logs with the active run directory: the bridged
client uses `run/bridge`, GameTests use
`run/gametest`, and Mineflayer uses `build/mineflayer/server`. For 1.21.1 `run` means
`versions/1.21.1/run`, and `build` is always `versions/<version>/build`. A different
profile's `run/logs/latest.log` can be stale. Use distinct log filenames for
restarts while a previous process holds its file.
- Measure knockback in a world cleared of slimes: they spawn on flat worlds even with `doMobSpawning false`, block strikes
  and shove the player. Compare hits on a player with a live mob's blow (about 1 block), not with `/damage`, which pushes
  about twice as far because it lands before the tick's friction.

### Testing one content pack

If a client test only needs one content pack, start that pack's client, which loads the main mod, the pack and the
modules it requires, but no other pack. For the Star Wars pack with the Test Bridge:

```powershell
powershell -NoProfile -File scripts/run-on.ps1 auto :forge-1.20.1:runClientOnlyWolffstarwarspack -PwithTestBridge
```

- The client has worlds of its own, in `run/single-module/<module>/bridge`, where its logs are too.
  Never open the world of a client with more packs there: it would lose their items, blocks and vehicles.
- Use the normal client when the test involves another pack, the NPC module (`wolffsmodnpcs`) with its soldiers and
  editor. Servers and GameTests always load every pack.
- The Star Wars client has no fuel item, no X-wing and no TIE fighter, since they come from other packs. Test refuelling and
  fighters in the normal client.

### Testing a world from an older version

To test what an update does to existing worlds, create the world with the code of that time, in a free dev worktree:

1. Switch the worktree and its packs to commits of the same date (`git switch --detach <commit>`) and start the client with `run-on.ps1 auto`.
2. Once its output says `Snapshot checked out`, which can take minutes, switch everything back. The running job keeps the old code.
3. Prepare the world, quit, and start the current code. It opens the same world if it runs on the same PC in the same slot (`run<n>` in the
   game directory that `/state` reports).

### Testing beside another mod

To reproduce a conflict with a mod the project does not know, put its JAR as `libs/<name>-<version>.jar` into a temporary
`git worktree` of `HEAD`, add `modRuntimeOnly("libs:<name>:<version>")` to that version's `build.gradle` there, and start
the client with that worktree's `scripts/run-on.ps1`. Downloading the JAR needs the user's permission.

- On 1.21.1 a mod that carries nested libraries, such as BlockFront, has to lie in the `mods` folder of the game directory
  instead. Give the temporary worktree a game directory of its own in `scripts/test-bridge.gradle`, and copy the JAR into its
  `mods` folder with a `Sync` task that `runClientBridge` depends on.
- The temporary worktree has none of the nested pack repositories. Add a detached worktree of each pack the test needs at the
  same path below its `src/`, and remove that one first afterwards.
- The health of another mod's vehicle is often neither in its NBT nor on screen. Log it before and after the hit in the temporary
  worktree, and fire the same shots at Flan's own vehicle of the same category for comparison. Shoot at the front, side and rear:
  category plates may have a slope, and the direction decides which one is struck.
- Immersive Vehicles brings no vehicle of its own. Write a content pack of a few JSON files (`assets/<pack id>/packdefinition.json` and `jsondefs/`)
  into a copy of its JAR: a vehicle of plain collision boxes, a hand-held gun with a `preloadedBullet`, and its bullets. Enum values are lower
  case, and `modelType` `none` keeps it invisible. The vehicle's NBT has its `damage` once it was hit.
- For lock-on, aim beside the target but within the weapon's `CanLockOnAngle` (5 degrees unless set), from at least 50 blocks away:
  rounds only steer after `TickStartHoming`, which a fast rocket spends on its first 30 blocks. Leave time for `RoundsPerMin`
  between shots: a Javelin fires twice a minute.
- On 1.20.1 a development run applies our mixins before those of any other mod, because it gets our mixin configs as program
  arguments. In a player's game either mod can come first, and an exclusive hook (`@Redirect`) may only crash in the other
  order. Test both: for the second run, add `config "<other mod>.mixins.json"` above our own in the `mixin` block of the
  temporary worktree. The `Mixing … into …` log lines show the order.
- Ad Astra needs no such worktree: add `-PwithAdAstra` to any client or server task, which downloads it with its libraries. Its worlds
  are dimensions such as `ad_astra:moon`, `mars`, `venus`, `mercury`, `glacio` and `moon_orbit`. They hurt every living
  entity once a second, but players only in survival mode. To compare gravity, drop the same thing at the same height in several of them, below the flight ceiling of aircraft.
- If Gradle fails with "Couldn't find config.json in …-userdev.jar", the Forge Maven server may be failing: add `--offline`
  when the files are already in the Gradle cache. `validate.ps1` has no such switch, `run-validation.ps1 Gradle <tasks> --offline` takes it.

### Finding conflicts before players do

`scripts/scan_mixin_conflicts.py` compares our mixins with those of other mods without starting the game. Compile the version first:

```powershell
python scripts/scan_mixin_conflicts.py fetch 1.20.1
python scripts/scan_mixin_conflicts.py scan 1.20.1
```

- `fetch` downloads the 100 most popular mods of Modrinth into `~/.cache/fmu-mixin-scan` (about 1 GB for both versions) and needs
  the user's permission. `scan --mods <folder>` reads a modpack's folder instead, and `--ours <JAR>` checks a released version of ours.
- "Can crash" follows Mixin's rules: two exclusive hooks on one place, or a hook inside a method that another mod replaces. Confirm
  such a hit in the game, in both load orders. "Check by hand" lists places where both mods decide something; most only act on
  their own items or entities, so read both hooks.
- It cannot see transformers written in Java, hooks that only disagree in what they do, or clashes outside of mixins.

Players name items by their icon: the tools of Custom NPCs look like vanilla ones, such as the Mob Cloner like an iron axe and the
NPC Wand like an iron hoe.

## Headless server scenarios

Inspect the `gameTestServer` run and source-set wiring in `gradle/version-module.gradle` before use.
The NPC test module is loaded only by this run of either version:

```powershell
./gradlew.bat :forge-1.20.1:runGameTestServer --console=plain
./gradlew.bat :neoforge-1.21.1:runGameTestServer --console=plain
```

NPC tests live in `src/npcGameTest/java`; their templates live in
`data/flansmodultimate/structures` (1.20.1) or `structure` (1.21.1) under that version's
`src/npcGameTest/resources`. See the
[version differences](minecraft-version-code-differences.md#custom-npcs-headless-gametests)
for the CustomNPCs save-directory seam and the singular `structure` directory
on 1.21.1. Do not assume another module already has this test wiring.

Through `scripts/run-validation.ps1 Gradle :forge-1.20.1:runGameTestServer`, leave out `--console=plain`: the
coordinator passes it on in a form Gradle rejects. Content-pack source sets load as mods in this
server, so a test can put an NPC in a real pack model with `modelData.setEntity` and the id of the
matching `FlanModelEntities` type.

The same server suits server-side driveable physics such as flotation: place the driveable through
its item's `spawnDriveable` on blocks the test sets, as `ShipFlotationGameTests` does. A pack that is
not a source set loads when its archive is copied into the run's `run/gametest/flan`; a test that needs
one fails with a message naming it. Reach protected physics stages through reflection only while
diagnosing, and assert the settled outcome in the kept test.

`SableDeckGameTests` covers explosions, vehicle weight and tie-downs on Sable structures. They act only when the
run loads Sable (`runGameTestServer -PwithSable`) and pass without doing anything otherwise, so check the
`[SableDeck]` log lines to confirm they ran. Three constraints shape any further Sable test:

- The test server places tests at random, millions of blocks from the origin, where Sable's single-precision
  physics moves in steps of a quarter block or more. Build the scene in force-loaded chunks at the world origin
  instead of at the test's position, and clear structures, vehicles and blocks on every path.
- Judge a push against a control structure dropped in the same tick rather than against an expected number.
- `makeMockServerPlayerInLevel` fails with Sable loaded, because Sable sends the joining mock a payload it cannot
  take. Use `makeMockPlayer` for interactions.

For a moving-hull strike, place only the outer wing collision point in the path of a solid block. Compare requested and actual travel and the health of every part. In the tied-down control, verify the aircraft follows its anchor through the bank as well as retaining its health.

For Aeronautics assembly tests, place equipment on distinct off-center support blocks. Rotate the deck a quarter turn and disassemble at a different dock. Compare entity UUIDs, support positions, facing and consumables after several ticks.

A driveable spawned from a bare item stack has an empty tank, and NPCs leave one without fuel alone:
fill the stack through `DriveableData` first, as `NpcDriverGameTests` does. Its seats join the world
with its first ticks, so seat a rider a few ticks after placing it. Arm it with
`DriveableAmmoLoader.load`; a mecha's hand gun reloads from its cargo slots instead. A gun put in an
entity's hand is empty as well: load it with `FlansEquipment.loadMagazine`. What a test prints with
`System.out` lands in the run's `stdout.log` under `.gradle/validation-runs/<run id>`, not in
`run/gametest/logs/latest.log`.

Batches are laid out a few blocks apart and their entities stay: a free tank left by one test is
boarded by the NPC of the next, and old rounds are still in the air. Discard the entities round the
test first, as `NpcDriverGameTests.clear` does. The test world is saved between runs, so blocks set
outside the template, such as a runway on the surface, are still there next time. An aircraft needs
a levelled strip on the real surface along its heading (a placed plane heads east) and about 16
forced chunks round it; from a strip high in the air it dives at speeds no pilot recovers from.

The test area lies below the surface of the generated test world, so an aircraft placed relative to
it starts inside stone; lift it to the `MOTION_BLOCKING` heightmap first, as `NpcPlaneFlightGameTests`
does. Only chunks round the test are simulated: force-load a known radius when a moving entity must
keep ticking, and release it on every path.
For a walking NPC use a template that spans its area, as `npc_field` or the wider `npc_meadow` for riders does: only chunks under the template are
active when the test starts, and a chunk forced later can take longer than the test, whose ticks are not throttled
on 1.21.1. Elsewhere it freezes at the chunk border, and only now and then, because test positions are random there:
compare the position it stopped at with multiples of 16.

An NPC finds no path before it stands on the ground, so send it off some ticks after it spawned. Custom NPCs spares hits
between NPCs of one faction and takes over a faction set with `setFaction` only in the AI tick: for a target with
`setNoAi(true)` also set `npc.faction = npc.getFaction()`, or every hit does no damage.

Assert the real behavior over sufficient ticks with a timeout. For example,
starting a retreat goal is different from reaching a safer position while
retaining the target. Control random inputs and starting geometry where the
scenario depends on them. Use actual fixtures and source-set membership rather
than inventing Gradle filters or mixing JUnit `--tests` with GameTest discovery.
Check both the process result and test summary; inspect failures in the active
profile's log. Keep development-only fixtures out of published artifacts.

Batches run one after another at the same test position, and only the template's bounds are
reset between them. Blocks a test sets beyond `npc_empty` (the flotation tests' water pool) remain
for later batches, so a test that needs dry ground clears its area first. A config value a test
changes through `ForgeConfigSpec` is saved to `run/gametest/config` and outlives the run: restore it
on every path, failures included, and check that file when results change between identical runs.

To check a mixin against another mod's injection into the same call, reproduce that injection in a
temporary mixin of the `npcGameTest` source set, register its config with `mixin.config` before the
module's in `versions/<version>/src/npcs/fmu-module.gradle`, and let the handler log once. Both hooks must apply and the
suite must pass; remove the mixin, its config and the registration afterwards.

## Evidence and recovery

Prefer structured state for navigation and waiting. Save and open an image when
evaluating visible layout or rendering. Validate full framebuffer dimensions;
a saved PNG or nonuniform color sample alone is not visual proof. For exact UI
recovery limits and known failures, use the [Test Bridge guide](test-bridge.md#tested-lessons).

Bound polls and retries. After a failed action, inspect fresh state and the
relevant new log output, classify the failure, and make a justified recovery.
Do not repeat an unchanged failing action or restart unrelated clients. Distinguish
fixture errors, tool errors and product defects in the result. Preserve useful
evidence before restarting a process you own. Honor existing user authorization;
if a mandatory tool gate blocks progress, state what was blocked and exactly
what the user can do to unblock it.

For an infrastructure repeatability fix, run the affected complete scenario twice
against reused state after the fix, when that game testing is within the user's
request. A fresh JVM passing once can hide remembered UI state, saved settings,
missing equipment or cleanup failures. Do not rerun broad suites merely to fill
time after the relevant checks pass. Keep evidence local unless sharing is asked.

## Maintaining the workflow

At the end of every requested game-testing or testing-tool repair session:

1. Identify confirmed new failure causes, successful recovery steps, missing
   prerequisites and measured improvements. Keep unverified explanations labeled
   as hypotheses; do not promote them into mandatory rules. Record the relevant
   version/loader/profile when a lesson is environment-specific.
2. Update the owning location in the same task: workflow selection and maintenance
   rules here; client controls and lessons in `test-bridge.md`; bot protocols
   and multiplayer setup in `mineflayer.md`; capture/analysis in `spark.md`;
   cross-version seams in `minecraft-version-code-differences.md`. Update the
   skill only for changes to activation, routing or decision rules. Prefer fixing
   reusable tooling or fixtures when prose alone would leave agents repeating
   fragile manual work.
3. Replace stale advice in place, consolidate duplicates and remove workarounds
   superseded by a verified fix. Keep durable cause → remedy → verification
   guidance, not a chronological failure diary, raw output or transient PIDs.
   Read only the relevant guide sections on the next task.
4. Validate changed instructions against current source and available tools. For
   tooling changes, run focused offline checks first, then the authorized live
   scenario when needed. For documentation-only changes, validate links, skill
   metadata, command references and formatting without launching Minecraft.
   Follow repository checks appropriate to any code or packaging edits.
5. Report useful retained lessons, tests performed and unresolved limitations
   briefly. If there is no new reusable lesson, leave the guides alone; do not
   manufacture documentation changes merely to record a successful session.

This maintenance is part of the requested session, not a background job. No
automatic game runs, future schedules or additional per-action approval rituals
are implied. A user-requested narrower test scope still controls the task.
