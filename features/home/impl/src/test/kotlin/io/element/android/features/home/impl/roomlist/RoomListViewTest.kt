/*
 * Copyright (c) 2025 Element Creations Ltd.
 * Copyright 2024, 2025 New Vector Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

@file:OptIn(ExperimentalTestApi::class)

package io.element.android.features.home.impl.roomlist

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runAndroidComposeUiTest
import com.google.common.truth.Truth.assertThat
import io.element.android.features.home.impl.HomeEvent
import io.element.android.features.home.impl.HomeView
import io.element.android.features.home.impl.R
import io.element.android.features.home.impl.aHomeState
import io.element.android.features.home.impl.components.RoomListMenuAction
import io.element.android.features.home.impl.filters.RoomListFilter
import io.element.android.features.home.impl.filters.aRoomListFiltersState
import io.element.android.features.home.impl.filters.selection.FilterSelectionState
import io.element.android.features.home.impl.model.RoomListRoomSummary
import io.element.android.features.home.impl.model.RoomSummaryDisplayType
import io.element.android.features.home.impl.model.aRoomListRoomSummary
import io.element.android.features.home.impl.spacefilters.aSelectedSpaceFiltersState
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.ui.strings.CommonStrings
import io.element.android.tests.testutils.EnsureNeverCalled
import io.element.android.tests.testutils.EnsureNeverCalledWithParam
import io.element.android.tests.testutils.EventsRecorder
import io.element.android.tests.testutils.clickOn
import io.element.android.tests.testutils.ensureCalledOnce
import io.element.android.tests.testutils.ensureCalledOnceWithParam
import io.element.android.tests.testutils.robolectric.RobolectricTest
import io.element.android.tests.testutils.setSafeContent
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import org.robolectric.annotation.Config

class RoomListViewTest : RobolectricTest() {
    @Config(qualifiers = "h1024dp")
    @Test
    fun `displaying the view automatically sends a couple of UpdateVisibleRangeEvents`() = runAndroidComposeUiTest {
        val eventsRecorder = EventsRecorder<RoomListEvent>()
        setRoomListView(
            state = aRoomListState(
                contentState = aRoomsContentState(securityBannerState = SecurityBannerState.RecoveryKeyConfirmation),
                eventSink = eventsRecorder,
            )
        )

        // The banner is not included in the range, only the rooms are
        eventsRecorder.assertList(
            listOf(
                RoomListEvent.UpdateVisibleRange(0..4),
            )
        )
    }

    @Test
    fun `collapsed low priority section keeps tagged favourites visible and reports unread rooms`() = runAndroidComposeUiTest {
        val events = EventsRecorder<RoomListEvent>()
        setRoomListView(
            state = aRoomListState(
                contentState = aRoomsContentState(
                    summaries = persistentListOf(
                        aRoomListRoomSummary(id = "!low:domain", name = "Hidden room", isMarkedUnread = true).copy(isLowPriority = true),
                        aRoomListRoomSummary(id = "!fav:domain", name = "Visible favourite", isFavorite = true).copy(isLowPriority = true),
                    ),
                ),
                eventSink = { if (it !is RoomListEvent.UpdateVisibleRange) events(it) },
            ),
        )
        onNodeWithText("Hidden room").assertDoesNotExist()
        onNodeWithText("Visible favourite").assertIsDisplayed()
        onNodeWithText("1 unread conversation").assertIsDisplayed()
        clickOn(R.string.screen_roomlist_low_priority)
        events.assertSingle(RoomListEvent.SetLowPriorityRoomsExpanded(true))
    }

    @Test
    fun `a collapsed page of low priority rooms can paginate without subscribing to hidden rooms`() = runAndroidComposeUiTest {
        val events = EventsRecorder<RoomListEvent>()
        setRoomListView(
            state = aRoomListState(
                contentState = aRoomsContentState(
                    summaries = persistentListOf(
                        aRoomListRoomSummary(id = "!low1:domain", name = "Hidden first room").copy(isLowPriority = true),
                        aRoomListRoomSummary(id = "!low2:domain", name = "Hidden last room").copy(isLowPriority = true),
                    ),
                ),
                eventSink = events,
            ),
        )

        onNodeWithText("Hidden last room").assertDoesNotExist()
        events.assertSingle(RoomListEvent.UpdateVisibleRange(1..1, visibleRoomIds = emptyList()))
    }

    @Test
    fun `shortcut jumps past normal rooms to the collapsed low priority section`() = runAndroidComposeUiTest {
        val normalRooms = List(25) { aRoomListRoomSummary(id = "!room$it:domain", name = "Room $it") }
        val lowPriorityRoom = aRoomListRoomSummary(id = "!low:domain", name = "Low priority room").copy(isLowPriority = true)
        setRoomListView(
            state = aRoomListState(
                contentState = aRoomsContentState(summaries = (normalRooms + lowPriorityRoom).toImmutableList()),
            ),
        )

        onNodeWithText("Low priority").assertDoesNotExist()
        clickOn(R.string.screen_roomlist_jump_to_low_priority)
        onNodeWithText("Low priority").assertIsDisplayed()
        onNodeWithText("Low priority room").assertDoesNotExist()
    }

    @Test
    fun `unread filter shows low priority conversations even while the section is collapsed`() = runAndroidComposeUiTest {
        setRoomListView(
            state = aRoomListState(
                filtersState = aRoomListFiltersState(
                    filterSelectionStates = listOf(FilterSelectionState(RoomListFilter.Unread, isSelected = true)),
                ),
                contentState = aLowPriorityContent(),
            ),
        )

        onNodeWithText("Low priority room").assertIsDisplayed()
    }

    @Test
    fun `selected Space shows low priority conversations even while the section is collapsed`() = runAndroidComposeUiTest {
        setRoomListView(
            state = aRoomListState(
                spaceFiltersState = aSelectedSpaceFiltersState(),
                contentState = aLowPriorityContent(),
            ),
        )

        onNodeWithText("Low priority room").assertIsDisplayed()
    }

    private fun aLowPriorityContent() = aRoomsContentState(
        summaries = persistentListOf(
            aRoomListRoomSummary(id = "!low:domain", name = "Low priority room", isMarkedUnread = true).copy(isLowPriority = true),
        ),
    )

    @Test
    fun `disabling low priority grouping returns unread rooms to the main list`() = runAndroidComposeUiTest {
        setRoomListView(
            state = aRoomListState(
                contentState = aRoomsContentState(
                    summaries = persistentListOf(
                        aRoomListRoomSummary(id = "!low:domain", name = "Low priority room", isMarkedUnread = true).copy(isLowPriority = true),
                    ),
                ).copy(lowPrioritySectionEnabled = false),
            ),
        )

        onNodeWithText("Low priority room").assertIsDisplayed()
        onNodeWithText("1 unread conversation").assertDoesNotExist()
    }

    @Test
    fun `collapsed low priority section can hide the unread count`() = runAndroidComposeUiTest {
        setRoomListView(
            state = aRoomListState(
                contentState = aRoomsContentState(
                    summaries = persistentListOf(
                        aRoomListRoomSummary(id = "!low:domain", name = "Low priority room", isMarkedUnread = true).copy(isLowPriority = true),
                    ),
                ).copy(showLowPriorityUnreadCount = false),
            ),
        )

        onNodeWithText("Low priority room").assertDoesNotExist()
        onNodeWithText("1 unread conversation").assertDoesNotExist()
        clickOn(R.string.screen_roomlist_low_priority)
    }

    @Test
    fun `favourites appear above recent rooms in a stable order with a pin`() = runAndroidComposeUiTest {
        setRoomListView(
            state = aRoomListState(
                contentState = aRoomsContentState(
                    summaries = persistentListOf(
                        aRoomListRoomSummary(id = "!recent:domain", name = "Recent room"),
                        aRoomListRoomSummary(id = "!z:domain", name = "Second favourite", isFavorite = true),
                        aRoomListRoomSummary(id = "!a:domain", name = "First favourite", isFavorite = true),
                    ),
                ),
            ),
        )

        val firstFavourite = onNodeWithText("First favourite").getUnclippedBoundsInRoot().top
        val secondFavourite = onNodeWithText("Second favourite").getUnclippedBoundsInRoot().top
        val recentRoom = onNodeWithText("Recent room").getUnclippedBoundsInRoot().top
        assertThat(firstFavourite.value).isLessThan(secondFavourite.value)
        assertThat(secondFavourite.value).isLessThan(recentRoom.value)
        onNodeWithText("Pinned favourites").assertIsDisplayed()
        onAllNodesWithContentDescription("Pinned favourite", useUnmergedTree = true).assertCountEquals(2)
    }

    @Test
    fun `Matrix favourite order comes before favourites without an order`() = runAndroidComposeUiTest {
        setRoomListView(
            state = aRoomListState(
                contentState = aRoomsContentState(
                    summaries = persistentListOf(
                        aRoomListRoomSummary(id = "!a:domain", name = "Unordered favourite", isFavorite = true),
                        aRoomListRoomSummary(id = "!b:domain", name = "Later favourite", isFavorite = true).copy(favouriteOrder = 0.75),
                        aRoomListRoomSummary(id = "!z:domain", name = "Earlier favourite", isFavorite = true).copy(favouriteOrder = 0.25),
                    ),
                ),
            ),
        )

        val earlier = onNodeWithText("Earlier favourite").getUnclippedBoundsInRoot().top
        val later = onNodeWithText("Later favourite").getUnclippedBoundsInRoot().top
        val unordered = onNodeWithText("Unordered favourite").getUnclippedBoundsInRoot().top
        assertThat(earlier.value).isLessThan(later.value)
        assertThat(later.value).isLessThan(unordered.value)
    }

    @Test
    fun `disabling favourite grouping restores the source order`() = runAndroidComposeUiTest {
        setRoomListView(
            state = aRoomListState(
                contentState = aRoomsContentState(
                    summaries = persistentListOf(
                        aRoomListRoomSummary(id = "!recent:domain", name = "Recent room"),
                        aRoomListRoomSummary(id = "!fav:domain", name = "Favourite room", isFavorite = true),
                    ),
                ).copy(showFavouriteRoomsAtTop = false),
            ),
        )

        val recentRoom = onNodeWithText("Recent room").getUnclippedBoundsInRoot().top
        val favouriteRoom = onNodeWithText("Favourite room").getUnclippedBoundsInRoot().top
        assertThat(recentRoom.value).isLessThan(favouriteRoom.value)
        onNodeWithText("Pinned favourites").assertDoesNotExist()
    }

    @Test
    fun `clicking on close recovery key banner emits the expected Event`() = runAndroidComposeUiTest {
        val eventsRecorder = EventsRecorder<RoomListEvent>()
        setRoomListView(
            state = aRoomListState(
                contentState = aRoomsContentState(securityBannerState = SecurityBannerState.RecoveryKeyConfirmation),
                // Ignore the visible range updates, which are also emitted when the banner is shrinking
                eventSink = { event ->
                    if (event !is RoomListEvent.UpdateVisibleRange) {
                        eventsRecorder(event)
                    }
                },
            )
        )

        val close = activity!!.getString(CommonStrings.action_close)
        onNodeWithContentDescription(close).performClick()
        eventsRecorder.assertSingle(RoomListEvent.DismissBanner)
    }

    @Test
    fun `clicking on close setup key banner emits the expected Event`() = runAndroidComposeUiTest {
        val eventsRecorder = EventsRecorder<RoomListEvent>()
        setRoomListView(
            state = aRoomListState(
                contentState = aRoomsContentState(securityBannerState = SecurityBannerState.SetUpRecovery),
                // Ignore the visible range updates, which are also emitted when the banner is shrinking
                eventSink = { event ->
                    if (event !is RoomListEvent.UpdateVisibleRange) {
                        eventsRecorder(event)
                    }
                },
            )
        )

        val close = activity!!.getString(CommonStrings.action_close)
        onNodeWithContentDescription(close).performClick()
        eventsRecorder.assertSingle(RoomListEvent.DismissBanner)
    }

    @Test
    fun `clicking on close swipe avatar banner emits the expected Event`() = runAndroidComposeUiTest {
        val eventsRecorder = EventsRecorder<RoomListEvent>()
        setRoomListView(
            state = aRoomListState(
                contentState = aRoomsContentState(showSwipeAvatarBanner = true),
                // Ignore the visible range updates, which are also emitted when the banner is shrinking
                eventSink = { event ->
                    if (event !is RoomListEvent.UpdateVisibleRange) {
                        eventsRecorder(event)
                    }
                },
            )
        )

        eventsRecorder.assertEmpty()
        val close = activity!!.getString(CommonStrings.action_close)
        onNodeWithContentDescription(close).performClick()
        eventsRecorder.assertSingle(RoomListEvent.DismissSwipeAvatarBanner)
    }

    @Test
    fun `clicking on continue recovery key banner invokes the expected callback`() = runAndroidComposeUiTest {
        val eventsRecorder = EventsRecorder<RoomListEvent>()
        ensureCalledOnce { callback ->
            setRoomListView(
                state = aRoomListState(
                    contentState = aRoomsContentState(securityBannerState = SecurityBannerState.RecoveryKeyConfirmation),
                    eventSink = eventsRecorder,
                ),
                onConfirmRecoveryKeyClick = callback,
            )

            // Remove automatic initial events
            eventsRecorder.clear()

            clickOn(CommonStrings.action_continue)

            eventsRecorder.assertEmpty()
        }
    }

    @Test
    fun `clicking on continue setup key banner invokes the expected callback`() = runAndroidComposeUiTest {
        val eventsRecorder = EventsRecorder<RoomListEvent>()
        ensureCalledOnce { callback ->
            setRoomListView(
                state = aRoomListState(
                    contentState = aRoomsContentState(securityBannerState = SecurityBannerState.SetUpRecovery),
                    eventSink = eventsRecorder,
                ),
                onSetUpRecoveryClick = callback,
            )
            // Remove automatic initial events
            eventsRecorder.clear()
            clickOn(R.string.banner_set_up_recovery_submit)
            eventsRecorder.assertEmpty()
        }
    }

    @Test
    fun `clicking on start chat when the session has no room invokes the expected callback`() = runAndroidComposeUiTest {
        val eventsRecorder = EventsRecorder<RoomListEvent>(expectEvents = false)
        ensureCalledOnce { callback ->
            setRoomListView(
                state = aRoomListState(
                    eventSink = eventsRecorder,
                    contentState = anEmptyContentState(),
                ),
                onCreateRoomClick = callback,
            )
            clickOn(CommonStrings.action_start_chat)
        }
    }

    @Test
    fun `clicking on a room invokes the expected callback`() = runAndroidComposeUiTest {
        val eventsRecorder = EventsRecorder<RoomListEvent>()
        val state = aRoomListState(
            eventSink = eventsRecorder,
        )
        val room0 = state.contentAsRooms().summaries.first {
            it.displayType == RoomSummaryDisplayType.ROOM
        }
        ensureCalledOnceWithParam(room0.roomId) { callback ->
            setRoomListView(
                state = state,
                onRoomClick = callback,
            )

            // Remove automatic initial events
            eventsRecorder.clear()

            onNodeWithText(room0.latestEvent.content().toString()).performClick()
        }

        eventsRecorder.assertEmpty()
    }

    @Test
    fun `clicking on a room twice invokes the expected callback only once`() = runAndroidComposeUiTest {
        val eventsRecorder = EventsRecorder<RoomListEvent>()
        val state = aRoomListState(
            eventSink = eventsRecorder,
        )
        val room0 = state.contentAsRooms().summaries.first {
            it.displayType == RoomSummaryDisplayType.ROOM
        }
        ensureCalledOnceWithParam(room0.roomId) { callback ->
            setRoomListView(
                state = state,
                onRoomClick = callback,
            )
            // Remove automatic initial events
            eventsRecorder.clear()
            onNodeWithText(room0.latestEvent.content().toString())
                .performClick()
                .performClick()
        }
        eventsRecorder.assertEmpty()
    }

    @Test
    fun `long clicking on a room emits the expected Event`() = runAndroidComposeUiTest {
        val eventsRecorder = EventsRecorder<RoomListEvent>()
        val state = aRoomListState(
            eventSink = eventsRecorder,
        )
        val room0 = state.contentAsRooms().summaries.first {
            it.displayType == RoomSummaryDisplayType.ROOM
        }
        setRoomListView(
            state = state,
        )
        // Remove automatic initial events
        eventsRecorder.clear()

        onNodeWithText(room0.latestEvent.content().toString()).performTouchInput { longClick() }
        eventsRecorder.assertSingle(RoomListEvent.ShowContextMenu(room0))
    }

    @Test
    fun `clicking on a room setting invokes the expected callback and emits expected Event`() = runAndroidComposeUiTest {
        val eventsRecorder = EventsRecorder<RoomListEvent>()
        val state = aRoomListState(
            contextMenu = aContextMenuShown(),
            eventSink = eventsRecorder,
        )
        val room0 = (state.contextMenu as RoomListState.ContextMenu.Shown).roomId
        ensureCalledOnceWithParam(room0) { callback ->
            setRoomListView(
                state = state,
                onRoomSettingsClick = callback,
            )

            // Remove automatic initial events
            eventsRecorder.clear()

            clickOn(CommonStrings.common_settings)
        }

        eventsRecorder.assertSingle(RoomListEvent.HideContextMenu)
    }

    @Test
    fun `clicking on accept and decline invite emits the expected Events`() = runAndroidComposeUiTest {
        val eventsRecorder = EventsRecorder<RoomListEvent>()
        val state = aRoomListState(
            eventSink = eventsRecorder,
        )
        val invitedRoom = state.contentAsRooms().summaries.first {
            it.displayType == RoomSummaryDisplayType.INVITE
        }
        setRoomListView(state = state)

        // Remove automatic initial events
        eventsRecorder.clear()

        clickOn(CommonStrings.action_accept)
        clickOn(CommonStrings.action_decline)
        eventsRecorder.assertList(
            listOf(
                RoomListEvent.AcceptInvite(invitedRoom),
                RoomListEvent.ShowDeclineInviteMenu(invitedRoom),
            )
        )
    }

    @Test
    fun `clicking on add account in the multi-account announcement emits the expected Event and invokes the callback`() = runAndroidComposeUiTest {
        val eventsRecorder = EventsRecorder<HomeEvent>()
        ensureCalledOnce { callback ->
            setRoomListView(
                state = aRoomListState(),
                showMultiAccountAnnouncement = true,
                homeEventSink = eventsRecorder,
                onAddAccountClick = callback,
            )
            clickOn(R.string.screen_multi_account_announcement_action)
            // Wait for the bottom sheet to be hidden
            waitForIdle()
        }
        eventsRecorder.assertSingle(HomeEvent.DismissMultiAccountAnnouncement)
    }
}

private fun AndroidComposeUiTest<ComponentActivity>.setRoomListView(
    state: RoomListState,
    onRoomClick: (RoomId) -> Unit = EnsureNeverCalledWithParam(),
    onSettingsClick: () -> Unit = EnsureNeverCalled(),
    onSetUpRecoveryClick: () -> Unit = EnsureNeverCalled(),
    onConfirmRecoveryKeyClick: () -> Unit = EnsureNeverCalled(),
    onCreateRoomClick: () -> Unit = EnsureNeverCalled(),
    onCreateSpaceClick: () -> Unit = EnsureNeverCalled(),
    onRoomSettingsClick: (RoomId) -> Unit = EnsureNeverCalledWithParam(),
    onMenuActionClick: (RoomListMenuAction) -> Unit = EnsureNeverCalledWithParam(),
    onReportRoomClick: (RoomId) -> Unit = EnsureNeverCalledWithParam(),
    onDeclineInviteAndBlockUser: (RoomListRoomSummary) -> Unit = EnsureNeverCalledWithParam(),
    onAddAccountClick: () -> Unit = EnsureNeverCalled(),
    showMultiAccountAnnouncement: Boolean = false,
    homeEventSink: (HomeEvent) -> Unit = {},
) {
    setSafeContent {
        HomeView(
            homeState = aHomeState(
                roomListState = state,
                showMultiAccountAnnouncement = showMultiAccountAnnouncement,
                eventSink = homeEventSink,
            ),
            onRoomClick = { roomId, _ -> onRoomClick(roomId) },
            onSettingsClick = onSettingsClick,
            onAddAccountClick = onAddAccountClick,
            onSwitchToAccount = EnsureNeverCalledWithParam(),
            onSetUpRecoveryClick = onSetUpRecoveryClick,
            onConfirmRecoveryKeyClick = onConfirmRecoveryKeyClick,
            onStartChatClick = onCreateRoomClick,
            onCreateSpaceClick = onCreateSpaceClick,
            onRoomSettingsClick = onRoomSettingsClick,
            onMenuActionClick = onMenuActionClick,
            onDeclineInviteAndBlockUser = onDeclineInviteAndBlockUser,
            onReportRoomClick = onReportRoomClick,
            acceptDeclineInviteView = {},
            leaveRoomView = {},
        )
    }
}
