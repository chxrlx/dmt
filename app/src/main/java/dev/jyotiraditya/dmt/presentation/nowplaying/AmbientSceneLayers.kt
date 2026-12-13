package dev.jyotiraditya.dmt.presentation.nowplaying

import android.graphics.Paint as PlatformPaint
import android.graphics.RuntimeShader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.jyotiraditya.dmt.domain.model.AmbientScene
import dev.jyotiraditya.dmt.util.AtmospherePalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private const val TAG = "AmbientScene"
private const val SCENE_CROSSFADE_MS = 900

private const val STORM_CLOUDS_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float3 uPrimary;
uniform float3 uSecondary;
uniform float3 uField;
uniform float uFlash;
uniform float2 uFlashPos;
uniform float uTint;
uniform float uLightMode;
uniform float uVisibility;

float2 hash2(float2 p) {
    p = float2(dot(p, float2(127.1, 311.7)), dot(p, float2(269.5, 183.3)));
    return -1.0 + 2.0 * fract(sin(p) * 43758.5453123);
}

float gnoise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    float2 u = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
    float a = dot(hash2(i + float2(0.0, 0.0)), f - float2(0.0, 0.0));
    float b = dot(hash2(i + float2(1.0, 0.0)), f - float2(1.0, 0.0));
    float c = dot(hash2(i + float2(0.0, 1.0)), f - float2(0.0, 1.0));
    float d = dot(hash2(i + float2(1.0, 1.0)), f - float2(1.0, 1.0));
    return 0.5 + 0.5 * mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float gfbm3(float2 p) {
    float v = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 3; i++) {
        v += amp * gnoise(p);
        p = float2(p.x * -0.7374 - p.y * 0.6755, p.x * 0.6755 + p.y * -0.7374) * 2.04 + float2(17.3, 9.2);
        amp *= 0.5;
    }
    return v;
}

float gfbm4(float2 p) {
    float v = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 4; i++) {
        v += amp * gnoise(p);
        p = float2(p.x * -0.7374 - p.y * 0.6755, p.x * 0.6755 + p.y * -0.7374) * 2.03 + float2(13.1, 7.7);
        amp *= 0.5;
    }
    return v;
}

half4 main(float2 fragCoord) {
    float2 res = max(uResolution, float2(1.0, 1.0));
    float2 uv = fragCoord / res;
    float aspect = res.x / res.y;
    float2 aspectUv = float2(uv.x * aspect, uv.y);

    // Slow high-altitude anvil layer + faster wind-driven lower scud clouds.
    float anvil = gfbm4(aspectUv * 1.85 + float2(uTime * 0.025, uTime * 0.008));
    float scud = gfbm3(aspectUv * 4.10 + float2(-uTime * 0.075, uTime * 0.020) + float2(anvil * 0.65, -anvil * 0.35));

    float skyBand = smoothstep(0.72, 0.02, uv.y);
    float rawCloud = anvil * 0.58 + scud * 0.48;
    float cloud = skyBand * smoothstep(0.30, 0.84, rawCloud);

    // Volumetric Beer-Lambert internal scattering toward the flash origin.
    float2 delta = float2((uFlashPos.x - uv.x) * aspect, uFlashPos.y - uv.y);
    float distFlash = length(delta);
    float2 toFlash = delta / max(distFlash, 0.001);
    float litSample = gfbm3((aspectUv + toFlash * 0.09) * 3.80 + float2(-uTime * 0.075, uTime * 0.020));
    float silverRim = clamp((rawCloud - litSample) * 2.4 + 0.35, 0.0, 1.0);
    float bellyShadow = 1.0 - smoothstep(0.55, 0.92, cloud) * 0.55;
    float scatter = exp(-distFlash * 2.55) * uFlash * (0.30 + 0.95 * silverRim) * bellyShadow;

    // Subtle rain mist rising from the lower horizon.
    float lowMist = smoothstep(0.52, 1.0, uv.y) * (0.10 + 0.08 * scud);

    float tint = clamp(uTint, 0.0, 1.0);
    float lm = clamp(uLightMode, 0.0, 1.0);

    float3 nightSky = float3(0.032, 0.042, 0.066);
    float3 skyDark = mix(nightSky, uField * 0.34 + uPrimary * 0.14, tint);
    float3 skyLight = clamp(uField * 0.94, 0.0, 1.0);
    float3 sky = mix(skyDark, skyLight, lm);

    float3 baseCloudDark = mix(float3(0.055, 0.072, 0.110), uField * 0.52 + uSecondary * 0.14, tint);
    float3 lightCloudShadow = clamp(mix(uField * 0.72, uSecondary * 0.45, 0.22), 0.0, 1.0);
    float3 cloudDark = mix(baseCloudDark, lightCloudShadow, lm);

    float3 baseCloudMid = mix(float3(0.11, 0.15, 0.23), mix(uPrimary, uField, 0.30) * 0.92 + float3(0.06, 0.06, 0.06), tint);
    float3 lightCloudBright = mix(uField, float3(0.99, 0.992, 0.995), 0.86);
    float3 cloudMid = mix(baseCloudMid, lightCloudBright, lm);

    float3 cEdgeDark = mix(float3(0.68, 0.80, 0.96), mix(uPrimary, float3(1.0, 1.0, 1.0), 0.42), tint);
    float3 cloudCol = mix(cloudDark, cloudMid, smoothstep(0.25, 0.82, scud));
    cloudCol = mix(cloudCol, mix(cEdgeDark, float3(1.0, 1.0, 1.0), lm), silverRim * cloud * 0.22 * (0.45 + 0.55 * lm));

    float3 col = mix(sky, cloudCol, cloud * 0.86);
    col = mix(col, cloudMid, lowMist * 0.45);

    float3 darkModeFlashCol = mix(float3(0.76, 0.90, 1.0), mix(uPrimary, float3(1.0, 1.0, 1.0), 0.50), tint);
    col += darkModeFlashCol * scatter * 0.78 * (1.0 - lm);

    float3 lightFlashDarkCol = clamp(uField * 0.28, 0.0, 1.0);
    float totalFlash = clamp(scatter * 0.85, 0.0, 1.0);
    col = mix(col, lightFlashDarkCol, totalFlash * 0.48 * lm);

    return half4(clamp(col, 0.0, 1.0) * uVisibility, uVisibility);
}
"""

private const val NEBULA_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float3 uPrimary;
uniform float3 uSecondary;
uniform float3 uTertiary;
uniform float3 uField;
uniform float uTint;
uniform float uLightMode;
uniform float uVisibility;

float2 hash2(float2 p) {
    p = float2(dot(p, float2(127.1, 311.7)), dot(p, float2(269.5, 183.3)));
    return -1.0 + 2.0 * fract(sin(p) * 43758.5453123);
}

float gnoise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    float2 u = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
    float a = dot(hash2(i + float2(0.0, 0.0)), f - float2(0.0, 0.0));
    float b = dot(hash2(i + float2(1.0, 0.0)), f - float2(1.0, 0.0));
    float c = dot(hash2(i + float2(0.0, 1.0)), f - float2(0.0, 1.0));
    float d = dot(hash2(i + float2(1.0, 1.0)), f - float2(1.0, 1.0));
    return 0.5 + 0.5 * mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float gfbm3(float2 p) {
    float v = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 3; i++) {
        v += amp * gnoise(p);
        p = float2(p.x * -0.7374 - p.y * 0.6755, p.x * 0.6755 + p.y * -0.7374) * 2.04 + float2(17.3, 9.2);
        amp *= 0.5;
    }
    return v;
}

float gfbm4(float2 p) {
    float v = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 4; i++) {
        v += amp * gnoise(p);
        p = float2(p.x * -0.7374 - p.y * 0.6755, p.x * 0.6755 + p.y * -0.7374) * 2.02 + float2(11.4, 5.8);
        amp *= 0.5;
    }
    return v;
}

half4 main(float2 fragCoord) {
    float2 res = max(uResolution, float2(1.0, 1.0));
    float2 p = (fragCoord - 0.5 * res) / max(min(res.x, res.y), 1.0);

    // Curved galactic swath so deep space surrounds the nebula instead of uniform fog.
    float bandCurve = p.y * 0.85 + p.x * 0.42 + 0.22 * sin(p.x * 2.1 + 0.65);
    float bandMask = exp(-bandCurve * bandCurve * 2.05);

    // Double domain-warped gradient turbulence.
    float qx = gfbm4(p * 1.35 + float2(uTime * 0.018, uTime * 0.011));
    float qy = gfbm4(p * 1.35 + float2(4.7 - uTime * 0.015, 2.1 + uTime * 0.014));
    float2 warp = float2(qx, qy) - 0.5;

    float nMain = gfbm4(p * 2.05 + warp * 1.85 + float2(uTime * 0.012, -uTime * 0.009));
    float nFine = gfbm3(p * 3.60 - warp * 1.45 + float2(1.9, 6.4 - uTime * 0.013));

    float gasRaw = nMain * 0.66 + nFine * 0.34;
    float veil = smoothstep(0.28, 0.80, nMain) * (0.35 + 0.65 * bandMask);
    float gasDensity = smoothstep(0.42, 0.84, gasRaw) * (0.28 + 0.72 * bandMask);

    // Two gently breathing embedded star-forming cores with directional Beer-Lambert rim light.
    float2 core1 = float2(-0.22 + 0.06 * sin(uTime * 0.14), -0.18 + 0.04 * cos(uTime * 0.11));
    float2 core2 = float2(0.28 + 0.05 * cos(uTime * 0.12), 0.14 + 0.05 * sin(uTime * 0.16));

    float2 toCore1 = normalize(core1 - p + float2(0.0001, 0.0001));
    float litSample = gfbm3((p + toCore1 * 0.075) * 2.15 + warp * 1.70);
    float rimLight = clamp((gasRaw - litSample) * 3.2 + 0.22, 0.0, 1.0);

    // Dark absorbing interstellar dust lanes carving depth silhouettes.
    float dustRaw = gfbm4(p * 2.90 + warp * 1.25 + float2(8.3, -3.1));
    float dustLane = smoothstep(0.48, 0.76, dustRaw) * (0.35 + 0.65 * bandMask);
    float transmit = exp(-dustLane * 2.40);

    float coreGlow1 = exp(-length(p - core1) * 3.4) * (0.85 + 0.15 * sin(uTime * 0.65));
    float coreGlow2 = exp(-length(p - core2) * 3.8) * (0.85 + 0.15 * cos(uTime * 0.52 + 1.2));

    float tint = clamp(uTint, 0.0, 1.0);
    float lm = clamp(uLightMode, 0.0, 1.0);
    float3 pCol = mix(float3(0.24, 0.56, 0.96), uPrimary, tint);
    float3 sCol = mix(float3(0.18, 0.82, 0.78), uSecondary, tint);
    float3 tCol = mix(float3(0.86, 0.38, 0.56), uTertiary, tint);

    float3 voidCol = mix(float3(0.012, 0.016, 0.031), uField * 0.24 + pCol * 0.06, tint);
    float3 veilCol = mix(tCol * 0.58, pCol * 0.76, smoothstep(0.32, 0.78, nFine));
    float3 cloudCol = mix(pCol * 0.86, sCol * 0.94, smoothstep(0.40, 0.88, nFine));
    float3 rimTint = mix(pCol, float3(1.0, 0.94, 0.88), 0.42);
    float3 nurseryTint = mix(sCol, float3(0.86, 0.93, 1.0), 0.40);

    float ridge = clamp(1.0 - abs(nMain - nFine) * 3.2, 0.0, 1.0);
    float ionization = pow(ridge, 3.4) * bandMask;

    float3 gas = veilCol * veil * 0.46;
    gas += cloudCol * gasDensity * (0.50 + 0.64 * rimLight);
    gas += rimTint * gasDensity * rimLight * 0.26;
    gas *= transmit;
    gas += rimTint * coreGlow1 * 0.42 * (0.45 + 0.55 * transmit);
    gas += nurseryTint * coreGlow2 * 0.36 * (0.45 + 0.55 * transmit);
    gas += mix(pCol, float3(0.95, 0.97, 1.0), 0.42) * ionization * 0.38 * transmit;

    float vignette = 1.0 - smoothstep(0.42, 1.18, length(p));
    float3 darkCol = voidCol + gas * (0.60 + 0.40 * vignette);

    // Luminous light-cover cosmos: pearl-white sculpted gas + deep ink/cover dust lanes.
    float3 lightSky = clamp(uField * 0.95, 0.0, 1.0);
    float3 pearlGas = mix(uField, float3(0.99, 0.992, 0.996), 0.84);
    float3 accentMist = mix(uField * 0.82, mix(sCol, pCol, 0.5), 0.28);
    float3 dustInk = mix(uField * 0.36, sCol * 0.42, 0.45);
    float3 lightCol = mix(lightSky, accentMist, veil * 0.65);
    lightCol = mix(lightCol, pearlGas, clamp(gasDensity * (0.55 + 0.45 * rimLight) + coreGlow1 * 0.50 + coreGlow2 * 0.42, 0.0, 1.0));
    lightCol = mix(lightCol, dustInk, dustLane * 0.72);
    lightCol = mix(lightCol, float3(0.99, 0.995, 1.0), ionization * 0.55 * transmit);

    float3 col = mix(darkCol, lightCol, lm);
    return half4(clamp(col, 0.0, 1.0) * uVisibility, uVisibility);
}
"""

/** Holds mutable root-relative UI bounds for storm collisions with zero recompositions. */
@Stable
internal class SceneColliders {
    var root: LayoutCoordinates? = null
    var targets: SceneTargets = SceneTargets()
        private set

    fun recordCover(coords: LayoutCoordinates) {
        targets = targets.copy(cover = toLocalCollider(coords))
    }

    fun recordSeekBar(coords: LayoutCoordinates) {
        targets = targets.copy(seekBar = toLocalCollider(coords))
    }

    fun recordPlayButton(coords: LayoutCoordinates) {
        targets = targets.copy(playButton = toLocalCollider(coords))
    }

    fun reset() {
        targets = SceneTargets()
    }

    private fun toLocalCollider(coords: LayoutCoordinates): ColliderRect {
        val rootCoords = root?.takeIf { it.isAttached } ?: return ColliderRect.Empty
        if (!coords.isAttached) return ColliderRect.Empty
        val box = rootCoords.localBoundingBoxOf(coords, clipBounds = false)
        return ColliderRect(box.left, box.top, box.right, box.bottom)
    }
}

@Stable
internal class AmbientSceneController(
    val storm: StormSimulation,
    val stars: List<NebulaStar>,
    val rainyChill: RainyChillSimulation,
    val sunlit: SunlitSimulation,
    val embers: EmbersSimulation,
    val snowfall: SnowfallSimulation,
    val aurora: AuroraSimulation,
    val windowRain: WindowRainSimulation,
) {
    var frameClock by mutableLongStateOf(0L)
    var elapsedSec by mutableFloatStateOf(0f)
}

@Stable
internal class AmbientSceneCrossfade(initial: AmbientScene) {
    var current by mutableStateOf(initial)
        internal set
    var previous by mutableStateOf<AmbientScene?>(null)
        internal set
    internal val progressAnim = Animatable(1f)
    val progress: Float get() = progressAnim.value
}

@Composable
internal fun rememberAmbientSceneCrossfade(scene: AmbientScene): AmbientSceneCrossfade {
    val crossfade = remember { AmbientSceneCrossfade(scene) }
    LaunchedEffect(scene) {
        if (scene != crossfade.current) {
            crossfade.previous = crossfade.current
            crossfade.current = scene
            crossfade.progressAnim.snapTo(0f)
            crossfade.progressAnim.animateTo(1f, tween(SCENE_CROSSFADE_MS))
            crossfade.previous = null
        }
    }
    return crossfade
}

@Composable
internal fun rememberAmbientSceneController(
    scene: AmbientScene,
    playing: Boolean,
    active: Boolean,
    colliders: SceneColliders,
    viewportSize: () -> IntSize,
    onBoltStrike: () -> Unit,
    secondaryScene: AmbientScene? = null,
    energy: () -> Float = { 0.5f },
): AmbientSceneController {
    val controller = remember {
        AmbientSceneController(
            storm = StormSimulation(),
            stars = buildNebulaStars(),
            rainyChill = RainyChillSimulation(),
            sunlit = SunlitSimulation(),
            embers = EmbersSimulation(),
            snowfall = SnowfallSimulation(),
            aurora = AuroraSimulation(),
            windowRain = WindowRainSimulation(),
        )
    }

    LaunchedEffect(scene, secondaryScene, playing, active) {
        val hasPrimary = scene != AmbientScene.NONE && scene != AmbientScene.AUTO
        val hasSecondary = secondaryScene != null && secondaryScene != AmbientScene.NONE && secondaryScene != AmbientScene.AUTO
        if ((!hasPrimary && !hasSecondary) || !active) return@LaunchedEffect
        var lastNs = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNs != 0L) {
                    val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0f, 0.033f)
                    val size = viewportSize()
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    val currentEnergy = if (playing) energy() else 0.25f

                    fun stepOne(target: AmbientScene) {
                        when (target) {
                            AmbientScene.STORM -> {
                                if (w > 0f && h > 0f) {
                                    val struck =
                                        controller.storm.step(
                                            dtSec = dt,
                                            width = w,
                                            height = h,
                                            playing = playing,
                                            targets = colliders.targets,
                                        )
                                    if (struck) onBoltStrike()
                                }
                            }

                            AmbientScene.NEBULA -> {
                                controller.elapsedSec += dt * (if (playing) 1f else 0.22f)
                            }

                            AmbientScene.AURORA ->
                                controller.aurora.step(dt, playing, currentEnergy)

                            AmbientScene.WINDOW_RAIN ->
                                controller.windowRain.step(dt, playing)

                            AmbientScene.RAINY_CHILL ->
                                controller.rainyChill.step(dt, w, h, playing, colliders.targets)

                            AmbientScene.SUNLIT ->
                                controller.sunlit.step(dt, w, h, playing, colliders.targets)

                            AmbientScene.EMBERS ->
                                controller.embers.step(dt, w, h, playing, colliders.targets)

                            AmbientScene.SNOWFALL ->
                                controller.snowfall.step(dt, w, h, playing, colliders.targets)

                            AmbientScene.NONE, AmbientScene.AUTO -> Unit
                        }
                    }

                    stepOne(scene)
                    if (secondaryScene != null && secondaryScene != scene) {
                        stepOne(secondaryScene)
                    }
                    controller.frameClock++
                }
                lastNs = now
            }
        }
    }

    return controller
}

/** Back layer of the active [scene]: volumetric shader, stars, and background depth particles. */
internal fun Modifier.ambientSceneBackLayer(
    scene: AmbientScene,
    controller: AmbientSceneController,
    palette: AtmospherePalette,
    visibility: () -> Float,
    crossfade: AmbientSceneCrossfade? = null,
    tintStrength: () -> Float = { 1f },
    coverField: Color = Color.Black,
): Modifier = composed {
    val activeCurrent = crossfade?.current ?: scene
    val activePrev = crossfade?.previous?.takeIf { crossfade.progress < 0.999f }
    val hasAny =
        (activeCurrent != AmbientScene.NONE && activeCurrent != AmbientScene.AUTO) ||
            (activePrev != null && activePrev != AmbientScene.NONE && activePrev != AmbientScene.AUTO)
    if (!hasAny) return@composed this

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val shaderCache = remember { mutableMapOf<AmbientScene, RuntimeShader?>() }
        fun shaderFor(target: AmbientScene): RuntimeShader? =
            shaderCache.getOrPut(target) {
                when (target) {
                    AmbientScene.STORM -> compileShader(STORM_CLOUDS_AGSL)
                    AmbientScene.NEBULA -> compileShader(NEBULA_AGSL)
                    AmbientScene.AURORA -> compileShader(AURORA_AGSL)
                    AmbientScene.WINDOW_RAIN -> compileShader(WINDOW_RAIN_AGSL)
                    AmbientScene.RAINY_CHILL -> compileShader(RAINY_CHILL_AGSL)
                    AmbientScene.SUNLIT -> compileShader(SUNLIT_AGSL)
                    AmbientScene.EMBERS -> compileShader(EMBERS_AGSL)
                    AmbientScene.SNOWFALL -> compileShader(SNOWFALL_AGSL)
                    AmbientScene.NONE, AmbientScene.AUTO -> null
                }
            }
        val platformPaint = remember { PlatformPaint() }

        drawBehind {
            @Suppress("UNUSED_VARIABLE")
            val tick = controller.frameClock
            val vis = visibility().coerceIn(0f, 1f)
            if (vis <= 0.01f) return@drawBehind
            val tStr = tintStrength().coerceIn(0f, 1f)
            val tintPalette = resolveSceneTintPalette(coverField, palette, tStr)

            fun drawOneBack(target: AmbientScene, alphaVis: Float) {
                if (alphaVis <= 0.01f) return
                val shader = shaderFor(target)
                when (target) {
                    AmbientScene.STORM -> {
                        val storm = controller.storm
                        if (shader != null) {
                            drawStormShader(shader, platformPaint, storm, tintPalette, alphaVis)
                        } else {
                            drawStormFallback(storm, tintPalette, alphaVis)
                        }
                        drawRainLayer(storm, tintPalette, foreground = false, visibility = alphaVis)
                    }

                    AmbientScene.NEBULA -> {
                        if (shader != null) {
                            drawNebulaShader(
                                shader = shader,
                                paint = platformPaint,
                                time = controller.elapsedSec,
                                tint = tintPalette,
                                visibility = alphaVis,
                            )
                        } else {
                            drawNebulaFallback(controller.elapsedSec, tintPalette, alphaVis)
                        }
                        drawNebulaStars(controller.stars, controller.elapsedSec, tintPalette, alphaVis)
                    }

                    AmbientScene.AURORA -> {
                        if (shader != null) {
                            drawAuroraShader(
                                shader = shader,
                                paint = platformPaint,
                                sim = controller.aurora,
                                tint = tintPalette,
                                visibility = alphaVis,
                            )
                        } else {
                            drawAuroraFallback(controller.aurora, tintPalette, alphaVis)
                        }
                        drawAuroraSky(controller.aurora, tintPalette, alphaVis)
                    }

                    AmbientScene.WINDOW_RAIN -> {
                        if (shader != null) {
                            drawWindowRainShader(
                                shader = shader,
                                paint = platformPaint,
                                timeSec = controller.windowRain.timeSec,
                                tint = tintPalette,
                                visibility = alphaVis,
                            )
                        } else {
                            drawWindowRainFallback(controller.windowRain.timeSec, tintPalette, alphaVis)
                        }
                        drawWindowRainGlass(
                            sim = controller.windowRain,
                            tint = tintPalette,
                            shaderActive = shader != null,
                            visibility = alphaVis,
                        )
                    }

                    AmbientScene.RAINY_CHILL -> {
                        if (shader != null) {
                            drawTwoColorShader(
                                shader = shader,
                                paint = platformPaint,
                                time = controller.rainyChill.timeSec,
                                tint = tintPalette,
                                visibility = alphaVis,
                            )
                        } else {
                            drawRainyChillFallback(controller.rainyChill.timeSec, tintPalette, alphaVis)
                        }
                        drawRainyChillDrops(controller.rainyChill, tintPalette, foreground = false, visibility = alphaVis)
                    }

                    AmbientScene.SUNLIT -> {
                        if (shader != null) {
                            drawTwoColorShader(
                                shader = shader,
                                paint = platformPaint,
                                time = controller.sunlit.timeSec,
                                tint = tintPalette,
                                visibility = alphaVis,
                            )
                        } else {
                            drawSunlitFallback(tintPalette, alphaVis)
                        }
                        drawSunlitMotes(controller.sunlit, tintPalette, foreground = false, visibility = alphaVis)
                    }

                    AmbientScene.EMBERS -> {
                        if (shader != null) {
                            drawTwoColorShader(
                                shader = shader,
                                paint = platformPaint,
                                time = controller.embers.timeSec,
                                tint = tintPalette,
                                visibility = alphaVis,
                            )
                        } else {
                            drawEmbersFallback(controller.embers.timeSec, tintPalette, alphaVis)
                        }
                        drawEmbers(controller.embers, tintPalette, foreground = false, visibility = alphaVis)
                    }

                    AmbientScene.SNOWFALL -> {
                        if (shader != null) {
                            drawTwoColorShader(
                                shader = shader,
                                paint = platformPaint,
                                time = controller.snowfall.timeSec,
                                tint = tintPalette,
                                visibility = alphaVis,
                            )
                        } else {
                            drawSnowfallFallback(tintPalette, alphaVis)
                        }
                        drawSnowFlakes(controller.snowfall, tintPalette, foreground = false, visibility = alphaVis)
                    }

                    AmbientScene.NONE, AmbientScene.AUTO -> Unit
                }
            }

            if (activePrev != null) {
                val p = crossfade.progress.coerceIn(0f, 1f)
                drawOneBack(activePrev, vis * (1f - p))
                drawOneBack(activeCurrent, vis * p)
            } else {
                drawOneBack(activeCurrent, vis)
            }
        }
    } else {
        drawBehind {
            @Suppress("UNUSED_VARIABLE")
            val tick = controller.frameClock
            val vis = visibility().coerceIn(0f, 1f)
            if (vis <= 0.01f) return@drawBehind
            val tStr = tintStrength().coerceIn(0f, 1f)
            val tintPalette = resolveSceneTintPalette(coverField, palette, tStr)

            fun drawOneFallbackBack(target: AmbientScene, alphaVis: Float) {
                if (alphaVis <= 0.01f) return
                when (target) {
                    AmbientScene.STORM -> {
                        drawStormFallback(controller.storm, tintPalette, alphaVis)
                        drawRainLayer(controller.storm, tintPalette, foreground = false, visibility = alphaVis)
                    }

                    AmbientScene.NEBULA -> {
                        drawNebulaFallback(controller.elapsedSec, tintPalette, alphaVis)
                        drawNebulaStars(controller.stars, controller.elapsedSec, tintPalette, alphaVis)
                    }

                    AmbientScene.AURORA -> {
                        drawAuroraFallback(controller.aurora, tintPalette, alphaVis)
                        drawAuroraSky(controller.aurora, tintPalette, alphaVis)
                    }

                    AmbientScene.WINDOW_RAIN -> {
                        drawWindowRainFallback(controller.windowRain.timeSec, tintPalette, alphaVis)
                        drawWindowRainGlass(
                            sim = controller.windowRain,
                            tint = tintPalette,
                            shaderActive = false,
                            visibility = alphaVis,
                        )
                    }

                    AmbientScene.RAINY_CHILL -> {
                        drawRainyChillFallback(controller.rainyChill.timeSec, tintPalette, alphaVis)
                        drawRainyChillDrops(controller.rainyChill, tintPalette, foreground = false, visibility = alphaVis)
                    }

                    AmbientScene.SUNLIT -> {
                        drawSunlitFallback(tintPalette, alphaVis)
                        drawSunlitMotes(controller.sunlit, tintPalette, foreground = false, visibility = alphaVis)
                    }

                    AmbientScene.EMBERS -> {
                        drawEmbersFallback(controller.embers.timeSec, tintPalette, alphaVis)
                        drawEmbers(controller.embers, tintPalette, foreground = false, visibility = alphaVis)
                    }

                    AmbientScene.SNOWFALL -> {
                        drawSnowfallFallback(tintPalette, alphaVis)
                        drawSnowFlakes(controller.snowfall, tintPalette, foreground = false, visibility = alphaVis)
                    }

                    AmbientScene.NONE, AmbientScene.AUTO -> Unit
                }
            }

            if (activePrev != null) {
                val p = crossfade.progress.coerceIn(0f, 1f)
                drawOneFallbackBack(activePrev, vis * (1f - p))
                drawOneFallbackBack(activeCurrent, vis * p)
            } else {
                drawOneFallbackBack(activeCurrent, vis)
            }
        }
    }
}

/** Front non-interactive layer: foreground rain, ripples, condensation, embers, snow & lightning. */
internal fun Modifier.ambientSceneFrontLayer(
    scene: AmbientScene,
    controller: AmbientSceneController,
    palette: AtmospherePalette,
    visibility: () -> Float,
    crossfade: AmbientSceneCrossfade? = null,
    tintStrength: () -> Float = { 1f },
    coverField: Color = Color.Black,
): Modifier = composed {
    val activeCurrent = crossfade?.current ?: scene
    val activePrev = crossfade?.previous?.takeIf { crossfade.progress < 0.999f }
    val hasAny =
        (activeCurrent != AmbientScene.NONE && activeCurrent != AmbientScene.AUTO) ||
            (activePrev != null && activePrev != AmbientScene.NONE && activePrev != AmbientScene.AUTO)
    if (!hasAny) return@composed this

    val windowRainShaderAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    drawBehind {
        @Suppress("UNUSED_VARIABLE")
        val tick = controller.frameClock
        val vis = visibility().coerceIn(0f, 1f)
        if (vis <= 0.01f) return@drawBehind
        val tStr = tintStrength().coerceIn(0f, 1f)
        val tintPalette = resolveSceneTintPalette(coverField, palette, tStr)

        fun drawOneFront(target: AmbientScene, alphaVis: Float) {
            if (alphaVis <= 0.01f) return
            when (target) {
                AmbientScene.STORM -> {
                    val storm = controller.storm
                    drawRainLayer(storm, tintPalette, foreground = true, visibility = alphaVis)
                    drawRipples(storm, tintPalette, alphaVis)
                    drawSplashes(storm, tintPalette, alphaVis)
                    drawEdgeBeads(storm, tintPalette, alphaVis)
                    drawBoltAndImpact(storm, tintPalette, alphaVis)
                    drawSparks(storm, tintPalette, alphaVis)
                }

                AmbientScene.NEBULA -> drawNebulaForegroundMotes(controller.stars, controller.elapsedSec, tintPalette, alphaVis)

                AmbientScene.AURORA -> drawAuroraForeground(controller.aurora, tintPalette, alphaVis)

                AmbientScene.WINDOW_RAIN ->
                    drawWindowRainFront(
                        sim = controller.windowRain,
                        tint = tintPalette,
                        shaderActive = windowRainShaderAvailable,
                        visibility = alphaVis,
                    )

                AmbientScene.RAINY_CHILL -> drawRainyChillFront(controller.rainyChill, tintPalette, alphaVis)

                AmbientScene.SUNLIT -> drawSunlitMotes(controller.sunlit, tintPalette, foreground = true, visibility = alphaVis)

                AmbientScene.EMBERS -> drawEmbers(controller.embers, tintPalette, foreground = true, visibility = alphaVis)

                AmbientScene.SNOWFALL -> drawSnowfallFront(controller.snowfall, tintPalette, alphaVis)

                AmbientScene.NONE, AmbientScene.AUTO -> Unit
            }
        }

        if (activePrev != null) {
            val p = crossfade.progress.coerceIn(0f, 1f)
            drawOneFront(activePrev, vis * (1f - p))
            drawOneFront(activeCurrent, vis * p)
        } else {
            drawOneFront(activeCurrent, vis)
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun compileShader(source: String): RuntimeShader? =
    runCatching { RuntimeShader(source) }
        .onFailure { Log.w(TAG, "AGSL shader compile failed, using Canvas fallback", it) }
        .getOrNull()

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun DrawScope.drawStormShader(
    shader: RuntimeShader,
    paint: PlatformPaint,
    storm: StormSimulation,
    tint: SceneTintPalette,
    visibility: Float,
) {
    val flash = maxOf(storm.cloudFlash, storm.boltIntensity() * 0.92f).coerceIn(0f, 1f)
    shader.setFloatUniform("uResolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
    shader.setFloatUniform("uTime", storm.timeSec)
    shader.setFloatUniform("uPrimary", tint.primary.red, tint.primary.green, tint.primary.blue)
    shader.setFloatUniform("uSecondary", tint.secondary.red, tint.secondary.green, tint.secondary.blue)
    shader.setFloatUniform("uField", tint.field.red, tint.field.green, tint.field.blue)
    shader.setFloatUniform("uFlash", flash)
    shader.setFloatUniform("uFlashPos", storm.cloudFlashX, storm.cloudFlashY)
    shader.setFloatUniform("uTint", tint.tintStrength)
    shader.setFloatUniform("uLightMode", tint.lightMode)
    shader.setFloatUniform("uVisibility", visibility)
    paint.shader = shader
    drawIntoCanvas { canvas ->
        canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint)
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun DrawScope.drawNebulaShader(
    shader: RuntimeShader,
    paint: PlatformPaint,
    time: Float,
    tint: SceneTintPalette,
    visibility: Float,
) {
    shader.setFloatUniform("uResolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
    shader.setFloatUniform("uTime", time)
    shader.setFloatUniform("uPrimary", tint.primary.red, tint.primary.green, tint.primary.blue)
    shader.setFloatUniform("uSecondary", tint.secondary.red, tint.secondary.green, tint.secondary.blue)
    shader.setFloatUniform("uTertiary", tint.tertiary.red, tint.tertiary.green, tint.tertiary.blue)
    shader.setFloatUniform("uField", tint.field.red, tint.field.green, tint.field.blue)
    shader.setFloatUniform("uTint", tint.tintStrength)
    shader.setFloatUniform("uLightMode", tint.lightMode)
    shader.setFloatUniform("uVisibility", visibility)
    paint.shader = shader
    drawIntoCanvas { canvas ->
        canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint)
    }
}

private fun DrawScope.drawStormFallback(
    storm: StormSimulation,
    tint: SceneTintPalette,
    visibility: Float,
) {
    val flash = maxOf(storm.cloudFlash, storm.boltIntensity() * 0.9f).coerceIn(0f, 1f)
    val drift = sin(storm.timeSec * 0.35f) * size.width * 0.08f
    val darkFlash = lerp(Color(0xFF7CC6FF), tint.primary, 0.80f * tint.tintStrength)
    val darkCloud = lerp(Color(0xFF1A2538), tint.secondary, 0.72f * tint.tintStrength)
    val lightCloud = Color.White
    val lightFlashInk = tint.inkGlow
    val flashCenter = lerp(darkFlash, lightFlashInk, tint.lightMode)
    val cloudGlow = lerp(darkCloud, lightCloud, tint.lightMode)
    drawRect(
        brush =
            Brush.radialGradient(
                colors =
                    listOf(
                        flashCenter.copy(alpha = (0.16f + flash * 0.36f) * visibility),
                        cloudGlow.copy(alpha = (0.34f + flash * 0.24f) * visibility),
                        Color.Transparent,
                    ),
                center = Offset(size.width * storm.cloudFlashX + drift, size.height * storm.cloudFlashY),
                radius = size.maxDimension * 0.72f,
            ),
    )
}

private fun DrawScope.drawNebulaFallback(
    time: Float,
    tint: SceneTintPalette,
    visibility: Float,
) {
    val angle = time * 0.22f
    val c1 = lerp(lerp(Color(0xFF3D8FF5), tint.primary, tint.tintStrength), Color.White, tint.lightMode * 0.85f)
    val c2 = lerp(lerp(Color(0xFF2ED1C7), tint.secondary, tint.tintStrength), tint.inkGlow, tint.lightMode * 0.55f)
    val c3 = lerp(lerp(Color(0xFFDB618F), tint.tertiary, tint.tintStrength), tint.tertiary, tint.lightMode)
    drawRect(
        brush =
            Brush.radialGradient(
                colors = listOf(c1.copy(alpha = 0.44f * visibility), Color.Transparent),
                center = Offset(size.width * (0.35f + 0.14f * cos(angle)), size.height * (0.3f + 0.1f * sin(angle))),
                radius = size.maxDimension * 0.7f,
            ),
    )
    drawRect(
        brush =
            Brush.radialGradient(
                colors = listOf(c2.copy(alpha = 0.34f * visibility), Color.Transparent),
                center = Offset(size.width * (0.7f + 0.12f * sin(angle + 1.9f)), size.height * (0.55f + 0.1f * cos(angle))),
                radius = size.maxDimension * 0.65f,
            ),
    )
    drawRect(
        brush =
            Brush.radialGradient(
                colors = listOf(c3.copy(alpha = 0.30f * visibility), Color.Transparent),
                center = Offset(size.width * (0.45f + 0.15f * cos(angle + 3.4f)), size.height * 0.78f),
                radius = size.maxDimension * 0.6f,
            ),
    )
}

private fun DrawScope.drawNebulaStars(
    stars: List<NebulaStar>,
    time: Float,
    tint: SceneTintPalette,
    visibility: Float,
) {
    for (star in stars) {
        val twinkle = 0.48f + 0.52f * (0.5f + 0.5f * sin(time * star.speed + star.phase))
        val cx = star.xFrac * size.width
        val cy = star.yFrac * size.height
        val darkStar =
            when (star.tempSlot) {
                0 -> lerp(Color(0xFFC4DCFF), tint.secondary, 0.55f * tint.tintStrength)
                1 -> lerp(Color(0xFFFFF9F2), tint.primary, 0.25f * tint.tintStrength)
                2 -> lerp(Color(0xFFFFE0B2), tint.tertiary, 0.55f * tint.tintStrength)
                else -> lerp(Color(0xFF9AC6FF), tint.primary, tint.tintStrength)
            }
        val starCol = lerp(darkStar, if (star.tempSlot == 1) tint.inkCore else tint.inkGlow, tint.lightMode)
        val flareCoreCol = lerp(Color.White, tint.inkCore, tint.lightMode)
        val radius = star.radiusScale * 1.0.dp.toPx()
        val alpha = (twinkle * (0.28f + star.magnitude * 0.68f) * visibility).coerceIn(0f, 1f)

        if (star.magnitude > 0.48f) {
            drawCircle(
                color = starCol.copy(alpha = (alpha * 0.22f).coerceIn(0f, 1f)),
                radius = radius * 2.6f,
                center = Offset(cx, cy),
            )
        }
        drawCircle(color = starCol.copy(alpha = alpha), radius = radius, center = Offset(cx, cy))

        if (star.flare) {
            val spikeArm = radius * (5.2f + 2.4f * twinkle)
            val center = Offset(cx, cy)
            drawCircle(
                brush =
                    Brush.radialGradient(
                        colors = listOf(flareCoreCol.copy(alpha = (alpha * 0.55f).coerceIn(0f, 1f)), Color.Transparent),
                        center = center,
                        radius = spikeArm * 0.85f,
                    ),
                radius = spikeArm * 0.85f,
                center = center,
            )
            // Three layered fading diffraction arms for an optical telescope lens feel.
            val layers = listOf(1.0f to 0.16f, 0.58f to 0.36f, 0.28f to 0.72f)
            for ((lenMul, aMul) in layers) {
                val arm = spikeArm * lenMul
                val stroke = (if (lenMul > 0.7f) 0.75.dp else 1.05.dp).toPx()
                val c = starCol.copy(alpha = (alpha * aMul).coerceIn(0f, 1f))
                drawLine(c, Offset(cx - arm, cy), Offset(cx + arm, cy), strokeWidth = stroke, cap = StrokeCap.Round)
                drawLine(c, Offset(cx, cy - arm), Offset(cx, cy + arm), strokeWidth = stroke, cap = StrokeCap.Round)
            }
            drawCircle(color = flareCoreCol.copy(alpha = alpha), radius = radius * 0.85f, center = center)
        }
    }
}

private fun DrawScope.drawNebulaForegroundMotes(
    stars: List<NebulaStar>,
    time: Float,
    tint: SceneTintPalette,
    visibility: Float,
) {
    val count = minOf(8, stars.size)
    val darkMote = lerp(Color.White, tint.primary, 0.45f * tint.tintStrength)
    val lightMote = tint.inkGlow
    for (i in 0 until count) {
        val star = stars[i + 5]
        val driftX = sin(time * 0.24f + star.phase) * 20.dp.toPx()
        val driftY = cos(time * 0.19f + star.phase * 1.3f) * 15.dp.toPx()
        val cx = star.xFrac * size.width + driftX
        val cy = star.yFrac * size.height + driftY
        val pulse = 0.3f + 0.7f * (0.5f + 0.5f * sin(time * 0.9f + star.phase))
        val moteCol = lerp(darkMote, if (i % 3 == 0) Color.White else lightMote, tint.lightMode)
        drawCircle(
            color = moteCol.copy(alpha = ((0.18f + 0.10f * tint.lightMode) * pulse * visibility).coerceIn(0f, 1f)),
            radius = (0.85f + star.magnitude * 0.9f).dp.toPx(),
            center = Offset(cx, cy),
        )
    }
}

private fun DrawScope.drawRainLayer(
    storm: StormSimulation,
    tint: SceneTintPalette,
    foreground: Boolean,
    visibility: Float,
) {
    val flashBoost = 1f + storm.boltIntensity() * 0.95f
    val darkRainTrail = lerp(Color(0xFFD0E5FF), tint.primary, 0.65f * tint.tintStrength)
    val darkRainTip = lerp(Color.White, tint.primary, 0.35f * tint.tintStrength)
    val rainTrail = lerp(darkRainTrail, tint.inkGlow, tint.lightMode)
    val rainTip = lerp(darkRainTip, tint.inkCore, tint.lightMode)
    val contrastGain = 1f + 0.25f * tint.lightMode
    for (drop in storm.raindrops) {
        val isFront = drop.depth >= 0.65f
        if (isFront != foreground) continue
        val speedNorm = hypot(drop.vx, drop.vy).coerceAtLeast(1f)
        val dx = (drop.vx / speedNorm) * drop.length
        val dy = (drop.vy / speedNorm) * drop.length
        val baseAlpha = (drop.alpha * flashBoost * contrastGain * visibility).coerceIn(0f, 0.92f)
        // Soft motion-blurred full streak.
        drawLine(
            color = rainTrail.copy(alpha = (baseAlpha * 0.56f).coerceIn(0f, 1f)),
            start = Offset(drop.x - dx, drop.y - dy),
            end = Offset(drop.x, drop.y),
            strokeWidth = (if (foreground) 1.25.dp else 0.85.dp).toPx(),
            cap = StrokeCap.Round,
        )
        // Crisp leading tip (bottom 32% of drop) for high-speed depth.
        drawLine(
            color = rainTip.copy(alpha = (baseAlpha * 0.84f).coerceIn(0f, 0.94f)),
            start = Offset(drop.x - dx * 0.32f, drop.y - dy * 0.32f),
            end = Offset(drop.x, drop.y),
            strokeWidth = (if (foreground) 1.35.dp else 0.85.dp).toPx(),
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawRipples(
    storm: StormSimulation,
    tint: SceneTintPalette,
    visibility: Float,
) {
    val darkCol = lerp(Color(0xFFE6F2FF), tint.secondary, 0.60f * tint.tintStrength)
    val col = lerp(darkCol, tint.inkCore, tint.lightMode)
    for (r in storm.ripples) {
        if (!r.active) continue
        val progress = (r.age / r.maxAge).coerceIn(0f, 1f)
        val life = 1f - progress
        val w = r.maxWidth * (0.35f + 0.75f * progress)
        val h = 3.dp.toPx() * (0.6f + 0.4f * life)
        drawOval(
            color = col.copy(alpha = ((0.42f + 0.16f * tint.lightMode) * life * visibility).coerceIn(0f, 1f)),
            topLeft = Offset(r.x - w / 2f, r.y - h / 2f),
            size = Size(w, h),
        )
    }
}

private fun DrawScope.drawSplashes(
    storm: StormSimulation,
    tint: SceneTintPalette,
    visibility: Float,
) {
    val darkCol = lerp(Color(0xFFDCEBFF), tint.primary, 0.62f * tint.tintStrength)
    val col = lerp(darkCol, tint.inkCore, tint.lightMode)
    for (p in storm.splashes) {
        if (!p.active) continue
        val life = 1f - (p.age / p.maxAge).coerceIn(0f, 1f)
        drawCircle(
            color = col.copy(alpha = ((0.72f + 0.14f * tint.lightMode) * life * visibility).coerceIn(0f, 1f)),
            radius = p.radius * (0.5f + 0.6f * life),
            center = Offset(p.x, p.y),
        )
    }
}

private fun DrawScope.drawEdgeBeads(
    storm: StormSimulation,
    tint: SceneTintPalette,
    visibility: Float,
) {
    val darkBody = lerp(Color(0xFFCDE2FF), tint.primary, 0.55f * tint.tintStrength)
    val beadBody = lerp(darkBody, tint.inkRim, tint.lightMode)
    val beadHighlight = lerp(Color.White, Color.White, tint.lightMode)
    for (b in storm.edgeBeads) {
        if (!b.active) continue
        val life = 1f - (b.age / b.maxAge).coerceIn(0f, 1f)
        val r = b.radius * (0.85f + 0.25f * life)
        drawOval(
            color = beadBody.copy(alpha = ((0.52f + 0.22f * tint.lightMode) * life * visibility).coerceIn(0f, 1f)),
            topLeft = Offset(b.x - r, b.y - r * 1.35f),
            size = Size(r * 2f, r * 2.7f),
        )
        drawCircle(
            color = beadHighlight.copy(alpha = (0.75f * life * visibility).coerceIn(0f, 1f)),
            radius = r * 0.42f,
            center = Offset(b.x - r * 0.25f, b.y - r * 0.45f),
        )
    }
}

private fun DrawScope.drawBoltAndImpact(
    storm: StormSimulation,
    tint: SceneTintPalette,
    visibility: Float,
) {
    val intensity = storm.boltIntensity() * visibility
    val reveal = storm.boltRevealFraction()
    if (intensity <= 0.01f || reveal <= 0.01f) return

    val darkModeGlow = lerp(Color(0xFF7CC6FF), tint.primary, 0.85f * tint.tintStrength)
    val darkModeMid = lerp(Color(0xFF7CC6FF), tint.secondary, 0.72f * tint.tintStrength)
    val darkModeCore = lerp(Color.White, tint.primary, 0.28f * tint.tintStrength)

    val glowRgb = lerp(darkModeGlow, tint.inkGlow, tint.lightMode)
    val midRgb = lerp(darkModeMid, tint.inkRim, tint.lightMode)
    val coreRgb = lerp(darkModeCore, tint.inkCore, tint.lightMode)

    val glowColor = glowRgb.copy(alpha = ((0.40f + 0.14f * tint.lightMode) * intensity).coerceIn(0f, 1f))
    val midColor = midRgb.copy(alpha = ((0.52f + 0.18f * tint.lightMode) * intensity).coerceIn(0f, 1f))
    val coreColor = coreRgb.copy(alpha = (0.98f * intensity).coerceIn(0f, 1f))

    for (seg in storm.bolt.segments) {
        if (seg.revealAt > reveal) continue
        val scale = seg.thickness
        drawLine(
            color = glowColor,
            start = Offset(seg.x1, seg.y1),
            end = Offset(seg.x2, seg.y2),
            strokeWidth = (8.5.dp.toPx() * scale),
            cap = StrokeCap.Round,
        )
        drawLine(
            color = midColor,
            start = Offset(seg.x1, seg.y1),
            end = Offset(seg.x2, seg.y2),
            strokeWidth = (3.8.dp.toPx() * scale),
            cap = StrokeCap.Round,
        )
        drawLine(
            color = coreColor,
            start = Offset(seg.x1, seg.y1),
            end = Offset(seg.x2, seg.y2),
            strokeWidth = (1.65.dp.toPx() * scale),
            cap = StrokeCap.Round,
        )
    }

    if (reveal >= 0.88f) {
        for (c in storm.bolt.crackles) {
            drawLine(
                color = glowColor,
                start = Offset(c.x1, c.y1),
                end = Offset(c.x2, c.y2),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                color = coreColor,
                start = Offset(c.x1, c.y1),
                end = Offset(c.x2, c.y2),
                strokeWidth = 1.15.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }

        val impact = Offset(storm.bolt.impactX, storm.bolt.impactY)
        val impactMid = lerp(Color(0xFF8BD4FF), tint.primary, 0.80f * tint.tintStrength)
        val impactRing = lerp(impactMid, tint.inkGlow, tint.lightMode)
        drawCircle(
            brush =
                Brush.radialGradient(
                    colors =
                        listOf(
                            coreRgb.copy(alpha = (0.92f * intensity).coerceIn(0f, 1f)),
                            impactRing.copy(alpha = (0.50f * intensity).coerceIn(0f, 1f)),
                            Color.Transparent,
                        ),
                    center = impact,
                    radius = 52.dp.toPx(),
                ),
            radius = 52.dp.toPx(),
            center = impact,
        )
    }
}

private fun DrawScope.drawSparks(
    storm: StormSimulation,
    tint: SceneTintPalette,
    visibility: Float,
) {
    val tailCore = lerp(Color(0xFFFFFBF0), tint.inkCore, tint.lightMode)
    val darkTailHigh = lerp(Color(0xFFFFD166), tint.primary, 0.78f * tint.tintStrength)
    val darkTailMid = lerp(Color(0xFFFF8C42), tint.secondary, 0.78f * tint.tintStrength)
    val darkTailLow = lerp(Color(0xFF7CC6FF), tint.tertiary, 0.78f * tint.tintStrength)
    val sparkTip = lerp(Color.White, tint.inkCore, tint.lightMode)

    for (s in storm.sparks) {
        if (!s.active) continue
        val life = (1f - (s.age / s.maxAge).coerceIn(0f, 1f))
        val streakBase =
            when {
                life > 0.74f -> tailCore
                life > 0.44f -> lerp(darkTailHigh, tint.inkCore, tint.lightMode)
                life > 0.20f -> lerp(darkTailMid, tint.inkGlow, tint.lightMode)
                else -> lerp(darkTailLow, tint.secondary, tint.lightMode * 0.85f)
            }
        val color = streakBase.copy(alpha = (life * s.heat * (1f + 0.15f * tint.lightMode) * visibility).coerceIn(0f, 1f))

        drawLine(
            color = color,
            start = Offset(s.prevX, s.prevY),
            end = Offset(s.x, s.y),
            strokeWidth = (2.3.dp.toPx() * life).coerceAtLeast(0.85.dp.toPx()),
            cap = StrokeCap.Round,
        )
        drawCircle(
            color = sparkTip.copy(alpha = (life * 0.86f * visibility).coerceIn(0f, 1f)),
            radius = (1.35.dp.toPx() * life).coerceAtLeast(0.55.dp.toPx()),
            center = Offset(s.x, s.y),
        )
    }
}
