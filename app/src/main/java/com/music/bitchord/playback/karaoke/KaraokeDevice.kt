package com.music.bitchord.playback.karaoke

import android.app.ActivityManager
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.util.Log
import com.music.bitchord.BuildConfig
import com.music.bitchord.playback.smart.AutomixModels
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object KaraokeDevice {
    enum class Verdict { Unknown, Capable, TooSlow }

    private val _verdict = MutableStateFlow(Verdict.Unknown)
    val verdict: StateFlow<Verdict> = _verdict.asStateFlow()

    private val _unsupported = MutableStateFlow(false)
    val unsupported: StateFlow<Boolean> = _unsupported.asStateFlow()

    @Volatile var mayRun = false
        private set

    @Volatile var lite = false
        private set

    private var prefs: SharedPreferences? = null

    fun install(context: Context) {
        val manager = context.getSystemService(ActivityManager::class.java)
        val memory = ActivityManager.MemoryInfo().also { manager?.getMemoryInfo(it) }
        lite = memory.totalMem in LITE_MEMORY_BYTES until MIN_MEMORY_BYTES
        mayRun = manager != null &&
            !manager.isLowRamDevice &&
            memory.totalMem >= LITE_MEMORY_BYTES &&
            Runtime.getRuntime().availableProcessors() >= MIN_CORES &&
            Build.SUPPORTED_64_BIT_ABIS.isNotEmpty()
        val stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).also { prefs = it }

        val timedHere = stored.getInt(KEY_VERSION, -1) == BuildConfig.VERSION_CODE &&
            stored.getString(KEY_MODEL, null) == AutomixModels.STEMS.fileName + if (lite) "-lite" else ""
        _verdict.value = if (timedHere) {
            Verdict.entries.getOrNull(stored.getInt(KEY_VERDICT, 0)) ?: Verdict.Unknown
        } else {
            Verdict.Unknown
        }
        _unsupported.value = !mayRun || _verdict.value == Verdict.TooSlow
        Log.i(TAG, "memory ${memory.totalMem / 1_000_000} MB, ${Runtime.getRuntime().availableProcessors()} cores: " +
            "may run $mayRun, verdict ${_verdict.value}")
    }

    fun record(audioSeconds: Double, millis: Long): Verdict {
        if (_verdict.value != Verdict.Unknown) return _verdict.value
        val speed = audioSeconds * 1000.0 / millis.coerceAtLeast(1)
        val verdict = if (speed >= if (lite) LITE_MIN_SPEED else MIN_SPEED) Verdict.Capable else Verdict.TooSlow
        Log.i(TAG, "separated ${"%.1f".format(audioSeconds)} s in $millis ms (${"%.2f".format(speed)}x): $verdict")
        _verdict.value = verdict
        _unsupported.value = verdict == Verdict.TooSlow
        prefs?.edit()
            ?.putInt(KEY_VERDICT, verdict.ordinal)
            ?.putInt(KEY_VERSION, BuildConfig.VERSION_CODE)
            ?.putString(KEY_MODEL, AutomixModels.STEMS.fileName + if (lite) "-lite" else "")
            ?.apply()
        return verdict
    }

    private const val TAG = "KaraokeDevice"
    private const val PREFS = "karaoke_device"
    private const val KEY_VERDICT = "verdict"
    private const val KEY_VERSION = "version"
    private const val KEY_MODEL = "model"

    private const val MIN_MEMORY_BYTES = 7_000_000_000L

    private const val LITE_MEMORY_BYTES = 5_200_000_000L

    private const val LITE_MIN_SPEED = 1.15
    private const val MIN_CORES = 8

    private const val MIN_SPEED = 1.8
}
