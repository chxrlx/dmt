package dev.jyotiraditya.dmt.presentation.nowplaying

import android.graphics.Paint as PlatformPaint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import dev.jyotiraditya.dmt.util.AtmospherePalette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private const val AGSL_GRADIENT_LIB = """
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
        p = float2(p.x * -0.7374 - p.y * 0.6755, p.x * 0.6755 + p.y * -0.7374) * 2.03 + float2(17.3, 9.2);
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
"""

internal const val RAINY_CHILL_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float3 uPrimary;
uniform float3 uSecondary;
uniform float uTint;
uniform float uVisibility;
""" + AGSL_GRADIENT_LIB + """
half4 main(float2 fragCoord) {
    float2 res = max(uResolution, float2(1.0, 1.0));
    float2 uv = fragCoord / res;
    float2 p = float2(uv.x * (res.x / res.y), uv.y);
    float tint = clamp(uTint, 0.0, 1.0);

    float mist = gfbm4(p * 1.9 + float2(uTime * 0.018, uTime * 0.012));
    float sheen = gfbm3(p * 3.4 + float2(-uTime * 0.025, uTime * 0.030));

    float2 b1 = float2(0.18 + 0.03 * sin(uTime * 0.14), 0.24 + 0.02 * cos(uTime * 0.11));
    float2 b2 = float2(0.80 + 0.03 * cos(uTime * 0.12), 0.30 + 0.02 * sin(uTime * 0.15));
    float2 b3 = float2(0.32 + 0.02 * sin(uTime * 0.17), 0.72);
    float2 b4 = float2(0.72 + 0.02 * cos(uTime * 0.13), 0.68);

    float d1 = smoothstep(0.24, 0.04, length((uv - b1) * float2(res.x / res.y, 1.0)));
    float d2 = smoothstep(0.20, 0.03, length((uv - b2) * float2(res.x / res.y, 1.0)));
    float d3 = smoothstep(0.18, 0.03, length((uv - b3) * float2(res.x / res.y, 1.0)));
    float d4 = smoothstep(0.22, 0.04, length((uv - b4) * float2(res.x / res.y, 1.0)));

    float3 night = float3(0.044, 0.058, 0.088);
    float3 fogTint = mix(
        float3(0.09, 0.13, 0.21),
        uPrimary * 0.58 + float3(0.05, 0.07, 0.11),
        0.70 * tint
    );
    float3 amber = float3(0.88, 0.64, 0.36);
    float3 streetCyan = float3(0.42, 0.70, 0.96);

    float3 col = mix(night, fogTint, smoothstep(0.25, 0.82, mist * 0.65 + sheen * 0.35) * 0.78);
    col += mix(amber, uPrimary, 0.72 * tint) * d1 * (0.17 + 0.04 * sin(uTime * 0.5));
    col += mix(streetCyan, uSecondary, 0.74 * tint) * d2 * (0.16 + 0.04 * cos(uTime * 0.42));
    col += mix(amber, uSecondary, 0.68 * tint) * d3 * 0.12;
    col += mix(streetCyan, uPrimary, 0.76 * tint) * d4 * 0.13;

    return half4(clamp(col, 0.0, 1.0) * uVisibility, uVisibility);
}
"""

internal const val SUNLIT_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float3 uPrimary;
uniform float3 uSecondary;
uniform float uTint;
uniform float uVisibility;
""" + AGSL_GRADIENT_LIB + """
half4 main(float2 fragCoord) {
    float2 res = max(uResolution, float2(1.0, 1.0));
    float2 uv = fragCoord / res;
    float aspect = res.x / res.y;
    float tint = clamp(uTint, 0.0, 1.0);

    // Place the sun strictly off-screen upper-right so atan(delta.y, delta.x) never wraps +-pi.
    float2 sunUv = float2(1.18, -0.24);
    float2 delta = float2((uv.x - sunUv.x) * aspect, uv.y - sunUv.y);
    float dist = length(delta);
    float angle = atan(delta.y, delta.x);

    float rayBroad = gfbm3(float2(angle * 4.2 + uTime * 0.022, dist * 0.40 - uTime * 0.015));
    float rayDetail = gfbm3(float2(angle * 8.4 - uTime * 0.016, 2.6 + dist * 0.25));
    float shaft = smoothstep(0.30, 0.86, rayBroad * 0.65 + rayDetail * 0.35);

    float deltaAngle = angle - 2.28;
    float cone = exp(-deltaAngle * deltaAngle * 2.1);
    float radial = exp(-dist * 0.90);
    float sunGlow = exp(-dist * 2.35);

    float2 aspectUv = float2(uv.x * aspect, uv.y);
    float cloudSweep = gfbm4(aspectUv * 1.65 + float2(-uTime * 0.014, uTime * 0.009));
    float2 toSun = delta / max(dist, 0.001);
    float litSample = gfbm3((aspectUv - toSun * 0.07) * 1.85 + float2(-uTime * 0.014, uTime * 0.009));
    float cloudRim = clamp((cloudSweep - litSample) * 2.6 + 0.35, 0.0, 1.0);

    float3 warmDusk = mix(float3(0.094, 0.067, 0.043), uPrimary * 0.14 + float3(0.05, 0.04, 0.03), 0.55 * tint);
    float3 goldLight = mix(float3(0.98, 0.80, 0.52), mix(uPrimary, float3(1.0, 0.88, 0.72), 0.35), 0.54 * tint);
    float3 amberMist = mix(float3(0.30, 0.19, 0.10), uSecondary * 0.46 + float3(0.10, 0.06, 0.04), 0.58 * tint);

    float3 col = warmDusk + amberMist * smoothstep(0.32, 0.84, cloudSweep) * (0.34 + 0.30 * cloudRim);
    col += goldLight * cone * radial * (0.14 + 0.34 * shaft);
    col += mix(float3(1.0, 0.90, 0.72), uPrimary, 0.35 * tint) * sunGlow * 0.26;
    return half4(clamp(col, 0.0, 1.0) * uVisibility, uVisibility);
}
"""

internal const val EMBERS_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float3 uPrimary;
uniform float3 uSecondary;
uniform float uTint;
uniform float uVisibility;
""" + AGSL_GRADIENT_LIB + """
half4 main(float2 fragCoord) {
    float2 res = max(uResolution, float2(1.0, 1.0));
    float2 uv = fragCoord / res;
    float aspect = res.x / res.y;
    float2 p = float2(uv.x * aspect, uv.y);
    float tint = clamp(uTint, 0.0, 1.0);

    // Double domain-warped turbulent hearth smoke & rising convection heat shimmer.
    float w1 = gfbm4(p * 1.8 + float2(sin(uTime * 0.22) * 0.14, uTime * 0.10));
    float w2 = gfbm3(p * 3.1 + float2(w1 * 0.65 - uTime * 0.04, uTime * 0.17));
    float smoke = gfbm4(p * 2.5 + float2((w2 - 0.5) * 0.85, uTime * 0.13));

    float hearthMask = smoothstep(0.24, 1.0, uv.y);
    float deepCore = pow(smoothstep(0.62, 1.0, uv.y), 1.6);
    float flicker = 0.84 + 0.16 * (0.6 * sin(uTime * 2.3) + 0.4 * cos(uTime * 4.1 + w1 * 3.0));

    float3 charcoal = float3(0.042, 0.026, 0.022);
    float3 hearthRed = mix(float3(0.62, 0.14, 0.05), uPrimary * 0.62 + float3(0.14, 0.03, 0.02), 0.62 * tint);
    float3 upperSmoke = mix(float3(0.22, 0.09, 0.07), uSecondary * 0.34, 0.65 * tint);
    float3 emberGold = mix(float3(0.98, 0.50, 0.14), mix(uPrimary, float3(1.0, 0.72, 0.35), 0.45), 0.48 * tint);

    float veil = smoothstep(0.26, 0.86, smoke * 0.62 + w2 * 0.38);
    float3 col = charcoal + upperSmoke * veil * 0.36;
    col += hearthRed * veil * (0.26 + 0.68 * hearthMask) * flicker;
    col += emberGold * deepCore * (0.34 + 0.28 * w2) * flicker;
    return half4(clamp(col, 0.0, 1.0) * uVisibility, uVisibility);
}
"""

internal const val SNOWFALL_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float3 uPrimary;
uniform float3 uSecondary;
uniform float uTint;
uniform float uVisibility;
""" + AGSL_GRADIENT_LIB + """
half4 main(float2 fragCoord) {
    float2 res = max(uResolution, float2(1.0, 1.0));
    float2 uv = fragCoord / res;
    float aspect = res.x / res.y;
    float2 p = float2(uv.x * aspect, uv.y);
    float tint = clamp(uTint, 0.0, 1.0);

    // Double-layer drifting alpine fog & moonlit snow veil.
    float driftSlow = gfbm4(p * 1.45 + float2(-uTime * 0.018, uTime * 0.006));
    float driftFine = gfbm3(p * 2.85 + float2(driftSlow * 0.45 - uTime * 0.032, -uTime * 0.014));
    float mist = smoothstep(0.24, 0.84, driftSlow * 0.62 + driftFine * 0.38);

    float2 moonPos = float2(0.76, 0.14);
    float moonDist = length(float2((uv.x - moonPos.x) * aspect, uv.y - moonPos.y));
    float moonHaze = exp(-moonDist * 2.2) * (0.78 + 0.22 * (1.0 - driftFine));

    float3 sky = mix(float3(0.038, 0.058, 0.102), uSecondary * 0.18 + float3(0.03, 0.05, 0.09), 0.56 * tint);
    float3 frost = mix(float3(0.16, 0.24, 0.38), uPrimary * 0.48 + float3(0.08, 0.12, 0.20), 0.65 * tint);
    float3 moonlight = mix(float3(0.78, 0.88, 1.0), mix(uPrimary, float3(0.92, 0.96, 1.0), 0.45), 0.55 * tint);

    float3 col = mix(sky, frost, mist * 0.66);
    col += moonlight * moonHaze * 0.36;
    return half4(clamp(col, 0.0, 1.0) * uVisibility, uVisibility);
}
"""

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun DrawScope.drawTwoColorShader(
    shader: RuntimeShader,
    paint: PlatformPaint,
    time: Float,
    primary: Color,
    secondary: Color,
    tintStrength: Float,
    visibility: Float,
) {
    shader.setFloatUniform("uResolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
    shader.setFloatUniform("uTime", time)
    shader.setFloatUniform("uPrimary", primary.red, primary.green, primary.blue)
    shader.setFloatUniform("uSecondary", secondary.red, secondary.green, secondary.blue)
    shader.setFloatUniform("uTint", tintStrength.coerceIn(0f, 1f))
    shader.setFloatUniform("uVisibility", visibility)
    paint.shader = shader
    drawIntoCanvas { canvas ->
        canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint)
    }
}

internal fun DrawScope.drawRainyChillFallback(
    time: Float,
    palette: AtmospherePalette,
    tintStrength: Float,
    visibility: Float,
) {
    val tint = (0.70f * tintStrength).coerceIn(0f, 1f)
    val leftOrb = lerp(Color(0xFFDCA060), palette.primary, tint)
    val rightOrb = lerp(Color(0xFF66AEF2), palette.secondary, tint)
    drawRect(
        brush =
            Brush.radialGradient(
                colors = listOf(leftOrb.copy(alpha = 0.20f * visibility), Color.Transparent),
                center = Offset(size.width * (0.22f + 0.04f * sin(time * 0.2f)), size.height * 0.24f),
                radius = size.maxDimension * 0.42f,
            ),
    )
    drawRect(
        brush =
            Brush.radialGradient(
                colors = listOf(rightOrb.copy(alpha = 0.20f * visibility), Color.Transparent),
                center = Offset(size.width * 0.78f, size.height * 0.34f),
                radius = size.maxDimension * 0.42f,
            ),
    )
}

internal fun DrawScope.drawSunlitFallback(
    palette: AtmospherePalette,
    tintStrength: Float,
    visibility: Float,
) {
    val origin = Offset(size.width * 1.12f, -size.height * 0.18f)
    val beamTint = lerp(Color(0xFFFFD898), palette.primary, 0.50f * tintStrength)
    drawRect(
        brush =
            Brush.radialGradient(
                colors =
                    listOf(
                        beamTint.copy(alpha = 0.36f * visibility),
                        palette.secondary.copy(alpha = (0.18f * tintStrength + 0.04f) * visibility),
                        Color.Transparent,
                    ),
                center = origin,
                radius = size.maxDimension * 0.95f,
            ),
    )
}

internal fun DrawScope.drawEmbersFallback(
    time: Float,
    palette: AtmospherePalette,
    tintStrength: Float,
    visibility: Float,
) {
    val pulse = 0.85f + 0.15f * sin(time * 2.4f)
    val base = lerp(Color(0xFFE8641C), palette.primary, 0.56f * tintStrength)
    drawRect(
        brush =
            Brush.radialGradient(
                colors =
                    listOf(
                        base.copy(alpha = 0.36f * pulse * visibility),
                        palette.secondary.copy(alpha = (0.16f * tintStrength) * visibility),
                        Color.Transparent,
                    ),
                center = Offset(size.width * 0.5f, size.height * 1.05f),
                radius = size.maxDimension * 0.65f,
            ),
    )
}

internal fun DrawScope.drawSnowfallFallback(
    palette: AtmospherePalette,
    tintStrength: Float,
    visibility: Float,
) {
    val halo = lerp(Color(0xFFBBD6FF), palette.primary, 0.55f * tintStrength)
    drawRect(
        brush =
            Brush.radialGradient(
                colors =
                    listOf(
                        halo.copy(alpha = 0.26f * visibility),
                        palette.secondary.copy(alpha = (0.14f * tintStrength) * visibility),
                        Color.Transparent,
                    ),
                center = Offset(size.width * 0.76f, size.height * 0.14f),
                radius = size.maxDimension * 0.58f,
            ),
    )
}

internal fun DrawScope.drawRainyChillDrops(
    sim: RainyChillSimulation,
    palette: AtmospherePalette,
    tintStrength: Float,
    foreground: Boolean,
    visibility: Float,
) {
    val tint = lerp(Color(0xFFD6E6FA), palette.primary, 0.32f * tintStrength)
    for (d in sim.drops) {
        val isFront = d.depth >= 0.62f
        if (isFront != foreground) continue
        val norm = hypot(d.vx, d.vy).coerceAtLeast(1f)
        val dx = (d.vx / norm) * d.length
        val dy = (d.vy / norm) * d.length
        val a = (d.alpha * visibility).coerceIn(0f, 0.72f)
        drawLine(
            color = tint.copy(alpha = a * 0.52f),
            start = Offset(d.x - dx, d.y - dy),
            end = Offset(d.x, d.y),
            strokeWidth = (if (foreground) 1.05.dp else 0.75.dp).toPx(),
            cap = StrokeCap.Round,
        )
        drawLine(
            color = Color.White.copy(alpha = a * 0.74f),
            start = Offset(d.x - dx * 0.28f, d.y - dy * 0.28f),
            end = Offset(d.x, d.y),
            strokeWidth = (if (foreground) 1.15.dp else 0.75.dp).toPx(),
            cap = StrokeCap.Round,
        )
    }
}

internal fun DrawScope.drawRainyChillFront(
    sim: RainyChillSimulation,
    palette: AtmospherePalette,
    tintStrength: Float,
    visibility: Float,
) {
    drawRainyChillDrops(sim, palette, tintStrength, foreground = true, visibility = visibility)

    val rippleTint = lerp(Color(0xFFE2EEFF), palette.secondary, 0.36f * tintStrength)
    for (r in sim.ripples) {
        if (!r.active) continue
        val p = (r.age / r.maxAge).coerceIn(0f, 1f)
        val life = 1f - p
        val w = r.maxWidth * (0.4f + 0.7f * p)
        val h = 2.6.dp.toPx() * (0.6f + 0.4f * life)
        drawOval(
            color = rippleTint.copy(alpha = (0.38f * life * visibility).coerceIn(0f, 1f)),
            topLeft = Offset(r.x - w / 2f, r.y - h / 2f),
            size = Size(w, h),
        )
    }

    for (s in sim.splashes) {
        if (!s.active) continue
        val life = 1f - (s.age / s.maxAge).coerceIn(0f, 1f)
        drawCircle(
            color = rippleTint.copy(alpha = (0.58f * life * visibility).coerceIn(0f, 1f)),
            radius = s.radius * (0.5f + 0.5f * life),
            center = Offset(s.x, s.y),
        )
    }
}

internal fun DrawScope.drawSunlitMotes(
    sim: SunlitSimulation,
    palette: AtmospherePalette,
    tintStrength: Float,
    foreground: Boolean,
    visibility: Float,
) {
    val gold = lerp(Color(0xFFFFE7B3), palette.primary, 0.42f * tintStrength)
    val core = lerp(Color(0xFFFFF9EC), palette.secondary, 0.18f * tintStrength)
    for (m in sim.motes) {
        val isFront = m.depth >= 0.72f
        if (isFront != foreground) continue
        val alpha = (m.brightness * (if (foreground) 0.55f else 0.78f) * visibility).coerceIn(0f, 0.88f)
        if (alpha <= 0.02f) continue
        val r = m.radius.dp.toPx() * (if (foreground) 1.35f else 0.65f)
        drawCircle(
            brush =
                Brush.radialGradient(
                    0f to core.copy(alpha = alpha * 0.85f),
                    0.40f to gold.copy(alpha = alpha * 0.34f),
                    1f to Color.Transparent,
                    center = Offset(m.x, m.y),
                    radius = r * 2.6f,
                ),
            radius = r * 2.6f,
            center = Offset(m.x, m.y),
        )
    }
}

internal fun DrawScope.drawEmbers(
    sim: EmbersSimulation,
    palette: AtmospherePalette,
    tintStrength: Float,
    foreground: Boolean,
    visibility: Float,
) {
    val coverBlend = (0.55f * tintStrength).coerceIn(0f, 1f)
    for (e in sim.embers) {
        if (!e.active) continue
        val isFront = e.depth >= 0.66f
        if (isFront != foreground) continue
        val life = 1f - (e.age / e.maxAge).coerceIn(0f, 1f)
        val fadeIn = (e.age / 0.25f).coerceIn(0f, 1f)
        // Natural non-periodic convective gust shimmer.
        val gust =
            0.56f +
                0.44f *
                abs(sin(sim.timeSec * 6.2f + e.flickerPhase) * cos(sim.timeSec * 3.7f + e.phase))
        val alpha = (life * fadeIn * gust * visibility).coerceIn(0f, 0.92f)
        if (alpha <= 0.02f) continue

        // Blackbody thermal temperature cooling from incandescent core to fading ash.
        val naturalFire =
            when {
                life > 0.74f -> Color(0xFFFFF4D2)
                life > 0.48f -> Color(0xFFFFAE42)
                life > 0.22f -> Color(0xFFFF521B)
                else -> Color(0xFF9C1D10)
            }
        val haloTint = lerp(naturalFire, palette.primary, coverBlend)

        // Large defocused foreground heat-bokeh orbs close to the lens.
        if (e.depth >= 0.88f) {
            val bokehR = (4.8f + e.radius * 1.4f).dp.toPx()
            val c = Offset(e.x, e.y)
            drawCircle(
                brush =
                    Brush.radialGradient(
                        0f to lerp(naturalFire, Color.White, 0.25f).copy(alpha = (0.20f * alpha).coerceIn(0f, 1f)),
                        0.55f to haloTint.copy(alpha = (0.11f * alpha).coerceIn(0f, 1f)),
                        1f to Color.Transparent,
                        center = c,
                        radius = bokehR,
                    ),
                radius = bokehR,
                center = c,
            )
            continue
        }

        // Scorching micro-sparks with motion-blurred glowing streaks and radial heat bloom.
        val sparkRadius = (0.55f + e.depth * 0.72f).dp.toPx() * (0.6f + 0.45f * life)
        val bloomRadius = sparkRadius * 4.2f
        val head = Offset(e.x, e.y)
        val tail =
            Offset(
                e.x + (e.prevX - e.x) * 2.2f,
                e.y + (e.prevY - e.y) * 2.2f,
            )

        drawCircle(
            brush =
                Brush.radialGradient(
                    0f to naturalFire.copy(alpha = (0.42f * alpha).coerceIn(0f, 1f)),
                    0.45f to haloTint.copy(alpha = (0.18f * alpha).coerceIn(0f, 1f)),
                    1f to Color.Transparent,
                    center = head,
                    radius = bloomRadius,
                ),
            radius = bloomRadius,
            center = head,
        )

        if (hypot(head.x - tail.x, head.y - tail.y) > 0.8f) {
            drawLine(
                brush =
                    Brush.linearGradient(
                        0f to Color.Transparent,
                        0.6f to haloTint.copy(alpha = (0.52f * alpha).coerceIn(0f, 1f)),
                        1f to Color(0xFFFFFBE8).copy(alpha = (0.90f * alpha).coerceIn(0f, 1f)),
                        start = tail,
                        end = head,
                    ),
                start = tail,
                end = head,
                strokeWidth = sparkRadius * 1.35f,
                cap = StrokeCap.Round,
            )
        }

        drawCircle(
            color = Color(0xFFFFFCEB).copy(alpha = (0.94f * alpha).coerceIn(0f, 1f)),
            radius = sparkRadius * 0.72f,
            center = head,
        )
    }
}

internal fun DrawScope.drawSnowFlakes(
    sim: SnowfallSimulation,
    palette: AtmospherePalette,
    tintStrength: Float,
    foreground: Boolean,
    visibility: Float,
) {
    val coverGlow = lerp(Color(0xFFD6E9FF), palette.primary, 0.45f * tintStrength)
    val coolRim = lerp(Color(0xFFEAF3FF), palette.secondary, 0.35f * tintStrength)
    for (f in sim.flakes) {
        val isFront = f.depth >= 0.62f
        if (isFront != foreground) continue
        val c = Offset(f.x, f.y)

        when {
            // Near-camera out-of-focus soft bokeh puffs (zero hard edges).
            f.depth >= 0.74f -> {
                val bokehAlpha = ((0.12f + (f.depth - 0.74f) * 0.45f) * visibility).coerceIn(0f, 0.26f)
                val r = (f.radius * 2.15f).dp.toPx()
                drawCircle(
                    brush =
                        Brush.radialGradient(
                            0f to Color.White.copy(alpha = bokehAlpha),
                            0.55f to coverGlow.copy(alpha = bokehAlpha * 0.55f),
                            1f to Color.Transparent,
                            center = c,
                            radius = r,
                        ),
                    radius = r,
                    center = c,
                )
            }

            // Mid focal plane: delicate crystalline soft gradient snow + faint tumble starlight.
            f.depth >= 0.40f -> {
                val focusAlpha = ((0.38f + f.depth * 0.48f) * visibility).coerceIn(0f, 0.78f)
                val r = (f.radius * 0.92f).dp.toPx()
                val squash = 0.80f + 0.32f * sin(sim.timeSec * 1.9f + f.phase)
                val w = r * 2.2f * squash
                val h = r * 2.2f * (1.8f - squash)
                drawOval(
                    brush =
                        Brush.radialGradient(
                            0f to Color.White.copy(alpha = focusAlpha),
                            0.45f to coolRim.copy(alpha = focusAlpha * 0.42f),
                            1f to Color.Transparent,
                            center = c,
                            radius = maxOf(w, h) * 0.65f,
                        ),
                    topLeft = Offset(c.x - w * 0.5f, c.y - h * 0.5f),
                    size = Size(w, h),
                )
                // Rare delicate 6-point ice crystal shimmer on larger mid-plane flakes.
                if (f.phase > 4.6f) {
                    val arm = r * 1.45f
                    val rot = sim.timeSec * 0.5f + f.phase
                    val spokeColor = Color.White.copy(alpha = focusAlpha * 0.42f)
                    for (k in 0..2) {
                        val a = rot + k * (PI.toFloat() / 3f)
                        val dx = cos(a) * arm
                        val dy = sin(a) * arm
                        drawLine(
                            color = spokeColor,
                            start = Offset(c.x - dx, c.y - dy),
                            end = Offset(c.x + dx, c.y + dy),
                            strokeWidth = 0.65.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }

            // Distant deep-background atmospheric snow specks melting into haze.
            else -> {
                val farAlpha = ((0.22f + f.depth * 0.55f) * visibility).coerceIn(0f, 0.45f)
                val r = (f.radius * 0.85f).dp.toPx()
                drawCircle(
                    brush =
                        Brush.radialGradient(
                            0f to coolRim.copy(alpha = farAlpha),
                            1f to Color.Transparent,
                            center = c,
                            radius = r * 1.8f,
                        ),
                    radius = r * 1.8f,
                    center = c,
                )
            }
        }
    }
}

internal fun DrawScope.drawSnowfallFront(
    sim: SnowfallSimulation,
    palette: AtmospherePalette,
    tintStrength: Float,
    visibility: Float,
) {
    drawSnowFlakes(sim, palette, tintStrength, foreground = true, visibility = visibility)

    val frostTint = lerp(Color(0xFFF0F7FF), palette.primary, 0.25f * tintStrength)
    for (s in sim.settled) {
        if (!s.active) continue
        val progress = (s.age / s.maxAge).coerceIn(0f, 1f)
        val melt = if (progress > 0.62f) 1f - ((progress - 0.62f) / 0.38f) else 1f
        val r = s.radius.dp.toPx() * (0.6f + 0.5f * melt)
        val cushionW = r * 3.8f
        val cushionH = r * 1.5f
        val c = Offset(s.x, s.y)
        drawOval(
            brush =
                Brush.radialGradient(
                    0f to Color.White.copy(alpha = (0.58f * melt * visibility).coerceIn(0f, 1f)),
                    0.55f to frostTint.copy(alpha = (0.28f * melt * visibility).coerceIn(0f, 1f)),
                    1f to Color.Transparent,
                    center = c,
                    radius = cushionW * 0.5f,
                ),
            topLeft = Offset(c.x - cushionW * 0.5f, c.y - cushionH * 0.5f),
            size = Size(cushionW, cushionH),
        )
    }
}
