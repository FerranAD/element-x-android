/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package io.element.android.features.messages.impl.messagecomposer

import io.element.android.libraries.matrix.api.room.StickerPack

internal fun List<StickerPack>.filterStickerPacks(query: String): List<StickerPack> {
    if (query.isEmpty()) return this
    return mapNotNull { pack ->
        if (pack.displayName?.contains(query, ignoreCase = true) == true) {
            pack
        } else {
            val matches = pack.stickers.filter {
                it.body.contains(query, ignoreCase = true) || it.shortcode.contains(query, ignoreCase = true)
            }
            if (matches.isEmpty()) null else pack.copy(stickers = matches)
        }
    }
}
