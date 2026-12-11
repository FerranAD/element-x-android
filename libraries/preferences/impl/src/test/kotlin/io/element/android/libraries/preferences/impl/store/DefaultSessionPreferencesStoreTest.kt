/*
 * Copyright (c) 2026 Element Creations Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.preferences.impl.store

import android.content.Context
import com.google.common.truth.Truth.assertThat
import io.element.android.libraries.matrix.api.core.UserId
import io.element.android.libraries.matrix.api.media.ImageInfo
import io.element.android.libraries.matrix.api.room.PackSticker
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DefaultSessionPreferencesStoreTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `GIF catalogue consent and autoplay survive reopening and stay isolated by account and homeserver`() = runTest {
        val filesDir = temporaryFolder.newFolder()
        val context = mockk<Context>()
        every { context.applicationContext } returns context
        every { context.filesDir } returns filesDir
        every { context.noBackupFilesDir } returns filesDir
        val alice = UserId("@alice:example.org")
        every { context.cacheDir } returns filesDir
        val endpoint = "https://catalogue.example.org/gifs"
        val bytes = byteArrayOf(1, 2, 3)
        val firstJob = Job()
        try {
            val store = DefaultSessionPreferencesStore(context, alice, CoroutineScope(firstJob + Dispatchers.IO))
            assertThat(store.gifCatalogueEndpoint().first()).isNull()
            store.setGifCatalogueEndpoint(endpoint)
            assertThat(store.gifThumbnailAutoplay().first()).isTrue()
            store.setGifThumbnailAutoplay(false)
            store.cacheCatalogueGif(endpoint, "cat", bytes)
            store.toggleFavouriteCatalogueGif(endpoint, "cat", "A cat")
            store.recordRecentCatalogueGif(endpoint, "cat", "A cat")
            store.recordRecentCatalogueGif(endpoint, "dog", "A dog")
            store.recordRecentCatalogueGif(endpoint, "cat", "Another cat")
        } finally {
            firstJob.cancelAndJoin()
        }

        val secondJob = Job()
        try {
            val scope = CoroutineScope(secondJob + Dispatchers.IO)
            val reopened = DefaultSessionPreferencesStore(context, alice, scope)
            val other = DefaultSessionPreferencesStore(context, UserId("@alice:example.net"), scope)
            assertThat(reopened.gifCatalogueEndpoint().first()).isEqualTo(endpoint)
            assertThat(other.gifCatalogueEndpoint().first()).isNull()
            assertThat(reopened.gifThumbnailAutoplay().first()).isFalse()
            assertThat(other.gifThumbnailAutoplay().first()).isTrue()
            assertThat(reopened.favouriteCatalogueGifs(endpoint).first()).containsExactly("cat", "A cat")
            assertThat(other.favouriteCatalogueGifs(endpoint).first()).isEmpty()
            assertThat(reopened.recentCatalogueGifs(endpoint).first()).containsExactly("cat", "Another cat", "dog", "A dog").inOrder()
            assertThat(other.recentCatalogueGifs(endpoint).first()).isEmpty()
            other.setGifCatalogueEndpoint(endpoint)
            assertThat(other.readCachedCatalogueGif(endpoint, "cat")).isNull()
            assertThat(reopened.readCachedCatalogueGif(endpoint, "cat")).isEqualTo(bytes)
            reopened.clearCatalogueGifCache(endpoint)
            assertThat(reopened.readCachedCatalogueGif(endpoint, "cat")).isNull()
            reopened.cacheCatalogueGif(endpoint, "cat", bytes)
            reopened.clearRecentCatalogueGifs(endpoint)
            assertThat(reopened.recentCatalogueGifs(endpoint).first()).isEmpty()
            assertThat(reopened.favouriteCatalogueGifs("https://elsewhere.example.org").first()).isEmpty()
            reopened.toggleFavouriteCatalogueGif(endpoint, "cat", "A cat")
            assertThat(reopened.favouriteCatalogueGifs(endpoint).first()).isEmpty()
            reopened.toggleFavouriteCatalogueGif(endpoint, "dog", "A dog")
            reopened.setGifCatalogueEndpoint(null)
            reopened.toggleFavouriteCatalogueGif(endpoint, "stale", "Stale result")
            reopened.setGifCatalogueEndpoint(endpoint)
            assertThat(reopened.favouriteCatalogueGifs(endpoint).first()).isEmpty()
            assertThat(reopened.readCachedCatalogueGif(endpoint, "cat")).isNull()
            reopened.setGifCatalogueEndpoint(null)
            assertThat(reopened.gifCatalogueEndpoint().first()).isNull()
        } finally {
            secondJob.cancelAndJoin()
        }
    }

    @Test
    fun `sticker history and personal packs survive reopening and stay isolated by account`() = runTest {
        val filesDir = temporaryFolder.newFolder()
        val context = mockk<Context>()
        every { context.applicationContext } returns context
        every { context.filesDir } returns filesDir
        every { context.noBackupFilesDir } returns filesDir
        val alice = UserId("@alice:example.org")
        val bob = UserId("@bob:example.net")
        val sticker = "mxc://example.org/sticker"

        val packSticker = PackSticker(
            shortcode = "wave",
            body = "A wave",
            url = sticker,
            info = ImageInfo(32, 64, "image/gif", 100, null, null, null),
        )
        val otherSticker = packSticker.copy(url = "mxc://example.org/other")
        val describedSticker = otherSticker.copy(body = "A friendly wave", associatedEmoji = "👋")
        val source = temporaryFolder.newFile().apply { writeText("validated test image bytes") }
        val firstJob = Job()
        try {
            val store = DefaultSessionPreferencesStore(context, alice, CoroutineScope(firstJob + Dispatchers.IO))
            store.recordRecentSticker(sticker)
            store.toggleFavouriteSticker(sticker)
            store.createPersonalStickerPack("  First name  ")
            val pack = store.personalStickerPacks().first().single()
            assertThat(pack.name).isEqualTo("First name")
            store.addPersonalPackSticker(pack.id, packSticker)
            store.addPersonalPackSticker(pack.id, packSticker)
            store.addPersonalPackSticker(pack.id, otherSticker)
            store.movePersonalPackSticker(pack.id, otherSticker.url, earlier = true)
            store.movePersonalPackSticker(pack.id, otherSticker.url, earlier = true)
            store.movePersonalPackSticker(pack.id, "mxc://example.org/missing", earlier = false)
            store.editPersonalPackSticker(pack.id, otherSticker.url, "  A friendly wave  ", " 👋 ")
            store.renamePersonalStickerPack(pack.id, "Renamed pack")
            assertThat(store.personalStickerPacks().first()).containsExactly(pack.copy(name = "Renamed pack", stickers = listOf(describedSticker, packSticker)))
            store.createPersonalStickerPack("Local images")
            val localPack = store.personalStickerPacks().first().first { it.name == "Local images" }
            store.saveLocalSticker(localPack.id, source, "image/png", "Local image")
        } finally {
            firstJob.cancelAndJoin()
        }

        val secondJob = Job()
        try {
            val scope = CoroutineScope(secondJob + Dispatchers.IO)
            val reopened = DefaultSessionPreferencesStore(context, alice, scope)
            val other = DefaultSessionPreferencesStore(context, bob, scope)
            assertThat(reopened.recentStickerUrls().first()).containsExactly(sticker)
            assertThat(reopened.favouriteStickerUrls().first()).containsExactly(sticker)
            assertThat(other.recentStickerUrls().first()).isEmpty()
            assertThat(other.favouriteStickerUrls().first()).isEmpty()
            assertThat(other.personalStickerPacks().first()).isEmpty()
            val localPack = reopened.personalStickerPacks().first().first { it.name == "Local images" }
            val localSticker = localPack.stickers.single()
            val localFile = checkNotNull(reopened.localStickerFile(localSticker.url))
            assertThat(localFile.readBytes()).isEqualTo(source.readBytes())
            assertThat(other.localStickerFile(localSticker.url)?.exists()).isFalse()
            assertThat(reopened.localStickerFile("local-sticker:../secret.png")).isNull()
            reopened.editPersonalPackSticker(localPack.id, localSticker.url, "Local sticker description", "👋")
            reopened.addPersonalPackSticker(localPack.id, packSticker)
            reopened.toggleFavouriteSticker(localSticker.url)
            reopened.recordRecentSticker(localSticker.url)
            val editedImage = temporaryFolder.newFile().apply { writeText("edited test image bytes") }
            reopened.replaceLocalStickerImage(localPack.id, localSticker.url, editedImage, "image/png")
            val updatedStickers = reopened.personalStickerPacks().first().first { it.id == localPack.id }.stickers
            val updatedSticker = updatedStickers.first()
            assertThat(updatedSticker.url).isNotEqualTo(localSticker.url)
            assertThat(reopened.favouriteStickerUrls().first()).containsExactly(updatedSticker.url, sticker).inOrder()
            assertThat(reopened.recentStickerUrls().first()).containsExactly(updatedSticker.url, sticker).inOrder()
            assertThat(updatedStickers).containsExactly(
                localSticker.copy(url = updatedSticker.url, body = "Local sticker description", associatedEmoji = "👋"),
                packSticker,
            ).inOrder()
            assertThat(localFile.exists()).isFalse()
            val updatedFile = checkNotNull(reopened.localStickerFile(updatedSticker.url))
            assertThat(updatedFile.readBytes()).isEqualTo(editedImage.readBytes())
            reopened.removePersonalPackSticker(localPack.id, updatedSticker.url)
            assertThat(updatedFile.exists()).isFalse()
            reopened.toggleFavouriteSticker(updatedSticker.url)
            reopened.recordRecentSticker(updatedSticker.url)
            assertThat(reopened.favouriteStickerUrls().first()).containsExactly(sticker)
            assertThat(reopened.recentStickerUrls().first()).containsExactly(sticker)
            reopened.saveLocalSticker(localPack.id, editedImage, "image/png", "Sticker to delete with the pack")
            val localReference = reopened.personalStickerPacks().first().first { it.id == localPack.id }.stickers.last().url
            reopened.toggleFavouriteSticker(localReference)
            reopened.deletePersonalStickerPack(localPack.id)
            assertThat(reopened.favouriteStickerUrls().first()).containsExactly(sticker)
            val pack = reopened.personalStickerPacks().first().single()
            assertThat(pack.name).isEqualTo("Renamed pack")
            assertThat(pack.stickers).containsExactly(describedSticker, packSticker).inOrder()
            reopened.movePersonalPackSticker(pack.id, otherSticker.url, earlier = false)
            assertThat(reopened.personalStickerPacks().first().single().stickers).containsExactly(packSticker, describedSticker).inOrder()
            reopened.removePersonalPackSticker(pack.id, otherSticker.url)
            reopened.removePersonalPackSticker(pack.id, sticker)
            assertThat(reopened.personalStickerPacks().first().single().stickers).isEmpty()
            reopened.deletePersonalStickerPack(pack.id)
            assertThat(reopened.personalStickerPacks().first()).isEmpty()
        } finally {
            secondJob.cancelAndJoin()
        }
    }
}
