/*
 * Copyright (c) 2025 Element Creations Ltd.
 * Copyright 2024, 2025 New Vector Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.preferences.test

import io.element.android.libraries.matrix.api.room.PackSticker
import io.element.android.libraries.preferences.api.store.PersonalStickerPack
import io.element.android.libraries.preferences.api.store.SessionPreferencesStore
import io.element.android.libraries.preferences.api.store.VideoCompressionPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

class InMemorySessionPreferencesStore(
    isSharePresenceEnabled: Boolean = true,
    isSendPublicReadReceiptsEnabled: Boolean = true,
    isRenderReadReceiptsEnabled: Boolean = true,
    isSendTypingNotificationsEnabled: Boolean = true,
    isRenderTypingNotificationsEnabled: Boolean = true,
    isSessionVerificationSkipped: Boolean = false,
    doesCompressMedia: Boolean = true,
    videoCompressionPreset: VideoCompressionPreset = VideoCompressionPreset.STANDARD,
) : SessionPreferencesStore {
    private val isSharePresenceEnabled = MutableStateFlow(isSharePresenceEnabled)
    private val isSendPublicReadReceiptsEnabled = MutableStateFlow(isSendPublicReadReceiptsEnabled)
    private val isRenderReadReceiptsEnabled = MutableStateFlow(isRenderReadReceiptsEnabled)
    private val isSendTypingNotificationsEnabled = MutableStateFlow(isSendTypingNotificationsEnabled)
    private val isRenderTypingNotificationsEnabled = MutableStateFlow(isRenderTypingNotificationsEnabled)
    private val isSessionVerificationSkipped = MutableStateFlow(isSessionVerificationSkipped)
    private val doesCompressMedia = MutableStateFlow(doesCompressMedia)
    private val videoCompressionPreset = MutableStateFlow(videoCompressionPreset)
    private val showFavouriteRoomsAtTop = MutableStateFlow(true)
    private val lowPrioritySectionEnabled = MutableStateFlow(true)
    private val collapseLowPriorityByDefault = MutableStateFlow(true)
    private val showLowPriorityUnreadCount = MutableStateFlow(true)
    private val lowPriorityRoomsExpanded = MutableStateFlow(false)
    private val personalPacks = MutableStateFlow(emptyList<PersonalStickerPack>())
    private val gifThumbnailAutoplay = MutableStateFlow(true)
    private val recentCatalogueGifs = MutableStateFlow(emptyMap<String, String>())
    private val favouriteCatalogueGifs = MutableStateFlow(emptyMap<String, String>())
    private val gifCatalogueEndpoint = MutableStateFlow<String?>(null)
    private val favouriteStickerUrls = MutableStateFlow(emptyList<String>())
    private val recentStickerUrls = MutableStateFlow(emptyList<String>())
    var clearCallCount = 0
        private set

    override suspend fun setSharePresence(enabled: Boolean) {
        isSharePresenceEnabled.tryEmit(enabled)
    }

    override fun isSharePresenceEnabled(): Flow<Boolean> = isSharePresenceEnabled

    override suspend fun setSendPublicReadReceipts(enabled: Boolean) {
        isSendPublicReadReceiptsEnabled.tryEmit(enabled)
    }

    override fun isSendPublicReadReceiptsEnabled(): Flow<Boolean> = isSendPublicReadReceiptsEnabled

    override suspend fun setRenderReadReceipts(enabled: Boolean) {
        isRenderReadReceiptsEnabled.tryEmit(enabled)
    }

    override fun isRenderReadReceiptsEnabled(): Flow<Boolean> = isRenderReadReceiptsEnabled

    override suspend fun setSendTypingNotifications(enabled: Boolean) {
        isSendTypingNotificationsEnabled.tryEmit(enabled)
    }

    override fun isSendTypingNotificationsEnabled(): Flow<Boolean> = isSendTypingNotificationsEnabled

    override suspend fun setRenderTypingNotifications(enabled: Boolean) {
        isRenderTypingNotificationsEnabled.tryEmit(enabled)
    }

    override fun isRenderTypingNotificationsEnabled(): Flow<Boolean> = isRenderTypingNotificationsEnabled

    override suspend fun setSkipSessionVerification(skip: Boolean) {
        isSessionVerificationSkipped.tryEmit(skip)
    }

    override fun isSessionVerificationSkipped(): Flow<Boolean> {
        return isSessionVerificationSkipped
    }

    override suspend fun setOptimizeImages(compress: Boolean) = doesCompressMedia.emit(compress)

    override fun doesOptimizeImages(): Flow<Boolean> = doesCompressMedia

    override suspend fun setVideoCompressionPreset(preset: VideoCompressionPreset) {
        videoCompressionPreset.value = preset
    }

    override fun getVideoCompressionPreset(): Flow<VideoCompressionPreset> {
        return videoCompressionPreset
    }

    override suspend fun setShowFavouriteRoomsAtTop(show: Boolean) {
        showFavouriteRoomsAtTop.value = show
    }

    override fun showFavouriteRoomsAtTop(): Flow<Boolean> = showFavouriteRoomsAtTop

    override suspend fun setLowPriorityRoomsExpanded(expanded: Boolean) {
        lowPriorityRoomsExpanded.value = expanded
    }

    override fun areLowPriorityRoomsExpanded(): Flow<Boolean> = lowPriorityRoomsExpanded

    override suspend fun setLowPrioritySectionEnabled(enabled: Boolean) {
        lowPrioritySectionEnabled.value = enabled
    }

    override fun isLowPrioritySectionEnabled(): Flow<Boolean> = lowPrioritySectionEnabled

    override suspend fun setCollapseLowPriorityByDefault(collapse: Boolean) {
        collapseLowPriorityByDefault.value = collapse
        lowPriorityRoomsExpanded.value = !collapse
    }

    override fun collapseLowPriorityByDefault(): Flow<Boolean> = collapseLowPriorityByDefault

    override suspend fun setShowLowPriorityUnreadCount(show: Boolean) {
        showLowPriorityUnreadCount.value = show
    }

    override fun showLowPriorityUnreadCount(): Flow<Boolean> = showLowPriorityUnreadCount

    override suspend fun resetRoomOrganisation() {
        setShowFavouriteRoomsAtTop(true)
        setLowPrioritySectionEnabled(true)
        setCollapseLowPriorityByDefault(true)
        setShowLowPriorityUnreadCount(true)
    }

    override fun gifThumbnailAutoplay(): Flow<Boolean> = gifThumbnailAutoplay

    override suspend fun setGifThumbnailAutoplay(enabled: Boolean) {
        gifThumbnailAutoplay.value = enabled
    }

    override fun recentCatalogueGifs(endpoint: String): Flow<Map<String, String>> = recentCatalogueGifs

    override suspend fun recordRecentCatalogueGif(endpoint: String, id: String, title: String) {
        if (gifCatalogueEndpoint.value == endpoint) {
            recentCatalogueGifs.update { mapOf(id to title) + (it - id) }
        }
    }

    override suspend fun clearRecentCatalogueGifs(endpoint: String) {
        if (gifCatalogueEndpoint.value == endpoint) recentCatalogueGifs.value = emptyMap()
    }

    override fun favouriteCatalogueGifs(endpoint: String): Flow<Map<String, String>> = favouriteCatalogueGifs

    override suspend fun toggleFavouriteCatalogueGif(endpoint: String, id: String, title: String) {
        if (gifCatalogueEndpoint.value == endpoint) {
            favouriteCatalogueGifs.update { if (id in it) it - id else it + (id to title) }
        }
    }

    override fun gifCatalogueEndpoint(): Flow<String?> = gifCatalogueEndpoint

    override suspend fun setGifCatalogueEndpoint(endpoint: String?) {
        if (gifCatalogueEndpoint.value != endpoint) {
            favouriteCatalogueGifs.value = emptyMap()
            recentCatalogueGifs.value = emptyMap()
        }
        gifCatalogueEndpoint.value = endpoint
    }

    override fun recentStickerUrls(): Flow<List<String>> = recentStickerUrls

    override suspend fun recordRecentSticker(url: String) {
        if (url.length > 1024 || url.any { it == '\n' || it == '\r' }) return
        recentStickerUrls.update { (listOf(url) + it.filterNot { previous -> previous == url }).take(24) }
    }

    override suspend fun clearRecentStickers() {
        recentStickerUrls.value = emptyList()
    }

    override fun favouriteStickerUrls(): Flow<List<String>> = favouriteStickerUrls

    override suspend fun toggleFavouriteSticker(url: String) {
        if (url.length > 1024 || url.any { it == '\n' || it == '\r' }) return
        favouriteStickerUrls.update { favourites ->
            if (url in favourites) favourites - url else (listOf(url) + favourites).take(100)
        }
    }

    override fun personalStickerPacks(): Flow<List<PersonalStickerPack>> = personalPacks

    override suspend fun createPersonalStickerPack(name: String, stickers: List<PackSticker>) {
        val pack = PersonalStickerPack(java.util.UUID.randomUUID().toString(), name.trim(), stickers.distinctBy(PackSticker::url))
        personalPacks.update { it + pack }
    }

    override suspend fun renamePersonalStickerPack(id: String, name: String) {
        personalPacks.update { packs -> packs.map { if (it.id == id) it.copy(name = name.trim()) else it } }
    }

    override suspend fun deletePersonalStickerPack(id: String) {
        personalPacks.update { packs -> packs.filterNot { it.id == id } }
    }

    override suspend fun addPersonalPackSticker(id: String, sticker: PackSticker) {
        personalPacks.update { packs ->
            packs.map { if (it.id == id) it.copy(stickers = (it.stickers + sticker).distinctBy(PackSticker::url)) else it }
        }
    }

    override suspend fun editPersonalPackSticker(id: String, url: String, description: String, associatedEmoji: String) {
        personalPacks.update { packs -> packs.map { if (it.id == id) it.editSticker(url, description, associatedEmoji) else it } }
    }

    override suspend fun movePersonalPackSticker(id: String, url: String, earlier: Boolean) {
        personalPacks.update { packs -> packs.map { if (it.id == id) it.moveSticker(url, earlier) else it } }
    }

    override suspend fun removePersonalPackSticker(id: String, url: String) {
        personalPacks.update { packs ->
            packs.map { if (it.id == id) it.copy(stickers = it.stickers.filterNot { sticker -> sticker.url == url }) else it }
        }
    }

    override suspend fun clear() {
        gifThumbnailAutoplay.value = true
        setGifCatalogueEndpoint(null)
        personalPacks.value = emptyList()
        favouriteStickerUrls.value = emptyList()
        clearRecentStickers()
        resetRoomOrganisation()
        clearCallCount++
        isSendPublicReadReceiptsEnabled.tryEmit(true)
    }
}
