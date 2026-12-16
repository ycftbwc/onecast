package com.onecast.app.ui.screens.discover

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.onecast.app.core.model.ArtistSummary
import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.CollectionItem
import com.onecast.app.core.model.SearchResults
import com.onecast.app.ui.DirectoryState
import com.onecast.app.ui.components.ArtworkImage
import com.onecast.app.ui.components.AudioItemRow
import com.onecast.app.ui.components.FilterChipStrip
import com.onecast.app.ui.components.OneCastTopBar
import com.onecast.app.ui.screens.detail.ArtistChipCard
import com.onecast.app.ui.screens.home.CollectionSquareCard
import com.onecast.app.ui.theme.CrimsonPrimary
import kotlinx.collections.immutable.persistentListOf

private val SEARCH_TABS = persistentListOf("All", "Music", "Radio", "Podcasts", "Books", "Local")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiscoverScreen(
    query: String,
    searchResults: SearchResults,
    directoryState: DirectoryState,
    activeItemId: String?,
    isPlaying: Boolean,
    onQueryChange: (String) -> Unit,
    onBrowseDirectory: (String, String) -> Unit,
    onSettingsClick: () -> Unit,
    onOpenAddUrl: () -> Unit,
    onPlayItem: (AudioItem, List<AudioItem>) -> Unit,
    onOpenArtist: (ArtistSummary) -> Unit,
    onOpenCollection: (CollectionItem) -> Unit,
    onToggleSubscribe: (CollectionItem) -> Unit,
    onOpenMenu: (AudioItem) -> Unit,
    onDownloadItem: (AudioItem) -> Unit,
) {
    var searchTab by rememberSaveable { mutableIntStateOf(0) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item(key = "topbar") {
            OneCastTopBar(
                title = "Search & Directory",
                onSearchClick = {},
                onSettingsClick = onSettingsClick,
            )
        }

        item(key = "search_box") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = { Text("Search songs, stations, podcasts, books...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(Icons.Rounded.Close, "Clear")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(999.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        focusedBorderColor = CrimsonPrimary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.size(48.dp),
                    onClick = onOpenAddUrl,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddLink,
                        contentDescription = "Paste Stream, Spotify, RSS, or Track URL",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        if (query.isNotBlank()) {
            item(key = "search_tabs") {
                FilterChipStrip(
                    options = SEARCH_TABS,
                    selectedIndex = searchTab,
                    onSelect = { searchTab = it },
                )
                Spacer(Modifier.height(12.dp))
            }

            if (searchResults.isLoading) {
                item(key = "loading") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator(color = CrimsonPrimary)
                    }
                }
            }

            if (searchTab in listOf(0, 1) && searchResults.artists.isNotEmpty()) {
                item(key = "sr_artist_h") { SectionTitle("Artists") }
                item(key = "sr_artist_row") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(searchResults.artists, key = { "sar_${it.id}" }) { artist ->
                            ArtistChipCard(artist = artist, onClick = { onOpenArtist(artist) })
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }

            if (searchTab in listOf(0, 1) && searchResults.music.isNotEmpty()) {
                item(key = "sr_music_h") { SectionTitle("Music Tracks") }
                items(searchResults.music, key = { "sm_${it.id}" }) { track ->
                    AudioItemRow(
                        item = track,
                        isPlayingNow = isPlaying,
                        isActiveItem = track.id == activeItemId,
                        onClick = { onPlayItem(track, searchResults.music) },
                        onMenuClick = { onOpenMenu(track) },
                        onDownloadClick = { onDownloadItem(track) },
                    )
                }
            }

            if (searchTab in listOf(0, 1) && searchResults.musicCollections.isNotEmpty()) {
                item(key = "sr_mcol_h") { SectionTitle("Albums & Playlists") }
                item(key = "sr_mcol_row") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(searchResults.musicCollections, key = { "smc_${it.id}" }) { col ->
                            CollectionSquareCard(col, onClick = { onOpenCollection(col) })
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }

            if (searchTab in listOf(0, 2) && searchResults.radio.isNotEmpty()) {
                item(key = "sr_radio_h") { SectionTitle("Live Radio Stations") }
                items(searchResults.radio, key = { "sr_${it.id}" }) { station ->
                    AudioItemRow(
                        item = station,
                        isPlayingNow = isPlaying,
                        isActiveItem = station.id == activeItemId,
                        onClick = { onPlayItem(station, listOf(station)) },
                        onMenuClick = { onOpenMenu(station) },
                    )
                }
            }

            if (searchTab in listOf(0, 3) && searchResults.podcasts.isNotEmpty()) {
                item(key = "sr_pod_h") { SectionTitle("Podcasts") }
                items(searchResults.podcasts, key = { "sp_${it.id}" }) { show ->
                    CollectionDiscoverRow(
                        collection = show,
                        onOpen = { onOpenCollection(show) },
                        onToggleSubscribe = { onToggleSubscribe(show) },
                    )
                }
            }

            if (searchTab in listOf(0, 4) && searchResults.audiobooks.isNotEmpty()) {
                item(key = "sr_book_h") { SectionTitle("Audiobooks") }
                items(searchResults.audiobooks, key = { "sb_${it.id}" }) { book ->
                    CollectionDiscoverRow(
                        collection = book,
                        onOpen = { onOpenCollection(book) },
                        onToggleSubscribe = { onToggleSubscribe(book) },
                    )
                }
            }

            if (searchTab in listOf(0, 5) && searchResults.local.isNotEmpty()) {
                item(key = "sr_loc_h") { SectionTitle("On Device") }
                items(searchResults.local, key = { "sl_${it.id}" }) { item ->
                    AudioItemRow(
                        item = item,
                        isPlayingNow = isPlaying,
                        isActiveItem = item.id == activeItemId,
                        onClick = { onPlayItem(item, searchResults.local) },
                        onMenuClick = { onOpenMenu(item) },
                    )
                }
            }
        } else {
            // Pure on-demand open directory explorer — zero preloaded or hardcoded items
            item(key = "dir_intro") {
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Text("Open directory", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Pick a category below to query live Radio-Browser, LibriVox, or Podcast directories on demand, or search anything above.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(14.dp))

                    Text("Radio by tag", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Top Voted", "Jazz", "Ambient", "Classical", "Electronic", "News", "Lo-Fi", "Rock").forEach { tag ->
                            DirectoryFilterChip(tag) { onBrowseDirectory("radio", tag) }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text("Audiobooks by genre", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Latest Catalog", "Fiction", "Philosophy", "Science", "History", "Poetry", "Adventure").forEach { genre ->
                            DirectoryFilterChip(genre) { onBrowseDirectory("books", genre) }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text("Podcasts by topic", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Technology", "Science", "History", "Design", "Music", "News").forEach { topic ->
                            DirectoryFilterChip(topic) { onBrowseDirectory("podcasts", topic) }
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
            }

            if (directoryState.isLoading) {
                item(key = "dir_load") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator(color = CrimsonPrimary)
                    }
                }
            } else if (directoryState.selectedCategoryLabel.isNotBlank()) {
                item(key = "dir_res_h") {
                    SectionTitle(directoryState.selectedCategoryLabel)
                }
                items(directoryState.radioStations, key = { "dr_${it.id}" }) { station ->
                    AudioItemRow(
                        item = station,
                        isPlayingNow = isPlaying,
                        isActiveItem = station.id == activeItemId,
                        onClick = { onPlayItem(station, listOf(station)) },
                        onMenuClick = { onOpenMenu(station) },
                    )
                }
                items(directoryState.collections, key = { "dc_${it.id}" }) { col ->
                    CollectionDiscoverRow(
                        collection = col,
                        onOpen = { onOpenCollection(col) },
                        onToggleSubscribe = { onToggleSubscribe(col) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DirectoryFilterChip(label: String, onClick: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .heightIn(min = 38.dp)
            .clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.headlineSmall,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
    )
}

@Composable
private fun CollectionDiscoverRow(
    collection: CollectionItem,
    onOpen: () -> Unit,
    onToggleSubscribe: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArtworkImage(
            url = collection.artworkUrl,
            mediaType = collection.mediaType,
            contentDescription = collection.title,
            modifier = Modifier.size(54.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(collection.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val rowMeta = when {
                collection.author.isNotBlank() && !collection.subtitle.contains(collection.author, ignoreCase = true) ->
                    if (collection.subtitle.isNotBlank()) "${collection.author} · ${collection.subtitle}" else collection.author
                else -> collection.subtitle.ifBlank { collection.author }
            }
            Text(
                rowMeta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onToggleSubscribe, modifier = Modifier.size(48.dp)) {
            Icon(
                imageVector = if (collection.isSubscribed) Icons.Rounded.Check else Icons.Rounded.Add,
                contentDescription = "Subscribe or Save",
                tint = if (collection.isSubscribed) CrimsonPrimary else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
