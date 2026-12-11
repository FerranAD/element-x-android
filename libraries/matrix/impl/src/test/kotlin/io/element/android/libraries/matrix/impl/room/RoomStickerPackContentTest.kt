/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package io.element.android.libraries.matrix.impl.room

import com.google.common.truth.Truth.assertThat
import io.element.android.libraries.matrix.api.room.PackSticker
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Test

class RoomStickerPackContentTest {
    private val source = """
        {
          "pack": {"display_name":"Animals","usage":["sticker","emoticon"],"org.example.meta":42},
          "images": {"cat":{"url":"mxc://example.org/cat","info":{"w":64},"usage":["emoticon"]}},
          "org.example.extension":true
        }
    """.trimIndent()

    @Test
    fun `rename preserves image entries and fields from other clients`() {
        val updated = renameStickerPackContent(source, "Animals", "Pets")
        assertThat(Json.parseToJsonElement(updated)).isEqualTo(Json.parseToJsonElement(source.replace("Animals", "Pets")))
    }

    @Test
    fun `stale name and removed pack fail before writing`() {
        assertThat(runCatching { renameStickerPackContent(source, "Old name", "Pets") }.isFailure).isTrue()
        assertThat(runCatching { renameStickerPackContent("""{"images":{}}""", null, "Pets") }.isFailure).isTrue()
    }

    @Test
    fun `description edit preserves the media and rejects a replaced entry`() {
        val sticker = PackSticker("cat", "cat", "mxc://example.org/cat", null)
        val updated = editStickerDescriptionContent(source, sticker, "A cat")
        val expected = source.replace("""{"url":"mxc://example.org/cat"""", """{"body":"A cat","url":"mxc://example.org/cat"""")
        assertThat(Json.parseToJsonElement(updated)).isEqualTo(Json.parseToJsonElement(expected))
        assertThat(runCatching { editStickerDescriptionContent(updated, sticker, "A different cat") }.isFailure).isTrue()
        assertThat(runCatching { editStickerDescriptionContent(source, sticker.copy(url = "mxc://example.org/old"), "A cat") }.isFailure).isTrue()
    }

    @Test
    fun `remove targets the shortcode even when images share a media URI`() {
        val content = Json.parseToJsonElement(source) as JsonObject
        val images = content.getValue("images") as JsonObject
        val sharedImage = images.getValue("cat")
        val twoEntries = JsonObject(content + ("images" to JsonObject(images + ("kitten" to sharedImage))))
        val sticker = PackSticker("cat", "cat", "mxc://example.org/cat", null)
        val updated = removeStickerPackEntryContent(twoEntries.toString(), sticker)
        val expected = JsonObject(content + ("images" to JsonObject(mapOf("kitten" to sharedImage))))
        assertThat(Json.parseToJsonElement(updated)).isEqualTo(expected)
        assertThat(runCatching { removeStickerPackEntryContent(updated, sticker) }.isFailure).isTrue()
        assertThat(runCatching { removeStickerPackEntryContent(source, sticker.copy(url = "mxc://example.org/old")) }.isFailure).isTrue()
        val empty = removeStickerPackEntryContent(source, sticker)
        assertThat(Json.parseToJsonElement(empty)).isEqualTo(JsonObject(content + ("images" to JsonObject(emptyMap()))))
    }

    @Test
    fun `add preserves existing pack content and rejects duplicate or local media`() {
        val content = Json.parseToJsonElement(source) as JsonObject
        val images = content.getValue("images") as JsonObject
        val sticker = PackSticker("dog", "A dog", "mxc://example.org/dog", null)
        val updated = addStickerPackEntryContent(source, sticker)
        val expectedEntry = Json.parseToJsonElement("""{"url":"mxc://example.org/dog","body":"A dog","usage":["sticker"]}""")
        val expected = JsonObject(content + ("images" to JsonObject(images + ("dog" to expectedEntry))))
        assertThat(Json.parseToJsonElement(updated)).isEqualTo(expected)
        assertThat(runCatching { addStickerPackEntryContent(updated, sticker.copy(shortcode = "new")) }.isFailure).isTrue()
        assertThat(runCatching { addStickerPackEntryContent(updated, sticker.copy(url = "mxc://example.org/other")) }.isFailure).isTrue()
        assertThat(runCatching { addStickerPackEntryContent(source, sticker.copy(url = "file:///image.png")) }.isFailure).isTrue()
    }
}
