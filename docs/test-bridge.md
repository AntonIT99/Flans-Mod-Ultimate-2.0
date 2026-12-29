# Driving a client with the Test Bridge

The Test Bridge is a client-side development mod that answers HTTP on loopback, so a
script or an agent can run commands, load a world, read game state and take
screenshots without touching the keyboard. It lives in its own repository,
`Minecraft-Test-Bridge`, with a module per Minecraft version: `forge-1.20.1`, published as
`dev.testbridge:testbridge-1.20.1`, and `neoforge-1.21.1`, published as `dev.testbridge:testbridge`.

The two versions are the same tool: the same endpoints, the same JSON shapes, the same
item ids in a command. A script written against one drives the other unchanged, which is
the point of keeping both.

Use it when the scenario is scripted: arrange a scene with commands, assert on
structured state, capture a frame. Use [Minecraft MCP](minecraft-mcp.md) instead when
the test needs the UI itself - widget references, clicks, typing into an editor - which
the bridge deliberately does not offer.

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
./gradlew :forge-1.20.1:runClientBridge
./gradlew :neoforge-1.21.1:runClientBridge
```

The run uses its own game directory and listens on 127.0.0.1: `run/bridge` and port 9876 for 1.20.1,
`versions/1.21.1/run/bridge` and port 9877 for 1.21.1.
`-PbridgePort=` changes the port, `-PbridgeToken=` requires a shared secret.

Poll `GET /health` until `clientReady` is true. It turns true once the game loop has
ticked, which is later than the socket opening - a client that is still loading mods
already answers `/health`.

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
| `/world`, `/leave` | POST | Create or open, and leave, a single-player world. `/world` answers before the player exists: poll `/state` until `player` is set before sending `/command`. If `client.screen` stays on `ApocalypseWorldChoiceScreen` or `ConfirmScreen`, answer it with `flansmodultimate.press_button` (`Create Without the Apocalypse` or `Keep This World Without It`, then `Proceed`) |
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

**Hold a mouse button with a posted window message.** Aiming, firing and throwing a grenade need a held
button, which the bridge cannot give. Post it to the client's window as "Tested recovery lessons" in
`minecraft-mcp.md` describes, with the PID that listens on the bridge port. A grenade leaves the hand when
the button is released, and a scope with variable zoom starts at its highest zoom, so test the zoom-out key.

**Press a key with posted messages too.** `WM_KEYDOWN` and later `WM_KEYUP`, with the key's scan code in bits 16 to 23
of `lParam`, reach both versions without focus: hold Space to jump or fly, tap E to open the inventory for `/input`
clicks, tap Esc to close it. Release every held key, also after a failed script, or the next scene starts with it down.
A client on another PC takes no posted messages: use `runClientMcp -PmcpTestProfile` and `hold_key` there. Do not add that
profile to `runClientBridge`: both set the window size, and the client stops at the start.
A posted `WM_MOUSEMOVE` does not move the pointer, so an item tooltip needs the [Minecraft MCP](minecraft-mcp.md).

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

**Test a content pack in a throwaway worktree next to the main checkout.** Clone the pack from its folder under
`src/` with `git clone -c core.longpaths=true`. Below `.gradle/` the paths of large packs become too long for Windows,
and the checkout stops with `Filename too long`.

**Set `gamerule doImmediateRespawn true` before a scene that can kill the player.** On the death screen the
bridge still answers, but shots and entities stand still, so later results mean nothing.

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
`flansmodultimate.use_item` right-clicks with the held item into the air, for items that open a screen. Do not use the
`use_item` of the Minecraft MCP for them: it calls the game from another thread, which can crash the client.
Teleport old mobs away before you kill them, or their death smoke is in the picture.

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
