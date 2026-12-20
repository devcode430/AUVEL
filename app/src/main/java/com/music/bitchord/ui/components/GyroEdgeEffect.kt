package com.music.bitchord.ui.components

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.performance.PerformanceTier
import com.music.bitchord.data.settings.AppSettings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.music.bitchord.data.performance.GyroCurve
import com.music.bitchord.data.performance.GyroEdgeSide
import com.music.bitchord.data.performance.GyroScope
import com.music.bitchord.data.performance.GyroSettings
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sign
import kotlin.math.sqrt

object AuvelHidden {
    val visible = mutableStateOf(false)
    fun open() { visible.value = true }
}

object PlayerSheetGate {
    @Volatile var moving: Boolean = false
}

class GyroState {
    val tilt = mutableFloatStateOf(0f)
    val vertical = mutableFloatStateOf(0f)
    val flipMenuVisible = mutableStateOf(false)
}

@Composable
fun rememberGyroState(enabled: Boolean, settings: GyroSettings = GyroSettings()): GyroState {
    val state = remember { GyroState() }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestSettings by rememberUpdatedState(settings)
    var resumed by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            resumed = event == Lifecycle.Event.ON_RESUME ||
                (resumed && event != Lifecycle.Event.ON_PAUSE)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(enabled, resumed, context) {
        if (!enabled || !resumed) {
            state.tilt.floatValue = 0f
            state.vertical.floatValue = 0f
            return@DisposableEffect onDispose { }
        }
        val sensorManager =
            context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sensorManager == null || sensor == null) {
            return@DisposableEffect onDispose { }
        }
        var smoothed = 0f
        var smoothedVertical = 0f
        var lastTimestampNs = 0L
        var lastFlipSide = 0
        var flipCount = 0
        var firstFlipAt = 0L
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {

                if (PlayerSheetGate.moving) return
                val settings = latestSettings
                val direction = if (settings.invertDirection) -1f else 1f

                val flatness = abs(event.values.getOrElse(2) { 0f } / 9.81f)
                    .coerceIn(0f, 1f)
                val flatFade = run {
                    val t = ((0.93f - flatness) / 0.21f).coerceIn(0f, 1f)
                    t * t * (3f - 2f * t)
                }
                val linear = (event.values[0] / 9.81f * settings.sensitivity * direction)
                    .coerceIn(-1f, 1f) * flatFade

                val zone = maxOf(
                    if (linear < 0f) settings.leftDeadZone else settings.rightDeadZone,
                    0.08f,
                )
                val deadZoned = if (abs(linear) <= zone) 0f
                    else sign(linear) * (abs(linear) - zone) /
                        (1f - zone).coerceAtLeast(0.01f)
                val raw = linear
                val zoned = when (settings.curve) {
                    GyroCurve.LINEAR -> deadZoned
                    GyroCurve.SOFT -> sign(deadZoned) * sqrt(abs(deadZoned))
                    GyroCurve.SHARP -> deadZoned * abs(deadZoned)
                }

                val dtSec = if (lastTimestampNs == 0L) 1f / 30f
                    else ((event.timestamp - lastTimestampNs) / 1_000_000_000f)
                        .coerceIn(0.001f, 0.25f)
                lastTimestampNs = event.timestamp

                val baseTau = (1f - settings.smoothing).coerceIn(0.05f, 1f) * 0.105f
                val tau = if (abs(zoned) > abs(smoothed)) baseTau * 0.72f
                    else baseTau * 1.25f
                val alpha = 1f - exp(-dtSec / tau)
                smoothed += (zoned - smoothed) * alpha
                if (zoned == 0f && abs(smoothed) < 0.002f) smoothed = 0f
                if (abs(smoothed - state.tilt.floatValue) > EPSILON) {
                    state.tilt.floatValue = smoothed
                }

                val vLinear = ((event.values[1] / 9.81f) - 0.85f)
                    .coerceIn(-1f, 1f) * flatFade

                val vRaw = if (abs(vLinear) <= 0.11f) 0f
                    else (sign(vLinear) * (abs(vLinear) - 0.11f) / 0.85f)
                        .coerceIn(-1f, 1f)
                val vAlpha = 1f - exp(-dtSec / (baseTau * 1.6f))
                smoothedVertical += (vRaw - smoothedVertical) * vAlpha
                if (vRaw == 0f && abs(smoothedVertical) < 0.002f) {
                    smoothedVertical = 0f
                }
                if (abs(smoothedVertical - state.vertical.floatValue) > EPSILON) {
                    state.vertical.floatValue = smoothedVertical
                }

                if (settings.flipMenuEnabled) {
                    val now = event.timestamp / 1_000_000L
                    val side = when {
                        raw > 0.35f -> 1
                        raw < -0.35f -> -1
                        else -> 0
                    }
                    if (side != 0 && side != lastFlipSide) {
                        if (lastFlipSide != 0 && now - firstFlipAt <= 1400L) {
                            flipCount++
                            if (flipCount >= 2) {
                                state.flipMenuVisible.value = true
                                flipCount = 0
                                firstFlipAt = 0L
                            }
                        } else {
                            flipCount = 0
                            firstFlipAt = now
                        }
                        lastFlipSide = side
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        sensorManager.registerListener(listener, sensor, 41_667, 50_000)
        onDispose {
            sensorManager.unregisterListener(listener)
            state.tilt.floatValue = 0f
            state.vertical.floatValue = 0f
        }
    }
    return state
}

private const val EPSILON = 0.004f

@Composable
fun GyroEdgeEffect(
    enabled: Boolean,
    modifier: Modifier = Modifier,
    settings: GyroSettings = GyroSettings(),
    showHiddenMenu: Boolean = true,
    content: @Composable () -> Unit,
) {
    val tuned = remember(settings) { settings.sanitized() }
    val active = enabled && tuned.enabled
    val gyroState = rememberGyroState(active, tuned)
    val bg = MaterialTheme.colorScheme.background

    if (!active) {
        Box(modifier.fillMaxSize()) { content() }
        if (showHiddenMenu) FlipSignature(gyroState)
        return
    }
    Box(modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {

                    val tilt = gyroState.tilt.floatValue

                    val vertical = gyroState.vertical.floatValue *
                        (1f - abs(tilt)).coerceIn(0f, 1f)
                    rotationY = if (tuned.scope == GyroScope.EDGE_ONLY) 0f
                        else -tilt * tuned.foldDegrees
                    rotationX = if (tuned.scope == GyroScope.EDGE_ONLY) 0f
                        else vertical * tuned.verticalBendDegrees * 0.45f
                    translationX = tilt * tuned.parallaxDp * density
                    translationY = vertical * tuned.parallaxDp * 0.4f * density

                    scaleX = 1f + abs(tilt) * 0.014f
                    scaleY = 1f + abs(vertical) * 0.008f
                    cameraDistance = 14f * density
                    transformOrigin = TransformOrigin(
                        0.5f + tilt * 0.35f,
                        0.5f,
                    )
                },
        ) {
            content()
        }
        if (active && tuned.foldWidthDp > 0f && tuned.scope != GyroScope.BEND_ONLY) {

            Box(
                Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val tilt = gyroState.tilt.floatValue
                        if (tilt == 0f && gyroState.vertical.floatValue == 0f) {
                            return@drawBehind
                        }
                        val amount = abs(tilt).coerceIn(0f, 1f)
                        val fadeAlpha = (amount * tuned.blurAmount).coerceIn(0f, 0.97f)

                        val w = tuned.foldWidthDp.dp.toPx() * 1.75f
                        val showRight = when (tuned.edgeSide) {
                            GyroEdgeSide.FAR -> tilt < 0f
                            GyroEdgeSide.NEAR -> tilt > 0f
                            GyroEdgeSide.BOTH -> true
                        }
                        val showLeft = when (tuned.edgeSide) {
                            GyroEdgeSide.FAR -> tilt > 0f
                            GyroEdgeSide.NEAR -> tilt < 0f
                            GyroEdgeSide.BOTH -> true
                        }
                        if (showRight) {
                            val x = size.width - w
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colorStops = Array(33) { i ->
                                        val t = i / 32f
                                        t to bg.copy(alpha = fadeAlpha * seamEase(t))
                                    },
                                    startX = x, endX = size.width,
                                ),
                                topLeft = Offset(x, 0f), size = Size(w, size.height),
                            )
                        }
                        if (showLeft) {
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colorStops = Array(33) { i ->
                                        val t = i / 32f
                                        t to bg.copy(alpha = fadeAlpha * seamEase(1f - t))
                                    },
                                    startX = 0f, endX = w,
                                ),
                                topLeft = Offset(0f, 0f), size = Size(w, size.height),
                            )
                        }

                        val vertical = gyroState.vertical.floatValue *
                            (1f - abs(tilt)).coerceIn(0f, 1f)
                        if (vertical != 0f) {
                            val vAmount = abs(vertical).coerceIn(0f, 1f)
                            val vAlpha = (vAmount * tuned.blurAmount * 0.45f)
                                .coerceIn(0f, 0.6f)
                            val vh = tuned.foldWidthDp.dp.toPx() * 0.45f
                            if (vertical > 0f) {
                                val y = size.height - vh
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        colorStops = Array(17) { i ->
                                            val t = i / 16f
                                            t to bg.copy(alpha = vAlpha * seamEase(t))
                                        },
                                        startY = y, endY = size.height,
                                    ),
                                    topLeft = Offset(0f, y),
                                    size = Size(size.width, vh),
                                )
                            } else {
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        colorStops = Array(17) { i ->
                                            val t = i / 16f
                                            t to bg.copy(alpha = vAlpha * seamEase(1f - t))
                                        },
                                        startY = 0f, endY = vh,
                                    ),
                                    size = Size(size.width, vh),
                                )
                            }
                        }
                        if (tuned.highlightIntensity > 0f) {
                            val hStrength = (amount * tuned.highlightIntensity).coerceIn(0f, 0.85f)
                            val hw = tuned.edgeWidthDp * 1.5f.dp.toPx()

                            if (tilt < 0f) {
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colorStops = Array(17) { i ->
                                            val t = i / 16f
                                            t to Color.White.copy(
                                                alpha = hStrength * seamEase(1f - t),
                                            )
                                        },
                                        startX = 0f, endX = hw,
                                    ),
                                    size = Size(hw, size.height),
                                )
                            } else {
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colorStops = Array(17) { i ->
                                            val t = i / 16f
                                            t to Color.White.copy(
                                                alpha = hStrength * seamEase(t),
                                            )
                                        },
                                        startX = size.width - hw, endX = size.width,
                                    ),
                                    topLeft = Offset(size.width - hw, 0f),
                                    size = Size(hw, size.height),
                                )
                            }
                        }
                    },
            )
        }
        if (showHiddenMenu) FlipSignature(gyroState)
    }
}

private fun seamEase(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    val smooth = c * c * c * (c * (c * 6f - 15f) + 10f)
    return smooth * smooth * (3f - 2f * smooth)
}

@Composable
private fun FlipSignature(gyroState: GyroState) {
    var flipVisible by gyroState.flipMenuVisible
    var tapVisible by AuvelHidden.visible
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(flipVisible, tapVisible) {
        val allowed = com.music.bitchord.data.auvel.AuvelSettings
            .bool("misc.hidden_menu", true)
        if ((flipVisible || tapVisible) && allowed) visible = true
    }
    LaunchedEffect(visible) {
        if (!visible) { flipVisible = false; tapVisible = false }
    }
    if (visible) {

        val tier by AppSettings.performanceTier.collectAsStateWithLifecycle()
        val gyro by AppSettings.gyroSettings.collectAsStateWithLifecycle()
        Box(
            Modifier.fillMaxSize().clickable { visible = false },
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            ) {
                Column(
                    Modifier
                        .clickable(
                            interactionSource = remember {
                                androidx.compose.foundation.interaction.MutableInteractionSource()
                            },
                            indication = null,
                        ) {}
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                ) {
                    AuvelLogo(size = 52.dp)
                    Text(
                        text = com.music.bitchord.data.auvel.AuvelConfig.text("connected.text.hidden_title"),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    PerformanceTier.entries.forEach { option ->
                        Text(
                            text = (if (option == tier) "● " else "○ ") + option.label,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .clickable {
                                    AppSettings.setPerformanceTier(option)
                                }
                                .padding(vertical = 8.dp),
                        )
                    }
                    Text(
                        text = if (gyro.enabled) "Gyro: On" else "Gyro: Off",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .clickable {
                                AppSettings.setGyroSettings(gyro.copy(enabled = !gyro.enabled))
                            }
                            .padding(vertical = 8.dp),
                    )

                    val context = LocalContext.current
                    val settingValues by com.music.bitchord.data.auvel.AuvelSettings.values
                        .collectAsStateWithLifecycle()

                    listOf(
                        Triple("hidden.beast_lock", "Beast lock", "Beast mode will not step down on its own"),
                        Triple("hidden.glass_overdrive", "Glass overdrive", "Glass effect pushed stronger"),
                        Triple("hidden.stats_overlay", "Stats overlay", "App numbers shown on screen"),
                        Triple("hidden.panel", "Hidden panel", "Opens the hidden panel"),
                        Triple("hidden.mood_queue", "Mood queue shuffle", "Pick a mood, next five songs queue up"),
                        Triple("hidden.sleep_fade", "Sleep fade-out timer", "Volume fades out when the timer ends"),
                        Triple("hidden.stats_card", "Listening stats card", "Total plays, top song and top artist"),
                        Triple("hidden.health_report", "App health report", "A quick report on app health"),
                        Triple("appearance.oled_black_player_v2", "OLED black player", "Player goes pure black, cover blur removed"),
                        Triple("appearance.thumb_glow", "Thumb glow", "Soft glow under your thumb on touch"),
                        Triple("appearance.glass_press_dent", "Glass press dent", "Buttons dent softly when pressed, then spring back"),
                    ).forEach { (key, label, subtitle) ->
                        val on = settingValues[key]?.toBooleanStrictOrNull()
                            ?: (key != "appearance.oled_black_player_v2" &&
                                (key.startsWith("appearance.") ||
                                key.startsWith("hidden.mood") ||
                                key == "hidden.sleep_fade" || key == "hidden.stats_card" ||
                                key == "hidden.health_report"))
                        HiddenRow(label, on, subtitle) {
                            com.music.bitchord.data.auvel.AuvelSettings
                                .setBool(key, !on)
                        }
                    }
                    Text(
                        text = "Close",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .clickable { visible = false }
                            .padding(vertical = 10.dp),
                    )
                    Text(
                        text = com.music.bitchord.ui.screens.auvelMemoryLine(context),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                    Text(
                        text = com.music.bitchord.data.auvel.AuvelConfig.text("connected.text.optimized_line"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun HiddenRow(
    label: String,
    on: Boolean,
    subtitle: String? = null,
    onToggle: () -> Unit,
) {
    Column(
        Modifier.clickable(onClick = onToggle).padding(vertical = 6.dp),
    ) {
        Text(
            text = (if (on) "● " else "○ ") + label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun PlayerGyroFold(content: @Composable () -> Unit) {
    val tier by AppSettings.performanceTier.collectAsStateWithLifecycle()
    val gyro by AppSettings.gyroSettings.collectAsStateWithLifecycle()
    GyroEdgeEffect(
        enabled = tier != PerformanceTier.EVERLASTING,
        settings = gyro,
        showHiddenMenu = false,
        content = content,
    )
}
