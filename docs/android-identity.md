# Android identity

Element X Enhanced is an unofficial fork of Element X Android. Its Android package is `com.github.ferranad.elementx`. Development and nightly builds use the `.debug` and `.nightly` suffixes. The Kotlin namespace stays `io.element.android.x`. Android uses the application ID to separate app data and provider authorities. Keep the application ID and signing certificate stable for in-place updates.

## Authentication and links

The OAuth client identifies itself with the public GitHub repository URL. The callback scheme follows the reverse-DNS prefix of that URL's host, as required for native Matrix OAuth clients. The release redirect is `com.github.ferranad.elementx:/`. Debug and nightly append their build suffix to the scheme. Both manifest registration and the SDK redirect provider read the same resource. [Matrix OAuth client registration](https://spec.matrix.org/latest/client-server-api/#client-registration)

Homeservers with dynamic registration can register the fork's own metadata. Homeservers requiring static registration need a client registration for the relevant fork callback. The upstream static Third Room client ID belongs to Element X. The fork uses its own callback and client metadata. Password-based Matrix login uses the existing homeserver flow wherever the server supports it.

The official Element HTTPS App Links alias is disabled. General `matrix:` links and Matrix.to's existing `element:` fallback can use the Android app chooser. A verified HTTPS App Link for the fork would require an owned domain and a Digital Asset Links association for the production package and signing certificate.

## Notifications, calls, and sharing

Firebase push is disabled because it requires a Firebase project and gateway configured for this application ID. UnifiedPush remains available through the user's distributor and its Matrix-compatible gateway. Notification channels are scoped by Android to each application. The embedded Element Call widget keeps its local asset origin, and call connectivity depends on the homeserver's MatrixRTC infrastructure.

App startup and file sharing authorities derive from the application ID. Android Direct Share still points to the same activity class, and backed-up application data remains disabled in the manifest. Default crash report uploads to Element are disabled. Log sharing remains available through Android's share flow.

See the [baseline build guide](android-baseline.md) for SDK setup. The F-Droid build is the intended independent distribution variant. Production signing and update verification are tracked separately.

## Verification

`processFdroidDebugMainManifest` and `processGplayReleaseMainManifest` produced manifests with the expected package for each variant, distinct file and startup provider authorities, the fork launcher icon, and backup disabled. Both kept the Matrix, OAuth and sharing intent filters and excluded Firebase components. The Element HTTPS alias was disabled in both variants.

`testFdroidDebugUnitTest` passed the intent provider and OAuth redirect provider tests. `assembleFdroidDebug` produced `app/build/outputs/apk/fdroid/debug/app-fdroid-universal-debug.apk`. `apksigner verify` passed for the development APK, and AAPT2 reported version `26.12.0` and all four supported ABIs. The local SDK lacks an NDK for stripping native debug symbols.

On an API 36 emulator, the fork installed alongside the signed official Element X `v26.11.1` package. Android resolved the fork and official OAuth callback schemes to their respective packages, resolved a text share intent to the fork, and launched the fork from its resolved launcher component.

The F-Droid debug build signed in with a disposable password account on a local Synapse homeserver. The Chats screen displayed the three rooms seeded on that homeserver. The emulator had no UnifiedPush distributor. End-to-end notification delivery remains unverified.

Eleven targeted service tests passed. They covered OAuth configuration, UnifiedPush registration and gateway URL resolution, and crash-report URL selection. These tests use local fixtures and do not require a homeserver, push distributor, or reporting endpoint.

The hosted Google Play release APK and bundle built successfully. The packaged manifest snapshot reflects the new package, launcher label and icon, and removal of the Firebase receiver permission. [Hosted build](https://github.com/FerranAD/element-x-android/actions/runs/47898527485/job/146907510803)

The identity pull request also passed the hosted debug, nightly, and release build jobs, along with unit and screenshot tests. [APK builds](https://github.com/FerranAD/element-x-android/actions/runs/47908114121) · [Test run](https://github.com/FerranAD/element-x-android/actions/runs/47908113855)

The Android lint job lost communication with its hosted runner. Its check annotation reports a runner failure without a lint result. [Android lint job](https://github.com/FerranAD/element-x-android/actions/runs/47908113824/job/146937973595)

The local F-Droid release build generated a manifest and resources with the expected application ID and OAuth scheme, a non-debuggable application, backups disabled, and no Firebase broadcast receiver.

A local Synapse instance delegated authentication to Matrix Authentication Service 1.29.0. Both discovery endpoints returned the expected issuer and authorization endpoint. On the API 36 emulator, the fork opened the MAS sign-in page in Chrome, authenticated a disposable account, and returned through the fork's OAuth callback to Chats. [MAS homeserver configuration](https://element-hq.github.io/matrix-authentication-service/setup/homeserver.html)

Run `tools/mas/smoke-delegated-auth.sh` on Linux with PostgreSQL, Synapse, MAS, and Python 3 on PATH. The fixture uses loopback listeners and stores its generated keys and database in a temporary directory on tmpfs. To test browser sign-in with a disposable emulator, pass its ADB serial to the script and enter the homeserver shown by the fixture in the fork's sign-in screen.

A loopback ntfy 2.38.4 instance advertised a UnifiedPush Matrix gateway and accepted a synthetic Matrix notification. The event reached the subscribed ntfy topic. The ntfy 1.25.2 F-Droid distributor APK passed Android signature verification. Android pusher registration and background notification delivery still require a device test with a Matrix account. [ntfy UnifiedPush configuration](https://docs.ntfy.sh/config/#example-unifiedpush)

The ntfy distributor installed on an API 36 emulator, and Android listed its UnifiedPush registration receiver. A disposable Synapse instance with a test pusher also relayed an actual room message to local ntfy using the fork's application ID. The fixture registered the pusher through the Matrix API. The fork's own registration and background delivery on Android remain unverified.

The local network-enabled `./gradlew :app:lintFdroidDebug` run completed successfully.

The F-Droid debug app signed in on API 36, selected ntfy as its UnifiedPush distributor, and registered a pusher against the local Matrix gateway. Synapse recorded the inherited Matrix pusher application ID, `im.vector.app.android`, for this build. The app's notification diagnostic displayed a local test notification and recognised the gateway. Its push loopback timed out. The topic registered by the app held three Matrix event pushes, but sending a room message while the app was backgrounded showed no Android notification.

The follow-up isolated the timeout to ntfy's subscriber service. Android initially denied its background start. On the disposable emulator, exempting ntfy from battery optimisation and reopening it in the foreground started the service. With Element X Enhanced in the background, a new message in the low-priority test room then appeared in the Android notification shade with the expected room name and message. This end-to-end check used the F-Droid debug build and the local Synapse and ntfy instances.
