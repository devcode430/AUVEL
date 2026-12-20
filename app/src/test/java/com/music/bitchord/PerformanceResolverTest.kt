package com.music.bitchord

import com.music.bitchord.data.performance.GyroSettings
import com.music.bitchord.data.performance.PerformanceTier
import com.music.bitchord.data.performance.UserPerformanceSettings
import com.music.bitchord.data.performance.resolvePerformance
import com.music.bitchord.data.settings.AudioQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformanceResolverTest {

    private val maxedUser = UserPerformanceSettings(
        audioQualityWifi = AudioQuality.LOSSLESS,
        audioQualityCellular = AudioQuality.LOSSLESS,
        animatedCanvas = true,
        canvasOverCellular = true,
        liquidGlass = true,
        glassPerformance = false,
        progressiveBlur = true,
        reduceDynamicBlur = false,
        reduceAnimation = false,
        lyricsBlur = true,
        autoplay = true,
    )

    @Test
    fun `balanced caps quality at high wifi medium cellular and kills canvas`() {
        val e = resolvePerformance(maxedUser, PerformanceTier.BALANCED)
        assertEquals(AudioQuality.HIGH, e.audioQualityWifi)
        assertEquals(AudioQuality.MEDIUM, e.audioQualityCellular)
        assertFalse(e.animatedCanvas)
        assertFalse(e.canvasOverCellular)
        assertTrue(e.liquidGlass)
        assertTrue(e.glassPerformance)
        assertFalse(e.progressiveBlur)
        assertFalse(e.lyricsBlur)
        assertTrue(e.autoplay)
    }

    @Test
    fun `everlasting caps quality at medium wifi low cellular and sleeps visuals`() {
        val e = resolvePerformance(maxedUser, PerformanceTier.EVERLASTING)
        assertEquals(AudioQuality.MEDIUM, e.audioQualityWifi)
        assertEquals(AudioQuality.LOW, e.audioQualityCellular)
        assertFalse(e.animatedCanvas)
        assertFalse(e.liquidGlass)
        assertTrue(e.reduceDynamicBlur)
        assertTrue(e.reduceAnimation)
        assertFalse(e.lyricsBlur)
        assertFalse(e.autoplay)
    }

    @Test
    fun `a tier never raises quality above the user ceiling`() {
        val lowUser = maxedUser.copy(
            audioQualityWifi = AudioQuality.LOW,
            audioQualityCellular = AudioQuality.LOW,
        )
        for (tier in PerformanceTier.entries) {
            val e = resolvePerformance(lowUser, tier)
            assertEquals(AudioQuality.LOW, e.audioQualityWifi)
            assertEquals(AudioQuality.LOW, e.audioQualityCellular)
        }
    }

    @Test
    fun `a tier never forces expensive features on`() {
        val offUser = maxedUser.copy(
            animatedCanvas = false,
            liquidGlass = false,
            autoplay = false,
        )
        for (tier in PerformanceTier.entries) {
            val e = resolvePerformance(offUser, tier)
            assertFalse(e.animatedCanvas)
            assertFalse(e.liquidGlass)
            assertFalse(e.autoplay)
        }
    }

    @Test
    fun `resolving never mutates the user snapshot`() {
        val before = maxedUser.copy()
        PerformanceTier.entries.forEach { resolvePerformance(maxedUser, it) }
        assertEquals(before, maxedUser)
    }

    @Test
    fun `unknown stored tier falls back to balanced`() {
        assertEquals(PerformanceTier.BALANCED, PerformanceTier.fromStored(null))
        assertEquals(PerformanceTier.BALANCED, PerformanceTier.fromStored("BEAST"))
        assertEquals(PerformanceTier.BALANCED, PerformanceTier.fromStored("garbage"))
        assertEquals(PerformanceTier.EVERLASTING, PerformanceTier.fromStored("EVERLASTING"))
    }

    @Test
    fun `gyro defaults are the tuned values and extremes clamp safe`() {
        val d = GyroSettings()
        assertTrue(d.enabled)
        assertEquals(2.5f, d.bendDegrees, 0f)
        assertEquals(28f, d.edgeWidthDp, 0f)
        assertEquals(0.55f, d.edgeOpacity, 0f)

        assertEquals(6f, d.foldDegrees, 0f)
        assertEquals(64f, d.foldWidthDp, 0f)
        assertEquals(0.85f, d.blurAmount, 0f)
        val wild = GyroSettings(
            bendDegrees = 90f, edgeWidthDp = 999f, edgeOpacity = 5f,
            deadZone = 1f, smoothing = 0f, sensitivity = 99f,
            foldDegrees = 90f, foldWidthDp = 999f, blurAmount = 5f,
        ).sanitized()
        assertEquals(GyroSettings.MAX_BEND_DEGREES, wild.bendDegrees, 0f)
        assertEquals(GyroSettings.MAX_EDGE_WIDTH_DP, wild.edgeWidthDp, 0f)
        assertEquals(GyroSettings.MAX_EDGE_OPACITY, wild.edgeOpacity, 0f)
        assertEquals(GyroSettings.MAX_DEAD_ZONE, wild.deadZone, 0f)
        assertEquals(GyroSettings.MIN_SMOOTHING, wild.smoothing, 0f)
        assertEquals(GyroSettings.MAX_SENSITIVITY, wild.sensitivity, 0f)
        assertEquals(GyroSettings.MAX_FOLD_DEGREES, wild.foldDegrees, 0f)
        assertEquals(GyroSettings.MAX_FOLD_WIDTH_DP, wild.foldWidthDp, 0f)
        assertEquals(GyroSettings.MAX_BLUR_AMOUNT, wild.blurAmount, 0f)
    }
}
