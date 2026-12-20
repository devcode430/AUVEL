package com.music.bitchord.ui.components

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import com.music.bitchord.data.auvel.AuvelSettings
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.performance.PerformanceTier
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.playback.AuvelEngine
import com.music.bitchord.playback.SleepTimer
import com.music.bitchord.playback.toMediaItem
import com.music.bitchord.ui.theme.rememberArtworkPalette
import com.music.bitchord.ui.theme.rememberArtworkTopBandLuminance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import kotlin.math.abs

private var safeModeChecked = false

private data class HistEntry(
    val at: Long,
    val id: String,
    val title: String,
    val artist: String,
    val profile: String,
)

private fun parseHistory(raw: String): List<HistEntry> =
    raw.split("\n").filter { it.isNotBlank() }.mapNotNull { line ->
        val parts = line.split("|")
        val at = parts.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
        HistEntry(
            at = at,
            id = parts.getOrElse(1) { "" },
            title = parts.getOrElse(2) { "" },
            artist = parts.getOrElse(3) { "" },
            profile = parts.getOrElse(4) { "Me" },
        )
    }

private fun topSongs(snapshot: Map<String, String>, limit: Int): List<Pair<Song, Int>> =
    snapshot.entries
        .filter { it.key.startsWith("data.plays.") }
        .map { it.key.removePrefix("data.plays.") to (it.value.toIntOrNull() ?: 0) }
        .sortedByDescending { it.second }
        .take(limit)
        .map { (id, plays) ->
            Song(
                videoId = id,
                title = snapshot["data.title.$id"] ?: id,
                artist = snapshot["data.artistOf.$id"] ?: "",
                thumbnailUrl = null,
            ) to plays
        }

private fun seasonColor(choice: String): Color {
    val month = Calendar.getInstance().get(Calendar.MONTH) + 1
    val season = when (choice) {
        "Summer", "Monsoon", "Winter" -> choice
        else -> when (month) {
            in 3..6 -> "Summer"
            in 7..9 -> "Monsoon"
            else -> "Winter"
        }
    }
    return when (season) {
        "Summer" -> Color(0xFFFFB020)
        "Monsoon" -> Color(0xFF2DD4BF)
        else -> Color(0xFF7DD3FC)
    }
}

private val colourblindSafe = listOf(
    Color(0xFF0072B2), Color(0xFFE69F00), Color(0xFF009E73),
    Color(0xFFF0E442), Color(0xFF56B4E9), Color(0xFFD55E00),
)

private val unlockablePalettes = listOf(
    Color(0xFF8B5CF6), Color(0xFF4ADE80), Color(0xFF38BDF8),
    Color(0xFFF472B6), Color(0xFFFBBF24),
)

@Composable
fun BoxScope.AuvelWiringOverlay(controller: Player?) {
    val context = LocalContext.current
    val values by AuvelSettings.values.collectAsStateWithLifecycle()
    val data by AuvelSettings.dataValues.collectAsStateWithLifecycle()
    val tier by AppSettings.performanceTier.collectAsStateWithLifecycle()
    fun on(key: String, default: Boolean = false) =
        values[key]?.toBooleanStrictOrNull() ?: default
    fun choice(key: String, default: String) = values[key] ?: default
    fun slider(key: String, default: Float) = values[key]?.toFloatOrNull() ?: default

    val nowPlaying = data["data.nowPlaying"] ?: ""
    val nowParts = nowPlaying.split("|")
    val nowTitle = nowParts.getOrElse(0) { "" }
    val nowArtist = nowParts.getOrElse(1) { "" }
    val nowId = nowParts.getOrElse(2) { "" }
    val screenOn = data["data.screenOn"] != "false"
    val safeMode = data["data.safeMode"] == "true"
    val reduceMotion = on("performance.reduce_motion")
    val flashCap = on("performance.flash_cap", true)
    val calm = on("misc.results_day_calm")
    val gaming = on("performance.gaming_profile")
    val visualTier = data["data.visualTier"] ?: "Balanced"
    val showpiece = tier == PerformanceTier.FULL_GLASS || tier == PerformanceTier.BEAST ||
        visualTier != "Balanced" ||
        (on("performance.auto_screen_on_beast") && screenOn)
    val ambientOff = safeMode || gaming ||
        (!screenOn && on("performance.auto_screen_off", true))

    LaunchedEffect(Unit) {
        if (!safeModeChecked && AuvelSettings.bool("performance.safe_mode_launch", true)) {
            safeModeChecked = true
            val prevClean = AuvelSettings.bool("data.launchClean", true)
            val strikes = if (prevClean) {
                0
            } else {
                (AuvelSettings.string("data.launchStrikes").toIntOrNull() ?: 0) + 1
            }
            AuvelSettings.set("data.launchStrikes", strikes.toString())
            AuvelSettings.setBool("data.launchClean", false)
            if (strikes >= 2) AuvelSettings.setBool("data.safeMode", true)
            delay(10_000)
            AuvelSettings.setBool("data.launchClean", true)
            AuvelSettings.set("data.launchStrikes", "0")
        }
    }

    val artworkUrl = remember(nowId) {
        controller?.currentMediaItem?.mediaMetadata?.artworkUri?.toString()
    }
    val wantArtwork = on("appearance.mood_colour") ||
        choice("appearance.accent_source", "Artwork") == "Artwork" ||
        on("appearance.brightness_frost", true) || on("appearance.contrast_scrim", true) ||
        on("appearance.artwork_frame") || on("appearance.vinyl_spin")
    val palette = rememberArtworkPalette(if (wantArtwork) artworkUrl else null)
    val artworkLuminance = rememberArtworkTopBandLuminance(
        if (wantArtwork) artworkUrl else null,
    )

    LaunchedEffect(nowId, palette.accent) {
        if (nowId.isNotBlank() && on("performance.artwork_colour_cache", true)) {
            AuvelSettings.set("data.colour.$nowId", palette.accent.toArgb().toString())
        }
    }
    val cachedAccent = remember(nowId) {
        AuvelSettings.string("data.colour.$nowId").toIntOrNull()?.let { Color(it) }
    }
    val seasonChoice = choice("appearance.bhopal_season", "Auto")
    val unlockedCount = (data["data.unlockedThemes"]?.toIntOrNull() ?: 0)
        .coerceIn(0, unlockablePalettes.size - 1)
    val themeIndex = (data["data.themeIndex"]?.toIntOrNull() ?: 0)
        .coerceIn(0, unlockedCount)
    var accent = when {
        on("appearance.unlockable_themes") && themeIndex > 0 ->
            unlockablePalettes[themeIndex]
        on("appearance.mood_colour") -> palette.accent
        else -> when (choice("appearance.accent_source", "Artwork")) {
            "Crimson" -> Color(0xFFE11D63)
            "Season" -> seasonColor(seasonChoice)
            "Fixed violet" -> Color(0xFF8B5CF6)
            else -> cachedAccent ?: palette.accent
        }
    }
    if (seasonChoice != "Off" && choice("appearance.accent_source", "Artwork") == "Season") {
        accent = seasonColor(seasonChoice)
    }
    if (on("appearance.colourblind_palettes")) {
        accent = colourblindSafe.minByOrNull {
            abs(it.red - accent.red) + abs(it.green - accent.green) + abs(it.blue - accent.blue)
        } ?: accent
    }
    val animatedAccent by animateColorAsState(
        targetValue = accent,
        animationSpec = if (on("appearance.player_theme_morph", true) && !reduceMotion) {
            tween(600)
        } else {
            snap()
        },
        label = "auvelAccent",
    )
    val fontFamily = if (on("appearance.custom_font_icon")) {
        FontFamily.Monospace
    } else {
        FontFamily.Default
    }

    val oledBlack = true
    val frosted = on("appearance.frosted_queue", true)
    val panelBg = if (oledBlack) {
        Color.Black
    } else if (frosted) {
        Color.Black.copy(alpha = 0.72f)
    } else {
        Color(0xFF121218)
    }

    val needsPoll = on("appearance.end_credits") || on("appearance.seek_comet") ||
        on("appearance.focus_lyrics", true) || on("appearance.live_lyrics_glow") ||
        on("playback.sleep_fade_glow") || on("playback.seek_haptics", true) ||
        on("playback.double_tap_seek_undo", true) || on("appearance.vinyl_spin") ||
        on("appearance.giant_player")
    var posMs by remember { mutableStateOf(0L) }
    var durMs by remember { mutableStateOf(0L) }
    var playing by remember { mutableStateOf(false) }
    var sleepRemaining by remember { mutableStateOf<Long?>(null) }
    var undoSeek by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    var undoAction by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    LaunchedEffect(needsPoll, controller) {
        if (!needsPoll) return@LaunchedEffect
        var lastPos = -1L
        var lastTrack = ""
        var lastLandmark = -1L
        while (true) {
            val c = controller
            if (c != null) {
                val pos = c.currentPosition.coerceAtLeast(0)
                val track = c.currentMediaItem?.mediaId ?: ""

                if ((on("playback.double_tap_seek_undo", true) ||
                        on("misc.universal_undo", true)) &&
                    track == lastTrack && lastPos >= 0 && abs(pos - lastPos) > 12_000
                ) {
                    undoSeek = lastPos to (System.currentTimeMillis() + 5_000)
                }

                if (on("playback.seek_haptics", true) && track == lastTrack && lastPos >= 0) {
                    val landmark = pos / 10_000
                    val scrubbing = abs(pos - lastPos) > 1_500
                    if (scrubbing && landmark != lastLandmark) {
                        lastLandmark = landmark
                        val chorus = durMs > 0 && pos in (durMs / 2 - 5_000)..(durMs / 2 + 5_000)
                        vibrate(context, if (chorus) 26 else 10)
                    }
                }
                lastPos = pos
                lastTrack = track

                if (on("appearance.end_credits") || on("appearance.seek_comet")) {
                    posMs = pos
                }
                durMs = c.duration.coerceAtLeast(0)
                playing = c.isPlaying
            }
            if (on("playback.sleep_fade_glow")) {
                sleepRemaining = SleepTimer.remainingMs()
            }
            val expiry = undoSeek?.second
            if (expiry != null && System.currentTimeMillis() > expiry) undoSeek = null
            delay(400)
        }
    }

    val glassBudget = (slider("performance.glass_budget", 4f).toInt() -
        (data["data.memoryStep"]?.toIntOrNull() ?: 0)).coerceAtLeast(1)
    var layerIndex = 0
    fun layer(enabled: Boolean): Boolean {
        if (!enabled || ambientOff) return false
        layerIndex++
        return layerIndex <= glassBudget + 4
    }

    if (layer(on("appearance.mood_colour") && !oledBlack)) {
        Box(Modifier.fillMaxSize().background(animatedAccent.copy(alpha = 0.08f)))
    }
    if (layer(seasonChoice != "Off" && !oledBlack)) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(seasonColor(seasonChoice).copy(alpha = 0.07f), Color.Transparent),
                ),
            ),
        )
    }
    if (layer(on("appearance.brightness_frost", true) && !oledBlack)) {
        val lum = artworkLuminance ?: animatedAccent.luminance()
        val frost = if (lum > 0.5f) Color.White else Color.Black
        Box(
            Modifier.fillMaxSize()
                .background(frost.copy(alpha = (0.03f + abs(lum - 0.5f) * 0.10f))),
        )
    }
    if (layer(on("appearance.contrast_scrim", true))) {
        val lum = artworkLuminance ?: 0.3f
        val alpha = (0.08f + lum * 0.16f).coerceIn(0.08f, 0.24f)
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(
                        Color.Black.copy(alpha = alpha),
                        Color.Transparent,
                        Color.Transparent,
                        Color.Black.copy(alpha = alpha),
                    ),
                ),
            ),
        )
    }

    if (layer((on("appearance.focus_lyrics", true) || on("appearance.live_lyrics_glow")) && playing)) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().weight(0.32f).background(Color.Black.copy(alpha = 0.10f)))
            Box(Modifier.fillMaxWidth().weight(0.36f))
            Box(Modifier.fillMaxWidth().weight(0.32f).background(Color.Black.copy(alpha = 0.10f)))
        }
        if (on("appearance.live_lyrics_glow") && !oledBlack) {
            val transition = rememberInfiniteTransition(label = "lyricsGlow")

            val glow = transition.animateFloat(
                initialValue = 0.18f,
                targetValue = if (flashCap) 0.38f else 0.55f,
                animationSpec = infiniteRepeatable(
                    tween(if (reduceMotion) 4000 else 1400, easing = LinearEasing),
                    RepeatMode.Reverse,
                ),
                label = "lyricsGlowAlpha",
            )
            Box(
                Modifier.align(Alignment.Center).fillMaxWidth().height(90.dp)
                    .drawBehind {

                        if (PlayerSheetGate.moving) return@drawBehind
                        drawRect(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    animatedAccent.copy(alpha = glow.value * 0.35f),
                                    Color.Transparent,
                                ),
                            ),
                        )
                    },
            )
        }
    }

    if (layer(on("playback.sleep_fade_glow") && !oledBlack)) {
        val remaining = sleepRemaining
        if (remaining != null && remaining < 120_000) {
            val alpha = (remaining / 120_000f).coerceIn(0f, 1f) * 0.16f
            Box(
                Modifier.fillMaxSize().background(
                    Brush.radialGradient(
                        listOf(Color(0xFFFFB86B).copy(alpha = alpha), Color.Transparent),
                    ),
                ),
            )
        }
    }

    var sweep by remember { mutableStateOf(0f) }
    var curtain by remember { mutableStateOf(1f) }
    LaunchedEffect(nowId) {
        if (nowId.isBlank() || reduceMotion || ambientOff) return@LaunchedEffect
        if (on("appearance.curtain_player") && showpiece) {
            curtain = 0f
            val start = System.currentTimeMillis()
            while (curtain < 1f) {
                curtain = ((System.currentTimeMillis() - start) / 650f).coerceIn(0f, 1f)
                delay(33)
            }
        }
        if (on("appearance.specular_sweep", true) &&
            !oledBlack) {
            sweep = 0f
            val start = System.currentTimeMillis()
            while (sweep < 1f) {
                sweep = ((System.currentTimeMillis() - start) / 700f).coerceIn(0f, 1f)
                delay(33)
            }
            sweep = 0f
        }
    }
    if (!ambientOff && sweep > 0f && sweep < 1f) {
        val cap = if (flashCap) 0.16f else 0.28f
        Canvas(Modifier.fillMaxSize()) {
            val x = size.width * (sweep * 1.4f - 0.2f)
            drawLine(
                brush = Brush.linearGradient(
                    listOf(Color.Transparent, Color.White.copy(alpha = cap), Color.Transparent),
                    start = Offset(x - 120f, 0f),
                    end = Offset(x + 120f, size.height),
                ),
                start = Offset(x - size.height * 0.25f, size.height),
                end = Offset(x + size.height * 0.25f, 0f),
                strokeWidth = 90f,
            )
        }
    }
    if (!ambientOff && curtain < 1f) {
        val fraction = ((1f - curtain) / 2f).coerceIn(0f, 0.5f)
        Box(
            Modifier.align(Alignment.CenterStart).fillMaxHeight()
                .fillMaxWidth(fraction).background(Color.Black.copy(alpha = 0.88f)),
        )
        Box(
            Modifier.align(Alignment.CenterEnd).fillMaxHeight()
                .fillMaxWidth(fraction).background(Color.Black.copy(alpha = 0.88f)),
        )
    }

    if (layer(on("appearance.seek_comet")) && durMs > 0) {
        val fraction = (posMs.toFloat() / durMs).coerceIn(0f, 1f)
        Canvas(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(14.dp)) {
            val x = size.width * fraction
            drawCircle(animatedAccent.copy(alpha = 0.35f), radius = 13f, center = Offset(x, 7f))
            drawCircle(Color.White, radius = 4.5f, center = Offset(x, 7f))
        }
    }

    if (layer(on("appearance.vinyl_spin") && showpiece) && artworkUrl != null) {
        val transition = rememberInfiniteTransition(label = "vinyl")

        val angle = transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                tween(
                    when {
                        reduceMotion -> 120_000
                        flashCap -> 24_000
                        else -> 12_000
                    },
                    easing = LinearEasing,
                ),
            ),
            label = "vinylAngle",
        )
        Box(
            Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = 150.dp)
                .size(76.dp).clip(CircleShape)
                .graphicsLayer {
                    rotationZ = if (playing && !PlayerSheetGate.moving) angle.value else 0f
                },
        ) {
            AsyncImage(artworkUrl, null, Modifier.fillMaxSize())
        }
    }

    if (layer(on("appearance.queue_filmstrip")) && controller != null) {
        val upcoming = remember(nowId, data["data.savedQueue"]) {
            queueTitles(controller, 6)
        }
        if (upcoming.isNotEmpty()) {
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .background(panelBg, RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                upcoming.forEachIndexed { index, title ->
                    Text(
                        title,
                        color = Color.White.copy(alpha = (1f - index * 0.15f).coerceAtLeast(0.3f)),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
            }
        }
    }

    if (on("appearance.end_credits") && durMs > 0 && durMs - posMs in 1..15_000 &&
        nowTitle.isNotBlank() && !ambientOff
    ) {
        Column(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 170.dp)
                .background(panelBg, RoundedCornerShape(14.dp))
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(nowTitle, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(nowArtist, color = animatedAccent, fontSize = 13.sp)
            Text(
                "plays ${AuvelSettings.string("data.plays.$nowId").ifBlank { "1" }} · AUVÉL",
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 11.sp,
            )
        }
    }

    if (on("appearance.giant_player") && !ambientOff) {
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 90.dp)
                .background(panelBg, RoundedCornerShape(20.dp))
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                nowTitle.ifBlank { "Nothing playing" },
                color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(nowArtist, color = animatedAccent, fontSize = 16.sp, maxLines = 1)
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                Text("⏮", fontSize = 52.sp, color = Color.White,
                    modifier = Modifier.clickable { controller?.seekToPreviousMediaItem() })
                Text(if (playing) "⏸" else "▶", fontSize = 64.sp, color = animatedAccent,
                    modifier = Modifier.clickable {
                        controller?.let { if (it.isPlaying) it.pause() else it.play() }
                    })
                Text("⏭", fontSize = 52.sp, color = Color.White,
                    modifier = Modifier.clickable { controller?.seekToNextMediaItem() })
            }
        }
    }

    var peekHeld by remember { mutableStateOf(false) }
    if (on("playback.hold_peek_queue")) {
        Box(
            Modifier.align(Alignment.CenterStart).fillMaxHeight().width(30.dp)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            peekHeld = true
                            tryAwaitRelease()
                            peekHeld = false
                        },
                    )
                },
        )
        if (peekHeld && controller != null) {
            val next = remember(nowId, peekHeld) { queueTitles(controller, 5) }
            Column(
                Modifier.align(Alignment.Center).width(280.dp)
                    .background(panelBg, RoundedCornerShape(16.dp)).padding(16.dp),
            ) {
                Text("Up next", color = animatedAccent, fontWeight = FontWeight.Bold)
                if (next.isEmpty()) {
                    Text("Queue is empty", color = Color.White.copy(alpha = 0.7f))
                }
                next.forEachIndexed { index, title ->
                    Text(
                        "${index + 1}. $title",
                        color = Color.White, fontSize = 14.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
    }

    var volumeIndicator by remember { mutableStateOf<Int?>(null) }
    if (on("playback.damped_edge_volume")) {
        Box(
            Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(34.dp)
                .pointerInput(Unit) {
                    var accumulated = 0f
                    detectDragGestures(
                        onDragEnd = { volumeIndicator = null },
                        onDragCancel = { volumeIndicator = null },
                    ) { change, drag ->
                        change.consume()
                        val tremor = AuvelSettings.bool("playback.tremor_filter", true)
                        val strength = AuvelSettings.float("playback.tremor_strength", 50f)
                        val deadZone = if (tremor) 2f + strength / 12f else 0f
                        if (abs(drag.y) < deadZone) return@detectDragGestures
                        accumulated += -drag.y
                        val stepPx = 46f + strength
                        if (abs(accumulated) >= stepPx) {
                            val steps = (accumulated / stepPx).toInt()
                            accumulated -= steps * stepPx
                            val manager = context.getSystemService(Context.AUDIO_SERVICE)
                                as? AudioManager
                            if (manager != null) {
                                val max = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                val current = manager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                val nextVol = (current + steps).coerceIn(0, max)
                                manager.setStreamVolume(AudioManager.STREAM_MUSIC, nextVol, 0)
                                volumeIndicator = if (max > 0) nextVol * 100 / max else 0
                                if (AuvelSettings.bool("playback.seek_haptics", true)) {
                                    vibrate(context, 8)
                                }
                            }
                        }
                    }
                },
        )
        volumeIndicator?.let { percent ->
            Text(
                "$percent%",
                color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.Center)
                    .background(panelBg, RoundedCornerShape(20.dp))
                    .padding(horizontal = 28.dp, vertical = 14.dp),
            )
        }
    }

    val undo = undoSeek
    if (undo != null || undoAction != null) {
        Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 210.dp)
                .background(panelBg, RoundedCornerShape(24.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                undoAction?.first ?: "Seeked",
                color = Color.White, fontSize = 14.sp,
            )
            Spacer(Modifier.width(14.dp))
            Text(
                "Undo",
                color = animatedAccent, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable {
                    if (undo != null) controller?.seekTo(undo.first)
                    undoAction?.second?.invoke()
                    undoSeek = null
                    undoAction = null
                },
            )
        }
    }

    val panelOpen = values["hidden.panel"]?.toBooleanStrictOrNull() ?: false
    val history = remember(data["data.history"]) { parseHistory(data["data.history"] ?: "") }
    val listeningDays = remember(history) {
        history.map {
            val cal = Calendar.getInstance().apply { timeInMillis = it.at }
            "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}"
        }.distinct().size
    }

    if (panelOpen) {
        val snapshot = remember(data["data.totalPlays"], data["data.history"], values) {
            AuvelSettings.snapshot()
        }
        val top = remember(snapshot) { topSongs(snapshot, 40) }
        val profile = if (on("misc.family_profiles")) {
            choice("misc.active_profile", "Me")
        } else {
            "Me"
        }
        val profileHistory = history.filter { it.profile == profile }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 76.dp)
                .heightIn(max = 560.dp)
                .background(panelBg, RoundedCornerShape(20.dp))
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "AUVÉL",
                    color = animatedAccent, fontSize = 17.sp,
                    fontWeight = FontWeight.Bold, fontFamily = fontFamily,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "Close",
                    color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp,
                    modifier = Modifier.clickable { AuvelSettings.setBool("hidden.panel", false) }.padding(6.dp),
                )
            }
            if (safeMode) {
                WiringCard("Safe mode", animatedAccent, fontFamily) {
                    Text(
                        "Two launches in a row didn't settle, so glass/animations " +
                            "are off. Music is untouched.",
                        color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp,
                    )
                    WiringChip("Exit safe mode", animatedAccent) {
                        AuvelSettings.setBool("data.safeMode", false)
                        AuvelSettings.set("data.launchStrikes", "0")
                    }
                }
            }

            WiringCard("Playback", animatedAccent, fontFamily) {
                Text(
                    nowTitle.ifBlank { "Nothing playing" } +
                        if (nowArtist.isNotBlank()) " — $nowArtist" else "",
                    color = Color.White, fontSize = 14.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (on("playback.replay_last_song", true)) {
                    WiringChip(
                        "↩ Replay " + (data["data.prevTitle"]?.takeIf { it.isNotBlank() }
                            ?: "this song"),
                        animatedAccent,
                    ) {
                        val c = controller ?: return@WiringChip
                        if (c.currentPosition > 10_000) c.seekTo(0) else c.seekToPreviousMediaItem()
                        if (!c.isPlaying) c.play()
                    }
                }
                if (on("playback.chorus_chips")) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Intro" to 0f, "Verse" to 0.25f, "Chorus" to 0.5f, "Bridge" to 0.75f)
                            .forEach { (label, fraction) ->
                                WiringChip(label, animatedAccent) {
                                    val c = controller ?: return@WiringChip
                                    val duration = c.duration
                                    if (duration > 0) {
                                        var target = (duration * fraction).toLong()
                                        if (on("playback.tremor_filter", true)) {
                                            target = (target / 1000) * 1000
                                        }
                                        c.seekTo(target)
                                    }
                                }
                            }
                    }
                    Text(
                        "Chips seek to map points of the song (¼ marks).",
                        color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp,
                    )
                }
                if (on("playback.play_later_tier")) {
                    val later = (data["data.playLater"] ?: "").split("\n")
                        .filter { it.isNotBlank() }
                    WiringChip("＋ Play later: this song", animatedAccent) {
                        if (nowId.isNotBlank()) {
                            val entry = "$nowId|$nowTitle|$nowArtist"
                            AuvelSettings.set(
                                "data.playLater",
                                (later + entry).distinct().takeLast(30).joinToString("\n"),
                            )
                            if (on("misc.universal_undo", true)) {
                                undoAction = "Added to Play later" to {
                                    AuvelSettings.set("data.playLater", later.joinToString("\n"))
                                }
                            }
                        }
                    }
                    later.take(5).forEach { entry ->
                        val parts = entry.split("|")
                        WiringChip("▶ ${parts.getOrElse(1) { "" }} (queue end)", animatedAccent) {
                            val song = Song(
                                videoId = parts.getOrElse(0) { "" },
                                title = parts.getOrElse(1) { "" },
                                artist = parts.getOrElse(2) { "" },
                                thumbnailUrl = null,
                            )
                            controller?.addMediaItem(song.toMediaItem())
                            toast(context, "Queued at the end")
                        }
                    }
                }
                if (on("playback.closing_song")) {
                    WiringChip("End session (closing song)", animatedAccent) {
                        val closing = top.firstOrNull()?.first
                        val c = controller
                        if (closing != null && c != null) {
                            c.addMediaItem(c.currentMediaItemIndex + 1, closing.toMediaItem())
                            AuvelEngine.armClosingSong(closing.videoId)
                            c.seekToNextMediaItem()
                            c.play()
                            toast(context, "Closing with ${closing.title}")
                        }
                    }
                }
                if (on("playback.pre_game_hype")) {
                    val active = data["data.preGameActive"] == "true"
                    WiringChip(
                        if (active) "🎮 Pre-game hype: ON (tap to stop)" else "🎮 Pre-game hype queue",
                        animatedAccent,
                    ) {
                        if (active) {
                            AuvelSettings.setBool("data.preGameActive", false)
                        } else {
                            AuvelSettings.setBool("data.preGameActive", true)
                            AuvelSettings.setBool("data.postGameActive", false)
                            val c = controller
                            if (c != null) {
                                top.take(5).reversed().forEach { (song, _) ->
                                    c.addMediaItem(c.currentMediaItemIndex + 1, song.toMediaItem())
                                }
                            }
                            toast(context, "Hype queued — DND on, good luck in Valorant 🎯")
                        }
                    }
                }
                if (on("playback.post_game_cooldown")) {
                    val active = data["data.postGameActive"] == "true"
                    WiringChip(
                        if (active) "🧊 Cooldown: ON (tap to stop)" else "🧊 Post-game cooldown",
                        animatedAccent,
                    ) {
                        if (active) {
                            AuvelSettings.setBool("data.postGameActive", false)
                        } else {
                            AuvelSettings.setBool("data.postGameActive", true)
                            AuvelSettings.setBool("data.preGameActive", false)
                            val calmSongs = top.reversed().take(5)
                            val c = controller
                            if (c != null) {
                                calmSongs.reversed().forEach { (song, _) ->
                                    c.addMediaItem(c.currentMediaItemIndex + 1, song.toMediaItem())
                                }
                            }
                            toast(context, "Cooldown queued, volume stepped down")
                        }
                    }
                }
                if (on("playback.open_to_last_song") || on("misc.first_song_card")) {
                    val savedIndex = data["data.savedIndex"]?.toIntOrNull() ?: 0
                    val savedPos = data["data.savedPositionSec"]?.toLongOrNull() ?: 0L
                    if (on("misc.first_song_card")) {
                        Text(
                            "First today: ${data["data.firstSongToday"] ?: "—"}",
                            color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp,
                        )
                    }
                    WiringChip("⏵ Resume last song (${savedPos}s in)", animatedAccent) {
                        val c = controller ?: return@WiringChip
                        if (savedIndex in 0 until c.mediaItemCount) {
                            c.seekTo(savedIndex, savedPos * 1000)
                        } else {
                            c.seekTo(savedPos * 1000)
                        }
                        c.play()
                    }
                }
                if (on("playback.nirvana_card", true)) {
                    val bud = data["data.lastBud"]?.split("|")?.firstOrNull()
                    Text(
                        "🎧 ${bud ?: "No earbuds seen yet"}" +
                            if (data["data.btConnected"] == "true") " · connected" else "",
                        color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp,
                    )
                    WiringChip("Bluetooth settings (boAt app lives there)", animatedAccent) {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    }
                }
                if (on("playback.earbud_pairing_test")) {
                    WiringChip("🔔 Earbud pairing test tone", animatedAccent) {
                        playTestTone()
                        toast(
                            context,
                            "Test tone — device: " +
                                (data["data.lastBud"]?.split("|")?.firstOrNull() ?: "none seen"),
                        )
                    }
                }
                if (on("playback.usb_dac_bitperfect")) {
                    Text(
                        if (data["data.usbDac"] == "true") {
                            "USB DAC attached — our trims/EQ bypassed, untouched audio."
                        } else {
                            "USB DAC: none attached. Plug one in and our DSP steps aside."
                        },
                        color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp,
                    )
                }
                if (on("playback.bluetooth_codec_ceiling", true) &&
                    data["data.btConnected"] == "true"
                ) {
                    Text(
                        "Bluetooth ceiling active: autoplay stays cache-first so " +
                            "data isn't wasted beyond AAC.",
                        color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp,
                    )
                }
            }

            if (on("hidden.mood_queue", true)) {
                WiringCard("Mood queue shuffle", animatedAccent, fontFamily) {
                    Text(
                        "Queue the next five by mood, from songs you actually play.",
                        color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp,
                    )
                    Text(
                        "(pick a mood and the next five songs queue up)",
                        color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Energy", "Focus", "Calm", "Night").forEach { mood ->
                            WiringChip(mood, animatedAccent) {
                                val c = controller
                                val pool = when (mood) {
                                    "Energy" -> top.take(12)
                                    "Calm" -> top.reversed().take(12)
                                    "Night" -> top.take(20)
                                    else -> top.take(20)
                                }.map { it.first }
                                    .filter { it.videoId != nowId }
                                    .shuffled().take(5)
                                if (c != null && pool.isNotEmpty()) {
                                    pool.reversed().forEach { song ->
                                        c.addMediaItem(
                                            c.currentMediaItemIndex + 1,
                                            song.toMediaItem(),
                                        )
                                    }
                                    toast(context, "$mood queue ready")
                                } else {
                                    toast(context, "Play a few songs first")
                                }
                            }
                        }
                    }
                }
            }
            if (on("hidden.sleep_fade", true)) {
                WiringCard("Sleep fade-out timer", animatedAccent, fontFamily) {
                    val remainingMin = SleepTimer.remainingMs()
                        ?.let { (it / 60_000L).toInt() + 1 }
                    Text(
                        if (remainingMin != null) {
                            "Fading out in ~$remainingMin min. Volume eases down, no jhatka."
                        } else {
                            "Music fades out gently, then pauses. Stock timer, our shortcut."
                        },
                        color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp,
                    )
                    Text(
                        "(volume fades out when the timer ends)",
                        color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(15, 30, 45).forEach { mins ->
                            WiringChip("$mins min", animatedAccent) {
                                AppSettings.setSleepTimerFadeOut(true)
                                SleepTimer.start(mins)
                                toast(context, "Sleep fade: $mins min")
                            }
                        }
                        if (remainingMin != null) {
                            WiringChip("Off", animatedAccent) {
                                SleepTimer.cancel()
                                toast(context, "Sleep timer off")
                            }
                        }
                    }
                }
            }
            if (on("hidden.stats_card", true)) {
                WiringCard("Listening stats", animatedAccent, fontFamily) {
                    val topArtist = snapshot.entries
                        .filter { it.key.startsWith("data.artistPlays.") }
                        .maxByOrNull { it.value.toIntOrNull() ?: 0 }
                    Text(
                        "Total plays ${data["data.totalPlays"] ?: "0"} · " +
                            "$listeningDays listening days · " +
                            "top song ${top.firstOrNull()?.first?.title ?: "—"} " +
                            "(${top.firstOrNull()?.second ?: 0}) · top artist " +
                            (topArtist?.key?.removePrefix("data.artistPlays.") ?: "—"),
                        color = Color.White.copy(alpha = 0.92f), fontSize = 13.sp,
                    )
                    Text(
                        "(total plays and your most-played song)",
                        color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp,
                    )
                }
            }
            if (on("hidden.health_report", true)) {
                WiringCard("App health report", animatedAccent, fontFamily) {
                    val report = "AUVÉL health · tier $tier · visual $visualTier · " +
                        "memory step ${data["data.memoryStep"] ?: "0"} · " +
                        "storage ${data["data.storageUsedGb"] ?: "—"} GB · " +
                        "glass budget ${slider("performance.glass_budget", 4f).toInt()} · " +
                        "wakelock ${data["data.wakelockAudit"] ?: "checking"} · " +
                        "queue ${(data["data.savedQueue"]?.split(",")?.size ?: 0)} songs"
                    Text(
                        report,
                        color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp,
                    )
                    Text(
                        "(app health in one line — share this if something is off)",
                        color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp,
                    )
                    WiringChip("Share health report", animatedAccent) {
                        shareText(context, report)
                    }
                }
            }

            WiringCard("Appearance", animatedAccent, fontFamily) {
                Text(
                    "Accent: ${choice("appearance.accent_source", "Artwork")}" +
                        " · Season: $seasonChoice" +
                        " · Day $listeningDays",
                    color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp,
                )
                if (on("appearance.unlockable_themes")) {
                    Text(
                        "Unlocked themes: ${unlockedCount + 1}/${unlockablePalettes.size} " +
                            "(more listening unlocks more)",
                        color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp,
                    )
                    WiringChip("Cycle unlocked theme", animatedAccent) {
                        val next = if (themeIndex >= unlockedCount) 0 else themeIndex + 1
                        AuvelSettings.set("data.themeIndex", next.toString())
                    }
                }
                if (on("appearance.custom_font_icon")) {
                    Text(
                        "Custom font/icon active on AUVÉL surfaces ✦",
                        color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }

            WiringCard("Performance", animatedAccent, fontFamily) {
                if (on("performance.status_quick_switch")) {
                    WiringChip("Visual tier: $visualTier (tap to flip)", animatedAccent) {
                        val next = when (visualTier) {
                            "Balanced" -> "FullGlass"
                            "FullGlass" -> "Beast"
                            else -> "Balanced"
                        }
                        AuvelSettings.set("data.visualTier", next)
                    }
                }
                if (on("performance.wakelock_audit", true)) {
                    Text(
                        "Wake-lock audit: ${data["data.wakelockAudit"] ?: "checking…"}",
                        color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp,
                    )
                }
                if (on("performance.memory_ladder")) {
                    Text(
                        "Memory step: ${data["data.memoryStep"] ?: "0"} " +
                            "(glass budget sheds first, music never)",
                        color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp,
                    )
                }
                Text(
                    "Glass budget: ${slider("performance.glass_budget", 4f).toInt()} surfaces" +
                        if (gaming) " · Gaming profile: downloads paused, cache-first" else "",
                    color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp,
                )
            }

            val anyLocal = on("local.local_lyrics_files") || on("local.local_artwork_fix") ||
                on("local.usb_otg_library") || on("local.network_library") ||
                values.containsKey("local.local_sort")
            if (anyLocal) {
                WiringCard("Local music", animatedAccent, fontFamily) {
                    Text(
                        "On phone: ${data["data.localSongCount"] ?: "—"} songs" +
                            (data["data.lrcCount"]?.let { " · $it .lrc lyric files" } ?: "") +
                            (data["data.albumsMissingArt"]?.let {
                                " · $it albums missing art"
                            } ?: "") +
                            (data["data.usbVolumes"]?.let { " · $it USB volume(s)" } ?: ""),
                        color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp,
                    )
                    LocalSongList(
                        sort = choice("local.local_sort", "Title"),
                        accent = animatedAccent,
                        controller = controller,
                    )
                    if (on("local.network_library")) {
                        NetworkSongList(accent = animatedAccent, controller = controller)
                    }
                }
            }

            WiringCard("Storage", animatedAccent, fontFamily) {
                if (on("storage.per_song_estimate", true) && durMs > 0) {
                    val mb = durMs / 1000.0 * 160 / 8 / 1024
                    Text(
                        "This song ≈ ${String.format("%.1f", mb)} MB at ~160 kbps",
                        color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp,
                    )
                }
                Text(
                    "App storage ${data["data.storageUsedGb"] ?: "—"} GB / " +
                        "${slider("storage.download_budget_gb", 16f).toInt()} GB budget" +
                        if (data["data.overDownloadBudget"] == "true") " · OVER BUDGET" else "",
                    color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp,
                )
                val rechargeDay = slider("storage.recharge_day", 5f).toInt().coerceIn(1, 28)
                val today = Calendar.getInstance().get(Calendar.DAY_OF_MONTH)
                val daysLeft = if (today < rechargeDay) {
                    rechargeDay - today
                } else {
                    30 - (today - rechargeDay)
                }
                Text(
                    "Recharge renews on day $rechargeDay · ~$daysLeft days left in cycle",
                    color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp,
                )
                if (on("storage.one_tap_offline", true)) {
                    WiringChip("⬇ One-tap offline: this song", animatedAccent) {
                        if (nowId.isNotBlank()) {
                            AuvelEngine.requestDownload(
                                context,
                                Song(nowId, nowTitle, nowArtist, artworkUrl),
                                manual = true,
                            )
                            toast(context, "Downloading $nowTitle")
                        }
                    }
                }
                if (on("storage.trip_pack")) {
                    val pack = top.take(40)
                    WiringChip(
                        "🧳 Trip pack: ${pack.size} favourites (~${pack.size * 4} MB)",
                        animatedAccent,
                    ) {
                        pack.forEach { (song, _) ->
                            AuvelEngine.requestDownload(context, song)
                        }
                        toast(context, "Trip pack queued (one at a time, thermal-safe)")
                    }
                }
                if (on("storage.archive_rarely_played")) {
                    val candidates = (data["data.archiveCandidates"] ?: "")
                        .split(",").filter { it.isNotBlank() }
                    Text(
                        "Archive review: ${candidates.size} not played in 6 months",
                        color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp,
                    )
                    candidates.take(3).forEach { id ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                snapshot["data.title.$id"] ?: id,
                                color = Color.White, fontSize = 13.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            WiringChip("Archive", animatedAccent) {
                                AuvelSettings.setBool("data.archived.$id", true)
                                if (on("misc.universal_undo", true)) {
                                    undoAction = "Archived" to {
                                        AuvelSettings.setBool("data.archived.$id", false)
                                    }
                                }
                            }
                            WiringChip("Keep", animatedAccent) {
                                AuvelSettings.set(
                                    "data.lastPlayed.$id",
                                    System.currentTimeMillis().toString(),
                                )
                            }
                        }
                    }
                }
                if (on("storage.download_repair")) {
                    val repair = (data["data.repairList"] ?: "")
                        .split(",").filter { it.isNotBlank() }
                    if (repair.isNotEmpty()) {
                        WiringChip("🛠 Repair ${repair.size} missing downloads", animatedAccent) {
                            repair.forEach { id ->
                                AuvelEngine.requestDownload(
                                    context,
                                    Song(
                                        id,
                                        snapshot["data.title.$id"] ?: id,
                                        snapshot["data.artistOf.$id"] ?: "",
                                        null,
                                    ),
                                )
                            }
                            AuvelSettings.set("data.repairList", "")
                        }
                    }
                }
                if (on("storage.corrupt_quarantine", true)) {
                    val quarantined = (data["data.quarantine"] ?: "")
                        .split(",").filter { it.isNotBlank() }
                    if (quarantined.isNotEmpty()) {
                        Text(
                            "Quarantined (failed downloads): " + quarantined.take(3)
                                .joinToString { snapshot["data.title.$it"] ?: it },
                            color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp,
                        )
                        WiringChip("Retry quarantined", animatedAccent) {
                            quarantined.forEach { id ->
                                AuvelEngine.requestDownload(
                                    context,
                                    Song(
                                        id,
                                        snapshot["data.title.$id"] ?: id,
                                        snapshot["data.artistOf.$id"] ?: "",
                                        null,
                                    ),
                                    manual = true,
                                )
                            }
                            AuvelSettings.set("data.quarantine", "")
                        }
                    }
                }
                if (on("backup.pre_update_snapshot", true)) {
                    val at = data["data.preUpdateSnapshotAt"]?.toLongOrNull()
                    Text(
                        if (at != null) {
                            "Pre-update snapshot saved ${formatDay(at)} (auvel-backups/)"
                        } else {
                            "Pre-update snapshot armed for the next build"
                        },
                        color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp,
                    )
                }
            }

            if (!calm) {
                WiringCard("Stats & memories · $profile", animatedAccent, fontFamily) {
                    if (on("misc.prettier_stats", true)) {
                        Text(
                            "♪ ${nowTitle.ifBlank { "—" }} · plays " +
                                "${snapshot["data.plays.$nowId"] ?: "0"} · total " +
                                "${data["data.totalPlays"] ?: "0"} · queue " +
                                "${(data["data.savedQueue"]?.split(",")?.size ?: 0)} · " +
                                "${data["data.lastBud"]?.split("|")?.firstOrNull() ?: "speaker"}",
                            color = Color.White.copy(alpha = 0.92f), fontSize = 13.sp,
                        )
                    }
                    if (on("misc.on_this_day")) {
                        val cal = Calendar.getInstance()
                        val matches = profileHistory.filter { entry ->
                            val then = Calendar.getInstance().apply { timeInMillis = entry.at }
                            then.get(Calendar.DAY_OF_MONTH) == cal.get(Calendar.DAY_OF_MONTH) &&
                                then.get(Calendar.MONTH) == cal.get(Calendar.MONTH) &&
                                then.get(Calendar.YEAR) != cal.get(Calendar.YEAR)
                        }
                        Text(
                            if (matches.isEmpty()) {
                                "On this day: nothing yet — future you is listening."
                            } else {
                                "On this day: " + matches.take(3)
                                    .joinToString { "${it.title} — ${it.artist}" }
                            },
                            color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp,
                        )
                    }
                    if (on("misc.artist_journey") && nowArtist.isNotBlank()) {
                        val artistPlays = snapshot["data.artistPlays.${nowArtist.lowercase()}"]
                            ?: "0"
                        val first = profileHistory
                            .filter { it.artist.equals(nowArtist, ignoreCase = true) }
                            .minOfOrNull { it.at }
                        Text(
                            "$nowArtist journey: $artistPlays plays" +
                                (first?.let { " · first heard ${formatDay(it)}" } ?: ""),
                            color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp,
                        )
                    }
                    if (on("misc.rest_streaks")) {
                        val weekAgo = System.currentTimeMillis() - 7 * 86_400_000L
                        val daysThisWeek = profileHistory.filter { it.at > weekAgo }
                            .map {
                                val cal = Calendar.getInstance()
                                    .apply { timeInMillis = it.at }
                                cal.get(Calendar.DAY_OF_YEAR)
                            }.distinct().size
                        Text(
                            "Listening days: $listeningDays total · $daysThisWeek this week " +
                                "(rest days never punished)",
                            color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp,
                        )
                    }
                    if (on("misc.taste_fingerprint")) {
                        val artists = snapshot.entries
                            .filter { it.key.startsWith("data.artistPlays.") }
                            .map {
                                it.key.removePrefix("data.artistPlays.") to
                                    (it.value.toIntOrNull() ?: 0)
                            }
                            .sortedByDescending { it.second }.take(5)
                        val total = artists.sumOf { it.second }.coerceAtLeast(1)
                        artists.forEach { (artist, plays) ->
                            val share = plays * 100 / total
                            Text(
                                "$artist ${"█".repeat((share / 8).coerceIn(1, 12))} $share%",
                                color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace, maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (on("misc.year_review")) {
                        val year = Calendar.getInstance().get(Calendar.YEAR)
                        val yearPlays = profileHistory.count {
                            Calendar.getInstance().apply { timeInMillis = it.at }
                                .get(Calendar.YEAR) == year
                        }
                        Text(
                            "$year so far: $yearPlays plays · top " +
                                "${top.firstOrNull()?.first?.title ?: "—"} · top artist " +
                                (snapshot.entries
                                    .filter { it.key.startsWith("data.artistPlays.") }
                                    .maxByOrNull { it.value.toIntOrNull() ?: 0 }
                                    ?.key?.removePrefix("data.artistPlays.") ?: "—"),
                            color = Color.White.copy(alpha = 0.92f), fontSize = 13.sp,
                        )
                        WiringChip("Share year card", animatedAccent) {
                            shareText(
                                context,
                                "My $year in music — AUVÉL\n$yearPlays plays\n" +
                                    "Top: ${top.firstOrNull()?.first?.title ?: "—"}\n" +
                                    top.take(5).joinToString("\n") {
                                        "• ${it.first.title} (${it.second})"
                                    },
                            )
                        }
                    }
                    if (on("misc.playlist_health")) {
                        val queue = (data["data.savedQueue"] ?: "")
                            .split(",").filter { it.isNotBlank() }
                        val duplicates = queue.size - queue.distinct().size
                        val quarantined = (data["data.quarantine"] ?: "")
                            .split(",").filter { it.isNotBlank() }.size
                        Text(
                            "Queue health: ${queue.size} songs · $duplicates duplicates · " +
                                "$quarantined quarantined",
                            color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp,
                        )
                    }
                    if (on("misc.small_circle_chart")) {
                        val byProfile = history.groupBy { it.profile }
                            .mapValues { it.value.size }
                        Text(
                            "Small circle: " + if (byProfile.isEmpty()) {
                                "no plays logged yet"
                            } else {
                                byProfile.entries.joinToString(" · ") {
                                    "${it.key} ${it.value}"
                                }
                            },
                            color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp,
                        )
                    }
                }
            } else {
                WiringCard("Results-day calm", animatedAccent, fontFamily) {
                    Text(
                        "Stats, streaks and countdowns are hidden. Just music.",
                        color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp,
                    )
                }
            }

            WiringCard("Misc", animatedAccent, fontFamily) {
                if (on("misc.family_profiles")) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Me", "Mom", "Dad").forEach { name ->
                            WiringChip(
                                (if (name == profile) "● " else "○ ") + name,
                                animatedAccent,
                            ) {
                                AuvelSettings.set("misc.active_profile", name)
                            }
                        }
                    }
                    Text(
                        "Likes/history split by profile in our layer; downloads shared.",
                        color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp,
                    )
                }
                if (on("misc.session_mood_tag")) {
                    val today = formatDay(System.currentTimeMillis())
                    listOf(
                        listOf("Focused", "Calm"),
                        listOf("Energetic", "Low"),
                    ).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { mood ->
                                WiringChip(mood, animatedAccent) {
                                    AuvelSettings.set("data.mood.$profile.$today", mood)
                                    toast(context, "Mood tagged: $mood")
                                }
                            }
                        }
                    }
                    data["data.mood.$profile.$today"]?.let {
                        Text("Today: $it", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
                    }
                }
                if (on("misc.one_song_journal") && nowId.isNotBlank()) {
                    var journal by remember(nowId) {
                        mutableStateOf(data["data.journal.$profile.$nowId"] ?: "")
                    }
                    Text(
                        "Journal — $nowTitle",
                        color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp,
                    )
                    WiringTextField(journal, "One line… heard this after mock test") {
                        journal = it
                    }
                    WiringChip("Save journal line", animatedAccent) {
                        AuvelSettings.set("data.journal.$profile.$nowId", journal)
                        toast(context, "Saved")
                    }
                }
                if (on("misc.fill_blank_singalong") && nowTitle.isNotBlank()) {
                    var revealed by remember(nowId) { mutableStateOf(false) }
                    val blanked = nowTitle.split(" ").joinToString(" ") { word ->
                        if (word.length > 3) word.first() + "___" else word
                    }
                    Text(
                        if (revealed) nowTitle else blanked,
                        color = Color.White, fontSize = 15.sp,
                    )
                    WiringChip(if (revealed) "Hide" else "Reveal", animatedAccent) {
                        revealed = !revealed
                    }
                }
                if (on("misc.chapter_session_log")) {
                    var chapter by remember { mutableStateOf("") }
                    WiringTextField(chapter, "Chapter — e.g. Physics, Rotational") {
                        chapter = it
                    }
                    WiringChip("Log chapter for this session", animatedAccent) {
                        if (chapter.isNotBlank()) {
                            val log = (data["data.chapterLog"] ?: "")
                                .split("\n").filter { it.isNotBlank() }
                            AuvelSettings.set(
                                "data.chapterLog",
                                (log + "${formatDay(System.currentTimeMillis())} · $chapter")
                                    .takeLast(30).joinToString("\n"),
                            )
                            chapter = ""
                        }
                    }
                    (data["data.chapterLog"] ?: "").split("\n")
                        .filter { it.isNotBlank() }.takeLast(3).forEach {
                            Text(it, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
                        }
                }
                if (on("misc.backseat_requests")) {
                    var request by remember { mutableStateOf("") }
                    WiringTextField(request, "Family request — song name") { request = it }
                    WiringChip("Add request", animatedAccent) {
                        if (request.isNotBlank()) {
                            val list = (data["data.backseat"] ?: "")
                                .split("\n").filter { it.isNotBlank() }
                            AuvelSettings.set(
                                "data.backseat",
                                (list + request).takeLast(20).joinToString("\n"),
                            )
                            request = ""
                        }
                    }
                    (data["data.backseat"] ?: "").split("\n")
                        .filter { it.isNotBlank() }.take(5).forEach { req ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                req, color = Color.White, fontSize = 13.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            WiringChip("Approve", animatedAccent) {
                                val match = top.firstOrNull { (song, _) ->
                                    song.title.contains(req, ignoreCase = true)
                                }?.first
                                if (match != null) {
                                    controller?.addMediaItem(match.toMediaItem())
                                    toast(context, "Queued ${match.title}")
                                } else {
                                    toast(context, "Not in known songs yet — search it once")
                                }
                                val list = (data["data.backseat"] ?: "")
                                    .split("\n").filter { it.isNotBlank() && it != req }
                                AuvelSettings.set("data.backseat", list.joinToString("\n"))
                            }
                        }
                    }
                }
                if (on("misc.friend_capsule")) {
                    WiringChip("🎁 Share 5-song friend capsule", animatedAccent) {
                        shareText(
                            context,
                            "Five songs for you — AUVÉL 🎁\n" +
                                top.take(5).joinToString("\n") {
                                    "• ${it.first.title} — ${it.first.artist}"
                                },
                        )
                    }
                }
                if (on("misc.taste_overlap")) {
                    var friendTop by remember { mutableStateOf("") }
                    var overlap by remember { mutableStateOf<String?>(null) }
                    WiringTextField(friendTop, "Paste friend's top songs (one per line)") {
                        friendTop = it
                    }
                    WiringChip("Check taste overlap", animatedAccent) {
                        val mine = top.map { it.first.title.lowercase() }.toSet()
                        val theirs = friendTop.split("\n", ",")
                            .map { it.trim().lowercase().removePrefix("•").trim() }
                            .filter { it.isNotBlank() }
                        val shared = theirs.count { line ->
                            mine.any { line.contains(it) || it.contains(line) }
                        }
                        overlap = if (theirs.isEmpty()) {
                            "Paste something first"
                        } else {
                            "$shared/${theirs.size} shared (${shared * 100 / theirs.size}%)"
                        }
                    }
                    overlap?.let {
                        Text(it, color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp)
                    }
                }
                if (on("misc.feature_flags", true)) {
                    val enabledCount = values.entries.count {
                        it.value == "true" && !it.key.startsWith("data.")
                    }
                    Text(
                        "Feature flags: $enabledCount of our switches on. " +
                            "Each feature lives behind its own switch.",
                        color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp,
                    )
                    WiringChip("Panic: turn all our switches off", animatedAccent) {
                        values.keys.filter { !it.startsWith("data.") }.forEach { key ->
                            if (values[key] == "true" && key != "misc.feature_flags") {
                                AuvelSettings.setBool(key, false)
                            }
                        }
                        toast(context, "All AUVÉL features off (stock untouched)")
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun WiringCard(
    title: String,
    accent: Color,
    fontFamily: FontFamily,
    content: @Composable () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth()
            .background(Color.White.copy(alpha = 0.06f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            title, color = accent, fontSize = 14.sp,
            fontWeight = FontWeight.Bold, fontFamily = fontFamily,
        )
        content()
    }
}

@Composable
private fun WiringChip(label: String, accent: Color, onTap: () -> Unit) {

    var pressed by remember { mutableStateOf(false) }

    val dent by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = spring(
            dampingRatio = 0.55f,
            stiffness = 420f,
        ),
        label = "glassDent",
    )
    val dentOn = AuvelSettings.bool("appearance.glass_press_dent", true)
    Text(
        label,
        color = Color.White, fontSize = 13.sp, maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .graphicsLayer { scaleX = dent; scaleY = dent }
            .background(accent.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
            .pointerInput(dentOn) {
                detectTapGestures(
                    onPress = {
                        if (dentOn) pressed = true
                        tryAwaitRelease()
                        pressed = false
                    },
                    onTap = { onTap() },
                )
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

@Composable
private fun WiringTextField(
    value: String,
    hint: String,
    onChange: (String) -> Unit,
) {
    Box(
        Modifier.fillMaxWidth()
            .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 9.dp),
    ) {
        if (value.isEmpty()) {
            Text(hint, color = Color.White.copy(alpha = 0.45f), fontSize = 13.sp)
        }
        BasicTextField(
            value = value,
            onValueChange = onChange,
            textStyle = androidx.compose.ui.text.TextStyle(
                color = Color.White, fontSize = 14.sp,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun LocalSongList(sort: String, accent: Color, controller: Player?) {
    val context = LocalContext.current
    var songs by remember(sort) { mutableStateOf<List<Triple<Long, String, String>>>(emptyList()) }
    var loaded by remember(sort) { mutableStateOf(false) }
    LaunchedEffect(sort) {
        songs = withContext(Dispatchers.IO) {
            runCatching {
                val order = when (sort) {
                    "Artist" -> "${MediaStore.Audio.Media.ARTIST} ASC"
                    "Recently added" -> "${MediaStore.Audio.Media.DATE_ADDED} DESC"
                    "Folder" -> "${MediaStore.Audio.Media.RELATIVE_PATH} ASC"
                    else -> "${MediaStore.Audio.Media.TITLE} ASC"
                }
                val out = mutableListOf<Triple<Long, String, String>>()
                context.contentResolver.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    arrayOf(
                        MediaStore.Audio.Media._ID,
                        MediaStore.Audio.Media.TITLE,
                        MediaStore.Audio.Media.ARTIST,
                    ),
                    "${MediaStore.Audio.Media.IS_MUSIC} != 0",
                    null,
                    order,
                )?.use { cursor ->
                    while (cursor.moveToNext() && out.size < 15) {
                        out += Triple(
                            cursor.getLong(0),
                            cursor.getString(1) ?: "Unknown",
                            cursor.getString(2) ?: "",
                        )
                    }
                }
                out
            }.getOrDefault(emptyList())
        }
        loaded = true
    }
    if (loaded && songs.isEmpty()) {
        Text(
            "No local songs visible (permission or empty library).",
            color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp,
        )
    }
    songs.forEach { (id, title, artist) ->
        Text(
            "♪ $title — $artist",
            color = Color.White, fontSize = 13.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().clickable {
                val uri = ContentUris.withAppendedId(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id,
                )
                val item = MediaItem.Builder()
                    .setMediaId(uri.toString())
                    .setUri(uri)
                    .setMediaMetadata(
                        MediaMetadata.Builder().setTitle(title).setArtist(artist).build(),
                    )
                    .build()
                controller?.setMediaItem(item)
                controller?.prepare()
                controller?.play()
            }.padding(vertical = 5.dp),
        )
    }
    if (songs.isNotEmpty()) {
        Text(
            "Sorted by $sort · tap to play",
            color = accent.copy(alpha = 0.8f), fontSize = 11.sp,
        )
    }
}

@Composable
private fun NetworkSongList(accent: Color, controller: Player?) {
    var songs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var status by remember { mutableStateOf("Checking home network…") }
    LaunchedEffect(Unit) {
        val smb = com.music.bitchord.data.smb.SmbRepository
        val webdav = com.music.bitchord.data.webdav.WebDavRepository
        status = when {
            !smb.isConfigured() && !webdav.isConfigured() ->
                "No SMB/WebDAV library configured yet (stock Library settings)."
            else -> "Loading home library…"
        }
        if (smb.isConfigured() || webdav.isConfigured()) {
            songs = runCatching {
                (smb.getSongs() + webdav.getSongs()).take(15)
            }.getOrDefault(emptyList())
            status = if (songs.isEmpty()) {
                "Home library unreachable or empty."
            } else {
                "Home network · tap to play"
            }
        }
    }
    Text(status, color = accent.copy(alpha = 0.9f), fontSize = 12.sp)
    songs.forEach { song ->
        Text(
            "🏠 ${song.title} — ${song.artist}",
            color = Color.White, fontSize = 13.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().clickable {
                controller?.setMediaItem(song.toMediaItem())
                controller?.prepare()
                controller?.play()
            }.padding(vertical = 5.dp),
        )
    }
}

private fun queueTitles(controller: Player, limit: Int): List<String> = runCatching {
    val start = controller.currentMediaItemIndex + 1
    (start until minOf(controller.mediaItemCount, start + limit)).map { index ->
        controller.getMediaItemAt(index).mediaMetadata.title?.toString()
            ?: controller.getMediaItemAt(index).mediaId
    }
}.getOrDefault(emptyList())

private fun vibrate(context: Context, ms: Long) {
    runCatching {
        val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        vibrator?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    }
}

private fun playTestTone() {
    runCatching {
        val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 60)
        tone.startTone(ToneGenerator.TONE_PROP_BEEP, 450)
    }
}

private fun toast(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}

private fun shareText(context: Context, text: String) {
    runCatching {
        context.startActivity(
            Intent.createChooser(
                Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, text),
                "Share",
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

private fun formatDay(at: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = at }
    return "${cal.get(Calendar.DAY_OF_MONTH)}/${cal.get(Calendar.MONTH) + 1}/" +
        "${cal.get(Calendar.YEAR)}"
}
