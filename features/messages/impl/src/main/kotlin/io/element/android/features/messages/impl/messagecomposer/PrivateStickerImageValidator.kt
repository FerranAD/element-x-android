/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package io.element.android.features.messages.impl.messagecomposer

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import dev.zacsweers.metro.Inject
import io.element.android.libraries.di.annotations.ApplicationContext
import java.io.InputStream

@Inject
class PrivateStickerImageValidator(@ApplicationContext private val context: Context) {
    fun validate(uri: Uri): String = requireNotNull(context.contentResolver.openInputStream(uri)).use(::validate)

    internal fun validate(input: InputStream): String {
        val bytes = ByteArray(MAX_BYTES + 1)
        var size = 0
        while (size < bytes.size) {
            val read = input.read(bytes, size, bytes.size - size)
            if (read < 0) break
            size += read
        }
        require(size in 1..MAX_BYTES)
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, size, options)
        require(options.outWidth in 1..MAX_DIMENSION && options.outHeight in 1..MAX_DIMENSION)
        val mimeType = options.outMimeType
        require(mimeType in supportedMimeTypes)
        return requireNotNull(mimeType)
    }

    private companion object {
        const val MAX_BYTES = 8 * 1024 * 1024
        const val MAX_DIMENSION = 2048
        val supportedMimeTypes = setOf("image/png", "image/jpeg", "image/webp", "image/gif")
    }
}
