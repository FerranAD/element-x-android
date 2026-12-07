# Chat organisation

In Settings, **Chat organisation** controls the chat list for the current Matrix account. Favourites appear at the top by default. You can also show the low-priority section, choose its initial expansion state, or show the number of unread conversations when it is collapsed. Changing the collapse default applies it immediately. Toggling the section in the chat list saves the new expansion state for that account. Use **Jump to low-priority conversations** near the top of the main list to reach the section directly.

Favourite and low-priority membership use the Matrix `m.favourite` and `m.lowpriority` room tags. When a room has both tags, it is displayed as a favourite. Both tags remain on the server until an explicit tag action changes them. Low-priority grouping applies to the unfiltered chat list. Filters, Spaces and search can still surface low-priority conversations. The low-priority tag carries no notification setting.

Resetting chat organisation restores the local defaults for the account and keeps Matrix tags, notification settings and other account preferences intact.

When adding a favourite, the fork writes a standard tag order derived from the device clock, with smaller values for earlier pins. Pins with identical values are ordered by room ID. Order values created by other clients are interpreted as their Matrix sort positions.

The current Android room summary exposes favourite membership without the tag's optional `order` value. The pinned section sorts by Matrix room ID to keep the order stable as conversations receive new messages. Pinning order across devices still requires access to the tag's order value.

## SDK support for pin order

The pinned Android binding, `org.matrix.rustcomponents:sdk-android:26.12.02`, can write a standard order value through `Room.setIsFavourite`. It can also observe room tag changes. That observer supplies updates after registration, so it cannot by itself restore the order for rooms whose tags are already cached when the app opens. The binding's `RoomInfo` contains the favourite flag but has no corresponding order field. [Room tag write API](https://github.com/matrix-org/matrix-rust-sdk/blob/main/bindings/matrix-sdk-ffi/src/room/mod.rs) · [Room account data observer](https://github.com/matrix-org/matrix-rust-sdk/blob/main/bindings/matrix-sdk-ffi/src/client.rs)

Expose the cached favourite order and its sync updates through the SDK room summary when the binding supports both. Matrix clients display explicit values in ascending order, followed by favourites without an explicit value. This lets the app reuse the SDK's existing room list and tag sync without an additional homeserver request per favourite. [Matrix room tags](https://spec.matrix.org/latest/client-server-api/#room-tagging)

## Local homeserver smoke test

On Linux with `synapse_homeserver` on PATH, run `python3 tools/matrix/smoke-room-tags.py`. The test starts Synapse on loopback port 18008 with a temporary database and signing key on tmpfs. It creates a disposable account, signs in as a second device, verifies both favourite order values and the low-priority tag through sync, compares push rules, and removes low priority. The Android UI and push delivery require separate tests.
