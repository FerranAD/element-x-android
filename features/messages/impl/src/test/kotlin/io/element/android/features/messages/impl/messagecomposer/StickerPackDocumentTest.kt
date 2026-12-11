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

    @Test
    fun `room publication reuses its state key and excludes device images`() {
        val matrix = PackSticker("wave", "A wave", "mxc://example.org/sticker", null)
        val local = PackSticker("local", "My image", "local-sticker:00000000-0000-0000-0000-000000000001.png", null)
        val pack = PersonalStickerPack("00000000-0000-0000-0000-000000000010", "Greetings", listOf(matrix, local))

        val (key, content) = StickerPackDocument.forRoomPublication(pack)
        assertThat(key).isEqualTo(StickerPackDocument.forRoomPublication(pack.copy(name = "Updated")).first)
        assertThat(StickerPackDocument.read(content.byteInputStream()).stickers).containsExactly(matrix)
        assertThrows(IllegalArgumentException::class.java) {
            StickerPackDocument.forRoomPublication(pack.copy(stickers = listOf(local)))
        }
    }

    @Test
    fun `room pack export replaces legacy shortcodes with valid unique keys`() {
        val matrix = PackSticker("legacy: wave", "A wave", "mxc://example.org/sticker", null)
        val second = matrix.copy(shortcode = "sticker_1", url = "mxc://example.org/second")
        val pack = PersonalStickerPack("00000000-0000-0000-0000-000000000010", "Greetings", listOf(matrix, second))
        val (key, content) = StickerPackDocument.forRoomPublication(pack)
        assertThat(StickerPackDocument.isPublishedRoomPack(key)).isTrue()
        assertThat(StickerPackDocument.isPublishedRoomPack("element-x-enhanced-other")).isFalse()
        assertThat(StickerPackDocument.read(content.byteInputStream()).stickers.map { it.shortcode })
            .containsExactly("sticker_1", "sticker_2_1")
            .inOrder()
    }
}
