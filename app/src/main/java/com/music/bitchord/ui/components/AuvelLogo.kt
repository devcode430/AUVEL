package com.music.bitchord.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.auvel.AuvelSettings
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

val AUVEL_LOGO_DESIGNS = listOf(
    "AUVÉL wave",
    "Ringed planet wave",
    "Crescent moon play",
    "D waveform",
    "Vinyl constellation",
    "Headphone halo",
    "Terminal wave",
        "Folded page note",
)

@Composable
fun AuvelLogo(modifier: Modifier = Modifier, size: Dp = 44.dp) {
    val values by AuvelSettings.values.collectAsStateWithLifecycle()
    val design = values["appearance.logo_design"] ?: AUVEL_LOGO_DESIGNS.first()
    AuvelLogoMark(design, modifier.size(size))
}

@Composable
fun AuvelLogoMark(design: String, modifier: Modifier = Modifier) {
    if (design == "AUVÉL wave") {

        androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(
                com.music.bitchord.R.drawable.auvel_logo,
            ),
            contentDescription = "AUVÉL",
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = modifier.clip(
                androidx.compose.foundation.shape.RoundedCornerShape(22),
            ),
        )
        return
    }
    val accent = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val background = MaterialTheme.colorScheme.background
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val c = Offset(w / 2f, h / 2f)
        val r = minOf(w, h) / 2f
        val violet = Color(0xFF8B5CF6)
        val cyan = Color(0xFF22D3EE)
        val cream = Color(0xFFF5EFE0)
        when (design) {
            "Crescent moon play" -> {
                drawCircle(cream, r * 0.78f, c)
                drawCircle(background, r * 0.66f, Offset(c.x + r * 0.38f, c.y - r * 0.22f))
                val tri = Path().apply {
                    moveTo(c.x - r * 0.28f, c.y - r * 0.34f)
                    lineTo(c.x - r * 0.28f, c.y + r * 0.34f)
                    lineTo(c.x + r * 0.34f, c.y)
                    close()
                }
                drawPath(tri, violet)
                drawCircle(cyan, r * 0.07f, Offset(c.x + r * 0.62f, c.y - r * 0.58f))
                drawCircle(cyan, r * 0.05f, Offset(c.x + r * 0.78f, c.y - r * 0.30f))
            }
            "D waveform" -> {
                val dPath = Path().apply {
                    moveTo(c.x - r * 0.55f, c.y - r * 0.72f)
                    lineTo(c.x - r * 0.05f, c.y - r * 0.72f)
                    cubicTo(
                        c.x + r * 0.75f, c.y - r * 0.72f,
                        c.x + r * 0.75f, c.y + r * 0.72f,
                        c.x - r * 0.05f, c.y + r * 0.72f,
                    )
                    lineTo(c.x - r * 0.55f, c.y + r * 0.72f)
                    close()
                }
                drawPath(dPath, Brush.linearGradient(listOf(violet, cyan)), style = Stroke(r * 0.16f))
                val bars = listOf(0.30f, 0.55f, 0.80f, 0.45f)
                bars.forEachIndexed { i, frac ->
                    val x = c.x - r * 0.28f + i * r * 0.24f
                    drawLine(
                        cream, Offset(x, c.y - r * frac * 0.55f),
                        Offset(x, c.y + r * frac * 0.55f),
                        strokeWidth = r * 0.11f, cap = StrokeCap.Round,
                    )
                }
            }
            "Vinyl constellation" -> {
                drawCircle(Color(0xFF14141C), r * 0.88f, c)
                drawCircle(violet.copy(alpha = 0.55f), r * 0.70f, c, style = Stroke(r * 0.03f))
                drawCircle(cyan.copy(alpha = 0.45f), r * 0.52f, c, style = Stroke(r * 0.03f))
                drawCircle(violet, r * 0.30f, c)
                drawCircle(cream, r * 0.09f, c)
                val stars = listOf(
                    Offset(c.x - r * 0.55f, c.y - r * 0.45f),
                    Offset(c.x + r * 0.20f, c.y - r * 0.62f),
                    Offset(c.x + r * 0.60f, c.y - r * 0.10f),
                    Offset(c.x - r * 0.30f, c.y + r * 0.58f),
                )
                for (i in 0 until stars.size - 1) {
                    drawLine(cream.copy(alpha = 0.6f), stars[i], stars[i + 1], r * 0.025f)
                }
                stars.forEach { drawCircle(cream, r * 0.05f, it) }
            }
            "Headphone halo" -> {
                rotate(-14f, Offset(c.x, c.y - r * 0.72f)) {
                    drawOval(
                        Brush.linearGradient(listOf(Color(0xFFFACC15), cream)),
                        topLeft = Offset(c.x - r * 0.52f, c.y - r * 0.92f),
                        size = Size(r * 1.04f, r * 0.40f),
                        style = Stroke(r * 0.09f),
                    )
                }
                drawArc(
                    onSurface, 180f, 180f, false,
                    topLeft = Offset(c.x - r * 0.68f, c.y - r * 0.55f),
                    size = Size(r * 1.36f, r * 1.30f),
                    style = Stroke(r * 0.13f, cap = StrokeCap.Round),
                )
                drawRoundRect(
                    violet, Offset(c.x - r * 0.82f, c.y + r * 0.02f),
                    Size(r * 0.34f, r * 0.62f), CornerRadius(r * 0.16f),
                )
                drawRoundRect(
                    cyan, Offset(c.x + r * 0.48f, c.y + r * 0.02f),
                    Size(r * 0.34f, r * 0.62f), CornerRadius(r * 0.16f),
                )
            }
            "Terminal wave" -> {
                drawRoundRect(
                    Color(0xFF0B0F14), Offset(c.x - r * 0.88f, c.y - r * 0.68f),
                    Size(r * 1.76f, r * 1.36f), CornerRadius(r * 0.18f),
                )
                drawRoundRect(
                    Color(0xFF4ADE80).copy(alpha = 0.7f),
                    Offset(c.x - r * 0.88f, c.y - r * 0.68f),
                    Size(r * 1.76f, r * 1.36f), CornerRadius(r * 0.18f),
                    style = Stroke(r * 0.05f),
                )

                val prompt = Path().apply {
                    moveTo(c.x - r * 0.62f, c.y - r * 0.28f)
                    lineTo(c.x - r * 0.30f, c.y)
                    lineTo(c.x - r * 0.62f, c.y + r * 0.28f)
                }
                drawPath(prompt, Color(0xFF4ADE80), style = Stroke(r * 0.11f, cap = StrokeCap.Round))
                drawLine(
                    Color(0xFF4ADE80), Offset(c.x - r * 0.18f, c.y + r * 0.30f),
                    Offset(c.x + r * 0.10f, c.y + r * 0.30f),
                    strokeWidth = r * 0.11f, cap = StrokeCap.Round,
                )
                val bars = listOf(0.35f, 0.70f, 0.50f)
                bars.forEachIndexed { i, frac ->
                    val x = c.x + r * 0.30f + i * r * 0.22f
                    drawLine(
                        cyan, Offset(x, c.y - r * frac * 0.5f),
                        Offset(x, c.y + r * frac * 0.5f),
                        strokeWidth = r * 0.10f, cap = StrokeCap.Round,
                    )
                }
            }
            "Folded page note" -> {
                val page = Path().apply {
                    moveTo(c.x - r * 0.62f, c.y - r * 0.78f)
                    lineTo(c.x + r * 0.30f, c.y - r * 0.78f)
                    lineTo(c.x + r * 0.62f, c.y - r * 0.46f)
                    lineTo(c.x + r * 0.62f, c.y + r * 0.78f)
                    lineTo(c.x - r * 0.62f, c.y + r * 0.78f)
                    close()
                }
                drawPath(page, cream)
                val fold = Path().apply {
                    moveTo(c.x + r * 0.30f, c.y - r * 0.78f)
                    lineTo(c.x + r * 0.30f, c.y - r * 0.46f)
                    lineTo(c.x + r * 0.62f, c.y - r * 0.46f)
                    close()
                }
                drawPath(fold, violet.copy(alpha = 0.55f))

                drawLine(
                    violet.copy(alpha = 0.35f), Offset(c.x, c.y - r * 0.78f),
                    Offset(c.x, c.y + r * 0.78f), strokeWidth = r * 0.04f,
                )
                drawCircle(violet, r * 0.16f, Offset(c.x - r * 0.18f, c.y + r * 0.38f))
                drawLine(
                    violet, Offset(c.x - r * 0.03f, c.y + r * 0.38f),
                    Offset(c.x - r * 0.03f, c.y - r * 0.30f),
                    strokeWidth = r * 0.08f, cap = StrokeCap.Round,
                )
                drawLine(
                    violet, Offset(c.x - r * 0.03f, c.y - r * 0.30f),
                    Offset(c.x + r * 0.30f, c.y - r * 0.16f),
                    strokeWidth = r * 0.08f, cap = StrokeCap.Round,
                )
            }
            else -> {
                drawCircle(
                    Brush.radialGradient(listOf(Color(0xFFC4B5FD), violet, Color(0xFF4C1D95))),
                    r * 0.52f, c,
                )

                rotate(-18f, c) {
                    val bars = 28
                    for (i in 0 until bars) {
                        val angle = i * 2.0 * PI / bars
                        val ex = c.x + (r * 0.88f * cos(angle)).toFloat()
                        val ey = c.y + (r * 0.34f * sin(angle)).toFloat()
                        val len = r * (0.10f + 0.16f * kotlin.math.abs(sin(angle * 3)).toFloat())
                        val dirx = cos(angle).toFloat()
                        val diry = sin(angle).toFloat() * 0.4f
                        drawLine(
                            if (i % 2 == 0) cyan else cream,
                            Offset(ex - dirx * len / 2, ey - diry * len / 2),
                            Offset(ex + dirx * len / 2, ey + diry * len / 2),
                            strokeWidth = r * 0.055f, cap = StrokeCap.Round,
                        )
                    }
                }
                drawCircle(cream, r * 0.06f, Offset(c.x + r * 0.66f, c.y - r * 0.66f))
            }
        }
    }
}
