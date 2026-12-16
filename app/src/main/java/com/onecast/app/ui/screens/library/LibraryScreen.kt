package com.onecast.app.ui.screens.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.CollectionItem
import com.onecast.app.core.model.MediaType
import com.onecast.app.ui.components.ArtworkImage
import com.onecast.app.ui.components.AudioItemRow
import com.onecast.app.ui.components.FilterChipStrip
import com.onecast.app.ui.components.OneCastTopBar
import com.onecast.app.ui.theme.CrimsonContainer
import com.onecast.app.ui.theme.CrimsonPrimary
import kotlinx.collections.immutable.persistentListOf

private val LIBRARY_FILTERS = persistentListOf("All", "Playlists", "Stations", "Shows", "Books", "Offline", "Local")

@Composable
fun LibraryScreen(
    likedItems: List<AudioItem>,
    savedStations: List<AudioItem>,
    subscribedCollections: List<CollectionItem>,
    downloadedItems: List<AudioItem>,
    recordings: List<AudioItem>,
    localAudio: List<AudioItem>,
    activeItemId: String?,
    isPlaying: Boolean,
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onOpenAddUrl: () -> Unit,
    onOpenLocalFolderPicker: () -> Unit,
    onOpenCreatePlaylist: () -> Unit,
    onPlayItem: (AudioItem, List<AudioItem>) -> Unit,
    onOpenCollection: (CollectionItem) -> Unit,
    onOpenMenu: (AudioItem) -> Unit,
    onDownloadItem: (AudioItem) -> Unit,
) {
    var selectedFilter by rememberSaveable { mutableIntStateOf(0) }
    var activePlaylistTag by remember { mutableStateOf("") }

    val allPlaylists = subscribedCollections.filter { it.mediaType == MediaType.MUSIC }
    val playlistTags = remember(allPlaylists) {
        allPlaylists.flatMap { it.tags.split(",") }.map { it.trim() }.filter { it.isNotBlank() }.distinct()
    }
    val playlists = if (activePlaylistTag.isBlank()) allPlaylists else allPlaylists.filter {
        it.tags.split(",").any { t -> t.trim().equals(activePlaylistTag, ignoreCase = true) }
    }

    val shows = subscribedCollections.filter { it.mediaType == MediaType.PODCAST }
    val books = subscribedCollections.filter { it.mediaType == MediaType.AUDIOBOOK }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item(key = "topbar") {
            OneCastTopBar(
                title = "Library",
                onSearchClick = onSearchClick,
                onSettingsClick = onSettingsClick,
            )
        }

        item(key = "filters") {
            FilterChipStrip(
                options = LIBRARY_FILTERS,
                selectedIndex = selectedFilter,
                onSelect = { selectedFilter = it },
            )
            Spacer(Modifier.height(14.dp))
        }

        item(key = "quick_actions") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LibraryActionPill(
                    icon = Icons.Rounded.AddLink,
                    label = "Add Stream / RSS",
                    onClick = onOpenAddUrl,
                    modifier = Modifier.weight(1f),
                )
                LibraryActionPill(
                    icon = Icons.Rounded.FolderOpen,
                    label = "Local Folders",
                    onClick = onOpenLocalFolderPicker,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(20.dp))
        }

        item(key = "collections_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Your collections", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = onOpenCreatePlaylist) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New Playlist", color = CrimsonPrimary)
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        if (selectedFilter == 0) {
            item(key = "col_summary_cards") {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SummaryBucketCard(Icons.Rounded.Favorite, "Saved & Liked", "${likedItems.size} items") { selectedFilter = 1 }
                    SummaryBucketCard(Icons.Rounded.Radio, "Saved Stations", "${savedStations.size} live streams") { selectedFilter = 2 }
                    SummaryBucketCard(Icons.Rounded.Podcasts, "Subscribed Shows", "${shows.size} shows") { selectedFilter = 3 }
                    SummaryBucketCard(Icons.Rounded.MenuBook, "Bookshelf", "${books.size} books") { selectedFilter = 4 }
                    SummaryBucketCard(Icons.Rounded.OfflinePin, "Downloaded & Offline", "${downloadedItems.size} offline items") { selectedFilter = 5 }
                    if (recordings.isNotEmpty()) {
                        SummaryBucketCard(Icons.Rounded.Mic, "Radio Recordings", "${recordings.size} saved recordings") { selectedFilter = 2 }
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }

        if (selectedFilter in listOf(0, 1)) {
            if (playlistTags.isNotEmpty()) {
                item(key = "pl_tags") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item {
                            Surface(
                                shape = CircleShape,
                                color = if (activePlaylistTag.isBlank()) CrimsonContainer else MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.clickable { activePlaylistTag = "" },
                            ) {
                                Text(
                                    "All tags",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (activePlaylistTag.isBlank()) Color.White else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                        items(playlistTags) { tag ->
                            val sel = activePlaylistTag.equals(tag, ignoreCase = true)
                            Surface(
                                shape = CircleShape,
                                color = if (sel) CrimsonContainer else MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.clickable { activePlaylistTag = if (sel) "" else tag },
                            ) {
                                Text(
                                    tag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (sel) Color.White else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
            if (playlists.isNotEmpty()) {
                item(key = "pl_h") { SubSectionTitle("Playlists & Albums") }
                items(playlists, key = { "lib_pl_${it.id}" }) { col ->
                    CollectionListRow(col, onClick = { onOpenCollection(col) })
                }
            }
            if (likedItems.isNotEmpty()) {
                item(key = "liked_h") { SubSectionTitle("Saved & Liked Tracks") }
                items(likedItems, key = { "lib_lk_${it.id}" }) { item ->
                    AudioItemRow(
                        item = item,
                        isPlayingNow = isPlaying,
                        isActiveItem = item.id == activeItemId,
                        onClick = { onPlayItem(item, likedItems) },
                        onMenuClick = { onOpenMenu(item) },
                        onDownloadClick = { onDownloadItem(item) },
                    )
                }
            }
        }

        if (selectedFilter in listOf(0, 2)) {
            if (savedStations.isNotEmpty()) {
                item(key = "st_h") { SubSectionTitle("Saved Radio Stations") }
                items(savedStations, key = { "lib_st_${it.id}" }) { st ->
                    AudioItemRow(
                        item = st,
                        isPlayingNow = isPlaying,
                        isActiveItem = st.id == activeItemId,
                        onClick = { onPlayItem(st, savedStations) },
                        onMenuClick = { onOpenMenu(st) },
                    )
                }
            }
            if (recordings.isNotEmpty()) {
                item(key = "rec_h") { SubSectionTitle("Recorded Radio") }
                items(recordings, key = { "lib_rec_${it.id}" }) { rec ->
                    AudioItemRow(
                        item = rec,
                        isPlayingNow = isPlaying,
                        isActiveItem = rec.id == activeItemId,
                        onClick = { onPlayItem(rec, recordings) },
                        onMenuClick = { onOpenMenu(rec) },
                    )
                }
            }
        }

        if (selectedFilter in listOf(0, 3) && shows.isNotEmpty()) {
            item(key = "sh_h") { SubSectionTitle("Subscribed Podcasts") }
            items(shows, key = { "lib_sh_${it.id}" }) { show ->
                CollectionListRow(show, onClick = { onOpenCollection(show) })
            }
        }

        if (selectedFilter in listOf(0, 4) && books.isNotEmpty()) {
            item(key = "bk_h") { SubSectionTitle("Bookshelf") }
            items(books, key = { "lib_bk_${it.id}" }) { book ->
                CollectionListRow(book, onClick = { onOpenCollection(book) })
            }
        }

        if (selectedFilter in listOf(0, 5) && downloadedItems.isNotEmpty()) {
            item(key = "dl_lib_h") { SubSectionTitle("Downloaded & Cached (${downloadedItems.size})") }
            items(downloadedItems, key = { "lib_dl_${it.id}" }) { item ->
                AudioItemRow(
                    item = item,
                    isPlayingNow = isPlaying,
                    isActiveItem = item.id == activeItemId,
                    onClick = { onPlayItem(item, downloadedItems) },
                    onMenuClick = { onOpenMenu(item) },
                )
            }
        }

        if (selectedFilter == 6 || (selectedFilter == 0 && localAudio.isNotEmpty())) {
            item(key = "loc_h") { SubSectionTitle("Local Device Audio (${localAudio.size})") }
            items(localAudio, key = { "lib_loc_${it.id}" }) { item ->
                AudioItemRow(
                    item = item,
                    isPlayingNow = isPlaying,
                    isActiveItem = item.id == activeItemId,
                    onClick = { onPlayItem(item, localAudio) },
                    onMenuClick = { onOpenMenu(item) },
                )
            }
        }
    }
}

@Composable
private fun LibraryActionPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = CrimsonPrimary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SummaryBucketCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(44.dp),
            ) {
                Icon(icon, null, tint = CrimsonPrimary, modifier = Modifier.padding(10.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CollectionListRow(
    collection: CollectionItem,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArtworkImage(collection.artworkUrl, collection.mediaType, collection.title, modifier = Modifier.size(52.dp))
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(collection.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val metaLine = buildString {
                if (collection.author.isNotBlank() && !collection.subtitle.contains(collection.author, ignoreCase = true)) {
                    append(collection.author)
                    if (collection.subtitle.isNotBlank()) append(" · ")
                }
                append(collection.subtitle)
                if (collection.tags.isNotBlank()) {
                    if (isNotEmpty()) append(" · ")
                    append(collection.tags)
                }
            }
            Text(
                metaLine,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SubSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}
