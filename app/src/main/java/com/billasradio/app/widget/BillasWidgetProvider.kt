package com.billasradio.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.RemoteViews
import com.billasradio.app.PlaybackService
import com.billasradio.app.R

/** Compact 4x1 home-screen widget: artwork, live title and Previous / Play-Pause / Next controls. */
class BillasWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_TOGGLE = "com.billasradio.app.widget.ACTION_TOGGLE"
        const val ACTION_NEXT = "com.billasradio.app.widget.ACTION_NEXT"
        const val ACTION_PREV = "com.billasradio.app.widget.ACTION_PREV"

        fun buildViews(context: Context, snap: WidgetUpdater.Snapshot, art: Bitmap?): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_billas_compact)
            views.setTextViewText(R.id.widget_compact_title, snap.title)
            views.setTextViewText(R.id.widget_compact_subtitle, snap.subtitle)
            views.setImageViewResource(
                R.id.widget_compact_play,
                if (snap.isPlaying) R.drawable.ic_pause else R.drawable.ic_play
            )
            if (art != null) {
                views.setImageViewBitmap(R.id.widget_compact_art, art)
            } else {
                views.setImageViewResource(R.id.widget_compact_art, R.drawable.ic_radio_logo)
            }
            views.setOnClickPendingIntent(R.id.widget_compact_info, openAppIntent(context, 300))
            views.setOnClickPendingIntent(R.id.widget_compact_prev, actionIntent(context, ACTION_PREV, 301))
            views.setOnClickPendingIntent(R.id.widget_compact_play, actionIntent(context, ACTION_TOGGLE, 302))
            views.setOnClickPendingIntent(R.id.widget_compact_next, actionIntent(context, ACTION_NEXT, 303))
            return views
        }

        private fun actionIntent(context: Context, action: String, requestCode: Int): PendingIntent {
            val intent = Intent(context, BillasWidgetProvider::class.java).setAction(action)
            return PendingIntent.getBroadcast(
                context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun openAppIntent(context: Context, requestCode: Int): PendingIntent {
            val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: Intent()
            return PendingIntent.getActivity(
                context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetUpdater.pushToLaunchers(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val player = PlaybackService.activePlayer
        if (player == null) {
            // The playback service is not running yet, so open the app to start it.
            context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
                it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(it)
            }
            return
        }
        when (intent.action) {
            ACTION_TOGGLE -> if (player.isPlaying) player.pause() else player.play()
            ACTION_NEXT -> player.seekToNext()
            ACTION_PREV -> player.seekToPrevious()
        }
    }
}
