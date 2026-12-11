/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package io.element.android.libraries.matrix.impl.room

import org.matrix.rustcomponents.sdk.Client

internal fun Client.stickerPackSubscriptionWriter(): (suspend (String, String, Boolean) -> Unit)? = ::setImagePackEnabledGlobally
