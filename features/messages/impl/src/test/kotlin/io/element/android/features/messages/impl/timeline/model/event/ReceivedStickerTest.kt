/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package io.element.android.features.messages.impl.timeline.model.event

import com.google.common.truth.Truth.assertThat
import io.element.android.libraries.matrix.api.media.MediaSource
import org.junit.Test

class ReceivedStickerTest {
    private val url = "mxc://example.org/sticker"

    @Test
    fun `plaintext Matrix media retains its reference`() {
        val content = aTimelineItemStickerContent().copy(mediaSource = MediaSource(url, """{"url":"$url"}"""))
        assertThat(content.toPersonalPackSticker()?.url).isEqualTo(url)
    }

    @Test
    fun `encrypted and ambiguous media cannot be saved as plaintext references`() {
        val content = aTimelineItemStickerContent()
        for (json in listOf("""{"file":{"url":"$url"}}""", """{"url":"$url","file":{}}""", "invalid")) {
            assertThat(content.copy(mediaSource = MediaSource(url, json)).toPersonalPackSticker()).isNull()
        }
    }
}
