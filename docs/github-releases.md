# GitHub releases and tags

Use `<modid>-<minecraft-version>-<module-version>` for Git tags and GitHub
release titles. Each tag identifies the release commit for that Minecraft version.

| Release scope | Example tag and release title |
| --- | --- |
| Main mod only | `flansmodultimate-1.20.1-2.2` |
| Main mod patch | `flansmodultimate-1.20.1-2.2.1` |
| NPC submod only | `wolffsmodnpcs-1.20.1-2.2.1` |
| Main mod and NPC submod together | `flansmodultimate-1.20.1-2.2` |

Use the releasing module's actual version. The main mod may use `2.X` for a
major release and `2.X.Y` for a patch; do not append `.0` to a `2.X` version.
NPC versions use their independent `2.X.Y` version, so their patch number may
differ from the main mod's.

For a combined release, the main mod determines the tag and release title.
List both module versions in the release description and attach the intended
module and content-pack JARs, preserving each artifact's own version. For
example, `flansmodultimate-1.20.1-2.2` may include
`flansmodultimate-1.20.1-2.2.jar` and `wolffsmodnpcs-1.20.1-2.2.0.jar`.

If only the NPC submod changes after a combined release, create an NPC tag;
do not move or reuse the published main-mod tag. Create separate tags and
releases for each Minecraft version; both may name the same commit.

## Release from GitHub Actions

Run the **Release** workflow from the Actions tab on `master`, after the version
and changelog are final. `minecraft` selects `both` versions or one of them; each runs
as its own job, so one can fail without stopping the other. For its Minecraft version a
job releases each module whose current version has no tag and no matching jar on an
earlier GitHub release:

- the main mod, the NPC mod, or both, each getting its tag;
- every content pack with a changed version, attached to the same release, with
  no tag of its own unless only packs changed, when the first pack names the release;
- the same modules to CurseForge and Modrinth, after the GitHub release. Each
  module goes to the destinations it has configured; the others report `SKIPPED`.

`dry_run` is ticked by default: it builds and previews without publishing, and
keeps the jars as one workflow artifact per version. Untick it to publish, which
works on `master` only; a dry run works on any branch.

The workflow needs these repository secrets:

- `CURSEFORGE_API_TOKEN`: see [CurseForge releases](curseforge-releases.md).
- `MODRINTH_API_TOKEN`: see [Modrinth releases](modrinth-releases.md).
- `PACK_REPOS_TOKEN`: a fine-grained token with read-only Contents access to the
  five `Wolff-*` pack repositories, `Flans-Mod-Ultimate-2-Archive-Packs` and
  `Flans-Mod-Ultimate-2-TaP-Archive-Packs`. Each needs the branch named by `PACK_BRANCH` in
  `release.yml`; the run fails when one is missing.
  The archive repository holds three modules; each is released once its
  `fmu-module.gradle` names a destination.

The jars go into a draft release first. The tags are pushed once the draft is complete, and
then the draft is published. When a run fails:

- **before the tags exist**, run the workflow again; it replaces the unfinished draft.
- **after the tags, with the release still a draft**, publish the draft on the releases page,
  then resume its uploads as described below. A normal run stops and names that draft.
- **during the platform uploads**, resume them as described below.
- **only at the update JSON**, the uploads are unaffected. A resumed run writes the files again.

### Resume platform uploads

Start a new **Release** run on `master` and enter the existing GitHub tag in
`resume_release`. The tag also decides the Minecraft version. Keep `dry_run` checked to preview the
decisions, then uncheck it to upload. The workflow downloads the JARs from
that GitHub release. `master` must still configure the matching module
versions and destinations. It skips confirmed uploads and continues through
the other targets when an upload fails. The run summary reports every target.

The workflow records upload acceptance in GitHub commit statuses, keyed by
platform task, project ID and GitHub asset ID. The accepted uploads from
Release #7 and #8 are already recognized. An interrupted or unconfirmed
request is held for review. Check the destination's author dashboard,
including files awaiting approval, then enter an `upload_overrides` value:

- `publishCurseForgeArchiveModern=published` records a file already uploaded
  through the dashboard.
- `publishCurseForgeArchiveModern=missing` allows another attempt after you
  verify the file is absent. Use the same check for older releases without
  recorded upload history.

Separate multiple entries with spaces or commas. Enter any manual uploads
before resuming so they can be skipped. Content packs without their own
changelog use the main mod's.

Enable `skip_large_curseforge_uploads` to leave CurseForge JARs of 500 MB
(500,000,000 bytes) or more open for manual dashboard upload. The run summary
lists them as skipped, and the same option applies to a resume dry run.

## Update JSON

The main mod and the NPC mod name an update JSON in the `updateJSONURL` of their
`mods.toml`. Forge and NeoForge read it once per launch for their update check,
whose result the title-screen notice shows. The files live on the `update-json`
branch and are served through `raw.githubusercontent.com`, which, unlike the
GitHub API, has no per-address rate limit.

After the platform uploads, the release workflow runs `scripts/write_update_json.py`,
which derives `<modid>.json` for both mods from all release tags, and pushes the
result to `update-json`; a dry run prints the files instead. Each Minecraft
version lists its versions with the release page that ships them, and its newest
version as both `latest` and `recommended`. After creating tags by hand, run the
script with `--out` pointing at a checkout of `update-json`, then commit and push
that branch.

## Create and push tags manually

Create an annotated tag with `git tag -a`. Replace `<commit-hash>` with the
release commit; omit it to tag the current `HEAD`. The `-m` option supplies
the annotation message.

Main mod release:

```bash
git tag -a flansmodultimate-1.20.1-2.2 <commit-hash> -m "Flan's Mod Ultimate 2.2 for Minecraft 1.20.1"
git push origin flansmodultimate-1.20.1-2.2
```

NPC submod release:

```bash
git tag -a wolffsmodnpcs-1.20.1-2.2.0 <commit-hash> -m "NPC Vehicles & Soldiers 2.2.0 for Minecraft 1.20.1"
git push origin wolffsmodnpcs-1.20.1-2.2.0
```

For a combined release, use the main-mod example. Optionally create the NPC
tag at the same commit as well: multiple tags can point to one commit, while
a GitHub release is associated with one tag. Attach the combined GitHub release
to the main-mod tag.

Pushing a tag does not create a GitHub release. Create the release separately
on GitHub and select the existing tag. Use these commands for new tags only;
the examples above may already exist in the repository.

For CurseForge and Modrinth destinations, metadata and upload tasks, see
[CurseForge releases](curseforge-releases.md) and
[Modrinth releases](modrinth-releases.md).
