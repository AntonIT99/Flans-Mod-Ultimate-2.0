# Moving 1.20.1 and 1.21.1 onto one branch

Status on 2026-12-23: phases 2 to 5 are done on local `multi-version` branches in the main repository and all seven pack
repositories, except for the rehearsal on GitHub, which needs those branches pushed. The IntelliJ import works. A few
small rows of phase 1 are open. 2.5 is finished on both branches but not released: it will be the first release from the
new layout.

## Goal

`master` builds Forge 1.20.1 and NeoForge 1.21.1 from one checkout. Both versions behave the same, and
the `1.21.1` branch and its merges go away.

A difference between the versions is allowed for three reasons only:

1. **API**: Minecraft or the loader forces different code for the same behaviour.
2. **Sable**: the mod is supported on 1.21.1 only, by intention.
3. **Custom NPCs**: one version's Custom NPCs build lacks or breaks something the other has, and our
   code makes up for it so that both end up the same.

Everything else is drift and gets removed.

**Pack content never differs.** Definitions, models, textures and sounds are shared by both versions. Only a pack's
start class, mod description, resource format number and generated measurements may have a copy per version.

Minecraft 26.x is not part of this plan.

## Starting point

Measured on `master` 53f69cc66 and `1.21.1` 8c74bfe65, with a simulated merge of the two:

| What | Count |
| --- | --- |
| Java files that exist in both versions with different content | 372 |
| Of those in the main mod and NPC module | 270 (123 in `platform/` or `mixin/`, 147 elsewhere) |
| Java files only on 1.21.1 / only on 1.20.1 | 53 / 12 |
| Files the next merge into 1.21.1 conflicts on | 38 |

The counts are from before 2.5 was merged into `1.21.1`. A keyword scan of the 147
files outside `platform/` and `mixin/` found Sable hooks in 24, API names in 57, and neither in 70.
The 70 need reading: the ones sampled were mostly renamed methods such as `isChunkCompiled` and
`isSectionCompiled`, with a few cases of real drift.

A throwaway project confirmed the build approach. One Gradle 9.7.0 build applied both ModDevGradle
2.0.143 plugins, compiled the same shared class and mixin for each version, and remapped the 1.20.1
jar with a correct refmap. It did not cover run configurations, tests, Lombok or IntelliJ import.

`../Minecraft-Test-Bridge` already works this way: shared code in `common/`, one module per version, and a
shared `gradle/version-module.gradle`. Use it as the model for the build and the workflows. It is much
smaller and has no mixin refmaps, packs or NPC module.

## Target layout

```
build.gradle, settings.gradle     plugin versions and tasks that cover both versions
gradle/*.gradle                   build logic shared by both versions
src/<module>/{java,resources}     shared code and resources, at today's paths
versions/1.20.1/                  project :forge-1.20.1
  build.gradle, gradle.properties
  src/<module>/{java,resources}   code and resources for this version only
versions/1.21.1/                  project :neoforge-1.21.1
  build.gradle, gradle.properties
  src/<module>/{java,resources}
  src/sablecompat/
```

Shared files stay where they are, so their history, the guides and the pack folders keep working.

Rules:

- **Each version compiles `src/` plus its own folder.** There is no common jar, because the shared code
  uses Minecraft classes that differ between the versions.
- **A file is shared or version-specific, never both.** A class in both places is a compile error. The
  resource tasks must fail on duplicates too.
- **Shared code is limited to Java 17.** The 1.20.1 compile enforces this. Do not set
  `options.release = 17` on 1.21.1: NeoForge's dependencies then fail to resolve.
- **Language files are always shared.** Text for a 1.21.1-only feature may sit unused in the 1.20.1 jar.
- **No preprocessor comments.** Version differences go behind a `platform/` class.

## Phase 0: Sync the branches

1. Done on 2026-12-22: the `Build` workflow is green on both branches.
2. Done on 2026-12-22: `master` with 2.5 is merged into `1.21.1`, in the main repository and the seven nested
   pack repositories.
3. Finish all pending CurseForge and Modrinth uploads of earlier releases. Resuming one needs the version
   numbers and the layout it was released with.
4. Pause feature work on both branches until phase 6. Fixes that cannot wait go to both.
5. Keep the jars built from `1.21.1` 398214a94 and the matching `master` for the comparisons in phases 3 to 5.

**Done when** both branches build with all tests passing, and each pack's two branches differ only in
the entry class, metadata, `pack.mcmeta` and muzzle measurements.

## Phase 1: Remove the drift

Do this before moving files, so that the move itself changes no behaviour.

1. List every file that differs and give it one reason: API, Sable, Custom NPCs or drift.
2. Fix each drift entry on the branch that is behind.
3. For code that differs although a shared helper exists, use the helper on both branches.

Known entries to start with:

| File | Finding |
| --- | --- |
| `util/ModLogFile.java` | Done on 2026-12-22: the log level fix from 1.21.1 was also needed on 1.20.1 and is ported. |
| `model/NpcSkins.java` (`keepEditedLooks`) | Done on 2026-12-23: the 1.20.1 Custom NPCs build applies updates the same way, so the fix is ported. |
| `common/raytracing/Raytracer.java`, `common/guns/ShootingHelper.java` | Done on 2026-12-23: on 1.20.1, bullets died at the first block even with block penetration on. The files are now the same. |
| Files with Sable hooks | Done on 2026-12-23: shared with 1.20.1, where nothing installs anything behind them. Moved here from phase 7, because the terrain fixes sat in the same files. |
| `common/recipe/RecipeBookAdvancement.java`, `RecipeJsonGenerator.java` | Done on 2026-12-23: 1.20.1 wrote unlocks for the 1.21 layout in the old notation. |
| `CarrierLandable` in six bundled plane definitions | Done on 2026-12-23: was on 1.21.1 only. |
| `common/ForeignWeapons.java` | Done on 2026-12-23: uses `ItemStackData` on both. |
| `client/sound/SoundHelper.java` | Done on 2026-12-23: uses `PlatformSounds` on both. |
| `client/gui/centre/SettingsPresetsScreen.java` | Done on 2026-12-23: uses `ClientPlatform.renderBackground` on both. |
| `client/gui/centre/RulesPage.java` | Done on 2026-12-23: field order. |
| `common/types/PlaneType.java` | One comment. Muzzle measurements depend on the exact class files, line numbers included, so even a comment here makes every bundled measurement out of date. Align it together with the next measurement export. |
| `client/EntityCullingCompat.java` | Formatting, and a comment on a call that each loader makes at a different time. |

`docs/minecraft-version-code-differences.md` on 1.21.1 already explains most API entries.

**Done when** the list has no drift entries left and both branches pass their tests.

## Phase 2: Prove the build

Work on a new branch, `multi-version`, in its own worktree.

1. Move the wrapper to Gradle 9.7.0. `master` is on 8.14.5 and 1.21.1 is already on 9.7.0.
2. Create both version projects and move the common build logic into `gradle/`. Both loader extensions
   accept the same `runs`, `mods` and `addModdingDependenciesTo` calls. Reobfuscation, refmaps and the
   legacy model class step stay in the 1.20.1 project; `zip64` and the Sable setup go to 1.21.1.
3. Try it with the main mod, Packs Manager and one small pack such as `wolffromepack`.
4. Test the points the throwaway project left open:
   - client, server and GameTest run configurations;
   - unit tests. 120 test files read paths such as `src/...`, so tests must run from the repository root;
   - Lombok, Spotless, SonarLint and the configuration cache;
   - IntelliJ import, described below.

**IntelliJ** shows a shared source folder under only one of the two modules, as the Test Bridge README
notes. Command-line builds are not affected. If that makes the other version's files unpleasant to edit, add
a Gradle property that chooses which version IntelliJ imports `src/` for.

**Run folders** stay separate because worlds do not carry over. 1.20.1 keeps `run/`, which the Packs
Manager jar also reads. 1.21.1 uses `versions/1.21.1/run/`.

**Go or no-go:** continue only if both versions compile, test and start from this branch and IntelliJ
is usable. If not, stop here. Phases 0 and 1 are still worth having.

### Results

Checked on 2026-12-23 with the main mod, the NPC module, Packs Manager, the three bundled packs, `wolffromepack` and
`wolffgermanypack`:

| Check | 1.20.1 | 1.21.1 |
| --- | --- | --- |
| Unit tests | 4,575, none failed, 13 skipped | 4,592, none failed, 13 skipped |
| GameTests | all 21 required passed | all 28 required passed; the optional pilot test failed |
| Client | reaches the title screen with all modules, closes cleanly | same |
| SonarLint, configuration cache | run | run |

- The pilot test is optional because it is unreliable. It also failed in the old 1.20.1 checkout.
- The two tank GameTests need `wolffgermanypack` as a source module.
- Tests that read sources look in the version folders too, through `SourceTree`.
- Spotless works, but reports about 150 moved files until the move is on `origin/master`, because it compares
  with that branch. Their formatting did not change, so do not reformat them.
- The import into IntelliJ works, and it creates the run configurations of both versions. Dedicated servers were only
  started as GameTest servers.

## Phase 3: Split the files

This is a scripted move with no edits.

1. Start from `master` and record `1.21.1` as a second parent with `git merge -s ours --no-commit 1.21.1`,
   so its history stays reachable.
2. For every file under `src/`: if both branches have the same content, leave it. Otherwise move each
   branch's copy into its version folder. Merge the language files by hand first.
3. Prove the result. For each version, the shared files plus its own folder must match the old branch
   byte for byte, apart from the language files.
4. Build the jars from the old branches and from the new layout, and compare their contents. Only
   timestamps and the merged language files may differ.

**Done when** both comparisons are clean and the full test suite passes for both versions.

### Results

- `scripts/split-versions.py` moved the files: 15,560 are shared, 416 exist only for 1.20.1 and 462 only for 1.21.1.
- Rebuilt from the new layout, each old branch matches byte for byte, apart from the test and build files edited in
  phase 2 and `src/npcs/AGENTS.md`, which was merged by hand.
- The split commit has both old branches as parents, so `git blame` still finds the 1.21.1 history.
- The content of 18 jars matches the old ones. Some text files differ in line endings, because the old checkouts hold
  files with CRLF. One old jar also contained a class whose source had long been deleted.
- `reobfJar` on 1.20.1 names `ModelMuzzleFlash.renderToBuffer` differently from run to run, in the old layout too. The
  only caller always gets the same name, so nothing breaks.

**Outside `src/`.** Recording 1.21.1 as merged keeps `master`'s copy of every other file, and Git will not offer the
1.21.1 text again. The documents and changelogs were therefore merged by hand. The tool settings are left to phase 4.

## Phase 4: Tooling and GitHub Actions

### Local tooling

| Area | Change |
| --- | --- |
| `scripts/validate.ps1` | Shared files check both versions; files under `versions/` check only their own. Add a `-Versions` option. |
| Spotless, SonarLint, Qodana | Compare against `origin/master` only. Analyse shared code once. |
| `src/mcpDev` | Port the `run_command`, `flan_explode` and `interact_entity` test commands, which only 1.21.1 has. |
| `tools/*/target.json`, `.mcp.json` | One target file per version and both sets of servers registered. The Minecraft and Mineflayer ports already differ. |
| Changelogs | One file per release. Name a version only for lasting differences such as Sable. |
| `AGENTS.md`, skills, guides | Describe the new layout. Retire `flans-master-merge-port` and rewrite `flans-version-porting`. |

Take the 1.21.1 side of these from the old branch, because the merge kept `master`'s: `.mcp.json`,
`tools/*/target.json`, the three extra tools in `tools/minecraft-mcp/bridge.mjs`, and `scripts/minecraft-mcp.gradle`,
`scripts/mineflayer.gradle` and `scripts/spark.gradle`. The last three are not wired into the new build yet.

Both versions then share one validation queue. Today two agents can validate the two worktrees at the
same time; afterwards that needs a second worktree of `master`.

### GitHub Actions

All three workflows pick the version, the JDK and the pack branches from the branch name. With one branch,
the version becomes an explicit choice. Every job installs JDK 17 and 21, with 21 listed last so that Gradle
runs on it, as the Test Bridge does.

**`build.yml`**

- One job per version from a matrix, on every push and pull request to `master`, and on `multi-version`
  until phase 6. Set `fail-fast: false`, so that one failing version does not hide the other's result.
- Each job runs only its own project, for example `:forge-1.20.1:test` and `:forge-1.20.1:build`.
- Remove the 26.x jobs.
- Once both jobs are reliably green, consider requiring them for `master`, which has no protection today.

**`release.yml`**

- Add a `minecraft` input: `both` (default), `1.20.1` or `1.21.1`. Run one job per version, because the archive
  packs need about 10 GB each, with `fail-fast: false`.
- Publishing is allowed from `master` only. Dry runs are allowed from any branch.
- `resume_release` takes the version from the tag and ignores the input.
- Check the packs out from `multi-version` until phase 6, then from `master`. Fail when one is missing.
- Give the kept jars one artifact name per version, because both jobs belong to the same run.

**`publish-api.yml`**

- Use the same `minecraft` input, from `master` only. The published API versions already contain the
  Minecraft version.
- The commit message step reads a single version. Adjust it for two.
- Publish to the `api-maven` branch of this repository instead of `flansmodultimate-maven` (done, but only
  effective after phase 6: until then `master` still publishes to the old repository).

**Scripts and upload tasks behind them**

| File | Change |
| --- | --- |
| `scripts/detect-release.sh` | Take the version as an argument. Read the Minecraft version from `versions/<version>/gradle.properties`, look for jars in that project's `build/libs`, and prefix the task names with the project. It reads `fmu-module.gradle` as text, so module ID, version and jar task must stay in the shared file. |
| `scripts/publish-release.py` | Run the upload tasks of one project only. Keep the task names in upload records and overrides free of the project prefix, so that existing records and instructions stay valid. |
| `gradle/curseforge.gradle`, `gradle/modrinth.gradle` | Read `minecraft_version` from the project: `providers.gradleProperty` does not see a version folder's `gradle.properties`. Resolve changelog paths from the repository root, and reword the errors that mention the matching branch. |
| `scripts/write_update_json.py` | No change. It works from the tags and already keeps versions apart when they share a commit. |
| Script tests | Update `test-publish-release.py`, `testCurseForgePublishing.py`, `testModrinthPublishing.py` and `test_write_update_json.py`, and add a case with both versions tagged on one commit. |

**What stays the same:** tag names, jar names, the secrets, the `update-json` branch and the project pages.
Players and existing downloads notice nothing.

**Rehearsal.** GitHub runs a workflow as it exists on the selected branch, so all of this can be tested from
`multi-version`:

1. Push the branch and get both build jobs green.
2. Run a release dry run for both versions with all packs. This is also the only CI run that builds the pack
   repositories: they have no workflows of their own, and `build.yml` does not check them out.
3. Compare its jars with those built from the old branches, and its tags and upload targets with the ones a dry
   run of the old workflow lists for 2.5.

**Done when** both build jobs are green and the dry run lists the expected jars, tags and targets.

### Result (2026-12-23)

Everything above is in place and tested on this computer; nothing has run on GitHub yet.

- A full build of both versions passes, with 4,575 tests on 1.20.1 and 4,592 on 1.21.1, 13 skipped on each.
- `detect-release.sh` names the same tags, titles, versions and jars for 2.5 as the scripts of the old branches. The
  packs were added in phase 5.
- The upload scripts pass their tests for both versions against a local server. The workflow files parse and their version
  selection was tried with every input, but `resume_release` and publishing cannot be tried without GitHub.
- `tools/targets.json` replaces the target file of each tool. The self-tests of the Minecraft MCP, Mineflayer and spark
  tools pass for both versions; the client and
  test-player tools were used on running games of both versions afterwards (see phase 5).
- `run_command`, `flan_explode` and `interact_entity` now exist for both versions and share one implementation.
- The NPC module's description is split: ID and version are shared, the loader part is in
  `versions/<version>/src/npcs/fmu-module.gradle`.

**The dry run needs all eight branches pushed.** It checks out `multi-version` in all seven pack repositories and stops
when one is missing.

## Phase 5: Content pack repositories

Seven packs are independent repositories below `src/`, each with its own `master` and `1.21.1` branch
and its own remote: `archivepacks` (three modules), `taparchivepacks`, `wolffflagpack`,
`wolffgermanypack`, `wolffmoderntechpack`, `wolffromepack` and `wolffstarwarspack`. Each moves to a
single `master` branch and stays a separate repository.

**What differs today.** Compared with the point where the branches split, every 1.21.1 branch changes
the same few files per module: `PacksMod.java`, the mod metadata, `pack.mcmeta`, the muzzle
measurements and sometimes the module version. The one exception is `ModelLaser.java` in
`wolffmoderntechpack`, which differs in formatting only. The thousands of other differences in the two
archive repositories are new content on `master` that 1.21.1 has not received yet.

**Layout of a module after the move:**

```
fmu-module.gradle                 one module version for both Minecraft versions
java/, resources/                 shared models, definitions and assets
versions/1.20.1/java/             PacksMod for Forge
versions/1.20.1/resources/        mods.toml, muzzle measurements
versions/1.21.1/java/             PacksMod for NeoForge
versions/1.21.1/resources/        neoforge.mods.toml, muzzle measurements
```

These folders live inside the pack's repository, so that it stays complete on its own. In
`archivepacks` each of the three modules has its own `versions/` folder. The build fills in the
`pack.mcmeta` format number. Generating the two metadata files from one description can follow later.

**Steps for each repository:**

1. Merge `master` into `1.21.1` one last time (phase 0), and take the formatting from `master`.
2. Create a `multi-version` branch from `master` and record `1.21.1` as a second parent, as in phase 3.
3. Move the version-specific files into `versions/`.
4. Prove it as in phase 3: for each version, shared plus version files must match the old branch.
5. Build the jars for both versions and compare their contents with jars from the old branches.

Start with `wolffromepack`, already used in phase 2, then the other Wolff packs, `taparchivepacks`,
and `archivepacks` last because of its size. The packs bundled in the main repository
(`manuspacks`, `officialpacks`, `warfare44pack`) use the same layout and move with phase 3.

**Result (2026-12-23).** All seven repositories have a local `multi-version` branch in the clones of the
`multi-version` worktree, with both old branches as parents. Nothing is pushed.

- Rebuilt from the new layout, all files of both old branches are identical, about 111,000 per version, except for two:
  the archive packs' `fmu-module.gradle`, which now uses `rootProject.file`, and `ModelLaser.java`, which takes the
  formatting of `master`.
- A full build with all packs passes for both versions, and so do all unit tests and the check of the shipped measurements.
- The nine pack jars for 1.21.1 have the same content as those built from the old branch. The old jars also held five
  `texture-index.json` files of packs that no longer exist, left over in the old build folder.
- The 1.20.1 and 1.21.1 jars of a pack hold the same files. Only the mod description, `pack.mcmeta`, the measurements and
  compiled classes differ. No current 1.20.1 jar of the old branch existed for most packs, so there the comparison of the
  sources counts.
- `detect-release.sh` lists the same 12 jars for both versions for 2.5. The Rome and Modern Technology packs are not among
  them, because their versions are already released.
- A build of everything needs about 16 GB of free disk space.

**Things to watch:**

- **Switch together.** The new pack layout does not build with the old main build, or the other way
  round. Keep all packs on `multi-version` until phase 6 and make CI check out that branch until then.
- **Fail when a pack is missing.** Today a pack without a branch for a version silently drops out of that
  release. One branch removes the cause. The release workflow should also check for the full pack list.
- **Two clones.** The 1.21.1 worktree holds separate clones of all seven packs, not linked worktrees.
  Both sets were clean and pushed on 2026-12-22. Check again before removing the second set.
- **Shared module version.** A version bump now covers both Minecraft versions. A module whose measurements
  change for only one of them still gets one new version, and is released for both.

**Done when** every module builds for both versions from one branch, and its jars match the old ones.

Live check on 2026-12-23 with all twelve pack modules, on both versions: the client starts, passes the
UI preflight, shows the same vehicles, planes and guns, and a player can board and leave a tank; the
dedicated server starts and two test players join, move and see each other. No crash, and no log error
caused by the move. Not covered: firing guns, driving, and real players on a server.

## Phase 6: Switch over

1. Tag the last commit of both old branches, in the main repository and in every pack repository.
2. Merge `multi-version` into `master`, in the main repository and all seven pack repositories, and point
   the workflows at the packs' `master`.
3. Run the client and server checks for both versions, on request, using the game testing skill.
4. Release 2.5 from the new layout, 1.20.1 first and 1.21.1 after checking the result.
5. Keep `1.21.1` frozen until that release is out, then move it to `archive/`, in the packs
   too. Its old release workflow refuses to run under the new name. Remove its worktree and the pack clones inside it after saving anything needed from its `run/` folder.

**Going back:** until step 2, the old branches are untouched and work can simply resume on them. After
it, the tags restore the old state, but newer changes would have to be ported to 1.21.1 again.

## Phase 7: Shrink the version folders

Directly after the split, every pair of version-specific files still has to be edited twice. This phase
is where most of the benefit comes from, and it can run alongside normal feature work.

1. **Add a guard test** that lists every class with a copy in both version folders and its reason. Like
   the allowlist in `LoaderBoundaryTest`, the list may only shrink.
2. **Config files:** 1.20.1 and 1.21.1 use differently named config classes with the same methods. Put a
   small wrapper in `platform/` and share the files.
3. **Renamed methods:** move calls such as `isSectionCompiled` behind existing `platform/` classes.
4. **Event subscribers and entry points:** keep thin version-specific classes that call shared code.
5. **Sable hooks:** shared in phase 1; see below.
6. **Mixins:** last. Many target different code and will stay separate.

### Sable

`src/sablecompat/` and its tests live in `versions/1.21.1/` only.

The 24 files with Sable hooks include `Driveable`, `Grenade`, `Plane` and `ExplosionCrater`. Keeping two
copies of those would invite new drift. The hooks already go through `EmplacementFrame`, which returns
plain terrain unless Sable support installs something else, and the helper classes around it use no
Sable or NeoForge code. So they are shared, and on 1.20.1 they do nothing. `MovingStructureHooksTest`
confirms that shared code installs nothing behind them.

## Risks

| Risk | Answer |
| --- | --- |
| IntelliJ handles the shared folder badly | Tested in phase 2, before anything is moved |
| Builds take longer because shared changes compile twice | Both versions build in parallel, and version-specific changes build only their own |
| One version blocks a release of the other | Releases stay separate per version |
| Open work collides with the move | Phase 0 empties both worktrees and all pack clones first |
| 2.5 goes wrong in the new workflows | Full dry run from `multi-version`, then one version at a time. Until phase 6 the old branches can still release 2.5 |

## Decisions

1. **Start:** before 2.5 is released. 2.5 is the first release from the new layout and tests its workflow.
2. **Sable hooks:** shared, and inactive on 1.20.1. Sable support itself stays on 1.21.1 only.
3. **Version numbers:** one mod version for both, normally released together.
