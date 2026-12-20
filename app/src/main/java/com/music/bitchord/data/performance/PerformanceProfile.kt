package com.music.bitchord.data.performance

import com.music.bitchord.data.settings.AudioQuality

enum class PerformanceTier(val label: String, val detail: String) {
    EVERLASTING(
        "Everlasting",
        "Music only. Smallest battery use.",
    ),
    BALANCED(
        "Balanced",
        "Everyday 2–3 hour session. Full look, smooth, no heat anxiety.",
    ),
    FULL_GLASS(
        "Full Glass",
        "Showpiece. Real glass, canvas on Wi-Fi.",
    ),
    BEAST(
        "Beast",
        "Everything maxed. Your settings, uncapped.",
    ),
    ;

    companion object {

        fun fromStored(name: String?): PerformanceTier =
            entries.firstOrNull { it.name == name } ?: BALANCED
    }
}

data class UserPerformanceSettings(
    val audioQualityWifi: AudioQuality,
    val audioQualityCellular: AudioQuality,
    val animatedCanvas: Boolean,
    val canvasOverCellular: Boolean,
    val liquidGlass: Boolean,
    val glassPerformance: Boolean,
    val progressiveBlur: Boolean,
    val reduceDynamicBlur: Boolean,
    val reduceAnimation: Boolean,
    val lyricsBlur: Boolean,
    val autoplay: Boolean,
)

data class EffectivePerformanceSettings(
    val tier: PerformanceTier,
    val audioQualityWifi: AudioQuality,
    val audioQualityCellular: AudioQuality,
    val animatedCanvas: Boolean,
    val canvasOverCellular: Boolean,
    val liquidGlass: Boolean,
    val glassPerformance: Boolean,
    val progressiveBlur: Boolean,
    val reduceDynamicBlur: Boolean,
    val reduceAnimation: Boolean,
    val lyricsBlur: Boolean,
    val autoplay: Boolean,
)

private fun AudioQuality.cappedAt(cap: AudioQuality): AudioQuality =
    if (ordinal > cap.ordinal) cap else this

fun resolvePerformance(
    user: UserPerformanceSettings,
    tier: PerformanceTier,
): EffectivePerformanceSettings = when (tier) {
    PerformanceTier.BALANCED -> EffectivePerformanceSettings(
        tier = tier,

        audioQualityWifi = user.audioQualityWifi.cappedAt(AudioQuality.HIGH),
        audioQualityCellular = user.audioQualityCellular.cappedAt(AudioQuality.MEDIUM),

        animatedCanvas = user.animatedCanvas,
        canvasOverCellular = false,

        liquidGlass = user.liquidGlass,
        glassPerformance = true,

        progressiveBlur = user.progressiveBlur,
        reduceDynamicBlur = user.reduceDynamicBlur,
        reduceAnimation = user.reduceAnimation,
        lyricsBlur = user.lyricsBlur,

        autoplay = user.autoplay,
    )

    PerformanceTier.EVERLASTING -> EffectivePerformanceSettings(
        tier = tier,

        audioQualityWifi = user.audioQualityWifi.cappedAt(AudioQuality.MEDIUM),
        audioQualityCellular = user.audioQualityCellular.cappedAt(AudioQuality.LOW),
        animatedCanvas = false,
        canvasOverCellular = false,

        liquidGlass = false,
        glassPerformance = true,
        progressiveBlur = false,
        reduceDynamicBlur = true,

        reduceAnimation = true,
        lyricsBlur = false,

        autoplay = false,
    )

    PerformanceTier.FULL_GLASS -> EffectivePerformanceSettings(
        tier = tier,
        audioQualityWifi = user.audioQualityWifi,
        audioQualityCellular = user.audioQualityCellular.cappedAt(AudioQuality.HIGH),
        animatedCanvas = user.animatedCanvas,
        canvasOverCellular = false,
        liquidGlass = user.liquidGlass,
        glassPerformance = false,
        progressiveBlur = user.progressiveBlur,
        reduceDynamicBlur = user.reduceDynamicBlur,
        reduceAnimation = user.reduceAnimation,
        lyricsBlur = user.lyricsBlur,
        autoplay = user.autoplay,
    )

    PerformanceTier.BEAST -> EffectivePerformanceSettings(
        tier = tier,
        audioQualityWifi = user.audioQualityWifi,
        audioQualityCellular = user.audioQualityCellular,
        animatedCanvas = user.animatedCanvas,
        canvasOverCellular = user.canvasOverCellular,
        liquidGlass = user.liquidGlass,
        glassPerformance = false,
        progressiveBlur = user.progressiveBlur,
        reduceDynamicBlur = user.reduceDynamicBlur,
        reduceAnimation = user.reduceAnimation,
        lyricsBlur = user.lyricsBlur,
        autoplay = user.autoplay,
    )
}
