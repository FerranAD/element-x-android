/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package io.element.android.libraries.preferences.api.store

import io.element.android.libraries.matrix.api.room.PackSticker

/** A pack kept on this device for one Matrix account. */
data class PersonalStickerPack(val id: String, val name: String, val stickers: List<PackSticker> = emptyList())
