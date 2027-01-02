# AGENTS.md

Nested `AGENTS.md` files add rules for their directories.

## Minecraft versions

`master` builds every maintained version. Shared files are in `src/`; `versions/<version>/` holds a version's build
script and, below its `src/`, the files only that version uses, in the same module folders. A content pack keeps its own
`versions/<version>/` folder inside `src/<pack>/`.

| Minecraft | Gradle project | Java | Game directory |
| --- | --- | --- | --- |
| 1.20.1 (Forge) | `:forge-1.20.1` | 17 | `run/` |
| 1.21.1 (NeoForge) | `:neoforge-1.21.1` | 21 | `versions/1.21.1/run/` |

- Both versions behave the same; support for the Sable mod is the only intended difference. A feature or fix is
  finished when it compiles and passes its unit tests on both; which versions need a game run is decided under
  "On-demand game testing".
- Write new code in `src/`. Give a class a copy per version only where the Minecraft or loader APIs force it, keep that
  part small, and never keep the same file in `src/` and a version folder. Shared code uses Java 17 features only.
- Prefix Gradle tasks with the project. Output is in `versions/<version>/build`.

## Main and dev worktrees

The main checkout only holds `master` in a compiling state, because the user tests there. All other work
happens in three permanent worktrees next to it, `../Flans-Mod-Ultimate-2.0-dev`, `-dev2` and `-dev3`, each with a linked worktree of every nested
pack repository.

- Never edit in the main checkout or its nested packs, however small the change: also no fixes during a game test, no temporary
  test files and no documentation. Go to a free dev worktree before the first edit, and start validation and games from there.
- Only commits that compile reach the main checkout, by the fast-forward below. The feature need not be finished for players: bring
  over compiling steps of it, but never partial code edits.
- A dev worktree is free when it and all its packs are on a detached `HEAD` without changes. Take the first free one, run
  `scripts/land.ps1 -SyncOnly` in it, which brings `master` of the main checkout and its packs up to what another PC has landed, and then
  `git switch --detach master` in it and in each pack to bring them up to date. Leave one with another task's work alone. Make a temporary worktree only when none is free.
- A branch can be checked out in only one worktree, so start with `git switch -c <feature> master` there, also in each pack you change.
  Do so before anything else: the branch shows other sessions that the worktree is taken.
- When a commit compiles on both versions, together with the packs it needs, land it with `scripts/land.ps1` and the options of its check, in the
  background: it rebases and checks, waits for its turn, takes over what another PC has landed, pushes, fast-forwards the main checkout and
  changed packs, and frees the dev worktree.
  Do not edit the worktree until it ends. Add `-Checked` if the same check has passed. If uncommitted edits in the main checkout block it, do not stash or overwrite them: say so. Do not
  merge by hand or with a script of your own, which would make others repeat their checks.
- After starting a landing in the background, run no command that waits for it, such as a loop over its output file: you are notified when it
  ends, and until then the session could not react to the user. Go on with other work or end the turn, following "Waiting for checks and
  landings" below.
- Each has its own builds, validation queue and game directories. Start only one local game across all checkouts.
- Never remove them, or run `git clean -x` in them: their game directories and the packs would be lost.

## On-demand game testing

When the user requests game testing, reproduction in Minecraft, multiplayer
verification or runtime profiling, read
`.agents/skills/flans-game-testing/SKILL.md` and follow its selected mode.
Do not automatically invoke the skill or launch clients, servers, bots,
GameTests or profiler captures for ordinary implementation work. This does not
change required formatting, compilation or unit checks. Creating or maintaining
testing documentation does not itself authorize a live run.

Test in one Minecraft version only, unless the change contains code that could be
version sensitive: files below `versions/<version>/`, `platform/` code, mixins, or
shared code whose Minecraft, loader or optional-mod calls behave differently per
version (`docs/minecraft-version-code-differences.md`). Pack content, configuration and
logic built on our own classes are not.

- Use the version the user names or the report comes from, else one whose matching game
  is already running, else 1.20.1.
- For version-sensitive code, run the full scenario on one version and only the sensitive
  part on the other. Stop your first game before starting the second.
- Name the tested version in the report, and why the second was needed if it was.

When a client test only concerns one content pack, such as the Star Wars pack, start its single-pack client without the
other packs to save time: `runClientOnly<Module>`, see "Testing one content pack" in `docs/game-testing.md`.

Run game clients, test servers and profiling on PANTHER, the user's second PC in the LAN,
whenever it is available and has a free slot, so that the main PC stays free for work:
`powershell -NoProfile -File scripts/run-on.ps1 auto <Gradle task> [arguments]`, in the background.

- `auto` checks availability and slots, sends the working tree with all packs, and forwards the ports of the test
  tools, so MCP tools and HTTP calls work as for a local game. Read `docs/second-pc.md` before the first use.
- Use `auto` for every start, restarts included; a full PANTHER may be free again minutes later. `local` is refused while
  PANTHER is free. Add `-Reason '<why>'` only when the test cannot run there, not because `local` was used before.
- When it falls back to the main PC, run one game at a time there and say so in the report, with the reason if you gave one.
- Stop your job when done (`-Stop <job id>`). Do not edit files, install software or start games on PANTHER in another way
  without the user's request.

When the user requests a check of the finished JARs, such as before a release or in
their modpack, read `.agents/skills/flans-production-testing/SKILL.md` instead.

After requested testing or testing-tool repairs, reconcile confirmed reusable
lessons into the skill and owning testing guides using the maintenance protocol
in `docs/game-testing.md`. Correct stale advice and consolidate workarounds;
do not add session transcripts or duplicate manuals. Maintenance does not schedule
future testing or expand the user's requested scope.

## In-game testing with the Test Bridge

For client UI, rendering or gameplay verification, read `docs/test-bridge.md`.
Start `runClientBridge` of the version under test, or another client with
`-PwithTestBridge`, and use its MCP server, `minecraft_<minecraft version>`.
Check `bridge_status` before acting. The guide also describes the HTTP calls
for sessions without these tools.

For performance profiling, read `docs/spark.md`. Spark loads in default dev runs;
use the matching `spark_<minecraft version>` analysis MCP server or `-PwithoutSpark` to opt out.

## Headless multiplayer testing

For headless multiplayer test players, read `docs/mineflayer.md`. Use the
matching `mineflayer_<minecraft version>` MCP server and isolated
`runServer -PwithMineflayer` profile. Check `get_server_status` before joining;
bots do not replace real-client rendering, GUI or modded-physics checks.

## Reading and investigation

- Use `rg -n` to locate relevant symbols or headings, then read matching sections and enough
  surrounding code to understand callers and invariants. Expand when evidence requires it.
- Never read `*_categories.json`, bulk content-pack `.txt` definitions, lang files, generated output,
  logs or reference repositories whole: query them with `rg` and small context or `jq`. Read files
  over about 500 lines by line range.
- Do not re-read a file just to verify your own edit. Reuse instructions, excerpts and findings already
  in context; reread when files change, context is missing or correctness needs confirmation.
- Read applicable skills once and follow only the references relevant to the selected workflow.
  For long guides, read the relevant sections rather than every section.

## Reporting

- Keep final reports short, at most about ten lines: changed paths, validation profile and outcome,
  open gaps or decisions. Do not restate the task, recap the diff or list heavier checks the profile excludes.

## Task-specific workflows

- For version-dependent changes, or behaviour taken from a legacy source, read
  `.agents/skills/flans-version-porting/SKILL.md` before editing.
- For finding or porting Labjac fork features that the Tyrants and Plebeians packs use
  or that the fork hard-codes, read `.agents/skills/labjac-feature-port/SKILL.md` first.
- For built-in `*_categories.json` research or maintenance, read
  `src/main/resources/config/AGENTS.md`, then
  `.agents/skills/flans-category-research/SKILL.md` and the references it routes to.
- For reorganizing or synchronizing source content-pack `.txt` definitions from
  built-in category values, read
  `.agents/skills/content-pack-definition-sync/SKILL.md` before editing.
- For auditing, repairing, or historically expanding ammunition in a selected
  source content pack, read
  `.agents/skills/content-pack-ammunition-expansion/SKILL.md` before editing.
- For auditing or expanding the visual effects (muzzle flashes, shoot particles,
  emitters, trails, explosion particles) of a selected source content pack, read
  `.agents/skills/content-pack-visual-effects-expansion/SKILL.md` before editing.
- For adding plausible `muzzleFlashPoint` coordinates to existing Java gun models
  in a selected source content pack, read
  `.agents/skills/content-pack-muzzle-flash-points/SKILL.md` before editing.
- For auditing or reshaping driveable part hitboxes and their HP distribution in
  a selected source content pack, read
  `.agents/skills/content-pack-driveable-hitboxes/SKILL.md` before editing.
- For adding or remodelling a vehicle, towed gun or plane of one of Wolff's packs except the Star Wars pack, read
  `.agents/skills/add-vehicle/SKILL.md` first.
- For adding or remodelling a ground vehicle, walker or ship of the Star Wars pack, read
  `src/wolffstarwarspack/.agents/skills/add-vehicle/SKILL.md` first.
- For adding a planet to the Star Wars pack or extending one, read
  `src/wolffstarwarspack/.agents/skills/add-planet/SKILL.md` first.
- For decompiling reference classes that exist only as bytecode, read
  `.agents/skills/mod-class-decompilation/SKILL.md`; output goes to the gitignored
  `decompiled/` cache.
- For auditing and updating the wiki `ConfigReference.md` so it exhaustively and
  accurately documents the current legacy content-pack parsers, read
  `.agents/skills/config-reference-audit/SKILL.md` before auditing.
- For starting a task in a session of its own on the PC with the most free capacity (`/start-task`), read
  `.agents/skills/start-task/SKILL.md`; `scripts/pick-pc.ps1` measures the PCs and chooses.
- Before writing a changelog or bumping `mod_version`, `archiveVersion` or `api_version`,
  read `docs/changelogs.md`.

## Repository Rules

- When adding or renaming config options exposed in the options screen, add or update
  their translation keys in the same change. `ConfigOptionFactory` uses
  `options.flansmodultimate.<config leaf key>` for captions, the optional `.tooltip`
  suffix for localized descriptions, and `options.flansmodultimate.value.<enum type
  without Enum, lowercase>.<constant, lowercase>` for enum labels. Keep required
  tooltip variants in sync with their callers and update every available locale
  in the owning namespace, following `src/main/resources/assets/AGENTS.md`.
- Keep gameplay state server-authoritative. Do not initialize client-only classes
  from common or server code.
- Keep Forge and NeoForge references (`net.minecraftforge`, `net.neoforged`) in `platform/` or `mixin/`.
  `LoaderBoundaryTest` enforces this for the main mod and NPC module; its allowlist may only shrink.
- Preserve deterministic legacy-content loading and compatibility. Do not bulk-change
  definition whitespace, casing, filenames, encodings, or layouts.
- Do not edit generated output, runtime files, or generated metadata; change the
  generator or its input instead.
- Keep the main mod, bundled packs, and official packs as separate artifacts. Run
  `packsManagerJar` and/or `officialPacksJar` when their inputs or packaging change.
- Bundled packs ship generated indexes of their textures and measured models; read
  `docs/bundled-pack-indexes.md` before touching them. Never hand-edit
  `texture-index.json` (the build writes it) or `muzzle-measurements.json` and
  `muzzle-confirmations.json` (run `exportMuzzleMeasurements`, which needs a live run and therefore the user's request).
- Keep affiliated models (same faction, series or manufacturer, such as the Separatist battle droids) consistent in style and
  level of detail: similar box count for their size, round shapes built the same way, similar texture density, shading, wear and
  line strength. Before making or refining one, compare it side by side with its finished relatives. Take proportions and colours
  from the original, but simplify its details to the level of the relatives.
- The Star Wars pack keeps to a middle ground: never too high poly, never too low poly. Before making or refining a model or texture
  for it, read `src/wolffstarwarspack/docs/model-norms.md` (box count and texture fineness by kind and size).
- Before making or refining a vehicle, ship, towed gun or plane for one of Wolff's other packs, read `docs/vehicle-norms.md` (scale, box count,
  texture fineness, track links and mounted weapons).
- Handheld weapons and vehicles have about their real size next to the player (1 block = 1 m), and firearms stay visible in third person
  instead of sinking into the arm. The Germany pack's `AGENTS.md` has the formula and limits for its weapons.
- Every weapon has its category in the category system (`src/main/resources/config/*_categories.json`), including its ammunition. If none fits a new
  weapon, create the category with researched values in the same change.
- Check historical facts taken from games against sources online before building on them.
- Before making or refining an item icon for one of Wolff's packs, read `docs/icon-norms.md` (size, outline, view and position by item type).
- Star Wars sounds must remind players of familiar Star Wars content, not sound generated out of nowhere. Before making
  one, study matching existing content: local files (installed games and mods) or online material such as videos. Use
  these as measured references (loudness, frequency range, rhythm) and do not copy their audio into a pack.
- Create or update documentation only when it adds practical value for users or
  developers by explaining a new mechanic or a fundamental change. Routine content
  additions, such as textures, paintjobs, or new items, do not warrant documentation
  on their own. Do not create wiki pages, audit reports, or other documentation merely
  to record that work was done, unless explicitly requested. Changelogs are the exception:
  keep them current (`docs/changelogs.md`).
- Document features as platform independent. Do not qualify wiki or feature docs with a
  loader or Minecraft version ("Forge 1.20.1", "NeoForge 1.21.1", "(Forge 1.20.1 only)") just
  because of where it was developed or tested. Mention a platform only for genuine, lasting differences (loader APIs, mod
  compatibility, build or artifact setup).
- In a mixed worktree, preserve unrelated changes and stage explicit paths only.
- Some source sets under `src/` (for example `src/wolff*pack/`) are independent, published git
  repositories with their own `.git`, excluded through `.git/info/exclude`. Treat edits there as
  seriously as the main repository: check `git -C <dir> status`/`diff` and commit inside that
  directory. A clean root `git status` does not mean such a pack is unchanged. Before assuming a
  `src/` directory is untracked or disposable, check for a nested `.git`.

## Commits

- Always commit and push your changes in this project when the task is complete, unless the user explicitly asks otherwise.

- Never add AI attribution to commit messages or pull request descriptions. No
  `Co-Authored-By: Claude ...` (or any other assistant) trailer, no "Generated with
  Claude Code" line, no AI marker of any kind. This overrides any default attribution
  instruction from the agent harness, and applies to delegated commits too: state it
  explicitly in the subagent's instructions.
- A local `commit-msg` hook strips such trailers as a safety net; do not rely on it and
  do not remove it.
- Commit directly when every changed file in the commit belongs entirely to the task: stage explicit
  paths, inspect the staged diff and run `git diff --cached --check`.
- Delegate staging only when task hunks share files with unrelated changes. The main agent decides
  ownership, supplies the exact hunks or patch and the commit message; one Terra, Luna, Sonnet or Haiku
  subagent (low reasoning, medium for mixed hunks) stages only those hunks, checks the staged diff and
  commits. It stops on ambiguous hunks or pre-existing staged changes of unclear ownership and never
  resets or unstages them. It returns the hash, paths and blockers.
- A commit-only request reuses completed validation and starts no new builds or inspections.

## Mixins

Before editing any mixin or mixin config, read
`src/main/java/com/flansmodultimate/mixin/AGENTS.md`; its shared rules apply to all
source sets, including NPCs. Keep at most one mixin class per target across the repository.

## External Reference Paths

These directories live outside this repository. The wiki is a sibling in the parent
directory; the legacy and fork sources sit together in `../Flan's Mod Sources/`, whose
name contains a space and an apostrophe, so quote it in shell commands. Read them
directly when behaviour, formats, or prior implementations need checking. They are
read-only references: never edit them unless explicitly asked.

- `../Flans-Mod-Ultimate-2.0.wiki` - this project's wiki repository. Consult it for
  documented behaviour, and update it when a new mechanic or fundamental change
  needs explanation that benefits users or developers, following the documentation
  rule above.
- `../Flan's Mod Sources/FlansMod-1.7.10` - the original 1.7.10 project. **Primary** reference for
  legacy behaviour, content-pack formats, and expected gameplay semantics.
- `../Flan's Mod Sources/FlansMod` - the original 1.12.2 project. **Secondary** reference; use when 1.7.10 is
  ambiguous or the question concerns newer-loader concerns. If the two disagree, 1.7.10
  wins unless the user says otherwise.
- `../Flan's Mod Sources/FlansMod-1.8` - Flan's Mod 5.3.1 for Minecraft 1.8, with the
  original Apocalypse module. **Tertiary** reference: use it for behaviour specific to that
  release, or to date when a feature appeared or changed between 1.7.10 and 1.12.2. It never
  outranks 1.7.10. Content packs of that release sit in `run/Flan/`.
- `../Flan's Mod Sources/Mr-Monorisu-Brazila-master` - the newest source repository of the
  Labjac Flan's Mod fork, used occasionally as an extra reference for alternative
  implementations. Treat it as inspiration, not authority.

## Code Style and Static Analysis

- Follow the project code style: Allman braces (`else`, `catch`, `finally`,
  `while` on new lines), 4-space indents without tabs, 4-space continuation indent,
  200-column right margin. Wildcard imports are allowed. Import groups, in order:
  project/libraries (`com`, `io`, `lombok`, `net.minecraftforge`, `noppes`, `org`),
  then `net.minecraft`, then `javax`/`java`, then static imports last.
- Declare all class and instance fields before methods; do not place methods between
  field declarations.
- Prefer suitable Lombok annotations (`@Getter`, `@Setter`, `@NoArgsConstructor`, ...) over
  boilerplate, in line with the class's intended access, mutability and constructor behaviour.
- The sources of truth are `config/spotless/eclipse-java-formatter.xml` (Spotless)
  and `.idea/codeStyles/Project.xml` (IntelliJ). Do not edit them unless asked.
- Spotless is ratcheted from `origin/master`. Format Java or build-configuration edits with scoped
  `spotlessApply`/`spotlessCheck` through the validation profile. Use `// spotless:off` / `// spotless:on`
  only for deliberately hand-aligned code. Never reformat files you did not otherwise change.
- SonarLint runs on demand through per-source-set Gradle tasks (`sonarlintMain`, `sonarlintTest`, ...;
  `staticAnalysis` runs all) on files changed against `origin/master`; `-PsonarlintAll` scans everything.
  Run it only when the profile requires it. Introduce no new issues in touched code. Notable rule: no
  `volatile` on non-primitive fields (S3077; use `AtomicReference` or similar).
- When code is required but a SonarLint or IntelliJ check flags it, keep the code and add a
  narrowly scoped `@SuppressWarnings` with a short reason, so the code is visibly intentional.
- For interpreting or fixing analysis findings, follow the delegation rules in `docs/validation.md`
  ("Analysis findings"). For Qodana scans, read `docs/intellij-inspections.md`.

## Build and Validation

Choose one profile at the start and briefly state its scope and reason. Use
`powershell -NoProfile -File scripts/validate.ps1 -Profile <profile> -Task '<user task>' -Files '<path1;path2>'`.
Pass only task-owned files, including deletions; never select the whole dirty worktree automatically.
`-Plan` prints the plan without starting validation. `-Apply` formats the selected files.

| Profile | When | Checks |
| --- | --- | --- |
| Data | Documentation, translations, simple data, tooling syntax | Scoped lightweight formatting, JSON/PowerShell syntax, diff checks; use owning pack/data validators when needed |
| Quick | While working, as often as needed | Compilation and selected tests in one Minecraft version; never the final check |
| Focused | Small Java feature or fix | Scoped Spotless, affected compilation, explicitly selected tests; no SonarLint or Qodana |
| Analysis | Substantial logic changes or refactoring | Focused checks plus SonarLint for selected files/source sets |
| Deep | Large Java refactor, or requested inspections | Analysis plus one Gradle-managed Qodana scan for selected Java/Kotlin files |
| Release | Build setup, shared contracts with broad effects, release verification | Full build and explicitly selected additional artifact tasks |

- Shared files are checked for both Minecraft versions, files below `versions/<version>/` for their own;
  `-Versions` overrides this.
- `-Tests` selects tests; Quick, Focused, Analysis and Deep require tests or an explicit `-NoTestsReason`, which
  is not permission to omit useful tests. `-SourceSets` overrides inference; `-Artifacts` adds jar tasks.
- Do not run a full build or static analysis merely because Java changed. Task selection per change type
  is in `docs/validation.md` ("Choosing Gradle tasks").
- Run Gradle and Qodana only through `scripts/validate.ps1` or `scripts/run-validation.ps1`, never competing
  direct `gradlew` calls in the same checkout. Never delete another task's outputs, remove lock files, run
  global `gradlew --stop` or kill processes by name. Concurrency details: `docs/validation.md`.
- All worktrees share a few check slots. Run checks in the background and let them wait their turn; never bypass the queue, turn off the
  build cache or start a check again because it waits. Details: "Slots, landing queue and other PCs" in `docs/validation.md`.
- While working, use Quick with only the tests of the change. Run Focused on both versions, or Analysis with SonarLint, once at the end.
- Finish related edits, then batch checks once. Reuse successful validation while its inputs are unchanged;
  after a fix, rerun only the affected check. Read the compact result first and open only the relevant
  log excerpt on failure. Do not poll tools or reread guides to fill waiting time.

### Waiting for checks and landings

Waiting is normal only within a time budget. Every check and landing prints one when it starts, from earlier runs of the same kind on
this PC: `expected about 4 min (7 earlier runs), look into it after 8 min`. Note the start time and that limit.

- Whenever you are active (a message, a notification, the end of other work) and a job of yours is past its limit, or waits behind a
  run that the waiting message or `scripts/run-validation.ps1 Status` marks `OVERDUE`, look into it once: `Status` and the end of its
  log. That one look is not polling. Say what you found instead of waiting on in silence.
- Slow is not stuck. Cancel and restart only a run of your own (`-RunId <id> Cancel`), and only when its phase and output no longer
  move. Report another session's overdue run to the user and leave it alone.
- Before ending a turn to wait, check that something of yours is really running or queued. If nothing is, read its result and go on:
  do not wait for a notification that has come already or cannot come.
- A turn that ends waiting says in its last message what it waits for, since when, and the time after which it is overdue, so that
  the user sees at a glance whether to ask.
- When a job ends past its limit, say so in the report with the likely reason, such as a full queue or a cold build cache.
- Anything that took more than 5 minutes, waiting included, is reported at once, whatever its limit was: what it was, how long it took
  and why. Then remove the cause before you go on with anything else, so that it is fast the next time: a script, a rule, a missing
  cache, the order of your own steps. Look first whether another session already works on the same cause, and join or wait for it
  instead of changing the same files. A cause you may not touch by the rules above and below, such as another session's run, software
  to install or a security setting, is not fixed but named to the user with the fix you propose. The same slowness is never reported
  twice without a fix or that proposal.
- A run without history prints `no earlier run of this kind`. Until there is one, take 10 minutes for Quick and Focused, 20 for
  Analysis and 30 for Deep and Release as the limit, besides the time the queue messages show others ahead.

Before completion, review the scoped diff and complete the profile's relevant checks. Report the profile,
outcome and material validation gaps concisely.
