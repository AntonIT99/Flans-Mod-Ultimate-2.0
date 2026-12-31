# Guns, Ammunition, and Grenades

Read this reference when editing `gun_categories.json`, `aagun_categories.json`,
`bullet_categories.json`, or `grenade_categories.json`.

## Guns

For each identifiable gun, research and normally define:

| Property | Unit | Requirement |
| --- | --- | --- |
| `MuzzleVelocity` | metres per second | Required only when the gun is velocity-authoritative: normal service load from the represented barrel. A cartridge velocity from another barrel length is not equivalent. |
| `RoundsPerMin` | rounds per minute | Mandatory for a gun that fires ammunition; omit on a melee-only gun. Cyclic rate for automatic weapons; credible practical/mechanical rate for manual or semiautomatic weapons. Never use magazine capacity. |
| `Mode` | fire mode list | Author it whenever a definition the category covers contradicts the real weapon, first of all when a pack marks a semiautomatic or manually operated gun `FullAuto`: at a semiautomatic `RoundsPerMin` that reads as a broken automatic. See [Fire modes](#fire-modes). |
| `ReloadTime` | ticks | Mandatory for a gun that fires ammunition; omit on a melee-only gun. The documented time to change a magazine, clip, belt box or single round, at 20 ticks per second. It is what actually sets the rate of fire of anything that reloads often — a bolt-action rifle or a single-shot launcher spends most of its time here, not in `RoundsPerMin`. |
| `Dispersion` | degrees | Mandatory for a gun that fires ammunition; omit on a melee-only gun. Actual angular accuracy/spread for the configuration. Convert MOA with `degrees = MOA / 60`; do not infer it from effective range. |
| `Recoil` and its companions | degrees | Mandatory for a gun that fires ammunition. See [Recoil](#recoil). |

Two kinds of `guns` definition are outside the cadence and spread requirement:

- **Melee-only weapons.** `MeleeDamage` with no `Ammo`, as the table says.
- **Signal, marker and utility devices.** Binoculars, whistles, bugles, horns,
  shouted orders, regimental standards and similar props are authored as guns that
  fire a zero-damage, massless token so the pack gets a sound or a visual cue. They
  fire ammunition in the parser's sense but are not weapons, and their `ShootDelay`
  is usually a deliberate cooldown — a trench whistle on `ShootDelay 1200` is a
  one-minute cycle, and a category `RoundsPerMin` would silently cut it to seconds.
  Leave them with an empty property block and say so in the report.

The distinction is what the token does, not what the item is called. A "flag" that
fires a real gas grenade, and a "polearm" that throws a projectile with mass, are
weapons and take the full mandatory set.

A gun whose ammunition is damage-authoritative — an energy weapon whose bolt carries
`Damage` instead of `Mass` — additionally requires its own `Damage: 1`, because the
legacy path multiplies the two. See *Energy and exotic ammunition* in
[generic-and-fictional.md](generic-and-fictional.md).

Keep shotgun dispersion representative of the full shot pattern and ordinary gun
dispersion representative of the base weapon without movement or attachment
modifiers. `MuzzleVelocity` is internally divided by 20 to obtain blocks/tick.
`RoundsPerMin` overrides legacy `ShootDelay`; its delay is `1200 / RPM` ticks.
Fractional delays are preserved and a gun fires as many times in a tick as its
delay allows, so rates above 1200 RPM are represented faithfully. Author the real
cyclic rate of a minigun or an aircraft cannon rather than clamping it.

An entry sitting at exactly `1200` is a clamping suspect, because that used to be
the ceiling. When a task touches such an entry, re-check the source: a minigun at
`1200` is wrong and should carry its real several-thousand RPM. A weapon whose
researched rate genuinely is 1200 needs no change; say which it was in the report.

### What to author when `ReloadTime` and `Dispersion` are not published

Both are mandatory for a firing gun and neither is published for most historical
weapons: the first weapons batches of this project found **no** reload time in seconds
for 29 of 30 small arms, the Lewis pan's four seconds in the 1917 *Machine Gun Manual*
being the single exception. A disclosed, derived figure is expected; silence is not an
option and inventing a different scheme per batch makes batches incomparable. Use these.

**`Dispersion` is the mechanical dispersion of gun plus ammunition**, not a
shooter-inclusive practical spread. That is what period acceptance data measures, so it
is what the authored figures mean. Convert as `degrees = MOA / 60`, and prefer a
documented acceptance standard whenever one exists - the Kar98k's 4.1 MOA, the Gewehr 98's
12 x 8 cm at 100 m from H.Dv. 240, the Lee-Enfield No. 4(T)'s 2.4 MOA are all published.
Where none exists, band by class and say so.

Those first two are **one standard, not two**: 12 cm at 100 m is 4.13 MOA, so H.Dv. 240's
rectangle and the "4.1 MOA" figure are the same requirement quoted differently. A
rectangle has two dimensions and a dispersion cone has one, so **use the larger dimension**,
the 12 cm width, which gives 0.069 degrees; the 8 cm height is 2.75 MOA, or 0.046. The
file is not consistent about this - `Gewehr 98` sits at 0.05, which is the height - and a
Mauser family figure derived from the height is half a standard, not a tighter rifle.

**Two cautions, both learned from figures this file already holds.** First, the shipped
categories are not one population: an older set of figures sits at about **twice** the
mechanical value. **The evidence for this is no longer in the file**, so do not go looking
for it. It was three duplicate pairs that each held one weapon twice, once in each
population:

| weapon | legacy | mechanical |
| --- | --- | --- |
| Kar98k | 0.15 | 0.06 (`Karabiner 98 kurz`) |
| Lee Enfield No.4 | 0.14 | 0.07 (`Lee-Enfield Rifle No. 4 Mk I`) |
| Mosin-Nagant | 0.15 | 0.07 (`Mosin-Nagant Model 1891 infantry rifle`) |

All three were merged when the duplicate labels were resolved, and each survivor now
carries the mechanical figure alone: `Kar98k` 0.068, `Lee Enfield No.4` 0.07,
`Mosin-Nagant` 0.07. The doubling was real and the caution stands - it is simply no longer
demonstrable from two live labels, which is why it is written down here.

So **never anchor a new figure on a shipped sibling without checking which population it
belongs to**; a researched figure that matches a legacy figure is twice too wide. Where a
category still carries an unreviewed legacy dispersion, it will be roughly double, and
halving it is the right first guess rather than a reason to widen a researched neighbour.

Second, a **handgun's** mechanical dispersion in the researched population falls between
roughly **0.23 and 0.35** - the Makarov's published `normalnyy boy` standard, 15 cm at
25 m, is 0.34, and it is a machine-rest figure already. A pistol authored finer than that
is claiming rifle-class mechanical accuracy and needs a published machine-rest
specification to stand on; a class band alone will not carry it.

A scoped variant differs from its base rifle
**in dispersion alone**, and takes its own category rather than sharing the base rifle's:
the project split three such pairs in its first batches. The M1903A4 had no accuracy
standard at all and is authored barely tighter than the service rifle.

**`ReloadTime` follows the feed device**, in ticks at 20 per second, and the figure is
the whole reload the player waits through. Anchor on the mechanism rather than the
weapon: a five-round charger is about 80 ticks, and the same rifle with a scope mounted
over the receiver is slower because the charger will not go in - the Warner & Swasey
Springfield takes 100 where the Type 97's left-offset sight leaves the charger clear and
keeps 80. Detachable boxes, pans and belt boxes are their own cases; the Lewis pan's
documented four seconds is 80 ticks.

A single-shot weapon slow enough that `RoundsPerMin >= 1` would still misrepresent it
puts its slowness in `ReloadTime` instead: a black-powder Berdan documented at 6 to 8
rounds a minute carries 30 RPM with a 150-tick reload, which cycles at about 8 a minute
while leaving the action itself honest.

**A modern detachable box magazine is 60 ticks**, three seconds, and no research will
change that: no manufacturer publishes a magazine-change time, and the first nineteen
modern rifles and submachine guns catalogued in this project found none between them.
Sixty ticks is the file's own `3-Second Loading Cycle (Generic)`, so the figure is
already the project's convention rather than a new invention. Do not differentiate an
AK's rock-and-lock from a straight STANAG insert: the difference is well under a
second, nothing measures it, and a per-batch guess at it makes batches incomparable.
Deviate only where a device genuinely changes the drill - a drum, a belt box, a
top-loading charger - and say what the device is.

**Semiautomatic fire has a band, like the bolt actions above.** The arcade floor
forbids authoring a semiautomatic below 30, which leaves the range open; close it on
the US manual's 45 to 65 rounds a minute maximum rate for a self-loading service rifle.
Author the low end for a heavy-recoiling or long-sighted rifle and the high end for a
light intermediate-cartridge carbine, and say which. A semiautomatic-only variant of an
automatic weapon - a sniper variant of an assault rifle, say - takes this band and not
the parent's cyclic rate, which it cannot reach.

### `PenetrationAt100m` for small arms: normalise and show the arithmetic

The key says "preferably comparable RHA", but period small-arms data is quoted against
unspecified "steel", "mild steel" or "iron", and the datasets disagree by a factor of two
to four - German armour-steel figures against the 1914 British *Field Service Pocket
Book*'s 19 mm of mild steel at 30 yards. Since the driveable armour gate is absolute,
pick one anchor and scale to it rather than mixing datasets.

This project's anchor is the documented **7.92x57 s.S. at 5 mm of steel at 100 m**
(*Du und dein Heer*, 1943). Scale from it by sectional density times striking velocity
and show the arithmetic in the row's notes. That puts full-power rifle ball at about
5 mm, a blunt heavy round such as the 16 g Mannlicher M.93 at 4, and keeps the documented
AP ladder above ball where it belongs - the .303 W Mk I at 10 mm at 100 yd and AP M2 at
10.66 mm are both published. Author nothing for pistol rounds, black-powder balls and
the like: below about 3 mm a figure and no figure behave identically.

**The scaling holds only near the anchor, and it was measured.** Against the figures the
file already carries, sectional density times velocity reproduces rifle ball almost
exactly and collapses as soon as the projectile gets heavy:

| round | the method predicts | the file carries | ratio |
| --- | --- | --- | --- |
| 7.7x56mmR .303 British Mk VII | 4.6 mm | 4.5 | **0.98** |
| 12.7x99mm .50 BMG | 7.6 mm | 20 | 2.61 |
| 12.7x108mm B-32 API | 8.3 mm | 20 | 2.42 |
| 14.5x114mm B-32 API | 9.8 mm | 40 | 4.08 |

So the method is for **full-power rifle ball of similar construction**, within roughly a
calibre of the anchor, and the error grows with mass rather than staying constant. For
heavy machine-gun ball and anything armour-piercing above rifle calibre, **take the file's
researched figures instead** - the 12.7 mm family at 20 and the 14.5 mm family at 32 to 40
- and say which row you anchored on. A 12.7 mm round derived from the s.S. would come out
roughly a third of its real penetration, and nothing in the arithmetic would look wrong.

**Sectional density times velocity under-reads a cored bullet, so step it up.** The
anchor is a lead-cored full-power round, and the formula is blind to what is inside the
jacket: it puts the steel-cored 7.62x39 PS at 2.9 mm, under the floor, for a round
documented to defeat a steel helmet at 900 m. Scale first, then add one millimetre for a
mild steel core and two for a hardened steel or tungsten penetrator, and say in the notes
that you did and what the core is. Do not step up a plain lead or lead-antimony core, and
do not step up twice for a round the AP ladder already covers with a published figure.

`ReloadTime` and `RoundsPerMin` describe different halves of the same behaviour
and are researched together. The wait after the round that empties the gun is
`max(ReloadTime, the cadence)`, so a quick reload can never make a slow action
cycle faster than it really does. How often that wait arrives is set by the
ammunition's `RoundsPerItem`: a weapon whose round is a single item reloads after
every shot, which is how launchers and break-action weapons should behave.

### Fire modes

`Mode` and `RoundsPerMin` must describe the same weapon. All modes share the one cadence.

- Write one string, default mode first: `"Mode": "FullAuto SemiAuto"`. A JSON array writes
  repeated lines, of which only the last counts, so it cannot express a list.
- Semiautomatic-only, bolt-action, lever-action, revolver, break-action and single-shot
  guns are `"SemiAuto"` and keep their practical rate.
- A real select-fire weapon lists its real modes and takes its cyclic rate. Before
  treating a gun as semiautomatic-only, check whether its maker offers a select-fire
  version of that configuration, as DS Arms does for the SA58 OSW.
- Leave `Mode` out where holding the trigger is right although the rate is low: naval and
  tank guns, autocannon, launchers, torpedo tubes, slam-firing shotguns and melee weapons.
- A pack that restricts an automatic weapon to `SemiAuto` or `Burst` may do so on purpose
  (an M16A2, a marksman variant). Do not override it without a reason. A bolt-action
  definition in an automatic weapon's category is a wrong assignment: move the item.

### Recoil

Every category with a `RoundsPerMin` carries the whole recoil block, or a pack's own `Recoil` decides, and those differ by
a factor of a hundred for one weapon. `GunCategoryRecoilTest` enforces this. Print the block with `scripts/calculate_recoil.py`,
which holds the cartridge table; never copy a value from a pack.

`Recoil = K x E^0.46`, with `E` the free recoil energy in joules of the loaded gun: `(bullet x velocity + powder x 1200 m/s)`
is its impulse (600 m/s for black powder), and the class sets `K`:

| Class | K | Random yaw range / `Recoil` |
| --- | --- | --- |
| `bolt`: bolt and lever action, single shot, musket | 1.32 | 0.3 |
| `shotgun` | 1.26 | 0.3 |
| `heavy`: anti-materiel and anti-tank rifle | 0.87 | 0.3 |
| `semi`: semiautomatic rifle | 1.12 | 0.4 |
| `rifle`: select-fire rifle and carbine | 1.12 | 0.6 |
| `smg` | 1.08 | 0.7 |
| `mg`: carried machine gun | 1.17 | 0.4 |
| `pistol`, also without a stock and automatic | 0.93 | 0.5 |
| `launcher` | tier | 0.14 |
| `mounted` | tier | 0.1 |

- `RecoilYaw` stays 0: a gun that always pulls to one side feels broken. Sideways recoil is `RandomRecoilYawRange` alone.
- `RandomRecoilRange` is 0.1 of `Recoil`, 0.15 for pistols and 0.08 for mounted weapons. The recovery and posture values are the
  same for every gun.
- Tiers, mounted: vehicle machine gun up to 8 mm 0.12, rotary 0.16, 12.7-14.5 mm 0.22, on a tripod 0.25, autocannon 0.4,
  gun of 57-155 mm 0.7, larger naval gun 1.
- Tiers, launchers: rocket 0.3, recoilless 0.35-0.45, flamethrower and other projectors 0.03, bow 0.1, crossbow 0.3, toy 0.02, flare pistol 0.6,
  single-shot grenade launcher 3.5, repeating 2.8, spigot 3.
- Energy weapons take the class of the role they play and a low value: pistol 0.6-0.95, rifle 0.65-0.8, heavy 0.9-1.1, sniper 1.2-1.4.
  Other fictional weapons take the value of their closest real gun or lore relative.
- 14 is the ceiling. A value more than 25% away from the formula needs a reason, such as a strong muzzle brake.
- A weapon that fires but should not kick, such as a thrown spear, gets the block with `Recoil` 0.
- An item in several categories takes the block from the one that names the weapon, never from two.

### Arcade rifle cadence floor

Treat historical practical rate as the starting point, then enforce a playable
minimum for ordinary shoulder-fired rifles. Bolt-action rifles use these balance
bands:

| Action | `RoundsPerMin` |
| --- | --- |
| Heavy or slow bolt action | 30–35 |
| Standard military bolt action | 35–45 |
| Fast or smooth bolt action | 45–50 |
| Straight-pull or exceptionally fast action | 50–60 |

Do not author an ordinary bolt-action or semiautomatic rifle below 30 RPM. Select
within a bolt-action band from the weapon's size, handling, action geometry and
intended role; do not present the resulting floor as a historically measured rate.
Apply the 30 RPM floor to heavy anti-materiel and anti-tank rifles as the bottom of
the heavy/slow band, and to low-rate semiautomatic rifles. Ordinary lever-action
and other repeating shoulder rifles also need an explicit mechanical or gameplay
reason to fall below 30 RPM.

This floor does not apply to artillery, vehicle or naval guns, launchers, bows,
thrown weapons, muzzle-loaders, single-shot black-powder arms, signal/utility
devices, or a deliberately exotic mechanism such as a charged fictional weapon.
For any rifle-like special weapon kept below 30 RPM, verify that its mechanism—not
merely its name, calibre or sniper role—requires the slow cadence and state the
reason in the completion report.

When reliable research and configuration-compatible game sources cannot establish
either mandatory value, author a gameplay-coherent fallback rather than omitting
it. Base it on the weapon type, action, calibre, era, barrel length, and comparable
already-categorized weapons; do not derive dispersion from effective range. Label
the value as invented in the final report.

### Muzzle-velocity ownership

Choose the primary source for each weapon/ammunition configuration before researching
velocity. Ammunition `MuzzleVelocity` / `BulletSpeed` takes precedence at runtime
when present, so a gun-category `MuzzleVelocity` is a compatible fallback rather
than a competing override:

- **Gun-authoritative:** ordinary simple guns and small arms normally own
  `MuzzleVelocity` in `gun_categories.json`. Use the exact represented barrel and
  service loading. Their ordinary ammunition categories normally omit the key even
  though they still supply projectile `Mass`.
- **Ammunition-authoritative:** autocannon belts, individually selectable cannon
  shells, missiles, and other shell-based patterns own `MuzzleVelocity` in
  `bullet_categories.json`. It is the exact projectile/load velocity for the
  represented gun or barrel. The matching gun or AA-gun category may retain a
  compatible fallback velocity, but it does not override the ammunition value.
- **Weapon-authoritative:** a gun, AA gun, or driveable may restate a shared round
  outright with `AmmoMuzzleVelocity <ammoShortName> <mps>`. This wins over both sides
  above, and it is the correct answer when one generic ammunition item is fired by
  several materially different real barrels. See
  [Per-ammo overrides](#per-ammo-overrides).

The resolved velocity combines with ammunition projectile `Mass` for kinetic damage;
keep both values consistent with the same service loading. When both sides define a
velocity, they must describe compatible configurations. When the same nominal
ammunition is fired from materially different barrels whose velocities must differ,
override on each weapon rather than trying to pick one velocity for the item.

Projectile mass, explosive filler, and penetration belong to ammunition, not gun
categories. Exact aliases and skins may share one gun category; split materially
different calibres, marks, actions, or barrel lengths.

## AA guns

For each identifiable AA gun or complete AA mounting, research and define:

| Property | Unit | Requirement |
| --- | --- | --- |
| `RoundsPerMin` | firing events per minute | Required. Use the represented mounting's mechanical cadence and interpret it with the definition's barrel behavior as described below. This overrides `ShootDelay` using `1200 / RPM` ticks, as for guns. |
| `ReloadTime` | ticks | Required. Time to reload the whole mounting, at 20 ticks per second. A multi-barrel mount reloads every barrel together and only once all of them have run dry, so research the figure for the complete mounting, not for one barrel. Together with the loaded round's `RoundsPerItem` this produces the burst-then-reload signature of a clip- or magazine-fed AA gun such as the 2 cm Flak 30 or the Bofors 40 mm. |
| `Dispersion` | degrees | Required. Convert MOA with `degrees = MOA / 60`; never derive it from range. |
| `RealMassKg` | kilograms | Required firing/operational mass of the complete represented gun and integral mounting, carriage, or shield. Exclude crew, towing vehicle, and non-integral ammunition reserves. |
| `UseRealisticVehicleHealth` | quoted boolean | Required as `"true"`. Total entity HP becomes `realisticVehicleHealthScale * RealMassKg^(2/3)`, rounded to the nearest integer with a minimum of one. |

`Health` remains the legacy fallback. If realistic health is requested without a
valid positive `RealMassKg`, the loader reports a warning and retains authored
`Health`. AA guns have one health pool, so unlike driveables there are no hitbox
weights to allocate.

`RoundsPerMin` describes firing events, not automatically the sum of every barrel's
projectile output. Inspect `NumBarrels`, `FireAlternately`, and `NumBullets` in the
actual definition:

- With `FireAlternately true`, one barrel fires per event. Use the documented total
  system rate; if the source only gives an independently cycling per-barrel rate,
  multiply by the number of barrels when the mounting actually staggers them.
- With `FireAlternately false`, every loaded barrel fires in the same event. If the
  source gives a per-barrel cyclic rate, use that rate. If it gives only combined
  projectile output, divide by `NumBarrels * NumBullets` to obtain event RPM.
- The modeled projectile output is event RPM multiplied by `NumBullets`, and also
  by `NumBarrels` for non-alternating fire. Do not multiply a documented combined
  rate a second time.

Firing events may now fall closer together than one tick, so event rates above
1200 RPM are representable and should be authored at their real value. A
simultaneous multi-barrel mounting still emits several projectiles per event, so
its projectile output remains event RPM multiplied by `NumBarrels` and
`NumBullets`.

When reliable research and configuration-compatible game sources cannot establish
AA-gun `RoundsPerMin`, `ReloadTime` or `Dispersion`, author a gameplay-coherent
fallback rather than omitting it. Base it on the gun calibre, era, mounting,
barrel count, firing mode, and comparable categorized AA guns; report it
explicitly as invented.

Projectile mass, muzzle velocity, explosive filler, penetration, and belt/shell
composition belong to the compatible `bullet_categories.json` entries because
`AAGunType` takes flight and damage data from its ammunition. Add exact
`UseAmmoGroup` mappings when a compatible ammunition family exists, and validate
both sides of the group. `Recoil`, reload timing, view limits, targeting, and sound
settings are gameplay/configuration properties, not mandatory historical category
statistics unless the task specifically includes balancing them.

## Ammunition: classify the content pattern first

Every bullet category is exactly one of:

1. Ordinary gun ammunition selected by a gun definition.
2. A mixed small-cannon/autocannon belt represented by `AddRound`.
3. An individually selectable cannon shell or missile joined through
   `AddToAmmoGroup`.
4. Dropped or released ordnance carried by a driveable: bombs, depth charges, naval
   mines, and torpedoes. See [Bombs and dropped ordnance](#bombs-and-dropped-ordnance).

Inspect `Bomb True`, `Shell True`, `Missile True`, `Torpedo True`, `WeaponType`,
`RoundsPerItem`, all consuming guns/vehicles/aircraft, and neighboring definitions
before choosing a pattern.

### Ordinary gun ammunition

Every category requires:

- `Mass`: projectile/bullet mass in grams, never complete cartridge, case,
  propellant, or loaded-magazine mass.
- `FallSpeed: 1.0` for ordinary ballistic projectiles. Omit it, or use a separately
  justified value, only for a self-propelled projectile capable of sustaining its
  flight.

  "Rocket" in the pack's name is not that test. A recoilless or spigot weapon —
  Panzerfaust, PIAT, AT4, Panzerfaust 3 — burns its propellant before the round
  leaves the tube, so the projectile is ballistic for its entire flight and takes
  `FallSpeed: 1.0` like any shell. Ask whether a motor is still burning downrange:
  a Hydra 70, an HVAR, a Nebelwerfer round or any guided missile sustains flight and
  correctly omits the key; a launcher that is a tube with a charge in it does not.

Also define when applicable:

| Property | Unit | Guidance |
| --- | --- | --- |
| `PenetrationAt100m` | millimetres | Perpendicular penetration at 100 m, preferably comparable RHA, for any small-arms round whose penetration is relevant: more than about 3 mm, which is the thinnest plate the vehicle categories authorise. That covers AP and heavy anti-materiel rounds, full-power rifle ball and intermediate-calibre AP, all of which historically defeat a splinter shield. Omit it only below that threshold, as for black-powder balls and explosive-bodied small-arms rounds, where a figure and no figure behave identically. The driveable armour gate is absolute, so a round with no figure deals **no** damage to any part with armour above 0 mm; never compress a figure to sit under an existing category, and raise the AP ladder instead so AP stays above ball for a calibre. Do not scale a light high-velocity round by muzzle energy alone, which undervalues it: penetration tracks sectional density and striking velocity. The game currently applies the authored value at every range despite the key name. |
| `ExplosiveMassTNTg` / `ExplosiveMassTNTKg` | grams / kilograms TNT equivalent | Only for explosive ammunition; derive from filler mass/composition, never total projectile mass. |
| `FlakParticles` | particle count | Legacy visual count, not fragment count or a researched historical statistic. Ball ammunition normally uses `0`. |

Normal small-arms muzzle velocity belongs to the matching gun category because
barrel length changes it. Equivalent items with the same projectile/load may share
a category despite magazine capacity differences. Split tracer, AP, incendiary,
subsonic, explosive, or otherwise materially different loadings. Do not add
`AddRound`, `AddToAmmoGroup`, or ammo-level `MuzzleVelocity` unless the content
actually uses an ammunition-authoritative cannon, shell, or missile pattern.

That prohibition is about safety of representation, not tidiness, and a batch has
already argued against it: a gun selects its ordinary ammunition through its own
definition, which enumerates exactly what it loads, while an ammunition group makes
every round in the family loadable by every consumer of it. Small-arms cartridges are
not interchangeable that way. The batch that proposed a `7.92x57mm Mauser Service
Rifle` family had itself established that an unconverted Gewehr 88 cannot safely fire
7.92x57 IS, because its bore is .318 against the later .323, and that Parabellum
pressure in a Glisenti-chambered pistol risks catastrophic failure - and its own
family would have fed both. Shared cartridges between guns are expressed by each gun
listing the round, not by a group.

### `Cartridge`: the caliber mapping

`"Cartridge": "5.56x45mm"` lets magazines of a category be converted from and to the generic
cartridge of that caliber. Valid keys are those of `EnumCartridge`.

- Set it only on the ordinary service load of the caliber. Tracer, AP, incendiary, subsonic, match and
  fictional loads stay without it, or cheap cartridges would turn into special ammunition.
- Never derive it from the label: 8x50mmR is both Lebel and Mannlicher, which are different cartridges.
- List a member that shoots something better or different (upgraded, tracer, poison, explosive, a "box"
  holding a single round) under the category's `exceptions` for `Cartridge`.

### Shells and missiles: mandatory fields

A definition with `Shell True`, `Missile True`, `WeaponType Shell`, or
`WeaponType Missile` requires:

- projectile `Mass` in grams, or `MassKg` in kilograms, unless its statistics live in each `AddRound`;
- `MuzzleVelocity` in metres per second;
- normally `FallSpeed: 1.0`, except for a self-propelled projectile capable of
  sustained flight;
- `PenetrationAt100m` in millimetres at 100 m and normal impact whenever the
  intended value is nonzero;
- `ExplosiveMassTNTg` (grams) or `ExplosiveMassTNTKg` (kilograms) TNT equivalent whenever the intended value is
  nonzero. Omit it for genuinely inert ammunition such as many APCR projectiles.

These are gameplay-critical and ammunition-authoritative when present. Continue down
the source ladder rather than leaving a nonzero value unset. A weaker
configuration-compatible value is preferable to an absent value; record the fallback
and any conversion.

### Mixed autocannon belts with `AddRound`

Use `AddRound` only when one ammunition item contains multiple round types and its
definition has `RoundsPerItem > 1`. Each array element becomes one repeated legacy
line:

```json
"AddRound": [
    "AP 1 162 0 800 45",
    "HE 2 135 16 835 0"
]
```

The exact positional format is:

```text
<name> <count> <massG> <explosiveMassGTntEq> <muzzleVelocityMps> <penetrationAt100mMm> [tracerParticle]
```

Author all six ballistic tokens; an optional seventh token selects a tracer particle:

- `name`: one-token round abbreviation; exact designations such as
  `Pzgr.L'Spur` and `Sprgr.` are allowed.
- `count`: positive number of consecutive shots in the repeating pattern.
- `massG`: projectile mass in grams.
- `explosiveMassGTntEq`: grams TNT equivalent; use `0` deliberately for an
  inert round.
- `muzzleVelocityMps`: exact projectile/load velocity in metres per second.
- `penetrationAt100mMm`: normal-impact millimetres at 100 m; use `0` only when no
  modeled armour penetration is intended.
- `tracerParticle`: optional single-token particle name, such as
  `flansmod.fmtracerred` or `flansmod.fmtracergreen`. Fill every preceding numeric
  column before adding it; omitted particle tokens retain legacy trail behavior.

Prefer a documented service belt. If none can be established, inspect every gun,
ground vehicle, and aircraft consuming the item. Bias an inferred belt toward AP
for principally ground-vehicle use and toward HE for principally aircraft use. A
repeating `1 AP : 1 HE` belt is an acceptable final gameplay default for genuine
shared use. Report inferred composition.

An `AddRound` category omits top-level `Mass`, `ExplosiveMassTNTg`/`ExplosiveMassTNTKg`, `MuzzleVelocity`,
and `PenetrationAt100m`; each active round supplies its own values. It still normally
has category-level `FallSpeed: 1.0`. Because `AddRound` accumulates with lines from
the definition and other categories, inspect every affected definition and avoid
accidentally appending a second belt. Validate `RoundsPerItem`, positional fields,
and the total repeating count.

#### Tracer entries in mixed belts

When researching or maintaining a mixed belt, assess which actual entries contain
tracers, including aircraft ammunition. Use the exact projectile designation and
sources: `AP-T`, `API-T`, `HEI-T`, and `L'Spur` are useful research clues, but the
runtime does not infer a tracer from the name. Add the optional particle token to
verified tracer entries. If a belt needs a newly introduced tracer loading,
research that loading's own mass, filler, velocity, and penetration before changing
the mix. Preserve existing counts and ballistics when only enabling the visuals of
an already identified tracer round.

Keep tracer placement aligned with the documented belt sequence. All entries may
be tracers in an all-tracer belt; stealth belts may have none. Do not impose a
universal one-in-four or one-in-five pattern. Record inferred mixtures and any
unresolved tracer identities. Choose a documented visible color when available;
otherwise report the chosen color as a presentation convention, without claiming
historical certainty or inventing a faction-wide rule.

For example, the following keeps one AP tracer followed by two ordinary HE shots:

```json
"AddRound": [
    "AP-T 1 162 0 800 45 flansmod.fmtracerred",
    "HE 2 135 16 835 0"
]
```

The numbers illustrate syntax, not a researched service loading. Each shot in an
entry's `count` uses that entry's particle. `AddRoundForAmmo` accepts the same
optional final token after its leading ammunition short name and six belt columns;
its replacement belt replaces the original per-entry tracers too. A replacement
entry without a tracer does not inherit the original entry's particle. Scalar
ammunition overrides keep the original belt's tracer settings.

Inspect existing `TrailParticles`, `AlternateTrailParticles`, and tracer-beam
settings as well: unmarked entries retain those effects, while per-entry tracers
replace particle trails on their own shots and beams remain independent. Report
settings that would unintentionally make ordinary rounds glow. Per-entry tracers
need no `HasAlternateModel` or `AlternateBulletLoad`; reserve those legacy keys for
content that actually uses their independent alternate-round pattern. Validate
particle names against the current particle dispatcher and document the syntax in
the wiki when the supported format changes. Static validation cannot establish
in-game tracer visibility, density, or color; report when that visual check remains
outstanding.

### Individual cannon shells and ammunition groups

Use one category per selectable AP, APCR, HE, HEAT, smoke, missile, or other exact
round. The item supplies its own statistics and joins a compatible cannon family:

```json
"75mm Pzgr.39": {
    "properties": {
        "AddToAmmoGroup": "75mm KwK/PaK 40",
        "Mass": 6800,
        "MuzzleVelocity": 770,
        "FallSpeed": 1.0,
        "ExplosiveMassTNTg": 29,
        "PenetrationAt100m": 143
    },
    "items": [
        "shell_shortname"
    ]
}
```

- `AddToAmmoGroup` is the exact canonical compatible-ammunition family consumed by
  `UseAmmoGroup`. Matching is case-insensitive and names may contain spaces. Group
  weapons only when ammunition is actually compatible, not merely similar in
  calibre.
- Strongly prefer ammo groups for shells used exclusively by consumers whose primary
  weapons have materially equivalent statistics. Define the primary-weapon family
  by giving every compatible shell that family's `AddToAmmoGroup`, then give every
  gun, AA gun, or driveable consumer the matching `UseAmmoGroup`. Name and scope the
  group for the weapon family, not for a broad calibre that includes materially
  different guns. This is the normal representation for the equivalent-stat case
  that does not require per-ammo overrides.
- `Mass` is complete fired projectile/shell mass in grams, excluding case and
  propellant. Author it in grams as `Mass`, or in kilograms as `MassKg` — the two are the
  same stat at different scales, so never set both.
- `MuzzleVelocity` is for this exact shell from the represented gun.
- `FallSpeed` is `1.0` for ballistic shells; sustained-flight projectiles are the
  exception.
- `ExplosiveMassTNTg` (grams) or `ExplosiveMassTNTKg` (kilograms) is the TNT equivalent of
  the bursting charge and is omitted only for genuinely non-explosive rounds. Pick whichever
  key keeps the number readable: grams below 1 kg, kilograms at or above it.
- `PenetrationAt100m` is millimetres at 100 m and normal impact, omitted only when
  zero is intentional.
- `FragType` is optional. For explosive cannon shells, use the supported enum that
  describes construction—usually `HE_SHELL`—rather than guessed numeric tuning.

Do not model an individually selectable shell as a mixed belt, or split a mixed
belt into ammo-group items when those rounds are not individually selectable.

`UseAmmoGroup` and `AddToAmmoGroup` are repeatable. Represent multiple values as a
JSON array so each becomes a separate legacy line:

```json
"UseAmmoGroup": [
    "75mm KwK/PaK 40",
    "Compatible 75mm Smoke"
]
```

Never place several group names after one legacy `UseAmmoGroup`; the parser treats
the entire remainder as one name. Validate membership in both directions and check
for duplicate ammunition after combining groups. Every vehicle with a real main
gun should use an existing matching group when its shells already define one. Do
not invent an empty group or attach an incompatible group; if no group exists,
leave it unset and report the missing cannon family unless the task includes adding
the shell categories.

## Per-Ammo Overrides

A gun, AA gun, or driveable can restate what one shared ammunition item does out of
its own barrel. These are weapon-category properties and belong in
`gun_categories.json`, `aagun_categories.json`, `vehicle_categories.json`, or
`plane_categories.json` — never in `bullet_categories.json`.

| Property | Format | Overrides |
| --- | --- | --- |
| `AmmoMass` | `<ammoShortName> <grams>` | the round's projectile mass |
| `AmmoMuzzleVelocity` | `<ammoShortName> <metresPerSecond>` | the round's muzzle velocity |
| `AmmoExplosiveMassTNTg` / `AmmoExplosiveMassTNTKg` | `<ammoShortName> <gTntEquivalent>` / `<ammoShortName> <kgTntEquivalent>` | the round's bursting charge, and the blast derived from it |
| `AmmoPenetrationAt100m` | `<ammoShortName> <millimetres>` | the round's armour penetration |
| `AddRoundForAmmo` | `<ammoShortName> <name> <count> <massG> [explG] [mps] [mm]` | the round's whole `AddRound` belt, replacing rather than appending |

All five are repeatable, so use a JSON array when a weapon restates more than one
ammunition:

```json
"UseAmmoGroup": "75mm KwK/PaK 40",
"AmmoMass": [
    "44_75apshell 6800",
    "44_smallheshell 5700"
],
"AmmoMuzzleVelocity": [
    "44_75apshell 770",
    "44_smallheshell 770"
]
```

Rules that matter when authoring them:

- The short name is the ammunition's **own `ShortName`**, matched case-insensitively.
- Each ammunition is overridden individually. Overriding one round says nothing about
  the others the weapon accepts.
- Resolution is against the weapon that fires. A driveable's own bank uses the
  driveable's overrides; the same driveable firing through an `AddGun`/`PilotGun`
  mount uses that gun's. Overrides never cascade from a driveable into its mounts, so
  put them on whichever definition actually declares the ammunition.
- Precedence per field: the scalar override, then `AddRoundForAmmo`, then the
  ammunition's own `AddRound`, then the ammunition's own top-level value, then for
  velocity only the weapon's `BulletSpeed`.
- An override may give a mass to a round that had none, which puts that round on the
  kinetic scale for that weapon alone. Use this deliberately, not accidentally.
- Inspect the complete consumer set reachable through both source definitions and
  category-supplied ammunition. A vehicle, gun, or AA gun **must** provide coherent
  per-ammo overrides for every shell it can fire when that shell is generic, or when
  it is shared with a materially different primary weapon whose real projectile
  mass, muzzle velocity, explosive filler, penetration, or belt composition differs.
  This includes broad shared items such as `44_SmallHEShell` and `44_75APShell`.
  Overrides may be omitted only when the shell is used exclusively by consumers
  whose primary weapons have materially equivalent statistics: for example,
  `WW2_Shell_German75mmAP` when it is exclusive to the 75 mm KwK 40 L/48 family, or
  `WW2_Shell_German88mmAP` when it is exclusive to the near-equivalent 88 mm KwK 36
  L/56 and FlaK 36. See [generic-and-fictional.md](generic-and-fictional.md) R3.
- Keep an overridden set coherent: a weapon that restates velocity and penetration
  but leaves the item's mass alone is describing two different shells.

### Removing Ammunition

`RemoveAmmo <ammoShortName>` drops a round from a weapon. It is repeatable, one line
may name several rounds, and it is applied after `Ammo`, `AddAmmo` and every
`UseAmmoGroup`, so it takes precedence over all three.

Use it when a pack has handed a weapon ammunition it plainly could never fire - a
20.3 cm main battery fed the ship's 2 cm AA shell, say - or when a category
deliberately narrows what a weapon accepts. Do **not** use it merely because a round
is generic: shared generic ammunition is a per-ammo override problem, not a removal
problem, and removing it would leave a consumer with nothing to fire. Never remove a
weapon's only remaining ammunition.

```json
"Ammo": "ships_shell_german20cmhe",
"RemoveAmmo": "ships_shell_german20mmaa"
```

## Bombs And Dropped Ordnance

`bullets` definitions whose `WeaponType` resolves to `BOMB` or `MINE`, including the
legacy `Bomb True` shorthand, are ammunition in `bullet_categories.json`, not
grenades. They are researched like grenades — the value that matters is the
explosive charge — but they carry a bomb's mass, they are released from a driveable
rather than thrown, and their `Fuse` means something different.

Torpedoes (`Torpedo True`) and depth charges are usually authored as bombs or
missiles by the pack. Follow the definition, not the name.

### Mandatory and expected fields

| Property | Unit | Requirement |
| --- | --- | --- |
| `ExplosiveMassTNTg` / `ExplosiveMassTNTKg` | grams / kilograms TNT equivalent | Mandatory for every bomb with a charge. Derive from filler mass and composition, never from the bomb's total weight. Omit only for genuinely inert practice or ballast stores. |
| `FragType` | enum | Required. Chosen from casing construction, not from the word in the name. |
| `Mass` / `MassKg` | grams / kilograms | Expected. For a bomb this is the **complete filled store**, because the whole bomb is what falls and strikes — unlike a shell, where case and propellant are excluded. It enables the kinetic system for direct hits. |
| `FallSpeed` | multiplier | `1.0` for a free-fall bomb. A retarded, parachute-braked, or glide store is the exception; reduce it or use `DragInAir` and report the choice. |
| `PenetrationAt100m` | millimetres | Only for armour-piercing and semi-armour-piercing bombs with a real deck- or concrete-penetration figure. Omit for ordinary general-purpose bombs. |

Do not author `MuzzleVelocity` or `BulletSpeed` for a gravity bomb; it is released
at the carrier's velocity and an authored value overrides that. Rocket-boosted and
glide weapons are the exception and are usually `Missile` definitions anyway.

### `Fuse` on a bomb is not a grenade fuse

For a grenade, `Fuse` is the nominal timed delay after which it detonates. For a
bullet-type entity, `Fuse` is a **maximum airborne lifetime in ticks**, after which
the projectile is removed and detonates in mid-air. It is a self-destruct ceiling,
not a historical arming delay.

Consequences:

- Do not convert a bomb's real arming or delay-fuse time into `Fuse`. A 0.01-second
  instantaneous nose fuse authored as `Fuse 0` would be ignored; authored as a small
  number it would detonate the bomb the instant it leaves the aircraft.
- Leave the definition's authored value alone for an ordinary impact-fused bomb.
  Packs typically use 200 ticks. Gravity is real at `9.81 / 400` blocks per tick
  squared, so ten seconds of fall covers far more than the world's build height and
  the cap never fires in practice.
- Author `Fuse` in a category only when the ordnance genuinely has a timed function
  the lifetime cap can represent: a depth charge set to a stated depth, an airburst
  or dispenser store, or a delayed-action mine. Convert as `ticks = seconds * 20` and
  say in the report what the timer represents.

### Charge-to-weight ratio method

Most bomb sources give a nominal weight and a filler, not a TNT equivalent. Derive
`ExplosiveMassTNTg`/`ExplosiveMassTNTKg` as:

```text
explosiveMassKgTnt = totalBombMassKg * chargeToWeightRatio * tntEquivalenceFactor
```

Use the documented filler mass whenever one exists. Fall back to the construction's
ratio band only when it does not, and report the fallback.

| Construction | Charge-to-weight ratio | Usual `FragType` |
| --- | --- | --- |
| General-purpose bomb | 0.45 – 0.55 | `GP_BOMB` |
| Light-case / high-capacity blast bomb | 0.70 – 0.80 | `LOW_FRAG` |
| Fragmentation bomb | 0.10 – 0.20 | `HIGH_FRAG` |
| Semi-armour-piercing bomb | 0.20 – 0.30 | `THICK_CASE` |
| Armour-piercing / penetrator bomb | 0.05 – 0.15 | `THICK_CASE` |
| Depth charge | 0.35 – 0.55 | `LOW_FRAG` |
| Naval mine | 0.30 – 0.50 | `LOW_FRAG` |
| Torpedo warhead section | as documented warhead mass | `THICK_CASE` |
| Cluster dispenser | see below: burster only, or the submunition sum | `AIRBURST_AP` |
| Incendiary bomb | charge is the incendiary fill | `LOW_FRAG` |

Then apply the filler's TNT equivalence: Amatol 80/20 about 0.90–1.0, TNT 1.0,
Tritonal about 1.05–1.10, Trialen about 1.20–1.30, RDX and Composition B about
1.30–1.35, Torpex about 1.40–1.50. Record the composition and the factor.

**A cluster or submunition dispenser is authored from what the pack actually models**,
and the discriminator is whether the submunition exists as its own definition.

- The pack ships a submunition definition the dispenser spawns: the dispenser sets its
  own `ExplosiveMassTNTg`/`ExplosiveMassTNTKg` from **its own burster only**. The
  submunition carries its own charge in its own category, and authoring the total payload
  on both double-counts the damage.
- The pack models the dispenser as a **single store** with no submunition definition:
  author the **sum of the submunition charges**, because nothing else will ever carry
  them and the burster alone would misreport the weapon by an order of magnitude.

Say in the row which case it is and what you looked at to decide. A dispenser whose
payload mass is published but whose filler is not takes the fragmentation band from the
table above, applied to the payload rather than to the all-up mass.

Nuclear and thermonuclear stores need no special treatment in the category. Author
the real yield as kilograms of TNT equivalent like any other charge - a 50 Mt device
is `50000000000` - and let the server's `maxExplosionRadius` setting bound what is
actually simulated. That ceiling is a performance guard applied to every detonation's
radii at runtime; it leaves the authored charge, and therefore the damage, honest.
Never bake a gameplay cap into `ExplosiveMassTNTg`/`ExplosiveMassTNTKg`: doing so silently misreports the
weapon and cannot be tuned per server.

### Grouping and splitting

Split by nominal weight and construction: an SC 250 and an SC 500 are separate
categories, and a 500 lb GP bomb and a 500 lb SAP bomb are separate categories.
Do not split by carrier aircraft, by icon, or by which weapon bank the pack put the
store in. Exact aliases across packs share one category.

Generic bombs whose only stated property is a nominal weight follow the generic
doctrine in [generic-and-fictional.md](generic-and-fictional.md); the ratio table
above is the correct derivation for them, using the general-purpose band unless the
definition says otherwise.

### When two shipped labels already describe the same thing

The files were built in waves and hold parallel categories for a few subjects:
`Kar98k` beside `Karabiner 98 kurz`, `12-gauge 00 buckshot shell (9 pellets)` beside
`18.5x70mmR 12 Gauge 00 Buckshot`, `.32 ACP (7.65x17mm Browning) FMJ` beside
`7.65x17mm Browning .32 ACP`. A new row that belongs to such a subject goes into **the
label that already has more items**, and the duplicate is named in the report so a
maintainer can merge the pair. Do not author a third, and do not pick on which label
reads better: item count is the tie-break because it is the one that minimises how much
has to move when the pair is finally merged.

**That tie-break decides where a new row is filed, and nothing else.** When the pair is
actually merged, the surviving label is the one that names the subject **correctly**, and
item count does not enter into it - a category label is an identity key, so a merge is
the moment to drop a wrong designation rather than entrench it. Two batches read the rule
the other way and kept the wrong name because it held more items. Where a weapon family
is already named consistently in the file, follow that family: the Japanese naval guns
are written `3rd Year Type` even though most gun labels lead with a millimetre calibre.

## Grenades

Research and define:

| Property | Unit | Guidance |
| --- | --- | --- |
| `ExplosiveMassTNTg` / `ExplosiveMassTNTKg` | grams / kilograms TNT equivalent | Mandatory for every grenade with an explosive charge. Use an exact TNT-equivalent figure when available; otherwise derive it from documented filler mass and composition using a defensible TNT-equivalence factor. Omit only when the grenade has no explosive charge. |
| `FragType` | enum | Choose from casing/design and intended fragmentation: `LOW_FRAG`, `STD_FRAG`, `SLEEVE_FRAG`, `HIGH_FRAG`, `IED_SHRAPNEL`, `HE_SHELL`, `HE_GRENADE`, `GP_BOMB`, `THICK_CASE`, `AIRBURST_AP`, or `PREFORMED`; `DEFAULT` opts out of fragments. Casing construction, rather than charge alone, sets effective fragment count and injury. |
| `FragPattern` | enum | Author only when distribution is specifically non-radial: `HORIZONTAL_BAND` for bounding mines, `FORWARD_FAN` for directional mines, or `FORWARD_CONE` for forward airburst subprojectiles. |
| `FragCount` / `FragMetalMassg` | effective fragments / grams | Use documented preformed count or casing metal mass when the preset or projectile-mass estimate is inappropriate. These are physical inputs, not per-item damage-radius targets. |
| `ThrowSpeedMs` | m/s | For hand-thrown items, the full-power overhand speed of a fit soldier; human maximum is about 25-28 m/s. Bands: compact grenades up to about 450 g 25-26, stick grenades 27 (handle leverage; 24 when heavier, about 800 g), 500-650 g grenades and smoke canisters 23-24, 700-800 g 22, bottles and awkward 1-1.5 kg items 16-20 (a handle helps), 2 kg bundled or anti-tank charges 13-14, satchels 8. Fictional items without a defensible mass use the 500 g band. In game, 24 m/s at full charge reaches about 40 m. Launched grenades, mines and placed charges keep their own values. |
| `Fuse` | ticks | Use nominal timed delay multiplied by 20. Omit for impact, proximity, mine, or other non-timed behavior and when timing cannot be established defensibly. |

Distinguish nominal fuse delay from tolerance range. A fragmentation sleeve changes
`FragType`; it does not automatically alter explosive mass. Determine fragmentation
from physical construction and intended behavior, not only from the word
"fragmentation" in a name. Never use total grenade weight as filler mass or assume
TNT when a different charge is documented; record the composition, conversion, and
any lower-tier source in the task report.
