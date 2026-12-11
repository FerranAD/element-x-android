/*
 * Copyright (c) 2025 Element Creations Ltd.
 * Copyright 2025 New Vector Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.matrix.api.room

import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.media.ImageInfo

data class StickerPack(
    val roomId: RoomId,
    val stateKey: String,
    val displayName: String?,
    val attribution: String?,
    val stickers: List<PackSticker>,
    val isSubscribed: Boolean = false,
)

data class PackSticker(
    val shortcode: String,
    val body: String,
    val url: String,
    val info: ImageInfo?,
    val associatedEmoji: String? = null,
)
