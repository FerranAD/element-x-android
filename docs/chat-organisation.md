# Chat organisation

In Settings, **Chat organisation** controls the chat list for the current Matrix account. Favourites appear at the top by default. You can also show the low-priority section, choose its initial expansion state, or show the number of unread conversations when it is collapsed. Changing the collapse default applies it immediately. Toggling the section in the chat list saves the new expansion state for that account. Use **Jump to low-priority conversations** near the top of the main list to reach the section directly.

Favourite and low-priority membership use the Matrix `m.favourite` and `m.lowpriority` room tags. When a room has both tags, it is displayed as a favourite. Both tags remain on the server until an explicit tag action changes them. Low-priority grouping applies to the unfiltered chat list. Filters, Spaces and search can still surface low-priority conversations. The low-priority tag carries no notification setting.

Resetting chat organisation restores the local defaults for the account and keeps Matrix tags, notification settings and other account preferences intact.

When adding a favourite, the fork writes a standard tag order derived from the device clock, with smaller values for earlier pins. Pins with identical values are ordered by room ID. Order values created by other clients are interpreted as their Matrix sort positions.

Builds with the upstream Android binding sort pins by Matrix room ID to keep them stable as conversations receive new messages. Builds with the [patched SDK](../patches/matrix-rust-sdk/README.md) read the synced tag order. Favourites with explicit values appear first in ascending order, followed by favourites without an explicit value.

## SDK support for pin order

The pinned Android binding, `org.matrix.rustcomponents:sdk-android:26.12.02`, can write a standard order value through `Room.setIsFavourite`. It can also observe room tag changes. That observer supplies updates after registration, so it cannot by itself restore the order for rooms whose tags are already cached when the app opens. The binding's `RoomInfo` contains the favourite flag but has no corresponding order field. [Room tag write API](https://github.com/matrix-org/matrix-rust-sdk/blob/main/bindings/matrix-sdk-ffi/src/room/mod.rs) · [Room account data observer](https://github.com/matrix-org/matrix-rust-sdk/blob/main/bindings/matrix-sdk-ffi/src/client.rs)

The SDK patch exposes cached favourite order through the room summary and uses the SDK's existing tag sync. It requires no additional homeserver request per favourite. [Matrix room tags](https://spec.matrix.org/latest/client-server-api/#room-tagging)

## Local homeserver smoke test

On Linux with `synapse_homeserver` on PATH, run `python3 tools/matrix/smoke-room-tags.py`. The test starts Synapse on loopback port 18008 with a temporary database and signing key on tmpfs. Use `--port` to select another loopback port if 18008 is occupied. It creates a disposable account, signs in as a second device, verifies both favourite order values and the low-priority tag through sync, compares push rules, and removes low priority.

To check Android, install a patched debug APK on a disposable emulator and run the same command with `--android emulator-5554` (use the serial from `adb devices`). Select the URL printed by the fixture as the account provider and enter `room-tags-smoke` as the username. Focus the password field and enter `password` in the fixture terminal to type the generated test password into Android.

Complete sign-in and open Chats. First pin should precede Second pin, with both above Normal conversation. Quiet conversation should appear only when the low-priority section is expanded. Collapse that section and enter `message` to send a message to Quiet conversation from another Matrix account. It should stay inside the collapsed section and contribute to the unread indicator. Run `swap` to update the orders from another Matrix session. Second pin should move above First pin while both stay pinned. Enter `exit` to stop the server. Push delivery requires a separate distributor and gateway test.

On an API 36 x86_64 emulator, the patched F-Droid release build passed this fixture. The app applied the remote favourite order update while Chats was open. An incoming message kept Quiet conversation in the collapsed section and displayed one unread conversation. Expanding the section showed the room and its unread indicator. The expanded state and updated pin order survived an app restart.
