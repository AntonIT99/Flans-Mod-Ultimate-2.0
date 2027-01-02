# Driving a client with the Test Bridge

The Test Bridge is a client-side development mod through which an agent or a script plays a development client: it runs
commands, opens worlds, reads game state, works the screens, presses keys and mouse buttons and takes pictures, without
touching the keyboard and with the window in the background. It answers MCP and plain HTTP on loopback. Use it for
[on-demand game testing](game-testing.md) of GUIs, rendering and gameplay. For headless test players see
[Mineflayer](mineflayer.md), for captures of the performance [spark](spark.md).

It lives in its own repository, `Minecraft-Test-Bridge`, with a module per Minecraft version: `forge-1.20.1`, published as
`dev.testbridge:testbridge-1.20.1`, and `neoforge-1.21.1`, published as `dev.testbridge:testbridge`.
The two versions are the same tool: the same tools and endpoints, the same JSON shapes, the same item ids in a command. A
script written against one drives the other unchanged, which is the point of keeping both.

## Prerequisites

None. The bridge is resolved from the Maven repository the bridge repository's `maven`
branch serves at <https://antonit99.github.io/Minecraft-Test-Bridge/>, so a fresh clone
and the CI runner both build without anything installed by hand.

While the bridge itself is being changed, install the working copy from its own checkout
and it wins over the published one, because the local Maven repository is consulted first:

```powershell
cd ../Minecraft-Test-Bridge
./gradlew :forge-1.20.1:install :neoforge-1.21.1:install
```

`test_bridge_version` in `gradle.properties` pins the version this project compiles
and runs against; a new published version is picked up by bumping it. `scripts/test-bridge.gradle`
adds the bridge to exactly one run, laying its jar out under `build/testbridge-maven`; no other
run of this project can load it, and the mod opens no socket unless that run sets
`testbridge.port`.

## Running

```powershell
powershell -NoProfile -File scripts/run-on.ps1 auto :forge-1.20.1:runClientBridge
powershell -NoProfile -File scripts/run-on.ps1 auto :neoforge-1.21.1:runClientBridge
```

| Version | MCP server | Port | Game directory | Port of `runClient2` |
| --- | --- | --- | --- | --- |
| 1.20.1 | `minecraft_1_20_1` | 9876 | `run/bridge` | 9878 |
| 1.21.1 | `minecraft_1_21_1` | 9877 | `versions/1.21.1/run/bridge` | 9879 |

- `-PwithTestBridge` puts the bridge into the other clients: `runClient2`, a second player with the game directory `bridge-2`, a
  [client of one content pack](game-testing.md#testing-one-content-pack), or `runClient` with its normal worlds.
- `-PbridgePort=` changes the port, `-PbridgeToken=` requires a shared secret, and `-PbridgeWidth=` and `-PbridgeHeight=`
  set the window size, 1280 by 800 by default. The saved GUI scale of the game directory applies.

## Tools for agents

`.mcp.json` registers `tools/test-bridge/proxy.mjs` for both versions. It needs only Node.js, and passes every call on to the
running game. For an agent that does not read `.mcp.json`, register `node` with the absolute path of that file and the
Minecraft version as arguments, such as `codex mcp add minecraft_1_20_1 -- node <checkout>/tools/test-bridge/proxy.mjs 1.20.1`.
`FMU_BRIDGE_PORT` makes it talk to another client, such as the second one, and `FMU_BRIDGE_TOKEN` sends the secret.

`bridge_status` always answers; the tools of the game are those of the last one that ran until a game is up. If a session shows
none, send the same calls to `http://127.0.0.1:<port>/mcp`, with the header `MCP-Protocol-Version: 2025-11-25`:

```json
{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"ui_state","arguments":{}}}
```

1. Call `bridge_status` until `clientReady` is true, and check that the client is [yours](#what-a-scenario-must-arrange-itself).
2. `open_world` opens a flat creative world, or creates it, and returns once the player is in it or a screen asks something:
   answer that with `ui_click`. A first start in a game directory shows `AccessibilityOnboardingScreen` instead of `TitleScreen`; both will do.
3. Arrange the scene with `run_commands`. It acts as the server and returns every command's own result: write
   `execute as @p at @s run ...` where the command needs the player.
4. Play it, and assert the outcome from `get_state`, `ui_state` or a command such as `data get`, not from the tool's `handled`.
5. Release every key and button, then `leave_world` with `quit`, or stop the job.

- **Screens:** `ui_state` lists the widgets with their ids, captions, places and values, and numbers what it saw. `ui_click`,
  `ui_hover`, `ui_scroll` and `ui_close` need that `snapshot` number and refuse an old one, and they answer with the new state.
  Click by widget id where there is one. Slots, the rows and fields of Custom NPCs' lists, its tabs and the tabs of the creative inventory are no
  widgets: give `x` and `y` in GUI units. `to_x` and `to_y` drag, `wait_for` waits for the next screen.
- **Text:** focus a field with `ui_click`, then `ui_type`.
- **Pictures:** `ui_capture` shows the frame with its screen and HUD and saves it in the `screenshots` folder of the game directory;
  `shift` draws a tooltip as with Shift held. `take_picture` is for the world alone, from any camera.
- **Playing:** `mouse_button` holds a button to aim, fire or guard, and `hold_key` a key binding such as `key.sneak`, `key.forward` or
  `key.attack`. `press_key` only taps. Vehicles do not answer to `key.forward`: hold `key.flansmodultimate.vehicle.forward`.
  Their tank and inventory are in `driveable_data` (`fuel_in_tank`, `items` with a lower-case `slot`); fuel is the last slot. `turn_view` turns the player like the mouse.
- **This mod's own:** `flansmodultimate_explode` detonates a shootable type at a point. `run_action` runs the actions described
  [below](#reporting-this-mods-own-state), such as `flansmodultimate.turn_seat` for the aim of a driveable's seat, which `turn_view` does not reach.
- **NPC editor:** summon `customnpcs:customnpc` with `{NoAI:1b,Tags:["fixture"]}`, put `customnpcs:npcwand` into the main hand and use
  `interact_entity` on it with that tag. The wand has to be in the hand for the editor to accept anything.
  Its buttons are widgets, but it draws its tabs and text fields itself: click them by the position they have
  in a `ui_capture`, times `gui_width` and divided by the width of the picture. Empty a field with `press_key` `end`, then
  `backspace` with `times`, before `ui_type`. A click elsewhere in the editor takes the text over.
  A window the screen opens inside itself, such as the one that names a clone tab, is not listed by `ui_state`: click it by position too.
  The model of another creature reaches the server only when the model screen is closed, so click its **X** before `data get`.

## Endpoints for scripts

Poll `GET /health` until `clientReady` is true. It turns true once the game loop has
ticked, which is later than the socket opening - a client that is still loading mods
already answers `/health`. The tools above are called through `/mcp`.

| Endpoint | Method | Use |
| --- | --- | --- |
| `/health` | GET | Readiness; answers while the client is still loading |
| `/state` | GET | Client, world, player, loaded mods, registered sources |
| `/sources` | GET | What mods registered through the bridge API |
| `/command` | POST | Run a chat command as the player |
| `/screenshot` | POST | Write a PNG; answers with its path, bytes and dimensions |
| `/action` | POST | Run an action a mod registered |
| `/input` | POST | `action=use_block` uses the block under the crosshair, `action=click` clicks in an open container screen and needs `screen` (the class name from `/state`), `x` and `y` in GUI pixels, and `button` as a number. A bridge build without it answers 404 |
| `/wait` | POST | Advance a known number of client ticks |
| `/world`, `/leave` | POST | Create or open, and leave, a single-player world. `/world` answers before the player exists: poll `/state` until `player` is set before sending `/command`. If `client.screen` stays on `WorldSetupScreen` or `ConfirmScreen`, answer it with `flansmodultimate.press_button` (`Create New World` or `Open World`, then `Proceed`; a press on `Apocalypse` or `Star Wars Planets` before that turns the switch; on 1.21.1, reopening a world also asks on `BackupConfirmScreen`: `I know what I'm doing!`) |
| `/quit` | POST | End the run, leaving the world first so it saves |

`tp @s <x y z> facing <x y z>` aims from the feet, not the eyes: subtract 1.62 from the target's height to put the
crosshair on it. A block shape reaching out of its own cell is only hit where the ray also crosses that cell.

Wait in ticks, not seconds: `POST /wait?ticks=40` is what makes a screenshot
reproducible on a cold and a warm run alike. A 200 from `/command` means the command
was sent, not that it did anything - assert the effect with `/state`.

## What a scenario must arrange itself

**A flat world has villages.** A house or ruin can stand where a scene is built and hide it. Look at a screenshot
before measuring or judging anything, or clear the area with `/fill` first.

**Frame rates stop at the client's limit,** 120 by default. A cost is only visible below it: add more subjects within
their drawing distance, alternate the compared cases after a warm-up, and compare milliseconds per frame.
A game of another session on the same PC makes the times jump: take the median of the difference per round. The draw counters of
`/flansrenderstats start` and `stop` do not depend on that and show whether a change reduces the draw calls at all.

**Item ids use the `flansmod` namespace, not the mod id.** A gun whose definition reads
`ShortName ak47` is `flansmod:ak47`; `give @s flansmodultimate:ak47` answers
`Unknown item`. The namespace is `FlansMod.FLANSMOD_ID`, which every content-pack
registry in `FlansModRegistries` uses. This holds on both versions.

**Give a weapon 50 ticks before a first-person screenshot.** Its draw animation starts below the
screen, so an earlier picture shows an empty hand and looks like a missing model. F1 hides the hand
along with the HUD.

**Make sure the client on the port is yours.** Several sessions may run clients at once: compare
`client.gameDirectory` from `/state` with your own game directory before sending commands or `/quit`, and
start a further client on its own `-PbridgePort=`. A client whose port is taken still runs, without a bridge, and
whatever answers on that port is somebody else's game: your own `run/bridge/logs/latest.log` must say
`listening on http://127.0.0.1:<port>`.

**Do not start a second Gradle build in this project while a client is running.** The
client reads this mod's classes from `build/classes/java/main` for its whole session, so
a build that recompiles meanwhile deletes and rewrites files the running JVM has not
loaded yet. The symptom is a class the project plainly contains going missing mid-run:
`NoClassDefFoundError: com/flansmodultimate/client/model/ItemIconExtrusion`, raised from
`ItemModelGeneratorMixin` during model baking, was traced to two Gradle daemons building
this project at once, with every class file in that directory rewritten in the seconds
around the crash. It is a fault in neither the mod nor the bridge, and a client started
by the only running build does not hit it. Drive a running client over HTTP; when a
change needs compiling, quit it first with `POST /quit`.

**Hold a mouse button about 200 ms, not a moment.** A quick press and release fires or aims only sometimes. Aiming toggles by
default, so a short press switches it, and takes a second to settle before the picture. With a grenade in
hand, a right click on a block such as the Paintjob Table throws it: open the block from an empty slot. A grenade leaves the hand when
the button is released, and a scope with variable zoom starts at its highest zoom, so test the zoom-out key.

**Let the player stand still for about 60 ticks before a third-person picture.** A teleport swings the legs
and leaves the body turned away from the head, which can hide a boot or a held item. An armor stand shows a
piece without either.

**Skip test classes that do not compile.** The client run also compiles the unit tests, so another session's
unfinished test stops it. Add `-x :forge-1.20.1:compileTestJava` or `-x :neoforge-1.21.1:compileTestJava`.
Only do so where the tests were compiled before: in a fresh worktree the packs' `generate...TextureIndexes`
tasks then fail with `ClassNotFoundException: com.flansmodultimate.content.TextureIndexGenerator`.

**Add another mod to a run through Gradle, not the mods folder.** Work in a throwaway worktree and never
commit the line. On 1.21.1 add `localRuntime files('<jar>')` to the version's `dependencies` block. On 1.20.1 the
JAR must be remapped, and `modRuntimeOnly` takes no plain file: copy it to the worktree's `libs/` as
`<name>-<version>.jar` and add `modRuntimeOnly("local:<name>:<version>")`. A 1.21.1 JAR that wraps the
real mod, such as Sodium, is not unpacked this way: put it, and Iris with it, in the run's own `mods` folder.

**Shader packs need no menu.** Put the ZIP in the run's `shaderpacks` folder and name it in `config/oculus.properties` (1.20.1)
or `config/iris.properties` (1.21.1) with `shaderPack=<ZIP>` and `enableShaders=true`. `shaderpacks/<ZIP>.txt` sets its options.
`run-on.ps1` cannot send ZIPs, which Git LFS takes: give them another ending in the worktree and let a `Copy` task rename them into the run's folder.
Delete packs, mods and settings you put into a slot when done, but only the ones you know to be yours.

**Look at the mods in `/state` before judging a picture.** A run keeps the `mods` folder of earlier tests, so Iris or Oculus may be in
there with a shader pack on. Press `K` to switch the pack. Even with it off, they hand entity renderers a wrapper instead of the
game's buffer: test drawing that relies on the buffer without the mod, with it, and with a pack.

**Test a content pack in a throwaway worktree next to the main checkout.** Clone the pack from its folder under
`src/` with `git clone -c core.longpaths=true`. Below `.gradle/` the paths of large packs become too long for Windows,
and the checkout stops with `Filename too long`.

**Set `gamerule doImmediateRespawn true` before a scene that can kill the player.** On the death screen the
bridge still answers, but shots and entities stand still, so later results mean nothing.

## Tested lessons

| Situation | What to do |
| --- | --- |
| A menu does not change, or a click hits the wrong thing | Judge by the state a tool answers with. Within one screen, such as `GuiWolffsMod`, poll `ui_state` for the expected control or value. The NPC editor remembers its selected tab, which is then disabled by design. |
| Clicks in the world stop doing anything halfway through a script | A screen is open and takes them, while commands still work. Check that `ui_state` reports no screen, and close one with `ui_close`. |
| Reopening a world stops at a screen | The game asks for confirmation: `ConfirmScreen` with **Proceed** on 1.20.1, `BackupConfirmScreen` on 1.21.1. `DatapackLoadFailureScreen` means that a pack this working tree lacks gave the world a dimension; the log names it after `Failed to get element`. Use another world then. |
| The log of a reopened world says "did not get ID it asked for" or "unidentified mapping" | The world remembers registry ids from before short names were renamed. That is no content error. For an audit of the startup log, open **Create New World** instead, which loads the default datapacks, and cancel. |
| Summoned monsters vanish | `open_world` creates peaceful worlds by default: pass `difficulty` or run `difficulty normal`. |
| A player without command permission has to be tested | Create a world with cheats off in the menu. `run_commands` acts as the server and works there too, so arrange the scene with it and test the refusal by typing the command into the chat. |
| `ui_click` on a widget of a long option list has no effect | A row that is scrolled out of view is still listed, with `y` 0 or outside the list. Scroll with `ui_scroll` and read `ui_state` again before the click. |
| A driveable, AA gun or deployable gun has to be placed | These are placed while the use key is held, not by `action=use_block`: hold `mouse_button` right for about three ticks with the crosshair on the ground. In creative mode a large one such as the Fury needs a single tick, or a second one is placed. |
| The throttle of a summoned aircraft stays at 0 | Its engine is off and its tank empty: `data modify entity <it> driveable_data.fuel_in_tank set value 5000f`, tap the engine with `press_key` `semicolon`, since `hold_key` only holds and does not count as a press, and hold `key.flansmodultimate.plane.throttle_up`. The first tap after boarding often gets lost: tap again until the throttle rises, but read the HUD between taps, as each one switches the engine on or off. `ride` mounts the nearest seat, which may be a passenger's: select the pilot's by its position. |
| A Star Wars ship has to be in orbit, or must cross the border again | `/starship admin orbit <uuid of the ship> up` or `down` moves any crewed ship, also one that cannot climb there. What a ship is told at the border appears once per flight: land, or use a new ship, before looking for the message again, and take pictures every few ticks from y 2990. |
| A ship with rooms seems to vanish when the player gets out | Getting out leads into its rooms in `starship_interiors`. Bring the player back with `execute in minecraft:overworld run tp @p …` before looking for the ship |
| A wreck, or anything else that should lie on the ground | Look at its edges from close by, at ground height. Position and angles alone looked right for a warship whose bow hung 17 blocks in the air |
| The sight of a vehicle does not open | It is on the middle mouse button, which `mouse_button` does not have: hold `key.flansmodultimate.vehicle.zoom` with `hold_key` for about three ticks. |
| A submarine has to dive | It needs about 25 blocks of water: open a world with `preset` `minecraft:normal`, `locate biome minecraft:deep_ocean`, teleport there and `summon` the boat at y 64. Hold `key.flansmodultimate.vehicle.dive` or `.surface`; about 110 ticks reach 6 blocks. The zoom of its periscope changes with `key.flansmodultimate.driveable.cycle_sight`. In creative mode nothing is used up, so test in survival. Merge `{Battery:0f}` or `{Oxygen:0f}` (ticks) into the boat to see it run out. |
| A species needs a look | On the player: `/species set <species> "<skin>/<options>"`, with the quotes as soon as there is a `/`. Its screen opens by using a `flansmod:cloningmachine` block. On an NPC: `data merge entity <npc> {NpcModelData:{ExtraData:{WolffsModSpecies:"<species>/<skin>/<options>"}}}` after the `summon`, then teleport the player away and back. |
| A player class needs a look without a map, teams and a round | `/tryclass <class shortname>` puts on its armor and hands out its items, `/tryclass list <pack>` names the classes. Clean up with `/tryclass clear` and `/tryteam clear`. |
| An NPC has to be a soldier of a class, as the model picker or a bot makes it | After the `summon`: `data merge entity <npc> {NpcModelData:{ExtraData:{WolffsModSoldierTeam:"<team>",WolffsModSoldierClass:"<class>",WolffsModSoldierSkin:0,WolffsModClassSkin:"<its current Texture>"}}}`, then teleport the player away and back. A wrong team or class name leaves the old skin without an error. Its uniform is separate: `Armor:[{Slot:0b,id:"flansmod:<hat>",Count:1b}]`, slots 0 to 3 from head to feet. |
| Lettering on a held gun or grenade reads mirrored in third person | Not a texture fault: the mod keeps the mirrored third-person frame of 1.7.10 (`LegacyHeldItemFrames.thirdPerson`). Judge lettering in first person. |
| A held gun blocks the view while aiming | Try offsets live with `/flansdebug aimoffset <x> <y> <z>` and `clear`, then write the result to `animAimOffset` in its definition. |
| A sound has to be shown to play, and the log has no line for it | Open F3 and compare the first number of `Sounds:` before and during the shot. This shows that the file loads and plays, not how it sounds. To see which of two files answers, pick a sound whose lengths differ, start it with `playsound` and read the number after the shorter one must have ended. Turn off `sendCommandFeedback` first, as the chat covers the line. |
| The guard or parry of a melee weapon needs a repeatable hit | Hold `mouse_button` right and run `damage @p 10 minecraft:mob_attack by <mob>` with a `NoAI` mob in front of the player, in survival mode. Right after raising it tests the parry, after about 0.6 s the plain guard. |
| A survival player has to break a block | Give them a good tool and `effect give @p haste 60 250`: the block then breaks at the first hit. |
| A bolt or rocket is gone between two captures | Let an NPC shoot past a camera at its side, and take several `ui_capture` one right after the other from when its target is summoned. A newly armed NPC loads first, so give it about 10 s before the target appears. |
| `@e[tag=…,limit=1]` answers with values that never change | It found an entity from an earlier run. `kill @e[…]` only reaches loaded chunks, so one left behind in another dimension stays and is loaded again when the player returns. Remove it while the player is still beside it, or ask by UUID. |
| It has to be known whether chunks far from every player run | `execute if loaded <x y z>` only passes where entities tick. Animals standing still prove nothing: without a player within 32 blocks they stop strolling. The spawn area of the world always runs. |
| A Star Wars ship has to be seen from its rooms | The player stays in `starship_interiors`: run every command for the scene with `execute in <dimension of the ship>`, place things with `^ ^ ^` from the ship, and check for a window strut or wall in between before calling something missing. A ship that is sinking keeps sinking after `/starship admin orbit … up`, so lift it to about y 200 right before. |
| Using an item on a block does nothing | Capture the crosshair first: from two blocks away, the top of a full block needs a pitch of about 17 degrees; 27 degrees already hits its side. |
| A driveable has to be damaged | `/data merge` on a part's health and vanilla TNT do nothing. Use `flansmodultimate_explode` beside the part, or a gun, and compare `<part>_Health` from `data get entity` before and after. |
| A summoned Flan entity vanishes, or a helper reports an unknown type | Content ids are lowercase: `summon flansmodultimate:vehicle x y z {driveable_type:"44_m4sherman"}`, `{type:"skyshield"}` for `aa_gun`. Entity types keep the mod's own namespace, items use `flansmod:`. |
| A driveable item places nothing, or seats the player instead | Placement needs free ground under the crosshair: look down about 50 degrees and wait a second or two after a teleport. `/tp` moves a driveable without its `driveable_seat` and `driveable_wheel` entities, and a click near such orphans enters one: kill them first. |
| `ui_capture` right after `take_picture` shows the first person view from too low, inside the vehicle | The eye height is still settling. Wait 10 ticks between the two. |
| Turning the view of a mounted player with `/tp` dismounts them | Use `flansmodultimate.turn_seat`. `data get entity @p Pos` gives a passenger the position of its vehicle, so judge where they sit from a capture. |
| A vehicle does not react to its keys after boarding, or the inventory opens | `interact_entity` took the nearest seat, which may be a gunner's, where **E** is the inventory; an open screen swallows every key. Board the driver's seat by its place: `/execute positioned <place> run ride @p mount @e[type=flansmodultimate:driveable_seat,limit=1,sort=nearest]`, then close any screen that `ui_state` shows. |
| A rule about who may board a seat seems to fail with `/ride` | `/ride <entity> mount <seat>` forces the rider in past every seat rule. Use `interact_entity` on `flansmodultimate:driveable_seat` next to the seat instead, also to mount or secure a large driveable. |
| A pose of a manning NPC needs a look, but combat is slow to set up | Summon a `customnpcs:customnpc` with a tag and seat it with `/ride <npc> mount <entity>`, then capture it from the side. Use GameTests for whether it mans and fires by itself. |
| A zombie or other plain mob floats above a driveable's seat | Only players and player-shaped NPCs get the seat's riding offset of -0.5 blocks (`Seat.getPassengerRidingOffset`). |
| The pilot has to die, but `/kill` and `/damage` do nothing | A seated crew is shielded by its driveable, and `/kill` still reports success. Let the pilot get out first. |
| `/tp` takes the player out of another dimension | `run_commands` runs in the overworld: `execute in <dimension> run tp @p x y z yaw pitch`. |
| A scene above the build height, and the player with the item in hand falls out of it | `effect give @p slow_falling infinite 0 true`, and `tp` the player back right before each `ui_capture`. |
| A hovering aircraft holds its height although the throttle key is held | The lever stops in the middle. Release the key and hold it again to climb or sink on. |
| A driveable that a player flies has to be somewhere else | `/tp` does not hold: the pilot's client decides where it is and puts it back. Move it before boarding, or fly it there. |
| A driveable needs fuel or ammunition in survival | `data merge entity <driveable> {driveable_data:{fuel_in_tank:600f,items:[{slot:0,id:"flansmod:<ammo>",Count:1b}]}}`, on 1.21.1 with `count:1` instead of `Count:1b`. `fuel_in_tank` is in fuel points, not a share of the tank. |
| A driver holds `key.forward` and the driveable stays put | Driving uses the mod's own bindings: `hold_key` with `key.flansmodultimate.vehicle.forward`, `.left` or `.right`, `key.flansmodultimate.driveable.fire_empty_guns` for the guns nobody mans. A new driveable also has an empty tank and empty guns: `execute as @p at @s run refuel`, and `rearm`. Large guns then still have to reload and train, about 420 ticks for a 20 cm turret, before the fire key does anything. |
| A driveable must be damaged to a certain degree | Summon it that way: `{driveable_type:"<short name>",driveable_data:{fuel_in_tank:600f,parts:[{part:"tail",health_fraction:0.6f}]}}`. Parts left out are whole. `data get entity <driveable> driveable_data` lists the part names. |
| Another driveable must count as crewed, such as for the radar | `ride` a villager with `NoAI:1b` onto its nearest `flansmodultimate:driveable_seat`, and put it into a team with `team join`. The player boards the same way, but the nearest seat may be a passenger's, whose HUD lacks the driver's lines. |
| A vanilla tutorial card pushes the right block of the vehicle HUD down | "Look around" counts real mouse movement only and stays. Start with `tutorialStep:none` in the game directory's `options.txt` to see the block in its usual place. |
| A summoned AA gun or deployed gun is gone at once, "marked as removed already" in the log | Write its `type` in lower case: `summon flansmodultimate:aa_gun ~ ~ ~ {type:"legacybofors"}`. A deployed gun also needs `block_x`, `block_y` and `block_z` one above a solid block. Board either with `ride`, load it with `/rearm`. |
| Nothing moves while a menu is open | Menus that fill the screen pause a single-player world. Close them before you wait for ticks, or measure with a second client. |
| A dimension of a test datapack is needed in a game on the second PC | A job takes the files as they are at its start. Copy the pack's `data` folder into the resources of its module, start the job, and remove the copy once the output says "Snapshot checked out". |
| Ice, crops or other blocks that change by random ticks never change | Random ticks skip chunks where only a spectator is. Put the player into creative or survival nearby, then wait. |
| A walking pose is wanted, but the NPC stands still or leaves the picture | Let two repeating command blocks move the NPC and the spectating player by the same step every tick, and capture a few frames in a row. |
| A stopping distance or speed curve is needed | Let a repeating command block record every tick (`data modify storage test:run x append from entity @e[tag=b,limit=1] Pos[0]`) and read the storage once at the end. |
| Boarding and departure have to be checked with two clients | Set both players to survival first. Have them join while the vehicle is secured, then release it with both aboard. Compare vehicle position and seat occupants on both clients and the server. Server movement alone can hide a driver prediction failure. |
| A config value edited in the game directory has no effect on the running client | The config watcher only notices a file rewritten in place; `sed -i` and editors that replace the file are missed. Open it `r+b`, write and truncate, then confirm "changed, sending notifies" for that file in `logs/debug.log`. |
| A scene needs an aircraft held in flight beyond the loaded chunks, or a plane teleported far away is gone | `/forceload` the target chunks first and check `/forceload query x z`, then teleport the tagged plane there every tick from a repeating command block, with `gamerule commandBlockOutput false`. A client stopped through its task does not save the world, so place blocks and forced chunks again in every run. |
| The game keeps running after its background task was stopped, and every other Gradle run waits for it | Stopping the shell does not end the client. Use `leave_world` with `quit`, or look up the process id with `bridge_status` and end that process if you started it. |
| The CNPCPlus-Fix cloner shows entries, but Copy stays disabled after a click on one | Seen with injected clicks of an earlier tool, not tried again with this one. Click it by hand, and check that the row is highlighted. |

With Sable or Distant Horizons:

| Situation | What to do |
| --- | --- |
| Arranging and measuring a Sable structure without Aeronautics | `/sable assemble area <from> <to>` turns placed blocks into a structure, `/sable info @e` prints position, orientation, mass and velocities, `/sable teleport @e <x y z> <yaw> <pitch>` moves and turns it, and `/sable remove @e` clears the scene. An unsupported structure falls; a beam balanced on a single world block shows loads as tilt. |
| Separating a push from a centre-of-mass shift after a blast | The reported position is the centre of mass, which moves when blocks are lost. Read velocity instead, on a structure in free fall, and compare with an undisturbed drop. Obsidian isolates the push from block loss. |
| Placing an entity in a structure's own grid | Sable moves ordinary entities out to world coordinates. Secure a driveable on the deck, read `support` from its `deck_tie_down` data for a grid address, and summon at an offset from it. |
| Measuring a throw from a deck | Confirm that Sable tracks the thrower on the intended structure at release. Compare launch velocity against the same throw from stationary ground, then repeat away from the rotation center. A player on terrain underneath a deck can appear grounded in both cases. |
| Checking a passenger exit on a moving deck | Grounded state alone can also mean the terrain below the deck. Compare feet height with the transformed deck surface at dismount and one server tick later, and client and server positions again once the deck settles. |
| Large opaque polygons obscure a vehicle with Sable and Veil | Hold camera and vehicle fixed and capture cache on, off, on. The active rigid shader once read `PartPalette` at binding 0 while the renderer supplied binding 7. Check the active program after the first shader upload and again after F3+T. |
| Something drawn through the vanilla pipeline beyond the loaded chunks is missing with Distant Horizons (`-PwithDistantHorizons`) | Distant Horizons 3.3 replaces every vanilla pixel beyond its fade distance with what it drew there itself, in a pass at `AFTER_LEVEL`; drawing later in the level does not survive it. Its clouds, about 192 blocks up, also hide what lies behind them. Only what goes into its own pass or its box renderer is shown out there. |
| A shape on the far terrain is only a few pixels wide | Stop the client, set `renderDistance:2` in the `options.txt` of its game directory and start it again: the far terrain then begins 32 blocks out. Keep at least 70 blocks, as the mod draws shapes within 64 itself. Put the value back afterwards. To compare pictures with shapes in one run, rewrite `distantHorizonsImpostors` in place; `false` sends every far driveable down the box path a shader pack gets. |
| A driveable beyond the loaded chunks is drawn by nobody, and it is unclear whether the client still tracks it | Open the debug screen with `F3` and read `E: drawn/known`: driveables are tracked up to `driveableTrackingRange`, and one the client knows is drawn from the entity, not from server reports. `LevelRenderer.isChunkCompiled` wraps around the built sections, so ask it only about positions within the render distance. |
| A brown cross sits over a distant object in a capture | It is the crosshair, drawn inverted against the sky. Aim a few degrees off the object. |

## Reporting this mod's own state

The bridge's real value is `TestBridge.registerStateSource(...)`: the mod reports what
its own code actually applied - the recoil a gun computed, the fog a renderer used this
frame - and a question of "does this look right?" becomes a number a script compares.
`client/integration/TestBridgeHooks.java` is the whole of it. Only this class and
`AgentHooks` and `AgentVehicles` below mention `dev.testbridge`.

`GET /state?sources=flansmodultimate` answers:

```json
{
  "appliedRecoil": { "fovOffset": -1.1428572, "pitchOffset": -0.84 },
  "heldGun": {
    "item": "flansmod:ak47", "type": "ak47",
    "fireMode": "FULLAUTO", "fireModeLabel": "Full-Auto", "canSwitchFireMode": true,
    "animation": { "recoil": 0, "slide": 0, "empty": false, "reloading": false,
                   "reloadProgress": 0, "pumping": false, "charging": false }
  }
}
```

`heldGun` is null with no gun in the main hand. `fireModeLabel` is the string the HUD
draws, so a screenshot and a response can be checked against each other without
translating between them by hand; it is null for bows, which show none. The `animation`
block is the first-person renderer's own working state, which is what is being drawn
rather than what the gun's definition says should be drawn.

`appliedRecoil` is the pair worth asserting on, because nothing outside the renderer can
work it out: it is what the camera was given. The bridge injects no mouse input, by
design (see above for real presses), so `flansmodultimate.screen_shake` stands in for a trigger pull by calling the
same `GunScreenShake.addShot` a real shot calls, with `intensity`, `cameraRecoil` and
`sustained`. The shake is folded in by the next client tick, so a test reads:

    POST /action?name=flansmodultimate.screen_shake&intensity=2&cameraRecoil=1.5
    POST /wait?ticks=1
    GET  /state?sources=flansmodultimate&vanilla=false

That answers `fovOffset -1.1428572` and `pitchOffset -0.84` on 1.20.1 and on 1.21.1
alike, to the float, and both settle back to zero within ten ticks. The identity is the
point of keeping the two versions in step: one script asserts one set of numbers on
either version.

For blades and other melee weapons, `flansmodultimate.toggle` switches the held gun on or off like its key,
`flansmodultimate.attack` swings it and hits the entity under the crosshair (`hitsEntity` in the answer), and
`flansmodultimate.camera` sets `view` to 0 first person, 1 back or 2 front. `flansmodultimate.key` holds a key by its
name, such as `key=key.sneak` or `key.forward`, until a call with `pressed=false`. `heldGun.animation.toggleExtension`
runs from 0 to 1 while a blade extends. Give sparks two ticks before the screenshot, and hit an iron golem with
`NoAI`: a pig dies on the first hit.

For abilities, `flansmodultimate.ability` uses the ability in `slot` (from 0) like its key, `level` chooses the level first
and `pressed=false` lets go of a held one. `flansmodultimate.abilities_screen` opens the screen, or closes it with
`open=false`, and `flansmodultimate.press_button` presses the button of the open screen whose caption contains `text`.
`flansmodultimate.use_item` right-clicks with the held item into the air, for items that open a screen.
`flansmodultimate.turn_seat` turns the aim of the seat the player sits in by `yaw` and `pitch` degrees.
Teleport old mobs away before you kill them, or their death smoke is in the picture.
`/tryclass` also gives the abilities of a class; `/flansmodultimate ability give @p <ability>` adds single ones.
Set `flansmodultimate.camera` to 1 or 2 before a picture of the player's own ability:
in first person `take_picture` shows the veil meant for the player's own eyes, such as a bubble around a cloaked one.
Whether a soldier is cloaked is not in its entity data, so judge it by pictures.

To show an effect that needs a moving player, such as Force Speed, let a repeating command block move them:
`execute as @p at @s run tp @s ~ ~ ~0.45`. Place it with `auto:0b` and switch it with `data merge block`. To see allies in
an effect, give a summoned wolf an owner with `execute as @e[type=wolf] run data modify entity @s Owner set from entity @p UUID`.
How soldiers use abilities shows in a skirmish of factions made `from` pack teams. To test
selected ones, wait until the soldiers have spawned (about 35 ticks), then write them to
`ForgeData.WolffsModAbilities` with `data modify`, or `NeoForgeData.WolffsModAbilities` on 1.21.1, such as
`{plantsurge:3}`. A wrong path changes nothing and gives no error the scene would notice.

To shoot at the player, summon a shot: `summon flansmodultimate:bullet <x y z> {type:"dc15ammo",Motion:[0d,0d,-2d],
fireable_gun:{info_type:"blasterdc-15a",spread:0f,speed:20f,speed_multiplier:1f,damage:4f,spread_pattern:"CUBE"}}`. Let the
last one arrive before you let go of a held ability, or it hits the player.
The height of the shot picks the hit zone: 1.2 blocks above the feet is the body, 1.7 the head. `damage` multiplies the damage of
the cartridge, so `1f` is an ordinary rifle shot. To compare armor, give the target 1000 maximum health and read `Health` before
and after. The shot hits an NPC of a skirmish the same way once it has `NoAI:1b`.
Look at effects that draw a whole figure on somebody in full pack armor too: its many layers change how bright the figure is.

**A round with bots** needs a flagpole and player spawners for each team on the map, otherwise no bot appears.
`/teams ai round current team` takes the team name in lower case.
Commands can build such a map: add it with `teams admin map add`, summon a `flansmodultimate:flagpole` per team with `UUID`, `default_owner`,
`owner`, `map` and `objects:[{id:<spawner id>}, ...]`, set `flansmod:teams_player_spawner` blocks, and give each its `object_id` and the
flagpole's UUID as `base_id` with `data merge block`. Then `teams admin round add`, `teams admin enabled true` and `teams admin start 0 force`.

## Tools and driveables for agents

PromptBridge is the edition of the bridge for real games, where an agent such as Claude builds, commands squads and
directs scenes. Both editions carry the same API, so the hooks are registered when `testbridge` or `promptbridge` is
loaded. `common/integration/AgentHooks.java` registers these in common setup, so a dedicated server has them too:

- The tool `flansmodultimate_find_content` finds content by name, pack and kind, with the ids the bridge's own tools take.
- `AgentVehicles` lets squads and scenes use every driveable under its item id, such as `flansmod:<short name>`. It
  spawns with fuel and ammunition, which its crew never uses up; the crew drives with the keys and pulls the triggers a
  player would. Ground vehicles, ships and mechas drive over open ground straight to their goal, back off when stuck,
  stop 40 blocks from an enemy in their sights and back off from one much closer. They know no paths; the NPC drivers of
  the CustomNPCs addon do.
- Planes and helicopters fly only in scenes, where the bridge moves them along their track. A squad's crew stays on the
  ground with one, and never drops bombs.

To check a tank battle, read `core_Health` and `primary_shoot_delay` of the vehicles with `data get entity`, not the
health of the crews: riders take no damage, and leave only when their vehicle is destroyed.

When adding another source or action, keep every mention of `dev.testbridge` inside these
classes, entered behind the mod list check, so a run without the
bridge never loads them. The bridge is a `compileOnly` dependency and is absent from every
other run. Add it on both versions: the API is identical, so the hook class is the same
file twice.
