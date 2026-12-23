# Fork validation

Element X Android v26.11.1 at `3a61e4fdcd2d0ec316d33bcaad753837152119e9` is the recorded stable reference. The integrated Android identity and chat organisation changes reached `develop` at `55647a51ec`. [Baseline and toolchain](android-baseline.md)

## Remaining device checks

Use a physical ARM64 device for the published APK and Obtainium checks. The local VM lacks KVM, and its API 36 software emulators reported startup timeouts in both the app and Android system processes. Use a disposable Matrix account and a second client to check delivery.

1. Install stable `26.12.0` through Obtainium using the README settings. Confirm Android reports `com.github.ferranad.elementx` and version code `202612000`. The downloaded ARM64 APK already passed checksum, certificate, and alignment checks. [Release procedure](fork-release.md)
2. Verify the signed-in room list renders. In an unencrypted test room, send the animated sticker fixture from the Stickers tab. Watch it change frames in the timeline and verify the standard event from the second client. The Synapse fixture already verified the event and original media bytes. [Sticker fixture](sticker-interoperability.md#local-smoke-test)
3. Use **Choose GIF from device** to send an animated GIF into an encrypted test room. Confirm the second client can decrypt and play it. Check that the event is encrypted and that the downloaded attachment requires its decryption key. The Android preprocessor and SDK upload tests already cover byte preservation and encrypted upload separately. [GIF support](gif-support.md)
4. Once a second eligible stable release is available, update through Obtainium and confirm the test session stays signed in, existing encrypted messages remain readable, and local sticker packs, GIF preferences and room organisation survive the update.

## Test evidence

The [hosted Android smoke test](https://github.com/FerranAD/element-x-android/actions/runs/49882063698) built and installed the F-Droid debug APK on a KVM-accelerated API 36 x86_64 emulator. Android reported a successful launch in 6.160 seconds, and the accessibility tree contained nodes owned by the fork. The run started from a clean install and covered startup through the signed-out screen.

On commit `c819d61873`, hosted run [51235555209](https://github.com/FerranAD/element-x-android/actions/runs/51235555209) passed. The API 36 emulator signed in to the disposable Synapse account and displayed all three seeded rooms after dismissing the first-run recovery prompt. The two-device fixture also confirmed favourite-order and low-priority tag synchronisation, unchanged push rules, and low-priority removal. This closes the hosted seeded-room smoke check; published-APK installation, sticker playback, encrypted GIF delivery, and Obtainium installation/upgrade remain device checks.

The README import link decodes to the same settings as `docs/obtainium.json`. A host-side check applied those filters to the live GitHub release metadata and selected version `26.12.0` and its ARM64 APK. A synthetic `26.12.1` fixture also selected the ARM64 asset, with drafts, prereleases, and unrelated titles excluded. Obtainium installation and update behaviour still require the Android app checks above.

| Area | Verified result |
| --- | --- |
| Android build | F-Droid debug lint passed locally. The patched, debug-signed F-Droid release APK passed R8, release lint, APK signature verification and byte-for-byte comparison of its four SDK native libraries with the verified AAR. |
| Patched SDK unit tests | 531 tests passed with no skips or failures across Home (175), Preferences (280), and UnifiedPush (76). |
| Composer and stickers | On `e1a4a63458`, 691 messages unit tests passed and one was skipped. The new tests cover loading shared packs, queuing a selected sticker, and blocking the shared sticker path in encrypted rooms. On API 36, the development APK discovered a shared pack from local Synapse, sent the selected sticker from the composer, and rendered its PNG in the timeline. A second Matrix device verified the standard sticker event and its media metadata. |
| App identity and account entry | On API 36, the fork installed alongside official Element X and resolved its own launcher, OAuth callback and text share intent. Disposable Synapse password sign-in and the Matrix Authentication Service browser round trip passed. |
| Chat organisation | On API 36, the patched APK applied a remote pin reorder, kept a new message in collapsed Low priority, and preserved section expansion through restart. The two-device Synapse fixture also checked standard tag synchronisation and unchanged push rules. |
| Push notifications | The F-Droid debug app registered a pusher and displayed a background notification for a low-priority room on API 36. The fixture used local Synapse and ntfy. The emulator needed a battery optimisation exemption and a foreground restart of ntfy. |

[Identity check details](android-identity.md) · [Room tag fixture](chat-organisation.md) · [SDK provenance and verification](../patches/matrix-rust-sdk/README.md)

The local F-Droid build containing the sticker composer at `e1a4a63458` passed R8, vital release lint, and APK packaging. The universal development APK uses the repository debug certificate. It is non-debuggable and reports application ID `com.github.ferranad.elementx`, version `26.12.0`, and version code `202612000`. All four Matrix SDK binaries match the patched AAR byte for byte, and 16 KiB ZIP alignment passed. Its SHA-256 checksum is `198e56b1f5ab35443428c674194ce4497a40511533f19422066969ec64e90586`.

The F-Droid debug build at `4f39491ac1` includes local sticker favourites and recents. A fresh single-use Gradle process completed the build with JDK 21, a 4 GiB heap, one worker, and the patched SDK. The universal APK reports `com.github.ferranad.elementx.debug`, version `26.12.0` (`202612000`), and all four supported ABIs. The debug signature and 16 KiB ZIP alignment verified. The APK SHA-256 is `fbad1e9f5a4abd8bd3dcf148d7eaa44e7a9a5c24486a899d075dc651e21563aa`.

The rebuilt x86_64 Matrix SDK AAR passed checks for the Kotlin subscription method, its native UniFFI checksum symbol, and the favourite-order accessor. Its SHA-256 checksum is `02dfe5871e6f27c47f7a76f6b3186d9fe36e2075f21c186c7763c34bf7fa607e`. This single-ABI artifact is for local Android validation.

The x86_64 F-Droid debug APK built against that AAR at `0fa748c0dd`. It reports application ID `com.github.ferranad.elementx.debug`, version `26.12.0`, and version code `202612004`. The debug signature and 16 KiB ZIP alignment passed verification. The bundled x86_64 Matrix SDK library matches the AAR byte for byte. The APK SHA-256 checksum is `81a811ac3e8e199820e3cf753eabe749d42a28a13a37b94815b7b55497c78c5b`.

All 56 composer presenter tests passed against an app build configured with the rebuilt x86_64 AAR. The subscription test uses a fake room. During the API 36 software-emulator check, System UI, Settings, and the fork's earlier debug build reported startup timeouts. Both APK replacement attempts timed out, including the streaming retry. Android still reported the earlier installed APK. Four sticker search tests passed on the JVM, covering pack names, descriptions, shortcodes, and empty results.

The preferences unit suite also passes a disk-backed sticker history test. It closes the first DataStore scope, reopens the same account, verifies its favourites and recents, and checks that a second account on a different homeserver starts with empty lists. This exercises persistence at the storage layer.

A disposable signing test re-signed the earlier F-Droid release build and passed signature, certificate, application ID, version, native-library, and 16 KiB ZIP alignment checks for `26.12.0` (`202612000`). The local release verifier rejected the repository debug certificate. It also rejected the development application ID after the APK was signed with a disposable test key. The release workflow now runs the messages unit suite before signing. [Release workflow](../.github/workflows/fork-release.yml)

All 100 selected composer tests passed after adding tests for private sticker image validation. The tests use API 36 Robolectric with native graphics to check PNG and GIF format detection, the 2048-pixel boundary, and rejection of invalid or oversized input. The system photo picker and encrypted upload still need an on-device check.

On `4fb64c05db`, the full messages debug unit suite passed 704 tests with one skipped timeline prefetch test. This run includes the composer handoff of the validated private sticker image to the attachment preview. The on-device handoff and encrypted upload remain open.

On `eb43953050`, the full messages debug unit suite passed 721 tests with one skip. The PNG and animated GIF Synapse fixtures passed the room-pack lifecycle checks with a second account. The same source built a universal F-Droid debug APK with application ID `com.github.ferranad.elementx.debug`, version `26.12.0` (`202612000`), and all four supported ABIs. The debug signature and 16 KiB ZIP alignment verified. The APK SHA-256 is `35f083a48dc062673fa95aa5f116d54409fcfa395ba8a9d47411d1c6400c187b`.

The API 36 software emulator reached package service startup but did not complete boot. Its system watchdog reported a blocked main thread, and both installation attempts returned `device is still booting`. The two-account fixture started successfully in Android mode. APK installation and the on-device room-pack scenario remain unverified.

GitHub returned HTTP 403 for a build-only dispatch of the fork release workflow. The current integration could read workflow metadata but lacked permission to dispatch it.

The full messages suite passed 731 tests with one existing timeline test skipped. All 15 preferences tests passed. An API 36 Robolectric test opens a saved GIF from Favourites, checks that the original bytes reach the attachment preview event without an original-media request, and verifies that an uncached GIF shows a network error when the catalogue cannot serve it. This test uses a controlled cache reader and catalogue client. A separate disk-backed test checks cache persistence, account isolation, clearing, and consent revocation.

Source commit `9f598b385b` built successfully with `:app:assembleFdroidDebug`, including the GIF cache. The standalone development APK is at `app/build/outputs/apk/fdroid/debug/app-fdroid-universal-debug.apk`. Android build tools verified APK Signature Scheme v2 with the repository debug certificate, the debuggable package `com.github.ferranad.elementx.debug`, version `26.12.0` (`202612000`), and 16 KiB ZIP alignment. The APK contains the Matrix SDK native library for all four ABIs. Its SHA-256 is `292e272314314b8759c907133ce34285598219de2410c3ffb371da3c821ae580`.

The media upload suite passed 29 tests with eight existing skips. An animated GIF regression test runs the real preprocessor and media sender with image compression enabled. It verifies the original bytes, MIME type, dimensions, and size at the Matrix timeline interface using a test double. Android delivery and recipient playback still need a device check.

The host build of the patched Matrix Rust SDK at `058d6ce` passed all 12 room attachment integration tests. Its mock homeserver checks include the encrypted attachment upload MIME type and the animated image flag. These SDK tests and the Android GIF handoff regression cover different stages of sending. Encrypted GIF delivery to a second account still needs an end-to-end check.

The unsigned F-Droid build at `8130143ec5` passed R8 and vital lint using the upstream SDK. Its universal APK SHA-256 is `a19d87b1d8ea41da4661fac2c0f3dd901f6f4937c77dd24f2b2cf66423f46886`. A copy signed with a disposable key passed verification of the package ID, version, certificate, four native ABIs, and 16 KiB alignment. The patched release guard rejected the cached four-ABI AAR because it lacks the sticker subscription binding. The local patched x86_64 AAR passed the same binding checks for its ABI. Preparing a patched universal release requires a four-ABI AAR from the current patch series.

On `b4a025842d`, `:app:testFdroidDebugUnitTest` and `:app:lintFdroidDebug` completed successfully. Both app tests passed, covering intent handling and OAuth redirects. This is local F-Droid debug validation.

The patched SDK completed its Android ARM64 build with the `small-release-stripped` profile. The native output is AArch64 ELF64 with 16 KiB load segment alignment. It exports the image-pack subscription method and UniFFI checksum, and the generated main Kotlin binding matches the existing patched x86_64 binding. The ARM64 library SHA-256 is `fc3261aa315ff8534127d9b9af9f586b111f811ecda4daa1c615043b0001a66a`. The remaining native targets must finish before the universal AAR can be verified.

Broader Android messaging, accessibility, performance and cross-homeserver account checks remain open.

GitHub accepted the [release workflow dispatch](https://github.com/FerranAD/element-x-android/actions/runs/48828523983) at `b4a025842d`. Source and version validation passed. All four hosted native SDK jobs started compiling. A successful APK build, signature verification, and release asset download still need to be recorded.

The updated AAR verifier passed a two-ABI fixture containing the new ARM64 library, the previously built patched x86_64 library, and its compiled Kotlin bindings. All generated ARM64 Kotlin binding files matched the corresponding files used for the x86_64 build. The verifier checked the ELF architecture, both sticker subscription exports, and 16 KiB load segment alignment on both libraries. The universal build still needs to produce and verify the four-ABI package.

The release APK verifier passed with Android Build Tools 36.0.0 after the signer-line parser fix in `4aa0a35eb8`. A local universal release APK signed with a disposable test key passed the pinned fingerprint, package, version, native-library and ZIP alignment checks. The same APK was rejected when checked against a different fingerprint. Production signing and publication still require a hosted run.

The local x86_64 SDK release build passed native verification. Its ELF64 shared library has three load segments aligned to 16 KiB and exposes both UniFFI sticker subscription symbols. Its SHA-256 is `f46d0906971cc63b8056fa7f50e6ab6535e7bcbde5a19b82826cf5ab12507ad4`.

The ARMv7 and x86 native artifacts from [hosted rehearsal 48828523983](https://github.com/FerranAD/element-x-android/actions/runs/48828523983) passed independent ELF checks after download. Both are 32-bit shared libraries for their expected architectures and export the UniFFI sticker subscription method and checksum.

All four native jobs passed in [hosted rehearsal 48828523983](https://github.com/FerranAD/element-x-android/actions/runs/48828523983). The updated verifier passed a local fixture containing all four downloaded libraries and the previously compiled Kotlin classes. The hosted Kotlin sources matched the local generated sources byte for byte. The hosted packaging job was queued when these checks ran.

The offline Gradle release build assembled a universal Matrix SDK AAR from hosted run 48828523983 at Kotlin SDK revision `7efd66f9a3ecbf5b1ac63c41a898fa1db2bd216e`. The updated verifier passed for all four ABIs, and the packaged native libraries matched the downloaded artifacts byte for byte. The locally assembled AAR SHA-256 is `95ae1fd03ff0d358aead33adae1d8c8c23cb41b508a77d29560217290fd4f8d8`.

The ARM64-only F-Droid build completed locally with R8 and vital lint. The standalone unsigned APK reports application ID `com.github.ferranad.elementx`, version `26.12.0`, and version code `202612000`. Android Build Tools verified 16 KiB ZIP alignment. Its sole native ABI is `arm64-v8a`, and the Matrix SDK library matches the verified AAR byte for byte. The unsigned APK SHA-256 is `9f541b0e89f487f4baa9a8e9ee0c815fd3085b66e357a311e32c6ba3899f50aa`.

The local regression run with the patched Matrix SDK passed 175 home, 280 preferences, 734 messages, and 76 UnifiedPush tests. One messages test was skipped and no tests failed. The earlier focused run also passed both F-Droid app unit tests. A disposable-key signature on the ARM64 release APK passed verification with Android Build Tools 36.0.0 and 37.0.0.

At `f10cb0e175`, [hosted Android CI](https://github.com/FerranAD/element-x-android/actions/runs/48835988878) passed. The full local F-Droid release build used the independently verified ARM64 Matrix SDK AAR from [release run 48960251946](https://github.com/FerranAD/element-x-android/actions/runs/48960251946). Release lint reported zero errors and 40 warnings. The five unit test suites had 1,267 passes and one skip, with no failures. Gradle reused current results for four suites and reran the F-Droid app suite.

The resulting unsigned APK has application ID `com.github.ferranad.elementx`, version `26.12.0` (`202612000`), and the sole native ABI `arm64-v8a`. Android Build Tools verified 16 KiB ZIP alignment, and the bundled Matrix SDK native library matches the hosted AAR byte for byte. The unsigned APK SHA-256 is `77657ae2a98ef3b1145b1adf3d155d2806689d7162ed46b4fa63245cfaff9893`. Production signing and download verification are tracked separately in the release run.

Android Build Tools 37.0.0 rejected the unsigned ARM64 APK during signature verification. The release verifier also rejected the x86_64 debug APK because its signer differed from the production fingerprint.

The API 36 software emulator received the current x86_64 debug APK byte for byte. Its SHA-256 is `c78f75e4e5dc0be7edca4561286a2bae26ca7008b5860a787678c74a9ec27ce7`. The package installer rejected the replacement because the installed debug build had version code `202612004` and the test APK had `202612000`. The emulator stopped before the in-place debug downgrade could be verified. Android sticker and GIF playback and encrypted GIF delivery remain open.

[Release run 49587442195](https://github.com/FerranAD/element-x-android/actions/runs/49587442195) published [Element X Enhanced 26.12.0](https://github.com/FerranAD/element-x-android/releases/tag/enhanced-v26.12.0). The downloaded standalone ARM64 APK matched the published SHA-256 checksum `5a52b84ab8b40b5e78be4c25e6069943552db7148fea2fcc8d7c1d3f47ce92cf`. Android Build Tools 37.0.0 verified the signature against the README fingerprint and confirmed package ID `com.github.ferranad.elementx`, version code `202612000`, and 16 KiB ZIP alignment. Installation and a two-version upgrade through Obtainium still need device tests.

The README's Obtainium link decodes to the checked-in import configuration. Against the live GitHub release metadata, the title filter accepts the stable release, version extraction returns `26.12.0`, and the asset filter selects only `element-x-enhanced-arm64.apk`. These host checks validate the configuration against the published release. The Obtainium Android client still needs an installation and upgrade test.

A clean API 36 x86_64 emulator was provisioned with a separate data directory for the Android media tests. This host has no KVM access. The first boot passed package scanning and system app compilation, then Android reported a blocked main thread and a System UI startup timeout. The Android runtime restarted before the debug APK install began. The local Synapse fixture passed room-pack and permission checks independently, and the GIF copied to the emulator's temporary directory matched the repository fixture by SHA-256. App installation and on-device media checks remain open.

After the runtime restart, Android reported boot completion and mounted shared storage. The GIF copied into Downloads matched the source SHA-256. ADB transferred the debug APK, and Android reached the package installer commit step. The non-streaming install timed out after eight minutes, and a subsequent package query returned no installed fork. Android also recorded startup timeouts for system apps after boot completion. The emulator had 8.1 GiB available on its data volume during the streaming retry.

The streaming retry on the Google APIs image ended with `Failure calling service package: Broken pipe`. An API 36 x86_64 AOSP Automated Test Device image was provisioned separately to retry the same APK with fewer background services. The local Synapse fixture remained available after stopping the Google APIs emulator.

The AOSP image completed its first package scan and began compiling system apps. Android's watchdog reported that the main thread had been blocked for 64 seconds and restarted the runtime before the fork's APK install began. A fresh `:libraries:mediaupload:impl:testDebugUnitTest --rerun` completed independently with 29 passes, eight skips and zero failures. Emulator playback and encrypted delivery remain open.

The AOSP emulator recovered shared storage and indexed the checksum-verified fixture as `image/gif`. The streaming install succeeded for `com.github.ferranad.elementx.debug` version `26.12.0` (`202612000`). Android resolved the launcher activity after installation. An explicit launch started the app process, but Android reported a startup timeout and removed the activity before the media tests could begin.

On a later AOSP boot, the installed debug APK survived the reboot. Android reported a startup ANR before recording the first draw at 88.752 seconds. Selecting Wait in the ANR dialog restored access to the welcome screen. Manual sign-in accepted the disposable Synapse endpoint and displayed its username and password form. Authentication and the Android media tests remain open.

A fresh two-device Synapse smoke test verified room-pack publication, updates, removal, permission enforcement and subscription sync. The second test client received the sticker event and downloaded the original animated media. During the subsequent Android test, the software emulator process exited with status 139 and disappeared from ADB. Android sticker playback, GIF playback and encrypted GIF delivery remain unverified.

A fresh download of the published 26.12.0 ARM64 APK matched `SHA256SUMS`. Android Build Tools verified the v2 and v3 signatures, the published SHA-256 certificate fingerprint, 16 KiB alignment, and package `com.github.ferranad.elementx` with version code `202612000`. The public stable channel currently has one eligible release for the Obtainium upgrade test.

A subsequent API 36 software-emulator boot with SwiftShader reached `sys.boot_completed=1`. The installed debug APK survived the restart, the disposable Synapse endpoint responded, and ADB reverse forwarding was restored. An explicit launch started the app process. Android then recorded timeouts in the system and phone processes, and the captured display was black. Interactive sign-in and media validation remain open.

After clearing the startup timeout dialogs, the debug app accepted the disposable homeserver and submitted a password sign-in. A read-only Synapse query confirmed an Android device record for the fixture account. The display capture was black and UI automation returned no accessibility root after sign-in. Relaunching while preserving app data produced another app startup timeout and returned focus to the launcher. Android room-list rendering and media playback remain unverified.

Running `cmd package compile -m speed com.github.ferranad.elementx.debug` succeeded on the disposable emulator. The next cold launch reported 14.4 seconds in `am start -W`. The app held window focus with the display awake and its surface present, but the screenshot remained black and UI automation returned no accessibility root. This launch measurement describes the software emulator after explicit compilation.

The separate API 36 Google APIs emulator also reported startup timeouts in Android system apps, including System UI, Settings and the keyboard. It completed boot and resolved the debug app's launcher. The event log confirmed that Android created the activity and bound the app process, with no first-draw event at the time of inspection. The APK reinstall was still pending.

On commit `5efe234058`, hosted run [51208627042](https://github.com/FerranAD/element-x-android/actions/runs/51208627042) passed the GIF catalogue, formatting, lint, and unit-test workflow. The paired API 36 device run [51208623786](https://github.com/FerranAD/element-x-android/actions/runs/51208623786) built and installed the debug APK and started the launcher. Its Android fixture check did not observe the three seeded Synapse rooms within 60 seconds; the two-device Matrix tag and push-rule smoke passed. The run did not establish whether the remaining failure was sign-in or room-list rendering. A follow-up adds structural UI diagnostics that omit labels and field values, then reruns the device check.

Hosted API 36 device run [51211924876](https://github.com/FerranAD/element-x-android/actions/runs/51211924876) built and installed commit `248e5053c0`. The two-device Synapse tag and push-rule smoke passed, but the Android fixture check timed out again. Its privacy-safe UI snapshot showed the username and password fields still visible, with `login-continue` focused. The app therefore had not reached the room list; authentication submission or rejection remains unresolved. The log also contained transient empty UIAutomator dumps during startup, as in the earlier run. The structural snapshot did not expose a credential value.

Device run [51214188703](https://github.com/FerranAD/element-x-android/actions/runs/51214188703) tested commit `1b4100ce4d`, which taps the login Continue button after entering the password instead of sending Enter. The Synapse tag and push-rule smoke passed. The Android check failed earlier, while waiting for the password field after username entry; the structural snapshot showed only the username field. The login transition remains unresolved, and the later explicit Continue action was not reached in this run.
