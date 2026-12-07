/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package io.element.android.libraries.matrix.impl.room

import org.matrix.rustcomponents.sdk.RoomInfo

internal fun RoomInfo.readFavouriteOrder(): Double? = favouriteOrder
