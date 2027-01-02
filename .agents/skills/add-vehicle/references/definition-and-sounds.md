# Definition and sounds

`Tiger Ausf H1.txt` of the Germany pack is the example, ordered in blocks with a comment each. Search key names in the parser before using
one that no finished vehicle uses: unknown keys are ignored without a message.

Before any build, draw the hitboxes, seats, muzzles, exhausts and smoke points of the definition over the side and top view of the model (corners of a part: `Part.P`).
Wrong signs and forgotten offsets show at once. Mounted guns: the round leaves 21.6 units above `GunOrigin`.

## Definition

| Block | Notes |
| --- | --- |
| Names | `ShortName` stays on a rework. Name, description and all lang files say the same |
| Movement | Real values (`RealMaxSpeedKmh`, reverse, turn rate). The category fills in mass and power |
| Wheels | `WheelPosition` at the axle ends, y at the ground of the model |
| Tracks | `TrackLinkLength` and points from `build.py` |
| Hitboxes | Each part follows the model. Skill `content-pack-driveable-hitboxes` |
| Armour | `"<mm> [slope]"` per side. **The same values in the category**, so that both ways of loading agree |
| Seats | Commander waist-deep in the cupola: the eye is about 18 units above the y of `Driver`. Turret axis, limits and speeds from the research |
| Weapons | Main gun at the muzzle, coaxial gun with `AddGun … turret`, for a tank with machine guns only the other one with `ShootPointPrimary x y z turret <gun>`, bow gun as passenger seat with its sight |
| Second cannon in the turret | A gun definition of its own (`UsableByPlayers false`) with the shells as `Ammo`, its cadence, `ReloadTime` and `ReloadSound`, mounted with `AddGun x y z turret <gun>`: the gunner fires it as the second weapon. Example: `KwK 36 37mm.txt`. The coaxial machine gun then belongs to another seat |
| Smoke dischargers | `AddSmokePoint` with 30 ticks: shells fly ahead and burst into a screen. With 20 the smoke stays at the tube and is gone after 2 s. The shells pass through the ground, so candles dropped flat at the rear need 10 ticks |
| Ammunition | All kinds the gun fired, each with category, icon, names, and a projectile skin in its historical colour. Glowing tracer only where the round had one |
| Shake | `FancyScreenShake` with a short range, so that those close to the gun feel the shot |
| Effects | Flash and side blast of the muzzle brake, slow `flansmod.shipsmoke` to the sides (0.1-0.2) so that the sight stays clear, exhaust in steps (haze at idle, a burst when pulling away, a steady plume at speed) by the throttle range of the emitters, dust at the tracks (`flansmod.grounddust`, which takes the colour of the ground), smoke and fire by damage |

- Armour of the category system knows sides and parts, not single plates. If one side has several thicknesses, take the plate that is hit most and note the
  rest in the report. Do not invent a mean value.
- **Skirts and other parts that can come off** are vehicle attachments (wiki, "Vehicle Attachments"): own definition in `vehicleAttachments`, own model
  class from the texture of the tank (`Model.attachment` and `write_attachment`), `AttachmentPoint` and `DefaultAttachment` in the tank. Their boxes lie
  outside of the track boxes. Give the set its `RealMassKg` (`docs/vehicle-norms.md`): its health comes from it. Paint them in every scheme and make each icon a second time without them (`flansmod:bare` in the item model).
- The seat of a hull gunner lies in front of the turret, or the turret fills the picture. His eye is 18 units above the y of `Passenger`: about 9 above the hull roof works.
- Lower the eyes of a crewman behind a sight until no part of the hull stands in the picture: the seat height is not that of the real man.
- Anti-aircraft gun: draw the gunner's view at -5, 0, 20, 45, 65 and 85° before the definition is written. The guns pitch and the seat does not, so a wall, a shield
  or the box of the sight that is harmless at 0° can cover the target higher up. Put the eye over the edge of the armour and the sight of the model below it.
- If the shield is higher than the eye at the sight, widen its opening up to the upper edge, and put the camera of the sight just in front of the shield with `HasGunsightPos true` and
  `GunsightPos x y z` (units like a seat; it turns with the turret, but does not pitch).
- A gun that stands on the ground: `MaxThrottle 0`, `MaxNegativeThrottle 0`, no `PushSpeedKmh`, and four `WheelPosition` under its feet. Two arms of a cross get boxes of their own (`leftArm`, `rightArm`),
  because one box around the cross would be hit in the empty corners.
- Towing (`docs/towing-and-supply.md`): `TowHook` and `TowCapacity` for trucks and half-tracks, `TowEye`, `TowDeployTime` and, on a trailer, `TowLift` for guns. Take the eye from the end of the
  closed trails or the drawbar of the travelling position; `TowEye` and `TowLift` are in units of the gun's own frame. `SupplyRange` only for vehicles that really carried ammunition or fuel.
- Shell with a time fuze: `VehicleProximityTrigger` with a `Fuse` of a few ticks. The distance is measured once a tick, and a shell of 820 m/s flies 41 m in that time: with a radius of 12 m about half of the near misses
  burst. `PrimeDelay` keeps it from bursting beside the gun.
- Several barrels: `AlternatePrimary false` fires all shoot points at once with one sound, `true` takes them in turn. `RoundsPerMinPrimary` counts these events and
  `ReloadRoundsPrimary` the rounds, so four guns of 450 rounds a minute with magazines of 20 are 450 and 80.
- Open fighting compartment: `superstructure` is the fixed part and `turret` the shield that turns with the gun, with their own thin armour, and `ClosedCrew false`. Do not use `frontalArmor` or the
  `…sideArmor` parts for its plates: they count as plates of the hull. Seated players take no damage, so the boxes may enclose the crew. The gunner's eye must stand about two units above the
  shield, or he sees only its inside; put the seat of the model below him.
- Visible passengers sit **on** the cushion: what they sit on is 0.58 m above the point of the seat, and the arms reach 0.46 m to each side. Check both against
  the bench and the walls of the model, above all where a wall leans inwards, and stagger passengers who sit opposite each other.
- A handheld machine gun on a fixed post: with the fork at P (units), the seat lies at P - (10.4, 15.92, 0) and its `GunOrigin` at the seat + (19.66, -4.92, 0). A round leaves 21.6 units above `GunOrigin`.
- The eye is 18 units above the point of a seat. In an open fighting compartment a gunner on the real, low seat sees only the shield: render the view from the eye, then raise the seat until it looks over the shield,
  or put the eye at the periscope above the roof and hide the gunner with `SetPassengerInvisible 0 true`. The limits in the `Driver` line allow any real elevation; `artilleryCalculator true` shows a howitzer's range.
- `SetPlayerInvisibleOnDoorClose` hides the occupants of **all** seats. If men ride outside, name the hidden ones with `SetPassengerInvisible` instead. A vehicle without a main gun
- **Towed gun**: `PushSpeedKmh` lets the crew push it without engine or fuel, at a speed that weight and slope do not change, so set it by the weight (Pak 40: 4, leFH 18: 3). It steers only while it rolls.
  Call the wheels `leftBackWheelModel` and `rightBackWheelModel`, which turn but do not steer, with their parts `backLeftWheel` and `backRightWheel`. `RotatedDriverOffset` moves the gunner along with the gun.
  Leave such guns out of categories with an engine power.
  gets `ShellDelay 999` and `ShootDelay 999` and no `AddAmmo`.
- **Transport vehicles**: real seats for the places a player uses, spaced about 1 m lengthwise, since seated players look forward and their legs need the room. Further places can be a troop hold
  (`troopCapacity` and a `DeploymentPoint` behind the tailboard) for soldiers who follow the driver; players cannot use it. Seats and hold together do not exceed the real number. Give the
  engine a part of its own (`SetupPart engine`), from which the damage smoke rises. No key supplies other vehicles from a truck.
- Check with Focused validation: reference, language, icon, category and sound length tests of the pack.

## Sounds

**Sources for vehicles, in this order, decided for each sound on its own** (infantry weapons have another one, see the `AGENTS.md` of the Germany Pack):

1. War Thunder
2. Call to Arms - Gates of Hell, if War Thunder has no fitting recording
3. Forgotten Hope 2, if neither has one

The user has confirmed the permission to publish the sounds of these three games in the Germany Pack. Ask again for models, textures and other games.

The Forgotten Hope 2 version of every sound **always** goes into the built-in resource pack as well (`resources/resourcepacks/FH2 sounds/` of the pack), so
that players can compare the sets. Leave out only what that game does not have. Name in the report the source of each sound.

Vehicles with the same engine share its sounds, and the same gun sounds the same on every vehicle. Look for both in the pack before making new ones.
The unit file of a vehicle in War Thunder names its engine sound (`EngineName`): two vehicles with the same name there have the same recording.

| Sound | How |
| --- | --- |
| Idle, drive | `loop`, 60-120 ticks, no single click or bark that would repeat audibly |
| Start | `lead_in`: ends in the last moments of the idle loop |
| Stop | Fades out, does not cut |
| Traverse, elevation | Quiet loop. It runs whenever a player looks around |
| Shot | Near and distant (`muffle`, if there is no recording from afar) |
| Reload | The shell and the breech must end before the gun can fire. It starts at `VehicleGunReloadTick` |

Loudness that fits the pack: idle 0.15 (RMS), drive 0.20, traverse 0.07, elevation 0.06, shot 0.97 (peak), reload 0.80 (peak). Mono files only, because stereo
sounds have no position in the world.

- Name the length in ticks in the definition as it is in the file. No test compares them: measure with `ffprobe` (seconds times 20).
- New sounds need `scripts/buildSoundLengthIndexes.py`. On Windows it writes CRLF: turn `sound-lengths.json` back to LF before staging.
- War Thunder keeps sounds in FMOD banks, Forgotten Hope 2 as plain `.ogg` or `.wav` files in zip archives. Gates of Hell has
  `.wav` files in `resource/sound/sound.pak`, a zip archive.
- An event of War Thunder mixes several recordings and changes with its parameters. Render the whole event with FMOD Studio instead of cutting single
  recordings, `rpm`, `load` and `speed` for an engine, `on_shot` 1 for a gun. Let the first updates run in real time: otherwise recordings that
  load late are missing at the start. `scripts/war_thunder_sounds.py` cuts the results. The unit files of the game name the engine a vehicle uses,
  such as `engine_m16` and `tracks_light` for the SdKfz 251.
- Two recordings of the same gun differ in how fast they die away. Compare the loudest quarter of a second, not only the whole file.
- **To try sounds that may not be published**: a folder `<name>/assets/flansmod/sounds/` with the same file names, which the user puts into
  the git-ignored `run/flan/`. Its entry `pack:<name>` must stand first in `soundPackPriority` of the content loading configuration. An ordinary resource
  pack does not work: the sound priority of the mod lies above all of them.
- **The set for comparison**: `resources/resourcepacks/FH2 sounds/` of the pack with `pack.mcmeta` and `assets/flansmod/sounds/`, the same file
  names and the same loop lengths as the main set. Players turn it on in the resource pack screen. It may hold only sounds that may be published.

## Ships and submarines

- `RealDraftM` sinks the bottom of the `core` box below the surface, by at most 60 % of the height of that box. So the core reaches from the keel up into the tower or the
  superstructure, or the ship floats too high; keep it narrow, and cover the rest of the hull with `citadel`, `engineRoom1`, `bow`, `stern`, `bulgel` and `bulger`.
- Part boxes cannot follow a hull that narrows towards its ends. `FancyCollision True` with one `AddCollisionMesh` between every two stations makes it walkable; hits still use the
  part boxes.
- A gunner on deck circles the mount with `PassengerTurnAxis`. Place `GunOrigin` 21.6 units below the muzzle and the seat 18 units below the eye.
- Torpedo tubes: `FixedPrimary` with `PrimaryAngle 1 0 0` for the bow, `FixedSecondary` with `SecondaryAngle -1 0 0` for the stern. Put the muzzles below the waterline.
- Draw hitboxes, seats and muzzles over the boxes of the model before the first build: on a hull of 67 m an error of a metre is hard to see in the game.
- A ship with many mounts: `EpicShip true` with the parts `buoyancy`, `bow`, `stern`, `left` and `right` for flooding, and `centralControl true`, so that the mounts without a
  gunner follow the driver. One gun definition per mount: its `RoundsPerMin` counts all barrels, which fire in turn, so it needs a category of its own.
- Leave out `barrels` and `barrelSpread` for guns of the model: the game measures their barrels and pivot. With these keys `GunOrigin` counts as the pivot, and the gun fires from one
  fixed point however it is turned.
- A mount rests in the middle of its arc. Arcs of a turret astern go round 180 (`35 325`), those of an anti-aircraft gun from 0 to 180 on starboard. All mounts are modelled
  facing forward, with axis and `GunOrigin` in that pose. The seat is given where the gunner sits with the mount in the middle of its arc.
- Muzzle blasts of seat guns need `PassengerHasParticles <seat> true` before `PassengerShootParticles <seat> <particle> <ahead> <up> <speed> <speed up> <speed aside>`. One particle is
  a speck beside a battleship: string fire and smoke out over the length of the real blast.
- There are only sixteen parts `turret1` to `turret16` and eight `director1` to `director8`. They take the armour of the main turrets unless `PartArmorMm` gives them thinner walls.
- War Thunder's gun events must play to their end. Stopped after the first shot, they lose their roar and leave a file of a few kilobytes: compare its size with that of another gun.
