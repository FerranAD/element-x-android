/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package io.element.android.libraries.preferences.impl.store

import io.element.android.libraries.matrix.api.media.ImageInfo
import io.element.android.libraries.matrix.api.room.PackSticker
import io.element.android.libraries.preferences.api.store.localStickerFileName
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

internal fun encodePersonalStickers(stickers: List<PackSticker>): String = JsonArray(stickers.map { sticker ->
    buildJsonObject {
        put("url", sticker.url)
        put("body", sticker.body)
        put("shortcode", sticker.shortcode)
        sticker.associatedEmoji?.let { put("associatedEmoji", it) }
        sticker.info?.let { info ->
            put("info", buildJsonObject {
                put("h", info.height)
                put("w", info.width)
                put("mimetype", info.mimetype)
                put("size", info.size)
                put("blurhash", info.blurhash)
            })
        }
    }
}).toString()

internal fun decodePersonalStickers(value: String?): List<PackSticker> {
    if (value == null) return emptyList()
    val array = try {
        Json.parseToJsonElement(value) as? JsonArray
    } catch (_: SerializationException) {
        null
    }
    return array.orEmpty().mapNotNull { element ->
        val sticker = element as? JsonObject ?: return@mapNotNull null
        val url = sticker.text("url")?.takeIf { it.startsWith("mxc://") || it.localStickerFileName() != null } ?: return@mapNotNull null
        PackSticker(
            shortcode = sticker.text("shortcode").orEmpty(),
            body = sticker.text("body").orEmpty(),
            url = url,
            associatedEmoji = sticker.text("associatedEmoji"),
            info = (sticker["info"] as? JsonObject)?.let {
                ImageInfo(
                    height = it.number("h"),
                    width = it.number("w"),
                    mimetype = it.text("mimetype"),
                    size = it.number("size"),
                    blurhash = it.text("blurhash"),
                    thumbnailInfo = null,
                    thumbnailSource = null,
                )
            },
        )
    }
}

private fun JsonObject.text(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull
private fun JsonObject.number(key: String) = (get(key) as? JsonPrimitive)?.longOrNull
