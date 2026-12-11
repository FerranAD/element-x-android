/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package io.element.android.libraries.matrix.impl.room

import com.google.common.truth.Truth.assertThat
import io.element.android.libraries.matrix.api.room.PackSticker
import kotlinx.serialization.json.Json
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
}
