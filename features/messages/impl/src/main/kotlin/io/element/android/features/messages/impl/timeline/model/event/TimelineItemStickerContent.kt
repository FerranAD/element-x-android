/*
 * Copyright (c) 2025 Element Creations Ltd.
 * Copyright 2023-2025 New Vector Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.messages.impl.timeline.model.event

import io.element.android.libraries.htmlrenderer.api.DocumentNode
import io.element.android.libraries.matrix.api.media.ImageInfo
import io.element.android.libraries.matrix.api.media.MediaSource
import io.element.android.libraries.matrix.api.room.PackSticker
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

data class TimelineItemStickerContent(
    override val filename: String,
    override val fileSize: Long?,
    override val caption: String?,
    override val formattedCaption: CharSequence?,
    override val htmlCaption: String? = null,
    override val captionTree: DocumentNode? = null,
    override val isEdited: Boolean,
    override val mediaSource: MediaSource,
    val thumbnailSource: MediaSource?,
    override val formattedFileSize: String,
    override val fileExtension: String,
    override val mimeType: String,
    val blurhash: String?,
    val width: Int?,
    val height: Int?,
    val aspectRatio: Float?
) : TimelineItemEventContentWithAttachment {
    override val type: String = "TimelineItemStickerContent"

    /* Stickers are supposed to be small images so
       we allow using the mediaSource (unless the url is empty) */
    val preferredMediaSource = if (mediaSource.safeUrl.isEmpty()) thumbnailSource else mediaSource
}

internal fun TimelineItemStickerContent.toPersonalPackSticker(): PackSticker? {
    val url = mediaSource.safeUrl
    if (!url.startsWith("mxc://") || url.length > 2048) return null
    // The Rust SDK serializes plaintext media as {"url": "..."} and encrypted media as {"file": {...}}.
    val json = mediaSource.json
    if (json != null) {
        val source = runCatching { Json.parseToJsonElement(json) as? JsonObject }.getOrNull()
        if (source?.size != 1 || source["url"] != JsonPrimitive(url)) return null
    }
    return PackSticker(
        shortcode = "sticker",
        body = filename.take(1024),
        url = url,
        info = ImageInfo(height?.toLong(), width?.toLong(), mimeType, fileSize, null, null, blurhash),
    )
}
