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
    onToggleReturnDislike: (Boolean) -> Unit,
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

    BackHandler(enabled = activePage != SettingsPage.ROOT) {
        activePage = SettingsPage.ROOT
    }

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
                onClick = {
                    if (activePage == SettingsPage.ROOT) onBack() else activePage = SettingsPage.ROOT
                },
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
                                title = "Equalizer, Speed & Pitch",
                                subtitle = if (settings.eqEnabled) "$presetName preset active" else "24 built-in presets",
                                trailing = { Icon(Icons.Rounded.ChevronRight, null) },
                                onClick = onOpenEqualizer,
                            )
                            CardDivider()
                            SettingRow(
                                title = "Theme Mode",
                                subtitle = settings.themeMode.label,
                                trailing = { Icon(Icons.Rounded.ChevronRight, null) },
                                onClick = { showThemeDialog = true },
                            )
                            CardDivider()
                            SettingSwitchRow(
                                title = "Always Fullscreen",
                                subtitle = "Hide system bars for more screen space",
                                checked = settings.alwaysFullscreen,
                                onCheckedChange = onToggleAlwaysFullscreen,
                            )
                        }
                        Spacer(Modifier.height(20.dp))
                    }

                    item(key = "categories_sec") {
                        SectionLabel("Categories")
                        SettingsCard {
                            CategoryRow(
                                icon = Icons.Rounded.GraphicEq,
                                title = "Audio & Playback",
                                subtitle = "Loudness, skip silence, crossfade, focus, timer",
                                onClick = { activePage = SettingsPage.AUDIO },
                            )
                            CardDivider()
                            CategoryRow(
                                icon = Icons.Rounded.HighQuality,
                                title = "Quality & Offline",
                                subtitle = "${settings.wifiQuality.shortLabel} Wi-Fi · ${formatBytes(streamCacheBytes + downloadCacheBytes)} stored",
                                onClick = { activePage = SettingsPage.OFFLINE },
                            )
                            CardDivider()
                            CategoryRow(
                                icon = Icons.Rounded.LibraryMusic,
                                title = "Library & Backup",
                                subtitle = "Local folders, podcast sync, OPML import & export",
                                onClick = { activePage = SettingsPage.LIBRARY },
                            )
                            CardDivider()
                            CategoryRow(
                                icon = Icons.Rounded.Palette,
                                title = "Interface & Controls",
                                subtitle = "Start page, mini-player gestures, orientation",
                                onClick = { activePage = SettingsPage.INTERFACE },
                            )
                            CardDivider()
                            CategoryRow(
                                icon = Icons.Rounded.Tune,
                                title = "Integrations & Logs",
                                subtitle = "SponsorBlock, likes, autoplay, ListenBrainz, logs",
                                onClick = { activePage = SettingsPage.INTEGRATIONS },
                            )
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }

                SettingsPage.AUDIO -> {
                    item(key = "sub_audio") {
                        SettingsCard {
                            val presetName = AudioEffectsController.PRESETS.getOrNull(settings.eqPresetIndex)?.name ?: "Custom"
                            SettingRow(
                                title = "Equalizer, Speed & Pitch",
                                subtitle = if (settings.eqEnabled) "$presetName · ${AudioEffectsController.PRESETS.size} built-in profiles" else "Off · ${AudioEffectsController.PRESETS.size} profiles available",
                                trailing = { Icon(Icons.Rounded.ChevronRight, null) },
                                onClick = onOpenEqualizer,
                            )
                            CardDivider()
                            SettingSwitchRow(
                                title = "Smart Loudness Gain",
                                subtitle = "Normalize & boost quiet tracks (${settings.loudnessGainMb / 100} dB)",
                                checked = settings.loudnessNormalization,
                                onCheckedChange = onToggleLoudness,
                            )
                            CardDivider()
                            SettingSwitchRow(
                                title = "Disable DRC Compression",
                                subtitle = "Keep full original dynamic range",
                                checked = settings.disableDrcAudio,
                                onCheckedChange = onToggleDisableDrc,
                            )
                            CardDivider()
                            SettingSwitchRow(
                                title = "Skip Silence",
                                subtitle = "Automatically skip pauses in podcasts & books",
                                checked = settings.skipSilence,
                                onCheckedChange = onToggleSkipSilence,
                            )
                            CardDivider()
                            SettingRow(
                                title = "Crossfade",
                                subtitle = if (settings.crossfadeSeconds == 0) "Off" else "${settings.crossfadeSeconds}s smooth fade between tracks",
                                trailing = { Text(if (settings.crossfadeSeconds == 0) "Off" else "${settings.crossfadeSeconds}s", style = MonoTabularStyle, color = CrimsonPrimary) },
                                onClick = { showCrossfadeDialog = true },
                            )
                            CardDivider()
                            SettingSwitchRow(
                                title = "Disable Audio Ducking",
                                subtitle = "Keep volume steady during notifications",
                                checked = settings.disableAudioDucking,
                                onCheckedChange = onToggleDisableDucking,
                            )
                            CardDivider()
                            SettingSwitchRow(
                                title = "Pause When Muted",
                                subtitle = "Pause on zero media volume and resume when raised",
                                checked = settings.pauseWhenMuted,
                                onCheckedChange = onTogglePauseWhenMuted,
                            )
                            CardDivider()
                            SettingRow(
                                title = "Sleep Timer",
                                subtitle = "Countdown with 15s fade-out or end of track",
                                trailing = { Icon(Icons.Rounded.ChevronRight, null) },
                                onClick = onOpenSleepTimer,
                            )
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }

                SettingsPage.OFFLINE -> {
                    item(key = "sub_offline") {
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
                            SettingSwitchRow(
                                title = "Smart Downloads",
                                subtitle = "Auto-download frequently replayed tracks",
                                checked = settings.smartDownloadsEnabled,
                                onCheckedChange = onToggleSmartDownloads,
                            )
                            CardDivider()
                            SettingRow(
                                title = "Stream Cache Limit",
                                subtitle = "${formatBytes(streamCacheBytes)} cached + ${formatBytes(downloadCacheBytes)} downloaded",
                                trailing = { Text(formatCacheLimit(settings.cacheLimitBytes), style = MonoTabularStyle, color = CrimsonPrimary) },
                                onClick = { showCacheLimitDialog = true },
                            )
                            CardDivider()
                            SettingRow(
                                title = "Clear Streaming Cache",
                                subtitle = "Free temporary cache without removing explicit downloads",
                                onClick = onClearStreamCache,
                            )
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }

                SettingsPage.LIBRARY -> {
                    item(key = "sub_library") {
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
                        Spacer(Modifier.height(24.dp))
                    }
                }

                SettingsPage.INTERFACE -> {
                    item(key = "sub_interface") {
                        SettingsCard {
                            SettingRow(
                                title = "Theme Mode",
                                subtitle = settings.themeMode.label,
                                trailing = { Icon(Icons.Rounded.ChevronRight, null) },
                                onClick = { showThemeDialog = true },
                            )
                            CardDivider()
                            SettingRow(
                                title = "Start Page",
                                subtitle = settings.startTab.label,
                                trailing = { Icon(Icons.Rounded.ChevronRight, null) },
                                onClick = { showStartTabDialog = true },
                            )
                            CardDivider()
                            SettingSwitchRow(
                                title = "Always Fullscreen",
                                subtitle = "Hide system status and navigation bars",
                                checked = settings.alwaysFullscreen,
                                onCheckedChange = onToggleAlwaysFullscreen,
                            )
                            CardDivider()
                            SettingSwitchRow(
                                title = "Force Portrait Orientation",
                                subtitle = "Lock app screen to portrait",
                                checked = settings.forcePortrait,
                                onCheckedChange = onToggleForcePortrait,
                            )
                            CardDivider()
                            SettingSwitchRow(
                                title = "Keep Screen On in Lyrics / Notes",
                                subtitle = "Prevent sleep while reading synced lyrics or notes",
                                checked = settings.keepScreenOnLyrics,
                                onCheckedChange = onToggleKeepScreenLyrics,
                            )
                            CardDivider()
                            SettingSwitchRow(
                                title = "Mini-Player Prev / Next Buttons",
                                subtitle = "Show skip controls directly inside mini-player",
                                checked = settings.showMiniPlayerPrevNext,
                                onCheckedChange = onToggleMiniPrevNext,
                            )
                            CardDivider()
                            SettingSwitchRow(
                                title = "Swipe Down Mini-Player to Dismiss",
                                subtitle = "Drag mini-player down to stop and clear it",
                                checked = settings.swipeDownToDismissMiniPlayer,
                                onCheckedChange = onToggleSwipeDismissMini,
                            )
                            CardDivider()
                            SettingSwitchRow(
                                title = "Disable Swipe to Change Track",
                                subtitle = "Prevent accidental horizontal skips on mini-player",
                                checked = settings.disableSwipeToChangeTrack,
                                onCheckedChange = onToggleDisableSwipeTrack,
                            )
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }

                SettingsPage.INTEGRATIONS -> {
                    item(key = "sub_integrations") {
                        SettingsCard {
                            SettingSwitchRow(
                                title = "SponsorBlock Auto-Skip",
                                subtitle = "Skip non-music intros, outros, and sponsor segments",
                                checked = settings.sponsorBlockEnabled,
                                onCheckedChange = onToggleSponsorBlock,
                            )
                            CardDivider()
                            SettingSwitchRow(
                                title = "Return YouTube Dislike",
                                subtitle = "Fetch community like/dislike stats for tracks",
                                checked = settings.returnDislikeEnabled,
                                onCheckedChange = onToggleReturnDislike,
                            )
                            CardDivider()
                            SettingSwitchRow(
                                title = "No Automatic Mix",
                                subtitle = "Play single track without auto-filling radio mix",
                                checked = settings.noAutomaticMix,
                                onCheckedChange = onToggleNoAutoMix,
                            )
                            CardDivider()
                            SettingRow(
                                title = "Playlist Track Tap Action",
                                subtitle = settings.playlistTapAction.label,
                                trailing = { Icon(Icons.Rounded.ChevronRight, null) },
                                onClick = { showTapActionDialog = true },
                            )
                            CardDivider()
                            SettingSwitchRow(
                                title = "Remember Repeat & Shuffle",
                                subtitle = "Restore repeat and shuffle state across tracks",
                                checked = settings.rememberRepeatMode && settings.rememberShuffleState,
                                onCheckedChange = { onToggleRememberRepeat(it); onToggleRememberShuffle(it) },
                            )
                            CardDivider()
                            SettingRow(
                                title = "ListenBrainz Scrobbling",
                                subtitle = if (settings.listenBrainzToken.isBlank()) "Not linked — tap to add user token" else "Linked (auto-scrobbles after 30s)",
                                trailing = { Icon(Icons.Rounded.ChevronRight, null) },
                                onClick = { showLbDialog = true },
                            )
                            CardDivider()
                            SettingRow(
                                title = "Playback Diagnostic Log",
                                subtitle = "Inspect stream resolution and network logs",
                                trailing = { Icon(Icons.Rounded.BugReport, null) },
                                onClick = { showDiagDialog = true },
                            )
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }
            }
        }
    }

    if (showWifiQualityDialog) {
        QualityPickerDialog("Wi-Fi Audio Quality", settings.wifiQuality, { onSelectWifiQuality(it); showWifiQualityDialog = false }) { showWifiQualityDialog = false }
    }
    if (showCellQualityDialog) {
        QualityPickerDialog("Cellular Audio Quality", settings.cellularQuality, { onSelectCellularQuality(it); showCellQualityDialog = false }) { showCellQualityDialog = false }
    }
    if (showCacheLimitDialog) {
        val options = listOf(
            AudioSettings.CACHE_UNLIMITED to "Unlimited (No eviction)",
            1L * 1024L * 1024L * 1024L to "1 GB",
            2L * 1024L * 1024L * 1024L to "2 GB",
            4L * 1024L * 1024L * 1024L to "4 GB",
            8L * 1024L * 1024L * 1024L to "8 GB",
            16L * 1024L * 1024L * 1024L to "16 GB",
        )
        AlertDialog(
            onDismissRequest = { showCacheLimitDialog = false },
            title = { Text("Stream Cache Limit") },
            text = {
                Column {
                    options.forEach { (bytes, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectCacheLimit(bytes); showCacheLimitDialog = false }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = settings.cacheLimitBytes == bytes, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Text(label)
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
    if (showCrossfadeDialog) {
        AlertDialog(
            onDismissRequest = { showCrossfadeDialog = false },
            title = { Text("Track Crossfade") },
            text = {
                Column {
                    listOf(0, 2, 4, 6, 8, 12).forEach { sec ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectCrossfade(sec); showCrossfadeDialog = false }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = settings.crossfadeSeconds == sec, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (sec == 0) "Off" else "$sec seconds")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCrossfadeDialog = false }) { Text("Close") } },
        )
    }
    if (showStartTabDialog) {
        AlertDialog(
            onDismissRequest = { showStartTabDialog = false },
            title = { Text("Start Page") },
            text = {
                Column {
                    StartTabOption.entries.forEach { opt ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectStartTab(opt); showStartTabDialog = false }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = settings.startTab == opt, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Text(opt.label)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showStartTabDialog = false }) { Text("Close") } },
        )
    }
    if (showTapActionDialog) {
        AlertDialog(
            onDismissRequest = { showTapActionDialog = false },
            title = { Text("Playlist Track Tap Action") },
            text = {
                Column {
                    PlaylistTapAction.entries.forEach { act ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectPlaylistTapAction(act); showTapActionDialog = false }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = settings.playlistTapAction == act, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Text(act.label)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showTapActionDialog = false }) { Text("Close") } },
        )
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
            text = {
                Text(onGetDiagnosticDump(), style = MonoTabularStyle)
            },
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
