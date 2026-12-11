/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

@file:OptIn(ExperimentalTestApi::class)

package io.element.android.features.messages.impl.messagecomposer

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runAndroidComposeUiTest
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import io.element.android.libraries.architecture.AsyncAction
import io.element.android.libraries.emoji.api.picker.NoOpEmojiPickerRenderer
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.room.PackSticker
import io.element.android.libraries.matrix.api.room.StickerPack
import io.element.android.libraries.preferences.api.store.PersonalStickerPack
import io.element.android.tests.testutils.robolectric.RobolectricTest
import io.element.android.tests.testutils.setSafeContent
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class ComposerStickerTabTest : RobolectricTest() {
    @Test
    fun `GIF tab opens the local GIF picker independently of the keyboard`() = runAndroidComposeUiTest {
        val events = mutableListOf<MessageComposerEvent>()
        setSafeContent {
            ComposerEmojiPicker(
                state = aMessageComposerState(
                    emojiPickerState = ComposerEmojiPickerState.Loading,
                    eventSink = { events.add(it) },
                ),
                emojiPickerRenderer = NoOpEmojiPickerRenderer,
                height = 300.dp,
            )
        }

        onNodeWithText("GIF").performClick()
        onNodeWithText("Choose GIF from device").performClick()
        runOnIdle { assertThat(events).containsExactly(MessageComposerEvent.ChooseLocalGif) }
    }

    @Test
    fun `online GIF browsing contacts the selected catalogue only after consent`() = runAndroidComposeUiTest {
        val requests = AtomicInteger()
        val autoplayChanges = mutableListOf<Boolean>()
        val favourites = mutableStateOf(emptyMap<String, String>())
        val catalogue = RemoteGifCatalogue(
            OkHttpClient.Builder().addInterceptor { chain ->
                requests.incrementAndGet()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("Test response")
                    .body("""{"items":[{"id":"wave","title":"A waving cat","has_thumbnail":true}]}""".toResponseBody("application/json".toMediaType()))
                    .build()
            }.build(),
        )
        val endpoint = mutableStateOf<String?>(null)
        val changes = mutableListOf<String?>()
        setSafeContent {
            ComposerGifTab(
                enabledEndpoint = endpoint.value,
                favourites = favourites.value,
                eventSink = { event ->
                    if (event is MessageComposerEvent.ConfigureGifCatalogue) {
                        changes.add(event.endpoint)
                        endpoint.value = event.endpoint
                    }
                    if (event is MessageComposerEvent.ToggleFavouriteCatalogueGif) {
                        favourites.value = favourites.value + (event.id to event.title)
                    }
                    if (event is MessageComposerEvent.SetGifThumbnailAutoplay) {
                        autoplayChanges.add(event.enabled)
                    }
                },
                catalogue = catalogue,
            )
        }

        runOnIdle { assertThat(requests.get()).isEqualTo(0) }
        val enable = hasText("Enable online GIFs") and hasClickAction()
        onNode(enable).performClick()
        onNode(hasSetTextAction()).performTextReplacement("https://example.org/catalogue")
        runOnIdle { assertThat(requests.get()).isEqualTo(0) }

        onNode(enable and hasAnyAncestor(isDialog())).performClick()
        waitUntil(timeoutMillis = 5_000) { requests.get() > 0 }
        onNodeWithText("Play GIF thumbnails").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Favourite")).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Favourite").performClick()
        onNodeWithText("Favourite GIFs").performClick()
        onNodeWithText("A waving cat").assertIsDisplayed()
        onNodeWithText("Unfavourite").assertIsDisplayed()
        onNodeWithText("Disable online GIFs").performClick()
        runOnIdle {
            assertThat(requests.get()).isEqualTo(1)
            assertThat(changes).containsExactly("https://example.org/catalogue", null).inOrder()
            assertThat(autoplayChanges).containsExactly(true)
        }
    }

    @Test
    fun `personal packs remain browsable after shared pack failure and preview keeps the selected description`() = runAndroidComposeUiTest {
        val firstSticker = PackSticker("wave", "A friendly wave", "mxc://example.org/wave", info = null)
        val secondSticker = firstSticker.copy(body = "A quick goodbye")
        val events = mutableListOf<MessageComposerEvent>()
        setSafeContent {
            ComposerStickerTab(
                aMessageComposerState(eventSink = { events.add(it) }).copy(
                    canSendPackStickers = true,
                    stickerPacks = AsyncAction.Failure(IllegalStateException()),
                    personalStickerPacks = listOf(
                        PersonalStickerPack("first", "Greetings", listOf(firstSticker)),
                        PersonalStickerPack("second", "Farewells", listOf(secondSticker)),
                    ),
                ),
            )
        }

        onNodeWithText("Greetings (on this device)").assertIsDisplayed()
        onNodeWithContentDescription(firstSticker.body).performSemanticsAction(SemanticsActions.OnLongClick)
        onNodeWithText(firstSticker.body).assertIsDisplayed()
        onNodeWithText("Send").performClick()

        runOnIdle { assertThat(events).containsExactly(MessageComposerEvent.SendSticker(firstSticker)) }
    }

    @Test
    fun `editing a saved sticker emits the selected pack and emoji`() = runAndroidComposeUiTest {
        val sticker = PackSticker("wave", "A friendly wave", "mxc://example.org/wave", info = null, associatedEmoji = "👋")
        val pack = PersonalStickerPack("greetings", "Greetings", listOf(sticker))
        val events = mutableListOf<MessageComposerEvent>()
        setSafeContent {
            PersonalStickerPackControls(
                aMessageComposerState(eventSink = { events.add(it) }).copy(personalStickerPacks = listOf(pack)),
            )
        }

        onNodeWithText("Personal sticker packs").performClick()
        onNodeWithText(pack.name).performClick()
        onNodeWithContentDescription("Edit sticker details").performClick()
        onNodeWithText("👋").performTextReplacement("💙")
        onNodeWithText("Save").performClick()

        runOnIdle { assertThat(events).containsExactly(MessageComposerEvent.EditPersonalPackSticker(pack.id, sticker.url, sticker.body, "💙")) }
    }

    @Test
    fun `editing a saved image opens a draft for the selected local sticker`() = runAndroidComposeUiTest {
        val sticker = PackSticker("local", "My image", "local-sticker:00000000-0000-0000-0000-000000000001.png", info = null)
        val pack = PersonalStickerPack("pack", "My stickers", listOf(sticker))
        val events = mutableListOf<MessageComposerEvent>()
        setSafeContent {
            PersonalStickerPackControls(
                aMessageComposerState(eventSink = { events.add(it) }).copy(personalStickerPacks = listOf(pack)),
            )
        }

        onNodeWithText("Personal sticker packs").performClick()
        onNodeWithText(pack.name).performClick()
        onNodeWithContentDescription("Edit sticker image").performClick()

        runOnIdle { assertThat(events).containsExactly(MessageComposerEvent.EditSavedLocalSticker(pack.id, sticker.url)) }
    }

    @Test
    fun `saved local image in encrypted room appears in Recents and opens the image attachment path`() = runAndroidComposeUiTest {
        val sticker = PackSticker("local", "My image", "local-sticker:00000000-0000-0000-0000-000000000001.png", info = null)
        val events = mutableListOf<MessageComposerEvent>()
        setSafeContent {
            ComposerStickerTab(
                aMessageComposerState(eventSink = { events.add(it) }).copy(
                    canChoosePrivateStickerImage = true,
                    recentStickerUrls = listOf(sticker.url),
                    personalStickerPacks = listOf(PersonalStickerPack("pack", "My stickers", listOf(sticker))),
                ),
            )
        }

        onNodeWithText("Recent stickers").assertIsDisplayed()
        val matchingImages = onAllNodesWithContentDescription(sticker.body)
        matchingImages[0].performClick()
        onNodeWithText("Add sticker to favourites").performClick()
        onNodeWithText("Preview as image attachment").performClick()
        runOnIdle {
            assertThat(events).containsExactly(
                MessageComposerEvent.ToggleFavouriteSticker(sticker),
                MessageComposerEvent.SendLocalSticker(sticker),
            ).inOrder()
        }
    }

    @Test
    fun `publish requires confirmation before emitting the pack ID`() = runAndroidComposeUiTest {
        val sticker = PackSticker("wave", "A wave", "mxc://example.org/sticker", null)
        val pack = PersonalStickerPack("pack", "Greetings", listOf(sticker))
        val events = mutableListOf<MessageComposerEvent>()
        setSafeContent {
            PersonalStickerPackControls(
                aMessageComposerState(eventSink = { events.add(it) }).copy(
                    personalStickerPacks = listOf(pack),
                    canPublishPersonalStickerPacks = true,
                ),
            )
        }

        val publishButton = hasText("Publish pack to this room") and hasClickAction()
        onNodeWithText("Personal sticker packs").performClick()
        onNodeWithText(pack.name).performClick()
        onNode(publishButton).performClick()
        runOnIdle { assertThat(events).isEmpty() }

        onNode(publishButton).performClick()
        runOnIdle { assertThat(events).containsExactly(MessageComposerEvent.PublishPersonalStickerPack(pack.id)) }
    }

    @Test
    fun `rename targets a pack published by another client in the current room`() = runAndroidComposeUiTest {
        val roomId = RoomId("!current:example.org")
        val pack = StickerPack(roomId, "", "Animals", null, listOf(PackSticker("cat", "Cat", "mxc://example.org/cat", null)))
        val externalPack = pack.copy(roomId = RoomId("!external:example.org"), displayName = "External animals")
        val events = mutableListOf<MessageComposerEvent>()
        setSafeContent {
            ComposerStickerTab(
                aMessageComposerState(eventSink = { events.add(it) }).copy(
                    canSendPackStickers = true,
                    canPublishPersonalStickerPacks = true,
                    stickerRoomId = roomId,
                    stickerPacks = AsyncAction.Success(listOf(externalPack, pack)),
                ),
            )
        }

        onNode(hasText("Rename room pack") and hasClickAction()).performClick()
        onNode(hasText("Animals") and hasSetTextAction()).performTextReplacement("Pets")
        onNodeWithText("Save").performClick()

        runOnIdle { assertThat(events).containsExactly(MessageComposerEvent.RenameRoomStickerPack(pack, "Pets")) }
    }

    @Test
    fun `edit and confirmed removal target the selected shortcode in the current room pack`() = runAndroidComposeUiTest {
        val roomId = RoomId("!current:example.org")
        val sticker = PackSticker("cat", "Cat", "mxc://example.org/cat", null)
        val pack = StickerPack(roomId, "", "Animals", null, listOf(sticker, sticker.copy(shortcode = "kitten", body = "Kitten")))
        val externalPack = pack.copy(roomId = RoomId("!external:example.org"))
        val events = mutableListOf<MessageComposerEvent>()
        setSafeContent {
            ComposerStickerTab(
                aMessageComposerState(eventSink = { events.add(it) }).copy(
                    canSendPackStickers = true,
                    canPublishPersonalStickerPacks = true,
                    stickerRoomId = roomId,
                    stickerPacks = AsyncAction.Success(listOf(externalPack, pack)),
                ),
            )
        }

        onNode(hasText("Manage stickers") and hasClickAction()).performClick()
        onNode(hasText("Cat") and hasClickAction()).performClick()
        onNode(hasText("Cat") and hasSetTextAction()).performTextReplacement("A waving cat")
        onNodeWithText("Save").performClick()

        runOnIdle {
            assertThat(events).containsExactly(MessageComposerEvent.EditRoomStickerDescription(pack, sticker, "A waving cat"))
            events.clear()
        }

        onNode(hasText("Manage stickers") and hasClickAction()).performClick()
        onNode(hasText("Cat") and hasClickAction()).performClick()
        onNodeWithText("Remove sticker from pack").performClick()
        onNodeWithText("Cancel").performClick()
        runOnIdle { assertThat(events).isEmpty() }

        onNodeWithText("Remove sticker from pack").performClick()
        onNodeWithText("Remove").performClick()
        runOnIdle { assertThat(events).containsExactly(MessageComposerEvent.RemoveRoomStickerPackEntry(pack, sticker)) }
    }

    @Test
    fun `adding from personal packs requires confirmation and only offers new Matrix media`() = runAndroidComposeUiTest {
        val existing = PackSticker("wave", "Wave", "mxc://example.org/wave", null)
        val source = PackSticker("dog", "Dog", "mxc://example.org/dog", null)
        val local = PackSticker("local", "Device-only sticker", "local-sticker:00000000-0000-0000-0000-000000000001.png", null)
        val roomId = RoomId("!current:example.org")
        val pack = StickerPack(roomId, "", "Greetings", null, listOf(existing))
        val events = mutableListOf<MessageComposerEvent>()
        setSafeContent {
            ComposerStickerTab(
                aMessageComposerState(eventSink = { events.add(it) }).copy(
                    canSendPackStickers = true,
                    canPublishPersonalStickerPacks = true,
                    stickerRoomId = roomId,
                    stickerPacks = AsyncAction.Success(listOf(pack)),
                    personalStickerPacks = listOf(PersonalStickerPack("personal", "Personal", listOf(existing, source, local))),
                ),
            )
        }

        onNode(hasText("Manage stickers") and hasClickAction()).performClick()
        onNode(hasText("Add from personal packs") and hasClickAction()).performClick()
        onNode(hasText("Device-only sticker") and hasClickAction()).assertDoesNotExist()
        onNode(hasText("Wave") and hasClickAction()).assertDoesNotExist()
        onNode(hasText("Dog") and hasClickAction()).performClick()
        runOnIdle { assertThat(events).isEmpty() }

        onNodeWithText("Add").performClick()
        runOnIdle { assertThat(events).containsExactly(MessageComposerEvent.AddRoomStickerPackEntry(pack, source)) }
    }

    @Test
    fun `remove requires confirmation and only targets packs in the current room`() = runAndroidComposeUiTest {
        val roomId = RoomId("!current:example.org")
        val sticker = PackSticker("wave", "A wave", "mxc://example.org/sticker", null)
        val pack = StickerPack(
            roomId,
            "element-x-enhanced-00000000-0000-0000-0000-000000000001",
            "Current pack",
            null,
            listOf(sticker),
        )
        val externalPack = pack.copy(roomId = RoomId("!external:example.org"), displayName = "External pack")
        val events = mutableListOf<MessageComposerEvent>()
        setSafeContent {
            ComposerStickerTab(
                aMessageComposerState(eventSink = { events.add(it) }).copy(
                    canSendPackStickers = true,
                    canPublishPersonalStickerPacks = true,
                    stickerRoomId = roomId,
                    stickerPacks = AsyncAction.Success(listOf(externalPack, pack)),
                ),
            )
        }

        val removePack = hasText("Remove pack from this room") and hasClickAction()
        onNodeWithText("External pack").assertIsDisplayed()
        onNode(removePack).performClick()
        runOnIdle { assertThat(events).isEmpty() }

        onNodeWithText("Remove").performClick()
        runOnIdle { assertThat(events).containsExactly(MessageComposerEvent.RemovePublishedStickerPack(pack)) }
    }
}
