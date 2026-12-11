/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package io.element.android.features.messages.impl.messagecomposer

import com.google.common.truth.Truth.assertThat
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.room.PackSticker
import io.element.android.libraries.matrix.api.room.StickerPack
import org.junit.Test

class StickerPackSearchTest {
    private val wave = PackSticker("wave", "A greeting", "mxc://example.org/wave", info = null)
    private val cloud = PackSticker("cloud", "A cloud", "mxc://example.org/cloud", info = null)
    private val pack = StickerPack(RoomId("!pack:example.org"), "misc", "Mixed pack", null, listOf(wave, cloud), isSubscribed = true)
    private val unnamed = pack.copy(stateKey = "other", displayName = null, stickers = listOf(cloud))

    @Test
    fun `blank search preserves pack and sticker order`() {
        assertThat(listOf(pack, unnamed).filterStickerPacks("")).containsExactly(pack, unnamed).inOrder()
    }

    @Test
    fun `pack name matches preserve all stickers`() {
        assertThat(listOf(pack, unnamed).filterStickerPacks("MIXED")).containsExactly(pack)
    }

    @Test
    fun `description and shortcode matches preserve pack metadata`() {
        val expected = pack.copy(stickers = listOf(wave))
        assertThat(listOf(pack, unnamed).filterStickerPacks("GREETING")).containsExactly(expected)
        assertThat(listOf(pack, unnamed).filterStickerPacks("WAVE")).containsExactly(expected)
    }

    @Test
    fun `unnamed packs can match and empty groups are removed`() {
        assertThat(listOf(unnamed).filterStickerPacks("cloud")).containsExactly(unnamed)
        assertThat(listOf(unnamed).filterStickerPacks("wave")).isEmpty()
    }
}
