/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package io.element.android.features.messages.impl.messagecomposer

import io.element.android.libraries.matrix.api.room.PackSticker
import io.element.android.libraries.matrix.api.room.StickerPack
import io.element.android.libraries.preferences.api.store.PersonalStickerPack

internal fun List<StickerPack>.filterStickerPacks(query: String): List<StickerPack> {
    if (query.isEmpty()) return this
    return mapNotNull { pack ->
        if (pack.displayName?.contains(query, ignoreCase = true) == true) {
            pack
        } else {
            val matches = pack.stickers.filter { it.matchesQuery(query) }
            if (matches.isEmpty()) null else pack.copy(stickers = matches)
        }
    }
}

internal fun List<PersonalStickerPack>.filterPersonalStickerPacks(query: String): List<PersonalStickerPack> {
    if (query.isEmpty()) return this
    return mapNotNull { pack ->
        if (pack.name.contains(query, ignoreCase = true)) {
            pack
        } else {
            val matches = pack.stickers.filter { it.matchesQuery(query) }
            if (matches.isEmpty()) null else pack.copy(stickers = matches)
        }
    }
}

private fun PackSticker.matchesQuery(query: String): Boolean =
    body.contains(query, ignoreCase = true) || shortcode.contains(query, ignoreCase = true) || associatedEmoji?.contains(query) == true
