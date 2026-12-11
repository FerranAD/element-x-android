/*
 * Copyright (c) 2025 Element Creations Ltd.
 * Copyright 2022-2025 New Vector Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.messages.impl.messagecomposer

import androidx.compose.runtime.Stable
import io.element.android.libraries.architecture.AsyncAction
import io.element.android.libraries.emoji.api.picker.EmojiPickerState
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.room.PackSticker
import io.element.android.libraries.matrix.api.room.StickerPack
import io.element.android.libraries.mediaviewer.api.local.LocalMedia
import io.element.android.libraries.preferences.api.store.PersonalStickerPack
import io.element.android.libraries.textcomposer.mentions.ResolvedSuggestion
import io.element.android.libraries.textcomposer.model.MessageComposerMode
import io.element.android.libraries.textcomposer.model.TextEditorState
import io.element.android.wysiwyg.display.TextDisplay
import kotlinx.collections.immutable.ImmutableList
import java.io.File

@Stable
data class MessageComposerState(
    val textEditorState: TextEditorState,
    val isFullScreen: Boolean,
    val mode: MessageComposerMode,
    val isInThreadTimeline: Boolean,
    val showAttachmentSourcePicker: Boolean,
    val emojiPickerState: ComposerEmojiPickerState,
    val showTextFormatting: Boolean,
    val canShareLocation: Boolean,
    val suggestions: ImmutableList<ResolvedSuggestion>,
    val resolveMentionDisplay: (String, String) -> TextDisplay,
    val resolveAtRoomMentionDisplay: () -> TextDisplay,
    val slashCommandAction: AsyncAction<Unit>,
    val eventSink: (MessageComposerEvent) -> Unit,
    val receivedStickerToSave: PackSticker? = null,
    val localStickerDraft: LocalStickerDraft? = null,
    val localStickerFile: (String) -> File? = { null },
    val personalStickerPacks: List<PersonalStickerPack> = emptyList(),
    val stickerPacks: AsyncAction<List<StickerPack>> = AsyncAction.Uninitialized,
    val canChoosePrivateStickerImage: Boolean = false,
    val stickerRoomId: RoomId? = null,
    val canPublishPersonalStickerPacks: Boolean = false,
    val isPublishingPersonalStickerPack: Boolean = false,
    val canSendPackStickers: Boolean = false,
    val isSendingSticker: Boolean = false,
    val canChangeStickerPackSubscriptions: Boolean = false,
    val isChangingStickerPackSubscription: Boolean = false,
    val readCachedCatalogueGif: suspend (endpoint: String, id: String) -> ByteArray? = { _, _ -> null },
    val gifThumbnailAutoplay: Boolean = false,
    val recentCatalogueGifs: Map<String, String> = emptyMap(),
    val favouriteCatalogueGifs: Map<String, String> = emptyMap(),
    val gifCatalogueEndpoint: String? = null,
    val favouriteStickerUrls: List<String> = emptyList(),
    val recentStickerUrls: List<String> = emptyList(),
)

sealed interface ComposerEmojiPickerState {
    data object Hidden : ComposerEmojiPickerState
    data object Loading : ComposerEmojiPickerState
    data class Shown(val state: EmojiPickerState) : ComposerEmojiPickerState
}

data class LocalStickerDraft(
    val packId: String,
    val image: PrivateStickerImageValidator.StagedImage,
    val editableMedia: LocalMedia? = null,
    val applyingCrop: Boolean = false,
    val replacingReference: String? = null,
    val hasImageEdits: Boolean = false,
)
