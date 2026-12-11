/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package io.element.android.libraries.matrix.impl.room

import com.google.common.truth.Truth.assertThat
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
}
