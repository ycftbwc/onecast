package com.onecast.app.ui.screens.player

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.MediaType
import com.onecast.app.playback.PlaybackUiState
import com.onecast.app.ui.components.ArtworkImage
import com.onecast.app.ui.components.formatDuration
import com.onecast.app.ui.components.mediaTypeTint
import com.onecast.app.ui.theme.CrimsonContainer
import com.onecast.app.ui.theme.CrimsonPrimary
import com.onecast.app.ui.theme.MonoTabularStyle

@Composable
fun NowPlayingSheet(
    state: PlaybackUiState,
    onDismiss: () -> Unit,
    onTogglePlay: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipBy: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: (AudioItem) -> Unit,
    onToggleRecordRadio: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenLyricsNotes: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenEffects: () -> Unit,
    onOpenBookmark: () -> Unit,
    onOpenMenu: (AudioItem) -> Unit,
) {
    val item = state.currentItem ?: return
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val artworkScale by animateFloatAsState(
        targetValue = if (state.isPlaying) 1.0f else 0.93f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium),
        label = "art_scale",
    )

    val ambientTint = mediaTypeTint(item.mediaType)
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    val duration = state.durationMs.coerceAtLeast(1L)
    val currentFrac = if (isScrubbing) scrubFraction else (state.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { translationY = dragOffsetY.coerceAtLeast(0f) }
            .background(
                Brush.verticalGradient(
                    listOf(
                        ambientTint.copy(alpha = 0.36f),
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.background,
                    ),
                ),
            )
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (dragOffsetY > 180f) onDismiss()
                        dragOffsetY = 0f
                    },
                    onDragCancel = { dragOffsetY = 0f },
                    onVerticalDrag = { _, dy -> dragOffsetY = (dragOffsetY + dy).coerceAtLeast(0f) },
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.KeyboardArrowDown, "Collapse", modifier = Modifier.size(28.dp))
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = item.mediaType.name,
                        style = MonoTabularStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { onOpenMenu(item) }) {
                    Icon(Icons.Rounded.MoreVert, "More")
                }
            }

            Spacer(Modifier.weight(0.5f))

            // Hero artwork
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.84f)
                    .aspectRatio(1f)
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
                            .padding(12.dp),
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

            Spacer(Modifier.weight(0.6f))

            // Title & Author + Like
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    val subtitleLine = when {
                        item.isLive && state.icyTitle.isNotBlank() -> state.icyTitle
                        item.collectionTitle.isNotBlank() -> "${item.artistOrAuthor} · ${item.collectionTitle}"
                        else -> item.artistOrAuthor.ifBlank { item.subtitle }
                    }
                    Text(
                        text = subtitleLine,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = { onToggleLike(item) }) {
                    Icon(
                        imageVector = if (item.isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Like",
                        tint = if (item.isLiked) CrimsonPrimary else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Timeline scrubber or Live status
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
                        thumbColor = Color.White,
                        activeTrackColor = CrimsonContainer,
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val displayedPos = if (isScrubbing) (scrubFraction * duration).toLong() else state.positionMs
                    Text(formatDuration(displayedPos), style = MonoTabularStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatDuration(state.durationMs), style = MonoTabularStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (state.isRecordingRadio) "Recording live stream · ${formatDuration(state.recordingElapsedMs)}"
                            else "Streaming live internet radio",
                            style = MonoTabularStyle,
                            color = if (state.isRecordingRadio) CrimsonPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                    }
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
                                modifier = Modifier
                                    .clickable { onOpenEffects() }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                        IconButton(onClick = { onSkipBy(-10_000L) }) {
                            Icon(Icons.Rounded.Replay10, "Back 10s", modifier = Modifier.size(32.dp))
                        }
                        PlayPauseFab(state.isPlaying, onTogglePlay)
                        IconButton(onClick = { onSkipBy(30_000L) }) {
                            Icon(Icons.Rounded.Forward30, "Forward 30s", modifier = Modifier.size(32.dp))
                        }
                        IconButton(onClick = onOpenBookmark) {
                            Icon(Icons.Rounded.BookmarkAdd, "Bookmark", modifier = Modifier.size(26.dp))
                        }
                    }

                    MediaType.RADIO -> {
                        IconButton(onClick = onToggleRecordRadio) {
                            Icon(
                                imageVector = if (state.isRecordingRadio) Icons.Rounded.Stop else Icons.Rounded.FiberManualRecord,
                                contentDescription = "Record Radio",
                                tint = CrimsonPrimary,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        IconButton(onClick = onSkipPrevious) {
                            Icon(Icons.Rounded.SkipPrevious, "Previous", modifier = Modifier.size(34.dp))
                        }
                        PlayPauseFab(state.isPlaying, onTogglePlay)
                        IconButton(onClick = onSkipNext) {
                            Icon(Icons.Rounded.SkipNext, "Next", modifier = Modifier.size(34.dp))
                        }
                        IconButton(onClick = onOpenEffects) {
                            Icon(Icons.Rounded.Tune, "Audio FX", modifier = Modifier.size(26.dp))
                        }
                    }

                    else -> {
                        IconButton(onClick = onToggleShuffle) {
                            Icon(
                                Icons.Rounded.Shuffle,
                                "Shuffle",
                                tint = if (state.shuffleEnabled) CrimsonPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = onSkipPrevious) {
                            Icon(Icons.Rounded.SkipPrevious, "Previous", modifier = Modifier.size(36.dp))
                        }
                        PlayPauseFab(state.isPlaying, onTogglePlay)
                        IconButton(onClick = onSkipNext) {
                            Icon(Icons.Rounded.SkipNext, "Next", modifier = Modifier.size(36.dp))
                        }
                        IconButton(onClick = onCycleRepeat) {
                            Icon(
                                imageVector = if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                contentDescription = "Repeat",
                                tint = if (state.repeatMode != Player.REPEAT_MODE_OFF) CrimsonPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(22.dp))

            // Bottom Dock
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround,
            ) {
                DockAction(Icons.Rounded.QueueMusic, "Up next", onOpenQueue)
                DockAction(Icons.Rounded.Lyrics, "Lyrics / Notes", onOpenLyricsNotes)
                DockAction(Icons.Rounded.Tune, "Audio FX", onOpenEffects)
                DockAction(
                    Icons.Rounded.Bedtime,
                    if (state.sleepTimerRemainingMs > 0L) formatDuration(state.sleepTimerRemainingMs) else "Timer",
                    onOpenSleepTimer,
                    tint = if (state.sleepTimerRemainingMs > 0L || state.sleepEndOfTrack) CrimsonPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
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
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint)
    }
}
