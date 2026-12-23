#!/usr/bin/env bash
# Finds the modules of this checkout whose current version has not been released yet for one Minecraft version.
# Usage: detect-release.sh <Minecraft version>
# A version counts as released when its tag exists or a GitHub release already holds its jar.
# Requires GITHUB_OUTPUT, RELEASE_NOTES_FILE and GITHUB_REPOSITORY, an authenticated gh, and fetched tags.
# See docs/github-releases.md.
set -euo pipefail

minecraft="${1:?Name the Minecraft version, for example 1.20.1}"
output="${GITHUB_OUTPUT:?}"
notes="${RELEASE_NOTES_FILE:?}"
repository="${GITHUB_REPOSITORY:?}"

if [[ "$(sed -n 's/^minecraft_version=//p' "versions/$minecraft/gradle.properties" 2> /dev/null | tr -d '\r ')" != "$minecraft" ]]; then
    echo "::error::This checkout has no version folder for Minecraft $minecraft."
    exit 1
fi
# The Gradle project of this version, as settings.gradle names it.
project="$(sed -n "s|^project('\(:[^']*\)')\.projectDir = file('versions/$minecraft').*|\1|p" settings.gradle)"
: "${project:?settings.gradle declares no project for versions/$minecraft}"

property() { sed -n "s/^$1=//p" gradle.properties | tr -d '\r ' | head -n 1; }
field() { sed -n "s/.*$2: *'\([^']*\)'.*/\1/p" "$1" | tr -d '\r' | head -n 1; }

# A draft is a release that did not finish, so its jars do not count.
assets="$(gh api --paginate "repos/$repository/releases" --jq '.[] | select(.draft | not) | .assets[].name')"
drafts="$(gh api --paginate "repos/$repository/releases" --jq '.[] | select(.draft) | .tag_name')"
while read -r draft; do
    if [[ "$draft" == *"-$minecraft-"* ]] && git rev-parse -q --verify "refs/tags/$draft" > /dev/null; then
        echo "::error::The release $draft is tagged but still a draft. Publish it on the releases page, then resume with resume_release=$draft."
        exit 1
    fi
done <<< "$drafts"

is_released() {
    git rev-parse -q --verify "refs/tags/$1-$minecraft-$2" > /dev/null || grep -Fxq "$1-$minecraft-$2.jar" <<< "$assets"
}

require_changelog() {
    local heading
    if [[ ! -f "$1" ]]; then
        echo "::error::The changelog $1 of version $2 does not exist."
        exit 1
    fi
    heading="$(grep -m 1 . "$1" | tr -d '\r')"
    if [[ "$heading" != *" $2" ]]; then
        echo "::error file=$1::The changelog heading '$heading' does not end in version $2."
        exit 1
    fi
}

# Upload tasks of one artifact, as derived in gradle/curseforge.gradle and gradle/modrinth.gradle.
# A destination without a configured project URL skips its own task.
upload_tasks() {
    local name="${1%Jar}"
    echo "$project:publishCurseForge${name^} $project:publishModrinth${name^}"
}

tags=()
tasks=()
jars=()
pack_jars=()

select_module() { # id, version, upload tasks
    tasks+=("$3")
    jars+=("versions/$minecraft/build/libs/$1-$minecraft-$2.jar")
}

: > "$notes"

main_id="$(property mod_id)"
main_version="$(property mod_version)"
if ! is_released "$main_id" "$main_version"; then
    main_changelog="changelogs/$main_id/$main_version.md"
    require_changelog "$main_changelog" "$main_version"
    tags+=("$main_id-$minecraft-$main_version")
    select_module "$main_id" "$main_version" "$project:publishCurseForgeMod $project:publishModrinthMod"
    cat "$main_changelog" >> "$notes"
    echo >> "$notes"
    echo "Main mod: $main_version"
fi
has_main="${#tags[@]}"

npc_descriptor=src/npcs/fmu-module.gradle
npc_id="$(field "$npc_descriptor" modId)"
npc_version="$(field "$npc_descriptor" archiveVersion)"
if ! is_released "$npc_id" "$npc_version"; then
    npc_changelog="changelogs/$npc_id/$npc_version.md"
    require_changelog "$npc_changelog" "$npc_version"
    tags+=("$npc_id-$minecraft-$npc_version")
    select_module "$npc_id" "$npc_version" "$(upload_tasks "$(field "$npc_descriptor" jarTask)")"
    cat "$npc_changelog" >> "$notes"
    echo >> "$notes"
    echo "NPC mod: $npc_version"
fi

# Modules sharing one repository have their descriptors one level deeper.
for descriptor in src/*/fmu-module.gradle src/*/*/fmu-module.gradle; do
    [[ -f "$descriptor" ]] || continue
    [[ "$descriptor" == "$npc_descriptor" ]] && continue
    [[ -n "$(field "$descriptor" projectUrl)" ]] || continue
    id="$(field "$descriptor" modId)"
    version="$(field "$descriptor" archiveVersion)"
    is_released "$id" "$version" && continue
    select_module "$id" "$version" "$(upload_tasks "$(field "$descriptor" jarTask)")"
    pack_jars+=("$id-$minecraft-$version.jar")
    # A release needs a tag, so a pack-only release is named after its first pack.
    [[ "${#tags[@]}" -gt 0 ]] || tags+=("$id-$minecraft-$version")
    echo "Content pack: $id $version"
done

if [[ "${#pack_jars[@]}" -gt 0 ]]; then
    echo "## Content packs" >> "$notes"
    echo >> "$notes"
    printf -- '- `%s`\n' "${pack_jars[@]}" >> "$notes"
fi

if [[ "${#tags[@]}" -eq 0 ]]; then
    echo "Nothing to release: every current version is already released."
    echo "release=false" >> "$output"
    exit 0
fi

{
    echo "release=true"
    echo "title=${tags[0]}"
    echo "latest=$([[ "$has_main" -gt 0 ]] && echo true || echo false)"
    echo "tags=${tags[*]}"
    echo "project=$project"
    echo "tasks=${tasks[*]}"
    echo "jars=${jars[*]}"
} >> "$output"
