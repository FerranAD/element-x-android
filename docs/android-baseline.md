# Android baseline

<!--- TOC -->

* [Build and test](#build-and-test)
* [Verification results](#verification-results)
* [Reusable upstream functionality](#reusable-upstream-functionality)
* [Flavors and distribution](#flavors-and-distribution)

<!--- END -->

The stable reference is [Element X Android v26.11.1](https://github.com/element-hq/element-x-android/releases/tag/v26.11.1) at commit `3a61e4fdcd2d0ec316d33bcaad753837152119e9`. Build this revision in a detached worktree to separate upstream results from changes on the fork's default branch. The fork's initial `develop` tip contained the stable commit and 335 additional commits. See [upstream maintenance](upstream-maintenance.md) for how the fork tracks releases.

## Build and test

Use JDK 21, the checked-in Gradle 9.9.1 wrapper, Android SDK 37, and Android Build Tools 36.0.0 and 37.0.0. SDK 37 is the compile target. The Android Gradle plugin also requested Build Tools 36.0.0 when building the debug variant. Install both before building against a read-only Nix SDK.

From the fork checkout with the baseline tag fetched:

```bash
git worktree add --detach /workspace/.local-worktrees/upstream-v26.11.1 v26.11.1
cd /workspace/.local-worktrees/upstream-v26.11.1
git rev-parse HEAD
./gradlew --version
./gradlew :app:assembleFdroidDebug :app:testFdroidDebugUnitTest
```

On NixOS, `androidenv.composeAndroidPackages` provides platform 37 and the two Build Tools versions. Set `ANDROID_HOME` to the composition's `libexec/android-sdk` directory and `JAVA_HOME` to JDK 21. Pass `-Pandroid.aapt2FromMavenOverride="$ANDROID_HOME/build-tools/37.0.0/aapt2"` to use the Nix SDK executable. In the 4 GiB project VM, the debug assembly succeeded with 4 GiB of swap and `--max-workers=1 '-Dorg.gradle.jvmargs=-Xmx4g -XX:ActiveProcessorCount=2' -Pkotlin.compiler.execution.strategy=in-process`. The earlier 2 GiB heap filled during dexing.

Install Git LFS before running suites with media or screenshot fixtures. If the worktree was created without downloading LFS assets, fetch the media preprocessing fixtures from the official `upstream` remote before running that suite:

```bash
git lfs pull --include='libraries/mediaupload/impl/src/test/assets/**' --exclude='' upstream
./gradlew --continue \
  :libraries:mediaupload:impl:testDebugUnitTest --tests '*AndroidMediaPreProcessorTest' \
  :libraries:matrix:impl:testDebugUnitTest --tests '*RoomInfoMapperTest'
```

## Verification results

`assembleFdroidDebug` produced `app/build/outputs/apk/fdroid/debug/app-fdroid-universal-debug.apk`. `apksigner verify` passed and `aapt2 dump badging` reported package `io.element.android.x.debug`, version `26.11.1`, version code `202611010`, and native code for `arm64-v8a`, `armeabi-v7a`, `x86`, and `x86_64`. This is the upstream development APK signed with the checked-in debug key.

`testFdroidDebugUnitTest` passed both app tests, covering the default intent provider and the OAuth redirect URL provider. The local SDK composition omitted the NDK, and the build reported packaging native libraries without stripping debug symbols. The resulting development APK was 386 MiB. No device or emulator checks were run for this baseline.

`AndroidMediaPreProcessorTest` passed all 13 enabled tests, including recognition and preservation of the animated GIF shared with a wildcard MIME type. Nine upstream cases were marked ignored. The initial run reported eight failures because the checkout contained LFS pointers in place of media fixtures. Fetching the upstream LFS objects resolved those failures.

`RoomInfoMapperTest` passed all four cases, including mapping the SDK low-priority flag to the Android room model.

## Reusable upstream functionality

- The message composer already opens a native emoji picker. The existing attachment pipeline preserves GIF and WebP files during image preprocessing and has GIF-aware thumbnail generation. The Matrix media image loader installs animated decoders. Native GIF search still needs its own provider and consent flow.
- The Rust timeline mapper and Compose timeline already handle received sticker content. Room image pack state types are mapped by the SDK wrapper, and the published bindings include the image-pack room account data type. The composer does not expose a native sticker picker or a sticker sending action, and the inspected `Room` and `Timeline` bindings have no dedicated sticker send method. Verify SDK and Matrix encryption behavior before choosing a send path.
- The home room list uses the SDK's reactive room-list service and has a Favourites filter and favourite mutation. The Android room model maps the SDK's low-priority flag. Inspection of the published AAR confirmed `Room.setIsLowPriority(Boolean, Double?)`, `Room.setIsFavourite(Boolean, Double?)`, and the SDK `LowPriority` room-list filter. These are available to the fork's Kotlin wrapper. Keep search and Space behavior on the existing data sources.
- The version catalog consumes `org.matrix.rustcomponents:sdk-android:26.11.17`. The app uses Compose with Appyx navigation, Molecule presenters, Metro injection, and API and implementation module boundaries. Follow [upstream contribution guidance](../CONTRIBUTING.md) and [developer onboarding](./_developer_onboarding.md) for changes to those layers.

## Flavors and distribution

The app module defines Google Play and F-Droid flavors. Upstream CI assembles both debug flavors. The F-Droid flavor is the starting point for the independent APK because the Firebase push provider and native call PostHog dependency are scoped to Google Play. UnifiedPush has separate integration. Audit OIDC registration and redirects, push delivery, and optional [map](maps.md) and [crash reporting](analytics.md) configuration before shipping under the fork's application ID. The baseline uses the checked-in debug keystore even for Gradle's `release` build type. Production distribution requires dedicated fork signing.

Upstream provides AGPL and commercial licensing options. Preserve its [license](../LICENSE), copyright headers and [attribution](../AUTHORS.md). Refer to the [upstream licensing description](https://github.com/element-hq/element-x-android/blob/v26.11.1/README.md#copyright-and-license) and provide corresponding source when distributing under the AGPL.
