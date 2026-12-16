package com.onecast.app.ui.navigation

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.CollectionItem
import com.onecast.app.ui.OneCastViewModel
import com.onecast.app.ui.components.AddUrlDialog
import com.onecast.app.ui.components.AudioEffectsSheet
import com.onecast.app.ui.components.AudioItemActionSheet
import com.onecast.app.ui.components.BookmarkDialog
import com.onecast.app.ui.components.CreatePlaylistDialog
import com.onecast.app.ui.components.MiniPlayerBar
import com.onecast.app.ui.components.SleepTimerSheet
import com.onecast.app.ui.screens.detail.CollectionDetailScreen
import com.onecast.app.ui.screens.discover.DiscoverScreen
import com.onecast.app.ui.screens.home.HomeScreen
import com.onecast.app.ui.screens.library.LibraryScreen
import com.onecast.app.ui.screens.player.LyricsNotesChaptersSheet
import com.onecast.app.ui.screens.player.NowPlayingSheet
import com.onecast.app.ui.screens.queue.QueueDownloadsScreen
import com.onecast.app.ui.screens.settings.SettingsScreen
import com.onecast.app.ui.theme.CrimsonPrimary
import com.onecast.app.ui.theme.OneCastTheme
import kotlinx.coroutines.launch

enum class AppTab(val label: String) {
    HOME("Home"),
    DISCOVER("Discover"),
    LIBRARY("Library"),
    QUEUE("Queue"),
}

@Composable
fun OneCastApp(viewModel: OneCastViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val playback by viewModel.playbackState.collectAsStateWithLifecycle()
    val sleepTimer by viewModel.sleepTimerState.collectAsStateWithLifecycle()
    val homeState by viewModel.homeState.collectAsStateWithLifecycle()
    val discoverFeeds by viewModel.discoverFeeds.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val likedItems by viewModel.likedItems.collectAsStateWithLifecycle()
    val savedStations by viewModel.savedStations.collectAsStateWithLifecycle()
    val subscribedCollections by viewModel.subscribedCollections.collectAsStateWithLifecycle()
    val recordings by viewModel.recordings.collectAsStateWithLifecycle()
    val localAudio by viewModel.localAudio.collectAsStateWithLifecycle()
    val downloadRecords by viewModel.downloadRecords.collectAsStateWithLifecycle()
    val downloadedItems by viewModel.downloadedItems.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val activeCollection by viewModel.activeCollection.collectAsStateWithLifecycle()
    val isCollectionLoading by viewModel.isCollectionLoading.collectAsStateWithLifecycle()
    val lyrics by viewModel.lyrics.collectAsStateWithLifecycle()
    val chapters by viewModel.chapters.collectAsStateWithLifecycle()
    val transcript by viewModel.transcript.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val streamCacheBytes by viewModel.streamCacheUsedBytes.collectAsStateWithLifecycle()
    val downloadCacheBytes by viewModel.downloadCacheUsedBytes.collectAsStateWithLifecycle()
    val snackbarMsg by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(AppTab.HOME) }
    var showCollectionDetail by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showNowPlaying by rememberSaveable { mutableStateOf(false) }
    var showLyricsNotes by rememberSaveable { mutableStateOf(false) }

    var showAddUrlDialog by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var showEffectsSheet by remember { mutableStateOf(false) }
    var showSleepSheet by remember { mutableStateOf(false) }
    var showBookmarkDialog by remember { mutableStateOf(false) }
    var menuItem by remember { mutableStateOf<AudioItem?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMsg) {
        val msg = snackbarMsg ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeSnackbar()
    }

    // SAF Launchers for Local Folder, OPML Import, OPML Export
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            viewModel.addLocalFolderUri(uri.toString())
        }
    }

    val opmlImporter = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { xml -> viewModel.importOpml(xml) }
        }
    }

    val opmlExporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/x-opml")) { uri ->
        if (uri != null) {
            scope.launch {
                val xml = viewModel.exportOpml()
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(xml) }
                }
            }
        }
    }

    val openCol: (CollectionItem) -> Unit = { col ->
        viewModel.openCollection(col)
        showCollectionDetail = true
        showSettings = false
    }

    val shareItem: (AudioItem) -> Unit = { item ->
        val shareText = if (item.streamUrl.startsWith("onecast://yt/")) {
            "https://music.youtube.com/watch?v=${item.streamUrl.removePrefix("onecast://yt/")}"
        } else {
            item.streamUrl
        }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, item.title)
            putExtra(Intent.EXTRA_TEXT, "${item.title} — $shareText")
        }
        context.startActivity(Intent.createChooser(sendIntent, "Share audio"))
    }

    OneCastTheme(themeMode = settings.themeMode) {
        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!showSettings) {
                        Column {
                            val activeItem = playback.currentItem
                            if (activeItem != null) {
                                MiniPlayerBar(
                                    item = activeItem,
                                    isPlaying = playback.isPlaying,
                                    positionMs = playback.positionMs,
                                    durationMs = playback.durationMs,
                                    icyTitle = playback.icyTitle,
                                    onTogglePlay = { viewModel.player.togglePlayPause() },
                                    onSkipNext = { viewModel.player.skipNext() },
                                    onSkipPrevious = { viewModel.player.skipPrevious() },
                                    onOpenNowPlaying = {
                                        viewModel.loadCompanionMetadata(activeItem)
                                        showNowPlaying = true
                                    },
                                )
                            }
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                tonalElevation = 0.dp,
                            ) {
                                AppTab.entries.forEach { tab ->
                                    val selected = !showCollectionDetail && currentTab == tab
                                    val icon = when (tab) {
                                        AppTab.HOME -> Icons.Rounded.Home
                                        AppTab.DISCOVER -> Icons.Rounded.Explore
                                        AppTab.LIBRARY -> Icons.Rounded.LibraryMusic
                                        AppTab.QUEUE -> Icons.Rounded.QueueMusic
                                    }
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            showCollectionDetail = false
                                            currentTab = tab
                                            if (tab == AppTab.QUEUE) viewModel.refreshCacheSizes()
                                        },
                                        icon = { Icon(icon, tab.label) },
                                        label = { Text(tab.label) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = CrimsonPrimary,
                                            selectedTextColor = CrimsonPrimary,
                                            indicatorColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    when {
                        showSettings -> {
                            SettingsScreen(
                                settings = settings,
                                streamCacheBytes = streamCacheBytes,
                                downloadCacheBytes = downloadCacheBytes,
                                onBack = { showSettings = false },
                                onOpenEqualizer = { showEffectsSheet = true },
                                onOpenSleepTimer = { showSleepSheet = true },
                                onToggleLoudness = viewModel::setLoudnessNorm,
                                onToggleSkipSilence = viewModel::setSkipSilence,
                                onToggleWifiOnlyDownloads = viewModel::setDownloadWifiOnly,
                                onTogglePodcastAutoDownload = viewModel::setPodcastAutoDownload,
                                onSelectWifiQuality = viewModel::setWifiQuality,
                                onSelectCellularQuality = viewModel::setCellularQuality,
                                onSelectCacheLimit = viewModel::setCacheLimitBytes,
                                onClearStreamCache = viewModel::clearStreamingCache,
                                onPickLocalFolder = { folderPicker.launch(null) },
                                onImportOpml = { opmlImporter.launch(arrayOf("*/*")) },
                                onExportOpml = { opmlExporter.launch("onecast_subscriptions.opml") },
                                onSelectTheme = viewModel::setThemeMode,
                            )
                        }

                        showCollectionDetail -> {
                            CollectionDetailScreen(
                                detail = activeCollection,
                                isLoading = isCollectionLoading,
                                activeItemId = playback.currentItem?.id,
                                isPlaying = playback.isPlaying,
                                onBack = { showCollectionDetail = false },
                                onPlayAll = { items -> viewModel.playItem(items.first(), items) },
                                onPlayItem = { item, queue -> viewModel.playItem(item, queue) },
                                onDownloadAll = viewModel::downloadCollectionAll,
                                onDownloadItem = viewModel::downloadItem,
                                onToggleSubscribe = viewModel::toggleSubscribe,
                            )
                        }

                        else -> when (currentTab) {
                            AppTab.HOME -> HomeScreen(
                                state = homeState,
                                activeItemId = playback.currentItem?.id,
                                isPlaying = playback.isPlaying,
                                onSearchClick = { currentTab = AppTab.DISCOVER },
                                onSettingsClick = { viewModel.refreshCacheSizes(); showSettings = true },
                                onPlayItem = viewModel::playItem,
                                onOpenCollection = openCol,
                                onOpenMenu = { menuItem = it },
                                onDownloadItem = viewModel::downloadItem,
                                onNavigateDiscover = { currentTab = AppTab.DISCOVER },
                            )

                            AppTab.DISCOVER -> DiscoverScreen(
                                query = searchQuery,
                                searchResults = searchResults,
                                feeds = discoverFeeds,
                                activeItemId = playback.currentItem?.id,
                                isPlaying = playback.isPlaying,
                                onQueryChange = viewModel::onSearchQueryChanged,
                                onSettingsClick = { viewModel.refreshCacheSizes(); showSettings = true },
                                onOpenAddUrl = { showAddUrlDialog = true },
                                onPlayItem = viewModel::playItem,
                                onOpenCollection = openCol,
                                onToggleSubscribe = viewModel::toggleSubscribe,
                                onToggleLike = viewModel::toggleLike,
                                onOpenMenu = { menuItem = it },
                                onDownloadItem = viewModel::downloadItem,
                            )

                            AppTab.LIBRARY -> LibraryScreen(
                                likedItems = likedItems,
                                savedStations = savedStations,
                                subscribedCollections = subscribedCollections,
                                recordings = recordings,
                                localAudio = localAudio,
                                activeItemId = playback.currentItem?.id,
                                isPlaying = playback.isPlaying,
                                onSearchClick = { currentTab = AppTab.DISCOVER },
                                onSettingsClick = { viewModel.refreshCacheSizes(); showSettings = true },
                                onOpenAddUrl = { showAddUrlDialog = true },
                                onOpenLocalFolderPicker = { folderPicker.launch(null) },
                                onOpenCreatePlaylist = { showCreatePlaylistDialog = true },
                                onPlayItem = viewModel::playItem,
                                onOpenCollection = openCol,
                                onOpenMenu = { menuItem = it },
                                onDownloadItem = viewModel::downloadItem,
                            )

                            AppTab.QUEUE -> QueueDownloadsScreen(
                                queue = playback.queue,
                                currentIndex = playback.currentIndex,
                                isPlaying = playback.isPlaying,
                                autoplayEnabled = settings.autoplayEnabled,
                                downloads = downloadRecords,
                                downloadedItems = downloadedItems,
                                history = history,
                                stats = stats,
                                settings = settings,
                                streamCacheBytes = streamCacheBytes,
                                downloadCacheBytes = downloadCacheBytes,
                                onSearchClick = { currentTab = AppTab.DISCOVER },
                                onSettingsClick = { viewModel.refreshCacheSizes(); showSettings = true },
                                onToggleAutoplay = viewModel::setAutoplay,
                                onPlayQueueItem = { item -> viewModel.playItem(item, playback.queue) },
                                onMoveQueueItem = viewModel.player::moveQueueItem,
                                onRemoveQueueItem = viewModel.player::removeFromQueue,
                                onPauseDownload = viewModel.downloads::pauseDownload,
                                onResumeDownload = viewModel.downloads::resumeDownload,
                                onRemoveDownload = viewModel.downloads::removeDownload,
                                onClearStreamCache = viewModel::clearStreamingCache,
                            )
                        }
                    }
                }
            }

            // Full-screen Now Playing modal
            AnimatedVisibility(
                visible = showNowPlaying && playback.currentItem != null,
                enter = slideInVertically(tween(240)) { it } + fadeIn(tween(180)),
                exit = slideOutVertically(tween(180)) { it } + fadeOut(tween(140)),
            ) {
                NowPlayingSheet(
                    state = playback,
                    onDismiss = { showNowPlaying = false },
                    onTogglePlay = { viewModel.player.togglePlayPause() },
                    onSkipNext = { viewModel.player.skipNext() },
                    onSkipPrevious = { viewModel.player.skipPrevious() },
                    onSeekTo = { viewModel.player.seekTo(it) },
                    onSkipBy = { viewModel.player.skipBy(it) },
                    onToggleShuffle = { viewModel.player.toggleShuffle() },
                    onCycleRepeat = { viewModel.player.cycleRepeatMode() },
                    onToggleLike = viewModel::toggleLike,
                    onToggleRecordRadio = { viewModel.player.toggleRadioRecording() },
                    onOpenQueue = {
                        showNowPlaying = false
                        currentTab = AppTab.QUEUE
                    },
                    onOpenLyricsNotes = { showLyricsNotes = true },
                    onOpenSleepTimer = { showSleepSheet = true },
                    onOpenEffects = { showEffectsSheet = true },
                    onOpenBookmark = { showBookmarkDialog = true },
                    onOpenMenu = { menuItem = it },
                )
            }

            // Full-screen Lyrics / Notes / Chapters / Bookmarks modal
            AnimatedVisibility(
                visible = showLyricsNotes && playback.currentItem != null,
                enter = slideInVertically(tween(220)) { it / 2 } + fadeIn(tween(180)),
                exit = slideOutVertically(tween(160)) { it / 2 } + fadeOut(tween(140)),
            ) {
                LyricsNotesChaptersSheet(
                    playback = playback,
                    lyrics = lyrics,
                    chapters = chapters,
                    transcript = transcript,
                    bookmarks = bookmarks,
                    onSeekTo = { viewModel.player.seekTo(it) },
                    onTogglePlay = { viewModel.player.togglePlayPause() },
                    onDeleteBookmark = viewModel::deleteBookmark,
                    onDismiss = { showLyricsNotes = false },
                )
            }
        }

        // Dialogs & Bottom Sheets
        if (showAddUrlDialog) {
            AddUrlDialog(
                onDismiss = { showAddUrlDialog = false },
                onSubmit = { url ->
                    viewModel.addSmartUrl(url)
                    showAddUrlDialog = false
                },
            )
        }

        if (showCreatePlaylistDialog) {
            CreatePlaylistDialog(
                onDismiss = { showCreatePlaylistDialog = false },
                onCreate = { title ->
                    viewModel.createPlaylist(title)
                    showCreatePlaylistDialog = false
                },
            )
        }

        if (showBookmarkDialog && playback.currentItem != null) {
            BookmarkDialog(
                positionMs = playback.positionMs,
                onDismiss = { showBookmarkDialog = false },
                onSave = { note ->
                    viewModel.addBookmark(playback.currentItem!!, playback.positionMs, note)
                    showBookmarkDialog = false
                },
            )
        }

        if (showSleepSheet) {
            SleepTimerSheet(
                state = sleepTimer,
                shakeEnabled = settings.shakeToExtendSleep,
                onSelectMinutes = viewModel::startSleepTimer,
                onSelectEndOfTrack = viewModel::startSleepEndOfTrack,
                onToggleShake = viewModel::setShakeToExtendSleep,
                onCancelTimer = viewModel::cancelSleepTimer,
                onDismiss = { showSleepSheet = false },
            )
        }

        if (showEffectsSheet) {
            AudioEffectsSheet(
                settings = settings,
                currentSpeed = playback.speed,
                onSpeedChange = { viewModel.player.setSpeed(it) },
                onToggleEq = viewModel::setEqEnabled,
                onSelectPreset = viewModel::setEqPreset,
                onBandChange = viewModel::setEqBand,
                onBassBoostChange = viewModel::setBassBoost,
                onToggleLoudness = viewModel::setLoudnessNorm,
                onOpenSystemEq = viewModel::openSystemEqualizer,
                onDismiss = { showEffectsSheet = false },
            )
        }

        val activeMenu = menuItem
        if (activeMenu != null) {
            AudioItemActionSheet(
                item = activeMenu,
                playlists = subscribedCollections,
                onPlayNext = { viewModel.player.addToQueueNext(activeMenu) },
                onAddToQueue = { viewModel.player.addToQueueEnd(activeMenu) },
                onToggleLike = { viewModel.toggleLike(activeMenu) },
                onDownload = { viewModel.downloadItem(activeMenu) },
                onAddToPlaylist = { pid -> viewModel.addToPlaylist(pid, activeMenu) },
                onShare = { shareItem(activeMenu) },
                onDismiss = { menuItem = null },
            )
        }
    }
}
