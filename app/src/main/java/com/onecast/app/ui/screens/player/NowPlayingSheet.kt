package com.onecast.app.ui.screens.player

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NowPlayingSheet(
    state: PlaybackUiState,
    skipSilence: Boolean,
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
    onToggleSkipSilence: (Boolean) -> Unit,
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

    val artworkScale by animateFloatAsState(
        targetValue = if (state.isPlaying) 1.0f else 0.94f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium),
        label = "art_scale",
    )

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    val duration = state.durationMs.coerceAtLeast(1L)
    val currentFrac = if (isScrubbing) scrubFraction else (state.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)

    // NestedScrollConnection intercepts downward drag/overscroll when scrolled to the top so
    // swipe-down-to-dismiss works smoothly alongside the scrollable body.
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
            val artworkSize = minOf(maxWidth * 0.78f, maxHeight * 0.36f).coerceIn(136.dp, 310.dp)
            val iconFg = MaterialTheme.colorScheme.onBackground
            val mutedFg = MaterialTheme.colorScheme.onSurfaceVariant

            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Dedicated draggable header bar (always dismisses on swipe down regardless of body scroll)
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
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(4.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = CircleShape,
                        modifier = Modifier.size(width = 36.dp, height = 4.dp),
                    ) {}
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.KeyboardArrowDown, "Collapse", tint = iconFg, modifier = Modifier.size(28.dp))
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = item.mediaType.name,
                                style = MonoTabularStyle,
                                color = mutedFg,
                            )
                        }
                        IconButton(onClick = { onTogglePin(item) }, modifier = Modifier.size(48.dp)) {
                            Icon(
                                imageVector = if (item.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                                contentDescription = if (item.isPinned) "Unpin from Home" else "Pin to Home",
                                tint = if (item.isPinned) CrimsonPrimary else iconFg,
                            )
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
                        .verticalScroll(scrollState)
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(8.dp))

                    // Responsive Hero artwork
                    Box(
                        modifier = Modifier
                            .size(artworkSize)
                            .graphicsLayer {
                                scaleX = artworkScale
                                scaleY = artworkScale
                            },
                    ) {
                        ArtworkImage(
                            url = item.artworkUrl,
                            mediaType = item.mediaType,
                            contentDescription = item.title,
                            modifier = Modifier.fillMaxSize(),
                            cornerRadius = 16.dp,
                        )
                        if (item.isLive) {
                            Surface(
                                color = CrimsonContainer,
                                shape = CircleShape,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(10.dp),
                            ) {
                                Text(
                                    text = if (state.icyBitrateKbps > 0) "LIVE · ${state.icyBitrateKbps} kbps" else "LIVE STREAM",
                                    style = MonoTabularStyle.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(18.dp))

                    // Title & Clickable Artist + Like
                    val canOpenArtist = !item.isLive && item.artistOrAuthor.isNotBlank()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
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
                        }
                        IconButton(onClick = { onToggleLike(item) }, modifier = Modifier.size(48.dp)) {
                            Icon(
                                imageVector = if (item.isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = "Like",
                                tint = if (item.isLiked) CrimsonPrimary else iconFg,
                            )
                        }
                    }

                    // Quick-access chips: RYD likes/dislikes & Skip Silence toggle (REQ #12)
                    if (state.voteCounts != null || !item.isLive) {
                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            state.voteCounts?.let { votes ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    shape = CircleShape,
                                ) {
                                    Text(
                                        text = "${formatCompactCount(votes.likes)} likes · ${formatCompactCount(votes.dislikes)} dislikes",
                                        style = MonoTabularStyle,
                                        color = mutedFg,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }
                            if (!item.isLive) {
                                Surface(
                                    color = if (skipSilence) CrimsonContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    shape = CircleShape,
                                    border = if (skipSilence) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { onToggleSkipSilence(!skipSilence) },
                                ) {
                                    Text(
                                        text = if (skipSilence) "Skip Silence: On" else "Skip Silence",
                                        style = MonoTabularStyle,
                                        color = if (skipSilence) Color.White else iconFg,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // Timeline scrubber with SponsorBlock overlay
                    if (!item.isLive) {
                        Box(modifier = Modifier.fillMaxWidth()) {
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
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            val displayedPos = if (isScrubbing) (scrubFraction * duration).toLong() else state.positionMs
                            Text(formatDuration(displayedPos), style = MonoTabularStyle, color = mutedFg)
                            Text(formatDuration(state.durationMs), style = MonoTabularStyle, color = mutedFg)
                        }
                    } else {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = if (state.isRecordingRadio) "Recording live stream · ${formatDuration(state.recordingElapsedMs)}"
                                else "Streaming live internet radio",
                                style = MonoTabularStyle,
                                color = if (state.isRecordingRadio) CrimsonPrimary else mutedFg,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            )
                        }
                    }

                    Spacer(Modifier.height(18.dp))

                    // Format-Adaptive Transport Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        when (item.mediaType) {
                            MediaType.PODCAST, MediaType.AUDIOBOOK -> {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { onOpenEffects() },
                                ) {
                                    Text(
                                        "%.2gx".format(state.speed),
                                        style = MonoTabularStyle.copy(fontWeight = FontWeight.Bold),
                                        color = iconFg,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    )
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
                                IconButton(onClick = onOpenEffects, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Rounded.Tune, "Audio FX", tint = iconFg, modifier = Modifier.size(26.dp))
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

                    Spacer(Modifier.height(22.dp))

                    // Bottom Dock
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DockAction(Icons.Rounded.QueueMusic, "Up next", onOpenQueue, tint = iconFg)
                        DockAction(Icons.Rounded.Lyrics, "Lyrics & notes", onOpenLyricsNotes, tint = iconFg)
                        DockAction(Icons.Rounded.Tune, "Speed & EQ", onOpenEffects, tint = iconFg)
                        DockAction(
                            Icons.Rounded.Bedtime,
                            if (state.sleepTimerRemainingMs > 0L) formatDuration(state.sleepTimerRemainingMs) else "Timer",
                            onOpenSleepTimer,
                            tint = if (state.sleepTimerRemainingMs > 0L || state.sleepEndOfTrack) CrimsonPrimary else iconFg,
                        )
                    }
                    Spacer(Modifier.height(16.dp))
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
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
    }
}

private fun formatCompactCount(n: Long): String = when {
    n >= 1_000_000 -> "%.1fM".format(n / 1_000_000.0)
    n >= 1_000 -> "%.1fK".format(n / 1_000.0)
    else -> n.toString()
}
