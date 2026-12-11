/*
 * Copyright (c) 2025 Element Creations Ltd.
 * Copyright 2024, 2025 New Vector Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.preferences.impl.store

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import io.element.android.libraries.androidutils.file.safeDelete
import io.element.android.libraries.androidutils.hash.hash
import io.element.android.libraries.core.data.tryOrNull
import io.element.android.libraries.di.annotations.SessionCoroutineScope
import io.element.android.libraries.matrix.api.core.SessionId
import io.element.android.libraries.matrix.api.room.PackSticker
import io.element.android.libraries.preferences.api.store.PersonalStickerPack
import io.element.android.libraries.preferences.api.store.SessionPreferencesStore
import io.element.android.libraries.preferences.api.store.VideoCompressionPreset
import io.element.android.libraries.preferences.api.store.localStickerFileName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

class DefaultSessionPreferencesStore(
    context: Context,
    sessionId: SessionId,
    @SessionCoroutineScope sessionCoroutineScope: CoroutineScope,
) : SessionPreferencesStore {
    companion object {
        private const val MAX_CACHED_GIF_BYTES = 8 * 1024 * 1024
        private const val GIF_CACHE_BYTES = 32 * 1024 * 1024

        fun storeFile(context: Context, sessionId: SessionId): File {
            val hashedUserId = sessionId.value.hash().take(16)
            return context.preferencesDataStoreFile("session_${hashedUserId}_preferences")
        }
    }

    private val sharePresenceKey = booleanPreferencesKey("sharePresence")
    private val sendPublicReadReceiptsKey = booleanPreferencesKey("sendPublicReadReceipts")
    private val renderReadReceiptsKey = booleanPreferencesKey("renderReadReceipts")
    private val sendTypingNotificationsKey = booleanPreferencesKey("sendTypingNotifications")
    private val renderTypingNotificationsKey = booleanPreferencesKey("renderTypingNotifications")
    private val skipSessionVerification = booleanPreferencesKey("skipSessionVerification")
    private val compressImages = booleanPreferencesKey("compressMedia")
    private val showFavouriteRoomsAtTop = booleanPreferencesKey("showFavouriteRoomsAtTop")
    private val lowPrioritySectionEnabled = booleanPreferencesKey("lowPrioritySectionEnabled")
    private val collapseLowPriorityByDefault = booleanPreferencesKey("collapseLowPriorityByDefault")
    private val showLowPriorityUnreadCount = booleanPreferencesKey("showLowPriorityUnreadCount")
    private val lowPriorityRoomsExpanded = booleanPreferencesKey("lowPriorityRoomsExpanded")
    private val personalStickerPacks = stringSetPreferencesKey("personalStickerPacks")
    private val gifThumbnailAutoplay = booleanPreferencesKey("gifThumbnailAutoplay")
    private val recentCatalogueGifs = stringPreferencesKey("recentCatalogueGifs")
    private val favouriteCatalogueGifs = stringPreferencesKey("favouriteCatalogueGifs")
    private val gifCatalogueEndpoint = stringPreferencesKey("gifCatalogueEndpoint")
    private val favouriteStickerUrls = stringPreferencesKey("favouriteStickerUrls")
    private val recentStickerUrls = stringPreferencesKey("recentStickerUrls")
    private val compressMediaPreset = stringPreferencesKey("compressMediaPreset")

    private val dataStoreFile = storeFile(context, sessionId)
    private val gifCacheDirectory by lazy { File(context.cacheDir, "catalogue-gifs/${dataStoreFile.name}") }
    private val localStickerDirectory by lazy { File(context.noBackupFilesDir, "stickers/${dataStoreFile.name}") }
    private val store = PreferenceDataStoreFactory.create(
        scope = sessionCoroutineScope,
        migrations = listOf(
            SessionPreferencesStoreMigration(
                sharePresenceKey,
                sendPublicReadReceiptsKey,
            )
        ),
    ) { dataStoreFile }

    override suspend fun setSharePresence(enabled: Boolean) {
        update(sharePresenceKey, enabled)
        // Also update all the other settings
        setSendPublicReadReceipts(enabled)
        setRenderReadReceipts(enabled)
        setSendTypingNotifications(enabled)
        setRenderTypingNotifications(enabled)
    }

    override fun isSharePresenceEnabled(): Flow<Boolean> {
        return get(sharePresenceKey) { true }
    }

    override suspend fun setSendPublicReadReceipts(enabled: Boolean) = update(sendPublicReadReceiptsKey, enabled)
    override fun isSendPublicReadReceiptsEnabled(): Flow<Boolean> = get(sendPublicReadReceiptsKey) { true }

    override suspend fun setRenderReadReceipts(enabled: Boolean) = update(renderReadReceiptsKey, enabled)
    override fun isRenderReadReceiptsEnabled(): Flow<Boolean> = get(renderReadReceiptsKey) { true }

    override suspend fun setSendTypingNotifications(enabled: Boolean) = update(sendTypingNotificationsKey, enabled)
    override fun isSendTypingNotificationsEnabled(): Flow<Boolean> = get(sendTypingNotificationsKey) { true }

    override suspend fun setRenderTypingNotifications(enabled: Boolean) = update(renderTypingNotificationsKey, enabled)
    override fun isRenderTypingNotificationsEnabled(): Flow<Boolean> = get(renderTypingNotificationsKey) { true }

    override suspend fun setSkipSessionVerification(skip: Boolean) = update(skipSessionVerification, skip)
    override fun isSessionVerificationSkipped(): Flow<Boolean> = get(skipSessionVerification) { false }

    override suspend fun setOptimizeImages(compress: Boolean) = update(compressImages, compress)
    override fun doesOptimizeImages(): Flow<Boolean> = get(compressImages) { true }

    override suspend fun setVideoCompressionPreset(preset: VideoCompressionPreset) = update(compressMediaPreset, preset.name)
    override fun getVideoCompressionPreset(): Flow<VideoCompressionPreset> = get(compressMediaPreset) { VideoCompressionPreset.STANDARD.name }
        .map { tryOrNull { VideoCompressionPreset.valueOf(it) } ?: VideoCompressionPreset.STANDARD }

    override suspend fun setShowFavouriteRoomsAtTop(show: Boolean) = update(showFavouriteRoomsAtTop, show)
    override fun showFavouriteRoomsAtTop(): Flow<Boolean> = get(showFavouriteRoomsAtTop) { true }

    override suspend fun setLowPriorityRoomsExpanded(expanded: Boolean) = update(lowPriorityRoomsExpanded, expanded)
    override fun areLowPriorityRoomsExpanded(): Flow<Boolean> = store.data.map { prefs ->
        prefs[lowPriorityRoomsExpanded] ?: !(prefs[collapseLowPriorityByDefault] ?: true)
    }

    override suspend fun setLowPrioritySectionEnabled(enabled: Boolean) = update(lowPrioritySectionEnabled, enabled)
    override fun isLowPrioritySectionEnabled(): Flow<Boolean> = get(lowPrioritySectionEnabled) { true }

    override suspend fun setCollapseLowPriorityByDefault(collapse: Boolean) {
        store.edit { prefs ->
            prefs[collapseLowPriorityByDefault] = collapse
            prefs.remove(lowPriorityRoomsExpanded)
        }
    }

    override fun collapseLowPriorityByDefault(): Flow<Boolean> = get(collapseLowPriorityByDefault) { true }

    override suspend fun setShowLowPriorityUnreadCount(show: Boolean) = update(showLowPriorityUnreadCount, show)
    override fun showLowPriorityUnreadCount(): Flow<Boolean> = get(showLowPriorityUnreadCount) { true }

    override suspend fun resetRoomOrganisation() {
        store.edit { prefs ->
            prefs.remove(showFavouriteRoomsAtTop)
            prefs.remove(lowPrioritySectionEnabled)
            prefs.remove(collapseLowPriorityByDefault)
            prefs.remove(lowPriorityRoomsExpanded)
            prefs.remove(showLowPriorityUnreadCount)
        }
    }

    override fun recentCatalogueGifs(endpoint: String): Flow<Map<String, String>> = store.data.map { preferences ->
        if (preferences[gifCatalogueEndpoint] == endpoint) preferences[recentCatalogueGifs].toGifEntries() else emptyMap()
    }

    override suspend fun recordRecentCatalogueGif(endpoint: String, id: String, title: String) {
        require(id.matches(Regex("[A-Za-z0-9_-]{1,80}")) && title.length in 1..160 && title.none(Char::isISOControl))
        store.edit { preferences ->
            if (preferences[gifCatalogueEndpoint] != endpoint) return@edit
            val previous = preferences[recentCatalogueGifs].toGifEntries()
            preferences[recentCatalogueGifs] = (mapOf(id to title) + (previous - id)).entries.take(24)
                .joinToString("\n") { (gifId, name) -> "$gifId\t$name" }
        }
    }

    override suspend fun clearRecentCatalogueGifs(endpoint: String) {
        store.edit { preferences ->
            if (preferences[gifCatalogueEndpoint] == endpoint) preferences.remove(recentCatalogueGifs)
        }
    }

    override fun favouriteCatalogueGifs(endpoint: String): Flow<Map<String, String>> = store.data.map { preferences ->
        if (preferences[gifCatalogueEndpoint] == endpoint) preferences[favouriteCatalogueGifs].toGifEntries() else emptyMap()
    }

    override suspend fun toggleFavouriteCatalogueGif(endpoint: String, id: String, title: String) {
        require(id.matches(Regex("[A-Za-z0-9_-]{1,80}")) && title.length in 1..160 && title.none(Char::isISOControl))
        store.edit { preferences ->
            if (preferences[gifCatalogueEndpoint] != endpoint) return@edit
            val previous = preferences[favouriteCatalogueGifs].toGifEntries()
            val updated = if (id in previous) previous - id else previous + (id to title)
            preferences[favouriteCatalogueGifs] = updated.entries.toList().takeLast(50).joinToString("\n") { (id, title) -> "$id\t$title" }
        }
    }

    private fun String?.toGifEntries(): Map<String, String> =
        this?.lineSequence()?.filter { '\t' in it }?.associate { it.substringBefore('\t') to it.substringAfter('\t') }.orEmpty()

    override suspend fun readCachedCatalogueGif(endpoint: String, id: String): ByteArray? = withContext(Dispatchers.IO) {
        var bytes: ByteArray? = null
        store.edit { preferences ->
            if (preferences[gifCatalogueEndpoint] != endpoint) return@edit
            val file = cachedGifFile(endpoint, id)
            if (file.length() in 1..MAX_CACHED_GIF_BYTES) {
                try {
                    bytes = file.readBytes()
                    file.setLastModified(System.currentTimeMillis())
                } catch (_: IOException) {
                    // Android may reclaim cache files at any time.
                }
            }
        }
        bytes
    }

    override suspend fun cacheCatalogueGif(endpoint: String, id: String, bytes: ByteArray) {
        if (bytes.size !in 1..MAX_CACHED_GIF_BYTES) return
        withContext(Dispatchers.IO) {
            store.edit { preferences ->
                if (preferences[gifCatalogueEndpoint] != endpoint) return@edit
                val file = cachedGifFile(endpoint, id)
                if (file.exists()) return@edit
                gifCacheDirectory.mkdirs()
                val entries = gifCacheDirectory.listFiles().orEmpty().filter(File::isFile).sortedBy(File::lastModified)
                var used = entries.sumOf(File::length)
                for (entry in entries) {
                    if (used + bytes.size <= GIF_CACHE_BYTES) break
                    val length = entry.length()
                    if (entry.delete()) used -= length
                }
                if (used + bytes.size > GIF_CACHE_BYTES) return@edit
                val temporary = File.createTempFile("gif-", ".tmp", gifCacheDirectory)
                try {
                    temporary.writeBytes(bytes)
                    check(temporary.renameTo(file))
                } finally {
                    temporary.delete()
                }
            }
        }
    }

    override suspend fun clearCatalogueGifCache(endpoint: String) {
        withContext(Dispatchers.IO) {
            store.edit { preferences ->
                if (preferences[gifCatalogueEndpoint] == endpoint) deleteCatalogueGifCache()
            }
        }
    }

    private fun cachedGifFile(endpoint: String, id: String): File =
        File(gifCacheDirectory, ("$endpoint\n$id").hash() + ".gif")

    private suspend fun deleteCatalogueGifCache() = withContext(Dispatchers.IO) {
        check(gifCacheDirectory.deleteRecursively())
    }

    override fun gifThumbnailAutoplay(): Flow<Boolean> = store.data.map { it[gifThumbnailAutoplay] ?: true }

    override suspend fun setGifThumbnailAutoplay(enabled: Boolean) = update(gifThumbnailAutoplay, enabled)

    override fun gifCatalogueEndpoint(): Flow<String?> = store.data.map { it[gifCatalogueEndpoint] }

    override suspend fun setGifCatalogueEndpoint(endpoint: String?) {
        store.edit { preferences ->
            if (preferences[gifCatalogueEndpoint] != endpoint) {
                preferences.remove(favouriteCatalogueGifs)
                preferences.remove(recentCatalogueGifs)
                deleteCatalogueGifCache()
            }
            if (endpoint == null) preferences.remove(gifCatalogueEndpoint) else preferences[gifCatalogueEndpoint] = endpoint
        }
    }

    override fun recentStickerUrls(): Flow<List<String>> = store.data.map { preferences ->
        preferences[recentStickerUrls]?.lines().orEmpty()
    }

    override suspend fun recordRecentSticker(url: String) {
        if (url.length > 1024 || url.any { it == '\n' || it == '\r' }) return
        store.edit { preferences ->
            if (url.localStickerFileName() != null &&
                preferences.readPersonalStickerPacks().none { pack -> pack.stickers.any { it.url == url } }
            ) {
                return@edit
            }
            val previous = preferences[recentStickerUrls]?.lines().orEmpty()
            preferences[recentStickerUrls] = (listOf(url) + previous.filterNot { it == url })
                .take(24)
                .joinToString("\n")
        }
    }

    override suspend fun clearRecentStickers() {
        store.edit { it.remove(recentStickerUrls) }
    }

    override fun favouriteStickerUrls(): Flow<List<String>> = store.data.map { preferences ->
        preferences[favouriteStickerUrls]?.lines().orEmpty()
    }

    override suspend fun toggleFavouriteSticker(url: String) {
        if (url.length > 1024 || url.any { it == '\n' || it == '\r' }) return
        store.edit { preferences ->
            val favourites = preferences[favouriteStickerUrls]?.lines().orEmpty()
            if (url.localStickerFileName() != null && url !in favourites &&
                preferences.readPersonalStickerPacks().none { pack -> pack.stickers.any { it.url == url } }
            ) {
                return@edit
            }
            val updated = if (url in favourites) favourites - url else (listOf(url) + favourites).take(100)
            if (updated.isEmpty()) preferences.remove(favouriteStickerUrls) else preferences[favouriteStickerUrls] = updated.joinToString("\n")
        }
    }

    override fun personalStickerPacks(): Flow<List<PersonalStickerPack>> = store.data.map { preferences ->
        preferences.readPersonalStickerPacks().sortedBy { it.name.lowercase() }
    }

    override suspend fun createPersonalStickerPack(name: String, stickers: List<PackSticker>) {
        val trimmedName = validatePackName(name)
        require(stickers.size <= 100)
        stickers.forEach(::validatePersonalSticker)
        store.edit { preferences ->
            val packs = preferences.readPersonalStickerPacks()
            check(packs.size < 32)
            val pack = PersonalStickerPack(UUID.randomUUID().toString(), trimmedName, stickers.distinctBy(PackSticker::url))
            if (pack.stickers.isNotEmpty()) preferences[personalPackStickersKey(pack.id)] = encodePersonalStickers(pack.stickers)
            preferences[personalStickerPacks] = (packs + pack).map { "${it.id}\n${it.name}" }.toSet()
        }
    }

    override suspend fun renamePersonalStickerPack(id: String, name: String) {
        val trimmedName = validatePackName(name)
        store.edit { preferences ->
            preferences[personalStickerPacks] = preferences.readPersonalStickerPacks().map {
                val pack = if (it.id == id) it.copy(name = trimmedName) else it
                "${pack.id}\n${pack.name}"
            }.toSet()
        }
    }

    override suspend fun deletePersonalStickerPack(id: String) {
        var removed: List<PackSticker> = emptyList()
        store.edit { preferences ->
            val key = personalPackStickersKey(id)
            removed = decodePersonalStickers(preferences[key])
            preferences.removeLocalStickerReferences(removed.map { it.url })
            preferences.remove(key)
            preferences[personalStickerPacks] = preferences[personalStickerPacks].orEmpty().filterNot {
                it.substringBefore('\n') == id
            }.toSet()
        }
        removed.forEach { localStickerFile(it.url)?.delete() }
    }

    override fun localStickerFile(reference: String): File? = reference.localStickerFileName()?.let { File(localStickerDirectory, it) }

    override suspend fun saveLocalSticker(id: String, image: File, mimeType: String, description: String) {
        val body = description.trim()
        require(body.length in 1..1024 && body.none(Char::isISOControl))
        writeLocalSticker(id, image, mimeType, body)
    }

    override suspend fun replaceLocalStickerImage(id: String, reference: String, image: File, mimeType: String) {
        writeLocalSticker(id, image, mimeType, description = null, replacing = checkNotNull(localStickerFile(reference)))
    }

    private suspend fun writeLocalSticker(id: String, image: File, mimeType: String, description: String?, replacing: File? = null) {
        val extension = when (mimeType) {
            "image/png" -> "png"
            "image/jpeg" -> "jpg"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            else -> error("Unsupported sticker image type")
        }
        require(image.length() in 1..8 * 1024 * 1024)
        val uuid = UUID.randomUUID().toString()
        val reference = "local-sticker:$uuid.$extension"
        val target = checkNotNull(localStickerFile(reference))
        store.edit { preferences ->
            val packs = preferences.readPersonalStickerPacks()
            val pack = packs.firstOrNull { it.id == id } ?: error("Pack missing")
            val replacedIndex = if (replacing != null) {
                pack.stickers.indexOfFirst { localStickerFile(it.url) == replacing }.also { check(it >= 0) }
            } else {
                check(pack.stickers.size < 100)
                -1
            }
            val active = packs.flatMap { it.stickers }.mapNotNull { it.url.localStickerFileName() }.toSet()
            localStickerDirectory.mkdirs()
            localStickerDirectory.listFiles()?.filter { it.name !in active }?.forEach { it.delete() }
            val used = active.sumOf { File(localStickerDirectory, it).length() }
            check(used - (replacing?.length() ?: 0L) + image.length() <= 64L * 1024 * 1024)
            try {
                image.copyTo(target)
            } catch (e: Exception) {
                target.delete()
                throw e
            }
            val stickers = pack.stickers.toMutableList()
            if (replacedIndex >= 0) {
                val sticker = stickers[replacedIndex]
                stickers[replacedIndex] = sticker.copy(url = reference)
                for (key in listOf(recentStickerUrls, favouriteStickerUrls)) {
                    preferences[key]?.let { urls ->
                        preferences[key] = urls.lineSequence().joinToString("\n") { if (it == sticker.url) reference else it }
                    }
                }
            } else {
                stickers.add(PackSticker(uuid, checkNotNull(description), reference, null))
            }
            preferences[personalPackStickersKey(id)] = encodePersonalStickers(stickers)
        }
        replacing?.delete()
    }

    override suspend fun addPersonalPackSticker(id: String, sticker: PackSticker) {
        validatePersonalSticker(sticker)
        store.edit { preferences ->
            val pack = preferences.readPersonalStickerPacks().firstOrNull { it.id == id } ?: error("Pack missing")
            if (pack.stickers.none { it.url == sticker.url }) {
                check(pack.stickers.size < 100)
                preferences[personalPackStickersKey(id)] = encodePersonalStickers(pack.stickers + sticker)
            }
        }
    }

    override suspend fun editPersonalPackSticker(id: String, url: String, description: String, associatedEmoji: String) {
        store.edit { preferences ->
            val pack = preferences.readPersonalStickerPacks().firstOrNull { it.id == id } ?: return@edit
            val updated = pack.editSticker(url, description, associatedEmoji)
            if (updated != pack) preferences[personalPackStickersKey(id)] = encodePersonalStickers(updated.stickers)
        }
    }

    override suspend fun movePersonalPackSticker(id: String, url: String, earlier: Boolean) {
        store.edit { preferences ->
            val pack = preferences.readPersonalStickerPacks().firstOrNull { it.id == id } ?: return@edit
            val updated = pack.moveSticker(url, earlier)
            if (updated != pack) preferences[personalPackStickersKey(id)] = encodePersonalStickers(updated.stickers)
        }
    }

    override suspend fun removePersonalPackSticker(id: String, url: String) {
        var removed = false
        store.edit { preferences ->
            val key = personalPackStickersKey(id)
            val existing = decodePersonalStickers(preferences[key])
            val stickers = existing.filterNot { it.url == url }
            removed = existing.size != stickers.size
            if (removed) preferences.removeLocalStickerReferences(listOf(url))
            if (stickers.isEmpty()) preferences.remove(key) else preferences[key] = encodePersonalStickers(stickers)
        }
        if (removed) localStickerFile(url)?.delete()
    }

    private fun MutablePreferences.removeLocalStickerReferences(urls: List<String>) {
        val localUrls = urls.filter { it.localStickerFileName() != null }.toSet()
        if (localUrls.isEmpty()) return
        for (key in listOf(recentStickerUrls, favouriteStickerUrls)) {
            val current = this[key] ?: continue
            val remaining = current.lines().filterNot { it in localUrls }
            if (remaining.isEmpty()) remove(key) else this[key] = remaining.joinToString("\n")
        }
    }

    private fun personalPackStickersKey(id: String) = stringPreferencesKey("personalStickers_$id")

    private fun Preferences.readPersonalStickerPacks(): List<PersonalStickerPack> =
        this[personalStickerPacks].orEmpty().mapNotNull { record ->
            val separator = record.indexOf('\n')
            if (separator <= 0 || separator == record.lastIndex) {
                null
            } else {
                val id = record.substring(0, separator)
                PersonalStickerPack(id, record.substring(separator + 1), decodePersonalStickers(this[personalPackStickersKey(id)]))
            }
        }

    private fun validatePersonalSticker(sticker: PackSticker) {
        require(sticker.url.startsWith("mxc://") && sticker.url.length <= 2048)
        require(sticker.body.length <= 1024 && sticker.shortcode.length <= 128)
    }

    private fun validatePackName(name: String): String = name.trim().also {
        require(it.length in 1..80 && it.none(Char::isISOControl))
    }

    override suspend fun clear() {
        dataStoreFile.safeDelete()
        localStickerDirectory.deleteRecursively()
        deleteCatalogueGifCache()
    }

    private suspend fun <T> update(key: Preferences.Key<T>, value: T) {
        store.edit { prefs -> prefs[key] = value }
    }

    private fun <T> get(key: Preferences.Key<T>, default: () -> T): Flow<T> {
        return store.data.map { prefs -> prefs[key] ?: default() }
    }
}
