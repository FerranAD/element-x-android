/*
 * Copyright (c) 2026 Element Creations Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.messages.impl.attachments.preview.imageeditor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import com.google.common.truth.Truth.assertThat
import io.element.android.libraries.core.mimetype.MimeTypes
import io.element.android.libraries.mediaviewer.api.anImageMediaInfo
import io.element.android.libraries.mediaviewer.test.viewer.aLocalMedia
import io.element.android.tests.testutils.robolectric.RobolectricTest
import io.element.android.tests.testutils.testCoroutineDispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.io.File

@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DefaultAttachmentImageEditorTest : RobolectricTest() {
    @Test
    fun `resized PNG keeps its aspect ratio and transparent pixels`() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val editor = DefaultAttachmentImageEditor(context, testCoroutineDispatchers())
        val source = File.createTempFile("sticker-source", ".png", context.cacheDir)
        try {
            val bitmap = Bitmap.createBitmap(1024, 512, Bitmap.Config.ARGB_8888)
            source.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            bitmap.recycle()
            val media = aLocalMedia(Uri.fromFile(source), anImageMediaInfo().copy(mimeType = MimeTypes.Png))
            val output = editor.exportEdits(media, AttachmentImageEdits(maxOutputSide = 512)).getOrThrow()
            try {
                val resized = checkNotNull(BitmapFactory.decodeFile(output.file.path))
                assertThat(resized.width).isEqualTo(512)
                assertThat(resized.height).isEqualTo(256)
                assertThat(Color.alpha(resized.getPixel(0, 0))).isEqualTo(0)
                resized.recycle()
            } finally {
                output.file.delete()
            }
        } finally {
            source.delete()
        }
    }

    @Test
    fun `resizing fits the longest edge without upscaling or producing empty images`() {
        assertThat(fitImageWithin(2048, 1024, 512)).isEqualTo(512 to 256)
        assertThat(fitImageWithin(1, 2048, 512)).isEqualTo(1 to 512)
        assertThat(fitImageWithin(64, 32, 512)).isEqualTo(64 to 32)
    }

    @Test
    fun `exported mime type preserves png`() {
        assertThat(exportedMimeTypeFor(MimeTypes.Png)).isEqualTo(MimeTypes.Png)
    }

    @Test
    fun `exported mime type normalizes non-png images to jpeg`() {
        assertThat(exportedMimeTypeFor("image/heic")).isEqualTo(MimeTypes.Jpeg)
    }
}
