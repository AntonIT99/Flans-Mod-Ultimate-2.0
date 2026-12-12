# Modrinth releases

Modrinth publishing mirrors [CurseForge releases](curseforge-releases.md): every
artifact has an independent upload task, enabled only when its configured project
URL is nonblank, and regular `build`, `assemble`, and Maven publishing never
upload. Destinations are configured separately, so an artifact can go to one
platform, both, or neither.

Run the task from the checkout for the Minecraft version you are releasing:

| Branch | Minecraft version | Loader tag | JDK |
| --- | --- | --- | --- |
| `master` | 1.20.1 | forge | 17 |
| `1.21.1` | 1.21.1 | neoforge | 21 |

Each invocation publishes only that checkout's version to the same Modrinth
project; the version number carries the Minecraft version, as the manual uploads
did: `1.20.1-2.4`, `1.21.1-2.4`. Publishing is limited to these two versions for now.

## Separate tasks

| Upload task | Artifact task | Configuration prefix |
| --- | --- | --- |
| `publishModrinthMod` | `jar` | `modrinthMod` |
| `publishModrinthPacksManager` | `packsManagerJar` | `modrinthPacksManager` |
| `publishModrinthNpcs` | `npcsJar` | `modrinthNpcs` |

Every module registered by `src/*/fmu-module.gradle` gets its own task, named
from its JAR task exactly as on CurseForge: `myPackJar` gets
`publishModrinthMyPack` and the prefix `modrinthMyPack`. List them with:

```powershell
.\gradlew.bat tasks --group publishing
```

Only the main mod has a Modrinth project today
(<https://modrinth.com/mod/flans-mod-ultimate-2>); every other task reports
`SKIPPED` until its URL is filled in.

## Configure a destination

The main mod and Packs Manager keep their settings in `gradle.properties`:

```properties
modrinthModProjectUrl=https://modrinth.com/mod/flans-mod-ultimate-2
modrinthModProjectId=lUaUdY0j
```

A module uses the `modrinth` map inside its `registerFmuModule(...)` call in
`src/<module>/fmu-module.gradle`, next to its `curseforge` map:

```groovy
modrinth: [
    projectUrl: 'https://modrinth.com/mod/your-pack-slug',
    projectId: 'AbCdEfGh'
],
```

Optional keys are `changelog` (path relative to the checkout root), `releaseType`,
`gameVersions`, `requiredDependencies`, and `optionalDependencies`. Per-artifact Gradle properties,
including `-P` options, override the module's map; an explicitly blank URL
property disables a module even when its descriptor contains a URL.

Unlike CurseForge, the Modrinth API never accepts slugs in a version payload. The
URL enables publishing; the **Project ID** does the work. It is the
eight-character ID under "Technical information" on the project page, or in
`https://api.modrinth.com/v2/project/<slug>`. The main mod and each module need
their own Modrinth project, and modules automatically require the main mod
through `modrinthModProjectId`.

Generate a **personal access token** at
[Modrinth account settings](https://modrinth.com/settings/pats) with the
*Create versions* scope. Supply it through the `MODRINTH_API_TOKEN` environment
variable (`MODRINTH_TOKEN` also works). The token is read at task execution, kept
out of configuration-cache inputs, and never printed by the release tooling.

Changelogs come from the same files as CurseForge, uploaded whole as Markdown:
`changelogs/<mod id>/<version>.md`. These settings apply to all tasks unless
overridden per artifact:

```properties
modrinthReleaseType=release
modrinthFeatured=false
```

Release types are `release`, `beta`, and `alpha`. `modrinthFeatured=true` pins the
new versions on the project page; the manual uploads were not featured. Each
artifact can override `Changelog`, `ReleaseType`, `GameVersions`,
`RequiredDependencies`, and `OptionalDependencies`:

```properties
modrinthOfficialPacksChangelog=release-notes/classic-packs.md
modrinthOfficialPacksReleaseType=beta
modrinthOfficialPacksGameVersions=1.20.1,1.20.2,1.20.4
modrinthOfficialPacksRequiredDependencies=AbCdEfGh
modrinthOfficialPacksOptionalDependencies=u6dRKJwZ,uCdwusMi
```

`GameVersions` defaults to this checkout's `minecraft_version` and must include
it; widen it only for a jar that genuinely runs on the extra versions.
Dependencies are comma-separated Modrinth project IDs, never slugs, and are
listed on every uploaded version, so the list is part of each branch's settings:

| Mod | Project ID | 1.20.1 | 1.21.1 |
| --- | --- | --- | --- |
| Just Enough Items | `u6dRKJwZ` | yes | yes |
| Distant Horizons | `uCdwusMi` | yes | yes |
| Entity Culling | `NNAgCjsB` | yes | yes |
| BuildCraft Community Edition | `z3Aj5eOl` | yes | yes |
| Oculus | `GchcoXML` | yes | no |
| Embeddium | `sk9rgfiA` | yes | no |
| Sodium | `AANobbMI` | no | yes |
| Iris Shaders | `YL57xq9U` | no | yes |
| Sable | `T9PomCSv` | no | yes |

The main mod's `modrinthModOptionalDependencies` in `gradle.properties` holds the
branch's list, matching the versions published by hand before. On `1.21.1` it is
`u6dRKJwZ,uCdwusMi,NNAgCjsB,z3Aj5eOl,AANobbMI,YL57xq9U,T9PomCSv`, next to
`ext.modrinthModLoader = 'neoforge'` in `build.gradle`. Sable, Sodium and Iris
exist only for 1.21.1; Oculus and Embeddium only for 1.20.1.

Artifact filenames, display names, and versions come from their existing JAR
tasks, so Forge uploads use the output of their `reobf` tasks in `build/libs` and
NeoForge uploads the compiled JAR. The version title is the artifact's name and
version, such as `Flan's Mod Ultimate 2.4`.

## Preview and upload

Validate settings without building or making network requests (no token needed
when previewing):

```powershell
.\gradlew.bat validateModrinthMod -PmodrinthDryRun=true
```

Build the artifact and print its destination and metadata without uploading:

```powershell
.\gradlew.bat publishModrinthMod -PmodrinthDryRun=true
```

After setting the token in the environment, publish just that artifact:

```powershell
.\gradlew.bat publishModrinthMod
```

The optional `validateModrinth` and `publishModrinth` tasks operate on all
URL-enabled destinations in that checkout. All selected settings and artifacts are
checked and built before the first upload, and uploads run in a deterministic
order. When both platforms are requested for one artifact, CurseForge goes first,
so a failed CurseForge upload stops the run before Modrinth: retry with the
individual `publishModrinth<Name>` task.

A successful response prints the new Modrinth version ID; the version is listed
immediately. Uploads are never automatically retried: a network failure may happen
after the server accepted the file. Check the project's version list before retrying.

## Verify the tooling

The local integration checks exercise multipart requests, artifact selection,
disabled modules, required and optional dependencies, game versions, credentials, previews, version
restrictions, reobfuscation, configuration-cache reuse, and upload failures
against a localhost server with synthetic JARs. They never send requests to
Modrinth:

```powershell
python scripts/testModrinthPublishing.py --java-home "C:/path/to/matching-jdk"
```

The task implementation follows the [Modrinth create-version API](https://docs.modrinth.com/api/operations/createversion/).
