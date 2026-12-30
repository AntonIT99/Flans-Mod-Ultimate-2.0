# Agent-driven Minecraft testing

Use this guide for [on-demand game testing](game-testing.md). After requested
tests or tool repairs, apply its maintenance protocol to retain verified lessons.

For optional headless multiplayer test players, see [Mineflayer](mineflayer.md).
Use real MCP-controlled clients for rendering, GUI and modded-client behavior.

For optional performance captures and agent-readable call trees, see
[spark profiling](spark.md).

[Minecraft Mod MCP](https://github.com/langyo/minecraft-mod-mcp) is an optional
development mod for inspecting and operating a running Minecraft client. It is
not included in published Flan's Mod jars or content packs. Version 0.4.21 is
pinned in `tools/minecraft-mcp`, with a locked Node dependency tree and a SHA-256
check on the downloaded mod.

## Setup and launch

Requirements: Node.js 20+, the normal Java/Gradle environment, and a
desktop capable of running Minecraft. Run from the repository root on Windows:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/setup-minecraft-mcp.ps1 -RegisterCodex
./gradlew.bat :forge-1.20.1:runClientMcp
```

The setup installs the bridge with `npm ci`, downloads the mod of each version to the ignored
`versions/<version>/build/minecraft-mcp` directory, and registers one server per version in the user's
Codex configuration. `-Versions 1.21.1` limits it to one version. Once the verified jar is prepared,
`runClientMcp` launches the client with MCP and its mapped companion; `runClient`
launches without them. Both use the version's normal game directory (`run`, or `versions/1.21.1/run`) and the same worlds.
Refresh the Gradle project to update IntelliJ launches. `-PwithMinecraftMcp` remains supported for enabling MCP on the other
client variants, including `runClient2`; `-PwithoutMinecraftMcp` suppresses MCP
entirely. An explicit request fails if setup is missing. Servers do not inherit
the client tool.
Restart the agent session after registering servers so it discovers the tools.
The game's existing process must be restarted to load the mod; setup cannot
inject it into an already running JVM.

Claude Code and other agents supporting project `.mcp.json` can use the checked-in
configuration after setup. For another MCP client, use `node` as the command and
the absolute path to `tools/minecraft-mcp/bridge.mjs` and the Minecraft version as its arguments.
No working-directory assumption is required by the bridge. On other operating
systems, use `npm ci --prefix tools/minecraft-mcp` and the Gradle wrapper, then
register that command in your agent's MCP settings.

| Version | Loader | MCP server | Primary port | `runClient2` port |
| --- | --- | --- | --- | --- |
| 1.20.1 | Forge | `minecraft_1_20_1` | 9876 | 9874 |
| 1.21.1 | NeoForge | `minecraft_1_21_1` | 9875 | 9873 |

On Forge 1.20.1, setup must prepare the jar before launching with MCP.
ModDevGradle Legacy remaps that verified jar through a `mod*` remapping
configuration attached only to the MCP client runs; adding the production
jar directly to the development classpath causes SRG-method startup errors.
The remapped jar goes on those runs' game classpath, where Forge discovers mods;
on the legacy classpath it loads as a plain library and the log reports
`mcpmod` as missing while only the companion answers.
NeoForge supplies the verified JAR to FML's mod discovery for MCP client runs. A JAR present only on the additional runtime classpath can be treated as a library: the mapped adapter starts, but the upstream control port stays closed.

Both versions may run simultaneously. The adapter verifies the expected Minecraft
MCP mod version, loader and port before every game action and never falls back to another
client. A port conflict may make the upstream mod fall back to a different port;
resolve the conflict and restart the client rather than letting an agent guess.
For a second client, launch `runClient2 -PwithMinecraftMcp` and run a separate
bridge process with `FMU_MCP_PORT` set to that version's second-client port.

## Repeatable UI preflight (mapped companion)

Use the mapped development companion for UI tests. It runs only
in MCP client runs (`runClientMcp`, or every client with `-PwithMinecraftMcp`); its
source set, metadata and resources never enter published jars. The companion binds
loopback port MCP port + 100: 9976 (9974 for `runClient2`) on 1.20.1 and 9975 (9973)
on 1.21.1. Both versions share its code. Treat the first full run after changing it as the preflight. The bridge verifies its protocol, Minecraft version, loader and PID against
the upstream mod before each request. An older running client must be restarted.
Restart the agent's MCP connection to discover newly added tools; the smoke script
starts a fresh bridge and works without restarting the agent session.

```powershell
./gradlew.bat :forge-1.20.1:runClient -PwithMinecraftMcp -PmcpTestProfile
# Once startup reaches the title screen, in another terminal:
node tools/minecraft-mcp/smoke.mjs 1.20.1 --live --fixture
```

The optional profile uses `mcp-test` in the version's game directory (`mcp-test-2` for the second client,
`single-module/<module>/mcp-test` for a [single-pack client](game-testing.md#testing-one-content-pack), which has no `fixture_editor`),
a 1280×800 initial window and respects the player's saved GUI scale. Override
the initial size with `-PmcpWidth=1920 -PmcpHeight=1080` when testing larger layouts.
`fixture_world` disables pause-on-focus-loss in this isolated profile and creates or reopens the fixed
`mcp-ui-fixture` flat creative world there. `fixture_editor` reuses a tagged NPC,
equips the player with the required CustomNPCs wand, establishes the server's
editing NPC and opens the real Wolff's Mod editor. Fixture operations require
control mode and the isolated profile. They preserve fixture edits between runs;
they do not reset NPC settings or delete saves.

A new profile first shows Minecraft's accessibility welcome screen: enter control mode and click
Continue once. After a scene of your own in the fixture world, move the player back near the tagged
fixture NPC and remove your entities, or `fixture_editor` reports that the NPC did not reach the client.

The live preflight requires the title screen. It checks readable widgets, enters
control mode, opens Options and returns using observed widgets, rejects an old
snapshot, validates PNG dimensions against the framebuffer and checks for a
uniform image. With `--fixture`, it also opens the world and editor, waits for
enabled controls, checks Behaviour → Tactics → Survival and Movement limits,
then saves and quits to title so the test can run again. It accepts the remembered
hub selection on repeat runs. Control mode is released in `finally`, including
after a failed check. Without `--fixture`, no world is opened.

For a client startup log audit that includes recipe and advancement loading,
open **Singleplayer → Create New World** and wait for the world setup screen.
This loads the default datapacks. Cancel from setup to return without creating a save.
Reopening the fixture world also loads them, but that world remembers registry ids: after
renaming short names, Forge's "did not get ID it asked for" and "unidentified mapping"
lines are expected there, not content errors. Compare counts with an earlier log of the
same profile, and check that the earlier session reached the title screen cleanly.

Use these tools for subsequent tests:

- `ui_state`: current screen, unique widget paths, labels and translation keys,
  enabled/visible state, GUI/framebuffer dimensions and a snapshot revision.
- `ui_click`: requires that revision (`snapshot`), the widget path (`widget`) and the
  current screen (`expected_screen`); waits
  for `result_screen` within a bounded timeout. For edits within the same screen,
  poll `ui_state` for the expected control or value as well.
- `ui_press`: presses a position in GUI coordinates, for what `ui_state` does not
  list: rows of Custom NPCs' lists (the first lies below the search box), its text
  fields and the tabs above its editor, and the tabs of the creative inventory.
  `shift: true` makes it a Shift-click. `press_key` with Shift does not: screens ask the window whether the key is down.
- `ui_tooltip`: focuses a widget as the Tab key does, so that the next `ui_capture` shows its tooltip. A list scrolls to a
  focused row, so call it before `ui_click` on an option that is out of view, such as in the settings screens.
- `ui_hover`: rests the pointer at a position in GUI coordinates, for the tooltips of items, slots and drawn controls.
  It rests in the middle of the window otherwise, since injected clicks do not move it; hover at the edge to clear a tooltip.
- `ui_type`: types into the field focused with `ui_press` and returns how many characters it took. The upstream
  `type_text` and `paste_text` do not reach plain text fields; `press_key` with `BACKSPACE` clears them.
- `ui_capture`: captures the complete framebuffer with dimensions and sampled
  color count. Files must be PNGs directly inside
  `versions/<version>/build/minecraft-mcp/captures`.
  `shift: true` draws the open screen with Shift held, for tooltips that show more then.
  Open the returned image for actual visual verification; these diagnostics alone
  do not prove correct layout or rendering.
- `ui_close`: calls the observed screen's mapped close/save handler and verifies
  the resulting screen. It avoids upstream Escape injection reporting success
  while a text field or custom GUI keeps the editor open. Custom NPCs
  leaves its screens by grabbing the mouse, which fails while the game window is in
  the background; `ui_close` completes that step.

- `run_command`: sends a slash command as the fixture player. Its feedback arrives in chat, so read
  it from the profile's `logs/latest.log` (`[CHAT]` lines). Use it instead of upstream
  `execute_command`.
- `mouse_button`: holds (`down` true) or releases the `left` or `right` button in game, for aiming and automatic
  fire. It works without focus and on a client on another PC. Release every held button. Aiming toggles by default,
  so a short press switches it. It does not swing a melee weapon: use `hold_key` with `key.attack` for that, and check that the target lost health.
- `hold_key`: holds or releases a key binding by its name in game: `key.sneak` to sneak, `key.forward` to walk,
  `key.attack` to punch. Opening a screen releases it. Release every held key.
  Hold `key.jump` to fly a jetpack in survival mode, and press and release `key.togglePerspective` for third person
  when `press_key` with `F5` does nothing.
- `turn_view`: turns the view by degrees the way the mouse does. Use it in the seat of a driveable, whose aim
  `set_view_angle` and `look_delta` do not change although they report success.
- `flan_explode`: detonates a shootable type's explosion at a world point on the server, with no
  thrower or fuse. Type ids are the lowercase short name (`44_satchelcharge`).
- `interact_entity`: has the fixture player interact, on the server, with the nearest entity of a
  registry id within 16 blocks, optionally sneaking; `tag` picks one of several by its scoreboard tag. Assert the outcome from entity data.

Prefer structured state polling for progress; take screenshots at visual
checkpoints or on failure. After one failed capture and one recovery attempt,
diagnose the client log, window state and adapter identity before retrying.
Do not repeat ambiguous menu clicks. A startup warning/error screen is a failed
preflight to investigate, rather than a control to dismiss automatically.

If newly registered tools are unavailable in the current agent session, use
the smoke script or POST `{"cmd":"ui_state"}` to
`http://127.0.0.1:<MCP port + 100>/api/cmd` (9976 on 1.20.1, 9975 on 1.21.1). Verify both `/api/status` responses and matching
PIDs first. Companion input such as `run_command` needs control mode, which the upstream port
enters: POST `{"cmd":"enter_control_mode"}` (and `exit_control_mode` afterwards) to
`http://127.0.0.1:<MCP port>/api/cmd`. `FMU_MCP_UI_PORT` overrides the companion port for bridge mock tests;
normal second-client use derives it from `FMU_MCP_PORT + 100`.

## Agent workflow

1. Read this guide when the user requests in-game UI, rendering or gameplay
   validation. Use the checkout's Gradle launcher so the current sources and packs
   are loaded. The adapter deliberately omits upstream account, installation and
   launcher tools, which would start a separate game environment.
2. Call `get_minecraft_status` on the matching server. Check MCP mod version, loader, port
   and PID before proceeding. An offline error is expected until the game starts.
3. With the mapped companion, prefer `ui_state`, `ui_click` and `ui_capture` above. Otherwise,
   inspect with `get_screen_buttons`, `enumerate_widgets`, `get_player_info` and
   `get_world_info`. Use `screenshot_to_file` with an absolute path under this
   checkout's `build` directory and open the returned image with your image tool.
   Some custom Flan GUIs draw controls manually, so widget enumeration may be
   incomplete; use screenshots and coordinates for those controls. In these dev
   environments, upstream button labels may also be blank, IDs may all be zero,
   and widgets may appear twice. Prefer observed indexes or coordinates to IDs.
4. For interactive tests, call `enter_control_mode` directly on the matching
   MCP server and verify that the result contains `"control_mode": true`.
   No manual overlay click or user handoff is required by the pinned mod version;
   direct takeover was verified on both Forge 1.20.1 and NeoForge 1.21.1. The
   upstream tool description and its "ESC > MCP Take Over" error hint are stale;
   the adapter corrects the tool description. If input reports "not in control
   mode", call `enter_control_mode` and check its result before retrying input.
   Report an actual takeover error instead of assuming that a click is needed.
   Inspection is available without taking control. `mcp.background_input=true`
   keeps injected input inside Minecraft rather than moving or confining the
   Windows desktop cursor.
5. Test in a disposable development world. Use `run_command` (`execute_command` on Forge 1.20.1) to arrange items,
   entities and game mode when useful, then exercise the actual input flow with
   `press_key`, `click`, `use_item`, and the configured mod key bindings. Capture
   the relevant before/after state and check the active profile's `logs/latest.log`
   for errors (`run/mcp-test/logs/latest.log` for the isolated primary client).
6. Finish with `exit_control_mode`. Stop only game processes you started for the
   task; do not kill an existing user's client.

Screenshots and client state are evidence of visible behavior. They do not prove
server authority, multiplayer synchronization, exact weapon timing or vehicle
part HP. Keep relevant unit/GameTests and dedicated-server checks for those.

The upstream status `version` field is the MCP mod version (0.4.21), not the
Minecraft version. The adapter adds `configuredMinecraftVersion` from this
checkout's target file; this is configuration, not a runtime version probe.

## Tested recovery lessons

These lessons were verified with the Forge 1.20.1 mapped companion; upstream
and other-version limitations still require their own checks.

| Failure or misleading observation | Recovery and verification |
| --- | --- |
| Setup piped through `tail` or another filter never returns | The Gradle daemon that `prepareMinecraftMcp` starts inherits the pipe and keeps it open. Run setup unpiped, then check that the version's `build/minecraft-mcp` holds the verified jar instead of waiting for the shell. |
| Offline status while Gradle is still starting Minecraft | Poll the pinned status endpoint and active log with a deadline. Run live preflight after the title screen is ready; investigate startup errors instead of treating them as gameplay failures. |
| A script waits forever for `TitleScreen` | The first start in a game directory, such as a fresh slot on another PC, shows `AccessibilityOnboardingScreen` instead. Accept both; `fixture_world` opens the world from either. |
| The client answers on the upstream port but the companion times out for good right after `fixture_world`, and the log stops at "Starting integrated minecraft server" | The world was opened while the loading screen was still up, which locks up 1.21.1. Call `fixture_world` once, a few seconds after `ui_state` names one of the two start screens, not in a retry loop, and send commands only when the player is in the world. |
| A bolt or rocket is gone between two captures | Request `ui_capture` from several threads, about 0.05 s apart, instead of waiting for each answer. Let an NPC shoot past a camera at its side: summon its target when the captures start, and keep turning it to the target with `/tp` until it has noticed it. |
| The loader warns that `mcpDev` has no valid resource pack info | Keep `versions/<version>/src/mcpDev/resources/pack.mcmeta` with that version's pack format. Restart the owned client and verify the warning is gone; do not merely dismiss it. |
| `press_key key.keyboard.escape` opens the inventory instead | Pass `ESCAPE` to close a screen. A press reaches the open screen twice, so it also closes the screen it returns to; close a nested screen with `ui_close`. In game it does not open the pause menu, number keys may apply late, and the `F3,T` hotkey is not delivered: hold items with `/item replace entity @s weapon.mainhand with ...` and stop an owned disposable client through its Gradle task. |
| A sneaking player still counts as standing | `press_key` only taps a key, also with `toggleCrouch` on. Hold `key.sneak` with `hold_key` instead. |
| A player class needs a look without a map, teams and a round | `/tryclass <class shortname>` puts on its armor and hands out its items, `/tryclass list <pack>` names the classes, and `/data get entity @s Inventory` lists what arrived. Clean up with `/tryclass clear` and `/tryteam clear`. |
| Automatic fire or a melee hold cannot be tested, since `press_key` and `click` only tap | Use `mouse_button`. It fires guns, but a melee weapon such as the electrostaff does not swing: strike with `hold_key` `key.attack`. For a client without the companion, on this PC only, post `WM_LBUTTONDOWN` and later `WM_LBUTTONUP` (`WM_RBUTTONDOWN`/`UP` to aim) with `PostMessage` to the one visible `GLFW` window of the client's own PID from the status endpoint; it needs no focus. For vanilla attacks, hit a pig first as a control: with both versions running in the background, the 1.21.1 client took these messages and the 1.20.1 client ignored them. The server side of a player hit can still be checked there with `/damage <target> 1 minecraft:player_attack by @s`. Read the rounds before and after a timed hold to get the fire rate, and only after the reload has finished. |
| A gun does not aim, or fires only sometimes, on a quick `mouse_button` press and release | Hold the button for about 200 ms; aiming takes another second to settle before the picture. |
| Lettering on a held gun or grenade reads mirrored in third person | Not a texture fault: the mod keeps the mirrored third-person frame of 1.7.10 (`LegacyHeldItemFrames.thirdPerson`). Judge lettering in first person. |
| A sound has to be shown to play, and the log has no line for it | Open F3 and compare the first number of `Sounds:` before and during the shot, or play the sound alone with `/playsound <id> player @s` and capture within about 0.2 s. This shows that the file loads and plays, not how it sounds. |
| The mouse wheel does nothing: `scroll` and `scroll_at` report success, but no list moves | Seen on both versions, in the vanilla creative inventory too, so it says nothing about the tested screen. For a list of widgets, such as the settings, focus the wanted one with `ui_tooltip`. Elsewhere press the scroll bar with `ui_press`, or drag it as in the row on `mouse_drag` where a press does not move it, as in the creative inventory. Report the wheel itself as untested. |
| A rule for players without rights has to be shown in singleplayer | Create the world with cheats off and arrange it after **Open to LAN** with cheats on; those rights end when the world is reopened. Command blocks that read a `trigger` objective still kill, give or change the game mode then, since `/trigger` needs no rights. |
| A held gun blocks the view while aiming | Try offsets live with `/flansdebug aimoffset <x> <y> <z>` and `clear`, then write the result to `animAimOffset` in its definition. |
| Reopening the fixture world stops at a black or empty screen | The game asks for confirmation the second time: `ConfirmScreen` with **Proceed** on 1.20.1, `BackupConfirmScreen` on 1.21.1. Accept it for the fixture world before sending chat commands, which replace the screen. |
| The fixture world stops at `DatapackLoadFailureScreen` | A pack that is missing in this working tree gave the world a dimension; the log names it after `Failed to get element`. Leave the shared fixture alone and create a flat world of your own through the title screen. |
| `mouse_drag` reports success, but nothing in the screen is dragged | It presses, moves and releases within one frame, which the game does not pass on as a drag. Rest the pointer with `ui_hover`, hold with `mouse_button`, move it in several `ui_hover` steps and release. |
| Upstream labels are blank or widget IDs repeat | Use mapped `ui_state` labels, translation keys and snapshot/widget references. Do not guess from a stale button index. |
| A menu action returns success but the expected page is absent | Use `ui_click` with a resulting screen, plus widget/value assertions for changes within `GuiWolffsMod`. Refresh state after changes; old snapshots are deliberately rejected. |
| NPC editor opens with every control disabled | The fixture needs the server's editing NPC and the CustomNPCs wand in hand. `fixture_editor` supplies both; wait for enabled hub controls before testing. |
| A repeated run times out waiting for Movement to become enabled | The editor remembers its selected hub; the selected tab is disabled by design. Accept an already selected hub and assert its page controls instead of clicking it again. |
| Upstream `close_screen` reports success while the editor stays open | Use mapped `ui_close`; its `onClose` path runs close/save hooks. Assert the resulting screen before continuing cleanup. |
| The CNPCPlus-Fix cloner shows entries but synthetic pointer input leaves Copy disabled | Exit MCP control mode and use native input in the test window. Verify that the row is highlighted and Copy is enabled. Re-enter MCP control mode before resuming bridge input. |
| A reopened flat fixture prompts for the Apocalypse dimension | `fixture_world` records “without Apocalypse” for its fixed disposable world before loading it. Do not apply this fixture policy to a user's world. |
| The background test pauses immediately after joining | The isolated fixture disables `pauseOnLostFocus`. Verify the world advances without repeatedly dismissing Pause. Keep the window restored for capture. |
| Controls look unlike the player's setup | Respect saved GUI scale and report actual window/framebuffer sizes. This session used scale 4 at 3440×1351; that is evidence for that layout, not a universal default. |
| Checking boarding and departure with two clients | Set both test players to survival before boarding. Have them join while the vehicle is already secured, then release it with both aboard. Compare vehicle position and seat occupants on the driver client, passenger client and server after driving away. Server movement alone can hide a driver prediction failure. |
| Upstream `execute_command` answers "no command method found"; on 1.21.1 Enter injected into the chat screen also sends nothing | Use mapped `run_command`. Confirm the command's own feedback line in the log rather than the tool's acknowledgement. |
| A player without command permission has to be tested, but the fixture world allows commands | Create a world with cheats off in the menu, use "Open to LAN" with cheats on to arrange the scene with `run_command`, then save, quit and reopen the world. The permission ends with the LAN session; a refused `/give` in the log confirms it. |
| Port 9876 or 9875 answers although your client is not up yet | It may be another session's game, forwarded from another PC. Compare the PID that listens on the port with your own process before sending input, and start `runClient2` with its own ports if it is not yours. |
| The game keeps running after its background task was stopped, and every other Gradle run waits for it | Stopping the shell does not end the client. Look up the PID that listens on your MCP port, check that it is the client you started, end that process and confirm that the port is closed. |
| A driveable has to be damaged for a test | `/data merge` on a part's health and vanilla TNT do nothing. Use `flan_explode` beside the part, or a gun, and compare `/data get entity ... <part>_Health` before and after. |
| Upstream `get_player_info` returns invalid JSON on a system locale with decimal commas | Read player state with `/data get entity @s ...` through `run_command`, or take single values such as `health` from the reply with a regular expression. |
| A value read from the streamed log of a second-PC job is old or missing right after the action | The stream lags by about two seconds. Read the player's health from `get_player_info`, and other results from the log only after a pause. |
| Summoned monsters vanish from the fixture world | It can be on Peaceful: send `/difficulty normal` first. |
| The guard or parry of a melee weapon needs a repeatable hit | Hold `mouse_button` right and send `/damage @s 10 minecraft:mob_attack by <mob>` with a `NoAI` mob in front of the player, in survival mode. Right after raising it tests the parry, after about 0.6 s the plain guard. |
| A stopping distance or speed curve read with repeated `/data get` comes out too short | The answers reach the log late. Let a repeating command block record every tick (`data modify storage test:run x append from entity @e[tag=b,limit=1] Pos[0]`) and read the storage once at the end. Keep each run below 128 ticks, since longer lists are cut off in chat. |
| A summoned Flan entity vanishes, or a helper reports an unknown type | Content ids are lowercase: `/summon flansmodultimate:vehicle x y z {driveable_type:"44_m4sherman"}`, `{type:"skyshield"}` for `aa_gun`, and items as `flansmod:<lowercase short name>`. |
| Turning the view of a mounted player with `/tp` dismounts them | Use `set_view_angle`, and `press_key` with `F5` for the third-person views. `/data get entity @s Pos` gives a passenger the position of its vehicle, so judge where they sit from a capture. |
| A rule about who may board a seat seems to fail with `/ride` | `/ride <entity> mount <seat>` forces the rider in past every seat rule. Use `interact_entity` on `flansmodultimate:driveable_seat` next to the seat instead. |
| A player has to be hit by a bullet without a second shooter | `/summon flansmodultimate:bullet x y z {type:"<bullet>",Motion:[0d,-2d,0d],fireable_gun:{info_type:"<gun>",spread:0f,speed:20f,speed_multiplier:1f,damage:1f,spread_pattern:"CUBE"}}` three blocks above them, in survival mode. |
| A pose or posture of a manning NPC needs a look, but combat is slow to set up | Summon a `customnpcs:customnpc` with a tag and seat it with `/ride <npc> mount <entity>`, then capture it from the side. Use GameTests for whether it mans and fires by itself. |
| Using an item on a block does nothing | Capture the crosshair first: from two blocks away, the top of a full block needs a pitch of about 17 degrees; 27 degrees already hits its side. |
| An injected right-click neither mounts nor secures a large driveable | Use `interact_entity`, then read the entity's data (`deck_tie_down` for a secured driveable). |
| Arranging and measuring a Sable structure without Aeronautics | `/sable assemble area <from> <to>` turns placed blocks into a structure, `/sable info @e` prints position, orientation, mass and velocities, `/sable teleport @e <x y z> <yaw> <pitch>` moves and turns it, and `/sable remove @e` clears the scene. An unsupported structure falls; a beam balanced on a single world block shows loads as tilt. |
| Separating a push from a centre-of-mass shift after a blast | The reported position is the centre of mass, which moves when blocks are lost. Read velocity instead, on a structure in free fall so ground friction cannot hide it, and compare with an undisturbed drop. Obsidian isolates the push from block loss. |
| Placing an entity in a structure's own grid | Sable moves ordinary entities, and emplacements assembled along with their blocks, out to world coordinates. To put one in the grid, secure a driveable on the deck, read `support` from its `deck_tie_down` data for a grid address, and summon at an offset from it. |
| Measuring a throw from a Sable deck | Confirm that Sable tracks the thrower on the intended structure at release. Compare launch velocity against the same throw from stationary ground, then repeat away from the rotation center. A player standing on terrain underneath a deck can appear grounded in both cases. |
| Checking a passenger exit on a moving Sable deck | Grounded state alone can also mean the terrain below the deck. Compare feet height with the transformed deck surface at dismount and one server tick later. Compare client and server positions again once the deck settles. |
| Large opaque polygons obscure a vehicle | Hold the camera and vehicle fixed and capture cache on/off/on. In the Sable + Veil fixture, the active rigid shader read `PartPalette` at binding 0 while the renderer supplied binding 7. Restoring the shader binding recovered the image with caching enabled. Check the active program after initial shader upload and again after F3+T with caching enabled. |
| A screenshot saves but is cropped, black or stale | Prefer mapped `ui_capture`, check dimensions and image diagnostics, then open the image. After one failed capture and one recovery, diagnose before retrying; use the native fallback below only when needed. |
| The Forge 1.20.1 test client crashes in `glfw.dll` while switching between live Minecraft windows | Finish and close the other disposable client. Relaunch the Forge fixture, release MCP control in the world, and complete native input with only the Forge fixture open. |
| A Git Bash helper passes `/time set noon` to the game as `C:/Program Files/Git/time set noon` | MSYS rewrites arguments that start with a slash. Export `MSYS_NO_PATHCONV=1` and `MSYS2_ARG_CONV_EXCL="*"` before a script that takes chat commands as arguments, and confirm the `[CHAT]` reply. |
| `/give` reports an unknown item for a content-pack item | Pack items register under `flansmod:<short name in lower case>`, not `flansmodultimate:`; entity types such as `flansmodultimate:plane` keep the mod's own namespace. |
| `use_item` with an item that opens a screen crashes the client with a `ConcurrentModificationException` | The upstream tool opens the screen outside the game thread. Right-click with `mouse_button` instead, pressing and releasing at once. |
| `click` in an inventory misses the slot, or drops the held item | It takes GUI coordinates, not framebuffer pixels. For a slot use `ui_press`; for a right click rest the pointer there with `ui_hover`, then press and release `mouse_button` `right`. Assert with `/data get entity @s Inventory`. |
| Clicks in the world stop doing anything halfway through a script | A screen is open and takes them, while commands still work. Check that `ui_state` reports `InGame` before every click in the world, and close a screen with `ui_close`, giving `snapshot`, `expected_screen` and `result_screen`. |
| Every `execute if block ... run say yes_1` check passes, even a wrong one | A command with a mistake, such as a block without its `flansmod:` namespace, is printed into the log whole, `yes_1` included. Search for the player's reply `] yes_1`, ask the opposite as well, and let one check fail on purpose. |
| Commands work, but no feedback appears in the chat or the log | An earlier test left `sendCommandFeedback` off in the reused world. Switch it on for the test and restore it afterwards. |
| `use_item` with a driveable item places nothing, or seats the player instead | Placement needs free ground under the crosshair: look down about 50 degrees, wait a second or two after the teleport, and check with `/execute if entity @e[type=flansmodultimate:plane]`. `/tp` moves a driveable without its `driveable_seat` and `driveable_wheel` entities, and a click near such orphans enters one: kill them before placing again. |
| A config value edited in `run/mcp-test/config` has no effect on the running client | The config watcher only notices a file rewritten in place; `sed -i` and editors that replace the file are missed. Open it `r+b`, write and truncate, then confirm "changed, sending notifies" for that file in `logs/debug.log`. |
| A scene needs an aircraft held in flight beyond the loaded chunks | `/forceload` the target chunks, tag the plane, and teleport it there every tick from a repeating command block (`/setblock ... minecraft:repeating_command_block{auto:1b,Command:"tp @e[tag=...] x y z"}`), with `/gamerule commandBlockOutput false` to keep chat out of captures. Check that the entity still exists beside every capture, and remove the block and the forced chunks afterwards. |
| The launch fails with "has mods that were not found" for a pack source set, or a running client dies with `NoClassDefFoundError` for a mod class | Another session built in the same checkout and replaced the class and resource outputs. Launch through the coordinator so builds queue: `scripts/run-validation.ps1 -Task '<name>' -WaitSeconds 2400 -TimeoutSeconds 2400 Gradle :forge-1.20.1:runClient -PwithMinecraftMcp -PmcpTestProfile` in the background, without `--console=plain`; stop it when done, since it holds the queue. `JAVA_TOOL_OPTIONS` set for that command reaches the game's JVM. |
| A plane teleported to a far position is gone, or a command block set earlier is missing after a restart | An entity moved into a chunk that is not loaded yet stops ticking and no selector finds it: `/forceload` first and check `/forceload query x z`. A client stopped through its task does not save the fixture world, so place command blocks and forced chunks again in every run. |
| A zombie or other plain mob floats above a driveable's seat | Only players and player-shaped NPCs get the seat's riding offset of -0.5 blocks (`Seat.getPassengerRidingOffset`). Judge the seat height with those, or subtract half a block. |
| A walking pose is wanted, but the NPC stands still or leaves the picture | Let two repeating command blocks move the NPC and the spectating player by the same step every tick, and capture a few frames in a row. |
| Something drawn through the vanilla pipeline beyond the loaded chunks is missing with Distant Horizons (`-PwithDistantHorizons`) | Distant Horizons 3.3 replaces every vanilla pixel beyond its fade distance with what it drew there itself, a hill or one of its clouds, in a pass at `AFTER_LEVEL`; drawing later in the level does not survive it. Its clouds, about 192 blocks up, also hide what lies behind them. Only what goes into its own pass or its box renderer is shown out there. No shader mod is in the dev runs, so shader-pack behaviour cannot be checked without adding one. |
| A shape on the far terrain is only a few pixels wide in a capture | Stop the client, set `renderDistance:2` in `run/mcp-test/options.txt` and start it again: the far terrain then begins 32 blocks out, and a tank 80 blocks away is some 60 pixels wide. Keep at least 70 blocks, as the mod draws shapes within 64 itself. Put the value back afterwards. To compare pictures with shapes in one run, rewrite `distantHorizonsImpostors` in place; `false` sends every far driveable down the box path a shader pack gets. |
| A driveable beyond the loaded chunks is drawn by nobody, and it is unclear whether the client still tracks it | Open the debug screen with `press_key` `F3` and read `E: drawn/known`: driveables are tracked up to `driveableTrackingRange`, far past a small render distance, and one the client knows is drawn from the entity, not from server reports. `LevelRenderer.isChunkCompiled` wraps around the built sections, so ask it only about positions within the render distance. Wait about 12 seconds after the last chat command before a capture, or its lines dim the picture. |
| A brown cross sits over a distant object in a capture | It is the crosshair, drawn inverted against the sky. Aim a few degrees off the object and crop about where it should be. |
| Restarting cannot open the previous redirected log file | Use a distinct log filename while the previous launcher still owns its file. Stop only identified processes you started. |

The final reused-world NPC editor smoke passed twice consecutively in about
6–7 seconds per run on this machine, after startup. Treat this as a local
baseline, not a performance threshold for other hardware or scenarios.
The lessons above belong here rather than being copied into each testing skill.

## Screenshot limitations and native fallback

Use mapped capture first. For upstream capture,
keep the game window restored, even when it is behind other apps. In testing,
a minimized 1.21.1 window produced a black MCP screenshot. Restoring it enabled
capture, but the upstream image could still be cropped to stale/default dimensions.
Always inspect the actual image; a successful file save does not prove that it
captured the complete scene. For reliable visual verification on this Windows
machine, use the available Computer Use skill/plugin to select the Minecraft
window and capture its state. Select the exact version's window, restore it if
minimized, and refresh before input. This native capture was verified on 1.21.1.

When testing with two graphical clients, disable pause on lost focus in the isolated shooter profile. Check the active screen and verify a shot or ammo delta after sending fire input.
Agents without that capability should report the visual limitation rather than
claiming that a black/cropped screenshot validates rendering.

## Diagnostics and fallback without MCP tools

```powershell
Invoke-RestMethod http://127.0.0.1:9876/api/status # 9875 for 1.21.1
node tools/minecraft-mcp/smoke.mjs 1.20.1
node tools/minecraft-mcp/smoke.mjs 1.20.1 --live
```

The first smoke check validates MCP initialization, tool schemas, offline errors,
wrong-environment and companion PID rejection, command routing, stale references
and failed transition reporting using local mock HTTP servers. `--live` runs the
mapped UI preflight described above through the actual MCP transport. Use
`FMU_MCP_PORT` for a second-client test.

If the agent cannot load an MCP server until its next session, it can use the
mod's loopback HTTP API directly. Verify `/api/status` against the table first,
then POST `/api/cmd` with a JSON body such as
`{"cmd":"get_screen_buttons"}` or
`{"cmd":"screenshot_to_file","path":"C:/absolute/checkout/build/mcp.png"}`.
Parameters are top-level fields, not nested under `params`. `/api/events` is a
debug SSE stream, not an MCP transport. The normal MCP entry point is the Node
stdio bridge. Do not expose the HTTP port to the network.

An occupied port, missing Node dependencies, an old game JVM, or the wrong Java
installation are the first things to check after a connection/startup failure.
Re-run setup after `gradlew clean`; downloads are cached only under `versions/<version>/build`.
When updating the upstream version, update both versions in `tools/targets.json` with their release
SHA-256 hashes, `package.json`/lockfiles, and repeat mock and live smoke checks.
