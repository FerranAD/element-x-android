/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package io.element.android.libraries.preferences.api.store

import io.element.android.libraries.matrix.api.room.PackSticker

private val localStickerReference = Regex("local-sticker:([0-9a-f-]{36}\\.(png|jpg|webp|gif))")

fun String.localStickerFileName(): String? = localStickerReference.matchEntire(this)?.groupValues?.get(1)

/** A pack kept on this device for one Matrix account. */
data class PersonalStickerPack(val id: String, val name: String, val stickers: List<PackSticker> = emptyList()) {
    fun editSticker(url: String, description: String, associatedEmoji: String): PersonalStickerPack {
        val body = description.trim()
        require(body.length <= 1024 && body.none(Char::isISOControl))
        val emoji = associatedEmoji.trim().takeIf(String::isNotEmpty)
        require(emoji == null || (emoji.length <= 64 && emoji.none(Char::isISOControl)))
        return copy(stickers = stickers.map { if (it.url == url) it.copy(body = body, associatedEmoji = emoji) else it })
    }

    fun moveSticker(url: String, earlier: Boolean): PersonalStickerPack {
        val index = stickers.indexOfFirst { it.url == url }
        val destination = index + if (earlier) -1 else 1
        if (index < 0 || destination !in stickers.indices) return this
        val updated = stickers.toMutableList()
        updated.add(destination, updated.removeAt(index))
        return copy(stickers = updated)
    }
}
