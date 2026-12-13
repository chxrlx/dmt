package dev.jyotiraditya.dmt.presentation.nowplaying

import android.graphics.Paint as PlatformPaint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import dev.jyotiraditya.dmt.util.AtmospherePalette
import kotlin.math.cos
import kotlin.math.sin

private const val V2_AGSL_NOISE = """
float2 hash2(float2 p) {
    p = float2(dot(p, float2(127.1, 311.7)), dot(p, float2(269.5, 183.3)));
    return -1.0 + 2.0 * fract(sin(p) * 43758.5453123);
}

float hash12(float2 p) {
    float3 p3 = fract(float3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float3 hash32(float2 p) {
    float3 p3 = fract(float3(p.xyx) * float3(0.1031, 0.1030, 0.0973));
    p3 += dot(p3, p3.yxz + 33.33);
    return fract((p3.xxy + p3.yzz) * p3.zyx);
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

internal const val AURORA_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float3 uPrimary;
uniform float3 uSecondary;
uniform float3 uTertiary;
uniform float uEnergy;
uniform float uTint;
uniform float uVisibility;
""" + V2_AGSL_NOISE + """
float auroraCurtain(float x, float y, float baseY, float scaleX, float speed, float heightScale, float phase, float e) {
    float sway = gfbm3(float2(x * scaleX + uTime * speed + phase, phase * 1.7 + uTime * 0.03)) - 0.5;
    float microWave = sin(x * scaleX * 3.1 + uTime * speed * 2.2 + phase) * 0.025 * (0.7 + 0.7 * e);
    float ridgeY = baseY + sway * (0.20 + 0.11 * e) + microWave;
    float dy = ridgeY - y;
    float lowerCut = smoothstep(-0.045, 0.018, dy);
    float upperPlume = exp(-max(dy, 0.0) * (7.2 / max(heightScale, 0.35)));
    float ray = 0.45 + 0.55 * gnoise(float2(x * scaleX * 7.5 + sway * 2.8 + uTime * speed * 1.4, y * 1.1 - uTime * 0.12 + phase));
    float filament = smoothstep(0.28, 0.88, ray);
    return lowerCut * upperPlume * (0.38 + 0.78 * filament);
}

half4 main(float2 fragCoord) {
    float2 res = max(uResolution, float2(1.0, 1.0));
    float2 uv = fragCoord / res;
    float aspect = res.x / res.y;
    float e = clamp(uEnergy, 0.0, 1.0);
    float tint = clamp(uTint, 0.0, 1.0);

    float horizon = smoothstep(0.15, 0.92, uv.y);
    float3 skyTop = float3(0.012, 0.022, 0.042);
    float3 skyLow = mix(float3(0.022, 0.048, 0.068), uPrimary * 0.14 + float3(0.018, 0.032, 0.048), tint * 0.65);
    float3 col = mix(skyTop, skyLow, horizon * 0.68);

    float mist = gfbm3(float2(uv.x * aspect * 1.4 + uTime * 0.014, uv.y * 2.1));
    col += mix(float3(0.05, 0.20, 0.24), uPrimary * 0.38, tint * 0.55) * smoothstep(0.45, 1.0, uv.y) * mist * 0.44;

    float px = uv.x * aspect;
    float c1 = auroraCurtain(px, uv.y, 0.46, 1.25, 0.052, 1.15, 0.3, e);
    float c2 = auroraCurtain(px, uv.y, 0.37, 1.75, -0.042, 0.95, 2.4, e);
    float c3 = auroraCurtain(px, uv.y, 0.55, 1.05, 0.036, 0.78, 4.9, e);

    float3 emeraldEdge = mix(float3(0.16, 0.94, 0.64), uPrimary, 0.62 * tint);
    float3 cyanMid = mix(float3(0.14, 0.76, 0.92), uSecondary, 0.64 * tint);
    float3 violetTip = mix(float3(0.58, 0.32, 0.92), uTertiary, 0.68 * tint);

    float alt1 = smoothstep(0.48, 0.04, uv.y);
    float3 tint1 = mix(emeraldEdge, cyanMid, smoothstep(0.15, 0.55, alt1));
    tint1 = mix(tint1, violetTip, smoothstep(0.55, 0.95, alt1));

    float alt2 = smoothstep(0.40, 0.02, uv.y);
    float3 tint2 = mix(cyanMid, violetTip, smoothstep(0.25, 0.90, alt2));

    float boost = 0.72 + 0.54 * e;
    col += tint1 * c1 * 0.46 * boost;
    col += tint2 * c2 * 0.34 * boost;
    col += mix(emeraldEdge, uPrimary, 0.65 * tint) * c3 * 0.24 * boost;

    float vig = 1.0 - smoothstep(0.55, 1.05, length(uv - float2(0.5, 0.48)));
    col *= (0.76 + 0.24 * vig);
    return half4(clamp(col, 0.0, 1.0) * uVisibility, uVisibility);
}
"""

internal const val WINDOW_RAIN_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float3 uPrimary;
uniform float3 uSecondary;
uniform float3 uTertiary;
uniform float uTint;
uniform float uVisibility;
""" + V2_AGSL_NOISE + """
// Dense organic micro-condensation grid refracting softly on glass.
float staticCondensation(float2 uv, float t) {
    float2 st = uv * 40.0;
    float2 id = floor(st);
    float2 f = fract(st) - 0.5;
    float3 n = hash32(id);
    float presence = step(0.56, n.z);
    float fade = smoothstep(0.0, 0.14, fract(t * 0.045 + n.z)) *
        (1.0 - smoothstep(0.75, 1.0, fract(t * 0.045 + n.z)));
    float2 offset = (n.xy - 0.5) * 0.56;
    float d = length(f - offset);
    float radius = 0.10 + 0.12 * fract(n.z * 7.13);
    float h = 1.0 - smoothstep(0.0, radius, d);
    return h * h * presence * (0.45 + 0.55 * fade);
}

// One layer of sticky sliding rain droplets carving cleared tracks with trailing micro-beads.
// Returns float2(height, fogClearMask).
float2 slidingLayer(float2 uv, float t, float2 gridScale, float speed, float layerSeed) {
    float2 st = uv * gridScale;
    st.y -= t * speed;
    float2 id = floor(st);
    float seed = hash12(id + float2(layerSeed, 3.7));
    st.y += seed;
    id = floor(st);
    float3 rnd = hash32(id + float2(layerSeed, 17.3));
    float2 cell = fract(st) - 0.5;

    // Gentle stick-slip gravity burst (never reverses upward).
    float wPhase = t * (speed * 2.1) + rnd.x * 6.2831;
    float localY = -0.07 * cos(wPhase) - 0.02 * sin(wPhase * 2.0 + rnd.y * 6.28);

    // Sinusoidal S-wave path locked to world Y so droplet head and trailing beads share one track.
    float pathWave = uv.y * 10.5 + rnd.y * 6.2831;
    float curveX = (0.16 * sin(pathWave) + 0.07 * sin(pathWave * 2.3 + rnd.z * 3.1)) * (0.6 + 0.4 * rnd.x);
    float baseX = (rnd.x - 0.5) * 0.38;
    float dx = cell.x - clamp(baseX + curveX, -0.34, 0.34);

    // Multiply dy by (gridScale.x / gridScale.y) so circles/teardrops have exact 1:1 screen aspect!
    float cellAspect = gridScale.x / max(gridScale.y, 0.01);
    float dyIso = (cell.y - localY) * cellAspect;

    // Gravity-pulled teardrop head: slightly fuller bottom bulge, softly tapered top.
    float teardropY = dyIso > 0.0 ? dyIso * 1.15 : dyIso * 0.78;
    float headRadius = 0.15 + 0.06 * rnd.z;
    float headDist = length(float2(dx, teardropY));
    float activeMask = step(0.24, rnd.z);
    float head = (1.0 - smoothstep(0.015, headRadius, headDist)) * activeMask;

    // Tiny residual water beads clinging along the cleared track strictly above localY.
    float wakeY = localY - cell.y;
    float insideWake = smoothstep(0.0, 0.04, wakeY) * (1.0 - smoothstep(0.18, 0.52, wakeY)) * activeMask;
    float beadFreq = 8.5;
    float beadCellCoord = st.y * beadFreq + rnd.y * 5.0;
    float beadRnd = hash12(float2(id.x * 13.0 + layerSeed, floor(beadCellCoord)));
    float subCellY = fract(beadCellCoord) - 0.5;
    float beadDyIso = subCellY * (cellAspect / beadFreq);
    float beadDist = length(float2(dx, beadDyIso));
    float wakeFade = 1.0 - clamp(wakeY / 0.52, 0.0, 1.0);
    float beadRadius = (0.042 + 0.042 * beadRnd) * (0.45 + 0.55 * wakeFade);
    float trailBeads = (1.0 - smoothstep(0.008, beadRadius, beadDist)) * insideWake * step(0.35, beadRnd);

    // Cleared condensation track wiped clean by the sliding drop.
    float fogWipe = (1.0 - smoothstep(headRadius * 0.32, headRadius * 1.08, abs(dx))) * insideWake;
    float dropHeight = max(head, trailBeads * 0.72);
    return float2(dropHeight, max(head, fogWipe * 0.90));
}

float2 rainSurface(float2 uv, float t) {
    float2 l1 = slidingLayer(uv, t, float2(5.2, 0.90), 0.14, 3.1);
    float2 l2 = slidingLayer(uv + float2(0.37, 0.19), t * 0.85, float2(8.4, 1.35), 0.10, 11.7);
    float wipe = clamp(max(l1.y, l2.y), 0.0, 1.0);
    float statics = staticCondensation(uv, t) * (1.0 - wipe * 0.92);
    float height = clamp(max(max(l1.x, l2.x * 0.85), statics * 0.44), 0.0, 1.0);
    return float2(height, wipe);
}

float bokehOrb(float2 uv, float2 center, float radius, float blurSoftness) {
    float d = length(uv - center) / max(radius, 0.001);
    float edge = clamp(blurSoftness, 0.06, 0.55);
    float disc = 1.0 - smoothstep(1.0 - edge, 1.0 + edge, d);
    float rim = (1.0 - smoothstep(0.76, 1.0 + edge, d)) * smoothstep(0.45, 0.84, d) * (0.34 - edge * 0.32);
    return disc * 0.66 + max(rim, 0.0);
}

float3 nocturnalBackdrop(
    float2 uv,
    float blur,
    float t,
    float3 primary,
    float3 secondary,
    float3 tertiary,
    float tint
) {
    float mist = gfbm4(uv * 2.1 + float2(t * 0.012, -t * 0.008));
    float horizon = smoothstep(-0.45, 0.50, uv.y);
    float3 skyBase = mix(float3(0.032, 0.044, 0.076), primary * 0.18 + float3(0.03, 0.04, 0.07), 0.65 * tint);
    float3 horizonBase = mix(float3(0.065, 0.088, 0.145), secondary * 0.24 + float3(0.05, 0.06, 0.10), 0.70 * tint);
    float3 col = mix(skyBase, horizonBase, 0.45 * horizon + 0.45 * smoothstep(0.24, 0.84, mist));

    float3 warmAmber = float3(0.98, 0.64, 0.28);
    float3 streetCyan = float3(0.32, 0.74, 0.98);
    float3 brakeRuby = float3(0.95, 0.30, 0.26);

    float3 orb1Col = mix(warmAmber, primary, 0.78 * tint);
    float3 orb2Col = mix(streetCyan, secondary, 0.78 * tint);
    float3 orb3Col = mix(brakeRuby, tertiary, 0.78 * tint);
    float3 orb4Col = mix(float3(0.88, 0.78, 0.62), 0.5 * (primary + secondary), 0.75 * tint);

    float b = blur;
    col += orb1Col * bokehOrb(uv, float2(-0.18 + 0.02 * sin(t * 0.14), -0.24), 0.12 + b * 0.13, 0.16 + b * 0.26) * 0.44;
    col += orb2Col * bokehOrb(uv, float2(0.20, -0.18 + 0.02 * cos(t * 0.12)), 0.11 + b * 0.12, 0.15 + b * 0.25) * 0.42;
    col += orb3Col * bokehOrb(uv, float2(-0.12, 0.16 + 0.02 * sin(t * 0.18)), 0.12 + b * 0.13, 0.16 + b * 0.26) * 0.36;
    col += orb4Col * bokehOrb(uv, float2(0.17 + 0.02 * cos(t * 0.15), 0.24), 0.13 + b * 0.14, 0.18 + b * 0.28) * 0.38;
    col += orb1Col * bokehOrb(uv, float2(0.03 * sin(t * 0.11), -0.02), 0.09 + b * 0.11, 0.14 + b * 0.24) * 0.30;
    col += orb2Col * bokehOrb(uv, float2(-0.23, 0.02 * cos(t * 0.16)), 0.08 + b * 0.10, 0.12 + b * 0.22) * 0.28;
    col += orb3Col * bokehOrb(uv, float2(0.23, -0.02 * sin(t * 0.17)), 0.085 + b * 0.10, 0.12 + b * 0.22) * 0.30;
    col += orb4Col * bokehOrb(uv, float2(-0.04, 0.38), 0.11 + b * 0.12, 0.16 + b * 0.26) * 0.28;
    col += orb2Col * bokehOrb(uv, float2(-0.20, -0.40), 0.09 + b * 0.11, 0.14 + b * 0.24) * 0.26;
    col += orb1Col * bokehOrb(uv, float2(0.19, 0.40), 0.10 + b * 0.11, 0.14 + b * 0.24) * 0.26;
    return col;
}

half4 main(float2 fragCoord) {
    float2 res = max(uResolution, float2(1.0, 1.0));
    float2 aspectUv = (fragCoord - 0.5 * res) / max(res.y, 1.0);
    float tint = clamp(uTint, 0.0, 1.0);

    float2 surf = rainSurface(aspectUv, uTime);
    float h = surf.x;
    float wipe = surf.y;

    // Finite-difference gradient kept in small natural lens units so refraction stays crisp.
    float eps = 0.0020;
    float hx = rainSurface(aspectUv + float2(eps, 0.0), uTime).x;
    float hy = rainSurface(aspectUv + float2(0.0, eps), uTime).x;
    float2 grad = float2(hx - h, hy - h);

    float2 refractUv = aspectUv - grad * 0.36;
    float glassFog = 0.90 * (1.0 - clamp(wipe * 0.85 + h * 0.95, 0.0, 1.0));
    float3 glassCol = nocturnalBackdrop(
        refractUv,
        glassFog,
        uTime,
        uPrimary,
        uSecondary,
        uTertiary,
        tint
    );

    // Subtle cool twilight condensation veil outside drops and cleared tracks.
    float3 fogMist = mix(float3(0.07, 0.095, 0.145), uPrimary * 0.20 + float3(0.05, 0.07, 0.11), 0.55 * tint);
    glassCol = mix(glassCol, fogMist, glassFog * 0.20);

    // Crisp upper-left sky specular reflection + gentle lower caustic highlight on drop domes.
    float3 n3 = normalize(float3(grad * 14.0, 1.0));
    float spec = pow(clamp(dot(n3, normalize(float3(-0.45, -0.70, 0.55))), 0.0, 1.0), 14.0);
    float caustic = smoothstep(0.10, 0.55, h) * clamp(grad.y * 4.5 + 0.15, 0.0, 0.45);
    float dropMask = smoothstep(0.06, 0.36, h);
    glassCol += mix(float3(0.82, 0.90, 1.0), uPrimary * 0.4 + 0.6, 0.35 * tint) * spec * dropMask * 0.42;
    glassCol += glassCol * caustic * 0.55;

    return half4(clamp(glassCol, 0.0, 1.0) * uVisibility, uVisibility);
}
"""

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun DrawScope.drawAuroraShader(
    shader: RuntimeShader,
    paint: PlatformPaint,
    sim: AuroraSimulation,
    palette: AtmospherePalette,
    tintStrength: Float,
    visibility: Float,
) {
    shader.setFloatUniform("uResolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
    shader.setFloatUniform("uTime", sim.timeSec)
    shader.setFloatUniform("uPrimary", palette.primary.red, palette.primary.green, palette.primary.blue)
    shader.setFloatUniform("uSecondary", palette.secondary.red, palette.secondary.green, palette.secondary.blue)
    shader.setFloatUniform("uTertiary", palette.tertiary.red, palette.tertiary.green, palette.tertiary.blue)
    shader.setFloatUniform("uEnergy", sim.energySmoothed)
    shader.setFloatUniform("uTint", tintStrength.coerceIn(0f, 1f))
    shader.setFloatUniform("uVisibility", visibility)
    paint.shader = shader
    drawIntoCanvas { canvas ->
        canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint)
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun DrawScope.drawWindowRainShader(
    shader: RuntimeShader,
    paint: PlatformPaint,
    timeSec: Float,
    palette: AtmospherePalette,
    tintStrength: Float,
    visibility: Float,
) {
    shader.setFloatUniform("uResolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
    shader.setFloatUniform("uTime", timeSec)
    shader.setFloatUniform("uPrimary", palette.primary.red, palette.primary.green, palette.primary.blue)
    shader.setFloatUniform("uSecondary", palette.secondary.red, palette.secondary.green, palette.secondary.blue)
    shader.setFloatUniform("uTertiary", palette.tertiary.red, palette.tertiary.green, palette.tertiary.blue)
    shader.setFloatUniform("uTint", tintStrength.coerceIn(0f, 1f))
    shader.setFloatUniform("uVisibility", visibility)
    paint.shader = shader
    drawIntoCanvas { canvas ->
        canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint)
    }
}

internal fun DrawScope.drawAuroraFallback(
    sim: AuroraSimulation,
    palette: AtmospherePalette,
    tintStrength: Float,
    visibility: Float,
) {
    val t = sim.timeSec
    val e = sim.energySmoothed
    val tint = (0.62f * tintStrength).coerceIn(0f, 1f)
    val emerald = lerp(Color(0xFF28F0A4), palette.primary, tint)
    val violet = lerp(Color(0xFF9050EB), palette.tertiary, tint)
    val cyan = lerp(Color(0xFF24C2EB), palette.secondary, tint)
    drawRect(
        brush =
            Brush.verticalGradient(
                0f to Color(0xFF03060C).copy(alpha = visibility),
                1f to Color(0xFF07121A).copy(alpha = visibility),
            ),
    )
    drawRect(
        brush =
            Brush.radialGradient(
                colors = listOf(emerald.copy(alpha = (0.28f + 0.18f * e) * visibility), Color.Transparent),
                center = Offset(size.width * (0.38f + 0.14f * sin(t * 0.25f)), size.height * 0.34f),
                radius = size.maxDimension * 0.65f,
            ),
    )
    drawRect(
        brush =
            Brush.radialGradient(
                colors = listOf(violet.copy(alpha = (0.22f + 0.14f * e) * visibility), Color.Transparent),
                center = Offset(size.width * (0.64f + 0.12f * cos(t * 0.20f)), size.height * 0.22f),
                radius = size.maxDimension * 0.58f,
            ),
    )
    drawRect(
        brush =
            Brush.radialGradient(
                colors = listOf(cyan.copy(alpha = (0.20f + 0.12f * e) * visibility), Color.Transparent),
                center = Offset(size.width * (0.50f - 0.10f * sin(t * 0.31f)), size.height * 0.44f),
                radius = size.maxDimension * 0.52f,
            ),
    )
}

internal fun DrawScope.drawWindowRainFallback(
    timeSec: Float,
    palette: AtmospherePalette,
    tintStrength: Float,
    visibility: Float,
) {
    val tint = (0.70f * tintStrength).coerceIn(0f, 1f)
    drawRect(color = Color(0xFF080B12).copy(alpha = visibility))
    val orbs =
        listOf(
            Triple(0.22f, 0.26f, lerp(Color(0xFFF2A452), palette.primary, tint)),
            Triple(0.78f, 0.30f, lerp(Color(0xFF5CBEF5), palette.secondary, tint)),
            Triple(0.32f, 0.70f, lerp(Color(0xFFEB5042), palette.tertiary, tint)),
            Triple(0.74f, 0.74f, lerp(Color(0xFFF2A452), palette.primary, tint)),
        )
    orbs.forEachIndexed { idx, (xf, yf, col) ->
        val drift = 0.02f * sin(timeSec * 0.2f + idx * 1.4f)
        drawCircle(
            brush =
                Brush.radialGradient(
                    colors = listOf(col.copy(alpha = 0.24f * visibility), Color.Transparent),
                    center = Offset(size.width * (xf + drift), size.height * yf),
                    radius = size.minDimension * 0.28f,
                ),
            radius = size.minDimension * 0.28f,
            center = Offset(size.width * (xf + drift), size.height * yf),
        )
    }
}

internal fun DrawScope.drawAuroraSky(
    sim: AuroraSimulation,
    palette: AtmospherePalette,
    tintStrength: Float,
    visibility: Float,
) {
    val t = sim.timeSec
    val starTint = lerp(Color(0xFFC8E4FF), palette.secondary, 0.28f * tintStrength)
    for (s in sim.stars) {
        val twinkle = 0.42f + 0.58f * (0.5f + 0.5f * sin(t * s.speed + s.phase))
        val alpha = (twinkle * (0.26f + 0.54f * s.magnitude) * visibility).coerceIn(0f, 0.9f)
        drawCircle(
            color = starTint.copy(alpha = alpha),
            radius = s.radiusScale * 0.95.dp.toPx(),
            center = Offset(s.xFrac * size.width, s.yFrac * size.height),
        )
    }
    drawAuroraMotes(sim, palette, tintStrength, foreground = false, visibility = visibility)
}

internal fun DrawScope.drawAuroraForeground(
    sim: AuroraSimulation,
    palette: AtmospherePalette,
    tintStrength: Float,
    visibility: Float,
) {
    drawAuroraMotes(sim, palette, tintStrength, foreground = true, visibility = visibility)
}

private fun DrawScope.drawAuroraMotes(
    sim: AuroraSimulation,
    palette: AtmospherePalette,
    tintStrength: Float,
    foreground: Boolean,
    visibility: Float,
) {
    val t = sim.timeSec
    val e = sim.energySmoothed
    val blend = (0.55f * tintStrength).coerceIn(0f, 1f)
    for (m in sim.motes) {
        if (m.foreground != foreground) continue
        val pulse = 0.35f + 0.65f * (0.5f + 0.5f * sin(t * 1.1f + m.phase))
        val tint =
            when (m.tintSlot) {
                0 -> lerp(Color(0xFF5CF6BE), palette.primary, blend)
                1 -> lerp(Color(0xFF60D5FA), palette.secondary, blend)
                else -> lerp(Color(0xFFB794F6), palette.tertiary, blend)
            }
        val baseAlpha = if (foreground) 0.22f else 0.30f
        val r = m.radiusScale * (if (foreground) 2.6.dp else 1.8.dp).toPx()
        val c = Offset(m.xFrac * size.width, m.yFrac * size.height)
        drawCircle(
            brush =
                Brush.radialGradient(
                    colors =
                        listOf(
                            tint.copy(alpha = (baseAlpha * pulse * (0.8f + 0.35f * e) * visibility).coerceIn(0f, 0.7f)),
                            Color.Transparent,
                        ),
                    center = c,
                    radius = r,
                ),
            radius = r,
            center = c,
        )
    }
}

private fun refractionTint(slot: Int, palette: AtmospherePalette, tintStrength: Float): Color {
    val natural =
        when (slot) {
            0 -> Color(0xFFF2AE66)
            1 -> Color(0xFF72C6F8)
            2 -> Color(0xFFE67068)
            else -> Color(0xFFCAE0FF)
        }
    val cover =
        when (slot) {
            0 -> palette.primary
            1 -> palette.secondary
            2 -> palette.tertiary
            else -> palette.primary
        }
    return lerp(natural, cover, (0.78f * tintStrength).coerceIn(0f, 1f))
}

internal fun DrawScope.drawWindowRainGlass(
    sim: WindowRainSimulation,
    palette: AtmospherePalette,
    tintStrength: Float,
    shaderActive: Boolean,
    visibility: Float,
) {
    // On API 33+, WINDOW_RAIN_AGSL computes full optical condensation & droplet refraction natively.
    if (shaderActive) return
    val limit = sim.beads.size / 2
    for (i in 0 until limit) {
        val b = sim.beads[i]
        val c = Offset(b.xFrac * size.width, b.yFrac * size.height)
        val r = b.radiusScale * 2.2.dp.toPx()
        val refr = refractionTint(b.refractionSlot, palette, tintStrength)
        drawCircle(
            brush =
                Brush.radialGradient(
                    colors = listOf(refr.copy(alpha = 0.22f * b.alphaScale * visibility), Color.Transparent),
                    center = c,
                    radius = r,
                ),
            radius = r,
            center = c,
        )
    }
}

internal fun DrawScope.drawWindowRainFront(
    sim: WindowRainSimulation,
    palette: AtmospherePalette,
    tintStrength: Float,
    shaderActive: Boolean,
    visibility: Float,
) {
    // On API 33+, avoid overlaying 2D sticker drops over the physically-based optical refraction shader.
    if (shaderActive) return
    for (runner in sim.runners) {
        val headX = runner.xFrac * size.width
        val headY = runner.yFrac * size.height
        val r = runner.radiusScale * 2.4.dp.toPx()
        val a = (runner.alpha * visibility).coerceIn(0f, 0.72f)
        if (a <= 0.01f) continue
        val refr = lerp(refractionTint(runner.refractionSlot, palette, tintStrength), Color.White, 0.28f)
        drawCircle(
            brush =
                Brush.radialGradient(
                    0f to Color.White.copy(alpha = 0.48f * a),
                    0.45f to refr.copy(alpha = 0.24f * a),
                    1f to Color.Transparent,
                    center = Offset(headX, headY),
                    radius = r,
                ),
            radius = r,
            center = Offset(headX, headY),
        )
    }
}
