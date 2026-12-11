/*
 * Copyright (c) 2025 Element Creations Ltd.
 * Copyright 2024, 2025 New Vector Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.preferences.api.store

import io.element.android.libraries.matrix.api.room.PackSticker
import kotlinx.coroutines.flow.Flow
import java.io.File

/**
 * Local, per-session user preferences, stored on the device only and never synced to the homeserver.
 *
 * Each getter returns a flow that emits the current value straight away and then again on every change.
 * The default each preference falls back to when it has never been set is given on the getter.
 */
interface SessionPreferencesStore {
    /**
     * @param enabled true to let the homeserver share this user's presence with others.
     */
    suspend fun setSharePresence(enabled: Boolean)

    /** Whether presence is shared; defaults to `true`. */
    fun isSharePresenceEnabled(): Flow<Boolean>

    /**
     * @param enabled true to send read receipts that other members can see.
     */
    suspend fun setSendPublicReadReceipts(enabled: Boolean)

    /** Whether read receipts are sent publicly rather than privately; defaults to `true`. */
    fun isSendPublicReadReceiptsEnabled(): Flow<Boolean>

    /**
     * @param enabled true to display the read receipts of other members in the timeline.
     */
    suspend fun setRenderReadReceipts(enabled: Boolean)

    /** Whether other members' read receipts are displayed; defaults to `true`. */
    fun isRenderReadReceiptsEnabled(): Flow<Boolean>

    /**
     * @param enabled true to tell other members when this user is typing.
     */
    suspend fun setSendTypingNotifications(enabled: Boolean)

    /** Whether typing notifications are sent; defaults to `true`. */
    fun isSendTypingNotificationsEnabled(): Flow<Boolean>

    /**
     * @param enabled true to display which other members are typing.
     */
    suspend fun setRenderTypingNotifications(enabled: Boolean)

    /** Whether other members' typing notifications are displayed; defaults to `true`. */
    fun isRenderTypingNotificationsEnabled(): Flow<Boolean>

    /**
     * @param skip true to remember that the user dismissed the session verification prompt.
     */
    suspend fun setSkipSessionVerification(skip: Boolean)

    /** Whether the user chose to skip verifying this session, so they are not asked again; defaults to `false`. */
    fun isSessionVerificationSkipped(): Flow<Boolean>

    /**
     * @param compress true to downscale images before uploading them.
     */
    suspend fun setOptimizeImages(compress: Boolean)

    /** Whether images are downscaled before upload; defaults to `true`. */
    fun doesOptimizeImages(): Flow<Boolean>

    /**
     * @param preset the quality and size trade-off to apply when compressing videos.
     */
    suspend fun setVideoCompressionPreset(preset: VideoCompressionPreset)

    /** The video compression preset; defaults to [VideoCompressionPreset.STANDARD], including when the stored value is unreadable. */
    fun getVideoCompressionPreset(): Flow<VideoCompressionPreset>

    suspend fun setShowFavouriteRoomsAtTop(show: Boolean)

    /** Whether favourites are displayed first. Defaults to true. */
    fun showFavouriteRoomsAtTop(): Flow<Boolean>

    suspend fun setLowPriorityRoomsExpanded(expanded: Boolean)

    /** Whether the low-priority room section is expanded, falling back to the configured default. */
    fun areLowPriorityRoomsExpanded(): Flow<Boolean>

    suspend fun setLowPrioritySectionEnabled(enabled: Boolean)
    fun isLowPrioritySectionEnabled(): Flow<Boolean>

    /** Sets the default and clears the previous expansion choice. */
    suspend fun setCollapseLowPriorityByDefault(collapse: Boolean)
    fun collapseLowPriorityByDefault(): Flow<Boolean>

    suspend fun setShowLowPriorityUnreadCount(show: Boolean)
    fun showLowPriorityUnreadCount(): Flow<Boolean>

    /** Restores the room list display defaults for this session. */
    suspend fun resetRoomOrganisation()

    /** Recently queued shared sticker media URLs, most recent first. */
    fun recentCatalogueGifs(endpoint: String): Flow<Map<String, String>>
    suspend fun recordRecentCatalogueGif(endpoint: String, id: String, title: String)
    suspend fun clearRecentCatalogueGifs(endpoint: String)

    fun favouriteCatalogueGifs(endpoint: String): Flow<Map<String, String>>
    suspend fun toggleFavouriteCatalogueGif(endpoint: String, id: String, title: String)

    suspend fun readCachedCatalogueGif(endpoint: String, id: String): ByteArray? = null
    suspend fun cacheCatalogueGif(endpoint: String, id: String, bytes: ByteArray) = Unit
    suspend fun clearCatalogueGifCache(endpoint: String) = Unit

    fun gifThumbnailAutoplay(): Flow<Boolean>
    suspend fun setGifThumbnailAutoplay(enabled: Boolean)

    fun gifCatalogueEndpoint(): Flow<String?>

    /** A non-null URL records consent for this exact catalogue. Null disables online GIFs. */
    suspend fun setGifCatalogueEndpoint(endpoint: String?)

    fun recentStickerUrls(): Flow<List<String>>
    suspend fun recordRecentSticker(url: String)
    suspend fun clearRecentStickers()

    fun favouriteStickerUrls(): Flow<List<String>>
    suspend fun toggleFavouriteSticker(url: String)

    fun personalStickerPacks(): Flow<List<PersonalStickerPack>>
    suspend fun createPersonalStickerPack(name: String, stickers: List<PackSticker> = emptyList())
    suspend fun renamePersonalStickerPack(id: String, name: String)
    suspend fun deletePersonalStickerPack(id: String)
    fun localStickerFile(reference: String): File? = null
    suspend fun saveLocalSticker(id: String, image: File, mimeType: String, description: String) {
        error("Local sticker storage unavailable")
    }

    suspend fun replaceLocalStickerImage(id: String, reference: String, image: File, mimeType: String) {
        error("Local sticker storage unavailable")
    }

    suspend fun addPersonalPackSticker(id: String, sticker: PackSticker)
    suspend fun editPersonalPackSticker(id: String, url: String, description: String, associatedEmoji: String)
    suspend fun movePersonalPackSticker(id: String, url: String, earlier: Boolean)
    suspend fun removePersonalPackSticker(id: String, url: String)

    /** Erases every preference of this session, so they all fall back to their defaults. */
    suspend fun clear()
}
