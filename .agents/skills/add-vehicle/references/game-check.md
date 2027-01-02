# Check in the game

Only on the user's request. Follow the skill `flans-game-testing` and `docs/test-bridge.md`, and start the client with this pack alone
(`runClientOnly<Module>`). One Minecraft version is enough: a vehicle has no version-sensitive code.

| Look at | How | Typical fault |
| --- | --- | --- |
| Whole model from all sides | `take_picture` from six places | Boxes at the origin: wrong index in the class |
| Tracks from close by, both sides | Camera at 0.7 blocks above the ground | Links upside down, sunk into the ground, cutting through wheels |
| Resting height | `data get entity … Pos`: ground plus `groundContactDepth` / 16 | Vehicle hovers or sinks |
| Driver, sight, HUD | Board, `ui_capture`, scope key | View inside the cupola, sight not on the gun's line |
| Turret and gun | `flansmodultimate.turn_seat`, then a picture | Mantlet leaves its opening, gun cuts the deck |
| Shot | Hold the mouse button, picture each tick | Flash beside the muzzle, no recoil |
| Coaxial and bow gun | Fire, second seat | Ball does not turn with the gun |
| Projectile | `summon flansmodultimate:bullet` with `type` and `Motion:[-0.04d,0.36d,0d]`, picture 2.4 blocks higher at the top of the arc (shells fall even with `NoGravity`); for the impact 9 blocks per tick at a wall | Skin of another round, tail first |
| Driving | Hold `key.flansmodultimate.vehicle.forward`, pictures from a fixed point 16 blocks ahead beside its path | Wheels wobble or stand still, tracks run backwards |
| Smoke dischargers | `key.flansmodultimate.driveable.flare`, pictures after 1 and 3 s | Cloud at the turret instead of ahead of it, or none at all: it burst below the ground |
| Skirts | Fire a machine gun, an anti-tank rifle and a shell at the side; take them off in the inventory, mount them on the placed tank | Shell stops at the skirt, skirt in another paintjob |
| Roof machine gun | Aim it fully up, down and round, `ui_capture` each | Butt or receiver before the eyes |
| Every seat | Board, picture from outside on both sides | Arms or legs of the crew reach through the hull |
| Damage | Summon with `driveable_data` and a low `health_fraction` | Smoke at the wrong place |
| Paintjobs and icons | One vehicle per paintjob in a row, inventory | Missing override, wrong texture |

- Summon with a **lower case** `driveable_type` and fuel in `driveable_data`. After boarding use `rearm`. The first shell takes its reload time.
- `run_commands` acts as the server: `~` is not the player's place. `tp` takes a rider out of the seat.
- Put the scene on a flat floor away from villages, and switch off command feedback for clean pictures.
- A summoned tank carries its default attachments. For a bare one put `FlansVehicleAttachments:[]` at the root of the entity data, next to
  `driveable_data` and not inside it, where it is ignored.
- To summon a tank with ammunition, put `items` into `driveable_data` with `slot`, `id` and `Count`, and `ammo_layout:1`.
- Wait about 50 ticks after turning a slow seat such as a hand-cranked turret, or the picture shows it on its way.
- `run_action` for `turn_seat`: `name` and `parameters` with `yaw` and `pitch`. Change the seat with `key.flansmodultimate.driveable.change_seat`, or its key `keypad.enter` over HTTP.
  Check with the HUD in a `ui_capture` that the seat really changed.
- Wait 10 ticks between `take_picture` and `ui_capture`, or the view from the seat is taken from a wrong place, for example inside the turret.
- `take_picture` takes about 15 ticks and blocks the trigger meanwhile. For flash and short puffs hold the mouse button, wait 4 ticks and use `ui_capture`, from
  outside with the action `flansmodultimate.camera` and `view` 1 or 2.
- Try particles without a restart: `/particle flansmod:<name> x y z vx vy vz 1 0 force`.
- Ships: `summon` ignores `Rotation`, the heading is `driveable_yaw` (0 points the bow west, 180 east). Speed needs a lane of several hundred blocks of deep water: dig it with
  `fill … water` under `doFluidTick false`, and remove earlier ships first. A heavy ship takes minutes to her full speed.
- Turn every turret to the side before judging shots: with the gun forward, a muzzle that does not turn with it looks right.
- Damage below the waterline: `flansmodultimate_explode` with a torpedo type beside the hull. Commands and selectors reach only loaded chunks, so go near a distant ship first.
- Count the shots of a battery with command blocks that tag each new `flansmodultimate:bullet` and add to a score per `fireable_gun.info_type`.
- Collect the faults of one run, fix them together, then start once more.
