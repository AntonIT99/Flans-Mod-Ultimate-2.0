#!/usr/bin/env bash
# Creates the tags and the GitHub release of one Minecraft version.
# Usage: create-release.sh <title> <latest: true or false> "<tags>" "<jars>"
# The jars go into a draft first, and the tags follow once it is complete: a failed upload leaves nothing behind that
# would make the next run take these versions for released.
# Requires GITHUB_REPOSITORY, RELEASE_NOTES_FILE and an authenticated gh. See docs/github-releases.md.
set -euo pipefail

title="${1:?Name the release}"
latest="${2:?Say whether this becomes the latest release}"
read -r -a tags <<< "${3:?List the tags}"
read -r -a jars <<< "${4:?List the jars}"
repository="${GITHUB_REPOSITORY:?}"
notes="${RELEASE_NOTES_FILE:?}"
wait_seconds="${RELEASE_RETRY_SECONDS:-10}"
commit="$(git rev-parse HEAD)"

# Drafts this workflow made for the title; one prepared by hand is left alone.
drafts() {
    gh api --paginate "repos/$repository/releases" \
        --jq ".[] | select(.draft and .tag_name == \"$title\" and .author.login == \"github-actions[bot]\") | .id"
}

retry() {
    local attempt
    for attempt in 1 2 3; do
        "$@" && return 0
        [[ "$attempt" -eq 3 ]] || sleep "$wait_seconds"
    done
    return 1
}

find_draft() {
    draft="$(drafts)" && [[ "$draft" =~ ^[0-9]+$ ]]
}

for id in $(drafts); do
    echo "Removing the unfinished draft $id of an earlier run."
    gh api --silent --method DELETE "repos/$repository/releases/$id"
done

gh release create "$title" "${jars[@]}" --draft --target "$commit" --title "$title" --notes-file "$notes"
if ! retry find_draft; then
    echo "::error::The draft of $title cannot be found. Nothing was tagged; run the release again."
    exit 1
fi

# publish-release.py sets this to success before its first upload. While it is pending, a resumed run knows that nothing was sent.
retry gh api --silent --method POST "repos/$repository/statuses/$commit" -f "context=release-upload/started/$title" \
    -f state=pending -f "description=No platform upload has started yet"

for tag in "${tags[@]}"; do
    git tag -a "$tag" -m "$tag"
done
git push --atomic origin "${tags[@]}"

if ! retry gh api --silent --method PATCH "repos/$repository/releases/$draft" -F draft=false -f "make_latest=$latest"; then
    echo "::error::The tags exist, but the draft $title was not published. Publish it on the releases page, then resume with resume_release=$title."
    exit 1
fi
echo "Published $title."
