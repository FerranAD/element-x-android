# Upstream maintenance

The initial stable reference is [Element X Android v26.11.1](https://github.com/element-hq/element-x-android/releases/tag/v26.11.1) at `3a61e4fdcd2d0ec316d33bcaad753837152119e9`. The fork's existing `develop` tip at setup, `8ef70888aeb5ca8eb94071ee3ce29490e4c494d7`, already contains that release and 335 additional commits. Use a separate checkout of the stable commit for an unmodified baseline build. The monitor integrates into the fork's default branch without rewriting its history.

## Enable and run the monitor

Merge the workflow into the fork's default branch and enable Actions and the workflow in the fork if GitHub disabled them by default. In the repository's Actions settings, allow GitHub Actions to create pull requests. The workflow uses the built-in token. It runs daily at 06:25 UTC and after changes to the monitor or baseline on `develop`. To run it manually, use **Actions → Track stable Element X releases → Run workflow** on the default branch.

A successful integration creates or updates a draft pull request from `integration/element-x-<tag>`. The pull request links to the release notes, comparison, and upstream security advisories. Review those sources for security fixes and prioritize any applicable updates. The workflow's verification job builds the F-Droid debug APK and runs unit tests for the exact candidate SHA. Check the run summary for the commit and pull request. GitHub may also require repository approval to run separate workflows triggered by a pull request created with the built-in token. [GitHub token documentation](https://docs.github.com/en/actions/concepts/security/github_token)

If a merge conflicts, the failed run lists the conflicting files and preserves the published branch. Fetch the integration branch if it exists. Otherwise, create it from the current default branch. Merge the current default branch and the verified upstream tag as needed, resolve the conflicts, and push a fast-forward update. Rerun the monitor to update `tools/upstream/baseline.env` and verify the resulting candidate. If the run reports a moved tag or incompatible ancestry, investigate upstream history and review any baseline change manually.

Review and merge the pull request only after checking the matching candidate's verification results and any required branch checks. Use a merge commit to preserve upstream ancestry. Stable signing and publishing follow the separate release process. The monitor does not create release tags or use signing credentials.

## SDK and feature migrations

Review the Android Matrix Rust SDK dependency changed by each update. For any fork SDK patch series, keep the exact SDK base revision and patch order in its source repository. Rebase or port the patches to the new SDK, rebuild the bindings and Android artifact, and verify F-Droid assembly and affected Matrix behavior before updating the dependency. When upstream provides equivalent functionality, test migration of existing preferences and user data before removing the fork implementation or SDK patch.
