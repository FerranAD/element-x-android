/*
 * Copyright (c) 2025 Element Creations Ltd.
 * Copyright 2024, 2025 New Vector Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.preferences.impl.root

sealed interface PreferencesRootEvent {
    data object OnVersionInfoClick : PreferencesRootEvent
    data object ToggleOtherAccountsExpanded : PreferencesRootEvent
    data class SetShowFavouriteRoomsAtTop(val show: Boolean) : PreferencesRootEvent
    data class SetLowPrioritySectionEnabled(val enabled: Boolean) : PreferencesRootEvent
    data class SetCollapseLowPriorityByDefault(val collapse: Boolean) : PreferencesRootEvent
    data class SetShowLowPriorityUnreadCount(val show: Boolean) : PreferencesRootEvent
    data object ResetRoomOrganisation : PreferencesRootEvent
    data class SetTheme(val theme: ThemeOption) : PreferencesRootEvent
}
