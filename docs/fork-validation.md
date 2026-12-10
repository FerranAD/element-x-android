# Fork validation

Element X Android v26.11.1 at `3a61e4fdcd2d0ec316d33bcaad753837152119e9` is the recorded stable reference. The integrated Android identity and chat organisation changes reached `develop` at `55647a51ec`. [Baseline and toolchain](android-baseline.md)

| Area | Verified result |
| --- | --- |
| Android build | F-Droid debug lint passed locally. The patched, debug-signed F-Droid release APK passed R8, release lint, APK signature verification and byte-for-byte comparison of its four SDK native libraries with the verified AAR. |
| Patched SDK unit tests | 531 tests passed with no skips or failures across Home (175), Preferences (280), and UnifiedPush (76). |
| App identity and account entry | On API 36, the fork installed alongside official Element X and resolved its own launcher, OAuth callback and text share intent. Disposable Synapse password sign-in and the Matrix Authentication Service browser round trip passed. |
| Chat organisation | On API 36, the patched APK applied a remote pin reorder, kept a new message in collapsed Low priority, and preserved section expansion through restart. The two-device Synapse fixture also checked standard tag synchronisation and unchanged push rules. |
| Push notifications | The F-Droid debug app registered a pusher and displayed a background notification for a low-priority room on API 36. The fixture used local Synapse and ntfy. The emulator needed a battery optimisation exemption and a foreground restart of ntfy. |

[Identity check details](android-identity.md) · [Room tag fixture](chat-organisation.md) · [SDK provenance and verification](../patches/matrix-rust-sdk/README.md)

Production signing, two-version upgrade testing through Obtainium, GIF and sticker acceptance tests, cross-homeserver account isolation, and the broader messaging, accessibility and performance checks remain open.
