package com.onecast.app.ui.screens.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.MediaType
import com.onecast.app.playback.PlaybackUiState
import com.onecast.app.ui.components.ArtworkImage
import com.onecast.app.ui.components.formatDuration
import com.onecast.app.ui.theme.CrimsonContainer
import com.onecast.app.ui.theme.CrimsonPrimary
import com.onecast.app.ui.theme.MonoTabularStyle

@Composable
fun NowPlayingSheet(
    state: PlaybackUiState,
    alwaysFullscreen: Boolean,
    onDismiss: () -> Unit,
    onTogglePlay: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipBy: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: (AudioItem) -> Unit,
    onTogglePin: (AudioItem) -> Unit,
    onToggleRecordRadio: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenLyricsNotes: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenEffects: () -> Unit,
    onOpenBookmark: () -> Unit,
    onOpenArtist: (String, String) -> Unit,
    onOpenMenu: (AudioItem) -> Unit,
) {
    val item = state.currentItem ?: return
    val scrollState = rememberScrollState()
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    val duration = state.durationMs.coerceAtLeast(1L)
    val currentFrac = if (isScrubbing) scrubFraction else (state.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)

    val dismissConnection = remember(scrollState) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) {
                    if (dragOffsetY > 0f && available.y < 0f) {
                        val consumedY = maxOf(-dragOffsetY, available.y)
                        dragOffsetY = (dragOffsetY + consumedY).coerceAtLeast(0f)
                        return Offset(0f, consumedY)
                    }
                    if (scrollState.value == 0 && available.y > 0f) {
                        dragOffsetY += available.y
                        return Offset(0f, available.y)
                    }
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    dragOffsetY += available.y
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (dragOffsetY > 180f || (dragOffsetY > 40f && available.y > 900f)) {
                    dragOffsetY = 0f
                    onDismiss()
                    return available
                }
                if (dragOffsetY > 0f) {
                    dragOffsetY = 0f
                    return available
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (dragOffsetY > 180f || (dragOffsetY > 40f && available.y > 900f)) {
                    dragOffsetY = 0f
                    onDismiss()
                } else {
                    dragOffsetY = 0f
                }
                return Velocity.Zero
            }
        }
    }

    val safeModifier = Modifier
        .fillMaxSize()
        .let { if (!alwaysFullscreen) it.statusBarsPadding().navigationBarsPadding() else it }

    Surface(
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { translationY = dragOffsetY.coerceAtLeast(0f) }
            .nestedScroll(dismissConnection),
    ) {
        BoxWithConstraints(modifier = safeModifier) {
            val artworkHeight = minOf(maxWidth, maxHeight * 0.56f).coerceAtLeast(220.dp)
            val iconFg = MaterialTheme.colorScheme.onBackground
            val mutedFg = MaterialTheme.colorScheme.onSurfaceVariant

            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Minimal draggable top header (collapse arrow + drag handle + overflow menu only)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    if (dragOffsetY > 160f) onDismiss()
                                    dragOffsetY = 0f
                                },
                                onDragCancel = { dragOffsetY = 0f },
                                onVerticalDrag = { _, dy -> dragOffsetY = (dragOffsetY + dy).coerceAtLeast(0f) },
                            )
                        }
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .size(width = 36.dp, height = 4.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.outlineVariant),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.KeyboardArrowDown, "Collapse", tint = iconFg, modifier = Modifier.size(28.dp))
                        }
                        IconButton(onClick = { onOpenMenu(item) }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.MoreVert, "More", tint = iconFg)
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(scrollState),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Edge-to-edge full-bleed cover art with zero rounded corners
                    ArtworkImage(
                        url = item.artworkUrl,
                        mediaType = item.mediaType,
                        contentDescription = item.title,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(artworkHeight),
                        cornerRadius = 0.dp,
                    )

                    Spacer(Modifier.height(16.dp))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // Title & Artist + Pin & Like (with subtle native like count)
                        val canOpenArtist = !item.isLive && item.artistOrAuthor.isNotBlank()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = iconFg,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(2.dp))
                                val subtitleLine = when {
                                    item.isLive && state.icyTitle.isNotBlank() -> state.icyTitle
                                    item.collectionTitle.isNotBlank() -> "${item.artistOrAuthor} · ${item.collectionTitle}"
                                    else -> item.artistOrAuthor.ifBlank { item.subtitle }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = if (canOpenArtist) {
                                        Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { onOpenArtist(item.artistOrAuthor, item.artistId) }
                                            .padding(vertical = 2.dp)
                                    } else {
                                        Modifier
                                    },
                                ) {
                                    if (item.isLive) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(CrimsonPrimary),
                                        )
                                        Spacer(Modifier.width(7.dp))
                                    }
                                    Text(
                                        text = subtitleLine,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (canOpenArtist) iconFg.copy(alpha = 0.85f) else mutedFg,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (canOpenArtist) {
                                        Spacer(Modifier.width(2.dp))
                                        Icon(
                                            Icons.Rounded.ChevronRight,
                                            contentDescription = "Open Artist",
                                            tint = mutedFg,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                                if (state.isRecordingRadio) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "REC · ${formatDuration(state.recordingElapsedMs)}",
                                        style = MonoTabularStyle,
                                        color = CrimsonPrimary,
                                    )
                                }
                            }
                            IconButton(onClick = { onTogglePin(item) }, modifier = Modifier.size(44.dp)) {
                                Icon(
                                    imageVector = if (item.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                                    contentDescription = if (item.isPinned) "Unpin from Home" else "Pin to Home",
                                    tint = if (item.isPinned) CrimsonPrimary else iconFg,
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                IconButton(onClick = { onToggleLike(item) }, modifier = Modifier.size(44.dp)) {
                                    Icon(
                                        imageVector = if (item.isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        contentDescription = "Like",
                                        tint = if (item.isLiked) CrimsonPrimary else iconFg,
                                    )
                                }
                                if (state.likeCountText.isNotBlank()) {
                                    Text(
                                        text = state.likeCountText,
                                        style = MonoTabularStyle.copy(fontSize = TextUnit(10f, TextUnitType.Sp)),
                                        color = mutedFg,
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        // Seekbar for non-live media
                        if (!item.isLive) {
                            Slider(
                                value = currentFrac,
                                onValueChange = {
                                    isScrubbing = true
                                    scrubFraction = it
                                },
                                onValueChangeFinished = {
                                    isScrubbing = false
                                    onSeekTo((scrubFraction * duration).toLong())
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = iconFg,
                                    activeTrackColor = CrimsonContainer,
                                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .drawBehind {
                                        val barY = size.height * 0.72f
                                        state.sponsorSegments.forEach { seg ->
                                            val sFrac = (seg.startMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                                            val eFrac = (seg.endMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                                            if (eFrac > sFrac) {
                                                drawRect(
                                                    color = Color(0xFF10B981),
                                                    topLeft = Offset(size.width * sFrac, barY),
                                                    size = Size(size.width * (eFrac - sFrac), 6f),
                                                )
                                            }
                                        }
                                    },
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                val displayedPos = if (isScrubbing) (scrubFraction * duration).toLong() else state.positionMs
                                Text(formatDuration(displayedPos), style = MonoTabularStyle, color = mutedFg)
                                Text(formatDuration(state.durationMs), style = MonoTabularStyle, color = mutedFg)
                            }
                        } else {
                            Spacer(Modifier.height(8.dp))
                        }

                        Spacer(Modifier.height(14.dp))

                        // Format-adaptive transport row (zero duplicate buttons with the bottom bar)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            when (item.mediaType) {
                                MediaType.PODCAST, MediaType.AUDIOBOOK -> {
                                    IconButton(onClick = onSkipPrevious, modifier = Modifier.size(48.dp)) {
                                        Icon(Icons.Rounded.SkipPrevious, "Previous", tint = iconFg, modifier = Modifier.size(30.dp))
                                    }
                                    IconButton(onClick = { onSkipBy(-10_000L) }, modifier = Modifier.size(48.dp)) {
                                        Icon(Icons.Rounded.Replay10, "Back 10s", tint = iconFg, modifier = Modifier.size(32.dp))
                                    }
                                    PlayPauseFab(state.isPlaying, onTogglePlay)
                                    IconButton(onClick = { onSkipBy(30_000L) }, modifier = Modifier.size(48.dp)) {
                                        Icon(Icons.Rounded.Forward30, "Forward 30s", tint = iconFg, modifier = Modifier.size(32.dp))
                                    }
                                    IconButton(onClick = onOpenBookmark, modifier = Modifier.size(48.dp)) {
                                        Icon(Icons.Rounded.BookmarkAdd, "Bookmark", tint = iconFg, modifier = Modifier.size(26.dp))
                                    }
                                }

                                MediaType.RADIO -> {
                                    IconButton(onClick = onToggleRecordRadio, modifier = Modifier.size(48.dp)) {
                                        Icon(
                                            imageVector = if (state.isRecordingRadio) Icons.Rounded.Stop else Icons.Rounded.FiberManualRecord,
                                            contentDescription = "Record Radio",
                                            tint = CrimsonPrimary,
                                            modifier = Modifier.size(28.dp),
                                        )
                                    }
                                    IconButton(onClick = onSkipPrevious, modifier = Modifier.size(48.dp)) {
                                        Icon(Icons.Rounded.SkipPrevious, "Previous", tint = iconFg, modifier = Modifier.size(34.dp))
                                    }
                                    PlayPauseFab(state.isPlaying, onTogglePlay)
                                    IconButton(onClick = onSkipNext, modifier = Modifier.size(48.dp)) {
                                        Icon(Icons.Rounded.SkipNext, "Next", tint = iconFg, modifier = Modifier.size(34.dp))
                                    }
                                }

                                else -> {
                                    IconButton(onClick = onToggleShuffle, modifier = Modifier.size(48.dp)) {
                                        Icon(
                                            Icons.Rounded.Shuffle,
                                            "Shuffle",
                                            tint = if (state.shuffleEnabled) CrimsonPrimary else iconFg,
                                        )
                                    }
                                    IconButton(onClick = onSkipPrevious, modifier = Modifier.size(48.dp)) {
                                        Icon(Icons.Rounded.SkipPrevious, "Previous", tint = iconFg, modifier = Modifier.size(36.dp))
                                    }
                                    PlayPauseFab(state.isPlaying, onTogglePlay)
                                    IconButton(onClick = onSkipNext, modifier = Modifier.size(48.dp)) {
                                        Icon(Icons.Rounded.SkipNext, "Next", tint = iconFg, modifier = Modifier.size(36.dp))
                                    }
                                    IconButton(onClick = onCycleRepeat, modifier = Modifier.size(48.dp)) {
                                        Icon(
                                            imageVector = if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                            contentDescription = "Repeat",
                                            tint = if (state.repeatMode != Player.REPEAT_MODE_OFF) CrimsonPrimary else iconFg,
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(16.dp))

                        // Single-row compact bottom dock
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DockAction(
                                icon = Icons.Rounded.QueueMusic,
                                label = "Queue",
                                onClick = onOpenQueue,
                                tint = iconFg,
                                modifier = Modifier.weight(1f),
                            )
                            if (!item.isLive) {
                                DockAction(
                                    icon = Icons.Rounded.Lyrics,
                                    label = if (item.mediaType == MediaType.PODCAST || item.mediaType == MediaType.AUDIOBOOK) "Notes" else "Lyrics",
                                    onClick = onOpenLyricsNotes,
                                    tint = iconFg,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            DockAction(
                                icon = Icons.Rounded.Tune,
                                label = if (state.speed != 1.0f && !item.isLive) "%.2gx".format(state.speed) else "Audio",
                                onClick = onOpenEffects,
                                tint = iconFg,
                                modifier = Modifier.weight(1f),
                            )
                            DockAction(
                                icon = Icons.Rounded.Bedtime,
                                label = if (state.sleepTimerRemainingMs > 0L) formatDuration(state.sleepTimerRemainingMs) else "Timer",
                                onClick = onOpenSleepTimer,
                                tint = if (state.sleepTimerRemainingMs > 0L || state.sleepEndOfTrack) CrimsonPrimary else iconFg,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayPauseFab(isPlaying: Boolean, onClick: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.secondary,
        contentColor = MaterialTheme.colorScheme.onSecondary,
        shape = CircleShape,
        modifier = Modifier
            .size(68.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = MaterialTheme.colorScheme.onSecondary,
                modifier = Modifier.size(36.dp),
            )
        }
    }
}

@Composable
private fun DockAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
    ) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
