/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package io.element.android.features.messages.impl.messagecomposer

import com.google.common.truth.Truth.assertThat
import io.element.android.libraries.matrix.api.room.PackSticker
import io.element.android.libraries.preferences.api.store.PersonalStickerPack
import org.junit.Assert.assertThrows
import org.junit.Test

class StickerPackDocumentTest {
    @Test
    fun `export round trips Matrix references and resolves duplicate shortcodes`() {
        val first = PackSticker("wave", "A wave", "mxc://example.org/one", null)
        val second = first.copy(url = "mxc://example.net/two")
        val pack = PersonalStickerPack("local", "Greetings", listOf(first, second))
        val decoded = StickerPackDocument.read(StickerPackDocument.encode(pack).byteInputStream())
        assertThat(decoded.name).isEqualTo(pack.name)
        assertThat(decoded.stickers.map(PackSticker::url)).containsExactly(first.url, second.url).inOrder()
        assertThat(decoded.stickers.map(PackSticker::shortcode).distinct()).hasSize(2)
    }

    @Test
    fun `import accepts a room state event and skips emoticon-only images`() {
        val json = """{
            "type":"m.room.image_pack",
            "content":{
                "pack":{"display_name":"Mixed","usage":["emoticon"]},
                "images":{
                    "emoji":{"url":"mxc://example.org/emoji"},
                    "sticker":{"url":"mxc://example.org/sticker","usage":["sticker"]}
                }
            }
        }"""
        val pack = StickerPackDocument.read(json.byteInputStream())
        assertThat(pack.stickers).containsExactly(PackSticker("sticker", "sticker", "mxc://example.org/sticker", null))
    }

    @Test
    fun `import rejects external media and oversized files`() {
        val external = """{"pack":{"display_name":"Pack"},"images":{"x":{"url":"https://example.org/image"}}}"""
        assertThrows(IllegalArgumentException::class.java) { StickerPackDocument.read(external.byteInputStream()) }
        assertThrows(IllegalArgumentException::class.java) { StickerPackDocument.read(ByteArray(513 * 1024).inputStream()) }
    }
}
