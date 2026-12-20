package com.music.bitchord.data.performance

enum class GyroScope(val label: String) {
    WHOLE_APP("Whole app"), BEND_ONLY("Bend only"), EDGE_ONLY("Edge only");
    fun next() = entries[(ordinal + 1) % entries.size]
    companion object { fun fromStored(n: String?) = entries.firstOrNull { it.name == n } ?: WHOLE_APP }
}
enum class GyroEdgeSide(val label: String) {
    FAR("Far edge"), NEAR("Near edge"), BOTH("Both edges");
    fun next() = entries[(ordinal + 1) % entries.size]
    companion object { fun fromStored(n: String?) = entries.firstOrNull { it.name == n } ?: FAR }
}
enum class GyroGlowColor(val label: String) {
    THEME("Theme"), ACCENT("Accent"), WHITE("White"), BLACK("Black");
    fun next() = entries[(ordinal + 1) % entries.size]
    companion object { fun fromStored(n: String?) = entries.firstOrNull { it.name == n } ?: THEME }
}
enum class GyroCurve(val label: String) {
    LINEAR("Linear"), SOFT("Soft"), SHARP("Sharp");
    fun next() = entries[(ordinal + 1) % entries.size]
    companion object { fun fromStored(n: String?) = entries.firstOrNull { it.name == n } ?: LINEAR }
}

data class GyroSettings(
    val enabled: Boolean = true,
    val bendDegrees: Float = DEFAULT_BEND_DEGREES,
    val edgeWidthDp: Float = DEFAULT_EDGE_WIDTH_DP,
    val edgeOpacity: Float = DEFAULT_EDGE_OPACITY,
    val deadZone: Float = DEFAULT_DEAD_ZONE,
    val smoothing: Float = DEFAULT_SMOOTHING,
    val sensitivity: Float = DEFAULT_SENSITIVITY,
    val invertDirection: Boolean = false,

    val scope: GyroScope = GyroScope.WHOLE_APP,
    val edgeSide: GyroEdgeSide = GyroEdgeSide.FAR,
    val glowColor: GyroGlowColor = GyroGlowColor.THEME,
    val curve: GyroCurve = GyroCurve.LINEAR,
    val parallaxDp: Float = 0f,
    val verticalBendDegrees: Float = DEFAULT_VERTICAL_BEND_DEGREES,
    val highlightIntensity: Float = 0f,
    val leftDeadZone: Float = DEFAULT_DEAD_ZONE,
    val rightDeadZone: Float = DEFAULT_DEAD_ZONE,
    val flipMenuEnabled: Boolean = true,

    val foldDegrees: Float = DEFAULT_FOLD_DEGREES,
    val foldWidthDp: Float = DEFAULT_FOLD_WIDTH_DP,
    val blurAmount: Float = DEFAULT_BLUR_AMOUNT,
) {
    fun sanitized(): GyroSettings = copy(
        bendDegrees = bendDegrees.coerceIn(0f, MAX_BEND_DEGREES),
        edgeWidthDp = edgeWidthDp.coerceIn(0f, MAX_EDGE_WIDTH_DP),
        edgeOpacity = edgeOpacity.coerceIn(0f, MAX_EDGE_OPACITY),
        deadZone = deadZone.coerceIn(0f, MAX_DEAD_ZONE),
        smoothing = smoothing.coerceIn(MIN_SMOOTHING, MAX_SMOOTHING),
        sensitivity = sensitivity.coerceIn(MIN_SENSITIVITY, MAX_SENSITIVITY),
        parallaxDp = parallaxDp.coerceIn(0f, MAX_PARALLAX_DP),
        verticalBendDegrees = verticalBendDegrees.coerceIn(0f, MAX_BEND_DEGREES),
        highlightIntensity = highlightIntensity.coerceIn(0f, MAX_EDGE_OPACITY),
        leftDeadZone = leftDeadZone.coerceIn(0f, MAX_DEAD_ZONE),
        rightDeadZone = rightDeadZone.coerceIn(0f, MAX_DEAD_ZONE),
        foldDegrees = foldDegrees.coerceIn(0f, MAX_FOLD_DEGREES),
        foldWidthDp = foldWidthDp.coerceIn(0f, MAX_FOLD_WIDTH_DP),
        blurAmount = blurAmount.coerceIn(0f, MAX_BLUR_AMOUNT),
    )

    companion object {
        const val DEFAULT_BEND_DEGREES = 2.5f
        const val MAX_BEND_DEGREES = 6f
        const val DEFAULT_EDGE_WIDTH_DP = 28f
        const val MAX_EDGE_WIDTH_DP = 64f
        const val DEFAULT_EDGE_OPACITY = 0.55f
        const val MAX_EDGE_OPACITY = 0.85f
        const val DEFAULT_DEAD_ZONE = 0.03f
        const val MAX_DEAD_ZONE = 0.25f
        const val DEFAULT_SMOOTHING = 0.22f
        const val MIN_SMOOTHING = 0.02f
        const val MAX_SMOOTHING = 0.6f
        const val DEFAULT_SENSITIVITY = 1f
        const val MIN_SENSITIVITY = 0.3f
        const val MAX_SENSITIVITY = 2.5f
        const val MAX_PARALLAX_DP = 24f

        const val DEFAULT_FOLD_DEGREES = 6f

        const val DEFAULT_VERTICAL_BEND_DEGREES = 4f
        const val MAX_FOLD_DEGREES = 14f
        const val DEFAULT_FOLD_WIDTH_DP = 64f
        const val MAX_FOLD_WIDTH_DP = 96f
        const val DEFAULT_BLUR_AMOUNT = 0.85f
        const val MAX_BLUR_AMOUNT = 1f
    }
}
