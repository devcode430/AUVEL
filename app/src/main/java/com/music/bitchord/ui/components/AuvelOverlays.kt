package com.music.bitchord.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.BlendMode
import com.music.bitchord.R
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.auvel.AuvelSettings
import com.music.bitchord.data.performance.PerformanceTier
import com.music.bitchord.data.settings.AppSettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun AuvelShowpieceOverlay(content: @Composable () -> Unit) {
    val tier by AppSettings.performanceTier.collectAsStateWithLifecycle()
    val values by AuvelSettings.values.collectAsStateWithLifecycle()
    val showpieceTier = tier == PerformanceTier.FULL_GLASS || tier == PerformanceTier.BEAST

    val thumbGlow = values["appearance.thumb_glow"]?.toBooleanStrictOrNull() ?: true
    val glowColour = when (values["appearance.thumb_glow_colour"]) {
        "Violet" -> Color(0xFF8B5CF6)
        "Blue" -> Color(0xFF3B82F6)
        "Gold" -> Color(0xFFD4AF6A)
        "White" -> Color.White
        "Pink" -> Color(0xFFEC4899)
        "Green" -> Color(0xFF22C55E)
        else -> Color(0xFFA855F7)
    }
    val showpiece = thumbGlow && tier != PerformanceTier.EVERLASTING
    val glowIntensity = ((values["appearance.touch_glow_intensity"]?.toFloatOrNull() ?: 100f)
        / 100f).coerceIn(0f, 1.5f)
    val glowSpread = ((values["appearance.touch_glow_spread"]?.toFloatOrNull() ?: 100f)
        / 100f).coerceIn(0.4f, 2f)
    val touchShine = values["appearance.touch_shine"]?.toBooleanStrictOrNull() ?: true
    val adaptiveGlow = values["appearance.adaptive_glow"]?.toBooleanStrictOrNull() ?: true
    val trail = values["appearance.tap_hold_trail"]?.toBooleanStrictOrNull() ?: false

    val touch = remember { mutableStateOf<Offset?>(null) }
    val shine = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow { touch.value != null }.collect { down ->
            shine.animateTo(if (down) 1f else 0f, tween(220))
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .then(
                if (showpiece && (touchShine || adaptiveGlow || trail)) {
                    Modifier.pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull()
                                touch.value = if (change?.pressed == true) change.position else null
                            }
                        }
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        content()
        if (showpiece) {
            val glowSize = (340f * glowSpread).dp
            Canvas(
                Modifier.size(glowSize).graphicsLayer {
                    val at = touch.value

                    alpha = if (at == null || PlayerSheetGate.moving) 0f else 1f
                    if (at != null) {
                        translationX = at.x - size.width / 2f
                        translationY = at.y - size.height / 2f
                    }
                },
            ) {
                val radius = size.minDimension / 2f
                val centre = Offset(radius, radius)

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glowColour.copy(
                                alpha = (0.36f * shine.value * glowIntensity).coerceAtMost(0.85f),
                            ),
                            glowColour.copy(
                                alpha = (0.18f * shine.value * glowIntensity).coerceAtMost(0.7f),
                            ),
                            Color.Transparent,
                        ),
                        center = centre,
                        radius = radius,
                    ),
                    radius = radius,
                    center = centre,
                )
            }
        }
    }
}

@Composable
fun AuvelStartupSplash(enabled: Boolean, onFinished: () -> Unit = {}) {
    var visible by remember { mutableStateOf(enabled) }
    var finished by remember { mutableStateOf(false) }
    val startedAt = remember { System.currentTimeMillis() }
    fun finish(reason: String) {
        if (finished) return
        finished = true
        visible = false
        com.music.bitchord.data.auvel.AuvelLog.measure(
            "splash.visible_ms", System.currentTimeMillis() - startedAt,
        )
        com.music.bitchord.data.auvel.AuvelLog.event(
            "splash", "startup video finished: $reason",
        )
        onFinished()
    }
    LaunchedEffect(enabled) {
        if (!enabled) {
            finish("disabled")
            return@LaunchedEffect
        }
        com.music.bitchord.data.auvel.AuvelLog.measure(
            "startup.to_splash_ms",
            com.music.bitchord.data.auvel.AuvelLog.uptimeMs(),
        )
        delay(2_600)
        finish("timeout")
    }
    if (visible && enabled) {
        Box(
            Modifier.fillMaxSize().background(Color.Black)
                .clickable(
                    interactionSource = remember {
                        androidx.compose.foundation.interaction.MutableInteractionSource()
                    },
                    indication = null,
                ) {
                    com.music.bitchord.data.auvel.AuvelLog.count("splash.tap_skip")
                    finish("tap")
                },
        ) {

            Box(
                Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth(0.78f)
                    .aspectRatio(720f / 1280f),
            ) {
                Image(
                    painter = painterResource(R.drawable.auvel_startup_first),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                androidx.compose.ui.viewinterop.AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        android.view.TextureView(context).apply {
                            isClickable = false
                            isFocusable = false
                            alpha = 0f
                            var player: android.media.MediaPlayer? = null
                            fun release() {
                                runCatching { player?.release() }
                                player = null
                            }
                            fun cropTransform(viewW: Int, viewH: Int) {
                                if (viewW == 0 || viewH == 0) return
                                val scale = maxOf(viewW / 720f, viewH / 1280f)
                                val sx = 720f * scale / viewW
                                val sy = 1280f * scale / viewH
                                setTransform(
                                    android.graphics.Matrix().apply {
                                        setScale(sx, sy, viewW / 2f, viewH / 2f)
                                    },
                                )
                            }
                            surfaceTextureListener =
                                object : android.view.TextureView.SurfaceTextureListener {
                                    override fun onSurfaceTextureAvailable(
                                        surface: android.graphics.SurfaceTexture,
                                        width: Int,
                                        height: Int,
                                    ) {
                                        cropTransform(width, height)
                                        runCatching {
                                            val mp = android.media.MediaPlayer()
                                            player = mp
                                            val afd = context.resources
                                                .openRawResourceFd(R.raw.auvel_startup)
                                            mp.setDataSource(
                                                afd.fileDescriptor,
                                                afd.startOffset,
                                                afd.length,
                                            )
                                            afd.close()
                                            mp.setSurface(android.view.Surface(surface))
                                            mp.isLooping = false
                                            mp.setOnPreparedListener { ready ->
                                                runCatching {
                                                    ready.playbackParams =
                                                        ready.playbackParams.setSpeed(1.08f)
                                                }
                                                ready.start()
                                            }
                                            mp.setOnInfoListener { _, what, _ ->
                                                if (what == android.media.MediaPlayer
                                                        .MEDIA_INFO_VIDEO_RENDERING_START
                                                ) {
                                                    alpha = 1f
                                                }
                                                true
                                            }
                                            mp.setOnCompletionListener {
                                                release()
                                                finish("completed")
                                            }
                                            mp.setOnErrorListener { _, _, _ ->
                                                release()
                                                finish("decoder-error")
                                                true
                                            }
                                            mp.prepareAsync()
                                        }.onFailure {
                                            release()
                                            finish("setup-error")
                                        }
                                    }

                                    override fun onSurfaceTextureSizeChanged(
                                        surface: android.graphics.SurfaceTexture,
                                        width: Int,
                                        height: Int,
                                    ) = cropTransform(width, height)

                                    override fun onSurfaceTextureDestroyed(
                                        surface: android.graphics.SurfaceTexture,
                                    ): Boolean {
                                        release()
                                        return true
                                    }

                                    override fun onSurfaceTextureUpdated(
                                        surface: android.graphics.SurfaceTexture,
                                    ) = Unit
                                }
                        }
                    },
                )
            }
        }
    }
}

@Composable
fun AuvelFunctionalOverlay(content: @Composable () -> Unit) {
    val values by AuvelSettings.values.collectAsStateWithLifecycle()
    fun on(key: String, default: Boolean = false) =
        values[key]?.toBooleanStrictOrNull() ?: default

    val controller = com.music.bitchord.playback.rememberMediaController()
    val dataValues by AuvelSettings.dataValues.collectAsStateWithLifecycle()
    var idleDim by remember { mutableStateOf(false) }
    val saver = on("performance.screen_off_saver", true)
    LaunchedEffect(dataValues["data.screenOn"], saver) {
        idleDim = saver && dataValues["data.screenOn"] == "false"
    }

    val grayscale = on("appearance.grayscale_player")
    val zen = on("appearance.zen_player") || on("appearance.immersive")
    val focus = false
    val crimson = on("appearance.crimson_preset")
    val stats = on("hidden.stats_overlay")

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().then(
                if (grayscale) {
                    Modifier.graphicsLayer {
                        colorFilter = androidx.compose.ui.graphics.ColorFilter.colorMatrix(
                            androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(0f) },
                        )
                    }
                } else {
                    Modifier
                },
            ),
        ) { content() }

        if (on("playback.gestures", true) || on("playback.two_finger_pause", true)) {
            Box(
                Modifier.fillMaxWidth().height(56.dp)
                    .pointerInput(controller) {
                        awaitPointerEventScope {
                            var downX = 0f
                            var fingers = 0
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isNotEmpty() && fingers == 0) {
                                    downX = pressed.first().position.x
                                }
                                fingers = pressed.size
                                if (pressed.isEmpty()) {
                                    val upX = event.changes.firstOrNull()?.position?.x ?: downX
                                    val dx = upX - downX
                                    when {
                                        fingers >= 2 && on("playback.two_finger_pause", true) ->
                                            controller?.let {
                                                if (it.isPlaying) it.pause() else it.play()
                                            }
                                        dx < -140f -> controller?.seekToNextMediaItem()
                                        dx > 140f -> controller?.seekToPreviousMediaItem()
                                    }
                                    fingers = 0
                                }
                            }
                        }
                    },
            )
        }

        if (zen || focus) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (focus) 0.55f else 0.35f)))
        }
        if (crimson) {
            Box(Modifier.fillMaxSize().background(Color(0xFF7F1D3A).copy(alpha = 0.14f)))
        }
        if (on("appearance.time_of_day")) {
            val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            val tint = when (hour) {
                in 5..10 -> Color(0xFFFFB86B)
                in 17..19 -> Color(0xFFFF7A59)
                in 20..23, in 0..4 -> Color(0xFF334155)
                else -> Color.Transparent
            }
            if (tint != Color.Transparent) {
                Box(Modifier.fillMaxSize().background(tint.copy(alpha = 0.10f)))
            }
        }
        if (idleDim) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.92f)))
        }
        if (stats) {
            val now = dataValues["data.nowPlaying"]?.replace("|", " · ") ?: "—"
            Text(
                text = "AUVÉL stats\n$now\nqueue ${(dataValues["data.savedQueue"]?.split(",")?.size ?: 0)} · pos ${dataValues["data.savedPositionSec"] ?: "0"}s",
                color = Color(0xFF4ADE80),
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.align(Alignment.TopStart)
                    .background(Color.Black.copy(alpha = 0.72f)).padding(10.dp),
            )
        }
        if (on("playback.passenger_mode")) {
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.85f)).padding(18.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly,
            ) {
                Text("⏮", fontSize = 40.sp, color = Color.White,
                    modifier = Modifier.clickable { controller?.seekToPreviousMediaItem() })
                Text("⏯", fontSize = 48.sp, color = Color.White,
                    modifier = Modifier.clickable {
                        controller?.let { if (it.isPlaying) it.pause() else it.play() }
                    })
                Text("⏭", fontSize = 40.sp, color = Color.White,
                    modifier = Modifier.clickable { controller?.seekToNextMediaItem() })
            }
        }
        if (on("playback.big_seek_buttons")) {
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 110.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly,
            ) {
                Text("-10s", fontSize = 26.sp, color = Color.White,
                    modifier = Modifier.background(Color.Black.copy(alpha = 0.55f))
                        .clickable {
                            controller?.seekTo((controller.currentPosition - 10_000).coerceAtLeast(0))
                        }.padding(horizontal = 22.dp, vertical = 14.dp))
                Text("+10s", fontSize = 26.sp, color = Color.White,
                    modifier = Modifier.background(Color.Black.copy(alpha = 0.55f))
                        .clickable { controller?.seekTo(controller.currentPosition + 10_000) }
                        .padding(horizontal = 22.dp, vertical = 14.dp))
            }
        }

        AuvelWiringOverlay(controller)
    }
}

@Composable
fun AuvelCrashReportScreen(report: String, onContinue: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    Box(
        Modifier.fillMaxSize().background(Color.Black).padding(20.dp),
    ) {
        androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
            Text(
                text = "A U V É L",
                color = Color.White,
                fontSize = 20.sp,
                letterSpacing = 6.sp,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "The app closed last time. Share this report, then tap Continue.",
                color = Color(0xFFC9C9D1),
                fontSize = 14.sp,
            )
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier.weight(1f).fillMaxWidth()
                    .background(Color(0xFF14141C), androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    .padding(12.dp),
            ) {
                Text(
                    text = report.take(6000),
                    color = Color(0xFFB9B9C9),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth()) {
                androidx.compose.material3.Button(
                    onClick = {
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(android.content.Intent.EXTRA_SUBJECT, "AUVÉL crash report")
                            putExtra(android.content.Intent.EXTRA_TEXT, report)
                        }
                        runCatching {
                            context.startActivity(
                                android.content.Intent.createChooser(send, "Crash report bhejo"),
                            )
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("Report bhejo") }
                Spacer(Modifier.width(12.dp))
                androidx.compose.material3.OutlinedButton(
                    onClick = onContinue,
                    modifier = Modifier.weight(1f),
                ) { Text("Continue") }
            }
        }
    }
}

