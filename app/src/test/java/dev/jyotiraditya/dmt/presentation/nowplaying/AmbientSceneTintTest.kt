package dev.jyotiraditya.dmt.presentation.nowplaying

import androidx.compose.ui.graphics.Color
import dev.jyotiraditya.dmt.domain.model.AmbientScene
import dev.jyotiraditya.dmt.domain.model.PlayerStyle
import dev.jyotiraditya.dmt.ui.theme.Dark
import dev.jyotiraditya.dmt.ui.theme.Ink
import dev.jyotiraditya.dmt.ui.theme.Night
import dev.jyotiraditya.dmt.ui.theme.inkOn
import dev.jyotiraditya.dmt.util.AtmospherePalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AmbientSceneTintTest {
    @Test
    fun `effectivePlayerField preserves light cover and ink contrast when tintWithCover enabled`() {
        val lightStone = Color(0xFFB8B9B4)
        val tintedScenes =
            listOf(
                AmbientScene.STORM,
                AmbientScene.NEBULA,
                AmbientScene.AURORA,
                AmbientScene.WINDOW_RAIN,
                AmbientScene.RAINY_CHILL,
                AmbientScene.SUNLIT,
                AmbientScene.EMBERS,
                AmbientScene.SNOWFALL,
            )

        for (scene in tintedScenes) {
            val resolved =
                effectivePlayerField(
                    coverField = lightStone,
                    style = PlayerStyle.CLASSIC,
                    scene = scene,
                    tintWithCover = true,
                )
            assertEquals(lightStone, resolved)
            assertEquals(Dark, resolved.inkOn())
        }
    }

    @Test
    fun `effectivePlayerField keeps dark ink legibility for saturated dark covers when tinted`() {
        val burgundy = Color(0xFF4A1219)
        val resolved =
            effectivePlayerField(
                coverField = burgundy,
                style = PlayerStyle.VINYL,
                scene = AmbientScene.STORM,
                tintWithCover = true,
            )
        assertEquals(Ink, resolved.inkOn())
        assertTrue(resolved.red > StormNight.red)
    }

    @Test
    fun `effectivePlayerField preserves classic dark scene grounds when tintWithCover disabled`() {
        val lightStone = Color(0xFFB8B9B4)
        assertEquals(StormNight, effectivePlayerField(lightStone, PlayerStyle.CLASSIC, AmbientScene.STORM, tintWithCover = false))
        assertEquals(NebulaVoid, effectivePlayerField(lightStone, PlayerStyle.VINYL, AmbientScene.NEBULA, tintWithCover = false))
        assertEquals(AuroraNight, effectivePlayerField(lightStone, PlayerStyle.EDITORIAL, AmbientScene.AURORA, tintWithCover = false))
        assertEquals(WindowGlassNight, effectivePlayerField(lightStone, PlayerStyle.CLASSIC, AmbientScene.WINDOW_RAIN, tintWithCover = false))
        assertEquals(Night, effectivePlayerField(lightStone, PlayerStyle.CLASSIC, AmbientScene.AUTO, tintWithCover = false))
    }

    @Test
    fun `resolveSceneTintPalette flips foreground particles to dark ink on light monochrome cover`() {
        val stoneGrey = Color(0xFFB8B9B4)
        val monoAtmosphere =
            AtmospherePalette(
                primary = stoneGrey,
                secondary = stoneGrey.copy(alpha = 0.78f),
                tertiary = Color(0xFF4B5563),
            )
        val tinted = resolveSceneTintPalette(stoneGrey, monoAtmosphere, tintStrength = 1f)
        assertEquals(1f, tinted.lightMode, 0.001f)
        assertTrue(tinted.isLight)
        assertTrue("Expected jet-dark lightning/rain ink core", tinted.inkCore.relativeLuma() < 0.15f)
        assertTrue("Expected full alpha on shader secondary", tinted.secondary.alpha == 1f)
        assertTrue("Expected high tonal separation on monochrome cover", tinted.tertiary.relativeLuma() - tinted.secondary.relativeLuma() > 0.50f)

        val disabled = resolveSceneTintPalette(stoneGrey, monoAtmosphere, tintStrength = 0f)
        assertEquals(0f, disabled.lightMode, 0.001f)
        assertFalse(disabled.isLight)
        assertTrue("Expected bright lightning core when tinting off", disabled.inkCore.relativeLuma() > 0.85f)
    }

    @Test
    fun `resolveSceneTintPalette keeps luminous ink and full-alpha accents on dark vibrant covers`() {
        val deepViolet = Color(0xFF2B1038)
        val palette =
            AtmospherePalette(
                primary = Color(0xFFE048B8),
                secondary = Color(0xFF4CC9F0),
                tertiary = Color(0xFFF72585),
            )
        val resolved = resolveSceneTintPalette(deepViolet, palette, tintStrength = 1f)
        assertEquals(0f, resolved.lightMode, 0.001f)
        assertFalse(resolved.isLight)
        assertTrue(resolved.inkCore.relativeLuma() > 0.45f)
        assertEquals(1f, resolved.primary.alpha, 0.001f)
        assertEquals(1f, resolved.secondary.alpha, 0.001f)
        assertEquals(1f, resolved.tertiary.alpha, 0.001f)
    }
}
