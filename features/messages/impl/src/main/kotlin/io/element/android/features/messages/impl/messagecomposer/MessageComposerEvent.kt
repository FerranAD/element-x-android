/*
 * Copyright (c) 2025 Element Creations Ltd.
 * Copyright 2023-2025 New Vector Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.messages.impl.messagecomposer

import android.net.Uri
import io.element.android.features.messages.impl.attachments.CatalogueGifReference
import io.element.android.features.messages.impl.attachments.preview.imageeditor.AttachmentImageEdits
import io.element.android.libraries.matrix.api.room.PackSticker
import io.element.android.libraries.matrix.api.room.StickerPack
import io.element.android.libraries.preferences.api.store.PersonalStickerPack
import io.element.android.libraries.textcomposer.mentions.ResolvedSuggestion
import io.element.android.libraries.textcomposer.model.MessageComposerMode
import io.element.android.libraries.textcomposer.model.Suggestion

sealed interface MessageComposerEvent {
    data object ToggleFullScreenState : MessageComposerEvent
    data object SendMessage : MessageComposerEvent
    data class SendUri(val uri: Uri) : MessageComposerEvent
    data object CloseSpecialMode : MessageComposerEvent
    data class SetMode(val composerMode: MessageComposerMode) : MessageComposerEvent
    data object AddAttachment : MessageComposerEvent
    data object DismissAttachmentMenu : MessageComposerEvent
    data object OpenEmojiPicker : MessageComposerEvent
    data object DismissEmojiPicker : MessageComposerEvent
    data class ToggleFavouriteSticker(val sticker: PackSticker) : MessageComposerEvent
    data object ClearRecentStickers : MessageComposerEvent
    data object ChooseLocalGif : MessageComposerEvent
    data class SetGifThumbnailAutoplay(val enabled: Boolean) : MessageComposerEvent
    data class ToggleFavouriteCatalogueGif(val endpoint: String, val id: String, val title: String) : MessageComposerEvent
    data class ConfigureGifCatalogue(val endpoint: String?) : MessageComposerEvent
    data class ClearRecentCatalogueGifs(val endpoint: String) : MessageComposerEvent
    data class ClearCatalogueGifCache(val endpoint: String) : MessageComposerEvent
    class PreviewRemoteGif(val reference: CatalogueGifReference, val bytes: ByteArray) : MessageComposerEvent
    data object ChoosePrivateStickerImage : MessageComposerEvent
    data class CreatePersonalStickerPack(val name: String) : MessageComposerEvent
    data class RenamePersonalStickerPack(val pack: PersonalStickerPack, val name: String) : MessageComposerEvent
    data class DeletePersonalStickerPack(val pack: PersonalStickerPack) : MessageComposerEvent
    data class ChoosePackForReceivedSticker(val sticker: PackSticker) : MessageComposerEvent
    data object DismissReceivedStickerPackChooser : MessageComposerEvent
    data class SaveReceivedStickerToPack(val packId: String?) : MessageComposerEvent
    data class AddPersonalPackSticker(val packId: String, val sticker: PackSticker) : MessageComposerEvent
    sealed interface OpenLocalStickerDraft : MessageComposerEvent {
        val packId: String
    }

    data class PreviewLocalSticker(override val packId: String, val uri: Uri) : OpenLocalStickerDraft
    data class EditSavedLocalSticker(override val packId: String, val reference: String) : OpenLocalStickerDraft
    data class CropLocalSticker(val edits: AttachmentImageEdits) : MessageComposerEvent
    data class SaveLocalSticker(val description: String) : MessageComposerEvent
    data object DismissLocalStickerDraft : MessageComposerEvent
    data class SendLocalSticker(val sticker: PackSticker) : MessageComposerEvent
    sealed interface UpdateRoomStickerPack : MessageComposerEvent {
        val pack: StickerPack
    }

    data class RenameRoomStickerPack(override val pack: StickerPack, val name: String) : UpdateRoomStickerPack
    data class EditRoomStickerDescription(override val pack: StickerPack, val sticker: PackSticker, val description: String) : UpdateRoomStickerPack
    data class AddRoomStickerPackEntry(override val pack: StickerPack, val sticker: PackSticker) : UpdateRoomStickerPack
    data class RemoveRoomStickerPackEntry(override val pack: StickerPack, val sticker: PackSticker) : UpdateRoomStickerPack
    data class RemovePublishedStickerPack(val pack: StickerPack) : MessageComposerEvent
    data class PublishPersonalStickerPack(val packId: String) : MessageComposerEvent
    data class ImportPersonalStickerPack(val uri: Uri) : MessageComposerEvent
    data class ExportPersonalStickerPack(val pack: PersonalStickerPack, val uri: Uri) : MessageComposerEvent
    data class EditPersonalPackSticker(
        val packId: String,
        val url: String,
        val description: String,
        val associatedEmoji: String,
    ) : MessageComposerEvent
    data class MovePersonalPackSticker(val packId: String, val url: String, val earlier: Boolean) : MessageComposerEvent
    data class RemovePersonalPackSticker(val packId: String, val url: String) : MessageComposerEvent
    data object LoadStickerPacks : MessageComposerEvent
    data class ToggleStickerPackSubscription(val pack: StickerPack) : MessageComposerEvent
    data class SendSticker(val sticker: PackSticker) : MessageComposerEvent
    data object DeleteBackward : MessageComposerEvent
    data class InsertEmoji(val emoji: String) : MessageComposerEvent
    sealed interface PickAttachmentSource : MessageComposerEvent {
        data object FromGallery : PickAttachmentSource
        data object FromFiles : PickAttachmentSource
        data object PhotoFromCamera : PickAttachmentSource
        data object VideoFromCamera : PickAttachmentSource
        data object Location : PickAttachmentSource
        data object Poll : PickAttachmentSource
    }

    data class ToggleTextFormatting(val enabled: Boolean) : MessageComposerEvent
    data class Error(val error: Throwable) : MessageComposerEvent
    data class TypingNotice(val isTyping: Boolean) : MessageComposerEvent
    data class SuggestionReceived(val suggestion: Suggestion?) : MessageComposerEvent
    data class InsertSuggestion(val resolvedSuggestion: ResolvedSuggestion) : MessageComposerEvent
    data object SaveDraft : MessageComposerEvent
    data object ClearSlashError : MessageComposerEvent
}
