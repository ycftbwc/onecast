package com.onecast.app.ui.screens.discover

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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.CollectionItem
import com.onecast.app.core.model.SearchResults
import com.onecast.app.data.repository.DiscoverFeeds
import com.onecast.app.ui.components.ArtworkImage
import com.onecast.app.ui.components.AudioItemRow
import com.onecast.app.ui.components.FilterChipStrip
import com.onecast.app.ui.components.OneCastTopBar
import com.onecast.app.ui.screens.home.CollectionSquareCard
import com.onecast.app.ui.theme.CrimsonContainer
import com.onecast.app.ui.theme.CrimsonPrimary
import kotlinx.collections.immutable.persistentListOf

private val SEARCH_TABS = persistentListOf("All", "Music", "Radio", "Podcasts", "Books", "Local")

@Composable
fun DiscoverScreen(
    query: String,
    searchResults: SearchResults,
    feeds: DiscoverFeeds,
    activeItemId: String?,
    isPlaying: Boolean,
    onQueryChange: (String) -> Unit,
    onSettingsClick: () -> Unit,
    onOpenAddUrl: () -> Unit,
    onPlayItem: (AudioItem, List<AudioItem>) -> Unit,
    onOpenCollection: (CollectionItem) -> Unit,
    onToggleSubscribe: (CollectionItem) -> Unit,
    onToggleLike: (AudioItem) -> Unit,
    onOpenMenu: (AudioItem) -> Unit,
    onDownloadItem: (AudioItem) -> Unit,
) {
    var searchTab by rememberSaveable { mutableIntStateOf(0) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 16.dp),
    ) {
        item(key = "topbar") {
            OneCastTopBar(
                title = "Discover",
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
                        contentDescription = "Paste Stream / RSS URL",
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
                        onClick = { onPlayItem(station, searchResults.radio) },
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
            // Explore 2x2 Category Cards matching mockup
            item(key = "explore_h") {
                SectionTitle("Explore")
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ExploreTile("Ambient & Focus", Color(0xFF1F2937), Modifier.weight(1f)) {
                            onQueryChange("ambient focus")
                        }
                        ExploreTile("World Radio", Color(0xFF4C1D95), Modifier.weight(1f)) {
                            onQueryChange("jazz radio")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ExploreTile("Tech & Design", Color(0xFF064E3B), Modifier.weight(1f)) {
                            onQueryChange("technology design")
                        }
                        ExploreTile("Classic Fiction", Color(0xFF78350F), Modifier.weight(1f)) {
                            onQueryChange("Moby Dick")
                        }
                    }
                }
                Spacer(Modifier.height(22.dp))
            }

            if (feeds.featuredMusic.isNotEmpty()) {
                item(key = "feat_music_h") { SectionTitle("Featured Music") }
                items(feeds.featuredMusic.take(5), key = { "fm_${it.id}" }) { track ->
                    AudioItemRow(
                        item = track,
                        isPlayingNow = isPlaying,
                        isActiveItem = track.id == activeItemId,
                        onClick = { onPlayItem(track, feeds.featuredMusic) },
                        onMenuClick = { onOpenMenu(track) },
                        onDownloadClick = { onDownloadItem(track) },
                    )
                }
                item(key = "feat_music_sp") { Spacer(Modifier.height(14.dp)) }
            }

            item(key = "feat_radio_h") { SectionTitle("Top World Radio") }
            items(feeds.topStations.take(6), key = { "fr_${it.id}" }) { st ->
                AudioItemRow(
                    item = st,
                    isPlayingNow = isPlaying,
                    isActiveItem = st.id == activeItemId,
                    onClick = { onPlayItem(st, feeds.topStations) },
                    onMenuClick = { onOpenMenu(st) },
                )
            }

            item(key = "feat_pod_h") {
                Spacer(Modifier.height(14.dp))
                SectionTitle("Trending Podcasts")
            }
            items(feeds.trendingPodcasts.take(5), key = { "fp_${it.id}" }) { show ->
                CollectionDiscoverRow(
                    collection = show,
                    onOpen = { onOpenCollection(show) },
                    onToggleSubscribe = { onToggleSubscribe(show) },
                )
            }

            item(key = "feat_book_h") {
                Spacer(Modifier.height(14.dp))
                SectionTitle("Public Domain Audiobooks")
            }
            items(feeds.classicAudiobooks.take(6), key = { "fb_${it.id}" }) { book ->
                CollectionDiscoverRow(
                    collection = book,
                    onOpen = { onOpenCollection(book) },
                    onToggleSubscribe = { onToggleSubscribe(book) },
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.headlineSmall,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

@Composable
private fun ExploreTile(
    title: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .height(68.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = accent,
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.size(width = 4.dp, height = 32.dp),
            ) {}
            Spacer(Modifier.width(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                maxLines = 2,
            )
        }
    }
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
            Text(
                collection.subtitle.ifBlank { collection.author },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onToggleSubscribe) {
            Icon(
                imageVector = if (collection.isSubscribed) Icons.Rounded.Check else Icons.Rounded.Add,
                contentDescription = "Subscribe or Save",
                tint = if (collection.isSubscribed) CrimsonPrimary else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
