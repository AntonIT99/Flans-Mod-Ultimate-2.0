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
| Projectile | `summon flansmodultimate:bullet` with `type`, a small `Motion` and `NoGravity:1b`; for the impact 9 blocks per tick at a wall | Skin of another round, tail first |
| Driving | Hold `key.flansmodultimate.vehicle.forward`, pictures from the side | Wheels wobble or stand still, tracks run backwards |
| Smoke dischargers | `key.flansmodultimate.driveable.flare`, pictures after 1 and 3 s | Cloud at the turret instead of ahead of it |
| Damage | Summon with `driveable_data` and a low `health_fraction` | Smoke at the wrong place |
| Paintjobs and icons | One vehicle per paintjob in a row, inventory | Missing override, wrong texture |

- Summon with a **lower case** `driveable_type` and fuel in `driveable_data`. After boarding use `rearm`. The first shell takes its reload time.
- `run_commands` acts as the server: `~` is not the player's place. `tp` takes a rider out of the seat.
- Put the scene on a flat floor away from villages, and switch off command feedback for clean pictures.
- `run_action` for `turn_seat`: `name` and `parameters` with `yaw` and `pitch`. Change the seat with `key.flansmodultimate.driveable.change_seat`.
- Wait 10 ticks between `take_picture` and `ui_capture`, or the view from the seat is taken from a wrong place, for example inside the turret.
- A picture takes about 15 ticks. For flash and short puffs start it in one thread and fire in another.
- Try particles without a restart: `/particle flansmod:<name> x y z vx vy vz 1 0 force`.
- Collect the faults of one run, fix them together, then start once more.
