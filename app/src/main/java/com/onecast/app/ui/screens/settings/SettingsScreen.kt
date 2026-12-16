package com.onecast.app.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.onecast.app.core.model.AppThemeMode
import com.onecast.app.core.model.AudioQuality
import com.onecast.app.core.model.AudioSettings
import com.onecast.app.ui.screens.queue.formatBytes
import com.onecast.app.ui.theme.CrimsonPrimary
import com.onecast.app.ui.theme.MonoTabularStyle

@Composable
fun SettingsScreen(
    settings: AudioSettings,
    streamCacheBytes: Long,
    downloadCacheBytes: Long,
    onBack: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onToggleLoudness: (Boolean) -> Unit,
    onToggleSkipSilence: (Boolean) -> Unit,
    onToggleWifiOnlyDownloads: (Boolean) -> Unit,
    onTogglePodcastAutoDownload: (Boolean) -> Unit,
    onSelectWifiQuality: (AudioQuality) -> Unit,
    onSelectCellularQuality: (AudioQuality) -> Unit,
    onSelectCacheLimit: (Long) -> Unit,
    onClearStreamCache: () -> Unit,
    onPickLocalFolder: () -> Unit,
    onImportOpml: () -> Unit,
    onExportOpml: () -> Unit,
    onSelectTheme: (AppThemeMode) -> Unit,
) {
    var showWifiQualityDialog by remember { mutableStateOf(false) }
    var showCellQualityDialog by remember { mutableStateOf(false) }
    var showCacheLimitDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
            }
            Text("Settings", style = MaterialTheme.typography.headlineSmall)
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        ) {
            item(key = "sec_audio") {
                SectionLabel("AUDIO & PLAYBACK")
                SettingsCard {
                    SettingRow(
                        title = "Equalizer & Speed",
                        subtitle = if (settings.eqEnabled) "5-band EQ active" else "Flat · System audio effects",
                        trailing = { Icon(Icons.Rounded.ChevronRight, null) },
                        onClick = onOpenEqualizer,
                    )
                    CardDivider()
                    SettingSwitchRow(
                        title = "Loudness Normalization",
                        subtitle = "Balance volume across tracks & shows",
                        checked = settings.loudnessNormalization,
                        onCheckedChange = onToggleLoudness,
                    )
                    CardDivider()
                    SettingSwitchRow(
                        title = "Skip Silence (Podcasts & Books)",
                        subtitle = "Default speed ${settings.defaultPodcastSpeed}x · Skip ${settings.skipBackSeconds}s / ${settings.skipForwardSeconds}s",
                        checked = settings.skipSilence,
                        onCheckedChange = onToggleSkipSilence,
                    )
                    CardDivider()
                    SettingRow(
                        title = "Sleep Timer",
                        subtitle = "End of track or countdown with 15s fade",
                        trailing = { Icon(Icons.Rounded.ChevronRight, null) },
                        onClick = onOpenSleepTimer,
                    )
                }
                Spacer(Modifier.height(18.dp))
            }

            item(key = "sec_stream") {
                SectionLabel("STREAMING & STORAGE")
                SettingsCard {
                    SettingRow(
                        title = "Wi-Fi Audio Quality",
                        subtitle = settings.wifiQuality.label,
                        trailing = { Text(settings.wifiQuality.shortLabel, style = MonoTabularStyle, color = CrimsonPrimary) },
                        onClick = { showWifiQualityDialog = true },
                    )
                    CardDivider()
                    SettingRow(
                        title = "Cellular Audio Quality",
                        subtitle = settings.cellularQuality.label,
                        trailing = { Text(settings.cellularQuality.shortLabel, style = MonoTabularStyle, color = CrimsonPrimary) },
                        onClick = { showCellQualityDialog = true },
                    )
                    CardDivider()
                    SettingSwitchRow(
                        title = "Wi-Fi Only Offline Downloads",
                        subtitle = "Pause downloads automatically on cellular",
                        checked = settings.downloadWifiOnly,
                        onCheckedChange = onToggleWifiOnlyDownloads,
                    )
                    CardDivider()
                    SettingRow(
                        title = "Offline Cache Limit",
                        subtitle = "${formatBytes(streamCacheBytes)} stream + ${formatBytes(downloadCacheBytes)} downloaded",
                        trailing = { Text(formatBytes(settings.cacheLimitBytes), style = MonoTabularStyle, color = CrimsonPrimary) },
                        onClick = { showCacheLimitDialog = true },
                    )
                    CardDivider()
                    SettingRow(
                        title = "Clear Streaming Cache",
                        subtitle = "Free temporary cache without removing Downloads",
                        onClick = onClearStreamCache,
                    )
                }
                Spacer(Modifier.height(18.dp))
            }

            item(key = "sec_backup") {
                SectionLabel("LIBRARY & BACKUP")
                SettingsCard {
                    SettingRow(
                        title = "Local Audio Folders",
                        subtitle = if (settings.localFolderUris.isEmpty()) "MediaStore + pick custom folder" else "${settings.localFolderUris.size} custom folder(s) linked",
                        trailing = { Icon(Icons.Rounded.FolderOpen, null) },
                        onClick = onPickLocalFolder,
                    )
                    CardDivider()
                    SettingSwitchRow(
                        title = "Auto-Download New Podcast Episodes",
                        subtitle = "Sync subscribed RSS feeds in background",
                        checked = settings.podcastAutoDownload,
                        onCheckedChange = onTogglePodcastAutoDownload,
                    )
                    CardDivider()
                    SettingRow(
                        title = "Import OPML Subscriptions",
                        subtitle = "Bring shows from AntennaPod or any podcast app",
                        trailing = { Icon(Icons.Rounded.UploadFile, null) },
                        onClick = onImportOpml,
                    )
                    CardDivider()
                    SettingRow(
                        title = "Export OPML Backup",
                        subtitle = "Save subscribed podcast feeds as OPML 2.0 XML",
                        trailing = { Icon(Icons.Rounded.Download, null) },
                        onClick = onExportOpml,
                    )
                }
                Spacer(Modifier.height(18.dp))
            }

            item(key = "sec_theme") {
                SectionLabel("APPEARANCE")
                SettingsCard {
                    SettingRow(
                        title = "Theme Mode",
                        subtitle = settings.themeMode.label,
                        trailing = { Icon(Icons.Rounded.ChevronRight, null) },
                        onClick = { showThemeDialog = true },
                    )
                }
                Spacer(Modifier.height(28.dp))
            }
        }
    }

    if (showWifiQualityDialog) {
        QualityPickerDialog(
            title = "Wi-Fi Audio Quality",
            selected = settings.wifiQuality,
            onSelect = { onSelectWifiQuality(it); showWifiQualityDialog = false },
            onDismiss = { showWifiQualityDialog = false },
        )
    }

    if (showCellQualityDialog) {
        QualityPickerDialog(
            title = "Cellular Audio Quality",
            selected = settings.cellularQuality,
            onSelect = { onSelectCellularQuality(it); showCellQualityDialog = false },
            onDismiss = { showCellQualityDialog = false },
        )
    }

    if (showCacheLimitDialog) {
        val options = listOf(1L, 2L, 4L, 8L, 16L).map { it * 1024L * 1024L * 1024L }
        AlertDialog(
            onDismissRequest = { showCacheLimitDialog = false },
            title = { Text("Streaming Cache Limit") },
            text = {
                Column {
                    options.forEach { bytes ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectCacheLimit(bytes); showCacheLimitDialog = false }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = settings.cacheLimitBytes == bytes, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Text(formatBytes(bytes))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCacheLimitDialog = false }) { Text("Close") } },
        )
    }

    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text("Appearance") },
            text = {
                Column {
                    AppThemeMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectTheme(mode); showThemeDialog = false }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = settings.themeMode == mode, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Text(mode.label)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showThemeDialog = false }) { Text("Close") } },
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MonoTabularStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column { content() }
    }
}

@Composable
private fun CardDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
}

@Composable
private fun SettingRow(
    title: String,
    subtitle: String,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun QualityPickerDialog(
    title: String,
    selected: AudioQuality,
    onSelect: (AudioQuality) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                AudioQuality.entries.forEach { q ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(q) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selected == q, onClick = null)
                        Spacer(Modifier.width(8.dp))
                        Text(q.label)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
