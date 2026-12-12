# Driving a client with the Test Bridge

The Test Bridge is a client-side development mod that answers HTTP on loopback, so a
script or an agent can run commands, load a world, read game state and take
screenshots without touching the keyboard. It lives in its own repository,
`Minecraft-Test-Bridge`, with a branch per Minecraft version; this checkout uses
the Forge 1.20.1 branch, `1.20.1-forge`, published as
`dev.testbridge:testbridge-1.20.1`.

The two versions are the same tool: the same endpoints, the same JSON shapes, the same
item ids in a command. A script written against one drives the other unchanged, which is
the point of keeping both.

Use it when the scenario is scripted: arrange a scene with commands, assert on
structured state, capture a frame. Use [Minecraft MCP](minecraft-mcp.md) instead when
the test needs the UI itself - widget references, clicks, typing into an editor - which
the bridge deliberately does not offer.

## Prerequisites

The bridge is published to the local Maven repository from its own worktree:

```powershell
cd ../Minecraft-Test-Bridge-1.20.1
./gradlew install
```

`test_bridge_version` in `gradle.properties` pins the version this project compiles
and runs against. `scripts/test-bridge.gradle` adds it to exactly one run; no other
run of this project can load it, and the mod opens no socket unless that run sets
`testbridge.port`.

## Running

```powershell
./gradlew runClientBridge
```

The run uses its own game directory, `run/bridge`, and listens on 127.0.0.1:9876.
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
| `/wait` | POST | Advance a known number of client ticks |
| `/world`, `/leave` | POST | Create or open, and leave, a single-player world |
| `/quit` | POST | End the run, leaving the world first so it saves |

Wait in ticks, not seconds: `POST /wait?ticks=40` is what makes a screenshot
reproducible on a cold and a warm run alike. A 200 from `/command` means the command
was sent, not that it did anything - assert the effect with `/state`.

## What a scenario must arrange itself

**Item ids use the `flansmod` namespace, not the mod id.** A gun whose definition reads
`ShortName ak47` is `flansmod:ak47`; `give @s flansmodultimate:ak47` answers
`Unknown item`. The namespace is `FlansMod.FLANSMOD_ID`, which every content-pack
registry in `FlansModRegistries` uses. This holds on both versions.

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

## Reporting this mod's own state

The bridge's real value is `TestBridge.registerStateSource(...)`: the mod reports what
its own code actually applied - the recoil a gun computed, the fog a renderer used this
frame - and a question of "does this look right?" becomes a number a script compares.
Nothing in this project registers one yet.

When adding one, keep every mention of `dev.testbridge` inside a single class entered
behind `ModList.get().isLoaded("testbridge")`, so a run without the bridge never loads
it. The bridge is a `compileOnly` dependency and is absent from every other run. Add it
on both versions: the API is identical, so the hook class is the same file twice.
