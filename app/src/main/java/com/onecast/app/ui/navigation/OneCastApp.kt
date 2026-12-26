package com.onecast.app.ui.navigation

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailDefaults
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.onecast.app.applySystemBarsFullscreen
import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.CollectionItem
import com.onecast.app.core.model.StartTabOption
import com.onecast.app.ui.OneCastViewModel
import com.onecast.app.ui.components.AddUrlDialog
import com.onecast.app.ui.components.AudioEffectsSheet
import com.onecast.app.ui.components.AudioItemActionSheet
import com.onecast.app.ui.components.BookmarkDialog
import com.onecast.app.ui.components.CreatePlaylistDialog
import com.onecast.app.ui.components.MiniPlayerBar
import com.onecast.app.ui.components.QueueBottomSheet
import com.onecast.app.ui.components.SleepTimerSheet
import com.onecast.app.ui.screens.detail.ArtistDetailScreen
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
    DISCOVER("Directory"),
    LIBRARY("Library"),
    OFFLINE("Offline"),
}

private fun StartTabOption.toAppTab(): AppTab = when (this) {
    StartTabOption.HOME -> AppTab.HOME
    StartTabOption.DISCOVER -> AppTab.DISCOVER
    StartTabOption.LIBRARY -> AppTab.LIBRARY
    StartTabOption.OFFLINE -> AppTab.OFFLINE
}

@Composable
fun OneCastApp(viewModel: OneCastViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val playback by viewModel.playbackState.collectAsStateWithLifecycle()
    val sleepTimer by viewModel.sleepTimerState.collectAsStateWithLifecycle()
    val homeState by viewModel.homeState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val directoryState by viewModel.directoryState.collectAsStateWithLifecycle()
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
    val activeArtist by viewModel.activeArtist.collectAsStateWithLifecycle()
    val isArtistLoading by viewModel.isArtistLoading.collectAsStateWithLifecycle()
    val lyrics by viewModel.lyrics.collectAsStateWithLifecycle()
    val isLyricsLoading by viewModel.isLyricsLoading.collectAsStateWithLifecycle()
    val chapters by viewModel.chapters.collectAsStateWithLifecycle()
    val transcript by viewModel.transcript.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val streamCacheBytes by viewModel.streamCacheUsedBytes.collectAsStateWithLifecycle()
    val downloadCacheBytes by viewModel.downloadCacheUsedBytes.collectAsStateWithLifecycle()
    val snackbarMsg by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    val startTab = settings.startTab.toAppTab()
    var currentTab by rememberSaveable { mutableStateOf(startTab) }
    var appliedInitialTab by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(startTab) {
        if (!appliedInitialTab) {
            currentTab = startTab
            appliedInitialTab = true
        }
    }

    LaunchedEffect(settings.forcePortrait) {
        (context as? Activity)?.requestedOrientation = if (settings.forcePortrait) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    LaunchedEffect(settings.alwaysFullscreen) {
        val window = (context as? Activity)?.window ?: return@LaunchedEffect
        applySystemBarsFullscreen(window, settings.alwaysFullscreen)
    }

    var showCollectionDetail by rememberSaveable { mutableStateOf(false) }
    var showArtistDetail by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showNowPlaying by rememberSaveable { mutableStateOf(false) }
    var showLyricsNotes by rememberSaveable { mutableStateOf(false) }

    var showQueueSheet by remember { mutableStateOf(false) }
    var showAddUrlDialog by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var showEffectsSheet by remember { mutableStateOf(false) }
    var showSleepSheet by remember { mutableStateOf(false) }
    var showBookmarkDialog by remember { mutableStateOf(false) }
    var menuItem by remember { mutableStateOf<AudioItem?>(null) }

    // Proper BackHandler stack so system Back navigates cleanly inside the app
    BackHandler(enabled = showLyricsNotes) { showLyricsNotes = false }
    BackHandler(enabled = !showLyricsNotes && showNowPlaying) { showNowPlaying = false }
    BackHandler(enabled = !showLyricsNotes && !showNowPlaying && showSettings) { showSettings = false }
    BackHandler(enabled = !showLyricsNotes && !showNowPlaying && !showSettings && showCollectionDetail) { showCollectionDetail = false }
    BackHandler(enabled = !showLyricsNotes && !showNowPlaying && !showSettings && !showCollectionDetail && showArtistDetail) { showArtistDetail = false }
    BackHandler(enabled = !showLyricsNotes && !showNowPlaying && !showSettings && !showCollectionDetail && !showArtistDetail && currentTab != startTab) {
        currentTab = startTab
    }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMsg) {
        val msg = snackbarMsg ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeSnackbar()
    }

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

    val openArtist: (String, String) -> Unit = { name, id ->
        viewModel.openArtist(name, id)
        showNowPlaying = false
        showCollectionDetail = false
        showSettings = false
        showArtistDetail = true
    }

    val shareItem: (AudioItem) -> Unit = { item ->
        val rawUrl = if (item.streamUrl.startsWith("onecast://yt/")) {
            "https://music.youtube.com/watch?v=${item.streamUrl.removePrefix("onecast://yt/")}"
        } else {
            item.streamUrl
        }
        val cleanUrl = viewModel.sanitizeShareUrl(rawUrl)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, item.title)
            putExtra(Intent.EXTRA_TEXT, "${item.title} — $cleanUrl")
        }
        context.startActivity(Intent.createChooser(sendIntent, "Share audio"))
    }

    OneCastTheme(themeMode = settings.themeMode) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Row(modifier = Modifier.fillMaxSize()) {
                if (useRail && !showSettings) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        windowInsets = if (settings.alwaysFullscreen) WindowInsets(0, 0, 0, 0) else NavigationRailDefaults.windowInsets,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = !showCollectionDetail && !showArtistDetail && currentTab == tab
                            val icon = when (tab) {
                                AppTab.HOME -> Icons.Rounded.Home
                                AppTab.DISCOVER -> Icons.Rounded.Explore
                                AppTab.LIBRARY -> Icons.Rounded.LibraryMusic
                                AppTab.OFFLINE -> Icons.Rounded.DownloadForOffline
                            }
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    showCollectionDetail = false
                                    showArtistDetail = false
                                    currentTab = tab
                                    if (tab == AppTab.OFFLINE) viewModel.refreshCacheSizes()
                                },
                                icon = { Icon(icon, tab.label) },
                                label = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = CrimsonPrimary,
                                    selectedTextColor = CrimsonPrimary,
                                    indicatorColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                ),
                            )
                        }
                    }
                }

                Scaffold(
                    modifier = Modifier.weight(1f),
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = if (settings.alwaysFullscreen) WindowInsets(0, 0, 0, 0) else ScaffoldDefaults.contentWindowInsets,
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
                                        showPrevNext = settings.showMiniPlayerPrevNext,
                                        swipeDownToDismiss = settings.swipeDownToDismissMiniPlayer,
                                        disableSwipeToSkip = settings.disableSwipeToChangeTrack,
                                        onTogglePlay = { viewModel.player.togglePlayPause() },
                                        onSkipNext = { viewModel.player.skipNext() },
                                        onSkipPrevious = { viewModel.player.skipPrevious() },
                                        onDismissMiniPlayer = { viewModel.player.dismissMiniPlayer() },
                                        onOpenNowPlaying = {
                                            viewModel.loadCompanionMetadata(activeItem)
                                            showNowPlaying = true
                                        },
                                    )
                                }
                                if (!useRail) {
                                    NavigationBar(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                        windowInsets = if (settings.alwaysFullscreen) WindowInsets(0, 0, 0, 0) else NavigationBarDefaults.windowInsets,
                                        tonalElevation = 0.dp,
                                    ) {
                                        AppTab.entries.forEach { tab ->
                                            val selected = !showCollectionDetail && !showArtistDetail && currentTab == tab
                                            val icon = when (tab) {
                                                AppTab.HOME -> Icons.Rounded.Home
                                                AppTab.DISCOVER -> Icons.Rounded.Explore
                                                AppTab.LIBRARY -> Icons.Rounded.LibraryMusic
                                                AppTab.OFFLINE -> Icons.Rounded.DownloadForOffline
                                            }
                                            NavigationBarItem(
                                                selected = selected,
                                                onClick = {
                                                    showCollectionDetail = false
                                                    showArtistDetail = false
                                                    currentTab = tab
                                                    if (tab == AppTab.OFFLINE) viewModel.refreshCacheSizes()
                                                },
                                                icon = { Icon(icon, tab.label) },
                                                label = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
                                    onToggleDisableDrc = viewModel::setDisableDrc,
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
                                    onSelectCrossfade = viewModel::setCrossfadeSeconds,
                                    onToggleSponsorBlock = viewModel::setSponsorBlock,
                                    onToggleNoAutoMix = viewModel::setNoAutomaticMix,
                                    onToggleRememberRepeat = viewModel::setRememberRepeat,
                                    onToggleRememberShuffle = viewModel::setRememberShuffle,
                                    onTogglePauseWhenMuted = viewModel::setPauseWhenMuted,
                                    onToggleDisableDucking = viewModel::setDisableDucking,
                                    onToggleMiniPrevNext = viewModel::setShowMiniPrevNext,
                                    onToggleSwipeDismissMini = viewModel::setSwipeDismissMini,
                                    onToggleDisableSwipeTrack = viewModel::setDisableSwipeTrack,
                                    onToggleSmartDownloads = viewModel::setSmartDownloads,
                                    onToggleForcePortrait = viewModel::setForcePortrait,
                                    onToggleAlwaysFullscreen = viewModel::setAlwaysFullscreen,
                                    onToggleKeepScreenLyrics = viewModel::setKeepScreenLyrics,
                                    onSelectStartTab = viewModel::setStartTab,
                                    onSelectPlaylistTapAction = viewModel::setPlaylistTapAction,
                                    onSaveListenBrainzToken = viewModel::setListenBrainzToken,
                                    onGetDiagnosticDump = viewModel::getDiagnosticDump,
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
                                    onTrackTap = viewModel::handleCollectionTrackTap,
                                    onOpenMenu = { menuItem = it },
                                    onOpenArtist = { name -> openArtist(name, "") },
                                    onDownloadAll = viewModel::downloadCollectionAll,
                                    onDownloadItem = viewModel::downloadItem,
                                    onToggleSubscribe = viewModel::toggleSubscribe,
                                )
                            }

                            showArtistDetail -> {
                                ArtistDetailScreen(
                                    detail = activeArtist,
                                    isLoading = isArtistLoading,
                                    activeItemId = playback.currentItem?.id,
                                    isPlaying = playback.isPlaying,
                                    onBack = { showArtistDetail = false },
                                    onPlaySong = viewModel::playItem,
                                    onShufflePlay = { songs ->
                                        val shuffled = songs.shuffled()
                                        if (shuffled.isNotEmpty()) viewModel.playItem(shuffled.first(), shuffled)
                                    },
                                    onOpenCollection = openCol,
                                    onOpenArtist = { summary -> openArtist(summary.name, summary.id) },
                                    onOpenMenu = { menuItem = it },
                                    onDownloadItem = viewModel::downloadItem,
                                )
                            }

                            else -> when (currentTab) {
                                AppTab.HOME -> HomeScreen(
                                    state = homeState,
                                    activeItemId = playback.currentItem?.id,
                                    isPlaying = playback.isPlaying,
                                    onSearchClick = { currentTab = AppTab.DISCOVER },
                                    onSettingsClick = { viewModel.refreshCacheSizes(); showSettings = true },
                                    onOpenAddUrl = { showAddUrlDialog = true },
                                    onOpenLocalFolders = { folderPicker.launch(null) },
                                    onPlayItem = viewModel::playItem,
                                    onOpenMenu = { menuItem = it },
                                    onDownloadItem = viewModel::downloadItem,
                                    onNavigateDirectory = { currentTab = AppTab.DISCOVER },
                                )

                                AppTab.DISCOVER -> DiscoverScreen(
                                    query = searchQuery,
                                    searchResults = searchResults,
                                    directoryState = directoryState,
                                    activeItemId = playback.currentItem?.id,
                                    isPlaying = playback.isPlaying,
                                    onQueryChange = viewModel::onSearchQueryChanged,
                                    onBrowseDirectory = viewModel::browseDirectory,
                                    onSettingsClick = { viewModel.refreshCacheSizes(); showSettings = true },
                                    onOpenAddUrl = { showAddUrlDialog = true },
                                    onPlayItem = viewModel::playItem,
                                    onOpenArtist = { artist -> openArtist(artist.name, artist.id) },
                                    onOpenCollection = openCol,
                                    onToggleSubscribe = viewModel::toggleSubscribe,
                                    onOpenMenu = { menuItem = it },
                                    onDownloadItem = viewModel::downloadItem,
                                )

                                AppTab.LIBRARY -> LibraryScreen(
                                    likedItems = likedItems,
                                    savedStations = savedStations,
                                    subscribedCollections = subscribedCollections,
                                    downloadedItems = downloadedItems,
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

                                AppTab.OFFLINE -> QueueDownloadsScreen(
                                    activeItemId = playback.currentItem?.id,
                                    isPlaying = playback.isPlaying,
                                    downloads = downloadRecords,
                                    downloadedItems = downloadedItems,
                                    history = history,
                                    stats = stats,
                                    settings = settings,
                                    streamCacheBytes = streamCacheBytes,
                                    downloadCacheBytes = downloadCacheBytes,
                                    onSearchClick = { currentTab = AppTab.DISCOVER },
                                    onSettingsClick = { viewModel.refreshCacheSizes(); showSettings = true },
                                    onPlayItem = viewModel::playItem,
                                    onPlayById = viewModel::playItemById,
                                    onPlayHistoryItem = viewModel::playHistoryEntry,
                                    onOpenMenu = { menuItem = it },
                                    onLongPressById = { itemId ->
                                        scope.launch {
                                            viewModel.getItemById(itemId)?.let { menuItem = it }
                                        }
                                    },
                                    onPauseDownload = viewModel.downloads::pauseDownload,
                                    onResumeDownload = viewModel.downloads::resumeDownload,
                                    onRemoveDownload = viewModel.downloads::removeDownload,
                                    onClearStreamCache = viewModel::clearStreamingCache,
                                )
                            }
                        }
                    }
                }
            }

            if (showNowPlaying && playback.currentItem != null) {
                NowPlayingSheet(
                    state = playback,
                    alwaysFullscreen = settings.alwaysFullscreen,
                    onDismiss = { showNowPlaying = false },
                    onTogglePlay = { viewModel.player.togglePlayPause() },
                    onSkipNext = { viewModel.player.skipNext() },
                    onSkipPrevious = { viewModel.player.skipPrevious() },
                    onSeekTo = { viewModel.player.seekTo(it) },
                    onSkipBy = { viewModel.player.skipBy(it) },
                    onToggleShuffle = { viewModel.player.toggleShuffle() },
                    onCycleRepeat = { viewModel.player.cycleRepeatMode() },
                    onToggleLike = viewModel::toggleLike,
                    onTogglePin = viewModel::togglePin,
                    onToggleRecordRadio = { viewModel.player.toggleRadioRecording() },
                    onOpenQueue = { showQueueSheet = true },
                    onOpenLyricsNotes = { showLyricsNotes = true },
                    onOpenSleepTimer = { showSleepSheet = true },
                    onOpenEffects = { showEffectsSheet = true },
                    onOpenBookmark = { showBookmarkDialog = true },
                    onOpenArtist = openArtist,
                    onOpenMenu = { menuItem = it },
                )
            }

            if (showLyricsNotes && playback.currentItem != null) {
                LyricsNotesChaptersSheet(
                    playback = playback,
                    lyrics = lyrics,
                    isLyricsLoading = isLyricsLoading,
                    chapters = chapters,
                    transcript = transcript,
                    bookmarks = bookmarks,
                    keepScreenOn = settings.keepScreenOnLyrics,
                    onSeekTo = { viewModel.player.seekTo(it) },
                    onTogglePlay = { viewModel.player.togglePlayPause() },
                    onDeleteBookmark = viewModel::deleteBookmark,
                    onRetryLyrics = viewModel::retryLyrics,
                    onTryNextLyricsSource = viewModel::tryNextLyricsSource,
                    onDismiss = { showLyricsNotes = false },
                )
            }
        }

        if (showQueueSheet) {
            QueueBottomSheet(
                queue = playback.queue,
                currentIndex = playback.currentIndex,
                autoplayEnabled = settings.autoplayEnabled,
                onToggleAutoplay = viewModel::setAutoplay,
                onPlayQueueItem = { item -> viewModel.playItem(item, playback.queue) },
                onMoveQueueItem = viewModel.player::moveQueueItem,
                onRemoveQueueItem = viewModel.player::removeFromQueue,
                onDismiss = { showQueueSheet = false },
            )
        }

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
                onCreate = { title, tags ->
                    viewModel.createPlaylist(title, tags)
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
                currentPitch = playback.pitch,
                onSpeedAndPitchChange = { sp, pi -> viewModel.player.setSpeedAndPitch(sp, pi) },
                onToggleSkipSilence = viewModel::setSkipSilence,
                onToggleEq = viewModel::setEqEnabled,
                onSelectPreset = viewModel::setEqPreset,
                onBandChange = viewModel::setEqBand,
                onBassBoostChange = viewModel::setBassBoost,
                onVirtualizerChange = viewModel::setVirtualizer,
                onLoudnessGainChange = viewModel::setLoudnessGain,
                onToggleLoudness = viewModel::setLoudnessNorm,
                onToggleDisableDrc = viewModel::setDisableDrc,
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
                onTogglePin = { viewModel.togglePin(activeMenu) },
                onDownload = { viewModel.downloadItem(activeMenu) },
                onAddToPlaylist = { pid -> viewModel.addToPlaylist(pid, activeMenu) },
                onOpenArtist = if (!activeMenu.isLive && activeMenu.artistOrAuthor.isNotBlank()) {
                    { openArtist(activeMenu.artistOrAuthor, activeMenu.artistId) }
                } else {
                    null
                },
                onShare = { shareItem(activeMenu) },
                onDismiss = { menuItem = null },
            )
        }
    }
}
