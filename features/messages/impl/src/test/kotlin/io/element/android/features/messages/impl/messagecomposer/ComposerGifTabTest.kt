/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

@file:OptIn(ExperimentalTestApi::class)

package io.element.android.features.messages.impl.messagecomposer

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import com.google.common.truth.Truth.assertThat
import io.element.android.features.messages.impl.attachments.CatalogueGifReference
import io.element.android.libraries.designsystem.preview.ElementPreview
import io.element.android.tests.testutils.robolectric.RobolectricTest
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test
import java.io.IOException
import java.util.Base64
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class ComposerGifTabTest : RobolectricTest() {
    @Test
    fun `changing the query cancels the pending search and shows only the new results`() = runComposeUiTest {
        val oldSearchStarted = AtomicBoolean()
        val oldSearchCancelled = AtomicBoolean()
        val releaseOldSearch = CountDownLatch(1)
        val client = OkHttpClient.Builder()
            .eventListener(object : EventListener() {
                override fun canceled(call: Call) {
                    if (call.request().url.queryParameter("q") == "old") oldSearchCancelled.set(true)
                }
            })
            .addInterceptor { chain ->
                val request = chain.request()
                val body = when (request.url.queryParameter("q")) {
                    "old" -> {
                        oldSearchStarted.set(true)
                        if (!releaseOldSearch.await(15, TimeUnit.SECONDS)) throw IOException("Test search timed out")
                        """{"items":[{"id":"stale","title":"Stale GIF"}]}"""
                    }
                    "new" -> """{"items":[{"id":"current","title":"Current GIF"}]}"""
                    else -> """{"items":[]}"""
                }
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
        val catalogue = RemoteGifCatalogue(client)
        setContent {
            ElementPreview {
                ComposerGifTab(
                    enabledEndpoint = "https://example.org/catalogue/",
                    eventSink = {},
                    catalogue = catalogue,
                )
            }
        }

        try {
            onNode(hasSetTextAction()).performTextReplacement("old")
            waitUntil(timeoutMillis = 5_000) { oldSearchStarted.get() }
            onNode(hasSetTextAction()).performTextReplacement("new")
            waitUntil(timeoutMillis = 5_000) { oldSearchCancelled.get() }
            releaseOldSearch.countDown()
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Current GIF").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("Stale GIF").assertDoesNotExist()
        } finally {
            releaseOldSearch.countDown()
        }
    }

    @Test
    fun `pagination stops at a repeated cursor and keeps loaded results when switching sections`() = runComposeUiTest {
        val requests = AtomicInteger()
        val catalogue = RemoteGifCatalogue(
            OkHttpClient.Builder().addInterceptor { chain ->
                val request = chain.request()
                requests.incrementAndGet()
                val body = when (request.url.queryParameter("cursor")) {
                    null -> """{"items":[{"id":"first","title":"First GIF"}],"next_cursor":"page-a"}"""
                    "page-a" -> """{"items":[{"id":"second","title":"Second GIF"}],"next_cursor":"page-b"}"""
                    "page-b" -> """{"items":[{"id":"third","title":"Third GIF"}],"next_cursor":"page-a"}"""
                    else -> error("Unexpected cursor")
                }
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }.build()
        )
        setContent {
            ElementPreview {
                ComposerGifTab(
                    enabledEndpoint = "https://example.org/catalogue/",
                    eventSink = {},
                    catalogue = catalogue,
                )
            }
        }

        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("First GIF").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Load more").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Second GIF").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Load more").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Third GIF").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Load more").assertDoesNotExist()

        onNodeWithText("Favourite GIFs").performClick()
        onNodeWithText("Show catalogue").performClick()
        onNodeWithText("Third GIF").assertExists()
        onNodeWithText("Load more").assertDoesNotExist()
        runOnIdle { assertThat(requests.get()).isEqualTo(3) }
    }

    @Test
    fun `favourites preview a cached original and report an offline cache miss`() = runComposeUiTest {
        val endpoint = "https://example.org/catalogue/"
        val cachedOriginal = Base64.getDecoder().decode("R0lGODlhAQABAIAAAAAAAP///ywAAAAAAQABAAACAUwAOw==")
        val mediaRequests = AtomicInteger()
        val catalogue = RemoteGifCatalogue(
            OkHttpClient.Builder().addInterceptor { chain ->
                val request = chain.request()
                if (request.url.encodedPath != "/catalogue/search") {
                    mediaRequests.incrementAndGet()
                    throw IOException("Catalogue unavailable")
                }
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("""{"items":[]}""".toResponseBody("application/json".toMediaType()))
                    .build()
            }.build()
        )
        val events = mutableListOf<MessageComposerEvent>()
        setContent {
            ElementPreview {
                ComposerGifTab(
                    enabledEndpoint = endpoint,
                    eventSink = { events.add(it) },
                    favourites = linkedMapOf("cached" to "Cached GIF", "missing" to "Uncached GIF"),
                    readCachedGif = { requestedEndpoint, id ->
                        assertThat(requestedEndpoint).isEqualTo(endpoint)
                        cachedOriginal.takeIf { id == "cached" }
                    },
                    catalogue = catalogue,
                )
            }
        }

        onNodeWithText("Favourite GIFs").performClick()
        onNodeWithText("Cached GIF").performClick()
        runOnIdle {
            val preview = events.single() as MessageComposerEvent.PreviewRemoteGif
            assertThat(preview.reference).isEqualTo(CatalogueGifReference(endpoint, "cached", "Cached GIF"))
            assertThat(preview.bytes).isEqualTo(cachedOriginal)
            assertThat(mediaRequests.get()).isEqualTo(0)
        }

        onNodeWithText("Uncached GIF").performClick()
        val error = "Couldn’t load GIFs. Check your connection and catalogue address."
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(error).fetchSemanticsNodes().isNotEmpty() }
        runOnIdle {
            assertThat(mediaRequests.get()).isEqualTo(1)
            assertThat(events).hasSize(1)
        }
    }
}
