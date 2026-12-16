package com.onecast.app.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.PlatformScheduler
import androidx.media3.exoplayer.scheduler.Scheduler
import com.onecast.app.OneCastApplication
import com.onecast.app.R

@OptIn(UnstableApi::class)
class OneCastDownloadService : DownloadService(
    FOREGROUND_NOTIFICATION_ID,
    DEFAULT_FOREGROUND_NOTIFICATION_UPDATE_INTERVAL,
    CHANNEL_ID,
    R.string.notification_channel_downloads,
    0,
) {
    companion object {
        private const val FOREGROUND_NOTIFICATION_ID = 2002
        private const val JOB_ID = 2003
        const val CHANNEL_ID = "onecast_downloads"
    }

    private var notificationHelper: DownloadNotificationHelper? = null

    override fun onCreate() {
        ensureChannel()
        notificationHelper = DownloadNotificationHelper(this, CHANNEL_ID)
        super.onCreate()
    }

    override fun getDownloadManager(): DownloadManager =
        (application as OneCastApplication).container.downloadRepository.downloadManager

    override fun getScheduler(): Scheduler = PlatformScheduler(this, JOB_ID)

    override fun getForegroundNotification(
        downloads: MutableList<Download>,
        notMetRequirements: Int,
    ): Notification {
        val helper = notificationHelper ?: DownloadNotificationHelper(this, CHANNEL_ID).also { notificationHelper = it }
        return helper.buildProgressNotification(
            this,
            R.drawable.ic_notification,
            null,
            null,
            downloads,
            notMetRequirements,
        )
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, getString(R.string.notification_channel_downloads), NotificationManager.IMPORTANCE_LOW),
                )
            }
        }
    }
}
