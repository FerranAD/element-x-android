/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package io.element.android.features.messages.impl.messagecomposer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import io.element.android.features.messages.impl.R
import io.element.android.libraries.core.extensions.runCatchingExceptions
import io.element.android.libraries.designsystem.preview.ElementPreview
import io.element.android.libraries.designsystem.preview.PreviewsDayNight
import io.element.android.libraries.designsystem.theme.components.CircularProgressIndicator
import io.element.android.libraries.designsystem.theme.components.Text
import io.element.android.libraries.designsystem.theme.components.TextField
import io.element.android.libraries.ui.strings.CommonStrings
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import okhttp3.HttpUrl

@Composable
internal fun ComposerGifTab(
    enabledEndpoint: String?,
    eventSink: (MessageComposerEvent) -> Unit,
    autoplay: Boolean = false,
    favourites: Map<String, String> = emptyMap(),
    catalogue: RemoteGifCatalogue = remember { RemoteGifCatalogue() },
) {
    var configuring by rememberSaveable { mutableStateOf(false) }
    val endpoint = remember(enabledEndpoint) { enabledEndpoint?.let(RemoteGifCatalogue::parseEndpoint) }
    Column(Modifier.fillMaxSize()) {
        Row {
            TextButton(onClick = { eventSink(MessageComposerEvent.ChooseLocalGif) }) {
                Text(stringResource(R.string.screen_room_choose_local_gif))
            }
            if (endpoint == null) {
                TextButton(onClick = { configuring = true }) {
                    Text(stringResource(R.string.screen_room_enable_gif_catalogue))
                }
            } else {
                TextButton(onClick = { eventSink(MessageComposerEvent.ConfigureGifCatalogue(null)) }) {
                    Text(stringResource(R.string.screen_room_disable_gif_catalogue))
                }
            }
        }
        if (endpoint != null) {
            GifCatalogueResults(
                endpoint = endpoint,
                catalogue = catalogue,
                autoplay = autoplay,
                favourites = favourites,
                onFavouriteClick = { gif -> eventSink(MessageComposerEvent.ToggleFavouriteCatalogueGif(endpoint.toString(), gif.id, gif.title)) },
                onAutoplayChange = { eventSink(MessageComposerEvent.SetGifThumbnailAutoplay(it)) },
                onPreview = { eventSink(MessageComposerEvent.PreviewRemoteGif(endpoint.toString(), it)) },
            )
        }
    }
    if (configuring) {
        GifCatalogueConsentDialog(
            onDismiss = { configuring = false },
            onEnable = {
                eventSink(MessageComposerEvent.ConfigureGifCatalogue(it.toString()))
                configuring = false
            },
        )
    }
}

@Composable
private fun GifCatalogueConsentDialog(onDismiss: () -> Unit, onEnable: (HttpUrl) -> Unit) {
    var input by remember { mutableStateOf("") }
    val endpoint = remember(input) { RemoteGifCatalogue.parseEndpoint(input) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.screen_room_enable_gif_catalogue)) },
        text = {
            Column {
                Text(stringResource(R.string.screen_room_gif_catalogue_disclosure))
                TextField(
                    value = input,
                    onValueChange = { input = it.take(2048) },
                    label = stringResource(R.string.screen_room_gif_catalogue_endpoint),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = endpoint != null,
                onClick = { endpoint?.let(onEnable) },
            ) { Text(stringResource(R.string.screen_room_enable_gif_catalogue)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonStrings.action_cancel)) }
        },
    )
}

@Composable
private fun GifCatalogueResults(
    endpoint: HttpUrl,
    catalogue: RemoteGifCatalogue,
    autoplay: Boolean,
    onAutoplayChange: (Boolean) -> Unit,
    favourites: Map<String, String>,
    onFavouriteClick: (RemoteGif) -> Unit,
    onPreview: (ByteArray) -> Unit,
) {
    var showFavourites by rememberSaveable(endpoint.toString()) { mutableStateOf(false) }
    var query by rememberSaveable(endpoint.toString()) { mutableStateOf("") }
    var items by remember(endpoint, query) { mutableStateOf(emptyList<RemoteGif>()) }
    var nextCursor by remember(endpoint, query) { mutableStateOf<String?>(null) }
    var requestedCursor by remember(endpoint, query) { mutableStateOf<String?>(null) }
    var retry by remember(endpoint, query) { mutableIntStateOf(0) }
    var loading by remember(endpoint, query) { mutableStateOf(true) }
    var error by remember(endpoint, query) { mutableStateOf<Int?>(null) }
    var selected by remember(endpoint) { mutableStateOf<RemoteGif?>(null) }
    var downloadError by remember(endpoint) { mutableStateOf<Int?>(null) }

    LaunchedEffect(endpoint, query, requestedCursor, retry, showFavourites) {
        if (showFavourites) return@LaunchedEffect
        loading = true
        error = null
        if (requestedCursor == null && retry == 0) delay(300)
        runCatchingExceptions { catalogue.search(endpoint, query.trim(), requestedCursor) }
            .onSuccess { page ->
                items = (items + page.items).distinctBy(RemoteGif::id).take(150)
                nextCursor = page.nextCursor?.takeUnless { it == requestedCursor || items.size >= 150 }
            }
            .onFailure { error = it.gifError() }
        loading = false
    }
    LaunchedEffect(endpoint, selected) {
        val gif = selected ?: return@LaunchedEffect
        downloadError = null
        runCatchingExceptions { catalogue.download(endpoint, gif) }
            .onSuccess(onPreview)
            .onFailure { downloadError = it.gifError() }
        selected = null
    }

    if (!showFavourites) {
        TextField(
            value = query,
            onValueChange = { query = it.take(100) },
            label = stringResource(R.string.screen_room_search_gif_catalogue),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
    }
    val displayedItems = if (showFavourites) {
        favourites.map { (id, title) -> items.firstOrNull { it.id == id } ?: RemoteGif(id, title) }
    } else {
        items
    }
    val listState = rememberLazyListState()
    LazyColumn(state = listState) {
        item {
            TextButton(onClick = { onAutoplayChange(!autoplay) }) {
                Text(stringResource(if (autoplay) R.string.screen_room_pause_gif_thumbnails else R.string.screen_room_play_gif_thumbnails))
            }
        }
        item {
            TextButton(onClick = { showFavourites = !showFavourites }) {
                Text(stringResource(if (showFavourites) R.string.screen_room_show_all_gifs else R.string.screen_room_show_favourite_gifs))
            }
        }
        items(displayedItems, key = RemoteGif::id) { gif ->
            val visible by remember(listState, gif.id) {
                derivedStateOf { listState.layoutInfo.visibleItemsInfo.any { it.key == gif.id } }
            }
            Row {
                TextButton(onClick = { selected = gif }, enabled = selected == null, modifier = Modifier.weight(1f)) {
                    if (autoplay && gif.hasThumbnail) {
                        Box(Modifier.size(56.dp)) {
                            if (visible) GifResultThumbnail(catalogue, endpoint, gif)
                        }
                    }
                    Text(gif.title)
                }
                TextButton(onClick = { onFavouriteClick(gif) }) {
                    Text(stringResource(if (gif.id in favourites) R.string.screen_room_unfavourite_gif else R.string.screen_room_favourite_gif))
                }
            }
        }
        item {
            downloadError?.let { Text(stringResource(it)) }
            if (loading || selected != null) {
                CircularProgressIndicator()
            }
            val searchError = error
            if (showFavourites) {
                if (displayedItems.isEmpty()) Text(stringResource(R.string.screen_room_no_favourite_gifs))
            } else if (searchError != null) {
                Text(stringResource(searchError))
                TextButton(onClick = { retry++ }) { Text(stringResource(CommonStrings.action_retry)) }
            } else if (!loading) {
                if (items.isEmpty()) Text(stringResource(R.string.screen_room_gif_catalogue_empty))
                nextCursor?.let { cursor ->
                    TextButton(onClick = { requestedCursor = cursor }) { Text(stringResource(R.string.screen_room_gif_catalogue_more)) }
                }
            }
        }
    }
}

@Composable
private fun GifResultThumbnail(catalogue: RemoteGifCatalogue, endpoint: HttpUrl, gif: RemoteGif) {
    var bytes by remember(endpoint, gif.id) { mutableStateOf<ByteArray?>(null) }
    LaunchedEffect(endpoint, gif.id) {
        if (currentCoroutineContext()[MotionDurationScale]?.scaleFactor != 0f) {
            bytes = runCatchingExceptions { catalogue.thumbnail(endpoint, gif) }.getOrNull()
        }
    }
    val context = LocalContext.current
    val model = remember(context, bytes) {
        bytes?.let {
            ImageRequest.Builder(context)
                .data(it)
                .memoryCachePolicy(CachePolicy.DISABLED)
                .diskCachePolicy(CachePolicy.DISABLED)
                .build()
        }
    }
    if (model != null) {
        AsyncImage(model = model, contentDescription = null, modifier = Modifier.size(56.dp))
    }
}

private fun Throwable.gifError(): Int = if (this is GifCatalogueRateLimited) {
    R.string.screen_room_gif_catalogue_rate_limited
} else {
    R.string.screen_room_gif_catalogue_failed
}

@PreviewsDayNight
@Composable
internal fun ComposerGifTabPreview() = ElementPreview {
    ComposerGifTab(enabledEndpoint = null, eventSink = {})
}

@PreviewsDayNight
@Composable
internal fun GifCatalogueConsentDialogPreview() = ElementPreview {
    GifCatalogueConsentDialog({}, {})
}
