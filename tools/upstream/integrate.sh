#!/usr/bin/env bash
# SPDX-License-Identifier: AGPL-3.0-only
set -euo pipefail

upstream_repo=element-hq/element-x-android
upstream_url=https://github.com/$upstream_repo
baseline=tools/upstream/baseline.env
stable_tag='^v[0-9]+\.[0-9]+\.[0-9]+$'

report() {
    printf '%s\n' "$1" >> "$GITHUB_STEP_SUMMARY"
}

merge_for_review() {
    if git -c core.hooksPath=/dev/null merge --no-edit "$1"; then
        return
    fi
    report "Integration stopped while merging $2. See the run log for conflicting paths or Git errors."
    git diff --name-only --diff-filter=U
    exit 1
}

# Read the baseline from the trusted branch before switching to the integration candidate.
recorded_tag=$(sed -n 's/^UPSTREAM_TAG=//p' "$baseline")
recorded_commit=$(sed -n 's/^UPSTREAM_COMMIT=//p' "$baseline")
latest_tag=$(gh api "repos/$upstream_repo/releases/latest" --jq '.tag_name')
if ! [[ "$recorded_tag" =~ $stable_tag && "$latest_tag" =~ $stable_tag && "$recorded_commit" =~ ^[0-9a-f]{40}$ ]]; then
    report 'The recorded baseline or latest GitHub release has an unexpected format.'
    exit 1
fi
if ! git merge-base --is-ancestor "$recorded_commit" HEAD; then
    report 'The recorded upstream commit is missing from the default branch history.'
    exit 1
fi

# Resolve into FETCH_HEAD without replacing any local tags.
git fetch --no-tags "$upstream_url.git" "refs/tags/$latest_tag"
latest_commit=$(git rev-parse 'FETCH_HEAD^{commit}')
report "Recorded baseline: \`$recorded_tag\` (\`$recorded_commit\`). Latest stable release: [$latest_tag]($upstream_url/releases/tag/$latest_tag) (\`$latest_commit\`)."

if [[ "$latest_tag" == "$recorded_tag" && "$latest_commit" == "$recorded_commit" ]]; then
    report 'The recorded baseline is current.'
    exit 0
fi

if [[ "$latest_tag" == "$recorded_tag" ]] ||
    [[ $(printf '%s\n' "$recorded_tag" "$latest_tag" | sort -V | tail -n 1) != "$latest_tag" ]] ||
    ! git merge-base --is-ancestor "$recorded_commit" "$latest_commit"; then
    report 'The release tag moved or the latest release does not descend from the recorded baseline. Review upstream history before proceeding.'
    exit 1
fi

branch="integration/element-x-$latest_tag"
existing_pr=$(gh pr list --repo "$GITHUB_REPOSITORY" --head "$branch" --base "$BASE_BRANCH" \
    --state all --limit 1 --json state,url --jq '.[0] // {}')
pr_state=$(jq -r '.state // ""' <<< "$existing_pr")
if [[ -n "$pr_state" && "$pr_state" != OPEN ]]; then
    report 'A previous integration pull request is closed. Review its disposition before preparing this release again.'
    exit 1
fi

base_commit=$(git rev-parse HEAD)
git config user.name 'github-actions[bot]'
git config user.email '41898282+github-actions[bot]@users.noreply.github.com'
if [[ -n $(git ls-remote --heads origin "refs/heads/$branch") ]]; then
    git fetch --no-tags origin "refs/heads/$branch"
    git switch --detach FETCH_HEAD
    merge_for_review "$base_commit" "$BASE_BRANCH"
fi
merge_for_review "$latest_commit" "$latest_tag"
printf 'UPSTREAM_TAG=%s\nUPSTREAM_COMMIT=%s\n' "$latest_tag" "$latest_commit" > "$baseline"
if ! git diff --quiet -- "$baseline"; then
    git add -- "$baseline"
    git -c core.hooksPath=/dev/null commit -m "Record Element X $latest_tag as the upstream baseline" \
        -m "Track the exact stable release commit for subsequent upstream integrations."
fi

candidate=$(git rev-parse HEAD)
remote_base=$(git ls-remote --heads origin "refs/heads/$BASE_BRANCH" | cut -f 1)
if [[ "$remote_base" != "$base_commit" ]]; then
    report 'The default branch advanced during this run. Start a fresh run from the default branch.'
    exit 1
fi
git -c credential.helper= -c 'credential.helper=!gh auth git-credential' \
    push origin "$candidate:refs/heads/$branch"
if [[ "$pr_state" == OPEN ]]; then
    pr_url=$(jq -r .url <<< "$existing_pr")
else
    pr_url=$(gh pr create --repo "$GITHUB_REPOSITORY" --base "$BASE_BRANCH" --head "$branch" \
        --draft --title "Integrate Element X $latest_tag" --body-file - <<BODY
Update Element X from \`$recorded_tag\` (\`$recorded_commit\`) to \`$latest_tag\` (\`$latest_commit\`).

- [Release notes]($upstream_url/releases/tag/$latest_tag)
- [Changes since the recorded baseline]($upstream_url/compare/$recorded_commit...$latest_commit)
- [Upstream security advisories]($upstream_url/security/advisories)
- [Integration workflow runs](https://github.com/$GITHUB_REPOSITORY/actions/workflows/upstream-integration.yml)

Review the upstream changes and security advisories, confirm the Android build and tests pass for the candidate commit, and check fork-specific behavior before merging. Stable publication uses the separate release process.
BODY
    )
fi
report "Candidate \`$candidate\` is available for [review]($pr_url). See the verification job for build and test results."
printf 'candidate=%s\n' "$candidate" >> "$GITHUB_OUTPUT"
