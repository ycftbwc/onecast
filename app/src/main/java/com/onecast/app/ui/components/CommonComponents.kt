package com.onecast.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.MediaType
import com.onecast.app.ui.theme.CrimsonContainer
import com.onecast.app.ui.theme.CrimsonPrimary
import com.onecast.app.ui.theme.MonoTabularStyle
import kotlinx.collections.immutable.ImmutableList
import kotlin.math.abs

fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "00:00"
    val totalSec = ms / 1000L
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, mins, secs)
    } else {
        "%02d:%02d".format(mins, secs)
    }
}

fun mediaTypeIcon(type: MediaType): ImageVector = when (type) {
    MediaType.MUSIC, MediaType.LOCAL -> Icons.Rounded.MusicNote
    MediaType.RADIO, MediaType.RECORDING -> Icons.Rounded.Radio
    MediaType.PODCAST -> Icons.Rounded.Podcasts
    MediaType.AUDIOBOOK -> Icons.Rounded.MenuBook
}

fun mediaTypeTint(type: MediaType): Color = when (type) {
    MediaType.MUSIC, MediaType.LOCAL -> Color(0xFF4338CA)
    MediaType.RADIO, MediaType.RECORDING -> Color(0xFF9F1239)
    MediaType.PODCAST -> Color(0xFF065F46)
    MediaType.AUDIOBOOK -> Color(0xFF92400E)
}

@Composable
fun ArtworkImage(
    url: String,
    mediaType: MediaType,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 8.dp,
) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(mediaTypeTint(mediaType).copy(alpha = 0.72f), MaterialTheme.colorScheme.surfaceContainerHigh),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = mediaTypeIcon(mediaType),
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.65f),
            modifier = Modifier.size(24.dp),
        )
        if (url.isNotBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(url)
                    .crossfade(140)
                    .build(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
fun LiveEqualizerBars(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    color: Color = CrimsonPrimary,
) {
    val transition = rememberInfiniteTransition(label = "eq_bars")
    val bar1 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
        label = "b1",
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 0.2f,
        animationSpec = infiniteRepeatable(tween(340, easing = LinearEasing), RepeatMode.Reverse),
        label = "b2",
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(500, easing = LinearEasing), RepeatMode.Reverse),
        label = "b3",
    )

    Box(
        modifier = modifier
            .size(18.dp)
            .drawBehind {
                val h1 = if (isPlaying) size.height * bar1 else size.height * 0.3f
                val h2 = if (isPlaying) size.height * bar2 else size.height * 0.5f
                val h3 = if (isPlaying) size.height * bar3 else size.height * 0.35f
                val w = size.width / 4.5f
                val gap = w * 0.65f
                drawRoundRect(color, Offset(0f, size.height - h1), Size(w, h1), CornerRadius(2f))
                drawRoundRect(color, Offset(w + gap, size.height - h2), Size(w, h2), CornerRadius(2f))
                drawRoundRect(color, Offset((w + gap) * 2f, size.height - h3), Size(w, h3), CornerRadius(2f))
            },
    )
}

@Composable
fun OneCastTopBar(
    title: String,
    showBrandMark: Boolean = false,
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showBrandMark) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(CrimsonContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        IconButton(onClick = onSearchClick, modifier = Modifier.size(48.dp)) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = "Search",
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        IconButton(onClick = onSettingsClick, modifier = Modifier.size(48.dp)) {
            Icon(
                imageVector = Icons.Rounded.Settings,
                contentDescription = "Settings",
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
fun FilterChipStrip(
    options: ImmutableList<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(options.size) { index ->
            val selected = index == selectedIndex
            val bg by animateColorAsState(
                targetValue = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surfaceContainer,
                animationSpec = tween(120),
                label = "chip_bg",
            )
            val fg by animateColorAsState(
                targetValue = if (selected) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurface,
                animationSpec = tween(120),
                label = "chip_fg",
            )
            Surface(
                shape = CircleShape,
                color = bg,
                border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clip(CircleShape)
                    .clickable { onSelect(index) },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = options[index],
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = fg,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun AudioItemRow(
    item: AudioItem,
    isPlayingNow: Boolean,
    isActiveItem: Boolean,
    onClick: () -> Unit,
    onMenuClick: (() -> Unit)? = null,
    onDownloadClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(52.dp)) {
            ArtworkImage(
                url = item.artworkUrl,
                mediaType = item.mediaType,
                contentDescription = item.title,
                modifier = Modifier.fillMaxSize(),
            )
            if (item.isLive) {
                Surface(
                    color = CrimsonContainer,
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(3.dp),
                ) {
                    Text(
                        text = "LIVE",
                        style = MonoTabularStyle.copy(fontSize = TextUnit(8f, TextUnitType.Sp)),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (isActiveItem) CrimsonPrimary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = item.subtitle.ifBlank { item.artistOrAuthor },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isActiveItem) {
            Spacer(Modifier.width(8.dp))
            LiveEqualizerBars(isPlaying = isPlayingNow)
        }
        if (item.isDownloaded) {
            Icon(
                imageVector = Icons.Rounded.OfflinePin,
                contentDescription = "Downloaded",
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier
                    .padding(start = 6.dp)
                    .size(18.dp),
            )
        } else if (onDownloadClick != null && !item.isLive) {
            IconButton(onClick = onDownloadClick, modifier = Modifier.size(44.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = "Download",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        if (onMenuClick != null) {
            IconButton(onClick = onMenuClick, modifier = Modifier.size(44.dp)) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "More options",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
fun MiniPlayerBar(
    item: AudioItem,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    icyTitle: String,
    showPrevNext: Boolean,
    swipeDownToDismiss: Boolean,
    disableSwipeToSkip: Boolean,
    onTogglePlay: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onDismissMiniPlayer: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = if (item.isLive) 1f else if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    val animatedY by animateFloatAsState(
        targetValue = dragY,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "mini_y",
    )
    val trackBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val barColor = CrimsonContainer

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .graphicsLayer {
                translationY = animatedY.coerceAtLeast(0f)
                alpha = (1f - (animatedY.coerceAtLeast(0f) / 220f)).coerceIn(0.2f, 1f)
            }
            .clip(RoundedCornerShape(12.dp))
            .pointerInput(item.id, swipeDownToDismiss, disableSwipeToSkip) {
                detectDragGestures(
                    onDragEnd = {
                        if (swipeDownToDismiss && dragY > 90f) {
                            onDismissMiniPlayer()
                        } else if (!disableSwipeToSkip && abs(dragX) > 100f && abs(dragX) > abs(dragY)) {
                            if (dragX < 0f) onSkipNext() else onSkipPrevious()
                        }
                        dragX = 0f
                        dragY = 0f
                    },
                    onDragCancel = {
                        dragX = 0f
                        dragY = 0f
                    },
                    onDrag = { _, delta ->
                        if (swipeDownToDismiss && (dragY > 8f || (delta.y > 0f && abs(delta.y) > abs(delta.x)))) {
                            dragY = (dragY + delta.y).coerceAtLeast(0f)
                        } else if (!disableSwipeToSkip) {
                            dragX += delta.x
                        }
                    },
                )
            }
            .clickable(onClick = onOpenNowPlaying),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ArtworkImage(
                    url = item.artworkUrl,
                    mediaType = item.mediaType,
                    contentDescription = item.title,
                    modifier = Modifier.size(42.dp),
                    cornerRadius = 6.dp,
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val sub = when {
                        item.isLive && icyTitle.isNotBlank() -> icyTitle
                        item.isLive -> "LIVE · ${item.artistOrAuthor}"
                        durationMs > 0L -> "${item.artistOrAuthor.ifBlank { item.subtitle }} · ${formatDuration(positionMs)}"
                        else -> item.subtitle
                    }
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (showPrevNext) {
                    IconButton(onClick = onSkipPrevious, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.SkipPrevious, "Previous", tint = MaterialTheme.colorScheme.onSurface)
                    }
                }
                IconButton(onClick = onTogglePlay, modifier = Modifier.size(44.dp)) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (showPrevNext) {
                    IconButton(onClick = onSkipNext, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.SkipNext, "Next", tint = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .drawBehind {
                        drawRect(trackBg)
                        drawRect(barColor, size = Size(size.width * progress, size.height))
                    },
            )
        }
    }
}
