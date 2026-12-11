/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package io.element.android.features.messages.impl.messagecomposer

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resumeWithException

internal data class RemoteGif(val id: String, val title: String, val hasThumbnail: Boolean = false)

internal data class RemoteGifPage(val items: List<RemoteGif>, val nextCursor: String?)

internal class GifCatalogueRateLimited : IOException()

internal class RemoteGifCatalogue(private val client: Call.Factory = anonymousClient) {
    suspend fun search(endpoint: HttpUrl, query: String, cursor: String?): RemoteGifPage {
        val url = endpoint.newBuilder()
            .addPathSegment("search")
            .addQueryParameter("q", query.take(100))
            .apply { if (cursor != null) addQueryParameter("cursor", cursor) }
            .build()
        return parsePage(fetch(url, "application/json", 128 * 1024).decodeToString(throwOnInvalidSequence = true))
    }

    suspend fun download(endpoint: HttpUrl, gif: RemoteGif): ByteArray {
        require(validId.matches(gif.id))
        val url = endpoint.newBuilder().addPathSegment("gif").addPathSegment(gif.id).build()
        return fetch(url, "image/gif", 8 * 1024 * 1024)
    }

    suspend fun thumbnail(endpoint: HttpUrl, gif: RemoteGif): ByteArray {
        require(gif.hasThumbnail && validId.matches(gif.id))
        val url = endpoint.newBuilder().addPathSegment("thumbnail").addPathSegment(gif.id).build()
        val bytes = fetch(url, "image/gif", 256 * 1024)
        validateThumbnail(bytes)
        return bytes
    }

    private fun validateThumbnail(bytes: ByteArray) {
        require(bytes.size >= 13 && bytes.decodeToString(endIndex = 6) in setOf("GIF87a", "GIF89a"))
        val data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).apply { position(6) }
        val screenWidth = data.short.toInt() and 0xffff
        val screenHeight = data.short.toInt() and 0xffff
        require(screenWidth in 1..160 && screenHeight in 1..160)
        val flags = data.get().toInt()
        data.skip(2) // Background index and pixel aspect ratio.
        data.skipColourTable(flags)

        var frames = 0
        while (data.hasRemaining()) {
            when (data.get().toInt()) {
                0x21 -> {
                    data.skip(1) // Extension label.
                    data.skipSubBlocks()
                }
                0x2c -> {
                    val left = data.short.toInt() and 0xffff
                    val top = data.short.toInt() and 0xffff
                    val width = data.short.toInt() and 0xffff
                    val height = data.short.toInt() and 0xffff
                    require(++frames <= 90 && width > 0 && height > 0 && left + width <= screenWidth && top + height <= screenHeight)
                    data.skipColourTable(data.get().toInt())
                    require(data.get().toInt() in 2..8)
                    data.skipSubBlocks()
                }
                0x3b -> {
                    require(frames > 0 && !data.hasRemaining())
                    return
                }
                else -> throw IOException("Unrecognised GIF thumbnail block")
            }
        }
        throw IOException("Missing GIF thumbnail trailer")
    }

    private fun ByteBuffer.skip(bytes: Int) {
        require(bytes <= remaining())
        position(position() + bytes)
    }

    private fun ByteBuffer.skipColourTable(flags: Int) {
        if (flags and 0x80 != 0) skip(3 * (2 shl (flags and 7)))
    }

    private fun ByteBuffer.skipSubBlocks() {
        var size = get().toInt() and 0xff
        while (size != 0) {
            skip(size)
            size = get().toInt() and 0xff
        }
    }

    private suspend fun fetch(url: HttpUrl, mediaType: String, maxBytes: Int): ByteArray = suspendCancellableCoroutine { continuation ->
        val call = client.newCall(Request.Builder().url(url).header("Accept", mediaType).build())
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                continuation.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                val result = runCatching {
                    response.use {
                        if (it.code == 429) throw GifCatalogueRateLimited()
                        if (!it.isSuccessful) throw IOException("GIF catalogue request failed")
                        val body = it.body
                        val contentType = body.contentType()
                        if (contentType == null || "${contentType.type}/${contentType.subtype}" != mediaType) {
                            throw IOException("Unexpected GIF catalogue content type")
                        }
                        val source = body.source()
                        if (body.contentLength() > maxBytes || source.request(maxBytes.toLong() + 1)) {
                            throw IOException("GIF catalogue response exceeds size limit")
                        }
                        source.readByteArray()
                    }
                }
                continuation.resumeWith(result)
            }
        })
    }

    companion object {
        private val validId = Regex("[A-Za-z0-9_-]{1,80}")
        private val anonymousClient = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .callTimeout(15, TimeUnit.SECONDS)
            .build()

        fun parseEndpoint(input: String): HttpUrl? = input.trim().takeIf { it.length <= 2048 }?.toHttpUrlOrNull()?.takeIf {
            it.isHttps && it.username.isEmpty() && it.password.isEmpty() && it.query == null && it.fragment == null
        }

        private fun parsePage(json: String): RemoteGifPage {
            val root = Json.parseToJsonElement(json) as JsonObject
            val items = root.getValue("items") as JsonArray
            require(items.size <= 30)
            val results = items.map {
                val item = it as JsonObject
                val id = item.getValue("id") as JsonPrimitive
                val title = item.getValue("title") as JsonPrimitive
                require(id.isString && validId.matches(id.content))
                require(title.isString && title.content.length in 1..160 && title.content.none(Char::isISOControl))
                RemoteGif(id.content, title.content, (item["has_thumbnail"] as? JsonPrimitive)?.booleanOrNull == true)
            }.distinctBy(RemoteGif::id)
            val nextCursor = root["next_cursor"]?.takeUnless { it is JsonNull }?.let {
                val cursor = it as JsonPrimitive
                require(cursor.isString && cursor.content.length in 1..200 && cursor.content.none(Char::isISOControl))
                cursor.content
            }
            return RemoteGifPage(results, nextCursor)
        }
    }
}
