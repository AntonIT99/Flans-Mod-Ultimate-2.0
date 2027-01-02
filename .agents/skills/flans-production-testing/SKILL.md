---
name: flans-production-testing
description: Test the finished JARs as players run them, in dedicated servers and copied modpack instances of both Minecraft versions, before a release or when the user asks for a production check.
---

# Flans Production Testing

Dev runs load classes from Gradle with few other mods. This check runs the built JARs on a normally installed loader and
in a real modpack. It finds what dev runs and unit tests do not: conflicts with other mods' mixins, hooks that only one
version's Mixin accepts, missing files in a JAR, slow or noisy loading with every content pack installed.

Use it only when the user asks for a production check, a release check or a test in their modpack; that request covers
the starts below, not releases or uploads. Feature tests in the dev environment belong to
[flans-game-testing](../flans-game-testing/SKILL.md). Local paths (launcher, instances, JDKs) are not in this
repository: ask the user or use what memory has.

## Ground rules

- Never change the user's instances, worlds or settings. Test in a copy; only the copy may be edited.
- Downloads and accepting terms (such as the EULA) need the user's permission. The scripts use files already present.
- Check which game, launcher or server processes run before starting, and stop only your own, by process id. The user may
  be playing, or updating mods in the same launcher.
- A running game locks its JARs. Close your copy's window normally, let it save, then replace them.
- A release check covers every version being released, since each has its own JARs; the one-version rule for feature tests
  does not apply. Run the versions one after the other, not at the same time.

## Steps

Run the scripts from the repository root; each explains its arguments with `--help`.

1. **Build and test** both versions through `scripts/run-validation.ps1` (`docs/validation.md`): all release JARs and the
   full `test` and `releaseTest` tasks; the latter holds checks the normal build leaves out, such as asset conflicts between
   packs. Wait for the result before drawing conclusions. A JAR task may have finished although a later test failed.
   `build/libs` keeps JARs of older versions, which the scripts would install too: copy only the release JARs into a separate
   folder with the same `versions/<version>/build/libs` layout and run the scripts from there.
2. **Look into the JARs**: `scripts/check_jars.py` checks descriptors, class versions, mixin configs, JSON, duplicate and
   stray files, and lists what differs between the versions. No pack content may differ. Classes naming the other
   loader are normal in archive packs, whose old models are adapted on load, but need a look in the main mod.
   `scripts/check_skins.py <version>` lists skins and icons that definitions name but the JAR lacks; compare with the
   original pack to tell a lost file from one that never existed.
3. **Dedicated servers**: `scripts/make_server.py` builds one per version offline from an installed launcher and the Gradle
   cache; `scripts/run_server.py` starts it, runs `list` and `reload`, and stops it. Bind it to `127.0.0.1` on its own port. Copy the
   mods in; with hard links, replacing a JAR in the instance also changes the server's.
4. **Client in the modpack**: `scripts/prepare_instance.py` copies the instance without the old Flan's JARs and adds the new ones.
   Permanent test copies are kept for repeated checks: call the script with the copy's name to replace our JARs, and add
   `--mods-from <source instance>` to take over the other mods the user has updated since. That also undoes changes made to
   other mods' JARs in the copy (see Known traps). It leaves configs and worlds alone; make a new copy when those have drifted.
   Start it with a world, so that joining is tested too:
   `prismlauncher.exe --launch "<copy>" --world "<world>" --offline <name>`. `<name>` must be the account's own player name
   (see Known traps). With the launcher already open, the call hands the request over and returns at once; right after a
   game was ended by force it can be ignored, so check that the process exists. Watch `logs/latest.log` for
   `joined the game` or a crash report.
   Reaching the title screen is not enough: several crashes only came when the world loaded or just after joining.
5. **Read the logs**: `scripts/audit_log.py` groups warnings and errors, ours first. Also read
   `logs/flansmodultimate.log`, look for `Failed to load texture`, and count repeats: thousands of equal lines mean lost time as well as noise.
   Compare with a log of the last release to tell new problems from old ones.
   On a first start without `.flansmod-cache`, `Reused cached measurements` must report `measured 0 model(s)`; otherwise
   the shipped muzzle measurements do not fit the finished JARs, which development runs cannot show.
6. **Look at the game** when rendering changed or a fast path became active for the first time. `scripts/make_tour.py`
   writes a datapack into the copied world that shows guns, vehicles, planes and mechas of every pack in turn, so
   screenshots of the window are enough. Write it before the world opens, and set `pauseOnLostFocus:false`
   and `fullscreen:false` in the copy's `options.txt`, or the pictures show the pause menu or nothing. A short sample of pictures is enough
   unless the user asks for more. A clean log does not prove that models look right.
7. **Fix, then repeat** the failed start with the rebuilt JAR on every version the change touches.
8. **Report** per version what passed, failed and was not tested, and which problems belong to other mods. Offer to delete
   the servers and one-time copies, which may contain copies of the user's worlds. Keep the permanent copies, but remove the
   tour datapack from their worlds.

## Finding the cause

- **Whose crash is it?** The mixin config named in the report (`<mod>.mixins.json:<Class>`) shows the owner. If it is another
  mod's, check whether the user's own instance has the same two JARs and would crash too, tell the user, and
  work around it in the copy only. State the workaround in the report.
- **Mixin conflicts**: search the modpack's JARs for mixins on the same target class. To see the result, set
  `-Dmixin.debug.export=true -Dmixin.debug.export.filter=<target class>` in the copy's Java arguments and read `.mixin.out`.
- **Compare real bytecode**: `javap -c -p` on the launcher's `client-<version>-srg.jar` shows every call site a hook matches.
- **Is it ours at all?** Move our JARs out of the copy's `mods` folder and repeat the same steps.
- **Slow loading**: gaps between timestamps on the render thread show it without a profiler.

## Known traps

- 1.20.1's Mixin rejects a `static` handler on a non-static target method; 1.21.1's accepts it. With `method = "*"`,
  every matching call site must fit, so prefer a named method. Compiling does not notice, and
  only 1.21.1 has a test for mixin targets (`MixinTargetsTest`), so start 1.20.1 after every mixin change.
- With an `--offline` name other than the account's own, 1.21.1 hangs when the window is closed inside a world: the server
  does not recognise the leaving player as its owner and never stops. It is not a mod conflict.
- Radium and similar mods move vanilla code into their own methods, so a required hook inside it fails. Hook their method
  too, with `require = 0`.
- Newer versions of an optional mod rename methods found by reflection (Sodium added a `sodium$` prefix). Such code falls back with only
  a warning, so look for that warning.
- A gun in scattered pieces with the right colours has the wrong model: a pack without its own copy of a class such as
  `mw.ModelM14` gets the redesigned one of the Official Packs. Ship the original class in that pack.
- Custom NPCs looks up every pack's files by name, which repeats a vanilla message per file and pack.
- Custom NPCs for 1.20.1 crashes on joining with newer JEI versions (`customnpcs.mixins.json:MixinJEIEventHandler`, seen with
  15.75.0.244). Remove that entry from the mixin config in the copy's JAR and tell the user.
- Testing beside another mod: add it only to the copy, with every required mod and the language provider its `modLoader` names
  (Kotlin for Forge, for example), and use a copy of the world, which is deleted afterwards. Put the copy's `config` back too.
- A start that neither joins nor crashes usually waits on a screen, so look at the window. New world generation asks once about
  experimental settings; confirm that. Terms of use that a mod shows are for the user to accept, not for the agent.
- JEI resolves all recipes on joining. Work that is cheap once becomes minutes with every content pack installed.
- Expected noise: `401` and profile key errors from `--offline`, unread reference maps, Veil's missing uniforms for
  `rigid_model`, configs being corrected after an update.

## Upkeep

After a requested check, correct this file or its scripts when a lesson is confirmed and reusable, following the
[maintenance protocol](../../../docs/game-testing.md#maintaining-the-workflow). Keep causes and remedies, not a diary.
