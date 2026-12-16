package com.onecast.app

import android.app.Application
import com.onecast.app.core.cache.MediaCacheManager
import com.onecast.app.core.database.OneCastDatabase
import com.onecast.app.core.datastore.SettingsRepository
import com.onecast.app.core.model.AudioSettings
import com.onecast.app.core.network.NetworkModule
import com.onecast.app.data.repository.UnifiedRepository
import com.onecast.app.data.source.audiobook.LibriVoxClient
import com.onecast.app.data.source.music.InnerTubeClient
import com.onecast.app.data.source.music.ListenBrainzScrobbler
import com.onecast.app.data.source.music.LocalAudioScanner
import com.onecast.app.data.source.music.LrclibClient
import com.onecast.app.data.source.music.ReturnYouTubeDislikeClient
import com.onecast.app.data.source.music.SponsorBlockClient
import com.onecast.app.data.source.podcast.ItunesPodcastClient
import com.onecast.app.data.source.podcast.TranscriptChapterClient
import com.onecast.app.data.source.radio.RadioBrowserClient
import com.onecast.app.data.source.radio.RadioRecorder
import com.onecast.app.playback.AudioEffectsController
import com.onecast.app.playback.DownloadRepository
import com.onecast.app.playback.PlayerController
import com.onecast.app.playback.PodcastSyncWorker
import com.onecast.app.playback.SleepTimerController
import com.onecast.app.playback.SmartRoutingDataSourceFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class AppContainer(application: Application) {
    val httpClient = NetworkModule.createOkHttpClient(application.cacheDir)
    val streamingHttpClient = NetworkModule.createStreamingOkHttpClient()
    val settingsRepository = SettingsRepository(application)
    val database = OneCastDatabase.create(application)

    private val initialLimit = runCatching {
        runBlocking { settingsRepository.settingsFlow.first().cacheLimitBytes }
    }.getOrDefault(AudioSettings.CACHE_UNLIMITED)

    val cacheManager = MediaCacheManager(application, initialLimit)
    val innerTubeClient = InnerTubeClient(httpClient, streamingHttpClient)
    val lrclibClient = LrclibClient(httpClient)
    val localScanner = LocalAudioScanner(application)
    val radioBrowserClient = RadioBrowserClient(httpClient)
    val itunesPodcastClient = ItunesPodcastClient(httpClient)
    val transcriptChapterClient = TranscriptChapterClient(httpClient)
    val libriVoxClient = LibriVoxClient(httpClient)
    val sponsorBlockClient = SponsorBlockClient(httpClient)
    val rydClient = ReturnYouTubeDislikeClient(httpClient)
    val listenBrainzScrobbler = ListenBrainzScrobbler(httpClient)
    val radioRecorder = RadioRecorder(application, streamingHttpClient)

    val dataSourceFactory = SmartRoutingDataSourceFactory(
        context = application,
        streamingHttpClient = streamingHttpClient,
        cacheManager = cacheManager,
        innerTubeClient = innerTubeClient,
        settingsRepository = settingsRepository,
    )

    val repository = UnifiedRepository(
        context = application,
        db = database,
        httpClient = httpClient,
        cacheManager = cacheManager,
        innerTube = innerTubeClient,
        lrclib = lrclibClient,
        localScanner = localScanner,
        radioClient = radioBrowserClient,
        podcastClient = itunesPodcastClient,
        transcriptClient = transcriptChapterClient,
        libraVox = libriVoxClient,
        sponsorBlock = sponsorBlockClient,
        rydClient = rydClient,
        scrobbler = listenBrainzScrobbler,
    )

    val downloadRepository = DownloadRepository(
        context = application,
        db = database,
        cacheManager = cacheManager,
        dataSourceFactory = dataSourceFactory,
    )

    val effectsController = AudioEffectsController()

    lateinit var playerController: PlayerController
        private set

    val sleepTimerController: SleepTimerController = SleepTimerController(
        context = application,
        onVolumeChange = { vol -> if (::playerController.isInitialized) playerController.setPlayerVolume(vol) },
        onTimerExpired = { if (::playerController.isInitialized) playerController.pausePlayback() },
    )

    init {
        playerController = PlayerController(
            context = application,
            repository = repository,
            settingsRepository = settingsRepository,
            sleepTimerController = sleepTimerController,
            effectsController = effectsController,
            radioRecorder = radioRecorder,
            cacheManager = cacheManager,
            dataSourceFactory = dataSourceFactory,
        )
    }
}

class OneCastApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        PodcastSyncWorker.schedule(this)
    }
}
