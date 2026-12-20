package com.music.bitchord.ui.player

import android.os.Build
import android.os.SystemClock
import android.view.View
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.activity.compose.BackHandler
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.platform.LocalContext

internal actual fun uptimeMillis(): Long = SystemClock.uptimeMillis()

internal actual val renderEffectBlurSupported: Boolean
    get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

internal actual val supportsLyricStripMarquee: Boolean = true

@Composable
internal actual fun KeepScreenOn(enabled: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, enabled) {
        view.keepScreenOn = enabled
        onDispose { view.keepScreenOn = false }
    }
}

@Composable
internal actual fun appLanguageTag(): String {
    val context = LocalContext.current
    return AppCompatDelegate.getApplicationLocales().get(0)?.toLanguageTag()
        ?.takeIf { it.isNotBlank() }
        ?: context.resources.configuration.locales.get(0).toLanguageTag()
}

@Composable
actual fun PlayerBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val view = LocalView.current
        DisposableEffect(view, enabled) {
            val callback = if (enabled) OverlayBack.register(view, onBack) else null
            onDispose { OverlayBack.unregister(view, callback) }
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private object OverlayBack {

    fun register(view: View, onBack: () -> Unit): Any? {
        val dispatcher = view.findOnBackInvokedDispatcher() ?: return null
        val callback = OnBackInvokedCallback { onBack() }
        dispatcher.registerOnBackInvokedCallback(
            OnBackInvokedDispatcher.PRIORITY_OVERLAY,
            callback,
        )
        return callback
    }

    fun unregister(view: View, callback: Any?) {
        if (callback !is OnBackInvokedCallback) return
        view.findOnBackInvokedDispatcher()?.unregisterOnBackInvokedCallback(callback)
    }
}

internal actual val drawerFollowsListScroll: Boolean get() = true

internal actual fun DrawScope.clipShiftedDown(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    dy: Float,
    block: DrawScope.() -> Unit,
) {
    clipRect(left = left, top = top, right = right, bottom = bottom) {
        translate(top = dy) { block() }
    }
}

@Composable
internal actual fun rememberDeviceTilt():
    androidx.compose.runtime.State<androidx.compose.ui.geometry.Offset> {
    val context = LocalContext.current
    val tilt = androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(androidx.compose.ui.geometry.Offset.Zero)
    }
    DisposableEffect(context) {
        val manager = context.getSystemService(android.content.Context.SENSOR_SERVICE)
            as? android.hardware.SensorManager
        val sensor = manager?.getDefaultSensor(android.hardware.Sensor.TYPE_GRAVITY)
        var smoothX = 0f
        var smoothY = 0f
        var lastNs = 0L
        val listener = object : android.hardware.SensorEventListener {
            override fun onSensorChanged(event: android.hardware.SensorEvent) {

                val flatness = kotlin.math.abs(
                    event.values.getOrElse(2) { 0f } / 9.81f,
                ).coerceIn(0f, 1f)
                val fadeT = ((0.93f - flatness) / 0.21f).coerceIn(0f, 1f)
                val flatFade = fadeT * fadeT * (3f - 2f * fadeT)

                fun zoned(v: Float, zone: Float): Float =
                    if (kotlin.math.abs(v) <= zone) 0f
                    else kotlin.math.sign(v) * (kotlin.math.abs(v) - zone) /
                        (1f - zone).coerceAtLeast(0.01f)
                val rawX = (event.values[0] / 9.81f).coerceIn(-1f, 1f) * flatFade
                val rawY = ((event.values[1] / 9.81f) - 0.55f)
                    .coerceIn(-1f, 1f) * flatFade
                val dx = zoned(rawX, 0.07f)
                val dy = zoned(rawY, 0.09f)
                val dtSec = if (lastNs == 0L) 1f / 24f
                    else ((event.timestamp - lastNs) / 1_000_000_000f)
                        .coerceIn(0.001f, 0.25f)
                lastNs = event.timestamp

                val tauX = if (kotlin.math.abs(dx) > kotlin.math.abs(smoothX)) {
                    0.065f
                } else {
                    0.11f
                }
                val alphaX = 1f - kotlin.math.exp(-dtSec / tauX)
                val alphaY = 1f - kotlin.math.exp(-dtSec / 0.16f)
                smoothX += (dx - smoothX) * alphaX
                smoothY += (dy * 0.55f - smoothY) * alphaY
                if (dx == 0f && kotlin.math.abs(smoothX) < 0.002f) smoothX = 0f
                if (dy == 0f && kotlin.math.abs(smoothY) < 0.002f) smoothY = 0f
                val next = androidx.compose.ui.geometry.Offset(smoothX, smoothY)
                if (kotlin.math.abs(next.x - tilt.value.x) > 0.004f ||
                    kotlin.math.abs(next.y - tilt.value.y) > 0.004f
                ) {
                    tilt.value = next
                }
            }

            override fun onAccuracyChanged(sensor: android.hardware.Sensor?, accuracy: Int) = Unit
        }
        if (sensor != null) {

            manager.registerListener(listener, sensor, 41_667, 50_000)
        }
        onDispose {
            manager?.unregisterListener(listener)
            tilt.value = androidx.compose.ui.geometry.Offset.Zero
        }
    }
    return tilt
}
