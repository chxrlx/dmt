package dev.jyotiraditya.dmt.presentation.nowplaying

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import dev.jyotiraditya.dmt.domain.model.AmbientScene
import dev.jyotiraditya.dmt.ui.theme.Dark
import dev.jyotiraditya.dmt.ui.theme.Night
import dev.jyotiraditya.dmt.util.AtmospherePalette

/** WCAG-weighted relative luminance in `0f..1f`. */
internal fun Color.relativeLuma(): Float =
    red * 0.2126f + green * 0.7152f + blue * 0.0722f

/** Matches [dev.jyotiraditya.dmt.ui.theme.inkOn]: fields above 0.42 use dark ink text. */
internal fun Color.isLightField(): Boolean = relativeLuma() > 0.42f

/** Approximate sRGB channel spread used to detect monochrome/neutral covers. */
internal fun Color.chroma(): Float = maxOf(red, green, blue) - minOf(red, green, blue)

/** Classic nocturnal ground fill when cover scene tinting is disabled. */
internal fun classicSceneGround(scene: AmbientScene): Color =
    when (scene) {
        AmbientScene.STORM -> StormNight
        AmbientScene.NEBULA -> NebulaVoid
        AmbientScene.AURORA -> AuroraNight
        AmbientScene.WINDOW_RAIN -> WindowGlassNight
        AmbientScene.RAINY_CHILL -> RainyNight
        AmbientScene.SUNLIT -> SunlitDusk
        AmbientScene.EMBERS -> EmberCharcoal
        AmbientScene.SNOWFALL -> WinterNight
        AmbientScene.AUTO, AmbientScene.NONE -> Night
    }

/** Cover-harmonized canvas ground when cover scene tinting is enabled. */
internal fun tintedSceneGround(coverField: Color, scene: AmbientScene): Color {
    val safe = coverField.copy(alpha = 1f)
    if (scene == AmbientScene.NONE || scene == AmbientScene.AUTO) return safe
    if (safe.isLightField()) return safe
    return lerp(safe, classicSceneGround(scene), 0.16f)
}

/**
 * Unified tonal & chromatic palette resolved from cover field + artwork atmosphere + toggle state.
 * Drives both dark cover-keyed scenes and light/monochrome inverted-contrast scenes.
 */
internal data class SceneTintPalette(
    val field: Color,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val lightMode: Float,
    val inkCore: Color,
    val inkGlow: Color,
    val inkRim: Color,
    val tintStrength: Float,
) {
    val isLight: Boolean get() = lightMode > 0.5f
}

internal fun resolveSceneTintPalette(
    coverField: Color,
    atmosphere: AtmospherePalette,
    tintStrength: Float,
): SceneTintPalette {
    val t = tintStrength.coerceIn(0f, 1f)
    val safeField = coverField.copy(alpha = 1f)
    val basePrimary = atmosphere.primary.copy(alpha = 1f)
    val baseSecondary = atmosphere.secondary.copy(alpha = 1f)
    val baseTertiary = atmosphere.tertiary.copy(alpha = 1f)
    val isMonochrome = safeField.chroma() < 0.09f && basePrimary.chroma() < 0.09f

    val primary =
        if (isMonochrome) {
            if (safeField.isLightField()) {
                lerp(safeField, Color(0xFF1C2028), 0.78f)
            } else {
                lerp(safeField, Color(0xFFDCE2EC), 0.72f)
            }
        } else {
            basePrimary
        }

    val secondary =
        if (isMonochrome) {
            lerp(Dark, safeField, 0.28f)
        } else {
            baseSecondary
        }

    val tertiary =
        if (isMonochrome) {
            if (safeField.isLightField()) {
                lerp(safeField, Color.White, 0.72f)
            } else {
                Color(0xFF9EA6B2)
            }
        } else {
            baseTertiary
        }

    val rawLight = ((safeField.relativeLuma() - 0.36f) / 0.22f).coerceIn(0f, 1f)
    val lightMode = rawLight * t

    val hueAnchor = if (isMonochrome) safeField else primary
    val deepCoverShade =
        Color(
            red = (hueAnchor.red * 0.24f).coerceIn(0f, 1f),
            green = (hueAnchor.green * 0.24f).coerceIn(0f, 1f),
            blue = (hueAnchor.blue * 0.24f).coerceIn(0f, 1f),
            alpha = 1f,
        )

    val luminousCore = lerp(Color.White, primary, 0.38f * t)
    val darkInkCore = lerp(Color(0xFF07080B), deepCoverShade, if (isMonochrome) 0.16f else 0.32f)
    val inkCore = lerp(luminousCore, darkInkCore, lightMode)

    val luminousGlow = lerp(Color(0xFF7CC6FF), primary, 0.85f * t)
    val darkInkGlow = lerp(Color(0xFF232730), deepCoverShade, 0.42f)
    val inkGlow = lerp(luminousGlow, darkInkGlow, lightMode)

    val luminousRim = lerp(Color(0xFFDCEBFF), secondary, 0.65f * t)
    val darkInkRim = lerp(Color(0xFF15181F), deepCoverShade, 0.30f)
    val inkRim = lerp(luminousRim, darkInkRim, lightMode)

    return SceneTintPalette(
        field = safeField,
        primary = primary,
        secondary = secondary,
        tertiary = tertiary,
        lightMode = lightMode,
        inkCore = inkCore,
        inkGlow = inkGlow,
        inkRim = inkRim,
        tintStrength = t,
    )
}
