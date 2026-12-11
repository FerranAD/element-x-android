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
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resumeWithException

internal data class RemoteGif(val id: String, val title: String)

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
                RemoteGif(id.content, title.content)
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
