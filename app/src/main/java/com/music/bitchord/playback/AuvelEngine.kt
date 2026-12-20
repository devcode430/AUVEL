package com.music.bitchord.playback

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.BatteryManager
import android.os.PowerManager
import android.widget.Toast
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.music.bitchord.data.auvel.AuvelSettings
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.performance.PerformanceTier
import com.music.bitchord.data.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import kotlin.math.abs

object AuvelEngine {

    private var started = false
    private var appContext: Context? = null
    private var playerProvider: () -> ExoPlayer? = { null }

    private var lastTrackId: String? = null
    private var lastTrackStartedAt = 0L
    private var lastPositionMs = 0L
    private var lastQueueSignature = ""
    private var sessionStartedAt = 0L
    private var sessionPlayedMs = 0L
    private var lastTickAt = 0L
    private var budgetNudgedDate = ""
    private var sleepParkedUntil = 0L
    private var oneSongArmedTrack: String? = null
    private var pomodoroPhaseEnd = 0L
    private var pomodoroFocus = true
    private var gapPauseUntil = 0L
    private var lastDeviceName = ""
    private var thermalStep = 0

    @Volatile private var fadeGain = 1f
    @Volatile private var usbDacPresent = false
    @Volatile private var btPresent = false
    private var engineScope: CoroutineScope? = null
    private var lastMaintenanceAt = 0L
    private var lastMemoryCheckAt = 0L
    private var lastWakelockAuditAt = 0L
    private var lastGcAt = 0L
    private var pausedSince = 0L
    private var closingArmedTrack: String? = null
    private val skipTimes = ArrayDeque<Long>()
    private val pendingDownloads = ArrayDeque<Song>()
    private var downloadFlushArmed = true
    private val batchedWrites = LinkedHashMap<String, String>()
    private var lastBatchFlushAt = 0L

    private fun bool(key: String, default: Boolean = false) = AuvelSettings.bool(key, default)
    private fun float(key: String, default: Float = 0f) = AuvelSettings.float(key, default)
    private fun str(key: String, default: String = "") = AuvelSettings.string(key, default)

    fun start(
        scope: CoroutineScope,
        context: Context,
        player: () -> ExoPlayer?,
    ) {
        if (started) return
        started = true
        appContext = context.applicationContext
        playerProvider = player
        sessionStartedAt = System.currentTimeMillis()
        engineScope = scope
        registerDeviceCallback(context.applicationContext)
        scanAudioDevices(context.applicationContext)
        scope.launch {
            while (true) {
                delay(500)
                runCatching { tick() }
            }
        }

        scope.launch(Dispatchers.IO) {

            if (bool("performance.deferred_startup", true)) delay(8_000)
            runCatching { maintenance() }
        }
    }

    private fun curveShape(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return when (str("playback.crossfade_curve", "Straight")) {
            "S-curve" -> t * t * (3f - 2f * t)
            "Equal-power" -> kotlin.math.sqrt(t)
            else -> t
        }
    }

    fun gainMultiplier(mediaId: String): Float {

        if (usbDacPresent && bool("playback.usb_dac_bitperfect")) return fadeGain
        var gain = fadeGain
        if (bool("playback.per_song_trim")) {
            gain *= float("data.trim.$mediaId", 1f).coerceIn(0.5f, 1.5f)
        }
        if (bool("playback.loudness_guard", true)) {
            val started = lastTrackStartedAt
            val age = System.currentTimeMillis() - started
            if (mediaId == lastTrackId && age in 0..4_000) {

                gain *= 0.75f + 0.25f * curveShape(age / 4_000f)
            }
        }
        if (bool("playback.pre_game_hype") && bool("data.preGameActive")) gain *= 1.08f
        if (bool("playback.post_game_cooldown") && bool("data.postGameActive")) gain *= 0.9f
        if (bool("misc.results_day_calm")) gain *= 0.92f
        return gain
    }

    fun genreEqOffsetDb(): FloatArray {
        val out = FloatArray(7)
        if (usbDacPresent && bool("playback.usb_dac_bitperfect")) return out
        if (!bool("playback.eq_auto_genre")) return out
        val song = playerProvider()?.currentMediaItem?.toSong() ?: return out
        val text = (song.title + " " + song.artist).lowercase()
        val scale = when (str("playback.eq_genre_profile", "Gentle")) {
            "Bold" -> 1.6f
            "Balanced" -> 1.0f
            else -> 0.55f
        }
        val bass = listOf("hip-hop", "hip hop", "rap", "trap", "phonk", "edm", "bass", "remix", "dj ")
        val vocal = listOf(
            "arijit", "bollywood", "ghazal", "sufi", "unplugged", "acoustic",
            "lofi", "lo-fi", "bhajan", "aarti", "kumar sanu", "udit", "atif",
        )
        val rock = listOf("rock", "metal", "punk", "grunge")
        when {
            bass.any { it in text } -> {
                out[0] = 3.5f * scale; out[1] = 2.5f * scale; out[6] = 1.5f * scale
            }
            vocal.any { it in text } -> {
                out[3] = 2.5f * scale; out[4] = 2.0f * scale; out[0] = -1.0f * scale
            }
            rock.any { it in text } -> {
                out[2] = 2.0f * scale; out[5] = 2.5f * scale; out[6] = 2.0f * scale
            }
        }
        return out
    }

    fun balanceOverride(): Float? =
        if (bool("playback.one_bud_mono") || bool("playback.auto_one_bud")) 0f else null

    fun autoplayAllowed(): Boolean {
        if (System.currentTimeMillis() < sleepParkedUntil) return false
        if (bool("content.focus_lock") || bool("content.mock_test_day")) return false
        if (bool("hidden.focus_mode")) return false
        if (bool("storage.true_offline")) return false
        return true
    }

    fun filterAutoplay(songs: List<Song>): List<Song> {
        var out = songs
        val now = System.currentTimeMillis()
        if (bool("content.snooze_artist")) {
            out = out.filter { song ->
                val until = str("data.snooze.${song.artist.lowercase()}").toLongOrNull() ?: 0L
                until < now
            }
        }
        if (bool("content.learn_from_skips") || bool("content.anti_repeat_radio", true)) {
            val heavy = heavyArtists()
            if (heavy.isNotEmpty()) {
                val filtered = out.filter { it.artist.lowercase() !in heavy }
                if (filtered.isNotEmpty()) out = filtered
            }
        }
        if (bool("content.lyrics_light_filter") || bool("content.devotional_morning")) {
            val filtered = out.filter { song ->
                val t = (song.title + song.artist).lowercase()
                listOf("lofi", "lo-fi", "instrumental", "bhajan", "aarti", "piano", "ambient")
                    .any { it in t }
            }
            if (filtered.isNotEmpty()) out = filtered
        }

        if (bool("storage.corrupt_quarantine", true) || bool("storage.archive_rarely_played")) {
            val quarantined = str("data.quarantine").split(",").filter { it.isNotBlank() }.toSet()
            val filtered = out.filter { song ->
                song.videoId !in quarantined && !bool("data.archived.${song.videoId}")
            }
            if (filtered.isNotEmpty()) out = filtered
        }

        val cacheFirst = bool("performance.gaming_profile") ||
            (bool("performance.metadata_data_saver") && AppSettings.meteredConnection.value == true) ||
            (bool("playback.bluetooth_codec_ceiling", true) && btPresent) ||
            (bool("performance.skip_prefetch_governor", true) &&
                (str("data.prefetchGovernedUntil").toLongOrNull() ?: 0L) > now)
        if (cacheFirst) {
            val heard = out.filter { playCount(it.videoId) > 0 }
            if (heard.isNotEmpty()) out = heard
            else out = out.sortedByDescending { playCount(it.videoId) }
        }
        if (bool("performance.cache_first_radio", true) &&
            AppSettings.performanceTier.value == PerformanceTier.EVERLASTING
        ) {

            out = out.sortedByDescending { playCount(it.videoId) }
        }
        return out
    }

    fun playCount(videoId: String): Int =
        str("data.plays.$videoId").toIntOrNull() ?: 0

    private fun heavyArtists(): Set<String> {
        val dayAgo = System.currentTimeMillis() - 86_400_000L
        return AuvelSettings.snapshot().entries
            .filter { it.key.startsWith("data.artistDay.") }
            .mapNotNull { (key, value) ->
                val parts = value.split(":")
                val at = parts.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
                val count = parts.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
                if (at > dayAgo && count >= 8) key.removePrefix("data.artistDay.") else null
            }.toSet()
    }

    private fun scanAudioDevices(context: Context) {
        val manager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        runCatching {
            val outputs = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            usbDacPresent = outputs.any {
                it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                    it.type == AudioDeviceInfo.TYPE_USB_HEADSET
            }
            btPresent = outputs.any {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
            }
            AuvelSettings.setBool("data.usbDac", usbDacPresent)
            AuvelSettings.setBool("data.btConnected", btPresent)
        }
    }

    private fun registerDeviceCallback(context: Context) {
        val manager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        manager.registerAudioDeviceCallback(object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                scanAudioDevices(context)
                val device = addedDevices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                        it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                        it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                        it.type == AudioDeviceInfo.TYPE_USB_HEADSET
                } ?: return
                val name = device.productName?.toString()?.takeIf { it.isNotBlank() } ?: "device"
                lastDeviceName = name
                if (bool("playback.last_bud_log", true)) {
                    AuvelSettings.set(
                        "data.lastBud",
                        "$name|${System.currentTimeMillis()}",
                    )
                }
                if (bool("playback.reconnect_rewind", true)) {
                    val back = float("playback.reconnect_rewind", 5f).toLong() * 1000
                    playerProvider()?.let { p ->
                        if (p.isPlaying && back > 0) {
                            p.seekTo((p.currentPosition - back).coerceAtLeast(0))
                        }
                    }
                }
                if (bool("playback.per_device_volume", true)) {
                    val saved = str("data.deviceVol.${name.lowercase()}").toIntOrNull()
                    if (saved != null) {
                        val max = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                        manager.setStreamVolume(
                            AudioManager.STREAM_MUSIC, saved.coerceIn(0, max), 0,
                        )
                    }
                }
                if (bool("playback.car_auto_profile")) {
                    val carWords = listOf("car", "hyundai", "maruti", "tata", "mahindra", "kia", "toyota", "honda", "ford", "skoda", "volkswagen", "renault", "nissan", "mg ", "jeep")
                    if (carWords.any { it in name.lowercase() }) {
                        AuvelSettings.setBool("playback.passenger_mode", true)
                    }
                }
                if (bool("playback.auto_one_bud")) {
                    AuvelSettings.setBool("playback.one_bud_mono", true)
                }
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                scanAudioDevices(context)
                if (bool("playback.per_device_volume", true) && lastDeviceName.isNotBlank()) {
                    val vol = manager.getStreamVolume(AudioManager.STREAM_MUSIC)
                    AuvelSettings.set("data.deviceVol.${lastDeviceName.lowercase()}", vol.toString())
                }
            }
        }, null)
    }

    private fun tick() {
        val player = playerProvider() ?: return
        val context = appContext ?: return
        val now = System.currentTimeMillis()
        val item = player.currentMediaItem
        val song = item?.toSong()
        val trackId = item?.mediaId

        if (player.isPlaying && lastTickAt > 0) {
            sessionPlayedMs += (now - lastTickAt).coerceAtMost(2_000)
        }
        lastTickAt = now

        if (trackId != null && trackId != lastTrackId) {
            onTrackChanged(player, song, trackId, now)
        }
        lastPositionMs = player.currentPosition

        enforceVolumeCaps(context, player, now)

        val screenOn = (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)
            ?.isInteractive ?: true
        val visualsSleep = !screenOn && bool("performance.auto_screen_off", true)
        if (!visualsSleep) enforceQueueRules(player)
        enforceTimers(player, song, trackId, now)
        enforcePerformanceGuards(context, now)
        if (!visualsSleep) enforceStorageAndData(context, player, now)
        introOutro(player, trackId)
        autosaveState(player, song, trackId)
        enforceWiringTick(context, player, trackId, now)
        flushBatchedWrites(now)

        com.music.bitchord.data.auvel.AuvelLog.snapshot(context)

        if (now - lastMaintenanceAt > 30 * 60_000L && lastMaintenanceAt > 0) {
            lastMaintenanceAt = now
            engineScope?.launch(Dispatchers.IO) { runCatching { maintenance() } }
        }
    }

    private fun onTrackChanged(player: ExoPlayer, song: Song?, trackId: String, now: Long) {
        val previousId = lastTrackId
        val previousAge = now - lastTrackStartedAt

        com.music.bitchord.data.auvel.AuvelLog.count("playback.track_start")
        if (previousId != null && previousAge in 1..25_000) {
            com.music.bitchord.data.auvel.AuvelLog.count("playback.quick_skip")
        }
        com.music.bitchord.data.auvel.AuvelLog.event(
            "playback",
            "track start · previous played ${if (previousId == null) -1 else previousAge}ms · " +
                "playing=${player.isPlaying} · state=${player.playbackState}",
        )

        if (previousId != null && previousAge in 1..25_000 && bool("content.learn_from_skips")) {
            val skips = (str("data.skips.$previousId").toIntOrNull() ?: 0) + 1
            AuvelSettings.set("data.skips.$previousId", skips.toString())
        }

        if (previousId != null && previousAge in 1..25_000) {
            skipTimes.addLast(now)
            while (skipTimes.isNotEmpty() && now - skipTimes.first() > 180_000L) {
                skipTimes.removeFirst()
            }
            if (skipTimes.size >= 5 && bool("performance.skip_prefetch_governor", true)) {
                AuvelSettings.set("data.prefetchGovernedUntil", (now + 600_000L).toString())
            }
        }

        if (closingArmedTrack != null && trackId != closingArmedTrack) {
            closingArmedTrack = null
            if (bool("playback.closing_song")) {
                player.pause()
                toast("Session closed")
            }
        }
        if (previousId != null) {
            AuvelSettings.set("data.prevTrack", previousId)
            AuvelSettings.set("data.prevTitle", str("data.title.$previousId"))
        }
        downloadFlushArmed = true
        lastTrackId = trackId
        lastTrackStartedAt = now
        if (song == null) return

        val plays = playCount(trackId) + 1
        AuvelSettings.set("data.plays.$trackId", plays.toString())
        AuvelSettings.set("data.title.$trackId", song.title)
        AuvelSettings.set("data.artistOf.$trackId", song.artist)
        AuvelSettings.set("data.lastPlayed.$trackId", now.toString())
        val artistKey = song.artist.lowercase()
        val artistPlays = (str("data.artistPlays.$artistKey").toIntOrNull() ?: 0) + 1
        AuvelSettings.set("data.artistPlays.$artistKey", artistPlays.toString())
        AuvelSettings.set("data.artistDay.$artistKey", "$artistPlays:$now")
        if (str("data.firstPlay.$trackId").isEmpty()) {
            AuvelSettings.set("data.firstPlay.$trackId", now.toString())
        }
        val cal = Calendar.getInstance()
        val dateKey = "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}"
        if (str("data.firstSongDate") != dateKey) {
            AuvelSettings.set("data.firstSongDate", dateKey)
            AuvelSettings.set("data.firstSongToday", "${song.title} — ${song.artist}")
        }

        val profile = if (bool("misc.family_profiles")) {
            str("misc.active_profile", "Me")
        } else {
            "Me"
        }
        val history = (str("data.history").split("\n").filter { it.isNotBlank() } +
            "$now|$trackId|${song.title}|${song.artist}|$profile").takeLast(400)
        AuvelSettings.set("data.history", history.joinToString("\n"))
        if (plays in listOf(50, 100, 250) && bool("misc.milestone_cards", true)) {
            toast("${song.title} — $plays plays 🎵")
            AuvelSettings.set("data.milestone.$trackId", plays.toString())
        }

        if (bool("misc.gentle_budget")) {
            val budgetMin = float("misc.daily_budget_min", 180f)
            if (sessionPlayedMs / 60_000f >= budgetMin && budgetNudgedDate != dateKey) {
                budgetNudgedDate = dateKey
                toast("Listening budget reached — one soft nudge, no guilt")
            }
        }
        if (bool("appearance.deep_haptics", true)) {
            runCatching {
                val vibrator = appContext?.getSystemService(Context.VIBRATOR_SERVICE)
                    as? android.os.Vibrator
                vibrator?.vibrate(
                    android.os.VibrationEffect.createOneShot(
                        18, android.os.VibrationEffect.DEFAULT_AMPLITUDE,
                    ),
                )
            }
        }

        val totalPlays = AuvelSettings.snapshot().entries
            .filter { it.key.startsWith("data.plays.") }
            .sumOf { it.value.toIntOrNull() ?: 0 }
        batchedSet("data.totalPlays", totalPlays.toString())
        batchedSet(
            "data.unlockedThemes",
            listOf(50, 200, 500, 1000).count { totalPlays >= it }.toString(),
        )

        if (bool("playback.one_song_break") && oneSongArmedTrack == null) {
            oneSongArmedTrack = trackId
        }

        if (bool("playback.step_down_ladder")) {
            appContext?.let { ctx ->
                val manager = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                manager?.let {
                    val vol = it.getStreamVolume(AudioManager.STREAM_MUSIC)
                    if (vol > 1) it.setStreamVolume(AudioManager.STREAM_MUSIC, vol - 1, 0)
                }
            }
        }
    }

    private fun enforceVolumeCaps(context: Context, player: ExoPlayer, now: Long) {
        if (!player.isPlaying) return
        val manager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val max = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        if (max <= 0) return
        var capFraction = 1f
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (bool("playback.night_dynamics_soft") && (hour >= 23 || hour < 6)) {
            capFraction = minOf(capFraction, 0.55f)
        }
        if (bool("content.devotional_morning") && hour in 4..9) {
            capFraction = minOf(capFraction, 0.6f)
        }

        if (bool("content.focus_lock") || bool("content.mock_test_day") ||
            bool("playback.pomodoro")
        ) {
            capFraction = minOf(capFraction, float("playback.study_volume_ceiling", 60f) / 100f)
        }
        if (bool("playback.passenger_mode")) {
            capFraction = minOf(
                capFraction,
                float("playback.shared_speaker_cap", 70f) / 100f,
            )
        }
        if (bool("playback.auto_one_bud") || bool("playback.one_bud_mono")) {
            capFraction = minOf(capFraction, 0.7f)
        }
        if (capFraction >= 1f) return
        val cap = (max * capFraction).toInt().coerceAtLeast(1)
        val current = manager.getStreamVolume(AudioManager.STREAM_MUSIC)
        if (current > cap) manager.setStreamVolume(AudioManager.STREAM_MUSIC, cap, 0)
    }

    private fun enforceQueueRules(player: ExoPlayer) {
        val count = player.mediaItemCount
        if (count <= 1) return
        val signature = (0 until count).joinToString(",") { player.getMediaItemAt(it).mediaId } +
            "@" + player.currentMediaItemIndex
        if (signature == lastQueueSignature) return
        lastQueueSignature = signature
        val current = player.currentMediaItemIndex

        if (bool("playback.album_in_order") && QueueShuffle.enabled.value) {
            QueueShuffle.setEnabled(false)
        }

        if (bool("playback.queue_duplicate_guard", true)) {
            val seen = HashSet<String>()
            seen += player.currentMediaItem?.mediaId ?: ""
            for (index in count - 1 downTo current + 1) {
                val id = player.getMediaItemAt(index).mediaId
                if (!seen.add(id)) player.removeMediaItem(index)
            }
        }

        if (bool("playback.queue_smart_shuffle", true) && QueueShuffle.enabled.value) {
            reorderUpcoming(player) { songs ->
                val byArtist = songs.groupBy { it.artist.lowercase() }
                    .values.map { it.toMutableList() }.toMutableList()
                val out = mutableListOf<Song>()
                var lastArtist = player.currentMediaItem?.toSong()?.artist?.lowercase()
                while (byArtist.any { it.isNotEmpty() }) {
                    val pick = byArtist.filter { it.isNotEmpty() }
                        .maxByOrNull { group ->
                            group.size * 2 - if (group.first().artist.lowercase() == lastArtist) 100 else 0
                        } ?: break
                    val song = pick.removeAt(0)
                    out += song
                    lastArtist = song.artist.lowercase()
                }
                out
            }
        }

        val arc = str("playback.energy_arc_sort", "Off")
        if (arc != "Off") {
            reorderUpcoming(player) { songs ->
                val sorted = songs.sortedBy { playCount(it.videoId) }
                if (arc == "Calm to hype") sorted else sorted.reversed()
            }
        }

        if (bool("playback.locked_shuffle_seed")) {
            val order = (current + 1 until player.mediaItemCount)
                .joinToString(",") { player.getMediaItemAt(it).mediaId }
            if (order.isNotBlank()) AuvelSettings.set("data.lockedShuffle", order)
        }

        if (bool("playback.queue_undo_history", true)) {
            val snapshot = (0 until player.mediaItemCount)
                .joinToString(",") { player.getMediaItemAt(it).mediaId }
            val history = (str("data.queueHistory").split("\n").filter { it.isNotBlank() } +
                snapshot).distinct().takeLast(5)
            AuvelSettings.set("data.queueHistory", history.joinToString("\n"))
        }
    }

    private fun reorderUpcoming(player: ExoPlayer, transform: (List<Song>) -> List<Song>) {
        val current = player.currentMediaItemIndex
        val upcoming = (current + 1 until player.mediaItemCount)
            .map { player.getMediaItemAt(it).toSong() }
        if (upcoming.size < 3) return
        val reordered = transform(upcoming)
        if (reordered.map { it.videoId } == upcoming.map { it.videoId }) return

        val working = upcoming.map { it.videoId }.toMutableList()
        reordered.forEachIndexed { offset, song ->
            val from = working.indexOf(song.videoId)
            if (from >= 0 && from != offset) {
                player.moveMediaItem(current + 1 + from, current + 1 + offset)
                working.removeAt(from)
                working.add(offset, song.videoId)
            }
        }
    }

    private fun enforceTimers(player: ExoPlayer, song: Song?, trackId: String?, now: Long) {

        val gapSec = float("playback.breathing_gap", 0f)
        if (gapSec > 0f && player.isPlaying && player.duration > 0) {
            val remaining = player.duration - player.currentPosition
            if (remaining in 1..700 && player.hasNextMediaItem()) {
                player.pause()
                gapPauseUntil = now + (gapSec * 1000).toLong()
            }
        }
        if (gapPauseUntil > 0 && now >= gapPauseUntil) {
            gapPauseUntil = 0
            if (player.hasNextMediaItem()) player.seekToNextMediaItem()
            player.play()
        }

        if (bool("playback.one_song_break") && oneSongArmedTrack != null &&
            trackId != oneSongArmedTrack
        ) {
            oneSongArmedTrack = null
            AuvelSettings.setBool("playback.one_song_break", false)
            player.pause()
            toast("One song done — back to revision 📚")
        }

        if (bool("playback.pomodoro")) {
            if (pomodoroPhaseEnd == 0L) {
                pomodoroFocus = true
                pomodoroPhaseEnd = now + 25 * 60_000L
                if (!player.isPlaying) player.play()
            } else if (now >= pomodoroPhaseEnd) {
                pomodoroFocus = !pomodoroFocus
                pomodoroPhaseEnd = now + if (pomodoroFocus) 25 * 60_000L else 5 * 60_000L
                if (pomodoroFocus) player.play() else player.pause()
                toast(if (pomodoroFocus) "Focus block — music on" else "Break — music paused")
            }
        } else {
            pomodoroPhaseEnd = 0L
        }

        if (bool("playback.no_autoplay_after_sleep", true) &&
            SleepTimer.deadline.value == null && !player.isPlaying &&
            lastTrackId != null && sleepParkedUntil < now &&
            bool("data.sleepFired")
        ) {
            sleepParkedUntil = now + 6 * 3_600_000L
            AuvelSettings.setBool("data.sleepFired", false)
            if (bool("misc.sleep_log", true) && song != null) {
                AuvelSettings.set(
                    "data.sleepLog",
                    "Fell asleep during ${song.title} — ${song.artist}",
                )
            }
        }
        if (SleepTimer.deadline.value != null) {
            AuvelSettings.setBool("data.sleepFired", true)
        }
    }

    private fun enforcePerformanceGuards(context: Context, now: Long) {

        val battery = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val level = battery?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        val tier = AppSettings.performanceTier.value
        if (bool("performance.smart_guardrails", true) && !bool("hidden.beast_lock")) {
            val threshold = float("performance.low_battery_stepdown", 20f).toInt()
            if (level in 1..threshold &&
                (tier == PerformanceTier.BEAST || tier == PerformanceTier.FULL_GLASS)
            ) {
                AppSettings.setPerformanceTier(PerformanceTier.BALANCED)
                toast("Battery $level% — stepped down to Balanced")
            }
            if (bool("performance.never_beast_low", true) && level in 1..15 &&
                tier == PerformanceTier.BEAST
            ) {
                AppSettings.setPerformanceTier(PerformanceTier.EVERLASTING)
            }
        }
        if (bool("performance.thermal_guard", true)) {
            val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            val status = if (android.os.Build.VERSION.SDK_INT >= 29) {
                power?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE
            } else {
                PowerManager.THERMAL_STATUS_NONE
            }
            val step = when {
                status >= PowerManager.THERMAL_STATUS_SEVERE -> 2
                status >= PowerManager.THERMAL_STATUS_MODERATE -> 1
                else -> 0
            }
            if (step > thermalStep && !bool("hidden.beast_lock")) {
                thermalStep = step
                if (tier == PerformanceTier.BEAST || tier == PerformanceTier.FULL_GLASS) {
                    AppSettings.setPerformanceTier(PerformanceTier.BALANCED)
                    toast("Phone heating — effects stepped down, music continues")
                }
            } else if (step < thermalStep) {
                thermalStep = step
            }
        }

        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        batchedSet("data.screenOn", (power?.isInteractive ?: true).toString())
    }

    private fun introOutro(player: ExoPlayer, trackId: String?) {
        if (!bool("playback.intro_outro_trim") || trackId == null || !player.isPlaying) return
        val intro = str("data.intro.$trackId").toLongOrNull() ?: 0L
        val outro = str("data.outro.$trackId").toLongOrNull() ?: 0L
        if (intro > 0 && player.currentPosition < intro - 500 &&
            System.currentTimeMillis() - lastTrackStartedAt < 3_000
        ) {
            player.seekTo(intro)
        }
        if (outro > 0 && player.currentPosition >= outro && player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
        }
    }

    private var lastAutosaveAt = 0L
    private var lastAutosaveQueue = ""

    private fun autosaveState(player: ExoPlayer, song: Song?, trackId: String?) {
        if (!bool("playback.state_autosave", true) || trackId == null) return

        val now = System.currentTimeMillis()
        val signature = "${player.mediaItemCount}:${player.currentMediaItemIndex}:$trackId"
        if (signature != lastAutosaveQueue) {
            lastAutosaveQueue = signature
            val ids = (0 until player.mediaItemCount)
                .joinToString(",") { player.getMediaItemAt(it).mediaId }
            AuvelSettings.set("data.savedQueue", ids)
            AuvelSettings.set("data.savedIndex", player.currentMediaItemIndex.toString())
            if (song != null) {
                AuvelSettings.set("data.nowPlaying", "${song.title}|${song.artist}|$trackId")
            }
            lastAutosaveAt = now
        } else if (now - lastAutosaveAt >= 5_000L) {
            lastAutosaveAt = now
            AuvelSettings.set(
                "data.savedPositionSec",
                (player.currentPosition / 1000).toString(),
            )
        }
    }

    private var lastDataWarnDate = ""
    private var idleSince = 0L
    private var mixtapeDoneDate = ""

    private fun enforceStorageAndData(context: Context, player: ExoPlayer, now: Long) {

        if (bool("storage.budget_warn_80", true)) {
            val packGb = float("storage.recharge_pack_gb", 1.5f)
            val uid = context.applicationInfo.uid
            val bytes = android.net.TrafficStats.getUidRxBytes(uid) +
                android.net.TrafficStats.getUidTxBytes(uid)
            val cal = Calendar.getInstance()
            val dateKey = "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}"
            if (bytes > 0 && packGb > 0 && lastDataWarnDate != dateKey) {
                val usedGb = bytes / 1_073_741_824.0
                if (usedGb >= packGb * 30 * 0.8) {
                    lastDataWarnDate = dateKey
                    toast("Data budget 80% used this cycle")
                }
            }
        }

        if (bool("performance.idle_reaper")) {
            if (!player.isPlaying) {
                if (idleSince == 0L) idleSince = now
                if (now - idleSince > 5 * 60_000L) {
                    idleSince = now
                    AuvelSettings.set("data.lastIdleReap", now.toString())
                    runCatching { System.gc() }
                }
            } else {
                idleSince = 0L
            }
        }

        if (bool("storage.auto_mixtape_wifi") && !bool("performance.gaming_profile") &&
            !(bool("performance.metadata_data_saver") && AppSettings.meteredConnection.value == true)
        ) {
            val cal = Calendar.getInstance()
            val dateKey = "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}"
            val battery = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            val metered = AppSettings.meteredConnection.value
            if (mixtapeDoneDate != dateKey && battery?.isCharging == true && metered != true) {
                mixtapeDoneDate = dateKey
                val topIds = AuvelSettings.snapshot().entries
                    .filter { it.key.startsWith("data.plays.") }
                    .sortedByDescending { it.value.toIntOrNull() ?: 0 }
                    .take(10)
                    .map { it.key.removePrefix("data.plays.") }
                topIds.forEach { id ->
                    val title = str("data.title.$id")
                    if (title.isNotBlank()) {
                        com.music.bitchord.download.Downloads.enqueue(
                            context,
                            Song(
                                videoId = id,
                                title = title,
                                artist = str("data.artistOf.$id"),
                                thumbnailUrl = null,
                            ),
                            from = "auvel-mixtape",
                        )
                    }
                }
            }
        }

        if (bool("storage.night_window")) {
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val start = float("storage.night_start", 0f).toInt()
            val end = float("storage.night_end", 6f).toInt()
            val inside = if (start <= end) hour in start until end
            else hour >= start || hour < end
            AuvelSettings.setBool("data.nightWindowOpen", inside)
        }

        if (bool("local.folder_watch") && now % 60_000L < 500L) {
            runCatching {
                val cursor = context.contentResolver.query(
                    android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    arrayOf(android.provider.MediaStore.Audio.Media._ID),
                    null, null, null,
                )
                cursor?.use {
                    AuvelSettings.set("data.localSongCount", it.count.toString())
                }
            }
        }
    }

    private fun maintenance() {
        val context = appContext ?: return
        lastMaintenanceAt = System.currentTimeMillis()
        maintenanceWiring(context)

        if (bool("backup.scheduled_wifi_charging")) {
            val last = str("backup.last_export_at").toLongOrNull() ?: 0L
            val week = 7 * 86_400_000L
            val battery = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            val charging = battery?.isCharging ?: false
            if (charging && System.currentTimeMillis() - last > week) {
                val dir = java.io.File(context.filesDir, "auvel-backups").apply { mkdirs() }
                java.io.File(dir, "auto-${System.currentTimeMillis()}.json")
                    .writeText(AuvelSettings.exportJson())
                AuvelSettings.set(
                    "backup.last_export_at",
                    System.currentTimeMillis().toString(),
                )
            }
        }

        if (bool("backup.freshness_nudge", true)) {
            val last = str("backup.last_export_at").toLongOrNull() ?: 0L
            AuvelSettings.setBool(
                "data.backupStale",
                System.currentTimeMillis() - last > 30 * 86_400_000L,
            )
        }
    }

    private fun batchedSet(key: String, value: String) {
        if (!bool("performance.settings_write_batching", true)) {
            AuvelSettings.set(key, value)
            return
        }
        if (AuvelSettings.string(key) != value) batchedWrites[key] = value
    }

    private fun flushBatchedWrites(now: Long) {
        if (batchedWrites.isEmpty() || now - lastBatchFlushAt < 4_000L) return
        lastBatchFlushAt = now
        val pending = batchedWrites.toMap()
        batchedWrites.clear()
        pending.forEach { (key, value) -> AuvelSettings.set(key, value) }
    }

    fun requestDownload(context: Context, song: Song, manual: Boolean = false) {
        if (appContext == null) appContext = context.applicationContext
        val gated = bool("performance.single_download_thermal", true) ||
            bool("performance.network_coalescing", true) ||
            bool("performance.gaming_profile")
        if (!gated || manual && !bool("performance.gaming_profile")) {
            com.music.bitchord.download.Downloads.enqueue(context, song, from = "auvel")
            return
        }
        if (pendingDownloads.none { it.videoId == song.videoId }) {
            pendingDownloads.addLast(song)
        }
        batchedSet("data.pendingDownloads", pendingDownloads.size.toString())
    }

    fun pendingDownloadCount(): Int = pendingDownloads.size

    fun armClosingSong(trackId: String) {
        closingArmedTrack = trackId
    }

    private fun thermalSevere(context: Context): Boolean {
        if (android.os.Build.VERSION.SDK_INT < 29) return false
        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        return (power?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE) >=
            PowerManager.THERMAL_STATUS_SEVERE
    }

    private fun enforceWiringTick(
        context: Context,
        player: ExoPlayer,
        trackId: String?,
        now: Long,
    ) {

        val remaining = SleepTimer.remainingMs()
        fadeGain = if (bool("playback.sleep_fade_out", true) && remaining != null &&
            remaining < 30_000L
        ) {
            curveShape(remaining / 30_000f).coerceAtLeast(0.02f)
        } else {
            1f
        }

        if (player.isPlaying) pausedSince = 0L
        else if (pausedSince == 0L) pausedSince = now

        if (bool("performance.wakelock_audit", true) && now - lastWakelockAuditAt > 60_000L) {
            lastWakelockAuditAt = now
            val pausedMin = if (pausedSince > 0) (now - pausedSince) / 60_000L else 0L
            batchedSet(
                "data.wakelockAudit",
                "engine holds none · playing=${player.isPlaying} · paused ${pausedMin}m",
            )
        }

        if (bool("performance.memory_ladder") && now - lastMemoryCheckAt > 30_000L) {
            lastMemoryCheckAt = now
            runCatching {
                val manager = context.getSystemService(Context.ACTIVITY_SERVICE)
                    as? android.app.ActivityManager
                val info = android.app.ActivityManager.MemoryInfo()
                manager?.getMemoryInfo(info)
                val freeFraction = if (info.totalMem > 0) {
                    info.availMem.toFloat() / info.totalMem
                } else {
                    1f
                }
                val step = when {
                    info.lowMemory || freeFraction < 0.08f -> 2
                    freeFraction < 0.16f -> 1
                    else -> 0
                }
                batchedSet("data.memoryStep", step.toString())
                if (step == 2 && now - lastGcAt > 300_000L) {
                    lastGcAt = now
                    pendingDownloads.clear()
                    System.gc()
                }
            }
        }

        if (bool("storage.corrupt_quarantine", true)) {
            val failed = com.music.bitchord.download.Downloads.active.value.entries
                .filter { it.value is com.music.bitchord.download.DownloadState.Failed }
                .map { it.key }
            if (failed.isNotEmpty()) {
                val known = str("data.quarantine").split(",").filter { it.isNotBlank() }
                val merged = (known + failed).distinct().takeLast(50)
                if (merged != known) AuvelSettings.set("data.quarantine", merged.joinToString(","))
            }
        }

        flushPendingDownloads(context, now)
    }

    private fun flushPendingDownloads(context: Context, now: Long) {
        if (pendingDownloads.isEmpty()) return
        if (bool("performance.gaming_profile")) return

        if (bool("performance.network_coalescing", true) && !downloadFlushArmed) return

        if (bool("performance.single_download_thermal", true) && thermalSevere(context)) return

        val capMb = float("storage.mini_library_mb", 400f)
        val savedCount = com.music.bitchord.download.Downloads.saved.value.size
        if (capMb > 0 && savedCount * 4f >= capMb) return
        val next = pendingDownloads.removeFirst()
        downloadFlushArmed = false
        batchedSet("data.pendingDownloads", pendingDownloads.size.toString())
        com.music.bitchord.download.Downloads.enqueue(context, next, from = "auvel-queue")
    }

    private fun maintenanceWiring(context: Context) {
        val now = System.currentTimeMillis()
        val snapshot = AuvelSettings.snapshot()

        runCatching {
            val version = context.packageManager
                .getPackageInfo(context.packageName, 0).longVersionCode
            val lastVersion = str("data.lastVersionCode").toLongOrNull()
            if (lastVersion != null && lastVersion != version &&
                bool("backup.pre_update_snapshot", true)
            ) {
                val dir = java.io.File(context.filesDir, "auvel-backups").apply { mkdirs() }
                java.io.File(dir, "pre-update-$lastVersion-$now.json")
                    .writeText(AuvelSettings.exportJson())
                AuvelSettings.set("data.preUpdateSnapshotAt", now.toString())
                toast("New build — settings snapshot saved")
            }
            AuvelSettings.set("data.lastVersionCode", version.toString())
        }

        runCatching {
            val bytes = dirSize(context.filesDir) +
                (context.getExternalFilesDir(null)?.let { dirSize(it) } ?: 0L)
            val usedGb = bytes / 1_073_741_824.0
            AuvelSettings.set("data.storageUsedGb", String.format(java.util.Locale.US, "%.2f", usedGb))
            val budget = float("storage.download_budget_gb", 16f)
            AuvelSettings.setBool("data.overDownloadBudget", budget > 0 && usedGb > budget)
        }

        if (bool("storage.download_repair")) {
            val battery = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            if (battery?.isCharging == true && AppSettings.meteredConnection.value != true) {
                val missing = com.music.bitchord.download.Downloads.saved.value.entries
                    .filter { (_, uri) ->
                        uri.startsWith("file://") &&
                            !java.io.File(uri.removePrefix("file://")).exists()
                    }
                    .map { it.key }
                AuvelSettings.set("data.repairList", missing.joinToString(","))
            }
        }

        if (bool("storage.archive_rarely_played")) {
            val sixMonths = now - 182L * 86_400_000L
            val candidates = snapshot.entries
                .filter { it.key.startsWith("data.lastPlayed.") }
                .mapNotNull { (key, value) ->
                    val id = key.removePrefix("data.lastPlayed.")
                    val at = value.toLongOrNull() ?: return@mapNotNull null
                    if (at < sixMonths && !bool("data.archived.$id")) id else null
                }
            AuvelSettings.set("data.archiveCandidates", candidates.joinToString(","))
        }

        if (bool("local.local_lyrics_files") || bool("local.local_artwork_fix") ||
            bool("local.network_library") || bool("local.usb_otg_library")
        ) {
            runCatching {
                if (bool("local.local_lyrics_files")) {
                    val cursor = context.contentResolver.query(
                        android.provider.MediaStore.Files.getContentUri("external"),
                        arrayOf(android.provider.MediaStore.Files.FileColumns._ID),
                        "${android.provider.MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?",
                        arrayOf("%.lrc"),
                        null,
                    )
                    cursor?.use { AuvelSettings.set("data.lrcCount", it.count.toString()) }
                }
                if (bool("local.local_artwork_fix")) {
                    val cursor = context.contentResolver.query(
                        android.provider.MediaStore.Audio.Albums.EXTERNAL_CONTENT_URI,
                        arrayOf(android.provider.MediaStore.Audio.Albums.ALBUM_ART),
                        null, null, null,
                    )
                    cursor?.use {
                        var missing = 0
                        val artIndex = it.getColumnIndex(
                            android.provider.MediaStore.Audio.Albums.ALBUM_ART,
                        )
                        while (it.moveToNext()) {
                            if (artIndex < 0 || it.getString(artIndex).isNullOrBlank()) missing++
                        }
                        AuvelSettings.set("data.albumsMissingArt", missing.toString())
                        AuvelSettings.set("data.albumCount", it.count.toString())
                    }
                }
                if (bool("local.usb_otg_library")) {
                    val storage = context.getSystemService(Context.STORAGE_SERVICE)
                        as? android.os.storage.StorageManager
                    val removable = storage?.storageVolumes
                        ?.count { it.isRemovable && it.state == android.os.Environment.MEDIA_MOUNTED }
                        ?: 0
                    AuvelSettings.set("data.usbVolumes", removable.toString())
                }
            }
        }
    }

    private fun dirSize(dir: java.io.File): Long {
        var total = 0L
        var visited = 0
        val stack = ArrayDeque<java.io.File>()
        stack.addLast(dir)
        while (stack.isNotEmpty() && visited < 20_000) {
            val file = stack.removeLast()
            visited++
            if (file.isDirectory) {
                file.listFiles()?.forEach { stack.addLast(it) }
            } else {
                total += file.length()
            }
        }
        return total
    }

    private fun toast(message: String) {
        val context = appContext ?: return
        CoroutineScope(Dispatchers.Main).launch {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    fun sessionMinutes(): Long = sessionPlayedMs / 60_000L
    fun sessionStartedAt(): Long = sessionStartedAt
    fun absDiff(a: Float, b: Float): Float = abs(a - b)
}
