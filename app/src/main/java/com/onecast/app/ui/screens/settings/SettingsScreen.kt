package com.onecast.app.ui.screens.settings

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.onecast.app.core.model.AppThemeMode
import com.onecast.app.core.model.AudioQuality
import com.onecast.app.core.model.AudioSettings
import com.onecast.app.core.model.PlaylistTapAction
import com.onecast.app.core.model.StartTabOption
import com.onecast.app.playback.AudioEffectsController
import com.onecast.app.ui.screens.queue.formatBytes
import com.onecast.app.ui.screens.queue.formatCacheLimit
import com.onecast.app.ui.theme.CrimsonPrimary
import com.onecast.app.ui.theme.MonoTabularStyle

private enum class SettingsPage(val title: String) {
    ROOT("Settings"),
    AUDIO("Audio & Playback"),
    OFFLINE("Quality & Offline"),
    LIBRARY("Library & Backup"),
    INTERFACE("Interface & Controls"),
    INTEGRATIONS("Integrations & Logs"),
}

@Composable
fun SettingsScreen(
    settings: AudioSettings,
    streamCacheBytes: Long,
    downloadCacheBytes: Long,
    onBack: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onToggleLoudness: (Boolean) -> Unit,
    onToggleDisableDrc: (Boolean) -> Unit,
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
    onSelectCrossfade: (Int) -> Unit,
    onToggleSponsorBlock: (Boolean) -> Unit,
    onToggleNoAutoMix: (Boolean) -> Unit,
    onToggleRememberRepeat: (Boolean) -> Unit,
    onToggleRememberShuffle: (Boolean) -> Unit,
    onTogglePauseWhenMuted: (Boolean) -> Unit,
    onToggleDisableDucking: (Boolean) -> Unit,
    onToggleMiniPrevNext: (Boolean) -> Unit,
    onToggleSwipeDismissMini: (Boolean) -> Unit,
    onToggleDisableSwipeTrack: (Boolean) -> Unit,
    onToggleSmartDownloads: (Boolean) -> Unit,
    onToggleForcePortrait: (Boolean) -> Unit,
    onToggleAlwaysFullscreen: (Boolean) -> Unit,
    onToggleKeepScreenLyrics: (Boolean) -> Unit,
    onSelectStartTab: (StartTabOption) -> Unit,
    onSelectPlaylistTapAction: (PlaylistTapAction) -> Unit,
    onSaveListenBrainzToken: (String) -> Unit,
    onGetDiagnosticDump: () -> String,
) {
    var activePage by rememberSaveable { mutableStateOf(SettingsPage.ROOT) }
    var showWifiQualityDialog by remember { mutableStateOf(false) }
    var showCellQualityDialog by remember { mutableStateOf(false) }
    var showCacheLimitDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showCrossfadeDialog by remember { mutableStateOf(false) }
    var showStartTabDialog by remember { mutableStateOf(false) }
    var showTapActionDialog by remember { mutableStateOf(false) }
    var showLbDialog by remember { mutableStateOf(false) }
    var showDiagDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = activePage != SettingsPage.ROOT) { activePage = SettingsPage.ROOT }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = { if (activePage == SettingsPage.ROOT) onBack() else activePage = SettingsPage.ROOT },
                modifier = Modifier.size(48.dp),
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
            }
            Text(activePage.title, style = MaterialTheme.typography.headlineSmall)
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        ) {
            when (activePage) {
                SettingsPage.ROOT -> {
                    item(key = "quick_sec") {
                        SectionLabel("Quick controls")
                        SettingsCard {
                            val presetName = AudioEffectsController.PRESETS.getOrNull(settings.eqPresetIndex)?.name ?: "Custom"
                            SettingRow(
                                "Equalizer, Speed & Pitch",
                                if (settings.eqEnabled) "$presetName preset active" else "24 built-in presets",
                                chevron = true,
                                onClick = onOpenEqualizer,
                            )
                            CardDivider()
                            SettingRow("Theme Mode", settings.themeMode.label, chevron = true) { showThemeDialog = true }
                            CardDivider()
                            SettingSwitchRow("Always Fullscreen", "Hide system bars for more screen space", settings.alwaysFullscreen, onToggleAlwaysFullscreen)
                        }
                        Spacer(Modifier.height(20.dp))
                    }

                    item(key = "categories_sec") {
                        SectionLabel("Categories")
                        SettingsCard {
                            CategoryRow(Icons.Rounded.GraphicEq, "Audio & Playback", "Loudness, skip silence, crossfade, focus, timer") { activePage = SettingsPage.AUDIO }
                            CardDivider()
                            CategoryRow(Icons.Rounded.HighQuality, "Quality & Offline", "${settings.wifiQuality.shortLabel} Wi-Fi · ${formatBytes(streamCacheBytes + downloadCacheBytes)} stored") { activePage = SettingsPage.OFFLINE }
                            CardDivider()
                            CategoryRow(Icons.Rounded.LibraryMusic, "Library & Backup", "Local folders, podcast sync, OPML import & export") { activePage = SettingsPage.LIBRARY }
                            CardDivider()
                            CategoryRow(Icons.Rounded.Palette, "Interface & Controls", "Start page, mini-player gestures, orientation") { activePage = SettingsPage.INTERFACE }
                            CardDivider()
                            CategoryRow(Icons.Rounded.Tune, "Integrations & Logs", "SponsorBlock, autoplay, ListenBrainz, logs") { activePage = SettingsPage.INTEGRATIONS }
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }

                SettingsPage.AUDIO -> {
                    item(key = "sub_audio") {
                        SettingsCard {
                            val presetName = AudioEffectsController.PRESETS.getOrNull(settings.eqPresetIndex)?.name ?: "Custom"
                            SettingRow(
                                "Equalizer, Speed & Pitch",
                                if (settings.eqEnabled) "$presetName · ${AudioEffectsController.PRESETS.size} built-in profiles" else "Off · ${AudioEffectsController.PRESETS.size} profiles available",
                                chevron = true,
                                onClick = onOpenEqualizer,
                            )
                            CardDivider()
                            SettingSwitchRow("Smart Loudness Gain", "Normalize & boost quiet tracks (${settings.loudnessGainMb / 100} dB)", settings.loudnessNormalization, onToggleLoudness)
                            CardDivider()
                            SettingSwitchRow("Disable DRC Compression", "Keep full original dynamic range", settings.disableDrcAudio, onToggleDisableDrc)
                            CardDivider()
                            SettingSwitchRow("Skip Silence", "Automatically skip pauses in podcasts & books", settings.skipSilence, onToggleSkipSilence)
                            CardDivider()
                            SettingRow(
                                "Crossfade",
                                if (settings.crossfadeSeconds == 0) "Off" else "${settings.crossfadeSeconds}s smooth fade between tracks",
                                trailing = { Text(if (settings.crossfadeSeconds == 0) "Off" else "${settings.crossfadeSeconds}s", style = MonoTabularStyle, color = CrimsonPrimary) },
                            ) { showCrossfadeDialog = true }
                            CardDivider()
                            SettingSwitchRow("Disable Audio Ducking", "Keep volume steady during notifications", settings.disableAudioDucking, onToggleDisableDucking)
                            CardDivider()
                            SettingSwitchRow("Pause When Muted", "Pause on zero media volume and resume when raised", settings.pauseWhenMuted, onTogglePauseWhenMuted)
                            CardDivider()
                            SettingRow("Sleep Timer", "Countdown with 15s fade-out or end of track", chevron = true, onClick = onOpenSleepTimer)
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }

                SettingsPage.OFFLINE -> {
                    item(key = "sub_offline") {
                        SettingsCard {
                            SettingRow(
                                "Wi-Fi Audio Quality",
                                settings.wifiQuality.label,
                                trailing = { Text(settings.wifiQuality.shortLabel, style = MonoTabularStyle, color = CrimsonPrimary) },
                            ) { showWifiQualityDialog = true }
                            CardDivider()
                            SettingRow(
                                "Cellular Audio Quality",
                                settings.cellularQuality.label,
                                trailing = { Text(settings.cellularQuality.shortLabel, style = MonoTabularStyle, color = CrimsonPrimary) },
                            ) { showCellQualityDialog = true }
                            CardDivider()
                            SettingSwitchRow("Wi-Fi Only Offline Downloads", "Pause downloads automatically on cellular", settings.downloadWifiOnly, onToggleWifiOnlyDownloads)
                            CardDivider()
                            SettingSwitchRow("Smart Downloads", "Auto-download frequently replayed tracks", settings.smartDownloadsEnabled, onToggleSmartDownloads)
                            CardDivider()
                            SettingRow(
                                "Stream Cache Limit",
                                "${formatBytes(streamCacheBytes)} cached + ${formatBytes(downloadCacheBytes)} downloaded",
                                trailing = { Text(formatCacheLimit(settings.cacheLimitBytes), style = MonoTabularStyle, color = CrimsonPrimary) },
                            ) { showCacheLimitDialog = true }
                            CardDivider()
                            SettingRow("Clear Streaming Cache", "Free temporary cache without removing explicit downloads", onClick = onClearStreamCache)
                            CardDivider()
                            SettingRow("Storage Locations", "Recordings: Music/OneCast/Recordings/ · Offline cache: App offline storage (managed by OneCast)", onClick = {})
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }

                SettingsPage.LIBRARY -> {
                    item(key = "sub_library") {
                        SettingsCard {
                            SettingRow(
                                "Local Audio Folders",
                                if (settings.localFolderUris.isEmpty()) "MediaStore + pick custom folder" else "${settings.localFolderUris.size} custom folder(s) linked",
                                trailing = { Icon(Icons.Rounded.FolderOpen, null) },
                                onClick = onPickLocalFolder,
                            )
                            CardDivider()
                            SettingSwitchRow("Auto-Download New Podcast Episodes", "Sync subscribed RSS feeds in background", settings.podcastAutoDownload, onTogglePodcastAutoDownload)
                            CardDivider()
                            SettingRow("Import OPML Subscriptions", "Bring shows from AntennaPod or any podcast app", trailing = { Icon(Icons.Rounded.UploadFile, null) }, onClick = onImportOpml)
                            CardDivider()
                            SettingRow("Export OPML Backup", "Save subscribed podcast feeds as OPML 2.0 XML", trailing = { Icon(Icons.Rounded.Download, null) }, onClick = onExportOpml)
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }

                SettingsPage.INTERFACE -> {
                    item(key = "sub_interface") {
                        SettingsCard {
                            SettingRow("Theme Mode", settings.themeMode.label, chevron = true) { showThemeDialog = true }
                            CardDivider()
                            SettingRow("Start Page", settings.startTab.label, chevron = true) { showStartTabDialog = true }
                            CardDivider()
                            SettingSwitchRow("Always Fullscreen", "Hide system status and navigation bars", settings.alwaysFullscreen, onToggleAlwaysFullscreen)
                            CardDivider()
                            SettingSwitchRow("Force Portrait Orientation", "Lock app screen to portrait", settings.forcePortrait, onToggleForcePortrait)
                            CardDivider()
                            SettingSwitchRow("Keep Screen On in Lyrics / Notes", "Prevent sleep while reading synced lyrics or notes", settings.keepScreenOnLyrics, onToggleKeepScreenLyrics)
                            CardDivider()
                            SettingSwitchRow("Mini-Player Prev / Next Buttons", "Show skip controls directly inside mini-player", settings.showMiniPlayerPrevNext, onToggleMiniPrevNext)
                            CardDivider()
                            SettingSwitchRow("Swipe Down Mini-Player to Dismiss", "Drag mini-player down to stop and clear it", settings.swipeDownToDismissMiniPlayer, onToggleSwipeDismissMini)
                            CardDivider()
                            SettingSwitchRow("Disable Swipe to Change Track", "Prevent accidental horizontal skips on mini-player", settings.disableSwipeToChangeTrack, onToggleDisableSwipeTrack)
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }

                SettingsPage.INTEGRATIONS -> {
                    item(key = "sub_integrations") {
                        SettingsCard {
                            SettingSwitchRow("SponsorBlock Auto-Skip", "Skip non-music intros, outros, and sponsor segments", settings.sponsorBlockEnabled, onToggleSponsorBlock)
                            CardDivider()
                            SettingSwitchRow("No Automatic Mix", "Play single track without auto-filling radio mix", settings.noAutomaticMix, onToggleNoAutoMix)
                            CardDivider()
                            SettingRow("Playlist Track Tap Action", settings.playlistTapAction.label, chevron = true) { showTapActionDialog = true }
                            CardDivider()
                            SettingSwitchRow(
                                "Remember Repeat & Shuffle",
                                "Restore repeat and shuffle state across tracks",
                                settings.rememberRepeatMode && settings.rememberShuffleState,
                            ) { onToggleRememberRepeat(it); onToggleRememberShuffle(it) }
                            CardDivider()
                            SettingRow(
                                "ListenBrainz Scrobbling",
                                if (settings.listenBrainzToken.isBlank()) "Not linked — tap to add user token" else "Linked (auto-scrobbles after 30s)",
                                chevron = true,
                            ) { showLbDialog = true }
                            CardDivider()
                            SettingRow("Playback Diagnostic Log", "Inspect stream resolution and network logs", trailing = { Icon(Icons.Rounded.BugReport, null) }) { showDiagDialog = true }
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }
            }
        }
    }

    if (showWifiQualityDialog) {
        RadioPickerDialog("Wi-Fi Audio Quality", AudioQuality.entries, settings.wifiQuality, { it.label }, { onSelectWifiQuality(it); showWifiQualityDialog = false }) { showWifiQualityDialog = false }
    }
    if (showCellQualityDialog) {
        RadioPickerDialog("Cellular Audio Quality", AudioQuality.entries, settings.cellularQuality, { it.label }, { onSelectCellularQuality(it); showCellQualityDialog = false }) { showCellQualityDialog = false }
    }
    if (showCacheLimitDialog) {
        val options = listOf(
            AudioSettings.CACHE_UNLIMITED to "Unlimited (No eviction)",
            1L shl 30 to "1 GB",
            2L shl 30 to "2 GB",
            4L shl 30 to "4 GB",
            8L shl 30 to "8 GB",
            16L shl 30 to "16 GB",
        )
        RadioPickerDialog("Stream Cache Limit", options, options.firstOrNull { it.first == settings.cacheLimitBytes } ?: options.first(), { it.second }, { onSelectCacheLimit(it.first); showCacheLimitDialog = false }) { showCacheLimitDialog = false }
    }
    if (showThemeDialog) {
        RadioPickerDialog("Appearance", AppThemeMode.entries, settings.themeMode, { it.label }, { onSelectTheme(it); showThemeDialog = false }) { showThemeDialog = false }
    }
    if (showCrossfadeDialog) {
        RadioPickerDialog("Track Crossfade", listOf(0, 2, 4, 6, 8, 12), settings.crossfadeSeconds, { if (it == 0) "Off" else "$it seconds" }, { onSelectCrossfade(it); showCrossfadeDialog = false }) { showCrossfadeDialog = false }
    }
    if (showStartTabDialog) {
        RadioPickerDialog("Start Page", StartTabOption.entries, settings.startTab, { it.label }, { onSelectStartTab(it); showStartTabDialog = false }) { showStartTabDialog = false }
    }
    if (showTapActionDialog) {
        RadioPickerDialog("Playlist Track Tap Action", PlaylistTapAction.entries, settings.playlistTapAction, { it.label }, { onSelectPlaylistTapAction(it); showTapActionDialog = false }) { showTapActionDialog = false }
    }
    if (showLbDialog) {
        var token by remember { mutableStateOf(settings.listenBrainzToken) }
        AlertDialog(
            onDismissRequest = { showLbDialog = false },
            title = { Text("ListenBrainz User Token") },
            text = {
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    placeholder = { Text("Paste token from listenbrainz.org/settings") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = { onSaveListenBrainzToken(token); showLbDialog = false }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showLbDialog = false }) { Text("Cancel") } },
        )
    }
    if (showDiagDialog) {
        AlertDialog(
            onDismissRequest = { showDiagDialog = false },
            title = { Text("Diagnostic Log") },
            text = { Text(onGetDiagnosticDump(), style = MonoTabularStyle) },
            confirmButton = { TextButton(onClick = { showDiagDialog = false }) { Text("Close") } },
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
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
private fun CategoryRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = CrimsonPrimary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(10.dp))
        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SettingRow(
    title: String,
    subtitle: String,
    chevron: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (chevron || trailing != null) {
            Spacer(Modifier.width(12.dp))
            if (chevron) Icon(Icons.Rounded.ChevronRight, null)
            trailing?.invoke()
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
            .heightIn(min = 56.dp)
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
private fun <T> RadioPickerDialog(
    title: String,
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(option) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selected == option, onClick = null)
                        Spacer(Modifier.width(8.dp))
                        Text(labelOf(option))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
