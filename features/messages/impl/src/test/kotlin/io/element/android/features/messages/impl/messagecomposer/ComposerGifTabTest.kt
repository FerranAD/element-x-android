/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

@file:OptIn(ExperimentalTestApi::class)

package io.element.android.features.messages.impl.messagecomposer

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.google.common.truth.Truth.assertThat
import io.element.android.features.messages.impl.attachments.CatalogueGifReference
import io.element.android.libraries.designsystem.preview.ElementPreview
import io.element.android.tests.testutils.robolectric.RobolectricTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test
import java.io.IOException
import java.util.Base64
import java.util.concurrent.atomic.AtomicInteger

class ComposerGifTabTest : RobolectricTest() {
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
