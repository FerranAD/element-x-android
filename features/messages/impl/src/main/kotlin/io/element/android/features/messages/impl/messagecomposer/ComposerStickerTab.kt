/*
 * Copyright (c) 2026 Element Creations Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.messages.impl.messagecomposer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.element.android.compound.theme.ElementTheme
import io.element.android.features.messages.impl.R
import io.element.android.libraries.architecture.AsyncAction
import io.element.android.libraries.designsystem.preview.ElementPreview
import io.element.android.libraries.designsystem.preview.PreviewsDayNight
import io.element.android.libraries.designsystem.theme.components.CircularProgressIndicator
import io.element.android.libraries.designsystem.theme.components.Text
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.media.MediaSource
import io.element.android.libraries.matrix.api.room.PackSticker
import io.element.android.libraries.matrix.api.room.StickerPack
import io.element.android.libraries.matrixmedia.api.MediaRequestData
import io.element.android.libraries.ui.strings.CommonStrings

@Composable
internal fun ComposerStickerTab(state: MessageComposerState) {
    if (!state.canSendPackStickers) {
        Text(
            text = stringResource(R.string.screen_room_stickers_require_unencrypted_room),
            modifier = Modifier.padding(16.dp),
        )
        return
    }

    val loadPacks = { state.eventSink(MessageComposerEvent.LoadStickerPacks) }
    when (val packs = state.stickerPacks) {
        AsyncAction.Uninitialized -> {
            LaunchedEffect(Unit) { loadPacks() }
            CircularProgressIndicator()
        }
        AsyncAction.Loading -> CircularProgressIndicator()
        is AsyncAction.Failure -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.screen_room_sticker_packs_load_failed))
            TextButton(onClick = loadPacks) { Text(stringResource(CommonStrings.action_retry)) }
        }
        is AsyncAction.Success -> {
            if (packs.data.isEmpty()) {
                Text(stringResource(R.string.screen_room_sticker_packs_empty))
            } else {
                val recentStickers = remember(packs.data, state.recentStickerUrls) {
                    val available = packs.data.asSequence().flatMap { it.stickers.asSequence() }.associateBy { it.url }
                    state.recentStickerUrls.mapNotNull(available::get)
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(64.dp),
                    contentPadding = PaddingValues(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (recentStickers.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(stringResource(R.string.screen_room_recent_stickers))
                                TextButton(onClick = { state.eventSink(MessageComposerEvent.ClearRecentStickers) }) {
                                    Text(stringResource(CommonStrings.action_clear))
                                }
                            }
                        }
                        stickerItems(recentStickers, state)
                    }
                    packs.data.forEach { pack ->
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Column {
                                Text(
                                    text = pack.displayName ?: stringResource(R.string.screen_room_sticker_pack_unnamed),
                                    style = ElementTheme.typography.fontBodyMdMedium,
                                )
                                pack.attribution?.let { Text(it, style = ElementTheme.typography.fontBodySmRegular) }
                            }
                        }
                        stickerItems(pack.stickers, state)
                    }
                }
            }
        }
        is AsyncAction.Confirming -> Unit
    }
}

private fun LazyGridScope.stickerItems(stickers: List<PackSticker>, state: MessageComposerState) {
    items(stickers) { sticker ->
        AsyncImage(
            model = MediaRequestData(MediaSource(sticker.url), MediaRequestData.Kind.Content),
            contentDescription = sticker.body.ifBlank { sticker.shortcode },
            modifier = Modifier
                .aspectRatio(1f)
                .clickable(enabled = !state.isSendingSticker) {
                    state.eventSink(MessageComposerEvent.SendSticker(sticker))
                }
                .padding(4.dp),
        )
    }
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
