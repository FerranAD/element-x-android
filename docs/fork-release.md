# Fork releases

The [fork release workflow](../.github/workflows/fork-release.yml) builds and tests the ARM64 F-Droid APK with the patched Matrix SDK. The build job uploads an unsigned APK. Signing and publication use the `fork-release` GitHub Actions environment. Configure it with required reviewers and restrict deployment to `develop` and `enhanced-v*` tags. Restrict creation and updates of these tags to release maintainers. Keep the signing secrets scoped to that environment.

Repository administration access is needed for initial setup. In **Settings → Actions → General**, enable GitHub Actions under the applicable organisation policy. In **Settings → Environments**, create `fork-release` and configure its deployment restrictions before adding signing secrets. First run the build-only dispatch to check that Actions is enabled and runners are available. An HTTP 422 saying Actions is disabled indicates a repository or organisation setting. An HTTP 403 creating the environment or updating Actions settings indicates the integration lacks administrative access.

Generate the dedicated key on a trusted machine. The following command prompts for the keystore password. Keep encrypted backups of the keystore and retain the password separately. Losing the signing key can prevent installed copies from receiving updates.

```sh
keytool -genkeypair -storetype PKCS12 -keystore element-x-enhanced.p12 \
  -alias element-x-enhanced -keyalg RSA -keysize 3072 -validity 10000
keytool -list -v -keystore element-x-enhanced.p12 -alias element-x-enhanced
```

Set `RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_PASSWORD`, and `RELEASE_KEY_ALIAS` as environment secrets. With PKCS12, use the same password for the store and key. Set the public environment variable `RELEASE_CERT_SHA256` to the certificate fingerprint shown by `keytool`, with colons removed. Keep the keystore and credentials out of Git and build logs.

Stable release tags use `enhanced-vYY.MM.patch` and must match the Android version in `plugins/src/main/kotlin/Versions.kt`. Increment the Android patch version for a fork-only release. The upstream baseline is recorded independently in `tools/upstream/baseline.env`. Keep release versions above the highest published fork version even when integrating a lower upstream version. Nightly builds use their existing separate application ID and channel.

To release reviewed source on `develop`, dispatch **Publish Element X Enhanced** from that branch with the matching tag and **Sign and publish** selected, or push the matching tag on the reviewed commit. The workflow verifies the signed APK and publishes it as `element-x-enhanced-arm64.apk` alongside its checksum, signing fingerprint and upstream baseline.

Leave **Sign and publish** unchecked to run the hosted build and tests without entering the signing environment or creating a release.

Changes to the release pipeline, patched SDK, or Android version on `develop` also run the build and tests without signing or publishing.

## Build scope

Releases contain one ARM64 F-Droid APK. Debug builds also include x86_64 for emulator development. The stable application ID and Android version code sequence are unchanged.

The routine workflows are Android CI, release publishing, and upstream synchronization. Android CI runs formatting, F-Droid lint, and focused unit tests. Releases run only on a matching tag or manual dispatch. The release workflow reuses the verified ARM64 SDK AAR through an exact cache key that covers the SDK pins, build configuration, and patches. Upstream synchronization checks candidate branches before review. Google Play, Enterprise, and nightly publishing workflows were removed from the fork.
