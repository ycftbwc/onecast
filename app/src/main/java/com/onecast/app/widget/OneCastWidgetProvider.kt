package com.onecast.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.onecast.app.MainActivity
import com.onecast.app.OneCastApplication
import com.onecast.app.R

class OneCastWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val app = context.applicationContext as? OneCastApplication
        val state = app?.container?.playerController?.state?.value
        val title = state?.currentItem?.title ?: "onecast"
        val subtitle = state?.currentItem?.subtitle ?: "Tap to open player"
        val isPlaying = state?.isPlaying ?: false
        for (id in appWidgetIds) {
            appWidgetManager.updateAppWidget(id, buildRemoteViews(context, title, subtitle, isPlaying))
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val app = context.applicationContext as? OneCastApplication ?: return
        when (intent.action) {
            ACTION_PLAY_PAUSE -> app.container.playerController.togglePlayPause()
            ACTION_NEXT -> app.container.playerController.skipNext()
        }
    }

    companion object {
        const val ACTION_PLAY_PAUSE = "com.onecast.app.WIDGET_PLAY_PAUSE"
        const val ACTION_NEXT = "com.onecast.app.WIDGET_NEXT"

        fun updateAllWidgets(context: Context, title: String, subtitle: String, isPlaying: Boolean) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, OneCastWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val views = buildRemoteViews(context, title, subtitle, isPlaying)
            for (id in ids) {
                mgr.updateAppWidget(id, views)
            }
        }

        private fun buildRemoteViews(context: Context, title: String, subtitle: String, isPlaying: Boolean): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_onecast)
            views.setTextViewText(R.id.widget_title, title)
            views.setTextViewText(R.id.widget_subtitle, subtitle)
            views.setImageViewResource(
                R.id.widget_play_pause,
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
            )

            val openAppIntent = PendingIntent.getActivity(
                context,
                10,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val playPauseIntent = PendingIntent.getBroadcast(
                context,
                11,
                Intent(context, OneCastWidgetProvider::class.java).apply { action = ACTION_PLAY_PAUSE },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val nextIntent = PendingIntent.getBroadcast(
                context,
                12,
                Intent(context, OneCastWidgetProvider::class.java).apply { action = ACTION_NEXT },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

            views.setOnClickPendingIntent(R.id.widget_root, openAppIntent)
            views.setOnClickPendingIntent(R.id.widget_play_pause, playPauseIntent)
            views.setOnClickPendingIntent(R.id.widget_next, nextIntent)
            return views
        }
    }
}
