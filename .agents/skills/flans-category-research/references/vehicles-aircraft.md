# Ground Vehicles and Aircraft

Read this reference when editing `vehicle_categories.json` or
`plane_categories.json`.

Marine craft are driveables too and every mandatory rule below still applies to
them, but displacement, knots, shaft power, belt and deck armour, and the
vehicle-versus-plane routing trap are covered separately in
[ships.md](ships.md). Read that as well for anything that floats.

Mandatory driveable fields follow completeness-over-omission. Work down the source
ladder from exact primary evidence through specialist and broad references to a
configuration-compatible game source. If every source tier fails, use a
gameplay-coherent estimate rather than omit a mandatory driveable key, and disclose
it explicitly. Never use that exception for ordinary optional fields.

For every ground-vehicle and aircraft category, set quoted
`ReadWeaponsFromGunTypes` and `UseRealisticVehicleHealth` to `"true"`. Confirm a
positive `RealMassKg` and inspect authored hitbox-health weights. Missing weights
cause a warning and fallback to authored health, which should be understood rather
than accidental. `ReadWeaponsFromGunTypes` keeps mounted delay, velocity, spread,
and damage derived from the researched gun definition instead of duplicating them
in each driveable, but only for a weapon bank that actually has a gun to read from.
Which cadence key a category needs follows from that, and is set out below.

## Mounted weapon cadence

This section applies to ground vehicles and aircraft alike; the keys live on
`DriveableType`.

A driveable has two weapon banks, primary and secondary. Each has **two** timings
to research, not one: the cadence between rounds inside a magazine, and the reload
that separates magazines. A category that authors only the first describes a
weapon that never stops to reload.

### Cadence

```text
this bank has a PilotGun/AddGun mount, and either ReadWeaponsFromGunTypes is
true or the bank states no cadence key of its own
    -> the mounted GunType's own RoundsPerMin
otherwise
    -> ShootDelayPrimarySeconds
     > RoundsPerMinPrimary
     > ShootDelayPrimary > ShellDelay > BombDelay      (legacy ticks)
     > 60 rounds per minute
```

with `ShootDelaySecondarySeconds`, `RoundsPerMinSecondary`,
`ShootDelaySecondary`, and `ShootDelay` as the secondary bank's equivalents.

The consequence that decides everything: **a bank only defers to a gun when its
shoot points include a real gun mount.** A bank made of bare `ShootPointPrimary`
lines firing shells or bombs straight out of the ammo bank has no `GunType` at
all, so it uses the driveable's own keys, and if none is authored it silently sits
at the default 60 rounds per minute — one shot per second, for a Tiger's 8.8 cm as
much as for a Sherman's 75 mm.

### Reload

For a bank firing the vehicle's own ordnance the reload actually used is the
**longest** of every timing figure the definition states for that bank:

```text
max( ReloadTime, ReloadTimePrimary,
     ShootDelayPrimarySeconds, RoundsPerMinPrimary,
     ShootDelayPrimary, ShellDelay, BombDelay, ShootDelay,
     the resolved cadence )
```

Taking the maximum is what keeps single-key legacy definitions working: a
definition expressing a tank's whole loading cycle as `ShellDelay 60` reloads in
three seconds without stating a reload time at all. It also means a fast cadence
can never make a bank reload faster than its cadence.

For a bank firing mounted guns the gun's own `ReloadTime` applies instead, unless
the vehicle states `ReloadTimePrimary` / `ReloadTimeSecondary`. `ReadWeaponsFromGunTypes`
makes the gun authoritative for both cadence and reload unconditionally.

### How many rounds before the reload

`ReloadRoundsPrimary` / `ReloadRoundsSecondary` (with `ReloadRounds` as a shared
fallback) state how many rounds the bank fires between reloads. Without them the
loaded ammunition's own `RoundsPerItem` decides, which for an ordinary shell is
one round — so a tank gun reloads after every shot whether or not anyone authors
anything.

### Deciding per bank

Inspect the definition's shoot points, then author from this table. **An
autocannon needs all three rows of research**, because its historical signature is
a burst at a cyclic rate followed by a magazine change, and a category that gives
it only an RPM turns it into an unrealistic belt-fed weapon that never pauses:

| The bank is | Author | Because |
| --- | --- | --- |
| A main gun firing shells, one round at a time | `ShootDelayPrimarySeconds` | Sources give tank and naval guns a *loading cycle in seconds*. Author the sustained rate a trained crew held, not a burst-of-three record. With one round per item the cadence and the reload are the same wait, so this single key is enough. |
| **An autocannon or automatic cannon** | `RoundsPerMinPrimary` **and** `ReloadTimePrimary` **and** `ReloadRoundsPrimary` | The cyclic rate, the magazine or clip change, and the rounds it holds. A 2 cm KwK 30 is `RoundsPerMinPrimary 280`, `ReloadRoundsPrimary 10` for its ten-round magazine, and a `ReloadTimePrimary` covering the change — **in ticks, so multiply the documented seconds by 20**, unlike the cadence keys which take seconds or RPM. Research all three from the same source configuration; a rate without a magazine size is not a usable answer. |
| A machine gun or rocket pod on a bare shoot point | `RoundsPerMinPrimary`, plus `ReloadRoundsPrimary` and `ReloadTimePrimary` when the source documents a belt or pod capacity and a reload | Sources give automatic weapons a cyclic rate. A belt-fed hull machine gun with a long belt reasonably has no authored reload; a pod that empties and is not reloadable in the field does. |
| Backed by a `PilotGun` / `AddGun` mount | nothing | The cadence and reload come from that gun's own researched category. A driveable-level key here is a future contradiction: it overrides the gun today and silently diverges from it the day someone corrects the gun. Set `ReadWeaponsFromGunTypes: "true"` to make that impossible. |
| A bomb or torpedo release | `ShootDelaySecondarySeconds` | Release interval in seconds, matching how bomb-bay intervals are documented. Bombs and missiles are selected on their racks, not loaded, so they need no reload research. |

Author exactly one **cadence** key per bank. Two are not an error, but the loser
is invisible for cadence while still counting towards the reload maximum, so a
category carrying both says something it did not mean.

Fractional delays are preserved, so `RoundsPerMinPrimary` is no longer capped at
1200 and `ShootDelayPrimarySeconds` can express anything down to 0.0025 s. Use the
real cyclic rate; do not clamp a 1500 RPM aircraft cannon to 1200. An entry
sitting at exactly `1200` is a clamping suspect from when that was the ceiling —
a 2 cm Flakvierling 38's four barrels are not 1200 rounds per minute between them.
Re-check the source when a task touches one, and say in the report whether the
value was corrected or confirmed.

Passenger and turret mounts are outside all of this. A passenger gun always uses
its own `GunType` cadence **and its own `ReloadTime`**, regardless of
`ReadWeaponsFromGunTypes` and of every key above, so a hull with twenty passenger
mounts needs no driveable timing key for them — only correct `gun_categories.json`
entries, reload times included.

## Ground vehicles

Use the exact mark and operating configuration. Prefer loaded/combat mass so mass,
engine, speed, armour, and armament describe one operational vehicle.

Every ground vehicle requires:

| Property | Unit | Requirement |
| --- | --- | --- |
| `RealMassKg` | kg, finite and > 0 | Loaded/combat mass; this is not legacy vehicle `Mass`. |
| exactly one of `RealEnginePowerKw`, `RealEnginePowerHp`, `RealEnginePowerPS`, or `RealEngineThrustKn` | source unit, finite and > 0 | Preserve the source's convention. `1 hp = 0.745699872 kW`; `1 PS = 0.73549875 kW`. Do not define aliases together. |
| `DriveType` | enum | `RWD`, `FWD`, `AWD`, `TRACKED`, or `MARINE`. Mandatory. A true ground vehicle takes one of the first four; a hull that floats takes `MARINE`, which is never inferred and must be authored. |
| `RealMaxSpeedKmh` | km/h, finite and > 0 | Governed road maximum for the represented setup, not an exceptional downhill value. |
| `RealMaxReverseSpeedKmh` | km/h, finite and > 0 | Gearbox-limited reverse speed; use a game fallback rather than omit it. |
| `RealTurnRateDegPerSec` | hull degrees/second, finite and > 0 | Sustained full-input hull turn rate; tracked pivot rate, or rolling rate at `RealMaxSpeedKmh` for wheeled vehicles. Research under the steering rules below. |

### Hull steering research

`RealTurnRateDegPerSec` measures the vehicle hull, **not turret traverse**, gun aim,
steering-wheel rotation, steering force, or an abstract handling multiplier. A valid
value overrides `TurnLeftSpeed`, `TurnRightSpeed`, `MaxThrottle`/`MaxNegativeThrottle`
steering scaling and installed-engine `EngineSpeed` in normal physics. Forced
legacy physics retains the legacy formula; omission or invalid values retain it too.
The override is independent of a complete propulsion profile. Wheeled vehicles
also need a positive `RealMaxSpeedKmh`; crew-pushed emplacements are excluded.

- Tracked: use sustained full-input hull pivot/low-speed traverse on level firm
  ground with the engine running. Convert a timed turn using `angleDeg / seconds`
  (a full revolution is `360 / seconds`). Record neutral/counter-rotation versus
  braked-track turning, gear, surface, loading, and running versus standing start.
  The current runtime approximates all tracked steering with the same yaw-rate
  control; do not claim that it models the distinction between steering systems.
- Wheeled: the runtime scales yaw linearly with signed rolling speed relative to
  `RealMaxSpeedKmh`, capped at the authored rate, and cannot pivot at rest. Convert
  a measured steady turn at speed `v` to the top-speed reference as
  `rateAtV * RealMaxSpeedKmh / v`. Alternatively, a known centre-of-vehicle turning
  radius `R` in metres gives `degrees((RealMaxSpeedKmh / 3.6) / R)` per second.
  Check whether a quoted turning circle is a diameter, kerb-to-kerb, wall-to-wall,
  or outer-wheel path; it is not automatically a hull-centre radius. This is a
  simple steering approximation, not a high-speed grip or rollover model.
  The radius form is the preferred one, because the linear speed scaling cancels
  `RealMaxSpeedKmh` straight back out of it: the yaw rate the runtime applies at an
  actual speed `v` is `degrees((v / 3.6) / R)` whatever the top speed is. The authored
  number therefore encodes nothing but `R`, and two cars with the same turning radius
  corner identically however far apart their authored rates are. Expect a fast car
  with a tight circle to exceed every value already in the file - a 10.9 m circle at
  330 km/h gives 964 - and do not cap or flatten it, which would make the effective
  radius a function of top speed instead. Keep a flat fallback for a chassis with no
  researchable radius at all, matching the generic entries already in the file.
- Apply the normal source ladder. Published timed hull turns and exact manuals
  take priority. War Thunder's official vehicle profiles sometimes publish hull
  turn times (e.g. [ZiS-30](https://warthunder.com/en/news/3356--en)); its turret
  rotation stat is unrelated. Record game version, mode, upgrades, gear and test
  conditions when available; recompute degrees/second from an angle/time pair
  and flag conflicting published arithmetic. Prefer realistic mode measurements
  when using game evidence. An old article is a dated game fallback, not historical proof.
- If no direct figure exists, use a configuration-compatible measured analogue
  with comparable steering system and mobility, then a disclosed coherent estimate.
  Do not convert legacy `TurnLeftSpeed` or an installed engine into researched data.
  Keep sources, conversions and estimates in the report, outside category JSON.

The realistic propulsion profile activates only when mass, maximum speed, and one
engine-power value are valid. Never leave an accidental half-profile.

### Emplacements and other driveables that do not drive

A large share of `definitions/vehicles` is not vehicles at all. Packs author towed
anti-tank guns, tripod machine guns, standalone naval turret and missile-launcher
mounts, and pillboxes as `VehicleType` because that is what gives them a turret, a
crew seat and an ammunition bank. Identify them from the definition, not the name:
`MaxThrottle 0` or a token value like `0.1`, no engine, and often no real wheels.

These do not receive a propulsion profile, and the mandatory ground-vehicle rows
above do not apply to them:

- Author `RealMassKg`, quoted `UseRealisticVehicleHealth`, quoted
  `ReadWeaponsFromGunTypes`, the armour faces the mounting genuinely has, the
  bank cadence keys, and the ammunition group. These are the keys that do work.
- **Omit** `DriveType`, the engine key, `RealMaxSpeedKmh`, and
  `RealMaxReverseSpeedKmh` and `RealTurnRateDegPerSec`. The completeness-over-omission rule never licenses
  inventing horsepower for a PaK 40 or a road speed for a pillbox: no source tier
  failed, the represented object simply has no engine. Authoring them would also
  leave exactly the accidental half-profile the section above forbids.
- Report them as a class in the completion report, so the omission reads as a
  decision rather than an oversight.

A towed gun is still towed, but the tractor is not part of the represented object
and its `DriveType` is not inheritable. An airship or balloon filed under
`definitions/vehicles` takes the same treatment for the same reason; see the
rotorcraft and airship notes under [Aircraft](#aircraft) for the `planes/` side.
Sailing craft are the marine equivalent and are covered in
[ships.md](ships.md) under *Craft That Are Not Warships*.

Additional properties:

- `DriverAimSpeed`: for an armed ground vehicle whose driver controls the turret or
  gun, research the traverse rate and, where applicable, elevation rate. The vector
  is `<yaw pitch roll>` in degrees per tick, so divide a sourced degrees-per-second
  rate by `20`. Prefer exact powered/manual rates for the represented configuration
  and disclose estimates. An explicit `DriverAimSpeed` overrides the legacy
  `TurretRotationSpeed`; do not convert that older mouse-input coefficient as though
  it were an angular-rate unit.
- Cadence and reload keys for a bank with no gun mount, as set out in
  [Mounted weapon cadence](#mounted-weapon-cadence): `ShootDelayPrimarySeconds` for a
  shell-firing main gun; `RoundsPerMinPrimary` with `ReloadRoundsPrimary` and
  `ReloadTimePrimary` for an autocannon, so its burst-then-reload signature is
  represented rather than a continuous stream.
- `UseAmmoGroup`: exact group already created by shell categories. It is repeatable,
  so use an array for several cannon families. Validate both producers and
  consumers as described in the weapons reference.
- `AmmoMass`/`AmmoMassKg`, `AmmoMuzzleVelocity`,
  `AmmoExplosiveMassTNTg`/`AmmoExplosiveMassTNTKg`, `AmmoPenetrationAt100m`, and
  `AddRoundForAmmo`: per-ammunition overrides that restate what a shared generic round
  does out of this vehicle's own gun. Use them to give each vehicle the exact shell its
  real gun fired instead of collapsing a shared item to one value set. They are
  repeatable, so use arrays. See the per-ammo section of the weapons reference and
  [generic-and-fictional.md](generic-and-fictional.md) R3.
- `RealDraftM`: metres, finite and > 0, for boats/floating vehicles whose
  definitions actually float. See [ships.md](ships.md), which also covers the naval
  unit aliases `RealDisplacementT`, `RealDisplacementLongTons`, `RealMaxSpeedKn`,
  and `RealMaxReverseSpeedKn`, and the naval armour keys.

### Armour

Use nominal rolled-homogeneous-equivalent thickness in millimetres, optionally
followed by slope in degrees:

```json
"ArmorFrontMm": "100 9"
```

The format is `<thicknessMm> [slopeDeg]`. Thickness is non-negative and slope is
0–89 degrees. Verify whether the historical source measures angle from vertical or
horizontal before converting. Preserve nominal plate thickness and authored slope
separately; do not replace thickness with calculated line-of-sight thickness.

**A slope outside 0–89 discards the whole line, thickness included.**
`VehicleArmorSpecReader` warns and ignores the entry rather than clamping it, so
`ArmorTopMm "60 90"` authors no armour at all, not 60 mm. This is the one
transcription mistake in this file that destroys data silently.

**The key's own reference axis differs between faces.** `VehicleArmorResolver`
rotates each face's own outward normal, so for `ArmorFrontMm`, `ArmorRearMm`,
`ArmorSideMm` and their turret equivalents a slope of 0 is a **vertical** plate, the
usual from-the-vertical convention; but for `ArmorTopMm` and `ArmorBottomMm` the
normal already points up or down, so a slope of 0 is a **flat** plate and the figure
is measured from the **horizontal**. A flat roof is therefore thickness only, or
thickness with 0 — never 90. Convert a from-vertical source figure before authoring a
roof or floor.

Available hull keys are `ArmorFrontMm`, `ArmorRearMm`, `ArmorSideMm`, `ArmorTopMm`,
and `ArmorBottomMm`. Turret keys use the `Turret` prefix and also include an optional
`TurretArmorBottomMm` when the represented layout and definition need it.

Every clearly armoured vehicle requires hull `ArmorFrontMm`, `ArmorSideMm`,
`ArmorRearMm`, and `ArmorBottomMm`; an enclosed one also requires `ArmorTopMm`.
For an open-topped vehicle, omit the roof when that accurately represents the
definition, or use an explicit known zero when the schema needs the face. When
exact data remains unavailable after the source ladder, rear may reuse side and
top/bottom may reuse side or rear, but report copied faces.

Every armoured definition with a turret hitbox additionally requires
`TurretArmorFrontMm`, `TurretArmorSideMm`, `TurretArmorRearMm`, and
`TurretArmorTopMm`. Rear may reuse turret side and top may reuse turret side or rear
only as disclosed final fallbacks. A missing slope is acceptable when thickness is
known; a mandatory face is not.

Research faces separately; never fill an unknown face from frontal armour. Explicit
zero means known unarmoured, while omission means unspecified. `ArmorSideMm` applies
to both sides; split variants when asymmetric layouts cannot share one honest value.
For composite, spaced, or reactive protection, use published face-specific RHAe and
report that it is an equivalent rather than plate thickness.

`PartArmorMm` is repeatable and formatted `"<part> <thicknessMm>"`; it overrides
semantic armour for the named part and has no slope. Every tracked vehicle whose
definition declares `leftTrack` and `rightTrack` receives both entries using
running-gear/track thickness or a reasonable disclosed approximation. Verify exact
part names before adding them.

## Aircraft

Use the exact mark, engine, boost setting, propeller, installed equipment, and
loading condition. Prefer normal loaded/operational mass unless the category label
and evidence explicitly describe another condition.

Every aircraft category requires:

| Property | Unit | Requirement |
| --- | --- | --- |
| `RealMassKg` | kg, finite and > 0 | Loaded/operational mass consistent with performance figures. |
| `RealMaxSpeedKmh` | km/h, finite and > 0 | Representative rated maximum for the exact variant; not dive or structural limit speed. |
| `RealWingSpanM` | m, finite and > 0 | Physical span of the represented wing configuration. |
| `RealWingAreaM2` | m², finite and > 0 | Planform/reference area, not span squared or legacy `WingArea`. |
| exactly one of `RealEnginePowerKw`, `RealEnginePowerHp`, `RealEnginePowerPS`, or `RealEngineThrustKn` | source unit, finite and > 0 | Use shaft power for piston/turboprop craft and kN thrust for jets. Do not confuse kN, N, and kgf. |
| `RealClimbRateMs` | m/s, finite and > 0 | Sustained climb corresponding as closely as practical to selected mass and engine setting; not zoom climb. |
| `RealHoverThrustKn` | kN, finite and > 0, optional | Only for `Mode VTOL` jets whose engine thrust is below their weight. A gameplay value, not research: 1.15 × `RealMassKg` × 0.00981, so that they take off vertically at the loaded mass. |
| `HasAfterBurner` | `"true"`/`"false"`, optional | Whether the exact variant has reheat, water injection or an emergency power rating. `"false"` overrides a pack that claims one the aircraft never had. |
| `RealDryThrustKn`, `RealDryPowerKw`, `RealDryPowerHp` or `RealDryPowerPS` | same source unit as the engine rating, optional | Unboosted rating: military thrust, or the highest rating usable without emergency boost. The engine rating and `RealMaxSpeedKmh` are then the **boosted** maxima; the unboosted top speed follows from it. |
| `AfterBurnFuelPenalty` | ratio, optional | Boosted fuel flow relative to unboosted fuel flow at full throttle. Category values replace pack values. |
| `AfterBurnName` | text, optional | HUD label, such as `Afterburner`, `WEP` or `Water Injection`. |
| `RealTurnRateDegPerSec` | ground heading degrees/second, finite and >= 0 | Full-input taxi turn rate at 10 km/h. It overrides ground yaw only, not flight rudder, banked-turn performance or rotor hover yaw. **`0` is correct, not missing,** for a rotorcraft on skids and for a craft that does not taxi; see below. |

The file already has a convention for that taxi rate, and it is worth following rather
than deriving afresh. Across the aircraft carrying both a rate and a span, the median of
`rate x span` is **265.2**, which is this formula with a centre-path radius of
**0.60 x span**:

    RealTurnRateDegPerSec = 265.2 / (RealWingSpanM or RealRotorDiameterM)

A rotorcraft on skids carries **0** instead, as the file's own skid helicopters do. Older
entries use 318.3 instead, i.e. a radius of half the span, so expect two generations of
value in the file; author the 265.2 form. Three independent research passes reverse-
engineered this from the data before it was written down here, and inventing a derivation
instead put a C-5B Galaxy at 12 deg/s where its 67.9 m span gives 3.9.

Aircraft categories do not use the ground-vehicle armour keys.

### Aircraft ground steering

Research low-speed taxi steering, not an airborne turn time or turret traverse.
The aircraft runtime measures the authored rate at **10 km/h**, scales with signed
ground speed up to that rate, and applies it only with deployed gear and actual
ground support. It needs no complete flight profile and does not use maximum
flight speed or installed-engine speed. Forced legacy plane physics bypasses it.

Prefer a documented centre-path taxi radius or angle/time measurement with taxi
speed stated. `rate = degrees((10 / 3.6) / centreRadiusM)` converts a radius;
`measuredRate * 10 / measuredTaxiSpeedKmh` converts a timed moving turn. Airport
planning nose-, wingtip-, and outside-tire radii describe different paths: do not
silently use them as the aircraft-centre radius. Manufacturer ground-manoeuvring
manuals are useful anchors. Where unavailable, estimate a centre-path radius from
a comparable landing-gear layout and aircraft size, report the radius and label
the result as an estimate. Do not substitute `360 / War Thunder flight turn time`.

A requested exhaustive numeric inventory may record `0` for fixed installations,
balloons or non-taxiing craft. It means no researched steering override (the
existing control path remains), not a researched positive rate or a new immobilization
feature. Plane-filed marine hulls retain the corresponding vehicle category's
marine rate for compatibility, but this ground-only override does not steer them afloat.

Optional, and researched only where a source actually states it:

| Property | Unit | Requirement |
| --- | --- | --- |
| `RealAirBrakeAreaM2` | m², finite and > 0 | Total frontal area the speed brake panels present when fully deployed. Omit it and the air brake is sized at a fixed small fraction of wing area; author `HasAirBrake False` for a type that carries no such surfaces at all. |

Aircraft timings follow [Mounted weapon cadence](#mounted-weapon-cadence) unchanged.
Most fighters mount their guns as `PilotGun` entries and therefore need no timing
key at all: the rate and reload come from the researched gun category, and
`ReadWeaponsFromGunTypes: "true"` makes that permanent. Author `RoundsPerMinPrimary`
only for a bare-shoot-point gun bank — with `ReloadRoundsPrimary` and
`ReloadTimePrimary` when it is an autocannon fed from drums or belts of a
documented size, which is the usual case for interwar and early-war fighter
cannon — and `ShootDelaySecondarySeconds` for a bomb or torpedo release interval.

### Rotorcraft

A helicopter has no wing, so `RealWingSpanM` and `RealWingAreaM2` describe nothing
and the profile would never activate. Author rotor geometry instead:

| Property | Unit | Requirement |
| --- | --- | --- |
| `RealRotorDiameterM` | m, finite and > 0 | Main rotor diameter. Supplies the span, and the swept disc supplies the area. |
| `RealRotorCount` | whole rotors, at least 1 | Only for a tandem or coaxial layout. Defaults to one. |

The area becomes `count * pi * (diameter / 2)^2`, the swept disc, which is exactly
the quantity a helicopter's published disc loading is calculated from. Both figures
are published for every real rotorcraft, so this is ordinary research rather than a
modelled estimate — never author them from the visible model when the real aircraft
is identifiable.

The span deliberately stays one rotor wide on a tandem layout: two rotors sweep two
discs but the craft is not twice as wide, and span feeds roll inertia, not lift.

An authored wing span or area wins over the derivation, which is what a compound
helicopter with real wings needs. Every other aircraft key stays mandatory: mass,
one engine key, maximum speed, and climb rate.

An airship or balloon still has no lifting surface of either kind and normally
should not receive an ordinary aircraft category.

**Author exactly one engine key**, as the table above requires. The parser tolerates
both a shaft power and a thrust on one category and resolves it by using the thrust,
but that is a statement about the runtime, not permission: two ratings on one aircraft
mean the research mixed a piston or turboprop source with a jet one. No aircraft
category in the file carries both, and none should.

The realistic profile activates only with valid mass, maximum speed, span, area,
and engine power or thrust. `RealClimbRateMs` is also mandatory for category
completeness even though profile activation does not require it.

Maximum speed is state-dependent: record a rated service maximum for the same
engine/boost/loading configuration and account for altitude and TAS versus IAS.
Do not use dive speed, structural limit speed, or an unqualified maximum from
another engine or boost setting. Use a sustained climb result, not an instantaneous
or zoom figure.

If a named sub-variant lacks separately documented performance, build it from the
nearest documented mark, adjust known differences, label the authored basis
honestly, and report substitutions. When War Thunder is the necessary fallback,
use its realistic rather than arcade column and disclose whether the figure is
stock/upgraded or otherwise game-mode dependent.
