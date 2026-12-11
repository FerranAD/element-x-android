/*
 * Copyright (c) 2026 Element Creations Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.messages.impl.messagecomposer

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.element.android.compound.theme.ElementTheme
import io.element.android.compound.tokens.generated.CompoundIcons
import io.element.android.features.messages.impl.R
import io.element.android.libraries.architecture.AsyncAction
import io.element.android.libraries.designsystem.preview.ElementPreview
import io.element.android.libraries.designsystem.preview.PreviewsDayNight
import io.element.android.libraries.designsystem.theme.components.CircularProgressIndicator
import io.element.android.libraries.designsystem.theme.components.Icon
import io.element.android.libraries.designsystem.theme.components.Text
import io.element.android.libraries.designsystem.theme.components.TextField
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.media.MediaSource
import io.element.android.libraries.matrix.api.room.PackSticker
import io.element.android.libraries.matrix.api.room.StickerPack
import io.element.android.libraries.matrixmedia.api.MediaRequestData
import io.element.android.libraries.preferences.api.store.PersonalStickerPack
import io.element.android.libraries.preferences.api.store.localStickerFileName
import io.element.android.libraries.ui.strings.CommonStrings

@Composable
internal fun ComposerStickerTab(state: MessageComposerState) {
    Column {
        PersonalStickerPackControls(state)
        SharedStickerPacks(state)
    }
}

@Composable
private fun SharedStickerPacks(state: MessageComposerState) {
    if (!state.canSendPackStickers) {
        Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.screen_room_stickers_require_unencrypted_room))
            if (state.canChoosePrivateStickerImage) {
                TextButton(onClick = { state.eventSink(MessageComposerEvent.ChoosePrivateStickerImage) }) {
                    Text(stringResource(R.string.screen_room_choose_encrypted_sticker_image))
                }
            }
        }
        if (state.canChoosePrivateStickerImage) {
            val localPacks = state.personalStickerPacks.mapNotNull { pack ->
                val local = pack.stickers.filter { it.url.localStickerFileName() != null }
                if (local.isEmpty()) null else pack.copy(stickers = local)
            }
            if (localPacks.isNotEmpty()) StickerPackGrid(state, emptyList(), localPacks)
        }
        return
    }

    val loadPacks = { state.eventSink(MessageComposerEvent.LoadStickerPacks) }
    when (state.stickerPacks) {
        AsyncAction.Uninitialized -> {
            LaunchedEffect(Unit) { loadPacks() }
            CircularProgressIndicator()
        }
        AsyncAction.Loading -> CircularProgressIndicator()
        is AsyncAction.Failure -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.screen_room_sticker_packs_load_failed))
            TextButton(onClick = loadPacks) { Text(stringResource(CommonStrings.action_retry)) }
        }
        is AsyncAction.Success, is AsyncAction.Confirming -> Unit
    }
    val sharedPacks = (state.stickerPacks as? AsyncAction.Success)?.data.orEmpty()
    val personalPacks = state.personalStickerPacks.filter { it.stickers.isNotEmpty() }
    if (sharedPacks.isNotEmpty() || personalPacks.isNotEmpty()) {
        StickerPackGrid(state, sharedPacks, personalPacks)
    } else if (state.stickerPacks is AsyncAction.Success) {
        Text(stringResource(R.string.screen_room_sticker_packs_empty))
    }
}

@Composable
private fun StickerPackGrid(state: MessageComposerState, sharedPacks: List<StickerPack>, personalPacks: List<PersonalStickerPack>) {
    val available = remember(sharedPacks, personalPacks) {
        buildMap {
            sharedPacks.forEach { pack -> pack.stickers.forEach { put(it.url, it) } }
            personalPacks.forEach { pack -> pack.stickers.forEach { put(it.url, it) } }
        }
    }
    var previewKey by rememberSaveable { mutableStateOf<ArrayList<String>?>(null) }
    previewKey?.let { key ->
        val sticker = (sharedPacks.asSequence().flatMap { it.stickers.asSequence() } +
            personalPacks.asSequence().flatMap { it.stickers.asSequence() })
            .firstOrNull { it.url == key[0] && it.shortcode == key[1] && it.body == key[2] }
        sticker?.let { StickerPreviewDialog(it, state, onDismiss = { previewKey = null }) }
    }
    val onPreview: (PackSticker) -> Unit = { previewKey = arrayListOf(it.url, it.shortcode, it.body) }
    val recentStickers = remember(available, state.recentStickerUrls) { state.recentStickerUrls.mapNotNull(available::get) }
    val favouriteStickers = remember(available, state.favouriteStickerUrls) { state.favouriteStickerUrls.mapNotNull(available::get) }
    var selectedRoomId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedStateKey by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedPack = sharedPacks.firstOrNull { it.roomId.value == selectedRoomId && it.stateKey == selectedStateKey }
    var searchText by rememberSaveable { mutableStateOf("") }
    val query = searchText.trim()
    val visiblePacks = remember(sharedPacks, selectedPack, query) {
        (selectedPack?.let(::listOf) ?: sharedPacks).filterStickerPacks(query)
    }
    val visiblePersonalPacks = remember(personalPacks, selectedPack, query) {
        if (selectedPack == null) personalPacks.filterPersonalStickerPacks(query) else emptyList()
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(64.dp),
        contentPadding = PaddingValues(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            TextField(
                value = searchText,
                onValueChange = { searchText = it },
                label = stringResource(R.string.screen_room_search_stickers),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            )
        }
        if (query.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(stringResource(R.string.screen_room_sticker_favourites_hint), style = ElementTheme.typography.fontBodySmRegular)
            }
        }
        if (sharedPacks.size > 1 || selectedPack != null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                StickerPackMenu(sharedPacks, selectedPack) { pack ->
                    selectedRoomId = pack?.roomId?.value
                    selectedStateKey = pack?.stateKey
                }
            }
        }
        if (query.isEmpty() && selectedPack == null && favouriteStickers.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(stringResource(R.string.screen_room_favourite_stickers), style = ElementTheme.typography.fontBodyMdMedium)
            }
            stickerItems(favouriteStickers, state, onPreview)
        }
        if (query.isEmpty() && selectedPack == null && recentStickers.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.screen_room_recent_stickers))
                    TextButton(onClick = { state.eventSink(MessageComposerEvent.ClearRecentStickers) }) {
                        Text(stringResource(CommonStrings.action_clear))
                    }
                }
            }
            stickerItems(recentStickers, state, onPreview)
        }
        if (visiblePacks.isEmpty() && visiblePersonalPacks.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(stringResource(R.string.screen_room_no_matching_stickers))
            }
        }
        visiblePersonalPacks.forEach { pack ->
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    text = stringResource(R.string.screen_room_local_sticker_pack_title, pack.name),
                    style = ElementTheme.typography.fontBodyMdMedium,
                )
            }
            stickerItems(pack.stickers, state, onPreview)
        }
        visiblePacks.forEach { pack ->
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Text(
                        text = pack.displayName ?: stringResource(R.string.screen_room_sticker_pack_unnamed),
                        style = ElementTheme.typography.fontBodyMdMedium,
                    )
                    if (pack.isSubscribed) {
                        Text(
                            text = stringResource(R.string.screen_room_sticker_pack_subscribed),
                            style = ElementTheme.typography.fontBodySmRegular,
                        )
                    }
                    if (state.canPublishPersonalStickerPacks && pack.roomId == state.stickerRoomId) {
                        RenameRoomStickerPackControl(pack, state)
                        RemovePublishedStickerPackControl(pack, state)
                        val fullPack = sharedPacks.first { it.roomId == pack.roomId && it.stateKey == pack.stateKey }
                        ManageRoomStickerEntriesControl(fullPack, state)
                    }
                    pack.attribution?.let { Text(it, style = ElementTheme.typography.fontBodySmRegular) }
                    if (state.canChangeStickerPackSubscriptions) {
                        TextButton(
                            onClick = { state.eventSink(MessageComposerEvent.ToggleStickerPackSubscription(pack)) },
                            enabled = !state.isChangingStickerPackSubscription,
                        ) {
                            val action = if (pack.isSubscribed) {
                                R.string.screen_room_unsubscribe_sticker_pack
                            } else {
                                R.string.screen_room_subscribe_sticker_pack
                            }
                            Text(stringResource(action))
                        }
                    }
                }
            }
            stickerItems(pack.stickers, state, onPreview)
        }
    }
}

@Composable
private fun RenameRoomStickerPackControl(pack: StickerPack, state: MessageComposerState) {
    var editing by rememberSaveable(pack.stateKey) { mutableStateOf(false) }
    val label = stringResource(R.string.screen_room_rename_room_sticker_pack)
    TextButton(onClick = { editing = true }, enabled = !state.isPublishingPersonalStickerPack) { Text(label) }
    if (editing) {
        RenameRoomStickerPackDialog(
            initialName = pack.displayName,
            onDismiss = { editing = false },
            onSave = { previousName, name ->
                editing = false
                state.eventSink(MessageComposerEvent.RenameRoomStickerPack(pack.copy(displayName = previousName), name))
            },
        )
    }
}

@Composable
private fun RenameRoomStickerPackDialog(initialName: String?, onDismiss: () -> Unit, onSave: (String?, String) -> Unit) {
    val previousName by rememberSaveable { mutableStateOf(initialName) }
    var name by rememberSaveable { mutableStateOf(previousName.orEmpty()) }
    val trimmed = name.trim()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.screen_room_rename_room_sticker_pack)) },
        text = {
            TextField(
                value = name,
                onValueChange = { name = it.take(80) },
                label = stringResource(R.string.screen_room_personal_sticker_pack_name),
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(
                enabled = trimmed.isNotEmpty() && trimmed.length <= 80 && trimmed != previousName && trimmed.none(Char::isISOControl),
                onClick = { onSave(previousName, trimmed) },
            ) { Text(stringResource(CommonStrings.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonStrings.action_cancel)) }
        },
    )
}

@PreviewsDayNight
@Composable
internal fun RenameRoomStickerPackDialogPreview() = ElementPreview {
    RenameRoomStickerPackDialog("Animals", {}, { _, _ -> })
}

@Composable
private fun ManageRoomStickerEntriesControl(pack: StickerPack, state: MessageComposerState) {
    var choosing by rememberSaveable(pack.stateKey) { mutableStateOf(false) }
    var adding by rememberSaveable(pack.stateKey) { mutableStateOf(false) }
    var selectedSourceUrl by rememberSaveable(pack.stateKey) { mutableStateOf<String?>(null) }
    val sources = remember(state.personalStickerPacks, pack.stickers) {
        val existingUrls = pack.stickers.mapTo(mutableSetOf(), PackSticker::url)
        state.personalStickerPacks.asSequence().flatMap { it.stickers.asSequence() }
            .filter { it.url.startsWith("mxc://") && it.url !in existingUrls }
            .distinctBy(PackSticker::url)
            .toList()
    }
    var selectedShortcode by rememberSaveable(pack.stateKey) { mutableStateOf<String?>(null) }
    val sticker = pack.stickers.firstOrNull { it.shortcode == selectedShortcode }
    val label = stringResource(R.string.screen_room_manage_room_stickers)
    TextButton(onClick = { choosing = true }, enabled = !state.isPublishingPersonalStickerPack) { Text(label) }
    if (adding) {
        AddRoomStickerDialog(
            sources = sources,
            selected = sources.firstOrNull { it.url == selectedSourceUrl },
            onSelect = { selectedSourceUrl = it.url },
            onDismiss = {
                if (selectedSourceUrl == null) adding = false
                selectedSourceUrl = null
            },
            onAdd = { source ->
                selectedSourceUrl = null
                adding = false
                choosing = false
                state.eventSink(MessageComposerEvent.AddRoomStickerPackEntry(pack, source))
            },
        )
    } else if (sticker != null) {
        val previousUrl = rememberSaveable(sticker.shortcode) { sticker.url }
        EditRoomStickerDescriptionDialog(
            initialDescription = sticker.body,
            stickerName = sticker.shortcode,
            onRemove = { previousBody ->
                choosing = false
                selectedShortcode = null
                state.eventSink(MessageComposerEvent.RemoveRoomStickerPackEntry(pack, sticker.copy(body = previousBody, url = previousUrl)))
            },
            onDismiss = { selectedShortcode = null },
            onSave = { previousBody, description ->
                choosing = false
                selectedShortcode = null
                state.eventSink(MessageComposerEvent.EditRoomStickerDescription(pack, sticker.copy(body = previousBody, url = previousUrl), description))
            },
        )
    } else if (choosing) {
        AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text(label) },
            text = {
                LazyColumn(Modifier.heightIn(max = 280.dp)) {
                    items(pack.stickers, key = PackSticker::shortcode) { entry ->
                        TextButton(onClick = { selectedShortcode = entry.shortcode }) {
                            Text(entry.body.ifBlank { entry.shortcode })
                        }
                    }
                }
            },
            confirmButton = {
                if (sources.isNotEmpty()) {
                    TextButton(onClick = { adding = true }) { Text(stringResource(R.string.screen_room_add_room_sticker)) }
                }
            },
            dismissButton = {
                TextButton(onClick = { choosing = false }) { Text(stringResource(CommonStrings.action_cancel)) }
            },
        )
    }
}

@Composable
private fun AddRoomStickerDialog(
    sources: List<PackSticker>,
    selected: PackSticker?,
    onSelect: (PackSticker) -> Unit,
    onDismiss: () -> Unit,
    onAdd: (PackSticker) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.screen_room_add_room_sticker)) },
        text = {
            if (selected != null) {
                Text(stringResource(R.string.screen_room_add_room_sticker_confirmation, selected.body.ifBlank { selected.shortcode }))
            } else {
                LazyColumn(Modifier.heightIn(max = 280.dp)) {
                    items(sources, key = PackSticker::url) { source ->
                        TextButton(onClick = { onSelect(source) }) { Text(source.body.ifBlank { source.shortcode }) }
                    }
                }
            }
        },
        confirmButton = {
            if (selected != null) {
                TextButton(onClick = { onAdd(selected) }) { Text(stringResource(R.string.screen_room_confirm_add_room_sticker)) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonStrings.action_cancel)) }
        },
    )
}

@PreviewsDayNight
@Composable
internal fun AddRoomStickerDialogPreview() = ElementPreview {
    AddRoomStickerDialog(emptyList(), PackSticker("cat", "A waving cat", "mxc://example.org/cat", null), {}, {}, {})
}

@Composable
private fun EditRoomStickerDescriptionDialog(
    initialDescription: String,
    stickerName: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
    onRemove: (String) -> Unit,
) {
    val previousBody = rememberSaveable { initialDescription }
    var body by rememberSaveable { mutableStateOf(previousBody) }
    var confirmingRemoval by rememberSaveable { mutableStateOf(false) }
    if (confirmingRemoval) {
        RemoveRoomStickerDialog(previousBody.ifBlank { stickerName }, { confirmingRemoval = false }) { onRemove(previousBody) }
        return
    }
    val trimmed = body.trim()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.screen_room_edit_room_sticker_description)) },
        text = {
            Column {
                TextField(
                    value = body,
                    onValueChange = { body = it.take(1024) },
                    label = stringResource(CommonStrings.common_description),
                    singleLine = true,
                )
                TextButton(onClick = { confirmingRemoval = true }) {
                    Text(stringResource(R.string.screen_room_remove_room_sticker))
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = trimmed.isNotEmpty() && trimmed.length <= 1024 && trimmed != previousBody && trimmed.none(Char::isISOControl),
                onClick = { onSave(previousBody, trimmed) },
            ) { Text(stringResource(CommonStrings.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonStrings.action_cancel)) }
        },
    )
}

@PreviewsDayNight
@Composable
internal fun EditRoomStickerDescriptionDialogPreview() = ElementPreview {
    EditRoomStickerDescriptionDialog("A waving cat", "cat", {}, { _, _ -> }, {})
}

@Composable
private fun RemoveRoomStickerDialog(stickerName: String, onDismiss: () -> Unit, onRemove: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.screen_room_remove_room_sticker)) },
        text = { Text(stringResource(R.string.screen_room_remove_room_sticker_description, stickerName)) },
        confirmButton = {
            TextButton(onClick = onRemove) { Text(stringResource(CommonStrings.action_remove)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonStrings.action_cancel)) }
        },
    )
}

@PreviewsDayNight
@Composable
internal fun RemoveRoomStickerDialogPreview() = ElementPreview {
    RemoveRoomStickerDialog("A waving cat", {}, {})
}

@Composable
private fun RemovePublishedStickerPackControl(pack: StickerPack, state: MessageComposerState) {
    if (!StickerPackDocument.isPublishedRoomPack(pack.stateKey)) return
    var confirming by rememberSaveable(pack.stateKey) { mutableStateOf(false) }
    val label = stringResource(R.string.screen_room_remove_published_sticker_pack)
    TextButton(onClick = { confirming = true }, enabled = !state.isPublishingPersonalStickerPack) { Text(label) }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(label) },
            text = { Text(stringResource(R.string.screen_room_remove_published_sticker_pack_description)) },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    state.eventSink(MessageComposerEvent.RemovePublishedStickerPack(pack))
                }, enabled = !state.isPublishingPersonalStickerPack) {
                    Text(stringResource(CommonStrings.action_remove))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(CommonStrings.action_cancel)) }
            },
        )
    }
}

@Composable
private fun StickerPackMenu(packs: List<StickerPack>, selectedPack: StickerPack?, onSelect: (StickerPack?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val allPacks = stringResource(R.string.screen_room_all_sticker_packs)
    val unnamed = stringResource(R.string.screen_room_sticker_pack_unnamed)
    Box {
        TextButton(onClick = { expanded = true }) {
            Text(
                if (selectedPack == null) allPacks else selectedPack.displayName ?: unnamed,
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text(allPacks) }, onClick = {
                expanded = false
                onSelect(null)
            })
            packs.forEach { pack ->
                DropdownMenuItem(text = { Text(pack.displayName ?: unnamed) }, onClick = {
                    expanded = false
                    onSelect(pack)
                })
            }
        }
    }
}

private fun LazyGridScope.stickerItems(stickers: List<PackSticker>, state: MessageComposerState, onPreview: (PackSticker) -> Unit) {
    items(stickers) { sticker ->
        val isFavourite = sticker.url in state.favouriteStickerUrls
        Box(
            modifier = Modifier
                .aspectRatio(1f)
                .combinedClickable(
                    enabled = !state.isSendingSticker,
                    onLongClickLabel = stringResource(R.string.screen_room_preview_sticker),
                    onLongClick = { onPreview(sticker) },
                    onClick = {
                        if (sticker.url.localStickerFileName() != null) {
                            onPreview(sticker)
                        } else {
                            state.eventSink(MessageComposerEvent.SendSticker(sticker))
                        }
                    },
                )
                .padding(4.dp),
        ) {
            AsyncImage(
                model = stickerImageModel(sticker, state),
                contentDescription = sticker.body.ifBlank { sticker.shortcode },
                modifier = Modifier.fillMaxSize(),
            )
            if (isFavourite) {
                Icon(
                    imageVector = CompoundIcons.FavouriteSolid(),
                    contentDescription = null,
                    modifier = Modifier.align(Alignment.TopEnd).size(16.dp),
                )
            }
        }
    }
}

@Composable
internal fun StickerPreviewDialog(
    sticker: PackSticker,
    state: MessageComposerState,
    onDismiss: () -> Unit,
    onSend: () -> Unit = {
        onDismiss()
        state.eventSink(
            if (sticker.url.localStickerFileName() != null) {
                MessageComposerEvent.SendLocalSticker(sticker)
            } else {
                MessageComposerEvent.SendSticker(sticker)
            }
        )
    },
) {
    val isLocal = sticker.url.localStickerFileName() != null
    val favouriteAction = if (sticker.url in state.favouriteStickerUrls) {
        R.string.screen_room_remove_favourite_sticker
    } else {
        R.string.screen_room_add_favourite_sticker
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(sticker.body.ifBlank { sticker.shortcode }) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AsyncImage(
                    model = stickerImageModel(sticker, state),
                    contentDescription = null,
                    modifier = Modifier.fillMaxWidth().height(160.dp),
                )
                if (!isLocal) {
                    TextButton(onClick = { state.eventSink(MessageComposerEvent.ToggleFavouriteSticker(sticker)) }) {
                        Text(stringResource(favouriteAction))
                    }
                }
                if (!isLocal && state.personalStickerPacks.isNotEmpty()) {
                    var choosingPack by rememberSaveable { mutableStateOf(false) }
                    Box {
                        TextButton(onClick = { choosingPack = true }) {
                            Text(stringResource(R.string.screen_room_add_sticker_to_pack))
                        }
                        DropdownMenu(expanded = choosingPack, onDismissRequest = { choosingPack = false }) {
                            state.personalStickerPacks.forEach { pack ->
                                DropdownMenuItem(
                                    text = { Text(pack.name) },
                                    enabled = pack.stickers.none { it.url == sticker.url },
                                    onClick = {
                                        choosingPack = false
                                        state.eventSink(MessageComposerEvent.AddPersonalPackSticker(pack.id, sticker))
                                    },
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = (state.canSendPackStickers || (isLocal && state.canChoosePrivateStickerImage)) && !state.isSendingSticker,
                onClick = onSend,
            ) {
                Text(stringResource(if (isLocal) R.string.screen_room_preview_local_sticker_attachment else CommonStrings.action_send))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonStrings.action_cancel)) }
        },
    )
}

private fun stickerImageModel(sticker: PackSticker, state: MessageComposerState): Any? =
    if (sticker.url.localStickerFileName() != null) {
        state.localStickerFile(sticker.url)
    } else {
        MediaRequestData(MediaSource(sticker.url), MediaRequestData.Kind.Content)
    }

internal class ComposerStickerTabPreviewProvider : PreviewParameterProvider<MessageComposerState> {
    private val openTabState = aMessageComposerState().copy(canSendPackStickers = true)
    private val pack = StickerPack(
        roomId = RoomId("!stickers:example.org"),
        stateKey = "waves",
        displayName = "Waves",
        attribution = null,
        stickers = listOf(PackSticker("wave", "A wave", "mxc://example.org/wave", info = null)),
    )

    override val values = sequenceOf(
        openTabState.copy(stickerPacks = AsyncAction.Success(listOf(pack))),
        openTabState.copy(stickerPacks = AsyncAction.Success(emptyList())),
        openTabState.copy(stickerPacks = AsyncAction.Loading),
        openTabState.copy(stickerPacks = AsyncAction.Failure(IllegalStateException())),
        openTabState.copy(canSendPackStickers = false),
        openTabState.copy(
            stickerPacks = AsyncAction.Success(listOf(pack, pack.copy(stateKey = "greetings", displayName = "Greetings"))),
        ),
        openTabState.copy(
            stickerPacks = AsyncAction.Success(listOf(pack.copy(isSubscribed = true))),
            canChangeStickerPackSubscriptions = true,
        ),
        openTabState.copy(
            stickerPacks = AsyncAction.Failure(IllegalStateException()),
            personalStickerPacks = listOf(PersonalStickerPack("personal", "My stickers", pack.stickers)),
        ),
    )
}

@PreviewsDayNight
@Composable
internal fun ComposerStickerTabPreview(
    @PreviewParameter(ComposerStickerTabPreviewProvider::class) state: MessageComposerState,
) = ElementPreview {
    Column(modifier = Modifier.height(240.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        ComposerStickerTab(state)
    }
}

@PreviewsDayNight
@Composable
internal fun StickerPreviewDialogPreview() = ElementPreview {
    StickerPreviewDialog(
        sticker = PackSticker("wave", "A wave", "mxc://example.org/wave", info = null),
        state = aMessageComposerState().copy(canSendPackStickers = true),
        onDismiss = {},
    )
}
