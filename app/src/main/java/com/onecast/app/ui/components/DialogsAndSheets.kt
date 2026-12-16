package com.onecast.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
                    "Paste a YouTube Music URL, podcast RSS feed, radio M3U/PLS/stream link, or LibriVox URL.",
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
                Text("Add")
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
    onCreate: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text("New Playlist") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = { Text("Late Night Focus") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onCreate(name.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonContainer),
            ) {
                Text("Create")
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
            ) { Text("Save") }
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
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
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
    onSpeedChange: (Float) -> Unit,
    onToggleEq: (Boolean) -> Unit,
    onSelectPreset: (Int, List<Int>) -> Unit,
    onBandChange: (Int, Int) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onToggleLoudness: (Boolean) -> Unit,
    onOpenSystemEq: () -> Unit,
    onDismiss: () -> Unit,
) {
    val freqLabels = listOf("60Hz", "230Hz", "910Hz", "3.6k", "14k")
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Audio & Equalizer", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = onOpenSystemEq) {
                    Icon(Icons.Rounded.Tune, null)
                    Spacer(Modifier.width(4.dp))
                    Text("System EQ")
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Playback Speed", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text("%.2fx".format(currentSpeed), style = MonoTabularStyle, color = CrimsonPrimary)
            }
            Slider(
                value = currentSpeed,
                onValueChange = onSpeedChange,
                valueRange = 0.5f..2.5f,
                colors = SliderDefaults.colors(thumbColor = CrimsonPrimary, activeTrackColor = CrimsonContainer),
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Loudness Normalization", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Switch(checked = settings.loudnessNormalization, onCheckedChange = onToggleLoudness)
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("5-Band Equalizer", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Switch(checked = settings.eqEnabled, onCheckedChange = onToggleEq)
            }
            if (settings.eqEnabled) {
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AudioEffectsController.PRESETS.forEachIndexed { idx, preset ->
                        val active = settings.eqPresetIndex == idx
                        Surface(
                            shape = CircleShape,
                            color = if (active) CrimsonContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.clickable { onSelectPreset(idx, preset.bandOffsetsMb) },
                        ) {
                            Text(
                                preset.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) Color.White else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                settings.eqBandLevels.forEachIndexed { idx, levelMb ->
                    var sliderVal by remember(levelMb) { mutableFloatStateOf(levelMb.toFloat()) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(freqLabels.getOrElse(idx) { "" }, style = MonoTabularStyle, modifier = Modifier.width(48.dp))
                        Slider(
                            value = sliderVal,
                            onValueChange = { sliderVal = it },
                            onValueChangeFinished = { onBandChange(idx, sliderVal.toInt()) },
                            valueRange = -1000f..1000f,
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = CrimsonPrimary),
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Bass", style = MonoTabularStyle, modifier = Modifier.width(48.dp))
                    Slider(
                        value = settings.bassBoostStrength.toFloat(),
                        onValueChange = { onBassBoostChange(it.toInt()) },
                        valueRange = 0f..1000f,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = CrimsonPrimary),
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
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
    onDownload: () -> Unit,
    onAddToPlaylist: (String) -> Unit,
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
                    headlineContent = { Text("Add to "${pl.title}"") },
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
