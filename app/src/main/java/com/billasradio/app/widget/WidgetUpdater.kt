package com.billasradio.app.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.billasradio.app.R
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Keeps the home-screen widget in sync with what the player is doing. */
object WidgetUpdater {
    private const val PREFS = "billas_widget"
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    data class Snapshot(
        val title: String,
        val subtitle: String,
        val isPlaying: Boolean,
        val artUri: String?
    )

    fun update(context: Context, title: String, subtitle: String, isPlaying: Boolean, artUri: String?) {
        val app = context.applicationContext
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("title", title)
            .putString("subtitle", subtitle)
            .putBoolean("playing", isPlaying)
            .putString("artUri", artUri)
            .apply()
        pushToLaunchers(app)
    }

    fun pushToLaunchers(context: Context) {
        val app = context.applicationContext
        val manager = AppWidgetManager.getInstance(app)
        val ids = manager.getAppWidgetIds(ComponentName(app, BillasWidgetProvider::class.java))
        if (ids.isEmpty()) return
        val snap = readSnapshot(app)
        io.launch {
            val art = snap.artUri?.let { loadArt(it) }
            val views = BillasWidgetProvider.buildViews(app, snap, art)
            ids.forEach { manager.updateAppWidget(it, views) }
        }
    }

    private fun readSnapshot(context: Context): Snapshot {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return Snapshot(
            title = prefs.getString("title", null) ?: context.getString(R.string.widget_idle_title),
            subtitle = prefs.getString("subtitle", null) ?: context.getString(R.string.widget_idle_subtitle),
            isPlaying = prefs.getBoolean("playing", false),
            artUri = prefs.getString("artUri", null)
        )
    }

    /** Downloads station artwork for the widget; returns null for non-web or failed images. */
    private fun loadArt(url: String): Bitmap? {
        if (!url.startsWith("http", ignoreCase = true)) return null
        return try {
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
            }
            try {
                val bitmap = connection.inputStream.use { BitmapFactory.decodeStream(it) } ?: return null
                Bitmap.createScaledBitmap(bitmap, 128, 128, true)
            } finally {
                connection.disconnect()
            }
        } catch (e: Exception) {
            null
        }
    }
}
