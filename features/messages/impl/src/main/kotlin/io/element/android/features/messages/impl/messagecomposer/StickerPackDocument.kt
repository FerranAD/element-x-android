/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package io.element.android.features.messages.impl.messagecomposer

import io.element.android.libraries.matrix.api.media.ImageInfo
import io.element.android.libraries.matrix.api.room.PackSticker
import io.element.android.libraries.preferences.api.store.PersonalStickerPack
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.InputStream

internal object StickerPackDocument {
    private const val MAX_BYTES = 512 * 1024
    private val mediaUri = Regex("""mxc://(?:[A-Za-z0-9.-]+|\[[A-Fa-f0-9:]+\])(?::[0-9]+)?/[A-Za-z0-9_-]+""")
    private const val ROOM_KEY_PREFIX = "element-x-enhanced-"
    private val packId = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
    private val shortcodeGrammar = Regex("[A-Za-z0-9_-]{1,100}")
    const val EMPTY_ROOM_PACK = """{"images":{}}"""

    fun isPublishedRoomPack(stateKey: String): Boolean =
        stateKey.startsWith(ROOM_KEY_PREFIX) && packId.matches(stateKey.removePrefix(ROOM_KEY_PREFIX))

    private val stickerUsage = JsonArray(listOf(JsonPrimitive("sticker")))

    fun read(input: InputStream): PersonalStickerPack {
        val bytes = ByteArray(MAX_BYTES + 1)
        var size = 0
        while (size < bytes.size) {
            val read = input.read(bytes, size, bytes.size - size)
            if (read < 0) break
            size += read
        }
        require(size <= MAX_BYTES)
        val root = Json.parseToJsonElement(bytes.decodeToString(endIndex = size, throwOnInvalidSequence = true)) as? JsonObject
        requireNotNull(root)
        val content = if (root.text("type") == "m.room.image_pack") root["content"] as? JsonObject else root
        requireNotNull(content)
        val metadata = content["pack"] as? JsonObject
        val name = metadata?.text("display_name")?.trim().orEmpty()
        require(name.length in 1..80 && name.none(Char::isISOControl))
        val images = content["images"] as? JsonObject ?: error("Missing images")
        require(images.size <= 100)
        val stickers = images.mapNotNull { (shortcode, value) ->
            val image = value as? JsonObject ?: error("Invalid image")
            val usage = image["usage"] ?: metadata?.get("usage")
            if (usage != null && stickerUsage.single() !in (usage as? JsonArray ?: error("Invalid usage"))) return@mapNotNull null
            val url = image.text("url").orEmpty()
            val body = image.text("body") ?: shortcode
            require(url.length <= 2048 && mediaUri.matches(url) && shortcode.length in 1..128 && body.length <= 1024)
            PackSticker(shortcode, body, url, (image["info"] as? JsonObject)?.let(::readInfo))
        }
        require(images.isEmpty() || stickers.isNotEmpty())
        return PersonalStickerPack(id = "", name = name, stickers = stickers)
    }

    fun forRoomPublication(pack: PersonalStickerPack): Pair<String, String> {
        require(packId.matches(pack.id))
        val stickers = pack.stickers.filter { mediaUri.matches(it.url) }
        require(stickers.isNotEmpty())
        val content = encode(pack.copy(stickers = stickers))
        // Leave capacity for the event envelope and signatures within the Matrix event size limit.
        require(content.encodeToByteArray().size <= 48 * 1024)
        return "$ROOM_KEY_PREFIX${pack.id}" to content
    }

    fun encode(pack: PersonalStickerPack): String = buildJsonObject {
        put("pack", buildJsonObject {
            put("display_name", pack.name)
            put("usage", stickerUsage)
        })
        put("images", buildJsonObject {
            val used = mutableSetOf<String>()
            pack.stickers.filter { it.url.startsWith("mxc://") }.forEachIndexed { index, sticker ->
                var key = sticker.shortcode.takeIf(shortcodeGrammar::matches) ?: "sticker_${index + 1}"
                var suffix = 1
                while (!used.add(key)) key = "sticker_${index + 1}_${suffix++}"
                put(key, buildJsonObject {
                    put("body", sticker.body)
                    put("url", sticker.url)
                    sticker.info?.let { info ->
                        put("info", buildJsonObject {
                            info.height?.let { put("h", it) }
                            info.width?.let { put("w", it) }
                            info.size?.let { put("size", it) }
                            info.mimetype?.let { put("mimetype", it) }
                        })
                    }
                })
            }
        })
    }.toString()

    private fun readInfo(info: JsonObject) = ImageInfo(
        height = info.number("h"),
        width = info.number("w"),
        size = info.number("size"),
        mimetype = info.text("mimetype")?.takeIf { it.startsWith("image/") && it.length <= 128 },
        thumbnailInfo = null,
        thumbnailSource = null,
        blurhash = null,
    )

    private fun JsonObject.text(key: String) = (get(key) as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.contentOrNull
    private fun JsonObject.number(key: String) = (get(key) as? JsonPrimitive)?.longOrNull?.takeIf { it >= 0 }
}
