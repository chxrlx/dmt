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
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import dev.jyotiraditya.dmt.util.AtmospherePalette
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
uniform float uVisibility;
""" + AGSL_GRADIENT_LIB + """
half4 main(float2 fragCoord) {
    float2 res = max(uResolution, float2(1.0, 1.0));
    float2 uv = fragCoord / res;
    float2 p = float2(uv.x * (res.x / res.y), uv.y);

    float mist = gfbm4(p * 1.9 + float2(uTime * 0.018, uTime * 0.012));
    float sheen = gfbm3(p * 3.4 + float2(-uTime * 0.025, uTime * 0.030));

    // Soft defocused warm/cover streetlamp bokeh seen through wet twilight glass.
    float2 b1 = float2(0.18 + 0.03 * sin(uTime * 0.14), 0.24 + 0.02 * cos(uTime * 0.11));
    float2 b2 = float2(0.80 + 0.03 * cos(uTime * 0.12), 0.30 + 0.02 * sin(uTime * 0.15));
    float2 b3 = float2(0.32 + 0.02 * sin(uTime * 0.17), 0.72);
    float2 b4 = float2(0.72 + 0.02 * cos(uTime * 0.13), 0.68);

    float d1 = smoothstep(0.24, 0.04, length((uv - b1) * float2(res.x / res.y, 1.0)));
    float d2 = smoothstep(0.20, 0.03, length((uv - b2) * float2(res.x / res.y, 1.0)));
    float d3 = smoothstep(0.18, 0.03, length((uv - b3) * float2(res.x / res.y, 1.0)));
    float d4 = smoothstep(0.22, 0.04, length((uv - b4) * float2(res.x / res.y, 1.0)));

    float3 night = float3(0.047, 0.063, 0.094);
    float3 fogTint = mix(float3(0.10, 0.14, 0.22), uPrimary * 0.55 + float3(0.06, 0.08, 0.12), 0.20);
    float3 amber = float3(0.86, 0.64, 0.38);

    float3 col = mix(night, fogTint, smoothstep(0.25, 0.82, mist * 0.65 + sheen * 0.35) * 0.78);
    col += mix(amber, uPrimary, 0.35) * d1 * (0.16 + 0.04 * sin(uTime * 0.5));
    col += mix(uSecondary, float3(0.45, 0.72, 0.96), 0.40) * d2 * (0.15 + 0.04 * cos(uTime * 0.42));
    col += mix(amber, uSecondary, 0.45) * d3 * 0.11;
    col += uPrimary * d4 * 0.12;

    return half4(clamp(col, 0.0, 1.0) * uVisibility, uVisibility);
}
"""

internal const val SUNLIT_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float3 uPrimary;
uniform float uVisibility;
""" + AGSL_GRADIENT_LIB + """
half4 main(float2 fragCoord) {
    float2 res = max(uResolution, float2(1.0, 1.0));
    float2 uv = fragCoord / res;
    float aspect = res.x / res.y;

    // Place the sun strictly off-screen upper-right so atan(delta.y, delta.x) never wraps ±pi.
    float2 sunUv = float2(1.18, -0.24);
    float2 delta = float2((uv.x - sunUv.x) * aspect, uv.y - sunUv.y);
    float dist = length(delta);
    float angle = atan(delta.y, delta.x);

    // Broad organic gradient-noise crepuscular shafts drifting gently across the sky.
    float rayBroad = gfbm3(float2(angle * 4.2 + uTime * 0.022, dist * 0.40 - uTime * 0.015));
    float rayDetail = gfbm3(float2(angle * 8.4 - uTime * 0.016, 2.6 + dist * 0.25));
    float shaft = smoothstep(0.30, 0.86, rayBroad * 0.65 + rayDetail * 0.35);

    // Gentle diagonal cone toward lower-left without a sharp apex or clipped stripes.
    float deltaAngle = angle - 2.28;
    float cone = exp(-deltaAngle * deltaAngle * 2.1);
    float radial = exp(-dist * 0.90);
    float sunGlow = exp(-dist * 2.35);

    // Backlit golden-hour cirrus wisps subtly catching warm rim light toward the sun.
    float2 aspectUv = float2(uv.x * aspect, uv.y);
    float cloudSweep = gfbm4(aspectUv * 1.65 + float2(-uTime * 0.014, uTime * 0.009));
    float2 toSun = delta / max(dist, 0.001);
    float litSample = gfbm3((aspectUv - toSun * 0.07) * 1.85 + float2(-uTime * 0.014, uTime * 0.009));
    float cloudRim = clamp((cloudSweep - litSample) * 2.6 + 0.35, 0.0, 1.0);

    float3 warmDusk = float3(0.094, 0.067, 0.043);
    float3 goldLight = mix(float3(0.98, 0.80, 0.52), uPrimary, 0.14);
    float3 amberMist = mix(float3(0.30, 0.19, 0.10), uPrimary * 0.45, 0.16);

    float3 col = warmDusk + amberMist * smoothstep(0.32, 0.84, cloudSweep) * (0.32 + 0.28 * cloudRim);
    col += goldLight * cone * radial * (0.12 + 0.32 * shaft);
    col += float3(1.0, 0.90, 0.72) * sunGlow * 0.24;
    return half4(clamp(col, 0.0, 1.0) * uVisibility, uVisibility);
}
"""

internal const val EMBERS_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float3 uPrimary;
uniform float uVisibility;
""" + AGSL_GRADIENT_LIB + """
half4 main(float2 fragCoord) {
    float2 res = max(uResolution, float2(1.0, 1.0));
    float2 uv = fragCoord / res;
    float2 p = float2(uv.x * (res.x / res.y), uv.y);

    // Rising smoke plumes and subtle heat shimmer driven from below.
    float plume1 = gfbm4(p * 2.1 + float2(sin(uTime * 0.25) * 0.12, uTime * 0.11));
    float plume2 = gfbm3(p * 3.8 + float2(-uTime * 0.03, uTime * 0.18) + plume1 * 0.45);
    float hearthMask = smoothstep(0.28, 1.0, uv.y);
    float flicker = 0.86 + 0.14 * sin(uTime * 2.8) * cos(uTime * 1.9);

    float3 charcoal = float3(0.063, 0.039, 0.031);
    float3 hearthRed = mix(float3(0.56, 0.14, 0.06), uPrimary * 0.5, 0.12);
    float3 emberGold = float3(0.95, 0.48, 0.14);

    float haze = smoothstep(0.30, 0.85, plume1 * 0.6 + plume2 * 0.4);
    float3 col = charcoal + hearthRed * haze * (0.28 + 0.55 * hearthMask) * flicker;
    col += emberGold * pow(hearthMask, 2.1) * (0.26 + 0.24 * plume2) * flicker;
    return half4(clamp(col, 0.0, 1.0) * uVisibility, uVisibility);
}
"""

internal const val SNOWFALL_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float3 uPrimary;
uniform float uVisibility;
""" + AGSL_GRADIENT_LIB + """
half4 main(float2 fragCoord) {
    float2 res = max(uResolution, float2(1.0, 1.0));
    float2 uv = fragCoord / res;
    float aspect = res.x / res.y;
    float2 p = float2(uv.x * aspect, uv.y);

    float driftClouds = gfbm4(p * 1.7 + float2(-uTime * 0.022, uTime * 0.008));
    float wisps = gfbm3(p * 3.1 + float2(uTime * 0.015, -uTime * 0.010));
    float2 moonPos = float2(0.76, 0.14);
    float moonDist = length(float2((uv.x - moonPos.x) * aspect, uv.y - moonPos.y));
    float moonHaze = exp(-moonDist * 2.4);

    float3 sky = float3(0.043, 0.067, 0.110);
    float3 frost = mix(float3(0.16, 0.24, 0.36), uPrimary * 0.5 + float3(0.10, 0.16, 0.24), 0.14);
    float3 moonlight = float3(0.74, 0.86, 1.0);

    float veil = smoothstep(0.30, 0.82, driftClouds * 0.65 + wisps * 0.35);
    float3 col = mix(sky, frost, veil * 0.68);
    col += moonlight * moonHaze * (0.22 + 0.16 * (1.0 - veil));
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
    visibility: Float,
) {
    shader.setFloatUniform("uResolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
    shader.setFloatUniform("uTime", time)
    shader.setFloatUniform("uPrimary", primary.red, primary.green, primary.blue)
    shader.setFloatUniform("uSecondary", secondary.red, secondary.green, secondary.blue)
    shader.setFloatUniform("uVisibility", visibility)
    paint.shader = shader
    drawIntoCanvas { canvas ->
        canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint)
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun DrawScope.drawPrimaryShader(
    shader: RuntimeShader,
    paint: PlatformPaint,
    time: Float,
    primary: Color,
    visibility: Float,
) {
    shader.setFloatUniform("uResolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
    shader.setFloatUniform("uTime", time)
    shader.setFloatUniform("uPrimary", primary.red, primary.green, primary.blue)
    shader.setFloatUniform("uVisibility", visibility)
    paint.shader = shader
    drawIntoCanvas { canvas ->
        canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint)
    }
}

internal fun DrawScope.drawRainyChillFallback(
    time: Float,
    palette: AtmospherePalette,
    visibility: Float,
) {
    drawRect(
        brush =
            Brush.radialGradient(
                colors = listOf(Color(0xFFDCA060).copy(alpha = 0.16f * visibility), Color.Transparent),
                center = Offset(size.width * (0.22f + 0.04f * sin(time * 0.2f)), size.height * 0.24f),
                radius = size.maxDimension * 0.38f,
            ),
    )
    drawRect(
        brush =
            Brush.radialGradient(
                colors = listOf(palette.primary.copy(alpha = 0.20f * visibility), Color.Transparent),
                center = Offset(size.width * 0.78f, size.height * 0.34f),
                radius = size.maxDimension * 0.42f,
            ),
    )
}

internal fun DrawScope.drawSunlitFallback(palette: AtmospherePalette, visibility: Float) {
    val origin = Offset(size.width * 1.12f, -size.height * 0.18f)
    drawRect(
        brush =
            Brush.radialGradient(
                colors =
                    listOf(
                        Color(0xFFFFD898).copy(alpha = 0.36f * visibility),
                        palette.primary.copy(alpha = 0.16f * visibility),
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
    visibility: Float,
) {
    val pulse = 0.85f + 0.15f * sin(time * 2.4f)
    drawRect(
        brush =
            Brush.radialGradient(
                colors =
                    listOf(
                        Color(0xFFE8641C).copy(alpha = 0.36f * pulse * visibility),
                        palette.primary.copy(alpha = 0.14f * visibility),
                        Color.Transparent,
                    ),
                center = Offset(size.width * 0.5f, size.height * 1.05f),
                radius = size.maxDimension * 0.65f,
            ),
    )
}

internal fun DrawScope.drawSnowfallFallback(palette: AtmospherePalette, visibility: Float) {
    drawRect(
        brush =
            Brush.radialGradient(
                colors =
                    listOf(
                        Color(0xFFBBD6FF).copy(alpha = 0.24f * visibility),
                        palette.primary.copy(alpha = 0.12f * visibility),
                        Color.Transparent,
                    ),
                center = Offset(size.width * 0.76f, size.height * 0.14f),
                radius = size.maxDimension * 0.58f,
            ),
    )
}

internal fun DrawScope.drawRainyChillDrops(
    sim: RainyChillSimulation,
    foreground: Boolean,
    visibility: Float,
) {
    val tint = Color(0xFFD6E6FA)
    for (d in sim.drops) {
        val isFront = d.depth >= 0.62f
        if (isFront != foreground) continue
        val norm = hypot(d.vx, d.vy).coerceAtLeast(1f)
        val dx = (d.vx / norm) * d.length
        val dy = (d.vy / norm) * d.length
        val a = (d.alpha * visibility).coerceIn(0f, 0.72f)
        drawLine(
            color = tint.copy(alpha = a * 0.58f),
            start = Offset(d.x - dx, d.y - dy),
            end = Offset(d.x, d.y),
            strokeWidth = (if (foreground) 1.15.dp else 0.8.dp).toPx(),
            cap = StrokeCap.Round,
        )
        drawLine(
            color = Color.White.copy(alpha = a * 0.78f),
            start = Offset(d.x - dx * 0.3f, d.y - dy * 0.3f),
            end = Offset(d.x, d.y),
            strokeWidth = (if (foreground) 1.2.dp else 0.8.dp).toPx(),
            cap = StrokeCap.Round,
        )
    }
}

internal fun DrawScope.drawRainyChillFront(sim: RainyChillSimulation, visibility: Float) {
    drawRainyChillDrops(sim, foreground = true, visibility = visibility)

    // Soft glass condensation beads & faint wet trails.
    for (w in sim.windowDrops) {
        val alpha = (w.alpha * visibility).coerceIn(0f, 1f)
        drawLine(
            color = Color(0xFFCDE2FF).copy(alpha = alpha * 0.24f),
            start = Offset(w.x, w.y - w.trailLen),
            end = Offset(w.x, w.y),
            strokeWidth = (w.radius * 0.65f).coerceAtLeast(0.8.dp.toPx()),
            cap = StrokeCap.Round,
        )
        drawCircle(
            color = Color(0xFFE6F0FF).copy(alpha = alpha * 0.65f),
            radius = w.radius,
            center = Offset(w.x, w.y),
        )
        drawCircle(
            color = Color.White.copy(alpha = alpha * 0.85f),
            radius = w.radius * 0.38f,
            center = Offset(w.x - w.radius * 0.25f, w.y - w.radius * 0.28f),
        )
    }

    for (r in sim.ripples) {
        if (!r.active) continue
        val p = (r.age / r.maxAge).coerceIn(0f, 1f)
        val life = 1f - p
        val w = r.maxWidth * (0.4f + 0.7f * p)
        val h = 2.6.dp.toPx() * (0.6f + 0.4f * life)
        drawOval(
            color = Color(0xFFE2EEFF).copy(alpha = (0.38f * life * visibility).coerceIn(0f, 1f)),
            topLeft = Offset(r.x - w / 2f, r.y - h / 2f),
            size = Size(w, h),
        )
    }

    for (s in sim.splashes) {
        if (!s.active) continue
        val life = 1f - (s.age / s.maxAge).coerceIn(0f, 1f)
        drawCircle(
            color = Color(0xFFDCEBFF).copy(alpha = (0.60f * life * visibility).coerceIn(0f, 1f)),
            radius = s.radius * (0.5f + 0.5f * life),
            center = Offset(s.x, s.y),
        )
    }
}

internal fun DrawScope.drawSunlitMotes(
    sim: SunlitSimulation,
    foreground: Boolean,
    visibility: Float,
) {
    val gold = Color(0xFFFFE7B3)
    for (m in sim.motes) {
        val isFront = m.depth >= 0.72f
        if (isFront != foreground) continue
        val alpha = (m.brightness * (if (foreground) 0.62f else 0.82f) * visibility).coerceIn(0f, 0.90f)
        if (alpha <= 0.02f) continue
        val r = m.radius.dp.toPx() * 0.65f
        drawCircle(
            color = gold.copy(alpha = (alpha * 0.30f).coerceIn(0f, 1f)),
            radius = r * 2.5f,
            center = Offset(m.x, m.y),
        )
        drawCircle(
            color = Color(0xFFFFF9EC).copy(alpha = alpha),
            radius = r,
            center = Offset(m.x, m.y),
        )
    }
}

internal fun DrawScope.drawEmbers(
    sim: EmbersSimulation,
    foreground: Boolean,
    visibility: Float,
) {
    for (e in sim.embers) {
        if (!e.active) continue
        val isFront = e.depth >= 0.66f
        if (isFront != foreground) continue
        val life = 1f - (e.age / e.maxAge).coerceIn(0f, 1f)
        val fadeIn = (e.age / 0.25f).coerceIn(0f, 1f)
        val flicker = 0.72f + 0.28f * sin(sim.timeSec * 8.5f + e.flickerPhase)
        val alpha = (life * fadeIn * flicker * visibility).coerceIn(0f, 0.92f)
        if (alpha <= 0.02f) continue

        val emberColor =
            when {
                life > 0.72f -> Color(0xFFFFF5D6)
                life > 0.42f -> Color(0xFFFFB347)
                life > 0.16f -> Color(0xFFFF5722)
                else -> Color(0xFF8A1C12)
            }
        val r = (e.radius.dp.toPx() * (0.55f + 0.55f * life)).coerceAtLeast(0.7.dp.toPx())
        drawCircle(
            color = emberColor.copy(alpha = (alpha * 0.28f).coerceIn(0f, 1f)),
            radius = r * 2.4f,
            center = Offset(e.x, e.y),
        )
        drawLine(
            color = emberColor.copy(alpha = alpha),
            start = Offset(e.prevX, e.prevY),
            end = Offset(e.x, e.y),
            strokeWidth = r * 1.15f,
            cap = StrokeCap.Round,
        )
        drawCircle(
            color = Color(0xFFFFFAE6).copy(alpha = (alpha * 0.85f).coerceIn(0f, 1f)),
            radius = r * 0.55f,
            center = Offset(e.x, e.y),
        )
    }
}

internal fun DrawScope.drawSnowFlakes(
    sim: SnowfallSimulation,
    foreground: Boolean,
    visibility: Float,
) {
    val frostTint = Color(0xFFEAF3FF)
    for (f in sim.flakes) {
        val isFront = f.depth >= 0.62f
        if (isFront != foreground) continue
        val alpha = ((0.28f + f.depth * 0.56f) * visibility).coerceIn(0f, 0.85f)
        val r = f.radius.dp.toPx() * 0.75f
        if (foreground) {
            // Soft bokeh outer snow puff around larger near-camera flakes.
            drawCircle(
                color = frostTint.copy(alpha = (alpha * 0.26f).coerceIn(0f, 1f)),
                radius = r * 2.1f,
                center = Offset(f.x, f.y),
            )
        }
        drawCircle(
            color = Color.White.copy(alpha = alpha),
            radius = r,
            center = Offset(f.x, f.y),
        )
    }
}

internal fun DrawScope.drawSnowfallFront(sim: SnowfallSimulation, visibility: Float) {
    drawSnowFlakes(sim, foreground = true, visibility = visibility)

    for (s in sim.settled) {
        if (!s.active) continue
        val progress = (s.age / s.maxAge).coerceIn(0f, 1f)
        val melt = if (progress > 0.65f) 1f - ((progress - 0.65f) / 0.35f) else 1f
        val r = s.radius.dp.toPx() * (0.5f + 0.5f * melt)
        drawCircle(
            color = Color(0xFFF0F7FF).copy(alpha = (0.72f * melt * visibility).coerceIn(0f, 1f)),
            radius = r,
            center = Offset(s.x, s.y),
        )
    }
}
