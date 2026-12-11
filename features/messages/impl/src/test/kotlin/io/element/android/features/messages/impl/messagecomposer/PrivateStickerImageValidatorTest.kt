/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package io.element.android.features.messages.impl.messagecomposer

import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.common.truth.Truth.assertThat
import io.element.android.tests.testutils.robolectric.RobolectricTest
import io.mockk.every
import io.mockk.mockkStatic
import org.junit.Assert.assertThrows
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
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

    @Test
    fun `stages the original validated bytes in private cache`() {
        val context = RuntimeEnvironment.getApplication()
        val authority = "${context.packageName}.fileprovider"
        val bytes = png(width = 1)
        val preview = Uri.parse("content://$authority/cache/image.png")
        mockkStatic(FileProvider::class) {
            every { FileProvider.getUriForFile(context, authority, any<File>()) } returns preview
            val staged = validator.stage(bytes.inputStream())
            try {
                assertThat(staged.uri).isEqualTo(preview)
                assertThat(staged.mimeType).isEqualTo("image/png")
                assertThat(staged.canCrop).isTrue()
                assertThat(staged.file.parentFile).isEqualTo(File(context.cacheDir, "private-sticker-previews"))
                assertThat(staged.file.readBytes()).isEqualTo(bytes)
            } finally {
                staged.file.delete()
            }
        }
    }

    @Test
    fun `GIF drafts keep the original file and cannot enter the still image editor`() {
        val context = RuntimeEnvironment.getApplication()
        val authority = "${context.packageName}.fileprovider"
        val bytes = Base64.getDecoder().decode("R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7")
        mockkStatic(FileProvider::class) {
            every { FileProvider.getUriForFile(context, authority, any<File>()) } returns Uri.EMPTY
            val staged = validator.stage(bytes.inputStream())
            try {
                assertThat(staged.canCrop).isFalse()
                assertThat(staged.file.readBytes()).isEqualTo(bytes)
            } finally {
                staged.file.delete()
            }
        }
    }

    @Test
    fun `removes the staged copy if creating a preview URI fails`() {
        val context = RuntimeEnvironment.getApplication()
        val authority = "${context.packageName}.fileprovider"
        val directory = File(context.cacheDir, "private-sticker-previews")
        mockkStatic(FileProvider::class) {
            every { FileProvider.getUriForFile(context, authority, any<File>()) } throws IllegalArgumentException()
            assertThrows(IllegalArgumentException::class.java) {
                validator.stage(png(width = 1).inputStream())
            }
            assertThat(directory.list().orEmpty().toList()).isEmpty()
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
