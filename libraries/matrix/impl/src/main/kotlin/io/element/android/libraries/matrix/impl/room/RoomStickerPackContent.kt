/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package io.element.android.libraries.matrix.impl.room

import io.element.android.libraries.matrix.api.room.PackSticker
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal fun renameStickerPackContent(contentJson: String, previousName: String?, name: String): String {
    require(name.length in 1..80 && name.isNotBlank() && name.none(Char::isISOControl))
    val content = Json.parseToJsonElement(contentJson) as JsonObject
    check((content["images"] as? JsonObject)?.isNotEmpty() == true)
    val metadata = content["pack"]?.let { it as JsonObject }.orEmpty()
    val currentName = (metadata["display_name"] as? JsonPrimitive)?.contentOrNull
    check(currentName == previousName)
    val renamed = JsonObject(metadata + ("display_name" to JsonPrimitive(name)))
    return JsonObject(content + ("pack" to renamed)).toString()
}

internal fun editStickerDescriptionContent(contentJson: String, sticker: PackSticker, description: String): String {
    require(description.length in 1..1024 && description.isNotBlank() && description.none(Char::isISOControl))
    return updateStickerPackEntry(contentJson, sticker) { image ->
        JsonObject(image + ("body" to JsonPrimitive(description)))
    }
}

internal fun removeStickerPackEntryContent(contentJson: String, sticker: PackSticker): String =
    updateStickerPackEntry(contentJson, sticker) { null }

private fun updateStickerPackEntry(contentJson: String, sticker: PackSticker, update: (JsonObject) -> JsonObject?): String {
    val content = Json.parseToJsonElement(contentJson) as JsonObject
    val images = content["images"] as JsonObject
    val image = images[sticker.shortcode] as JsonObject
    val currentBody = (image["body"] as? JsonPrimitive)?.contentOrNull ?: sticker.shortcode
    check(currentBody == sticker.body && (image["url"] as? JsonPrimitive)?.contentOrNull == sticker.url)
    val updated = update(image)
    val updatedImages = if (updated == null) images - sticker.shortcode else images + (sticker.shortcode to updated)
    return JsonObject(content + ("images" to JsonObject(updatedImages))).toString()
}
