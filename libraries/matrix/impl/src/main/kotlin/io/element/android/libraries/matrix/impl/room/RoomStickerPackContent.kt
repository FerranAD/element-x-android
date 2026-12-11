/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package io.element.android.libraries.matrix.impl.room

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
