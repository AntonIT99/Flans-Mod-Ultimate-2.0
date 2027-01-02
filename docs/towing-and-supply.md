# Towing and field supply

## Towing

A vehicle with `TowHook` pulls a vehicle with `TowEye`. The driver backs up until hook and eye are within 2.5 blocks, stops and presses
**J** (`vehicle.hitch`, sent as `DriveableInput.DOCK`). The same key lets go again, from either driver's seat.

| Key | Meaning |
| --- | --- |
| `TowHook <x> <y> <z>` | Hook of the towing vehicle, in model pixels like `WheelPosition` |
| `TowCapacity <kg>` | Heaviest trailer, 0 for no limit. It is compared with the real mass of the trailer and its attachments |
| `TowEye <x> <y> <z>` | Point of a gun or trailer that goes onto the hook, such as the end of the trails |
| `TowLift <pixels>` | How far a trailer lifts the gun off the ground while it is towed, 0 by default |
| `TowDeployTime <seconds>` | Time after unhitching until its weapons fire, 3 by default |

- The trailer rolls on the axle farthest from its tow eye; the other wheels are off the ground. It needs at least one `WheelPosition`.
- Its mass slows the towing vehicle down through the real-world physics. Vehicles with legacy physics feel nothing of it.
- Its weapons do not fire and its barrel stays centred. Its crew may stay in its seats.
- A trailer that is caught on terrain holds the towing vehicle back, which can still back up. More than 4 blocks apart the coupling tears.
- In reverse the trailer straightens by itself instead of folding up.
- The coupling is saved by the towing vehicle.

Rules are in `TowBar`, the coupling in `TowHitch`. The trailer follows on the clients as well, because the driver's client moves the towing
vehicle ahead of the server. Whichever of the two ticks second moves the trailer.

A model shows `firingPositionModel` of `ModelVehicle` while the gun stands by itself and `travellingPositionModel` while it is towed, for
example spread and closed trails. `travellingWheelModel` holds the wheels of a trailer, which turn. With `TowLift` draw the trailer that much
lower, with its wheels below the ground. Everything else is always drawn.

## Field supply

A vehicle with `SupplyRange <blocks>` (up to 32) hands out its cargo to vehicles and aircraft around it, one ammunition slot and some fuel
each every two seconds. Both must stand still. The driver of the supply vehicle must be allowed to use the other one, or the driver of the
other one the supply vehicle.

- `CargoAmmoLoader` first tops up what is already loaded and then fills empty slots, with the kind of round that is loaded least.
- It takes only what is in the cargo and never touches the supply vehicle's own weapons or fuel tank.
- `FieldSupply` does the handing out.
