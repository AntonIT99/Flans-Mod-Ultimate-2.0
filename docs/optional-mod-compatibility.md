# Optional external mod compatibility

Flan's Mod Ultimate includes the following integrations on **Forge 1.20.1** and
**NeoForge 1.21.1**. Install external mods separately, using files for your Minecraft
version and loader. The table describes explicit compatibility code in these versions;
it does not certify every external mod release, shader pack or combination of mods.

| External mod | Forge 1.20.1 | NeoForge 1.21.1 | Compatibility feature | Project links |
| --- | --- | --- | --- | --- |
| Embeddium | Yes | Yes | Sends Flan model vertices through the renderer's bulk vertex API when supported, falling back to ordinary vertex submission when necessary. | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/embeddium), [source](https://github.com/FiniteReality/embeddium) |
| Sodium | — | Yes | Uses Sodium's bulk vertex API for Flan models. | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/sodium), [source](https://github.com/CaffeineMC/sodium) |
| Oculus | Yes | — | Detects active shader packs and shadow passes so Flan rendering uses compatible paths. | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/oculus), [source](https://github.com/Asek3/Oculus) |
| Iris Shaders | — | Yes | Detects active shader packs and shadow passes, with compatible vertex submission and rendering fallbacks. | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/irisshaders), [source](https://github.com/IrisShaders/Iris) |
| Entity Culling | Yes | Yes | Automatically exempts relevant Flan entities from tick culling to keep movement, sounds and effects updating; bullets and aircraft are also exempt from visibility culling. | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/entityculling), [source](https://github.com/tr7zw/EntityCulling) |
| Distant Horizons | Yes | Yes | Adds approximate far-terrain rangefinding, distant driveable contact shapes and distant explosion cues. Requires DH API 5.1 or newer; see [requirements and server limits](https://github.com/AntonIT99/Flans-Mod-Ultimate-2.0/wiki/Distant-Horizons-Integration). | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/distant-horizons), [source](https://gitlab.com/distant-horizons-team/distant-horizons) |
| Sable | — | Yes | Gunfire, explosions, vehicles, aircraft, deployable guns and team spawners work on moving block structures, and act on them in turn; see [Sable moving structures](#sable-moving-structures). | [Modrinth](https://modrinth.com/mod/sable) |
| Tracks & Rivets | Yes | Yes | Its tanks and Flan's vehicles damage each other, each by its own armour: Flan rounds meet the tanks plate by plate, and its shells, bullets and high-explosive bursts strike driveables. Lock-on weapons treat its tanks as ground vehicles. | [CurseForge](https://www.curseforge.com/members/neon4ik/projects) |
| CNPCPlus-Fix | Yes | Yes | With the NPC Vehicles & Soldiers module. Its NPC browser, follower teleport distance, respawn clock, corpse settings and return of NPCs on foot are used where both mods cover the same thing; sprint and posture speeds, vehicle crews and driving home stay with the module. The module also decides when a spawner spawns all, and when a gun is aimed at an NPC. A never targeted, frozen or chase-limited NPC follows the settings of both mods, and the stricter one counts. Its overlays draw the moving paths and NPC hitboxes where it has them; the module then outlines only the part boxes of vehicle NPCs. Its copy-and-edit button in the cloner edits a copy of a clone; the module's **Edit clone** button changes the clone itself. The module does not need it. | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/cnpc-plus-fix), [source](https://github.com/XiaoBiniaoX/CNPC-plus-Fix) |
| BuildCraft Community Edition | Fluid support | Fluid support | Generic fluid-container refuelling includes default registry patterns for BuildCraft oil and fuel families. | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/buildcraft-community-edition), [source](https://github.com/BCCE-team/BuildCraft) |
| Just Enough Items (JEI) | Yes; 15.20+ | Yes | Shows vehicle assembly and gun-box purchase requirements, engines and crafting stations; custom crafting screen titles open the corresponding JEI category. | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/jei), [source](https://github.com/mezz/JustEnoughItems) |

## Assessed as compatible without integration

These mods have no dedicated integration code in Flan's Mod Ultimate, but the
project has assessed them as safe to run together on the listed versions.

| External mod | Forge 1.20.1 | NeoForge 1.21.1 | Notes | Project links |
| --- | --- | --- | --- | --- |
| ServerCore | Yes | Yes | Default settings need no changes. If you turn on activation range, exclude Flan's entities (see below). | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/servercore), [source](https://github.com/Wesley1808/ServerCore) |
| ImmediatelyFast | Yes | Yes | No direct interaction with Flan's rendering found. | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/immediatelyfast), [source](https://github.com/RaphiMC/ImmediatelyFast) |
| Radium Reforged | Yes | — | Forge port of Lithium. No direct interaction found. | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/radium-reforged) |
| Lithium | — | Yes | No direct interaction found. | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/lithium), [source](https://github.com/CaffeineMC/lithium) |
| More Culling Reforged | Yes | — | Forge port of More Culling. No direct interaction found. | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/more-culling-reforged) |
| More Culling | — | Yes | No direct interaction found. | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/moreculling), [source](https://github.com/FxMorin/MoreCulling) |
| ModernFix | Yes | Yes | No direct interaction found. | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/modernfix), [source](https://github.com/embeddedt/ModernFix) |
| FerriteCore | Yes | Yes | No direct interaction found. | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/ferritecore), [source](https://github.com/malte0811/FerriteCore) |
| Redirected | Yes | Yes | No direct interaction found. | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/redirected) |

### ServerCore activation range

ServerCore's activation range is off by default. When it is on, entities far
from every player only tick occasionally, so bullets and grenades can stall in
flight, and unattended driveables, AA guns and AI mechas can stutter or stop. To
avoid this, add Flan's entity types to `excluded-entity-types` in
`config/servercore/optimizations.yml`:

```yaml
excluded-entity-types:
  - flansmodultimate:bullet
  - flansmodultimate:grenade
  - flansmodultimate:thrown_gun
  - flansmodultimate:deployed_gun
  - flansmodultimate:aa_gun
  - flansmodultimate:plane
  - flansmodultimate:vehicle
  - flansmodultimate:mecha
  - flansmodultimate:driveable_seat
  - flansmodultimate:driveable_wheel
  - flansmodultimate:flybyplane
  - flansmodultimate:aimecha
```

Keep ServerCore's own default entries in the list as well. If you use the Custom NPCs
module, consider excluding `customnpcs:customnpc` too. Dynamic view distance may
shorten how far players see distant vehicles and aircraft while the server is under load.

## Sable moving structures

Sable turns blocks into structures that move and collide. Flan's content works on them as it does on the ground,
and pushes back on them.

- **Gunfire and explosions.** Shots hit and penetrate structure blocks. Explosions break them, push the structure away
  and are shielded by its hull. Guns mounted on a deck take blast damage. Shell impacts and the recoil of weapons fired
  from a deck nudge the structure.
- **Vehicles and aircraft.** Wheeled and tracked vehicles and aircraft ride a moving deck and weigh it down. Running
  into a hull damages the part that struck it and pushes the hull. Passengers who leave look for a clear spot on the
  deck.
- **Securing.** Crouch and interact with a parked vehicle or aircraft, with an empty hand, to secure it to the deck;
  do the same to release it. A secured vehicle follows the deck through any manoeuvre and stays secured when its
  part of the structure breaks off.
- **Carrier aircraft.** An aircraft whose definition sets `CarrierLandable` is arrested when it lands on a deck with
  gear down and throttle below 20%, then secured. While it is secured, holding the throttle forward for one second
  launches it by catapult. Land with more throttle to go around instead.
- **Deck weapons and teams.** Deployable guns and AA guns can be placed and used on a deck, and keep their place when
  the deck is assembled or disassembled. A team spawner block on a structure spawns players and vehicles on it
  wherever it has travelled.

The server file `flansmodultimate-sable-server.toml` tunes the forces:

| Setting | Default | Effect |
| --- | --- | --- |
| `massUnitKg` | `1000` | Kilograms in one unit of Sable mass, of which an ordinary block has one. Scales vehicle weight, collisions, recoil and shot impacts; `0` switches them off. |
| `blastBlockImpulse` | `5` | Push an explosion gives a structure per block it breaks; `0` stops explosions from pushing structures. |
| `carrierOperations` | `true` | Enables arrested landings and catapult launches. |
| `arrestDecelerationMs2` | `29.4` | Deceleration of an arrested landing, in m/s². |
| `catapultSpeedFactor` | `1.2` | Catapult launch speed as a multiple of the aircraft's takeoff speed. |

## Rendering and installation

Embeddium and Sodium are alternative renderers. The entries above indicate which
APIs Flan's Mod can use on each version; follow the renderer and shader mod's own
dependency requirements when choosing a combination. Rendering integrations and
Entity Culling run on the client. Distant Horizons is also optional on the client;
servers do not need DH installed for Flan's integration.

With an active Oculus or Iris shader pack, Flan's experimental GPU model cache
falls back to the standard rendering path. Installing the shader mod with shaders
disabled leaves the cache available. Forge 1.20.1 also detects **OptiFine** and
disables the GPU cache as a compatibility fallback; this is more limited than the
Oculus/Iris API integration. See [Rendering Performance](https://github.com/AntonIT99/Flans-Mod-Ultimate-2.0/wiki/Rendering-Performance).

## Fluid fuels

BuildCraft compatibility uses the loader's fluid-container support rather than a
BuildCraft API dependency. Put a supported fuel container in a driveable's fuel or
cargo inventory. The common `fluidFuels` defaults are
`buildcraftenergy:oil*; 1000` and `buildcraftenergy:fuel*; 2000`, measured in Flan
fuel units per bucket. Matching registry IDs and exposed fluid containers are what
matter; other mods' fluids can be configured too. This does not imply support for
every BuildCraft machine or direct pipe connection to a driveable.

See [Mod Config](https://github.com/AntonIT99/Flans-Mod-Ultimate-2.0/wiki/Mod-Config#vehicle-fuel-settings)
for fluid fuel configuration.

## Custom NPCs and companion modules

**Custom NPCs** is optional for the main mod, but required by the separately
installed **Flan's Ultimate 2: Wolff's NPC Vehicles & Soldiers** module. That module
adds Flan models for NPCs, soldiers and vehicle crews/drivers. Use the Custom NPCs
build required by the module for your Minecraft version. See
[NPC Vehicles and Soldiers](https://github.com/AntonIT99/Flans-Mod-Ultimate-2.0/wiki/NPC-Vehicles-and-Soldiers)
for setup. The project's own Packs Manager and content packs are separate project
artifacts, rather than external compatibility mods.
