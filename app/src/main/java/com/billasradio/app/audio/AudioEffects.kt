package com.billasradio.app.audio

import android.content.Context
import android.content.SharedPreferences
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class EqPreset(val label: String, val levelsMb: List<Int>) {
    FLAT("Flat", listOf(0, 0, 0, 0, 0)),
    ROCK("Rock", listOf(400, 200, -100, 200, 400)),
    POP("Pop", listOf(-100, 200, 400, 200, -100)),
    JAZZ("Jazz", listOf(300, 100, -100, 100, 300)),
    VOCAL("Vocal", listOf(-200, 0, 300, 300, 100)),
    BASS_BOOST("Bass Boost", listOf(600, 400, 100, 0, 0))
}

data class AudioFxSettings(
    val eqEnabled: Boolean = false,
    val preset: EqPreset = EqPreset.FLAT,
    val normalizeVolume: Boolean = false
)

/** Equalizer and volume-normalization settings, stored in the app's preferences. */
object AudioEffects {
    private const val PREFS = "billas_radio_prefs"
    private const val KEY_EQ_ENABLED = "eq_enabled"
    private const val KEY_EQ_PRESET = "eq_preset"
    private const val KEY_NORMALIZE = "normalize_volume"

    private var prefs: SharedPreferences? = null
    private val _state = MutableStateFlow(AudioFxSettings())
    val state: StateFlow<AudioFxSettings> = _state.asStateFlow()

    /** Set by PlaybackService so running audio effects pick up changes immediately. */
    @Volatile
    var onChanged: (() -> Unit)? = null

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        _state.value = AudioFxSettings(
            eqEnabled = p.getBoolean(KEY_EQ_ENABLED, false),
            preset = EqPreset.entries.firstOrNull { it.name == p.getString(KEY_EQ_PRESET, null) } ?: EqPreset.FLAT,
            normalizeVolume = p.getBoolean(KEY_NORMALIZE, false)
        )
    }

    fun setEqEnabled(enabled: Boolean) = update { it.copy(eqEnabled = enabled) }

    fun setPreset(preset: EqPreset) = update { it.copy(preset = preset, eqEnabled = true) }

    fun setNormalizeVolume(enabled: Boolean) = update { it.copy(normalizeVolume = enabled) }

    private fun update(change: (AudioFxSettings) -> AudioFxSettings) {
        val next = change(_state.value)
        _state.update { next }
        prefs?.edit()
            ?.putBoolean(KEY_EQ_ENABLED, next.eqEnabled)
            ?.putString(KEY_EQ_PRESET, next.preset.name)
            ?.putBoolean(KEY_NORMALIZE, next.normalizeVolume)
            ?.apply()
        onChanged?.invoke()
    }

    fun current(): AudioFxSettings = _state.value
}

/** Attaches the platform equalizer and loudness enhancer to the player's audio session. */
class AudioFxManager {
    private var attachedSessionId = 0
    private var equalizer: Equalizer? = null
    private var loudness: LoudnessEnhancer? = null

    fun attach(audioSessionId: Int) {
        if (audioSessionId == 0 || audioSessionId == attachedSessionId) {
            applySettings()
            return
        }
        release()
        attachedSessionId = audioSessionId
        equalizer = runCatching { Equalizer(0, audioSessionId) }.getOrNull()
        loudness = runCatching { LoudnessEnhancer(audioSessionId) }.getOrNull()
        applySettings()
    }

    fun applySettings() {
        val settings = AudioEffects.current()
        runCatching {
            loudness?.let {
                it.setTargetGain(if (settings.normalizeVolume) 450 else 0)
                it.enabled = settings.normalizeVolume
            }
        }
        runCatching {
            equalizer?.let { eq ->
                eq.enabled = settings.eqEnabled
                val range = eq.bandLevelRange
                val minLevel = range[0].toInt()
                val maxLevel = range[1].toInt()
                val bands = eq.numberOfBands.toInt()
                val levels = settings.preset.levelsMb
                for (band in 0 until bands) {
                    val source = (band * levels.size / bands).coerceIn(0, levels.lastIndex)
                    eq.setBandLevel(band.toShort(), levels[source].coerceIn(minLevel, maxLevel).toShort())
                }
            }
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { loudness?.release() }
        equalizer = null
        loudness = null
        attachedSessionId = 0
    }
}

data class SleepTimerStatus(val active: Boolean = false, val remainingMs: Long = 0L)

/** Pauses playback after a chosen number of minutes. */
object SleepTimer {
    private val _status = MutableStateFlow(SleepTimerStatus())
    val status: StateFlow<SleepTimerStatus> = _status.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private var endAt = 0L

    /** Called on the main thread when the timer expires. */
    @Volatile
    var onExpire: (() -> Unit)? = null

    fun start(minutes: Int) {
        job?.cancel()
        endAt = SystemClock.elapsedRealtime() + minutes * 60_000L
        job = scope.launch {
            while (true) {
                val remaining = endAt - SystemClock.elapsedRealtime()
                if (remaining <= 0) break
                _status.value = SleepTimerStatus(active = true, remainingMs = remaining)
                delay(1_000)
            }
            _status.value = SleepTimerStatus()
            job = null
            onExpire?.invoke()
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
        _status.value = SleepTimerStatus()
    }
}
