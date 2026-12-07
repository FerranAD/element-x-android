/*
 * Copyright (c) 2025 Element Creations Ltd.
 * Copyright 2024, 2025 New Vector Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.home.impl.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import io.element.android.compound.theme.ElementTheme
import io.element.android.compound.tokens.generated.CompoundIcons
import io.element.android.features.home.impl.R
import io.element.android.features.home.impl.contentType
import io.element.android.features.home.impl.filters.RoomListFilter
import io.element.android.features.home.impl.filters.RoomListFiltersEmptyStateResources
import io.element.android.features.home.impl.filters.RoomListFiltersState
import io.element.android.features.home.impl.filters.aRoomListFiltersState
import io.element.android.features.home.impl.filters.selection.FilterSelectionState
import io.element.android.features.home.impl.model.RoomListRoomSummary
import io.element.android.features.home.impl.model.RoomSummaryDisplayType
import io.element.android.features.home.impl.roomlist.RoomListBanner
import io.element.android.features.home.impl.roomlist.RoomListContentState
import io.element.android.features.home.impl.roomlist.RoomListContentStatePreviewParam
import io.element.android.features.home.impl.roomlist.RoomListEvent
import io.element.android.features.home.impl.roomlist.toRoomListBanner
import io.element.android.features.home.impl.spacefilters.SpaceFiltersState
import io.element.android.features.home.impl.spacefilters.anUnselectedSpaceFiltersState
import io.element.android.libraries.designsystem.components.list.ListItemContent
import io.element.android.libraries.designsystem.preview.ElementPreview
import io.element.android.libraries.designsystem.preview.PreviewsDayNight
import io.element.android.libraries.designsystem.theme.components.Button
import io.element.android.libraries.designsystem.theme.components.HorizontalDivider
import io.element.android.libraries.designsystem.theme.components.IconSource
import io.element.android.libraries.designsystem.theme.components.ListItem
import io.element.android.libraries.designsystem.theme.components.Text
import io.element.android.libraries.designsystem.theme.components.TextButton
import io.element.android.libraries.fullscreenintent.api.FullScreenIntentPermissionsEvent
import io.element.android.libraries.push.api.battery.BatteryOptimizationEvent
import io.element.android.libraries.ui.strings.CommonStrings
import kotlinx.collections.immutable.ImmutableList

@Composable
fun RoomListContentView(
    contentState: RoomListContentState,
    filtersState: RoomListFiltersState,
    spaceFiltersState: SpaceFiltersState,
    lazyListState: LazyListState,
    hideInvitesAvatars: Boolean,
    eventSink: (RoomListEvent) -> Unit,
    onSetUpRecoveryClick: () -> Unit,
    onConfirmRecoveryKeyClick: () -> Unit,
    onRoomClick: (RoomListRoomSummary) -> Unit,
    onCreateRoomClick: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    when (contentState) {
        is RoomListContentState.Skeleton -> {
            SkeletonView(
                modifier = modifier,
                count = contentState.count,
                contentPadding = contentPadding,
            )
        }
        is RoomListContentState.Empty -> {
            EmptyView(
                modifier = modifier.padding(contentPadding),
                state = contentState,
                eventSink = eventSink,
                onSetUpRecoveryClick = onSetUpRecoveryClick,
                onConfirmRecoveryKeyClick = onConfirmRecoveryKeyClick,
                onCreateRoomClick = onCreateRoomClick,
            )
        }
        is RoomListContentState.Rooms -> {
            RoomsView(
                modifier = modifier,
                state = contentState,
                hideInvitesAvatars = hideInvitesAvatars,
                filtersState = filtersState,
                spaceFiltersState = spaceFiltersState,
                eventSink = eventSink,
                onSetUpRecoveryClick = onSetUpRecoveryClick,
                onConfirmRecoveryKeyClick = onConfirmRecoveryKeyClick,
                onRoomClick = onRoomClick,
                lazyListState = lazyListState,
                contentPadding = contentPadding,
            )
        }
    }
}

@Composable
private fun SkeletonView(
    count: Int,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = contentPadding,
    ) {
        repeat(count) { index ->
            item {
                RoomSummaryPlaceholderRow()
                if (index != count - 1) {
                    HorizontalDivider()
                }
            }
        }
    }
}

/**
 * Ref: https://www.figma.com/design/pDlJZGBsri47FNTXMnEdXB/Compound-Android-Templates?node-id=8-4656
 */
@Composable
private fun EmptyView(
    state: RoomListContentState.Empty,
    eventSink: (RoomListEvent) -> Unit,
    onSetUpRecoveryClick: () -> Unit,
    onConfirmRecoveryKeyClick: () -> Unit,
    onCreateRoomClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize()) {
        val text = buildString {
            append(stringResource(R.string.screen_roomlist_empty_title))
            append("\n")
            append(stringResource(R.string.screen_roomlist_empty_message))
        }
        EmptyScaffold(
            title = null,
            subtitle = text,
            bottomPart = {
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    text = stringResource(CommonStrings.action_start_chat),
                    leadingIcon = IconSource.Vector(CompoundIcons.Chat()),
                    onClick = onCreateRoomClick,
                )
            },
            modifier = Modifier.align(Alignment.Center),
        )
        RoomListBannerContainer(
            banner = state.securityBannerState.toRoomListBanner(),
        ) { banner ->
            RoomListBannerView(
                banner = banner,
                onActionClick = {
                    when (banner) {
                        RoomListBanner.SetUpRecovery -> onSetUpRecoveryClick()
                        RoomListBanner.RecoveryKeyConfirmation -> onConfirmRecoveryKeyClick()
                        RoomListBanner.FullScreenIntentPermission,
                        RoomListBanner.BatteryOptimization,
                        RoomListBanner.NewNotificationSound,
                        RoomListBanner.SwipeAvatar -> Unit
                    }
                },
                onDismissClick = { eventSink(RoomListEvent.DismissBanner) },
            )
        }
    }
}

@Composable
private fun RoomsView(
    state: RoomListContentState.Rooms,
    hideInvitesAvatars: Boolean,
    filtersState: RoomListFiltersState,
    spaceFiltersState: SpaceFiltersState,
    eventSink: (RoomListEvent) -> Unit,
    onSetUpRecoveryClick: () -> Unit,
    onConfirmRecoveryKeyClick: () -> Unit,
    onRoomClick: (RoomListRoomSummary) -> Unit,
    contentPadding: PaddingValues,
    lazyListState: LazyListState,
    modifier: Modifier = Modifier,
) {
    val isSpaceFilterSelected = spaceFiltersState is SpaceFiltersState.Selected
    val hasAnyFilterSelected = filtersState.hasAnyFilterSelected || isSpaceFilterSelected
    if (state.summaries.isEmpty() && hasAnyFilterSelected) {
        EmptyViewForFilterStates(
            selectedFilters = filtersState.selectedFilters(),
            isSpaceFilterSelected = isSpaceFilterSelected,
            modifier = modifier.fillMaxSize()
        )
    } else {
        RoomsViewList(
            state = state,
            groupLowPriorityRooms = state.lowPrioritySectionEnabled && !hasAnyFilterSelected,
            hideInvitesAvatars = hideInvitesAvatars,
            eventSink = eventSink,
            onSetUpRecoveryClick = onSetUpRecoveryClick,
            onConfirmRecoveryKeyClick = onConfirmRecoveryKeyClick,
            onRoomClick = onRoomClick,
            contentPadding = contentPadding,
            lazyListState = lazyListState,
            modifier = modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun RoomsViewList(
    state: RoomListContentState.Rooms,
    groupLowPriorityRooms: Boolean,
    hideInvitesAvatars: Boolean,
    eventSink: (RoomListEvent) -> Unit,
    onSetUpRecoveryClick: () -> Unit,
    onConfirmRecoveryKeyClick: () -> Unit,
    onRoomClick: (RoomListRoomSummary) -> Unit,
    contentPadding: PaddingValues,
    lazyListState: LazyListState,
    modifier: Modifier = Modifier,
) {
    val banner = state.toRoomListBanner()
    // The banner slot must never be 0px high, else the LazyColumn considers that it is not visible and it is
    // removed from the composition. A new banner would then be added above the visible area of the list.
    val bannerSlotMinHeight = with(LocalDensity.current) { 1.toDp() }
    val (normalRooms, lowPriorityRooms) = remember(state.summaries, groupLowPriorityRooms) {
        state.summaries.withIndex().partition { (_, room) ->
            !groupLowPriorityRooms || room.displayType != RoomSummaryDisplayType.ROOM || room.isFavorite || !room.isLowPriority
        }
    }
    val (favouriteRooms, remainingRooms) = remember(normalRooms, state.showFavouriteRoomsAtTop) {
        if (state.showFavouriteRoomsAtTop) {
            val (favourites, remaining) = normalRooms.partition { (_, room) ->
                room.displayType == RoomSummaryDisplayType.ROOM && room.isFavorite
            }
            // Matrix places rooms without an order after those with an explicit order.
            favourites.sortedWith(
                compareBy<IndexedValue<RoomListRoomSummary>> { it.value.favouriteOrder ?: Double.POSITIVE_INFINITY }
                    .thenBy { it.value.roomId.value },
            ) to remaining
        } else {
            emptyList<IndexedValue<RoomListRoomSummary>>() to normalRooms
        }
    }
    val lowPriorityExpanded = state.lowPriorityRoomsExpanded
    val normalStartIndex = if (favouriteRooms.isEmpty()) 1 else favouriteRooms.size + 2
    val currentNormalStartIndex by rememberUpdatedState(normalStartIndex)
    val currentRooms by rememberUpdatedState(remainingRooms)
    val currentFavourites by rememberUpdatedState(favouriteRooms)
    val currentLowPriorityRooms by rememberUpdatedState(lowPriorityRooms)
    val currentExpanded by rememberUpdatedState(lowPriorityExpanded)
    val currentEventSink by rememberUpdatedState(eventSink)
    LaunchedEffect(lazyListState) {
        snapshotFlow {
            val rooms = currentRooms
            val favourites = currentFavourites
            val normalStartIndex = currentNormalStartIndex
            val lowPriority = currentLowPriorityRooms
            val expanded = currentExpanded
            val visibleFavourites = mutableListOf<IndexedValue<RoomListRoomSummary>>()
            val visibleRooms = mutableListOf<IndexedValue<RoomListRoomSummary>>()
            val visibleItems = lazyListState.layoutInfo.visibleItemsInfo
            for (item in visibleItems) {
                val roomIndex = item.index - normalStartIndex
                when {
                    roomIndex < 0 -> favourites.getOrNull(item.index - 2)?.let(visibleFavourites::add)
                    roomIndex < rooms.size -> visibleRooms.add(rooms[roomIndex])
                    expanded -> lowPriority.getOrNull(roomIndex - rooms.size - 1)?.let(visibleRooms::add)
                }
            }
            // Only use favourites for paging when there are no other room rows to scroll to.
            val pagingRooms = if (rooms.isEmpty() && (!expanded || lowPriority.isEmpty())) visibleFavourites else visibleRooms
            // A visible collapsed header stands in for its hidden rows when deciding whether to page.
            val collapsedTailIndex = lowPriority.lastOrNull()?.index?.takeIf {
                !expanded && visibleItems.any { item -> item.index == normalStartIndex + rooms.size }
            }
            val firstVisibleIndex = pagingRooms.minOfOrNull { it.index }
            val lastVisibleIndex = pagingRooms.maxOfOrNull { it.index }
            val sourceRange = if (collapsedTailIndex == null) {
                if (firstVisibleIndex == null || lastVisibleIndex == null) IntRange.EMPTY else firstVisibleIndex..lastVisibleIndex
            } else {
                (firstVisibleIndex ?: collapsedTailIndex)..maxOf(lastVisibleIndex ?: collapsedTailIndex, collapsedTailIndex)
            }
            RoomListEvent.UpdateVisibleRange(
                range = sourceRange,
                visibleRoomIds = if (lowPriority.isEmpty() && favourites.isEmpty()) {
                    null
                } else {
                    (visibleFavourites + visibleRooms).map { it.value.roomId }
                },
            )
        }.collect { currentEventSink(it) }
    }
    LazyColumn(
        state = lazyListState,
        modifier = modifier,
        contentPadding = contentPadding,
    ) {
        // The banner slot is always the first item of the list, even when there is no banner to display,
        // so that the rooms keep the same index when a banner is added or removed. Since the rooms do not
        // have a key, this is required to keep the scroll position.
        item {
            Column {
                RoomListBannerContainer(
                    banner = banner,
                    modifier = Modifier.heightIn(min = bannerSlotMinHeight),
                ) { displayedBanner ->
                    RoomListBannerView(
                        banner = displayedBanner,
                        onActionClick = {
                            when (displayedBanner) {
                                RoomListBanner.SetUpRecovery -> onSetUpRecoveryClick()
                                RoomListBanner.RecoveryKeyConfirmation -> onConfirmRecoveryKeyClick()
                                RoomListBanner.FullScreenIntentPermission ->
                                    state.fullScreenIntentPermissionsState.eventSink(FullScreenIntentPermissionsEvent.OpenSettings)
                                RoomListBanner.BatteryOptimization ->
                                    state.batteryOptimizationState.eventSink(BatteryOptimizationEvent.RequestDisableOptimizations)
                                RoomListBanner.NewNotificationSound,
                                RoomListBanner.SwipeAvatar -> Unit
                            }
                        },
                        onDismissClick = {
                            when (displayedBanner) {
                                RoomListBanner.SetUpRecovery,
                                RoomListBanner.RecoveryKeyConfirmation -> eventSink(RoomListEvent.DismissBanner)
                                RoomListBanner.FullScreenIntentPermission ->
                                    state.fullScreenIntentPermissionsState.eventSink(FullScreenIntentPermissionsEvent.Dismiss)
                                RoomListBanner.BatteryOptimization -> state.batteryOptimizationState.eventSink(BatteryOptimizationEvent.Dismiss)
                                RoomListBanner.NewNotificationSound -> eventSink(RoomListEvent.DismissNewNotificationSoundBanner)
                                RoomListBanner.SwipeAvatar -> eventSink(RoomListEvent.DismissSwipeAvatarBanner)
                            }
                        },
                    )
                }
                if (lowPriorityRooms.isNotEmpty() && (remainingRooms.isNotEmpty() || favouriteRooms.isNotEmpty())) {
                    val lowPriorityHeaderIndex = normalStartIndex + remainingRooms.size
                    TextButton(
                        text = stringResource(R.string.screen_roomlist_jump_to_low_priority),
                        onClick = { lazyListState.requestScrollToItem(lowPriorityHeaderIndex) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        // Position-based list items retain the upstream scroll behaviour when rooms move.
        val roomContent: @Composable (IndexedValue<RoomListRoomSummary>, Boolean, Boolean) -> Unit = { (_, room), pinned, divider ->
            RoomSummaryRow(
                room = room,
                hideInviteAvatars = hideInvitesAvatars,
                isInviteSeen = room.displayType == RoomSummaryDisplayType.INVITE &&
                    state.seenRoomInvites.contains(room.roomId),
                showUnreadCount = state.showUnreadCount,
                showAllActivity = state.showAllActivity,
                pinned = pinned,
                onClick = onRoomClick,
                eventSink = eventSink,
            )
            if (divider) HorizontalDivider()
        }
        if (favouriteRooms.isNotEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.screen_roomlist_pinned_favourites),
                    style = ElementTheme.typography.fontBodyLgMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            itemsIndexed(favouriteRooms, contentType = { _, entry -> entry.value.contentType() }) { index, entry ->
                roomContent(entry, true, index != favouriteRooms.lastIndex)
            }
        }
        itemsIndexed(remainingRooms, contentType = { _, entry -> entry.value.contentType() }) { index, entry ->
            roomContent(entry, false, index != remainingRooms.lastIndex)
        }
        if (lowPriorityRooms.isNotEmpty()) {
            item {
                val unreadRooms = if (state.showLowPriorityUnreadCount && !lowPriorityExpanded) {
                    lowPriorityRooms.count { it.value.hasNewContent }
                } else {
                    0
                }
                LowPriorityRoomListHeader(
                    expanded = lowPriorityExpanded,
                    unreadRooms = unreadRooms,
                    onClick = { eventSink(RoomListEvent.SetLowPriorityRoomsExpanded(!lowPriorityExpanded)) },
                )
            }
            if (lowPriorityExpanded) {
                itemsIndexed(lowPriorityRooms, contentType = { _, entry -> entry.value.contentType() }) { index, entry ->
                    roomContent(entry, false, index != lowPriorityRooms.lastIndex)
                }
            }
        }
    }
}

@Composable
private fun LowPriorityRoomListHeader(expanded: Boolean, unreadRooms: Int, onClick: () -> Unit) {
    val disclosureState = stringResource(if (expanded) CommonStrings.a11y_state_expanded else CommonStrings.a11y_state_collapsed)
    ListItem(
        modifier = Modifier.semantics { stateDescription = disclosureState },
        content = { Text(stringResource(R.string.screen_roomlist_low_priority)) },
        supportingContent = if (!expanded && unreadRooms > 0) {
            { Text(pluralStringResource(R.plurals.screen_roomlist_low_priority_unread_rooms, unreadRooms, unreadRooms)) }
        } else {
            null
        },
        trailingContent = ListItemContent.Icon(
            iconSource = IconSource.Vector(if (expanded) CompoundIcons.ChevronUp() else CompoundIcons.ChevronDown()),
        ),
        onClick = onClick,
    )
}

/**
 * Displays the [banner] at the top of the room list, and animates every change: when the banner is
 * dismissed, when it is replaced by another banner, and when a banner appears.
 * The size of the slot is animated, so that the items below it are not moved abruptly.
 *
 * @param banner the banner to display, or null if there is no banner to display.
 * @param modifier the modifier to apply to the slot.
 * @param content renders the given banner.
 */
@Composable
private fun RoomListBannerContainer(
    banner: RoomListBanner?,
    modifier: Modifier = Modifier,
    content: @Composable (RoomListBanner) -> Unit,
) {
    AnimatedContent(
        targetState = banner,
        // Fill the width so that only the height is animated
        modifier = modifier.fillMaxWidth(),
        transitionSpec = {
            fadeIn(tween(durationMillis = HALF_DURATION_MILLIS, delayMillis = HALF_DURATION_MILLIS)) togetherWith
                fadeOut(tween(durationMillis = HALF_DURATION_MILLIS)) using
                SizeTransform { _, _ -> tween(durationMillis = 2 * HALF_DURATION_MILLIS) }
        },
        contentAlignment = Alignment.Center,
        label = "RoomListBannerContainer",
    ) { targetBanner ->
        if (targetBanner != null) {
            content(targetBanner)
        }
    }
}

private const val HALF_DURATION_MILLIS = 150

@Composable
private fun RoomListBannerView(
    banner: RoomListBanner,
    onActionClick: () -> Unit,
    onDismissClick: () -> Unit,
) {
    when (banner) {
        RoomListBanner.SetUpRecovery -> SetUpRecoveryKeyBanner(
            onContinueClick = onActionClick,
            onDismissClick = onDismissClick,
        )
        RoomListBanner.RecoveryKeyConfirmation -> ConfirmRecoveryKeyBanner(
            onContinueClick = onActionClick,
            onDismissClick = onDismissClick,
        )
        RoomListBanner.FullScreenIntentPermission -> FullScreenIntentPermissionBanner(
            onActionClick = onActionClick,
            onDismissClick = onDismissClick,
        )
        RoomListBanner.BatteryOptimization -> BatteryOptimizationBanner(
            onActionClick = onActionClick,
            onDismissClick = onDismissClick,
        )
        RoomListBanner.NewNotificationSound -> NewNotificationSoundBanner(
            onDismissClick = onDismissClick,
        )
        RoomListBanner.SwipeAvatar -> SwipeAvatarBanner(
            onDismissClick = onDismissClick,
        )
    }
}

@Composable
private fun EmptyViewForFilterStates(
    selectedFilters: ImmutableList<RoomListFilter>,
    isSpaceFilterSelected: Boolean,
    modifier: Modifier = Modifier,
) {
    val emptyStateResources = RoomListFiltersEmptyStateResources.fromSelectedFilters(selectedFilters, isSpaceFilterSelected) ?: return
    EmptyScaffold(
        title = stringResource(emptyStateResources.title),
        subtitle = stringResource(emptyStateResources.subtitle),
        modifier = modifier,
        bottomPart = {
            // Keep a spacer so that the content is not too low on the screen
            Spacer(modifier = Modifier.height(32.dp))
        }
    )
}

@Composable
private fun EmptyScaffold(
    title: String?,
    subtitle: String,
    modifier: Modifier = Modifier,
    bottomPart: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier.padding(horizontal = 60.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (title != null) {
            Text(
                text = title,
                style = ElementTheme.typography.fontHeadingMdBold,
                color = ElementTheme.colors.textPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
        Text(
            text = subtitle,
            style = ElementTheme.typography.fontBodyLgRegular,
            color = ElementTheme.colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        bottomPart()
    }
}

@PreviewsDayNight
@Composable
internal fun RoomListContentViewPreview(@PreviewParameter(RoomListContentStatePreviewParam::class) state: RoomListContentState) = ElementPreview {
    RoomListContentView(
        contentState = state,
        filtersState = aRoomListFiltersState(
            filterSelectionStates = RoomListFilter.entries.map {
                FilterSelectionState(
                    filter = it,
                    isSelected = true
                )
            }
        ),
        spaceFiltersState = anUnselectedSpaceFiltersState(),
        hideInvitesAvatars = false,
        eventSink = {},
        onSetUpRecoveryClick = {},
        onConfirmRecoveryKeyClick = {},
        onRoomClick = {},
        onCreateRoomClick = {},
        lazyListState = rememberLazyListState(),
        contentPadding = PaddingValues(0.dp),
    )
}
