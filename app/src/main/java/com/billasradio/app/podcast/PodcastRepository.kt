package com.billasradio.app.podcast

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PodcastShow(
    val id: String,
    val title: String,
    val author: String = "",
    val artworkUrl: String = "",
    val feedUrl: String = ""
)

data class PodcastEpisode(
    val id: String,
    val podcastId: String,
    val podcastTitle: String,
    val podcastArtwork: String = "",
    val title: String,
    val description: String = "",
    val audioUrl: String,
    val pubDate: String = "",
    val durationMs: Long = 0L
)

/** Saved playback position and download state for one episode. */
data class EpisodeState(
    val episode: PodcastEpisode,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val completed: Boolean = false,
    val localPath: String? = null,
    val updatedAt: Long = 0L
) {
    val isDownloaded: Boolean get() = !localPath.isNullOrBlank() && File(localPath).exists()

    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

/** Subscriptions, saved episode progress, and offline downloads for podcasts. */
object PodcastRepository {
    private const val PREFS = "billas_radio_prefs"
    private const val KEY_SUBSCRIPTIONS = "podcast_subscriptions"
    private const val KEY_STATES = "podcast_episode_states"

    private val gson = Gson()
    private var prefs: SharedPreferences? = null
    private var downloadDir: File? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _subscriptions = MutableStateFlow<List<PodcastShow>>(emptyList())
    val subscriptions: StateFlow<List<PodcastShow>> = _subscriptions.asStateFlow()

    private val _states = MutableStateFlow<Map<String, EpisodeState>>(emptyMap())
    val states: StateFlow<Map<String, EpisodeState>> = _states.asStateFlow()

    private val _downloading = MutableStateFlow<Set<String>>(emptySet())
    val downloading: StateFlow<Set<String>> = _downloading.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        downloadDir = File(context.filesDir, "podcasts").apply { mkdirs() }
        _subscriptions.value = p.getString(KEY_SUBSCRIPTIONS, null)?.let {
            gson.fromJson<List<PodcastShow>>(it, object : TypeToken<List<PodcastShow>>() {}.type)
        }.orEmpty()
        _states.value = p.getString(KEY_STATES, null)?.let {
            gson.fromJson<Map<String, EpisodeState>>(it, object : TypeToken<Map<String, EpisodeState>>() {}.type)
        }.orEmpty()
    }

    fun isSubscribed(showId: String): Boolean = _subscriptions.value.any { it.id == showId }

    fun toggleSubscription(show: PodcastShow) {
        val current = _subscriptions.value
        val next = if (current.any { it.id == show.id }) {
            current.filterNot { it.id == show.id }
        } else {
            listOf(show) + current
        }
        _subscriptions.value = next
        prefs?.edit()?.putString(KEY_SUBSCRIPTIONS, gson.toJson(next))?.apply()
    }

    fun stateOf(episodeId: String): EpisodeState? = _states.value[episodeId]

    /** Continue Listening: started, not finished, newest first. */
    fun continueListening(): List<EpisodeState> =
        _states.value.values
            .filter { !it.completed && it.positionMs > 2_000L }
            .sortedByDescending { it.updatedAt }

    fun downloadedEpisodes(): List<EpisodeState> =
        _states.value.values.filter { it.isDownloaded }.sortedByDescending { it.updatedAt }

    fun saveProgress(episode: PodcastEpisode, positionMs: Long, durationMs: Long) {
        val existing = _states.value[episode.id]
        val effectiveDuration = if (durationMs > 0L) durationMs else existing?.durationMs ?: episode.durationMs
        val completed = effectiveDuration > 15_000L && positionMs >= effectiveDuration - 5_000L
        val updated = (existing ?: EpisodeState(episode = episode)).copy(
            episode = episode,
            positionMs = if (completed) 0L else positionMs.coerceAtLeast(0L),
            durationMs = effectiveDuration,
            completed = completed,
            updatedAt = System.currentTimeMillis()
        )
        putState(updated)
    }

    fun download(episode: PodcastEpisode) {
        val dir = downloadDir ?: return
        if (_downloading.value.contains(episode.id)) return
        _downloading.update { it + episode.id }
        scope.launch {
            val target = File(dir, "${episode.id}.audio")
            val temp = File(dir, "${episode.id}.tmp")
            try {
                val connection = (URL(episode.audioUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    setRequestProperty("User-Agent", "BillasRadio-Android")
                }
                try {
                    check(connection.responseCode == HttpURLConnection.HTTP_OK) {
                        "HTTP ${connection.responseCode}"
                    }
                    connection.inputStream.use { input ->
                        temp.outputStream().use { output -> input.copyTo(output) }
                    }
                } finally {
                    connection.disconnect()
                }
                temp.renameTo(target)
                val current = _states.value[episode.id] ?: EpisodeState(episode = episode)
                putState(current.copy(episode = episode, localPath = target.absolutePath, updatedAt = System.currentTimeMillis()))
            } catch (e: Exception) {
                temp.delete()
            } finally {
                _downloading.update { it - episode.id }
            }
        }
    }

    fun deleteDownload(episodeId: String) {
        val state = _states.value[episodeId] ?: return
        state.localPath?.let { File(it).delete() }
        putState(state.copy(localPath = null))
    }

    private fun putState(state: EpisodeState) {
        _states.update { it + (state.episode.id to state) }
        prefs?.edit()?.putString(KEY_STATES, gson.toJson(_states.value))?.apply()
    }
}
