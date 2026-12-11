/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package io.element.android.features.messages.impl.messagecomposer

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import io.element.android.compound.tokens.generated.CompoundIcons
import io.element.android.features.messages.impl.R
import io.element.android.features.messages.impl.attachments.preview.imageeditor.AttachmentImageEditorState
import io.element.android.features.messages.impl.attachments.preview.imageeditor.AttachmentImageEditorView
import io.element.android.features.messages.impl.attachments.preview.imageeditor.AttachmentImageEdits
import io.element.android.libraries.designsystem.preview.ElementPreview
import io.element.android.libraries.designsystem.preview.PreviewsDayNight
import io.element.android.libraries.designsystem.theme.components.Icon
import io.element.android.libraries.designsystem.theme.components.Text
import io.element.android.libraries.designsystem.theme.components.TextField
import io.element.android.libraries.matrix.api.room.PackSticker
import io.element.android.libraries.preferences.api.store.PersonalStickerPack
import io.element.android.libraries.preferences.api.store.localStickerFileName
import io.element.android.libraries.ui.strings.CommonStrings
import java.io.File

@Composable
internal fun PersonalStickerPackControls(state: MessageComposerState) {
    var managing by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var previewUrl by rememberSaveable(editingId) { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    TextButton(onClick = { managing = true }) { Text(stringResource(R.string.screen_room_personal_sticker_packs)) }
    if (!managing) return

    val pack = state.personalStickerPacks.find { it.id == editingId }
    val importPack = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { state.eventSink(MessageComposerEvent.ImportPersonalStickerPack(it)) }
    }
    val exportPack = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null && pack != null) {
            state.eventSink(MessageComposerEvent.ExportPersonalStickerPack(pack, uri))
        }
    }
    val chooseImage = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && pack != null) state.eventSink(MessageComposerEvent.PreviewLocalSticker(pack.id, uri))
    }
    val closeEditor = { editing = false }
    if (editing) {
        val draft = state.localStickerDraft?.takeIf { it.packId == editingId }
        if (draft != null) {
            LocalStickerSaveDialog(
                draft = draft,
                onCrop = { state.eventSink(MessageComposerEvent.CropLocalSticker(it)) },
                onSave = { state.eventSink(MessageComposerEvent.SaveLocalSticker(it)) },
                onDismiss = { state.eventSink(MessageComposerEvent.DismissLocalStickerDraft) },
            )
            return
        }
        val preview = pack?.stickers?.find { it.url == previewUrl }
        if (preview != null) {
            StickerPreviewDialog(
                sticker = preview,
                state = state,
                onDismiss = { previewUrl = null },
                onSend = {
                    previewUrl = null
                    managing = false
                    closeEditor()
                    state.eventSink(
                        if (preview.url.localStickerFileName() != null) {
                            MessageComposerEvent.SendLocalSticker(preview)
                        } else {
                            MessageComposerEvent.SendSticker(preview)
                        }
                    )
                },
            )
            return
        }
        PersonalStickerPackEditor(
            name = name,
            onNameChange = { name = it },
            existingPack = pack,
            onSave = {
                if (editingId == null) {
                    state.eventSink(MessageComposerEvent.CreatePersonalStickerPack(name))
                } else if (pack != null) {
                    state.eventSink(MessageComposerEvent.RenamePersonalStickerPack(pack, name))
                }
                closeEditor()
            },
            onDelete = { target ->
                state.eventSink(MessageComposerEvent.DeletePersonalStickerPack(target))
                closeEditor()
            },
            canPreviewStickers = state.canSendPackStickers,
            onPreviewSticker = { previewUrl = it.url },
            onChooseImage = { chooseImage.launch(arrayOf("image/png", "image/jpeg", "image/webp", "image/gif")) },
            onEditStickerImage = { target, sticker ->
                state.eventSink(MessageComposerEvent.EditSavedLocalSticker(target.id, sticker.url))
            },
            onEditSticker = { target, sticker, description, associatedEmoji ->
                state.eventSink(MessageComposerEvent.EditPersonalPackSticker(target.id, sticker.url, description, associatedEmoji))
            },
            onMoveSticker = { target, sticker, earlier ->
                state.eventSink(MessageComposerEvent.MovePersonalPackSticker(target.id, sticker.url, earlier))
            },
            onRemoveSticker = { target, sticker ->
                state.eventSink(MessageComposerEvent.RemovePersonalPackSticker(target.id, sticker.url))
            },
            onExport = { exportPack.launch("sticker-pack.json") },
            canPublish = state.canPublishPersonalStickerPacks && !state.isPublishingPersonalStickerPack,
            onPublish = { state.eventSink(MessageComposerEvent.PublishPersonalStickerPack(it.id)) },
            onDismiss = closeEditor,
        )
    } else {
        AlertDialog(
            onDismissRequest = { managing = false },
            title = { Text(stringResource(R.string.screen_room_personal_sticker_packs)) },
            text = {
                Column {
                    Text(stringResource(R.string.screen_room_personal_sticker_packs_local))
                    TextButton(
                        enabled = state.personalStickerPacks.size < 32,
                        onClick = { importPack.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                    ) { Text(stringResource(R.string.screen_room_import_sticker_pack)) }
                    LazyColumn(modifier = Modifier.heightIn(max = 240.dp)) {
                        items(state.personalStickerPacks, key = PersonalStickerPack::id) { current ->
                            TextButton(onClick = {
                                editingId = current.id
                                name = current.name
                                editing = true
                            }) { Text(current.name) }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = state.personalStickerPacks.size < 32,
                    onClick = {
                        editingId = null
                        name = ""
                        editing = true
                    },
                ) { Text(stringResource(R.string.screen_room_create_personal_sticker_pack)) }
            },
            dismissButton = {
                TextButton(onClick = { managing = false }) { Text(stringResource(CommonStrings.action_close)) }
            },
        )
    }
}

@Composable
private fun PersonalStickerPackEditor(
    name: String,
    onNameChange: (String) -> Unit,
    existingPack: PersonalStickerPack?,
    onSave: () -> Unit,
    onDelete: (PersonalStickerPack) -> Unit,
    onDismiss: () -> Unit,
    onExport: () -> Unit = {},
    canPublish: Boolean = false,
    onPublish: (PersonalStickerPack) -> Unit = {},
    canPreviewStickers: Boolean = false,
    onChooseImage: () -> Unit = {},
    onPreviewSticker: (PackSticker) -> Unit = {},
    onEditStickerImage: (PersonalStickerPack, PackSticker) -> Unit = { _, _ -> },
    onEditSticker: (PersonalStickerPack, PackSticker, String, String) -> Unit = { _, _, _, _ -> },
    onMoveSticker: (PersonalStickerPack, PackSticker, Boolean) -> Unit = { _, _, _ -> },
    onRemoveSticker: (PersonalStickerPack, PackSticker) -> Unit = { _, _ -> },
) {
    var describingUrl by rememberSaveable(existingPack?.id) { mutableStateOf<String?>(null) }
    var description by rememberSaveable(existingPack?.id) { mutableStateOf("") }
    var associatedEmoji by rememberSaveable(existingPack?.id) { mutableStateOf("") }
    val stickerToDescribe = existingPack?.stickers?.find { it.url == describingUrl }
    if (existingPack != null && stickerToDescribe != null) {
        StickerDetailsDialog(
            description = description,
            onDescriptionChange = { description = it.take(1024) },
            associatedEmoji = associatedEmoji,
            onAssociatedEmojiChange = { associatedEmoji = it.take(64) },
            onSave = {
                onEditSticker(existingPack, stickerToDescribe, description, associatedEmoji)
                describingUrl = null
            },
            onDismiss = { describingUrl = null },
        )
        return
    }
    var confirmingPublish by rememberSaveable(existingPack?.id) { mutableStateOf(false) }
    if (confirmingPublish && existingPack != null) {
        PublishStickerPackDialog(
            onPublish = {
                confirmingPublish = false
                onPublish(existingPack)
            },
            onDismiss = { confirmingPublish = false },
            enabled = canPublish,
        )
        return
    }
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }
    if (confirmingDelete && existingPack != null) {
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text(stringResource(R.string.screen_room_delete_personal_sticker_pack, existingPack.name)) },
            confirmButton = {
                TextButton(onClick = { onDelete(existingPack) }) { Text(stringResource(CommonStrings.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDelete = false }) { Text(stringResource(CommonStrings.action_cancel)) }
            },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.screen_room_personal_sticker_pack_name)) },
        text = {
            Column {
                TextField(
                    value = name,
                    onValueChange = { onNameChange(it.take(80)) },
                    label = stringResource(R.string.screen_room_personal_sticker_pack_name),
                    singleLine = true,
                )
                if (existingPack != null) {
                    TextButton(onClick = onChooseImage, enabled = existingPack.stickers.size < 100) {
                        Text(stringResource(R.string.screen_room_add_local_sticker))
                    }
                    LazyColumn(modifier = Modifier.heightIn(max = 160.dp)) {
                        itemsIndexed(existingPack.stickers, key = { _, sticker -> sticker.url }) { index, sticker ->
                            Column {
                                Row {
                                    TextButton(
                                        enabled = canPreviewStickers || sticker.url.localStickerFileName() != null,
                                        onClick = { onPreviewSticker(sticker) },
                                        modifier = Modifier.weight(1f),
                                    ) { Text(sticker.body.ifBlank { sticker.shortcode }) }
                                    if (sticker.url.localStickerFileName()?.substringAfterLast('.') in listOf("png", "jpg")) {
                                        IconButton(onClick = { onEditStickerImage(existingPack, sticker) }) {
                                            Icon(
                                                imageVector = CompoundIcons.Image(),
                                                contentDescription = stringResource(R.string.screen_room_edit_saved_sticker_image),
                                            )
                                        }
                                    }
                                    IconButton(onClick = {
                                        description = sticker.body
                                    associatedEmoji = sticker.associatedEmoji.orEmpty()
                                        describingUrl = sticker.url
                                    }) {
                                        Icon(
                                            imageVector = CompoundIcons.Edit(),
                                            contentDescription = stringResource(R.string.screen_room_edit_sticker_details),
                                        )
                                    }
                                }
                                Row {
                                    IconButton(
                                        enabled = index > 0,
                                        onClick = { onMoveSticker(existingPack, sticker, true) },
                                    ) {
                                        Icon(
                                            imageVector = CompoundIcons.ChevronUp(),
                                            contentDescription = stringResource(R.string.a11y_move_sticker_up, sticker.body.ifBlank { sticker.shortcode }),
                                        )
                                    }
                                    IconButton(
                                        enabled = index < existingPack.stickers.lastIndex,
                                        onClick = { onMoveSticker(existingPack, sticker, false) },
                                    ) {
                                        Icon(
                                            imageVector = CompoundIcons.ChevronDown(),
                                            contentDescription = stringResource(R.string.a11y_move_sticker_down, sticker.body.ifBlank { sticker.shortcode }),
                                        )
                                    }
                                    TextButton(onClick = { onRemoveSticker(existingPack, sticker) }) {
                                        Text(stringResource(CommonStrings.action_remove))
                                    }
                                }
                            }
                        }
                    }
                    if (canPublish && existingPack.stickers.any { it.url.startsWith("mxc://") }) {
                        TextButton(onClick = { confirmingPublish = true }) {
                            Text(stringResource(R.string.screen_room_publish_sticker_pack))
                        }
                    }
                    TextButton(onClick = onExport) { Text(stringResource(R.string.screen_room_export_sticker_pack)) }
                    TextButton(onClick = { confirmingDelete = true }) { Text(stringResource(CommonStrings.action_delete)) }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && name.none(Char::isISOControl),
                onClick = onSave,
            ) { Text(stringResource(CommonStrings.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonStrings.action_cancel)) }
        },
    )
}

@Composable
private fun PublishStickerPackDialog(onPublish: () -> Unit, onDismiss: () -> Unit, enabled: Boolean) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.screen_room_publish_sticker_pack)) },
        text = { Text(stringResource(R.string.screen_room_publish_sticker_pack_visibility)) },
        confirmButton = {
            TextButton(onClick = onPublish, enabled = enabled) {
                Text(stringResource(R.string.screen_room_publish_sticker_pack))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonStrings.action_cancel)) }
        },
    )
}

@PreviewsDayNight
@Composable
internal fun PublishStickerPackDialogPreview() = ElementPreview {
    PublishStickerPackDialog({}, {}, enabled = true)
}

@Composable
private fun LocalStickerSaveDialog(
    draft: LocalStickerDraft,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
    onCrop: (AttachmentImageEdits) -> Unit = {},
) {
    var cropping by remember { mutableStateOf(false) }
    var edits by remember { mutableStateOf(AttachmentImageEdits()) }
    var description by rememberSaveable(draft.packId) { mutableStateOf("") }
    val defaultDescription = stringResource(R.string.screen_room_local_sticker_unnamed)
    val media = draft.editableMedia
    val isReplacing = draft.replacingReference != null
    if (cropping && media != null) {
        Dialog(onDismissRequest = { cropping = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            AttachmentImageEditorView(
                state = AttachmentImageEditorState(media, edits, previewDebug = false),
                onCropRectChange = { edits = edits.copy(cropRect = it) },
                onRotateClick = { edits = edits.rotateAntiClockwise() },
                onFlipHorizontallyClick = { edits = edits.flipHorizontally() },
                onFlipVerticallyClick = { edits = edits.flipVertically() },
                onCancelClick = { cropping = false },
                onResetClick = { edits = AttachmentImageEdits() },
                onDoneClick = {
                    cropping = false
                    onCrop(edits)
                },
            )
        }
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (isReplacing) R.string.screen_room_edit_saved_sticker_image else R.string.screen_room_add_local_sticker))
        },
        text = {
            Column {
                AsyncImage(
                    model = draft.image.uri,
                    contentDescription = null,
                    modifier = Modifier.fillMaxWidth().height(144.dp),
                )
                if (media != null) {
                    TextButton(
                        enabled = !draft.applyingCrop,
                        onClick = {
                            edits = AttachmentImageEdits()
                            cropping = true
                        },
                    ) { Text(stringResource(R.string.screen_room_local_sticker_crop)) }
                    Row {
                        listOf(512, 1024).forEach { pixels ->
                            TextButton(
                                enabled = !draft.applyingCrop,
                                onClick = { onCrop(AttachmentImageEdits(maxOutputSide = pixels)) },
                                modifier = Modifier.weight(1f),
                            ) { Text(stringResource(R.string.screen_room_resize_local_sticker, pixels)) }
                        }
                    }
                }
                if (!isReplacing) {
                    TextField(
                        value = description,
                        onValueChange = { description = it.take(1024) },
                        label = stringResource(CommonStrings.common_description),
                        singleLine = true,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !draft.applyingCrop && if (isReplacing) draft.hasImageEdits else description.trim().none(Char::isISOControl),
                onClick = { onSave(description.ifBlank { defaultDescription }) },
            ) { Text(stringResource(CommonStrings.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonStrings.action_cancel)) }
        },
    )
}

@Composable
private fun StickerDetailsDialog(
    description: String,
    onDescriptionChange: (String) -> Unit,
    associatedEmoji: String,
    onAssociatedEmojiChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.screen_room_edit_sticker_details)) },
        text = {
            Column {
                TextField(
                    value = description,
                    onValueChange = onDescriptionChange,
                    label = stringResource(CommonStrings.common_description),
                    singleLine = true,
                )
                TextField(
                    value = associatedEmoji,
                    onValueChange = onAssociatedEmojiChange,
                    label = stringResource(R.string.screen_room_sticker_associated_emoji),
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = description.trim().none(Char::isISOControl) && associatedEmoji.trim().none(Char::isISOControl),
                onClick = onSave,
            ) {
                Text(stringResource(CommonStrings.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonStrings.action_cancel)) }
        },
    )
}

@PreviewsDayNight
@Composable
internal fun LocalStickerSaveDialogPreview() = ElementPreview {
    LocalStickerSaveDialog(
        draft = LocalStickerDraft("pack", PrivateStickerImageValidator.StagedImage(File("preview.png"), Uri.EMPTY, "image/png")),
        onSave = {},
        onDismiss = {},
    )
}

@PreviewsDayNight
@Composable
internal fun SavedStickerImageDialogPreview() = ElementPreview {
    LocalStickerSaveDialog(
        draft = LocalStickerDraft(
            packId = "pack",
            image = PrivateStickerImageValidator.StagedImage(File("preview.png"), Uri.EMPTY, "image/png"),
            replacingReference = "local-sticker:00000000-0000-0000-0000-000000000001.png",
            hasImageEdits = true,
        ),
        onSave = {},
        onDismiss = {},
    )
}

@PreviewsDayNight
@Composable
internal fun StickerDetailsDialogPreview() = ElementPreview {
    StickerDetailsDialog("A friendly wave", {}, "👋", {}, {}, {})
}

@PreviewsDayNight
@Composable
internal fun PersonalStickerPackEditorPreview() = ElementPreview {
    PersonalStickerPackEditor("My stickers", {}, PersonalStickerPack("pack", "My stickers"), {}, {}, {})
}

@Composable
internal fun ReceivedStickerPackChooser(state: MessageComposerState) {
    val sticker = state.receivedStickerToSave ?: return
    val dismiss = { state.eventSink(MessageComposerEvent.DismissReceivedStickerPackChooser) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.screen_room_add_sticker_to_pack)) },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 240.dp)) {
                items(state.personalStickerPacks, key = PersonalStickerPack::id) { pack ->
                    TextButton(
                        enabled = pack.stickers.none { it.url == sticker.url },
                        onClick = { state.eventSink(MessageComposerEvent.SaveReceivedStickerToPack(pack.id)) },
                    ) { Text(pack.name) }
                }
            }
        },
        confirmButton = {
            if (state.personalStickerPacks.size < 32) {
                TextButton(onClick = { state.eventSink(MessageComposerEvent.SaveReceivedStickerToPack(null)) }) {
                    Text(stringResource(R.string.screen_room_create_saved_stickers_pack))
                }
            }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(CommonStrings.action_cancel)) } },
    )
}

@PreviewsDayNight
@Composable
internal fun ReceivedStickerPackChooserPreview() = ElementPreview {
    ReceivedStickerPackChooser(
        aMessageComposerState().copy(
            receivedStickerToSave = PackSticker("wave", "A wave", "mxc://example.org/wave", null),
            personalStickerPacks = listOf(PersonalStickerPack("pack", "My stickers")),
        ),
    )
}
