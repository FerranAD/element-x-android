/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package io.element.android.features.messages.impl.messagecomposer

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test
import java.io.IOException
import java.util.Base64

class RemoteGifCatalogueTest {
    private val endpoint = checkNotNull(RemoteGifCatalogue.parseEndpoint("https://example.org/catalogue/"))

    @Test
    fun `endpoint accepts only HTTPS without embedded credentials or query data`() {
        assertThat(RemoteGifCatalogue.parseEndpoint("http://example.org")).isNull()
        assertThat(RemoteGifCatalogue.parseEndpoint("https://user:pass@example.org")).isNull()
        assertThat(RemoteGifCatalogue.parseEndpoint("https://example.org/?token=credential")).isNull()
        assertThat(RemoteGifCatalogue.parseEndpoint("https://example.org/#fragment")).isNull()
        assertThat(endpoint.host).isEqualTo("example.org")
    }

    @Test
    fun `search encodes query and cursor and download addresses only the configured catalogue`() = runTest {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertThat(request.header("Authorization")).isNull()
            assertThat(request.header("Cookie")).isNull()
            assertThat(request.url.host).isEqualTo(endpoint.host)
            when (request.url.encodedPath) {
                "/catalogue/search" -> {
                    assertThat(request.url.queryParameter("q")).isEqualTo("cat & dog")
                    assertThat(request.url.queryParameter("cursor")).isEqualTo("a+b")
                    response(request, 200, """{"items":[{"id":"cat","title":"A cat","url":"https://other.invalid"}],"next_cursor":"next"}""")
                }
                "/catalogue/gif/cat" -> response(request, 200, "GIF89a", "image/gif")
                else -> error("Unexpected request")
            }
        }.build()
        val catalogue = RemoteGifCatalogue(client)
        val page = catalogue.search(endpoint, "cat & dog", "a+b")
        assertThat(page).isEqualTo(RemoteGifPage(listOf(RemoteGif("cat", "A cat")), "next"))
        assertThat(catalogue.download(endpoint, page.items.single()).decodeToString()).isEqualTo("GIF89a")
    }

    @Test
    fun `catalogue rejects unsafe IDs and oversized responses and reports rate limits`() = runTest {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            when (request.url.queryParameter("q")) {
                "rate" -> response(request, 429, "")
                "large" -> response(request, 200, " ".repeat(128 * 1024 + 1))
                else -> response(request, 200, """{"items":[{"id":"../private","title":"Invalid"}]}""")
            }
        }.build()
        val catalogue = RemoteGifCatalogue(client)
        assertThat(runCatching { catalogue.search(endpoint, "rate", null) }.exceptionOrNull()).isInstanceOf(GifCatalogueRateLimited::class.java)
        assertThat(runCatching { catalogue.search(endpoint, "large", null) }.exceptionOrNull()).isInstanceOf(IOException::class.java)
        assertThat(runCatching { catalogue.search(endpoint, "invalid", null) }.exceptionOrNull()).isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun `thumbnail uses its own route and rejects oversized canvases or frames`() = runTest {
        val singleFrame = Base64.getDecoder().decode("R0lGODlhAQABAIAAAAAAAP///ywAAAAAAQABAAACAUwAOw==")
        val frame = singleFrame.copyOfRange(19, singleFrame.lastIndex)
        val thumbnail = singleFrame.copyOf(singleFrame.lastIndex) + frame + byteArrayOf(0x3b)
        val invalidCanvas = thumbnail.copyOf().apply { this[7] = 1 }
        val invalidFrame = thumbnail.copyOf().apply { this[24] = 2 }
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertThat(request.url.encodedPath).startsWith("/catalogue/thumbnail/")
            val bytes = when (request.url.pathSegments.last()) {
                "canvas" -> invalidCanvas
                "frame" -> invalidFrame
                "large" -> ByteArray(256 * 1024 + 1)
                else -> thumbnail
            }
            response(request, 200, "").newBuilder().body(bytes.toResponseBody("image/gif".toMediaType())).build()
        }.build()
        val catalogue = RemoteGifCatalogue(client)
        assertThat(catalogue.thumbnail(endpoint, RemoteGif("cat", "A cat", hasThumbnail = true))).isEqualTo(thumbnail)
        for (id in listOf("canvas", "frame", "large")) {
            assertThat(runCatching { catalogue.thumbnail(endpoint, RemoteGif(id, id, hasThumbnail = true)) }.exceptionOrNull()).isNotNull()
        }
    }

    private fun response(request: Request, code: Int, text: String, type: String = "application/json"): Response = Response.Builder()
        .request(request)
        .protocol(Protocol.HTTP_1_1)
        .code(code)
        .message("Test response")
        .body(text.toResponseBody(type.toMediaType()))
        .build()
}
