/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package io.element.android.features.messages.impl.messagecomposer

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import dev.zacsweers.metro.Inject
import io.element.android.libraries.androidutils.file.createTmpFile
import io.element.android.libraries.di.annotations.ApplicationContext
import java.io.File
import java.io.InputStream

@Inject
class PrivateStickerImageValidator(@ApplicationContext private val context: Context) {
    fun stage(uri: Uri): StagedImage = requireNotNull(context.contentResolver.openInputStream(uri)).use(::stage)

    internal fun stage(input: InputStream): StagedImage {
        val image = readImage(input)
        val extension = requireNotNull(MimeTypeMap.getSingleton().getExtensionFromMimeType(image.mimeType))
        val directory = File(context.cacheDir, "private-sticker-previews").apply { mkdirs() }
        val file = context.createTmpFile(directory, extension)
        try {
            file.outputStream().use { it.write(image.bytes, 0, image.size) }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            return StagedImage(file, uri, image.mimeType)
        } catch (e: Exception) {
            file.delete()
            throw e
        }
    }

    internal fun validate(input: InputStream): String = readImage(input).mimeType

    private fun readImage(input: InputStream): ValidatedImage {
        val bytes = ByteArray(MAX_BYTES + 1)
        var size = 0
        while (size < bytes.size) {
            val read = input.read(bytes, size, bytes.size - size)
            if (read < 0) break
            check(read > 0) { "Image stream did not advance" }
            size += read
        }
        require(size in 1..MAX_BYTES)
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, size, options)
        require(options.outWidth in 1..MAX_DIMENSION && options.outHeight in 1..MAX_DIMENSION)
        val mimeType = options.outMimeType
        require(mimeType in supportedMimeTypes)
        return ValidatedImage(bytes, size, requireNotNull(mimeType))
    }

    data class StagedImage(val file: File, val uri: Uri, val mimeType: String)

    private data class ValidatedImage(val bytes: ByteArray, val size: Int, val mimeType: String)

    private companion object {
        const val MAX_BYTES = 8 * 1024 * 1024
        const val MAX_DIMENSION = 2048
        val supportedMimeTypes = setOf("image/png", "image/jpeg", "image/webp", "image/gif")
    }
}
