/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package io.element.android.libraries.matrix.impl.room

import io.element.android.libraries.matrix.api.room.PackSticker
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

private val matrixMediaUri = Regex("""mxc://(?:[A-Za-z0-9.-]+|\[[A-Fa-f0-9:]+\])(?::[0-9]+)?/[A-Za-z0-9_-]+""")
private val imagePackShortcode = Regex("[A-Za-z0-9_-]{1,100}")

internal fun addStickerPackEntryContent(contentJson: String, sticker: PackSticker): String {
    require(sticker.url.length <= 2048 && matrixMediaUri.matches(sticker.url))
    require(imagePackShortcode.matches(sticker.shortcode))
    require(sticker.body.length in 1..1024 && sticker.body.isNotBlank() && sticker.body.none(Char::isISOControl))
    val content = Json.parseToJsonElement(contentJson) as JsonObject
    val images = content["images"] as JsonObject
    check(sticker.shortcode !in images)
    check(images.values.none { (it as? JsonObject)?.get("url") == JsonPrimitive(sticker.url) })
    val image = buildJsonObject {
        put("url", sticker.url)
        put("body", sticker.body)
        put("usage", JsonArray(listOf(JsonPrimitive("sticker"))))
        sticker.info?.let { info ->
            put("info", buildJsonObject {
                info.width?.let { put("w", it) }
                info.height?.let { put("h", it) }
                info.size?.let { put("size", it) }
                info.mimetype?.let { put("mimetype", it) }
            })
        }
    }
    return JsonObject(content + ("images" to JsonObject(images + (sticker.shortcode to image)))).toString()
}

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
