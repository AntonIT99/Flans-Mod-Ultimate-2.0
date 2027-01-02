# Checks

Three scripts, none of which waits for another session. The workflow itself is in `AGENTS.md` ("Work, check, push").

## Before the push: `scripts/validate.ps1`

`powershell -NoProfile -File scripts/validate.ps1 -Files '<path1;path2>' [-Tests '<filter>']`

- Formats the given files (Spotless for Java, the script itself for build files, Markdown and resource JSON), checks the syntax of
  JSON and PowerShell, and compiles the source sets they belong to.
- Formatting never covers the whole project: Spotless reads its files from a list this script writes, and does nothing without it.
- One Minecraft version: the first one for shared files, its own for a file below `versions/<version>/`. `-Full` compiles all
  versions, `-Versions` names them.
- `-Tests` runs the named tests. Run only the tests of the change here; GitHub runs all of them after the push.
- Tests of the main mod are in `src/test` and use no module, so they start without compiling a pack. A test that needs the classes of a
  module belongs in `src/<module>/test/java` (one version only: the same folder of that version) and runs in the task `<module>Test`.
  The script finds the task from the filter; `unitTests` runs all of them.
- `-Sonar` adds SonarLint for the given files. It is stopped and skipped after `-SonarSeconds` (90): static analysis never holds
  up work.
- `-Artifacts` adds jar tasks, `-SourceSets` overrides the source sets found from the paths, `-Plan` prints the Gradle tasks.
- Gradle keeps running between checks (daemon, build cache and configuration cache are on), so only the first check of a worktree
  is slow. On failure the errors are printed and the whole output stays in `.gradle/validate-<pid>.log`.

## The push: `scripts/land.ps1`

- `-Start <branch>` takes a free worktree: fetch, a branch at `origin/master`, the packs detached at theirs.
  It then compiles the main mod in the background, so that the first check is as quick as the later ones. `validate.ps1` waits for that
  compile if it is still running; its output is in `.gradle/warm-up.log`.
- Without options it pushes the commits of the worktree: it fetches all repositories at the same time, then rebases
  each pack and last the main repository on `origin/master` and pushes `HEAD:master`, again if origin moved in between. Then the worktree returns to a detached `master`, the
  branch is deleted and the verifier starts.
- It checks nothing and takes seconds. Several PCs push the same way; origin is the only meeting point.

## After the push: `scripts/verify.ps1`

- One runs per PC, started by `land.ps1`, in the worktree `../Flans-Mod-Ultimate-2.0-v` that it creates by itself. It takes the
  newest `master` of origin and of every pack and runs `compileAll` for all versions at low priority: no tests and no jars. Pushes that arrive during a run are
  covered by one more run.
- Green: the main checkout and its packs are fast-forwarded to that state. They never receive anything else.
- Red: `scripts/verify.ps1 -Status` lists the commits since the last green state and the errors; the owner fixes forward.
- State and the last output are in `%USERPROFILE%\.fmu\verify`.

## After the push: the tests on GitHub

- `.github/workflows/build.yml` runs all tests of both versions and builds the main jars on every push to `master`. A running
  build finishes; of the pushes made meanwhile only the newest is tested next. Nobody waits for it: the user says when it is red.
- No test runs twice: the tests of the Star Wars pack and those of the main mod that read it have a job of their own
  (`-PstarWarsTests=only`), the other job runs the rest (`-PstarWarsTests=without`). A test of the main mod that reads the pack needs
  `@Tag("starwars")`; `StarWarsTagTest` finds those without it. Pull requests have no access to the pack and run only the other job.
- The pack's repository is private and the logs are public, so its log only names the failed tests; run those here with
  `validate.ps1 -Tests` for the details. Other packs are only there in the release workflow.
- A push to a pack alone starts nothing; its tests run with the next push to the main repository.

## On request only

- Qodana inspections: `docs/intellij-inspections.md`.
- Checks of all bundled content that only run before a release, such as asset conflicts between packs: the `releaseTest` task of each
  version, which runs the tests tagged `release`. The release workflow includes it.
- Release jars: `scripts/build-jars.bat`.
- Games and profiling on the second PC: `docs/second-pc.md`.
