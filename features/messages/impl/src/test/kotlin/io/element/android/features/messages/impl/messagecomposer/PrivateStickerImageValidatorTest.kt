/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package io.element.android.features.messages.impl.messagecomposer

import android.graphics.Bitmap
import com.google.common.truth.Truth.assertThat
import io.element.android.tests.testutils.robolectric.RobolectricTest
import org.junit.Assert.assertThrows
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.util.Base64

@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PrivateStickerImageValidatorTest : RobolectricTest() {
    private val validator = PrivateStickerImageValidator(RuntimeEnvironment.getApplication())

    @Test
    fun `detects PNG and GIF from their bytes`() {
        assertThat(validator.validate(png(width = 2048).inputStream())).isEqualTo("image/png")
        val gif = Base64.getDecoder().decode("R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7")
        assertThat(validator.validate(gif.inputStream())).isEqualTo("image/gif")
    }

    @Test
    fun `rejects invalid images and images exceeding the limits`() {
        assertThrows(IllegalArgumentException::class.java) {
            validator.validate("invalid image".byteInputStream())
        }
        assertThrows(IllegalArgumentException::class.java) {
            validator.validate(png(width = 2049).inputStream())
        }
        assertThrows(IllegalArgumentException::class.java) {
            val oversized = png(width = 1).copyOf(8 * 1024 * 1024 + 1)
            validator.validate(oversized.inputStream())
        }
    }

    private fun png(width: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, 1, Bitmap.Config.ARGB_8888)
        return try {
            ByteArrayOutputStream().apply {
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, this))
            }.toByteArray()
        } finally {
            bitmap.recycle()
        }
    }
}
