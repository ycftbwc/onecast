package com.onecast.app.ui.screens.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.onecast.app.core.model.Bookmark
import com.onecast.app.core.model.Chapter
import com.onecast.app.core.model.LyricsResult
import com.onecast.app.core.model.TranscriptCue
import com.onecast.app.data.source.music.LrcParser
import com.onecast.app.data.source.podcast.ShowNotesFormatter
import com.onecast.app.playback.PlaybackUiState
import com.onecast.app.ui.components.ArtworkImage
import com.onecast.app.ui.components.FilterChipStrip
import com.onecast.app.ui.components.formatDuration
import com.onecast.app.ui.theme.CrimsonPrimary
import com.onecast.app.ui.theme.MonoTabularStyle

private val TABS = listOf("Lyrics", "Notes", "Chapters", "Bookmarks")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LyricsNotesChaptersSheet(
    playback: PlaybackUiState,
    lyrics: LyricsResult?,
    isLyricsLoading: Boolean = false,
    chapters: List<Chapter>,
    transcript: List<TranscriptCue>,
    bookmarks: List<Bookmark>,
    keepScreenOn: Boolean,
    onSeekTo: (Long) -> Unit,
    onTogglePlay: () -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onRetryLyrics: () -> Unit = {},
    onTryNextLyricsSource: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val item = playback.currentItem ?: return
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var syncOffsetMs by remember { mutableLongStateOf(0L) }
    val listState = rememberLazyListState()
    val view = LocalView.current

    DisposableEffect(keepScreenOn) {
        val prev = view.keepScreenOn
        if (keepScreenOn) view.keepScreenOn = true
        onDispose { view.keepScreenOn = prev }
    }

    val syncedLines = lyrics?.syncedLines.orEmpty()
    val activeIdx = remember(syncedLines, playback.positionMs, syncOffsetMs) {
        LrcParser.activeLineIndex(syncedLines, playback.positionMs, syncOffsetMs)
    }

    LaunchedEffect(activeIdx, selectedTab) {
        if (selectedTab == 0 && activeIdx >= 0 && activeIdx < syncedLines.size) {
            listState.scrollToItem((activeIdx - 2).coerceAtLeast(0))
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.KeyboardArrowDown, "Back", tint = MaterialTheme.colorScheme.onBackground)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(item.artistOrAuthor.ifBlank { item.subtitle }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }

            FilterChipStrip(
                options = TABS,
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
            )
            Spacer(Modifier.height(12.dp))

            Box(modifier = Modifier.weight(1f)) {
                when (selectedTab) {
                    0 -> {
                        if (isLyricsLoading) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(24.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                CircularProgressIndicator(color = CrimsonPrimary, modifier = Modifier.size(32.dp))
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    "Searching lyrics providers…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else if (syncedLines.isNotEmpty()) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "Source: ${lyrics?.source.orEmpty()}",
                                        style = MonoTabularStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(onClick = onTryNextLyricsSource) { Text("Switch") }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "Sync ${syncOffsetMs / 1000.0}s",
                                        style = MonoTabularStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(onClick = { syncOffsetMs -= 200L }) { Text("-0.2s") }
                                    TextButton(onClick = { syncOffsetMs += 200L }) { Text("+0.2s") }
                                }
                                LazyColumn(
                                    state = listState,
                                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    itemsIndexed(syncedLines, key = { idx, l -> "${idx}_${l.timeMs}" }) { idx, line ->
                                        val isCurrent = idx == activeIdx
                                        Text(
                                            text = "${formatDuration(line.timeMs)} · ${line.text}",
                                            style = if (isCurrent) MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.titleMedium,
                                            color = if (isCurrent) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onSeekTo(line.timeMs) },
                                        )
                                    }
                                }
                            }
                        } else if (transcript.isNotEmpty()) {
                            LazyColumn(
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(transcript, key = { "${it.startMs}_${it.text.hashCode()}" }) { cue ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onSeekTo(cue.startMs) },
                                    ) {
                                        Text(
                                            "${formatDuration(cue.startMs)}${if (cue.speaker.isNotBlank()) " · ${cue.speaker}" else ""}",
                                            style = MonoTabularStyle,
                                            color = CrimsonPrimary,
                                        )
                                        Text(cue.text, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        } else if (lyrics?.isInstrumental == true) {
                            Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "Source: ${lyrics.source} · Instrumental",
                                        style = MonoTabularStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(onClick = onTryNextLyricsSource) { Text("Switch") }
                                }
                                Text(
                                    text = "Instrumental track",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
                                )
                            }
                        } else if (lyrics != null && lyrics.plainText.isNotBlank()) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "Source: ${lyrics.source} · Plain",
                                        style = MonoTabularStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(onClick = onTryNextLyricsSource) { Text("Switch") }
                                }
                                LazyColumn(
                                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                                ) {
                                    item(key = "plain_lyrics") {
                                        Text(
                                            text = lyrics.plainText,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        } else {
                            Column(modifier = Modifier.padding(20.dp)) {
                                Text(
                                    text = "No matching lyrics found across providers yet.",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(8.dp))
                                TextButton(onClick = onRetryLyrics) { Text("Retry") }
                            }
                        }
                    }

                    1 -> {
                        val formatted = remember(item.description) { ShowNotesFormatter.format(item.description) }
                        LazyColumn(
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            item(key = "notes_header") {
                                Text("Episode & track notes", style = MaterialTheme.typography.headlineSmall)
                            }
                            if (formatted.timestamps.isNotEmpty()) {
                                item(key = "jumps") {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        formatted.timestamps.forEach { ts ->
                                            Surface(
                                                color = MaterialTheme.colorScheme.surfaceContainer,
                                                shape = CircleShape,
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                modifier = Modifier.clickable { onSeekTo(ts.positionMs) },
                                            ) {
                                                Text(
                                                    ts.label,
                                                    style = MonoTabularStyle,
                                                    color = CrimsonPrimary,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            item(key = "notes_body") {
                                Text(
                                    text = formatted.cleanText.ifBlank { "No show notes provided." },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    2 -> {
                        if (chapters.isEmpty()) {
                            Text(
                                "No embedded or Podcasting 2.0 chapters for this item.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(20.dp),
                            )
                        } else {
                            LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                                itemsIndexed(chapters, key = { i, c -> "${i}_${c.startMs}" }) { idx, ch ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onSeekTo(ch.startMs) }
                                            .padding(horizontal = 20.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            "%02d · %s".format(idx + 1, ch.title),
                                            style = MaterialTheme.typography.titleSmall,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(formatDuration(ch.startMs), style = MonoTabularStyle, color = CrimsonPrimary)
                                    }
                                }
                            }
                        }
                    }

                    3 -> {
                        if (bookmarks.isEmpty()) {
                            Text(
                                "No bookmarks yet. Tap Bookmark on Now Playing to save timestamps.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(20.dp),
                            )
                        } else {
                            LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                                items(bookmarks, key = { it.id }) { bm ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onSeekTo(bm.positionMs) }
                                            .padding(horizontal = 20.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(formatDuration(bm.positionMs), style = MonoTabularStyle, color = CrimsonPrimary)
                                            Text(bm.note, style = MaterialTheme.typography.titleSmall)
                                        }
                                        IconButton(onClick = { onDeleteBookmark(bm.id) }) {
                                            Icon(Icons.Rounded.DeleteOutline, "Delete bookmark")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ArtworkImage(item.artworkUrl, item.mediaType, item.title, modifier = Modifier.size(38.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "${formatDuration(playback.positionMs)} / ${formatDuration(playback.durationMs)}",
                        style = MonoTabularStyle,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onTogglePlay) {
                        Icon(if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play/Pause")
                    }
                }
            }
        }
    }
}
