package com.onecast.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material.icons.rounded.Share
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.AudioSettings
import com.onecast.app.core.model.CollectionItem
import com.onecast.app.playback.AudioEffectsController
import com.onecast.app.playback.SleepTimerState
import com.onecast.app.ui.theme.CrimsonContainer
import com.onecast.app.ui.theme.CrimsonPrimary
import com.onecast.app.ui.theme.MonoTabularStyle

@Composable
fun AddUrlDialog(
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text("Add Stream, RSS, or Track") },
        text = {
            Column {
                Text(
                    "Paste a YouTube Music, Spotify, Apple Music, TIDAL, podcast RSS, radio M3U/PLS, or LibriVox URL.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text("https://...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (text.isNotBlank()) onSubmit(text.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonContainer),
            ) {
                Text("Add", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text("New Playlist") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    placeholder = { Text("Late Night Focus") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = tags,
                    onValueChange = { tags = it },
                    label = { Text("Tags (comma-separated, optional)") },
                    placeholder = { Text("ambient, focus") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onCreate(name.trim(), tags.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonContainer),
            ) {
                Text("Create", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun BookmarkDialog(
    positionMs: Long,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text("Add Bookmark at ${formatDuration(positionMs)}") },
        text = {
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                placeholder = { Text("Key quote or chapter highlight") },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = { onSave(note.ifBlank { "Bookmark @ ${formatDuration(positionMs)}" }) },
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonContainer),
            ) { Text("Save", color = Color.White) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SleepTimerSheet(
    state: SleepTimerState,
    shakeEnabled: Boolean,
    onSelectMinutes: (Int) -> Unit,
    onSelectEndOfTrack: () -> Unit,
    onToggleShake: (Boolean) -> Unit,
    onCancelTimer: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Text("Sleep Timer", style = MaterialTheme.typography.headlineSmall)
            if (state.isActive) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (state.endOfTrackMode) "Stops after current track / chapter" else "Remaining: ${formatDuration(state.remainingMs)} (15s fade-out)",
                    style = MonoTabularStyle,
                    color = CrimsonPrimary,
                )
            }
            Spacer(Modifier.height(16.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(5, 10, 15, 30, 45, 60, 90).forEach { mins ->
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.clickable {
                            onSelectMinutes(mins)
                            onDismiss()
                        },
                    ) {
                        Text(
                            "$mins min",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.clickable {
                        onSelectEndOfTrack()
                        onDismiss()
                    },
                ) {
                    Text(
                        "End of track",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Shake to extend +10m", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Gently shake device during countdown to add 10 minutes",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = shakeEnabled, onCheckedChange = onToggleShake)
            }
            if (state.isActive) {
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = {
                        onCancelTimer()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Turn Off Timer")
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AudioEffectsSheet(
    settings: AudioSettings,
    currentSpeed: Float,
    currentPitch: Float,
    onSpeedAndPitchChange: (Float, Float) -> Unit,
    onToggleSkipSilence: (Boolean) -> Unit,
    onToggleEq: (Boolean) -> Unit,
    onSelectPreset: (Int, List<Int>) -> Unit,
    onBandChange: (Int, Int) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onVirtualizerChange: (Int) -> Unit,
    onLoudnessGainChange: (Int) -> Unit,
    onToggleLoudness: (Boolean) -> Unit,
    onToggleDisableDrc: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val freqLabels = listOf("60Hz", "230Hz", "910Hz", "3.6k", "14k")
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp),
        ) {
            Text("Audio Engine & Equalizer", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(12.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Playback Speed", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text("%.2fx".format(currentSpeed), style = MonoTabularStyle, color = CrimsonPrimary)
            }
            Slider(
                value = currentSpeed,
                onValueChange = { onSpeedAndPitchChange(it, currentPitch) },
                valueRange = 0.25f..3.0f,
                colors = SliderDefaults.colors(thumbColor = CrimsonPrimary, activeTrackColor = CrimsonContainer),
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Pitch", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text("%.2fx".format(currentPitch), style = MonoTabularStyle, color = CrimsonPrimary)
            }
            Slider(
                value = currentPitch,
                onValueChange = { onSpeedAndPitchChange(currentSpeed, it) },
                valueRange = 0.5f..2.0f,
                colors = SliderDefaults.colors(thumbColor = CrimsonPrimary, activeTrackColor = CrimsonContainer),
            )

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Skip Silence", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Switch(checked = settings.skipSilence, onCheckedChange = onToggleSkipSilence)
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Smart Loudness Gain", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Switch(checked = settings.loudnessNormalization, onCheckedChange = onToggleLoudness)
            }
            if (settings.loudnessNormalization && !settings.disableDrcAudio) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Target Boost", style = MonoTabularStyle, modifier = Modifier.widthIn(min = 54.dp))
                    Slider(
                        value = settings.loudnessGainMb.toFloat(),
                        onValueChange = { onLoudnessGainChange(it.toInt()) },
                        valueRange = 0f..1500f,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(thumbColor = CrimsonPrimary, activeTrackColor = CrimsonContainer),
                    )
                    Text("+${settings.loudnessGainMb / 100} dB", style = MonoTabularStyle)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Disable DRC Compression", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Switch(checked = settings.disableDrcAudio, onCheckedChange = onToggleDisableDrc)
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("5-Band Equalizer (${AudioEffectsController.PRESETS.size} profiles)", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Switch(checked = settings.eqEnabled, onCheckedChange = onToggleEq)
            }

            if (settings.eqEnabled) {
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AudioEffectsController.PRESETS.forEachIndexed { idx, preset ->
                        val active = settings.eqPresetIndex == idx
                        Surface(
                            shape = CircleShape,
                            color = if (active) CrimsonContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = if (active) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.clickable { onSelectPreset(idx, preset.bandOffsetsMb) },
                        ) {
                            Text(
                                preset.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) Color.White else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                settings.eqBandLevels.forEachIndexed { idx, levelMb ->
                    var sliderVal by remember(levelMb) { mutableFloatStateOf(levelMb.toFloat()) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(freqLabels.getOrElse(idx) { "" }, style = MonoTabularStyle, modifier = Modifier.widthIn(min = 52.dp))
                        Slider(
                            value = sliderVal,
                            onValueChange = { sliderVal = it },
                            onValueChangeFinished = { onBandChange(idx, sliderVal.toInt()) },
                            valueRange = -1000f..1000f,
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.onSurface, activeTrackColor = CrimsonPrimary),
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Bass", style = MonoTabularStyle, modifier = Modifier.widthIn(min = 52.dp))
                    Slider(
                        value = settings.bassBoostStrength.toFloat(),
                        onValueChange = { onBassBoostChange(it.toInt()) },
                        valueRange = 0f..1000f,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.onSurface, activeTrackColor = CrimsonPrimary),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Wide", style = MonoTabularStyle, modifier = Modifier.widthIn(min = 52.dp))
                    Slider(
                        value = settings.virtualizerStrength.toFloat(),
                        onValueChange = { onVirtualizerChange(it.toInt()) },
                        valueRange = 0f..1000f,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.onSurface, activeTrackColor = CrimsonPrimary),
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioItemActionSheet(
    item: AudioItem,
    playlists: List<CollectionItem>,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onToggleLike: () -> Unit,
    onTogglePin: () -> Unit,
    onDownload: () -> Unit,
    onAddToPlaylist: (String) -> Unit,
    onOpenArtist: (() -> Unit)? = null,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(modifier = Modifier.padding(bottom = 24.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ArtworkImage(item.artworkUrl, item.mediaType, item.title, modifier = Modifier.width(48.dp).height(48.dp))
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
            val itemColors = ListItemDefaults.colors(containerColor = Color.Transparent)
            if (onOpenArtist != null && !item.isLive && item.artistOrAuthor.isNotBlank()) {
                ListItem(
                    headlineContent = { Text("Go to artist (${item.artistOrAuthor})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingContent = { Icon(Icons.Rounded.Person, null) },
                    colors = itemColors,
                    modifier = Modifier.clickable { onOpenArtist(); onDismiss() },
                )
            }
            ListItem(
                headlineContent = { Text("Play next") },
                leadingContent = { Icon(Icons.Rounded.QueuePlayNext, null) },
                colors = itemColors,
                modifier = Modifier.clickable { onPlayNext(); onDismiss() },
            )
            ListItem(
                headlineContent = { Text("Add to queue") },
                leadingContent = { Icon(Icons.Rounded.PlaylistAdd, null) },
                colors = itemColors,
                modifier = Modifier.clickable { onAddToQueue(); onDismiss() },
            )
            ListItem(
                headlineContent = { Text(if (item.isPinned) "Unpin from Home" else "Pin to Home") },
                leadingContent = {
                    Icon(
                        imageVector = if (item.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                        contentDescription = null,
                        tint = if (item.isPinned) CrimsonPrimary else MaterialTheme.colorScheme.onSurface,
                    )
                },
                colors = itemColors,
                modifier = Modifier.clickable { onTogglePin(); onDismiss() },
            )
            ListItem(
                headlineContent = { Text(if (item.isLiked) "Remove from Saved & Liked" else "Save to Liked") },
                leadingContent = {
                    Icon(if (item.isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null, tint = if (item.isLiked) CrimsonPrimary else MaterialTheme.colorScheme.onSurface)
                },
                colors = itemColors,
                modifier = Modifier.clickable { onToggleLike(); onDismiss() },
            )
            if (!item.isLive && !item.isDownloaded) {
                ListItem(
                    headlineContent = { Text("Download for offline") },
                    leadingContent = { Icon(Icons.Rounded.Download, null) },
                    colors = itemColors,
                    modifier = Modifier.clickable { onDownload(); onDismiss() },
                )
            }
            playlists.filter { it.id.startsWith("pl_") }.forEach { pl ->
                ListItem(
                    headlineContent = { Text("Add to \"${pl.title}\"") },
                    leadingContent = { Icon(Icons.Rounded.BookmarkAdd, null) },
                    colors = itemColors,
                    modifier = Modifier.clickable { onAddToPlaylist(pl.id); onDismiss() },
                )
            }
            ListItem(
                headlineContent = { Text("Share link") },
                leadingContent = { Icon(Icons.Rounded.Share, null) },
                colors = itemColors,
                modifier = Modifier.clickable { onShare(); onDismiss() },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueBottomSheet(
    queue: List<AudioItem>,
    currentIndex: Int,
    autoplayEnabled: Boolean,
    onToggleAutoplay: (Boolean) -> Unit,
    onPlayQueueItem: (AudioItem) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .padding(bottom = 18.dp),
        ) {
            val totalDur = queue.sumOf { it.durationMs }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Up Next", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "${queue.size} items · ${formatDuration(totalDur)}",
                        style = MonoTabularStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text("Autoplay", style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.width(8.dp))
                Switch(checked = autoplayEnabled, onCheckedChange = onToggleAutoplay)
            }
            Spacer(Modifier.height(6.dp))
            if (queue.isEmpty()) {
                Text(
                    "Queue is empty.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                )
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    itemsIndexed(queue, key = { idx, it -> "qb_${idx}_${it.id}" }) { index, item ->
                        val isCurrent = index == currentIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 58.dp)
                                .clickable { onPlayQueueItem(item) }
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ArtworkImage(item.artworkUrl, item.mediaType, item.title, modifier = Modifier.size(44.dp))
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
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (index > 0) {
                                IconButton(onClick = { onMoveQueueItem(index, index - 1) }, modifier = Modifier.size(36.dp)) {
                                    Icon(Icons.Rounded.ArrowUpward, "Move up", modifier = Modifier.size(18.dp))
                                }
                            }
                            if (index < queue.lastIndex) {
                                IconButton(onClick = { onMoveQueueItem(index, index + 1) }, modifier = Modifier.size(36.dp)) {
                                    Icon(Icons.Rounded.ArrowDownward, "Move down", modifier = Modifier.size(18.dp))
                                }
                            }
                            IconButton(onClick = { onRemoveQueueItem(index) }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Rounded.Close, "Remove", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
