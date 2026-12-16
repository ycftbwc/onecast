package com.onecast.app.ui.screens.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.CollectionItem
import com.onecast.app.core.model.MediaType
import com.onecast.app.ui.HomeUiState
import com.onecast.app.ui.components.ArtworkImage
import com.onecast.app.ui.components.AudioItemRow
import com.onecast.app.ui.components.FilterChipStrip
import com.onecast.app.ui.components.OneCastTopBar
import com.onecast.app.ui.components.formatDuration
import com.onecast.app.ui.theme.CrimsonContainer
import com.onecast.app.ui.theme.CrimsonPrimary
import com.onecast.app.ui.theme.MonoTabularStyle
import kotlinx.collections.immutable.persistentListOf

private val HOME_FILTERS = persistentListOf("All", "Music", "Radio", "Podcasts", "Books", "Offline")

@Composable
fun HomeScreen(
    state: HomeUiState,
    activeItemId: String?,
    isPlaying: Boolean,
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onOpenAddUrl: () -> Unit,
    onOpenLocalFolders: () -> Unit,
    onPlayItem: (AudioItem, List<AudioItem>) -> Unit,
    onOpenMenu: (AudioItem) -> Unit,
    onDownloadItem: (AudioItem) -> Unit,
    onNavigateDirectory: () -> Unit,
) {
    var selectedFilter by rememberSaveable { mutableIntStateOf(0) }

    fun matchesFilter(item: AudioItem): Boolean = when (selectedFilter) {
        1 -> item.mediaType == MediaType.MUSIC || item.mediaType == MediaType.LOCAL
        2 -> item.mediaType == MediaType.RADIO || item.mediaType == MediaType.RECORDING
        3 -> item.mediaType == MediaType.PODCAST
        4 -> item.mediaType == MediaType.AUDIOBOOK
        5 -> item.isDownloaded
        else -> true
    }

    val pinned = state.pinnedItems.filter(::matchesFilter)
    val inProgress = state.continueListening.filter(::matchesFilter)
    val recent = state.recentItems.filter(::matchesFilter)
    val liked = state.likedItems.filter(::matchesFilter)
    val hasAnyContent = pinned.isNotEmpty() || inProgress.isNotEmpty() || recent.isNotEmpty() || liked.isNotEmpty()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item(key = "topbar") {
            OneCastTopBar(
                title = "onecast",
                showBrandMark = true,
                onSearchClick = onSearchClick,
                onSettingsClick = onSettingsClick,
            )
        }

        item(key = "filters") {
            FilterChipStrip(
                options = HOME_FILTERS,
                selectedIndex = selectedFilter,
                onSelect = { selectedFilter = it },
            )
            Spacer(Modifier.height(18.dp))
        }

        if (!hasAnyContent) {
            item(key = "empty_curate") {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text("Your shelf is ready", style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Nothing is pre-loaded or pushed here. Search music, browse live radio or audiobooks, paste a feed URL, or scan local folders — everything you play or pin stays yours.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = onNavigateDirectory,
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonContainer),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Rounded.Explore, null, tint = Color.White)
                            Spacer(Modifier.width(8.dp))
                            Text("Search & Browse Directory", color = Color.White)
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = onOpenAddUrl,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            ) {
                                Icon(Icons.Rounded.AddLink, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add URL", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onOpenLocalFolders,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            ) {
                                Icon(Icons.Rounded.FolderOpen, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Local Audio", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        if (pinned.isNotEmpty()) {
            item(key = "pinned_h") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.PushPin, null, tint = CrimsonPrimary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Pinned", style = MaterialTheme.typography.headlineSmall)
                }
                Spacer(Modifier.height(10.dp))
            }
            item(key = "pinned_grid") {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    pinned.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            pair.forEach { item ->
                                PinnedShelfTile(
                                    item = item,
                                    isActive = item.id == activeItemId,
                                    onClick = { onPlayItem(item, pinned) },
                                    onLongClick = { onOpenMenu(item) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                Spacer(Modifier.height(22.dp))
            }
        }

        if (inProgress.isNotEmpty()) {
            item(key = "continue_header") {
                Text(
                    "Continue listening",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                Spacer(Modifier.height(10.dp))
            }
            item(key = "continue_strip") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(inProgress, key = { "cont_${it.id}" }) { item ->
                        ContinueCard(
                            item = item,
                            onClick = { onPlayItem(item, inProgress) },
                            onLongClick = { onOpenMenu(item) },
                        )
                    }
                }
                Spacer(Modifier.height(22.dp))
            }
        }

        if (recent.isNotEmpty()) {
            item(key = "recent_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Recently played",
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.clickable { onPlayItem(recent.first(), recent) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Play all", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
            items(recent, key = { "rec_${it.id}" }) { item ->
                AudioItemRow(
                    item = item,
                    isPlayingNow = isPlaying,
                    isActiveItem = item.id == activeItemId,
                    onClick = { onPlayItem(item, recent) },
                    onMenuClick = { onOpenMenu(item) },
                    onDownloadClick = { onDownloadItem(item) },
                )
            }
        }

        if (liked.isNotEmpty()) {
            item(key = "liked_header") {
                Spacer(Modifier.height(16.dp))
                Text(
                    "Saved & liked",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                Spacer(Modifier.height(6.dp))
            }
            items(liked.take(12), key = { "lk_${it.id}" }) { item ->
                AudioItemRow(
                    item = item,
                    isPlayingNow = isPlaying,
                    isActiveItem = item.id == activeItemId,
                    onClick = { onPlayItem(item, liked) },
                    onMenuClick = { onOpenMenu(item) },
                    onDownloadClick = { onDownloadItem(item) },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PinnedShelfTile(
    item: AudioItem,
    isActive: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (isActive) CrimsonPrimary else MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArtworkImage(item.artworkUrl, item.mediaType, item.title, modifier = Modifier.size(46.dp))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isActive) CrimsonPrimary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.artistOrAuthor.ifBlank { item.subtitle },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContinueCard(
    item: AudioItem,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val progress = if (item.durationMs > 0L) (item.positionMs.toFloat() / item.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .width(248.dp)
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArtworkImage(item.artworkUrl, item.mediaType, item.title, modifier = Modifier.size(44.dp))
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${formatDuration(item.positionMs)} / ${formatDuration(item.durationMs)}",
                        style = MonoTabularStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { progress },
                color = CrimsonContainer,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
            )
        }
    }
}

@Composable
fun CollectionSquareCard(
    collection: CollectionItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .width(146.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
    ) {
        ArtworkImage(
            url = collection.artworkUrl,
            mediaType = collection.mediaType,
            contentDescription = collection.title,
            modifier = Modifier.size(146.dp),
            cornerRadius = 10.dp,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = collection.title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val cardMeta = when {
            collection.author.isNotBlank() && !collection.subtitle.contains(collection.author, ignoreCase = true) ->
                if (collection.subtitle.isNotBlank()) "${collection.author} · ${collection.subtitle}" else collection.author
            else -> collection.subtitle.ifBlank { collection.author }
        }
        Text(
            text = cardMeta,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
