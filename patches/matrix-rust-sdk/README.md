# Matrix Rust SDK patches

The Android dependency `org.matrix.rustcomponents:sdk-android:26.12.02` was produced by Kotlin SDK release `sdk-v26.12.02` at commit `7efd66f9a3ecbf5b1ac63c41a898fa1db2bd216e`. That release pins Rust SDK commit `058d6ce64b4cfa815fc7e4074392243108f5e5a3`. [Kotlin SDK release commit](https://github.com/matrix-org/matrix-rust-components-kotlin/commit/7efd66f9a3ecbf5b1ac63c41a898fa1db2bd216e)

Apply `favourite-order.patch`, `cargo-lock.patch`, and `image-pack-subscriptions.patch` from the root of a clean Rust SDK checkout at that revision using `git apply /path/to/favourite-order.patch /path/to/cargo-lock.patch /path/to/image-pack-subscriptions.patch`. The first patch exposes the standard Matrix favourite order through the existing room info binding. The second records the dependency versions Cargo resolved for the verified x86_64 native build. The subscription patch exposes the SDK’s existing account-wide image pack subscription method to Android. It uses standard Matrix account data and the SDK’s serialized read-modify-write path. Rebuild both the native libraries and the generated Kotlin binding.

The [patched SDK workflow](../../.github/workflows/patched-matrix-sdk.yml) builds each native target on a separate runner and packages the verified four-ABI AAR as the `patched-matrix-sdk-android` Actions artifact. It runs on pull requests that touch these patches and on manual dispatch. The workflow uses read-only repository access. Use an artifact from the exact reviewed source revision when building a release.

The [first successful hosted build](https://github.com/FerranAD/element-x-android/actions/runs/47913377800) compiled and packaged all four ABIs. The downloaded AAR passed the favourite-order verifier at the time and had SHA-256 `b5db6ab831e2b22fcdd45d8623d78cb7dfc392199af8b5824735c80d8eb32ebf`.

The local universal F-Droid debug APK passed signature verification. Its four Matrix SDK native libraries matched the verified AAR byte for byte.

The local universal F-Droid release build passed R8 and release lint. Its four Matrix SDK libraries also matched the hosted AAR. The build used the repository's Android debug certificate for local verification. The APK SHA-256 was `c6f3a10d6b757733af7ed83fa6174681574da6184cfb36b1bf2e593778e392af`.

## Build the Android binding locally

Use the Kotlin SDK checkout at the release commit listed above. Its build uses JDK 17, Android platform 34, and Android NDK `29.0.14206865`. Install Rust 1.96.1, `cargo-ndk` 4.1.2 and `protoc`, and set `ANDROID_NDK_HOME` to the NDK directory. From the Kotlin SDK checkout, run the upstream build scripts against the patched Rust checkout.

```sh
rustup target add aarch64-linux-android armv7-linux-androideabi i686-linux-android x86_64-linux-android

rust_sdk=/absolute/path/to/patched-matrix-rust-sdk
for target in aarch64-linux-android armv7-linux-androideabi i686-linux-android x86_64-linux-android; do
    bash scripts/build-rust-for-target.sh -r -p "$rust_sdk" -m sdk -t "$target" || exit 1
done
bash scripts/build-aar.sh -r -m sdk
```

The AAR is written to `sdk/sdk-android/build/outputs/aar/sdk-android-release.aar`. Run `patches/matrix-rust-sdk/verify-aar.sh /path/to/sdk-android-release.aar` from the Element X checkout before using the AAR as a dependency. The verifier checks the generated favourite-order and image-pack subscription bindings and checks that each JNI library matches its advertised Android ABI and exports both the subscription method and its UniFFI checksum. By default it checks all four ABIs. It requires `readelf` from GNU binutils. Pass an ABI such as `x86_64` after the AAR path when verifying an emulator-only build. Build the Kotlin sources and native libraries from the same patched SDK revision because UniFFI checks their compatibility. [Upstream Android SDK release workflow](https://github.com/matrix-org/matrix-rust-components-kotlin/blob/7efd66f9a3ecbf5b1ac63c41a898fa1db2bd216e/.github/workflows/release_sdk_parallel.yml)

For an emulator smoke test, build just the emulator's ABI and copy the resulting AAR to `libraries/rustsdk/matrix-rust-sdk.aar` in the Element X checkout. This activates the existing local SDK override for debug builds. Add `-PusePatchedFavouriteOrder=true` to the Android Gradle command to compile the room-info mapper against the patched binding. Keep this file local. A single-ABI AAR is only suitable for a matching device or emulator. [Element X development setup](../../docs/_developer_onboarding.md#rust-sdk)

On NixOS, provision the Android tools with `androidenv.composeAndroidPackages` using platform `34`, Build Tools `35.0.0`, and NDK `29.0.14206865`. Set `ANDROID_HOME` to the composition's `libexec/android-sdk` directory and `ANDROID_NDK_HOME` to its `ndk/29.0.14206865` directory. This uses tools adapted for the NixOS dynamic loader.

For a release build, use the four-ABI AAR and pass `-PusePatchedFavouriteOrderForRelease=true`. Gradle checks the archive before compiling the release variant. This option also enables the patched binding for debug tests.

For an emulator-only SDK build on a low-memory VM, omit `-r` from `build-rust-for-target.sh` and set `CARGO_PROFILE_RELDEV_OPT_LEVEL=1 CARGO_PROFILE_RELDEV_DEBUG=0 CARGO_BUILD_JOBS=2`. This avoids the full link-time optimisation used by the upstream release profile. Use the normal release profile for distribution archives.

To test a separate development AAR, set `-PlocalMatrixSdkAar=/absolute/path/to/sdk.aar` when running Gradle. Combine this with `-PusePatchedFavouriteOrder=true` to compile the fork binding extensions in debug builds. An emulator-only AAR should be used with the matching ABI APK.
