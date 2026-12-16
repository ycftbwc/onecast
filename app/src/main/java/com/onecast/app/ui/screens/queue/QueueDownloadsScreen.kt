package com.onecast.app.ui.screens.queue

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.AudioSettings
import com.onecast.app.core.model.DownloadRecord
import com.onecast.app.core.model.DownloadState
import com.onecast.app.core.model.HistoryEntry
import com.onecast.app.core.model.ListeningStats
import com.onecast.app.ui.components.ArtworkImage
import com.onecast.app.ui.components.AudioItemRow
import com.onecast.app.ui.components.FilterChipStrip
import com.onecast.app.ui.components.OneCastTopBar
import com.onecast.app.ui.components.formatDuration
import com.onecast.app.ui.theme.CrimsonContainer
import com.onecast.app.ui.theme.CrimsonPrimary
import com.onecast.app.ui.theme.MonoTabularStyle
import kotlinx.collections.immutable.persistentListOf

private val QUEUE_TABS = persistentListOf("Up Next", "Downloads", "History")

@Composable
fun QueueDownloadsScreen(
    queue: List<AudioItem>,
    currentIndex: Int,
    isPlaying: Boolean,
    autoplayEnabled: Boolean,
    downloads: List<DownloadRecord>,
    downloadedItems: List<AudioItem>,
    history: List<HistoryEntry>,
    stats: ListeningStats,
    settings: AudioSettings,
    streamCacheBytes: Long,
    downloadCacheBytes: Long,
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onToggleAutoplay: (Boolean) -> Unit,
    onPlayQueueItem: (AudioItem) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onPauseDownload: (String) -> Unit,
    onResumeDownload: (String) -> Unit,
    onRemoveDownload: (String) -> Unit,
    onClearStreamCache: () -> Unit,
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 16.dp),
    ) {
        item(key = "topbar") {
            OneCastTopBar(
                title = "Queue",
                onSearchClick = onSearchClick,
                onSettingsClick = onSettingsClick,
            )
        }

        item(key = "tabs") {
            FilterChipStrip(
                options = QUEUE_TABS,
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
            )
            Spacer(Modifier.height(14.dp))
        }

        when (selectedTab) {
            0 -> {
                item(key = "queue_header") {
                    val totalDur = queue.sumOf { it.durationMs }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${queue.size} items · ${formatDuration(totalDur)}",
                            style = MonoTabularStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        Text("Autoplay", style = MaterialTheme.typography.labelSmall)
                        Spacer(Modifier.width(8.dp))
                        Switch(checked = autoplayEnabled, onCheckedChange = onToggleAutoplay)
                    }
                }
                if (queue.isEmpty()) {
                    item(key = "empty_queue") {
                        Text(
                            "Queue is empty. Play any track, podcast, station, or chapter to populate Up Next.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                } else {
                    itemsIndexed(queue, key = { idx, it -> "${idx}_${it.id}" }) { index, item ->
                        val isCurrent = index == currentIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPlayQueueItem(item) }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ArtworkImage(item.artworkUrl, item.mediaType, item.title, modifier = Modifier.size(46.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isCurrent) CrimsonPrimary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    item.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                            if (index > 0) {
                                IconButton(onClick = { onMoveQueueItem(index, index - 1) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Rounded.ArrowUpward, "Move up", modifier = Modifier.size(16.dp))
                                }
                            }
                            if (index < queue.lastIndex) {
                                IconButton(onClick = { onMoveQueueItem(index, index + 1) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Rounded.ArrowDownward, "Move down", modifier = Modifier.size(16.dp))
                                }
                            }
                            IconButton(onClick = { onRemoveQueueItem(index) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Rounded.Close, "Remove", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            1 -> {
                item(key = "cache_summary") {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Offline Cache & Downloads", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Wi-Fi: ${settings.wifiQuality.shortLabel} · Cellular: ${settings.cellularQuality.shortLabel}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    formatBytes(streamCacheBytes + downloadCacheBytes),
                                    style = MonoTabularStyle.copy(fontWeight = FontWeight.Bold),
                                    color = CrimsonPrimary,
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Stream cache: ${formatBytes(streamCacheBytes)} / ${formatBytes(settings.cacheLimitBytes)}",
                                    style = MonoTabularStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = onClearStreamCache) {
                                    Text("Clear Stream Cache")
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }

                items(downloads, key = { "dl_${it.itemId}" }) { rec ->
                    DownloadRecordRow(
                        record = rec,
                        onPause = { onPauseDownload(rec.itemId) },
                        onResume = { onResumeDownload(rec.itemId) },
                        onRemove = { onRemoveDownload(rec.itemId) },
                    )
                }

                if (downloadedItems.isNotEmpty()) {
                    item(key = "dl_offline_h") {
                        Text(
                            "Offline Library (${downloadedItems.size})",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                    items(downloadedItems, key = { "off_${it.id}" }) { item ->
                        AudioItemRow(
                            item = item,
                            isPlayingNow = isPlaying,
                            isActiveItem = false,
                            onClick = { onPlayQueueItem(item) },
                        )
                    }
                }
            }

            2 -> {
                item(key = "stats_cards") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        StatTile(
                            label = "This week",
                            value = formatDuration(stats.weekDurationMs),
                            modifier = Modifier.weight(1f),
                        )
                        StatTile(
                            label = "Streak",
                            value = "${stats.streakDays} days",
                            modifier = Modifier.weight(1f),
                        )
                        StatTile(
                            label = "Plays",
                            value = "${stats.totalPlays}",
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                }

                items(history, key = { "hist_${it.id}" }) { h ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ArtworkImage(h.artworkUrl, h.mediaType, h.title, modifier = Modifier.size(44.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(h.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(h.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        Text(
                            h.mediaType.name.lowercase().replaceFirstChar { it.uppercase() },
                            style = MonoTabularStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadRecordRow(
    record: DownloadRecord,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRemove: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ArtworkImage(record.artworkUrl, record.mediaType, record.title, modifier = Modifier.size(44.dp))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(record.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val statusText = when (record.state) {
                    DownloadState.COMPLETED -> "${formatBytes(record.bytesDownloaded)} · Ready"
                    DownloadState.DOWNLOADING -> "Downloading · ${record.progressPercent.toInt()}%"
                    DownloadState.PAUSED -> "Paused · ${record.progressPercent.toInt()}%"
                    DownloadState.FAILED -> "Failed — tap to retry"
                    else -> "Queued"
                }
                Text(statusText, style = MonoTabularStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            when (record.state) {
                DownloadState.DOWNLOADING -> IconButton(onClick = onPause) { Icon(Icons.Rounded.Pause, "Pause") }
                DownloadState.PAUSED, DownloadState.FAILED -> IconButton(onClick = onResume) { Icon(Icons.Rounded.PlayArrow, "Resume") }
                DownloadState.COMPLETED -> Icon(Icons.Rounded.OfflinePin, "Ready", tint = MaterialTheme.colorScheme.tertiary)
                else -> Unit
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Rounded.DeleteOutline, "Remove", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (record.state == DownloadState.DOWNLOADING || record.state == DownloadState.QUEUED) {
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { (record.progressPercent / 100f).coerceIn(0f, 1f) },
                color = CrimsonContainer,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp)),
            )
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        }
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) "%.1f GB".format(mb / 1024.0) else "%.0f MB".format(mb)
}
