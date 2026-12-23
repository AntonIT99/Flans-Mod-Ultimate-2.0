---
name: flans-version-porting
description: Implement version-dependent changes for the maintained Minecraft versions, or port behaviour from legacy 1.7.10/1.12.2 sources.
---

# Flans Version Porting

Both maintained Minecraft versions are built from `master` and behave the same.
Treat source code as evidence of semantics, not as text to translate mechanically.

## Choose the workflow

- For a change that touches Minecraft or loader APIs, use the workflow below.
- For implementation or migration based on 1.7.10, 1.12.2, or another legacy
  fork, read [references/legacy-to-modern.md](references/legacy-to-modern.md)
  before investigating or editing. It contains the source-authority order,
  repository paths, concept mappings, and legacy semantic traps. Recover the
  behaviour with it first, then implement it here.

## Maintained versions

| Minecraft | Loader | Gradle project | Java | Build plugin |
| --- | --- | --- | --- | --- |
| 1.20.1 | Forge 47.4.x | `:forge-1.20.1` | 17 | ModDevGradle Legacy |
| 1.21.1 | NeoForge 21.1.x | `:neoforge-1.21.1` | 21 | ModDevGradle |

Exact numbers are in `versions/<version>/gradle.properties`.

## Where code belongs

| Location | Content |
| --- | --- |
| `src/<module>` | Everything that compiles and behaves the same for both versions, in Java 17 |
| `versions/<version>/src/<module>` | Classes and resources only this version uses, in the same package or folder |
| `src/<pack>/versions/<version>` | The same for a content pack, inside its own folder |
| `gradle/version-module.gradle` | Build logic of both versions; `versions/<version>/build.gradle` holds the rest |

- Decide for the smallest unit. When a method of a large class differs, move that
  call into a `platform` helper with the same signature in both version folders and
  keep the class shared; do not copy the class.
- A file exists either in `src/` or in the version folders, never in both. A class
  one version keeps to itself must have a counterpart in the other, or no shared caller.
- When both copies become identical, move the file to `src/` and delete the copies.
- Pack content never differs between versions. Only the start class, the mod
  description, the pack format and generated measurements have a copy per version.
- Support for the Sable mod is the only intended difference in behaviour.

## Workflow

1. Define the observable contract: authority side, state owner, lifecycle,
   persistence, packet direction, rendering result, content syntax, and failure
   behaviour.
2. Find the nearest established implementation by semantic role, not only by
   class or method name. Trace registration and call sites too.
3. Read [platform-independent practices](../../../docs/platform-independent-practices.md)
   for the existing helpers, and search
   [version differences](../../../docs/minecraft-version-code-differences.md) for the
   affected classes or APIs. Read only the relevant sections.
4. Implement the shared part first, then the version part for both versions in the
   same change. Check the API in both; a call that compiles can still behave
   differently.
5. Audit the coupled surfaces in both versions: registration, events, networking,
   saved and synced state, client setup, mixin configs, resources and data
   generation, configuration, metadata, and packaging.
6. Update the version-differences document when a lasting API difference was added,
   changed or removed: the source API, the adaptation, why it is needed and its
   observable effect. Edit an existing entry rather than adding a duplicate.

## Invariants

- Keep gameplay state and validation server-authoritative. A client packet is a
  request, never proof that an action is legal.
- Never initialize client-only classes from common or dedicated-server paths.
- Preserve deterministic legacy-content loading, case-insensitive directive
  compatibility where already supported, registry/resource identities, save
  keys, and packet ordering unless migration is explicitly part of the task.
- Forge uses `META-INF/mods.toml`, NeoForge `neoforge.mods.toml`; keep names,
  descriptions and dependencies in both in step.
- Resource folders differ in places, for example `structures`/`structure` and other
  data folders renamed to the singular in 1.21. A shared resource in the wrong
  folder is ignored without an error.
- Update the sibling wiki when user-facing behaviour changes.

## Validation

Follow the root `AGENTS.md`. `scripts/validate.ps1` checks shared files for both
versions and version files for their own; run at least one version's tests for each
side of a seam. Registration, networking, resource-loading and packaging changes
also need the affected artifact tasks of both projects. A full `build` is for loader
setup, shared build changes, release verification, or effects scoped checks cannot
cover.

For client-sensitive changes include a dedicated-server-safe compile or focused
check; for networking cover both packet directions. Live clients, servers,
GameTests and profiling remain on demand under the root game-testing policy.
Report checks that could not be run.
