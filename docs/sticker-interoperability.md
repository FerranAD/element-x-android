# Sticker interoperability

## Matrix events and SDK support

Matrix defines `m.sticker` for timeline events and `m.room.image_pack` for room packs. Global subscriptions are references to room packs in `m.image_pack.rooms` account data. Matrix recommends showing globally enabled packs first, then packs from the current room and its canonical Space hierarchy. Use the image description or shortcode for the sticker body and preserve image metadata. [Matrix stickers](https://spec.matrix.org/latest/client-server-api/#stickers) · [Matrix image packs](https://spec.matrix.org/latest/client-server-api/#image-packs) · [MSC2545](https://github.com/matrix-org/matrix-spec-proposals/pull/2545)

The current Android binding already exposes `Room.availableImagePacks(spaceService)`, `Room.roomImagePacks()`, and `Timeline.sendSticker(body, url, info)`. The SDK sends stickers through the timeline send queue and takes an existing Matrix media URI. Android already maps received sticker events into its sticker timeline view. These are the entry points for native browsing and sending. [Pinned Rust SDK revision](https://github.com/matrix-org/matrix-rust-sdk/tree/058d6ce64b4cfa815fc7e4074392243108f5e5a3)

## Confidentiality

Image pack state and its media are visible to homeservers, including packs defined in encrypted rooms. The global subscription account data also exposes which packs a user enabled to their homeserver. An encrypted sticker timeline event can still refer to unencrypted pack media. The SDK's sticker method accepts an existing media URI and provides no attachment encryption step. [Image pack security considerations](https://spec.matrix.org/latest/client-server-api/#encrypted-image-packs)

Keep personal sticker imports local by default. Publishing a room pack requires explicit user action, room permission to send its state event, and a disclosure that the pack and media are visible to homeservers. For a private local sticker in an encrypted conversation, use the encrypted Matrix image upload path until interoperable encrypted sticker attachments can be verified. Label that send action as an image. Keep the original file bytes when supported to preserve animation and transparency.

The composer’s Stickers tab currently browses and sends existing packs in unencrypted conversations. It uses the SDK send queue and reuses the Matrix media URI. Pack management and private image sending are still pending. The pinned Kotlin binding exposes usage flags for whole packs only. Per-image usage filtering for packs that mix emoticons and stickers needs SDK support.
