# Sticker interoperability

## Matrix events and SDK support

Matrix defines `m.sticker` for timeline events and `m.room.image_pack` for room packs. Global subscriptions are references to room packs in `m.image_pack.rooms` account data. Matrix recommends showing globally enabled packs first, then packs from the current room and its canonical Space hierarchy. Use the image description or shortcode for the sticker body and preserve image metadata. [Matrix stickers](https://spec.matrix.org/latest/client-server-api/#stickers) · [Matrix image packs](https://spec.matrix.org/latest/client-server-api/#image-packs) · [MSC2545](https://github.com/matrix-org/matrix-spec-proposals/pull/2545)

The current Android binding already exposes `Room.availableImagePacks(spaceService)`, `Room.roomImagePacks()`, and `Timeline.sendSticker(body, url, info)`. The SDK sends stickers through the timeline send queue and takes an existing Matrix media URI. Android already maps received sticker events into its sticker timeline view. These are the entry points for native browsing and sending. [Pinned Rust SDK revision](https://github.com/matrix-org/matrix-rust-sdk/tree/058d6ce64b4cfa815fc7e4074392243108f5e5a3)

## Confidentiality

Image pack state and its media are visible to homeservers, including packs defined in encrypted rooms. The global subscription account data also exposes which packs a user enabled to their homeserver. An encrypted sticker timeline event can still refer to unencrypted pack media. The SDK's sticker method accepts an existing media URI and provides no attachment encryption step. [Image pack security considerations](https://spec.matrix.org/latest/client-server-api/#encrypted-image-packs)

Keep personal sticker imports local by default. Publishing a room pack requires explicit user action, room permission to send its state event, and a disclosure that the pack and media are visible to homeservers. For a private local sticker in an encrypted conversation, use the encrypted Matrix image upload path until interoperable encrypted sticker attachments can be verified. Label that send action as an image. Keep the original file bytes when supported to preserve animation and transparency.

The composer’s Stickers tab currently browses and sends existing packs in unencrypted conversations. It uses the SDK send queue and reuses the Matrix media URI. In encrypted rooms, **Choose image to send encrypted** opens the Android photo picker. The app checks the selected image header before opening the attachment preview. It accepts PNG, JPEG, WebP and GIF images up to 8 MiB, with each dimension at most 2048 pixels. Confirming sends the selected local image through the Matrix image upload path. The pinned Kotlin binding exposes usage flags for whole packs only. Per-image usage filtering for packs that mix emoticons and stickers needs SDK support.

Open **Personal sticker packs** to create, rename, or delete a pack on this device. Pack names belong to the active Matrix account and stay on this device. Touch and hold a shared sticker and choose **Add to personal pack** to save its Matrix media reference. In unencrypted rooms, the Stickers tab shows saved Matrix stickers in a labelled section for each personal pack. Search matches pack names, descriptions and shortcodes. Select a sticker to preview it before sending. The pack editor also lets you remove saved stickers. To save a received sticker, touch and hold it in an unencrypted conversation and choose **Add to personal pack**. Use the edit icon to change a saved sticker’s description or add an optional emoji. Sticker search also matches associated emoji. Emoji associations stay with the local pack and are omitted from Matrix pack exports. The pack keeps the same Matrix media reference. Use the up and down controls to change the order within a pack. The order is saved on this device. Use **Import Matrix pack** to open a JSON document containing Matrix image-pack content or a room image-pack state event. **Export Matrix pack** saves image-pack content as JSON. These files contain media references and descriptions. The receiving account needs access to the original Matrix media.

In a personal pack, choose **Add image from this device** to validate and preview a local PNG, JPEG, WebP or GIF before saving it. The original bytes stay on the device, with an image limit of 8 MiB and a total limit of 64 MiB per account. In either kind of room, select the saved image and choose **Preview as image attachment** to review it in the standard attachment composer. Encrypted rooms use the existing encrypted image upload. Matrix pack exports include only entries with Matrix media references. Local image files and emoji associations stay on the device.

The picker remembers up to 24 recently sent shared stickers per account on the device. It stores media references and resolves them against the packs available in the current room. Use **Clear** in the **Recent stickers** section to clear that account’s local history.

Tap a sticker to send it immediately. Touch and hold it for a larger preview with controls to send it or change its favourite status. The account stores up to 100 favourites on the device, with the newest first. Favourites appear where their source pack is available.

Use **Search stickers** to filter by pack name, sticker description or shortcode. Search applies to the selected pack or to all available packs when **All packs** is selected.

The sticker picker shows which packs the current Matrix account subscribes to. Builds with the patched SDK let you subscribe or unsubscribe below each pack name. Subscriptions sync across devices through Matrix account data and make a shared pack available in other rooms where the sticker picker supports shared packs. Unsubscribing removes that account-wide availability. Packs may still appear in the source room or its Spaces.

## Local smoke test

Run `python3 tools/matrix/smoke-room-tags.py --stickers` with `synapse_homeserver` on PATH. The fixture creates a disposable unencrypted room, uploads a PNG, publishes a room pack, and verifies that a second Matrix device reads the pack, downloads the original bytes, receives an `m.sticker` event, and reads subscription changes written by the first device.

Use `--animated-sticker` to run the same checks with the repository’s animated GIF fixture. Fetch the fixture with Git LFS first. The server check verifies byte preservation and event metadata. To verify playback, run the Android path and watch the sticker cycle through its frames.

For the Android path, install a current fork APK on a disposable emulator and add `--android emulator-5554`. Sign in to the printed homeserver as `room-tags-smoke`, using the fixture's `password` command with the Android password field focused. Open **Sticker smoke room**, choose **Smoke sticker** in the **Stickers** tab, then enter `sticker` in the fixture terminal to verify the event and media metadata on the second device. Check the timeline image on Android separately.

To verify the Android subscription write, tap **Subscribe to pack** in **Sticker smoke room**, then enter `subscription` in the fixture terminal. The second Matrix device should report that Smoke pack is subscribed. Tap **Unsubscribe from pack** and repeat the command to verify removal.


To share a personal pack in an unencrypted room, open the pack editor and choose **Publish pack to this room**. The app checks whether you can send image-pack state. Confirming publishes the name, descriptions and Matrix references as [room image-pack state](https://spec.matrix.org/latest/client-server-api/#mroomimage_pack), which room members and homeservers can read. Publishing the same personal pack again in the same room replaces its earlier state. Device-only images are excluded. This flow manages packs published from your personal packs. Editing another client’s pack directly still requires a separate editor.
