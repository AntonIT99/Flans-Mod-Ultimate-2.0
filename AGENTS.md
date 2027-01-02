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

- Both versions behave the same; support for the Sable mod is the only intended difference.
- Write new code in `src/`. Give a class a copy per version only where the Minecraft or loader APIs force it, keep that
  part small, and never keep the same file in `src/` and a version folder. Shared code uses Java 17 features only.
- Prefix Gradle tasks with the project. Output is in `versions/<version>/build`.

## Work, check, push

The main checkout is the user's test checkout: it only follows commits that compile, and nobody edits there or in its
packs. Work happens in the dev worktrees next to it, `../Flans-Mod-Ultimate-2.0-dev`, `-dev2` and `-dev3`, each with a linked worktree
of every nested pack repository.

1. **Take a worktree.** One is free when it and its packs are on a detached `HEAD` without changes. In the first free one run
   `powershell -NoProfile -File scripts/land.ps1 -Start <branch>`: it fetches and puts you on a branch at the newest `master`. The
   branch shows other sessions that the worktree is taken. Make a temporary worktree only when none is free.
2. **Check.** `powershell -NoProfile -File scripts/validate.ps1 -Files '<path1;path2>'` formats your files and compiles what they
   belong to in one Minecraft version; add `-Tests '<filter>'` for tests of the change. It takes seconds to a few minutes and
   never queues. Add `-Full` for both versions when the change touches `versions/`, `platform/` or mixins.
3. **Commit and push.** Commit in each repository you changed, then `powershell -NoProfile -File scripts/land.ps1`: it rebases on
   `master`, pushes the packs and the main repository, and frees the worktree. On a conflict it says where; resolve, check, run it again.
4. **Go on.** After the push both versions and all packs are compiled in the background. Read the result with
   `powershell -NoProfile -File scripts/verify.ps1 -Status` when you are next active. If `master` is red and one of the listed commits
   is yours, fix it with a new commit at once; do not wait for it otherwise. All tests run on GitHub: do not run them here or watch
   the pipeline, the user says when it is red.

- Never run the full test suite on a PC, also not to measure or compare times. If you need a full run, push and let GitHub do it, then read
  results and times from its jobs. Here run only the tests of your change.
- Nothing here waits for another session. Do not build queues, locks or waiting loops around these scripts.
- Anything that took more than 5 minutes is reported at once: what, how long, why. Then remove the cause before going on, or name it
  to the user with the fix you propose if it is not yours to change.
- Run SonarLint only for substantial logic changes, with `-Sonar`: it is skipped by itself when it takes longer than 90 seconds.
  Qodana and full jar builds run only when the user asks. Details: `docs/validation.md`.
- Run Gradle through these scripts or `scripts/run-on.ps1`.
- Never remove the dev worktrees or run `git clean -x` in them: their game directories and the packs would be lost.
- If uncommitted edits in the main checkout keep it from following `master`, do not stash or overwrite them: say so.
- Some folders below `src/` (such as `src/wolff*pack/`) are published git repositories of their own, excluded through
  `.git/info/exclude`. Check `git -C <dir> status` and commit inside them; a clean root `git status` says nothing about them.
- Commit and push finished work without asking. Stage explicit paths only and leave the changes of others alone.
- Never add AI attribution to commits or pull requests, also in commits a subagent makes for you.
- Keep final reports to about ten lines: changed paths, what was checked with which result, open gaps or decisions.

## Games and tests in Minecraft

Only when the user asks for a game test, a reproduction in Minecraft, multiplayer verification or profiling: read
`.agents/skills/flans-game-testing/SKILL.md` first. It says which version to test, how to start games on the second PC
(`scripts/run-on.ps1 auto`, never another way) and which tool fits. For a check of the finished JARs read
`.agents/skills/flans-production-testing/SKILL.md` instead.

## Read before you work on

| Task | Read first |
| --- | --- |
| Version-dependent changes, behaviour taken from a legacy source | `.agents/skills/flans-version-porting/SKILL.md` |
| Legacy and fork sources, the wiki | `docs/references.md` |
| Labjac fork features the Tyrants and Plebeians packs use | `.agents/skills/labjac-feature-port/SKILL.md` |
| Built-in `*_categories.json` | `src/main/resources/config/AGENTS.md`, then `.agents/skills/flans-category-research/SKILL.md` |
| Syncing pack `.txt` definitions with category values | `.agents/skills/content-pack-definition-sync/SKILL.md` |
| Ammunition of a pack | `.agents/skills/content-pack-ammunition-expansion/SKILL.md` |
| Visual effects of a pack | `.agents/skills/content-pack-visual-effects-expansion/SKILL.md` |
| `muzzleFlashPoint` coordinates | `.agents/skills/content-pack-muzzle-flash-points/SKILL.md` |
| Driveable hitboxes and their HP | `.agents/skills/content-pack-driveable-hitboxes/SKILL.md` |
| Models, textures, icons, sounds, weapons or vehicles of a pack | `docs/content-rules.md` |
| A vehicle, towed gun or plane of Wolff's packs | `.agents/skills/add-vehicle/SKILL.md` |
| Anything in the Star Wars pack | `src/wolffstarwarspack/AGENTS.md` |
| Decompiling bytecode-only reference classes | `.agents/skills/mod-class-decompilation/SKILL.md` |
| The wiki `ConfigReference.md` | `.agents/skills/config-reference-audit/SKILL.md` |
| A changelog, or `mod_version`, `archiveVersion`, `api_version` | `docs/changelogs.md` |
| A mixin or mixin config | `src/main/java/com/flansmodultimate/mixin/AGENTS.md`; at most one mixin class per target |
| Bundled texture indexes and muzzle measurements | `docs/bundled-pack-indexes.md`; never hand-edit the generated JSON |
| Config options shown in the options screen | `src/main/resources/assets/AGENTS.md`: translation keys in the same change, every locale |

Query `*_categories.json`, bulk pack `.txt` definitions, lang files, logs and reference repositories with `rg` or `jq`; never read them whole.

## Code rules

- Keep gameplay state server-authoritative. Do not initialize client-only classes from common or server code.
- Keep Forge and NeoForge references (`net.minecraftforge`, `net.neoforged`) in `platform/` or `mixin/`.
  `LoaderBoundaryTest` enforces this; its allowlist may only shrink.
- Preserve deterministic legacy-content loading. Do not bulk-change definition whitespace, casing, filenames, encodings or layouts.
- Do not edit generated output or runtime files; change the generator or its input.
- Keep the main mod, bundled packs and official packs as separate artifacts.
- Keep new tests fast, so that the test suite stays short. Add one only for behaviour no other test covers and prefer extending one. Read
  files, parse packs and bootstrap the game once per class, not per test; check the smallest sample that proves the point, never sleep, and
  compute heavy checks in parallel. Look at the time of a new test in `versions/<version>/build/test-results`: one over 1 second needs a
  reason, and a scan of all content is tagged `release`.
- Style: Allman braces, 4 spaces, 200 columns, fields before methods, Lombok over boilerplate. `scripts/validate.ps1` formats
  the rest, only in the files you give it: never format the whole project. Use `// spotless:off` only for deliberately hand-aligned code, and never reformat files you did not otherwise change.
- No `volatile` on non-primitive fields (use `AtomicReference`). When required code is flagged by SonarLint or IntelliJ, keep it
  and add a narrowly scoped `@SuppressWarnings` with a short reason.

## Documentation

- Write documentation only when it explains a new mechanic or a fundamental change to users or developers. Content additions
  and finished work are not a reason. Changelogs are the exception: keep them current.
- Document features as platform independent; name a loader or Minecraft version only for a lasting difference.
