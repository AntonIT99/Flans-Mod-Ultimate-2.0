---
name: add-vehicle
description: Add or remodel a vehicle, towed gun or plane of Wolff's packs from research to the tested pack (references, model, camouflage, icons, sounds, definition, armour), with a modelling kit and the Tiger Ausf. H1 as example; not for the Star Wars pack, which has a skill of its own, or for single definition, hitbox, category or effect changes.
---

# Add a vehicle

Takes a vehicle and its exact variant, such as "Tiger Ausf. H1 as built in February 1943". Paths begin at the root of the main repository, those of
scripts and references at this skill.

The norms are in [docs/vehicle-norms.md](../../../docs/vehicle-norms.md) (scale, boxes, texture, tracks, weapons), [docs/icon-norms.md](../../../docs/icon-norms.md)
and the `AGENTS.md` of the pack. This skill holds the way of working and does not repeat them. Where they disagree, the norms win: correct the skill.

| Read | For |
| --- | --- |
| [references/research.md](references/research.md) | Steps 1 and 2 |
| [references/model.md](references/model.md) | Steps 3 and 4 |
| [references/paint-and-icons.md](references/paint-and-icons.md) | Step 5 |
| [references/definition-and-sounds.md](references/definition-and-sounds.md) | Steps 6 and 7 |
| [references/game-check.md](references/game-check.md) | Step 8 |
| [references/planes.md](references/planes.md) | Everything that differs for a plane, and aircraft guns for the hand |

| Script | For |
| --- | --- |
| `scripts/vehicle_kit.py` | Boxes of any shape in metres, texture layout, painting, pictures, icons, writing of the model class |
| `scripts/tiger_ausf_h1/` | The example: `model.py` geometry, `paint.py` six schemes, `build.py` writes class, skins, icons and track points |
| `scripts/tiger_ausf_e/` | Two production states in one model: built on the H1, with parts that only the skins of their state show |
| `scripts/panzer_iv_ausf_h/`, `scripts/panzer_iv_ausf_j/` | A medium tank with skirts, some of them wire mesh, `sounds.py`, and on the J a mount for a handheld machine gun |
| `scripts/panzer_iv_early/` | The eight versions before the H, built backwards from its model: `build(kind)` names the parts to leave out and adds those of the older tank |
| `scripts/panzer_i/` | Small tanks armed with machine guns only, and the overlapping road wheels of the later ones in `kniepkamp.py`. `sounds.py` cuts three engines |
| `scripts/panzer_ii/` | A light tank with a turret off the middle of the hull and an autocannon. Families of hulls share turret, gun and fittings. `late.py` holds the versions with overlapping wheels: tables of dimensions, one function for hull, running gear and turret |
| `scripts/panzer_iii/` | Thirteen versions from one `build(kind)`, edited backwards and forwards from the Ausf. E, with skirts on hull and turret as one attachment. `paint.py` lets the painter of the Panzer IV draw what both tanks share |
| `scripts/stug_iii/` | A gun in the hull: turretless superstructure on the hull and running gear of the Panzer III, whose script it edits. Superstructure, cupola, mantlets, gun and roof mounts are functions of their own that `moved()` puts on another hull. The Ausf. A to F/8 show a second, lower superstructure, a short gun, and one vehicle with two guns as states. The StuH 42 is the Ausf. G with another barrel; `sounds.py` cuts its shot and two-part reload |
| `scripts/jagdpanzer_iv/` | Casemates on the hull of the Panzer IV: three versions with a new sharp bow and one on the old hull. `build(kind)` keeps the parts named in `KEPT`, and the hatches in the hull are doors |
| `scripts/panzer_38t/`, `scripts/panzer_35t/` | Riveted light tanks: rows of rivets by edge in `paint.py`, a bow gun, and eight versions from one `build(kind)`. `czech_parts.py` holds their shared machine gun, spare links, leaf springs, track link and the run of the track |
| `scripts/jagdpanzer_38t/` | A tank destroyer on parts of the Panzer 38(t): gun in the hull with limits of its own to both sides, sloped casemate, roof mount for a handheld machine gun, three production states in one model (`only` may name several) |
| `scripts/guns.py` | Gun barrels that several vehicles share |
| `scripts/stug_iv/` | Two finished vehicles joined: hull of the Panzer IV and superstructure of the StuG III, each painted by its own painter. Four production states in one model, shown by the skins |
| `scripts/sturmpanzer_iv/`, `scripts/stuh43.py` | An armoured box with sloped sides on the hull of the Panzer IV: early and late fighting compartment, five production states in two models. `stuh43.py` holds ball, sleeve and barrel of the howitzer, which shares shells and sounds with the sIG 33 |
| `scripts/stuig_33b/` | A box of flat plates on the hull of the StuG III, with the sIG 33 of `howitzers.py` behind a slot: what lies inside is dropped. Its painter wraps that of the StuG III and adds its own plates |
| `scripts/flammpanzer_iii/`, `scripts/flame_guns.py` | Panzer III Ausf. M with a flame gun. `sounds.py` cuts short overlapping pieces of a roar, since a vehicle's gun has no sound loop; `fuel.py` draws the drum |
| `scripts/panther/` | Four variants from one `build(kind)`, each with an early and a late state. The pattern for a family of vehicles that appears together |
| `scripts/jagdpanther/` | A casemate on the hull of the Panther, with the mantlet collar and four production states in two vehicles. It removes the turret and takes hull, tracks, skirts and rear of the finished Ausf. A and G |
| `scripts/bergepanther/` | A recovery tank: the Panther hulls opened at the top, with winch, platform, crane and raised spade. Parts under a platform show when the doors are open. `gun_post()` holds a handheld machine gun on a post |
| `scripts/marder_ii/`, `scripts/marder_iii/` | Five self-propelled guns with an open fighting compartment, on hulls stripped from the finished Panzer II and Panzer 38(t): `open_parts.py` removes parts by their note and holds plates with an inner side, seats, ammunition and radio sets. `spg_build.py` is the build of both |
| `scripts/at_guns.py`, `scripts/gun_paint.py`, `scripts/at_gun_sounds.py` | The 7.5 cm Pak 40, the 7.62 cm Pak 36(r) and the 4.7 cm Pak(t): shield, cradle and barrel as functions of their own, for any carriage, with their painter and sounds |
| `scripts/grille/` | Two versions of a self-propelled howitzer on the hulls of the finished Marder III, whose painter it uses with schemes of its own; names and words on the sides |
| `scripts/wespe/` | A hull of its own on the wheels of the finished Panzer II, in real metres, with a trial vehicle and three production states shown by the skins; a curved shield that turns with the gun |
| `scripts/panzerjaeger_i/` | A gun behind a fixed shield on the hull of the finished Panzer I, whose closed top is opened; two shields, aerial and winter parts shown by the skins |
| `scripts/flakpanzer_38t/` | An eight-sided compartment with folding walls on the hull of the finished Marder III Ausf. M; `turned` lowers a wall about its hinges |
| `scripts/howitzers.py`, `scripts/howitzer_sounds.py` | The 15 cm sIG 33 and the 10.5 cm leFH 18 in the same way: mount, cradle and barrel for any carriage, and the sounds of the sIG 33; `gun_paint.py` paints them too |
| `scripts/towed_guns/`, `scripts/carriages.py` | The towed Pak 40 and leFH 18: wheels with real gaps between the spokes, split trails, spades and aprons. `stance` closes the trails for towing, and the class holds both positions; the muzzle brake of the leFH 18 M is shown by the skins |
| `scripts/flak_guns.py`, `scripts/flak_sounds.py` | The 2 cm Flak 38, the Flakvierling 38, the 3 cm Flakvierling 103/38 and the 3.7 cm Flak 43: guns, mounts, shields, magazines and sights as functions of their own, with their sounds; `gun_paint.py` paints them. Also the triangular base of the Flak 38 and its trailer Sd.Ah. 51 |
| `scripts/heavy_flak.py`, `scripts/towed_flak/` | The 8.8 cm Flak 36 with the fuze setters of Flak 36 and 37, cross-shaped carriage and trailer Sd.Ah. 202, and the build of the towed 2 cm Flak 38 and 8.8 cm Flak 36. `stance` puts a gun on the ground or on its trailer, and the class holds both positions |
| `scripts/flakpanzer_iv/` | Six anti-aircraft tanks on three finished hulls: open turrets lofted from rings of points, a floor sunk through the roof of the hull for guns that need the room, folding walls as the door of the vehicle, guns that point at the sky in the icon |
| `scripts/hummel/`, `scripts/dicker_max/`, `scripts/sturer_emil/` | Four heavy self-propelled guns, open at the top, built by `spg_build.py`. `hummel/` holds the lengthened hull of Panzer III and IV with the engine in the middle, which Hummel and Nashorn share |
| `scripts/heavy_guns.py`, `scripts/heavy_paint.py`, `scripts/heavy_gun_sounds.py` | The 15 cm sFH 18, 8.8 cm Pak 43/1, 10.5 cm K 18 and 12.8 cm K 40 on their mounts, with their painter and sounds |
| `scripts/tiger_ausf_b/` | Two turrets on one hull, each a vehicle of its own with two production states. Sloped plates, turrets lofted from rings of points, side guards as attachment |
| `scripts/tiger_p/` | One hull along its history: two turret tanks with the engines at the rear, then two tank destroyers with the engines in the middle and the casemate at the rear. `build(kind)` takes the turret from the Tiger Ausf. H1 |
| `scripts/jagdtiger/` | Hull of the Tiger Ausf. B made longer under a casemate, with a second running gear and a second gun as vehicles of their own. Gun in a fixed casemate, machine gun on the engine deck |
| `scripts/sturmtiger/` | Hull and painter of the Tiger Ausf. E under a casemate, prototype and production in one class. Mortar right of the middle, rocket launch through a ring of vents |
| `scripts/plane_kit.py`, `scripts/bf_109/` | Planes: lofted hull and wings, moving parts, and the Bf 109 with 36 versions from eight models. Tables feed definitions and categories, `machine_guns.py` makes its guns for the hand |
| `scripts/type_vii_c/` | A submarine: hull lofted from a table of stations, `collision.py` derives the walkable hull (`AddCollisionMesh`) from the same table, `sounds.py` cuts diesels, torpedo launch and deck gun |
| `scripts/bismarck/`, `scripts/ship_kit.py` | A battleship with 40 mounts, one pixel per unit. `model.py` holds the table `TURRETS` with pivot and rest bearing of each mount; `layout.py` derives seats, muzzles, hitboxes, sights, muzzle blasts and the walkable hull from it and writes them into the definition, or draws them over the model |
| `scripts/torpedoes.py` | Model, skins and icons of the 53.3 cm torpedoes |
| `scripts/fw_190/` | 23 versions from three models, for a radial engine and the long nose of the Dora. The one to copy for the next plane: its `definitions.py`, `stores.py` and `categories.py` hold little more than tables |
| `scripts/bf_110/` | 27 versions from four hulls, with two engines, twin fins, a rear gunner, radar antennas and guns that fire upwards. The one to copy for a plane with a crew or more than one engine |
| `scripts/plane_definitions.py`, `scripts/plane_stores.py`, `scripts/plane_categories.py`, `scripts/plane_sounds.py` | What all planes share: the type file of a plane with tail wheel, launchers, belts and bombs, names and item models, icons of ammunition and parts, categories, engine and gun sounds |
| `scripts/cat_parts.py` | What Panther and Tigers share: track path and link, steel wheel, cupola, ball mount, bow gun, fans, light muzzle brake, spare links, ring and mount of the anti-aircraft gun |
| `scripts/markings.py` | Balkenkreuz, tactical numbers, words, stencils, bolts and seams for `paint.py` |
| `scripts/sdkfz_251_ausf_d/` | An open half-track: interior, doors, steered front wheels, steering wheel and two mounts for handheld machine guns. `sounds.py` makes its engine sounds |
| `scripts/sdkfz_251_variants/` | Seven weapon carriers on the finished Sd.Kfz. 251 Ausf. D, whose painter they use. `halftrack_guns.py` beside it holds their guns: 8 cm GrW 34, 7.5 cm K 51, 3.7 cm Pak 36, 2 cm Flak 38 on its floating mount, MG 151 triple mount and the flame guns. Guns that a passenger aims (`turrets`) are drawn pointing forward, also at the side of the vehicle: the seat's `Passenger` range turns them outwards, and the painter does so only for pictures |
| `scripts/mortar_sounds.py` | Shot and loading of the 8 cm GrW 34, from recordings of Gates of Hell or Forgotten Hope 2 |
| `scripts/transport_vehicles/` | Unarmoured vehicles: the lorry Opel Blitz, the Kübelwagen and the half-track Sd.Kfz. 7, with tops and windscreens that the skins show up or folded. `truck_parts.py` holds thin sheet, mudguards, steered wheels, lamps, tools and tow hook, `truck_paint.py` glass, canvas, planks, leather and number plates, `preview.py` draws one scheme from any side |
| `scripts/half_tracks_light/` | The light half-tracks on the Demag D7 chassis (`demag.py`): Sd.Kfz. 10 and 10/5 (`sdkfz_10.py`, `paint_open.py`), and the Sd.Kfz. 250 Ausf. B with five sets of weapons on one hull (`sdkfz_250.py`, `paint_armour.py`). In a compartment this short, two machine gunners only fit if one mount stands beside the centre line |
| `scripts/neubaufahrzeug/` | Two main turrets with two cannons each on one hull, and small turrets that aim with a seat of their own (`turrets.py`) |
| `scripts/maus/` | A large, plain hull with side plates in front of the running gear, a round turret front cut by slanted sides, and two cannons in one mantlet. Two patterns on hull and turret in one scheme |
| `scripts/tank_paint.py` | `Painter`, the part of `paint.py` that every tank shares: steel, tools, track links, wear, dust. Start new tanks from it |
| `scripts/cannon_icons.py` | Icons of tank guns that are items, because they are the second cannon of a turret |
| `scripts/camouflage.py` | The patterns that several vehicles share |
| `scripts/shells.py` | Projectile models with a glowing tracer, a skin for each kind of round, one entry in `GUNS` per calibre. Also the icons of magazines and belts |
| `scripts/compare_reference.py` | Overlap of the silhouettes with a reference mesh, and cross-sections of both |
| `scripts/sound_kit.py` | Seamless loops, engine start that runs into the idle, distant shots, levels, Ogg files |

They need Python with numpy and Pillow, and ffmpeg for sounds. Run them in the root of the repository. When several processes paint at the same time, set
`OPENBLAS_NUM_THREADS=1`, or they block each other and take minutes instead of seconds.

## Order of work

1. **Settle the variant**: one Ausführung and one month of production, on which all details agree. A pack item that already exists keeps its
   `ShortName`, so that saved vehicles and recipes live on. If the request leaves the variant open, choose one and say why.
2. **Research** dimensions, details, armour, performance and camouflage, and measure the reference games.
3. **Model** in `scripts/<vehicle>/model.py`, a copy of the nearest finished one. A later variant imports the model of the first one and replaces
   only the parts that differ.
4. **Compare** with a reference mesh. Explain every difference: ours is wrong, theirs is wrong, or it is below our level of detail.
5. **Paint** the schemes the variant really wore, then make the icons from the painted model.
6. **Sounds**: engine, drive, turret, gun, shot, reload. From War Thunder, otherwise Gates of Hell, otherwise Forgotten Hope 2, whose version always goes into the
   resource pack "FH2 sounds" too. Check first which files may be published.
7. **Definition** and category, with the same researched armour in both, and every kind of ammunition the gun really fired. Name, description and lang
   files in step: full historical name, and a tooltip with all designations, the time of production and the number built (`docs/vehicle-norms.md`).
8. **Check in the game**, if the user asked for a test. The compiler and the unit tests do not see a tank in pieces.
9. **Finish**: changelog, Focused validation on both versions, static analysis once at the end, commits of pack and main repository.

Show the user pictures after steps 4 and 5: changes of the shape are cheap then.

## Files of a vehicle

Below `src/<pack>/`, for the Tiger of `wolffgermanypack`:

| File | Made by |
| --- | --- |
| `java/com/flansmod/client/model/wolffgermany/ModelTigerAusfH1.java` | `build.py`. Never edit it by hand |
| `resources/assets/flansmod/textures/skins/wolffgermany_tiger_ausf_h1*.png` | `build.py`, one per scheme |
| `resources/assets/flansmod/textures/item/wolffgermany_tigerh1*.png` | `build.py`, one per scheme |
| `resources/assets/flansmod/models/item/`: item and paintjob models with their overrides | Hand. An icon alone does not make a paintjob icon show |
| `resources/assets/flansmod/sounds/pzvi_*.ogg` and `sounds.json` | Script with `sound_kit.py` |
| `resources/flans_content/wolffgermany/definitions/vehicles/Tiger Ausf H1.txt` | Hand, the track points by `build.py` |
| All `lang` files of the pack | Hand |
| Main repository: `src/main/resources/config/vehicle_categories.json`, changelog | Hand |

`python .agents/skills/add-vehicle/scripts/tiger_ausf_h1/build.py` writes all of its files again, in under a minute, and with a folder as argument only
preview pictures into it. The result is the same each time, so a changed file means a changed model.

## Rules that are easy to break

- **Publishing**: the packs are public. Measure meshes and textures of games, never commit them. Sounds of a game go into the repository only when the
  user has confirmed the permission for that game; until then they stay in a git-ignored folder. Say in the report what stayed local.
- **Boxes** are limited by the kind of vehicle. Warfare 44 is the ceiling for heavy tanks, everything smaller stays below in proportion.
- **Tracks rest on the ground.** The game sets a vehicle down on its lowest wheel or hull part and does not see track links. `write_class` therefore
  writes `groundContactDepth` when it gets the links.
- **Texture by hand is lost** at the next build. Change `paint.py`.
- Say in the report which details have no reliable source.

## Afterwards

Correct what turned out wrong here and add lessons that hold for the next vehicle, in the file of their step. No diary, no paths of this computer, and
no game files. A new vehicle leaves its folder in `scripts/`, so that variants can build on it.
