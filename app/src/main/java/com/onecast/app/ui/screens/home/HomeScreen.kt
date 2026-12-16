package com.onecast.app.ui.screens.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    onPlayItem: (AudioItem, List<AudioItem>) -> Unit,
    onOpenCollection: (CollectionItem) -> Unit,
    onOpenMenu: (AudioItem) -> Unit,
    onDownloadItem: (AudioItem) -> Unit,
    onNavigateDiscover: () -> Unit,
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

    val filteredSpeedDial = state.speedDial.filter(::matchesFilter)
    val filteredQuickPicks = state.quickPicks.filter(::matchesFilter)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 16.dp),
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

        // Speed Dial 3x2 grid
        item(key = "speed_dial_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Tap to play",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text("Speed dial", style = MaterialTheme.typography.headlineSmall)
                }
                TextButton(onClick = onNavigateDiscover) {
                    Text("Explore", color = CrimsonPrimary)
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        item(key = "speed_dial_grid") {
            if (filteredSpeedDial.isEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clickable(onClick = onNavigateDiscover),
                ) {
                    Text(
                        "Nothing here for this filter yet. Tap Discover to explore Music, Radio, Podcasts & Audiobooks.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            } else {
                val rows = filteredSpeedDial.chunked(3)
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rows.forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            rowItems.forEach { item ->
                                SpeedDialTile(
                                    item = item,
                                    isActive = item.id == activeItemId,
                                    onClick = { onPlayItem(item, filteredSpeedDial) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(3 - rowItems.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
        }

        // Continue Listening (Podcasts & Audiobooks)
        if (state.continueListening.isNotEmpty() && selectedFilter in listOf(0, 3, 4, 5)) {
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
                    items(state.continueListening, key = { it.id }) { item ->
                        ContinueCard(
                            item = item,
                            onClick = { onPlayItem(item, state.continueListening) },
                        )
                    }
                }
                Spacer(Modifier.height(22.dp))
            }
        }

        // Quick Picks
        item(key = "quick_picks_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Quick picks",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                )
                if (filteredQuickPicks.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.clickable { onPlayItem(filteredQuickPicks.first(), filteredQuickPicks) },
                    ) {
                        Text(
                            "Play all",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        items(filteredQuickPicks, key = { "qp_${it.id}" }) { item ->
            AudioItemRow(
                item = item,
                isPlayingNow = isPlaying,
                isActiveItem = item.id == activeItemId,
                onClick = { onPlayItem(item, filteredQuickPicks) },
                onMenuClick = { onOpenMenu(item) },
                onDownloadClick = { onDownloadItem(item) },
            )
        }

        // Mixed for you (Shows & Audiobooks)
        if (state.mixedCollections.isNotEmpty()) {
            item(key = "mixed_header") {
                Spacer(Modifier.height(18.dp))
                Text(
                    "Mixed for you",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                Spacer(Modifier.height(10.dp))
            }
            item(key = "mixed_strip") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(state.mixedCollections, key = { "mix_${it.id}" }) { col ->
                        CollectionSquareCard(
                            collection = col,
                            onClick = { onOpenCollection(col) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedDialTile(
    item: AudioItem,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
    ) {
        ArtworkImage(
            url = item.artworkUrl,
            mediaType = item.mediaType,
            contentDescription = item.title,
            modifier = Modifier.fillMaxSize(),
            cornerRadius = 10.dp,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)),
                    ),
                ),
        )
        if (item.isLive) {
            Surface(
                color = CrimsonContainer,
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp),
            ) {
                Text(
                    "LIVE",
                    style = MonoTabularStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
        }
        Text(
            text = item.title,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = if (isActive) CrimsonPrimary else Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp),
        )
    }
}

@Composable
private fun ContinueCard(
    item: AudioItem,
    onClick: () -> Unit,
) {
    val progress = if (item.durationMs > 0L) (item.positionMs.toFloat() / item.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .width(240.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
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
            modifier = Modifier
                .size(146.dp),
            cornerRadius = 10.dp,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = collection.title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = collection.subtitle.ifBlank { collection.author },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
