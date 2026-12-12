package dev.jyotiraditya.dmt.presentation.nowplaying

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

internal const val MAX_CHILL_RAIN = 56
internal const val MAX_CHILL_SPLASHES = 32
internal const val MAX_CHILL_RIPPLES = 18
internal const val MAX_WINDOW_DROPS = 18
internal const val MAX_SUN_MOTES = 64
internal const val MAX_EMBERS = 68
internal const val MAX_SNOWFLAKES = 84
internal const val MAX_SETTLED_SNOW = 36

private const val CHILL_FOREGROUND_DEPTH = 0.62f
private const val SNOW_FOREGROUND_DEPTH = 0.62f

/** Slow glass condensation bead that slips down the screen with surface-tension pauses. */
internal class WindowDrop(
    var x: Float = 0f,
    var y: Float = 0f,
    var vy: Float = 0f,
    var trailLen: Float = 24f,
    var radius: Float = 2.6f,
    var pauseTimer: Float = 0f,
    var alpha: Float = 0.55f,
)

/** Ambient dust speck illuminated according to its proximity to golden diagonal sunbeams. */
internal class SunMote(
    var x: Float = 0f,
    var y: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var depth: Float = 0.5f,
    var radius: Float = 2f,
    var phase: Float = 0f,
    var shimmerSpeed: Float = 1f,
    var brightness: Float = 0.5f,
)

/** Glowing hearth ember buoyed upward by convection plumes around the UI. */
internal class EmberParticle(
    var x: Float = 0f,
    var y: Float = 0f,
    var prevX: Float = 0f,
    var prevY: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var depth: Float = 0.5f,
    var radius: Float = 2f,
    var age: Float = 0f,
    var maxAge: Float = 3.2f,
    var phase: Float = 0f,
    var swayFreq: Float = 1.6f,
    var flickerPhase: Float = 0f,
    var active: Boolean = false,
)

internal class SnowFlake(
    var x: Float = 0f,
    var y: Float = 0f,
    var vy: Float = 0f,
    var depth: Float = 0.5f,
    var radius: Float = 2f,
    var phase: Float = 0f,
    var flutterSpeed: Float = 1.2f,
    var driftAmp: Float = 24f,
)

internal class SettledSnow(
    var x: Float = 0f,
    var y: Float = 0f,
    var radius: Float = 2f,
    var age: Float = 0f,
    var maxAge: Float = 3.5f,
    var active: Boolean = false,
)

/**
 * Evaluates normalized warm sunbeam intensity (`0f..1f`) at normalized viewport coordinates
 * `([xFrac], [yFrac])` radiating diagonally from off-screen upper-right `(1.18, -0.24)`.
 */
internal fun sunbeamIntensityAt(xFrac: Float, yFrac: Float, timeSec: Float): Float {
    val dx = xFrac - 1.18f
    val dy = yFrac + 0.24f
    val dist = kotlin.math.hypot(dx, dy).coerceAtLeast(0.05f)
    val angle = kotlin.math.atan2(dy, dx)
    val delta = angle - 2.28f
    val cone = exp(-delta * delta * 2.1f)
    val shaft1 = 0.5f + 0.5f * sin(delta * 10.0f + sin(timeSec * 0.22f) * 0.45f)
    val shaft2 = 0.5f + 0.5f * sin(delta * 17.0f - timeSec * 0.16f + 1.2f)
    val radial = exp(-dist * 0.90f)
    return (cone * radial * (0.35f + 0.42f * shaft1 + 0.23f * shaft2)).coerceIn(0f, 1f)
}

/**
 * Fixed-pool physics for [AmbientScene.RAINY_CHILL]: soft diagonal drizzle colliding with UI
 * ledges plus glossy glass condensation beads slipping downward in fits and starts.
 */
internal class RainyChillSimulation(private val random: Random = Random.Default) {
    val drops = Array(MAX_CHILL_RAIN) { RainDrop() }
    val splashes = Array(MAX_CHILL_SPLASHES) { SplashParticle() }
    val ripples = Array(MAX_CHILL_RIPPLES) { ImpactRipple() }
    val windowDrops = Array(MAX_WINDOW_DROPS) { WindowDrop() }

    var timeSec: Float = 0f
        private set

    private var initialized = false
    private var splashCursor = 0
    private var rippleCursor = 0

    fun step(
        dtSec: Float,
        width: Float,
        height: Float,
        playing: Boolean,
        targets: SceneTargets,
    ) {
        val dt = dtSec.coerceIn(0f, 0.033f)
        if (width <= 1f || height <= 1f || dt <= 0f) return

        if (!initialized) {
            seed(width, height)
            initialized = true
        }

        val pace = if (playing) 1f else 0.40f
        timeSec += dt * pace
        val sway = sin(timeSec * 0.45f) * 14f

        for (d in drops) {
            val prevY = d.y
            d.x += (d.vx + sway * d.depth) * dt * pace
            d.y += d.vy * dt * pace

            var hitY: Float? = null
            if (d.depth >= CHILL_FOREGROUND_DEPTH) {
                hitY =
                    hitTop(d.x, prevY, d.y, targets.cover)
                        ?: hitTop(d.x, prevY, d.y, targets.seekBar)
                        ?: hitTop(d.x, prevY, d.y, targets.playButton)
            }
            if (hitY != null) {
                spawnSplash(d.x, hitY)
                spawnRipple(d.x, hitY, 9f + d.depth * 8f)
                resetRainDrop(d, width, height, randomY = false)
            } else if (d.y - d.length > height || d.x < -120f || d.x > width + 120f) {
                resetRainDrop(d, width, height, randomY = false)
            }
        }

        for (p in splashes) {
            if (!p.active) continue
            p.age += dt
            if (p.age >= p.maxAge) {
                p.active = false
                continue
            }
            p.vy += 380f * dt
            p.x += p.vx * dt
            p.y += p.vy * dt
        }

        for (r in ripples) {
            if (!r.active) continue
            r.age += dt
            if (r.age >= r.maxAge) r.active = false
        }

        updateWindowDrops(dt, width, height, pace)
    }

    private fun seed(width: Float, height: Float) {
        for (d in drops) resetRainDrop(d, width, height, randomY = true)
        for (w in windowDrops) resetWindowDrop(w, width, height, randomY = true)
    }

    private fun resetRainDrop(drop: RainDrop, width: Float, height: Float, randomY: Boolean) {
        val depth = 0.25f + random.nextFloat() * 0.75f
        drop.depth = depth
        drop.x = random.nextFloat() * (width + 120f) - 40f
        drop.y = if (randomY) random.nextFloat() * height else -16f - random.nextFloat() * 80f
        drop.vy = 320f + depth * 360f
        drop.vx = -22f - depth * 28f
        drop.length = 10f + depth * 18f
        drop.alpha = 0.12f + depth * 0.28f
    }

    private fun resetWindowDrop(drop: WindowDrop, width: Float, height: Float, randomY: Boolean) {
        drop.x = width * (0.04f + random.nextFloat() * 0.92f)
        drop.y = if (randomY) random.nextFloat() * height else -12f - random.nextFloat() * 60f
        drop.vy = 18f + random.nextFloat() * 44f
        drop.trailLen = 22f + random.nextFloat() * 48f
        drop.radius = 1.9f + random.nextFloat() * 1.9f
        drop.pauseTimer = if (random.nextFloat() < 0.35f) 0.4f + random.nextFloat() * 1.1f else 0f
        drop.alpha = 0.32f + random.nextFloat() * 0.35f
    }

    private fun updateWindowDrops(dt: Float, width: Float, height: Float, pace: Float) {
        for (w in windowDrops) {
            if (w.pauseTimer > 0f) {
                w.pauseTimer -= dt * pace
                continue
            }
            w.y += w.vy * dt * pace
            w.x += sin(timeSec * 0.9f + w.y * 0.02f) * 3.5f * dt * pace
            // Surface tension occasionally halts a bead briefly before it slips again.
            if (random.nextFloat() < 0.35f * dt) {
                w.pauseTimer = 0.25f + random.nextFloat() * 0.85f
                w.vy = 16f + random.nextFloat() * 48f
            }
            if (w.y - w.trailLen > height) {
                resetWindowDrop(w, width, height, randomY = false)
            }
        }
    }

    private fun spawnSplash(x: Float, y: Float) {
        val count = 2
        for (i in 0 until count) {
            val p = splashes[splashCursor]
            splashCursor = (splashCursor + 1) % splashes.size
            p.x = x
            p.y = y
            p.vx = (random.nextFloat() - 0.5f) * 95f
            p.vy = -50f - random.nextFloat() * 75f
            p.age = 0f
            p.maxAge = 0.24f + random.nextFloat() * 0.16f
            p.radius = 1.2f + random.nextFloat() * 1.1f
            p.active = true
        }
    }

    private fun spawnRipple(x: Float, y: Float, maxWidth: Float) {
        val r = ripples[rippleCursor]
        rippleCursor = (rippleCursor + 1) % ripples.size
        r.x = x
        r.y = y
        r.age = 0f
        r.maxAge = 0.28f
        r.maxWidth = maxWidth
        r.active = true
    }

    private fun hitTop(x: Float, prevY: Float, nextY: Float, rect: ColliderRect): Float? {
        if (rect.isEmpty || x < rect.left || x > rect.right) return null
        return if (prevY <= rect.top + 5f && nextY >= rect.top) rect.top else null
    }
}

/**
 * Fixed-pool particle simulation for [AmbientScene.SUNLIT]: floating golden dust motes that flare
 * naturally as they drift across diagonal crepuscular sunbeams.
 */
internal class SunlitSimulation(private val random: Random = Random.Default) {
    val motes = Array(MAX_SUN_MOTES) { SunMote() }

    var timeSec: Float = 0f
        private set

    private var initialized = false

    fun step(
        dtSec: Float,
        width: Float,
        height: Float,
        playing: Boolean,
        targets: SceneTargets,
    ) {
        val dt = dtSec.coerceIn(0f, 0.033f)
        if (width <= 1f || height <= 1f || dt <= 0f) return

        if (!initialized) {
            for (m in motes) seedMote(m, width, height)
            initialized = true
        }

        val pace = if (playing) 1f else 0.30f
        timeSec += dt * pace

        for (m in motes) {
            val driftX = sin(timeSec * 0.42f + m.phase) * 14f * m.depth
            val driftY = kotlin.math.cos(timeSec * 0.35f + m.phase * 1.4f) * 10f * m.depth
            var stepVx = m.vx + driftX
            val stepVy = m.vy + driftY

            // Subtle convection deflection around the album cover bounds.
            if (!targets.cover.isEmpty &&
                m.y in (targets.cover.top - 10f)..(targets.cover.bottom + 10f) &&
                m.x in targets.cover.left..targets.cover.right
            ) {
                val center = (targets.cover.left + targets.cover.right) * 0.5f
                stepVx += if (m.x < center) -24f else 24f
            }

            m.x += stepVx * dt * pace
            m.y += stepVy * dt * pace

            if (m.x < -20f) m.x = width + 18f
            if (m.x > width + 20f) m.x = -18f
            if (m.y < -20f) m.y = height + 18f
            if (m.y > height + 20f) m.y = -18f

            val beam = sunbeamIntensityAt((m.x / width).coerceIn(0f, 1f), (m.y / height).coerceIn(0f, 1f), timeSec)
            val shimmer = 0.55f + 0.45f * sin(timeSec * m.shimmerSpeed + m.phase)
            m.brightness = (0.14f + 0.86f * beam) * shimmer
        }
    }

    private fun seedMote(mote: SunMote, width: Float, height: Float) {
        val depth = 0.25f + random.nextFloat() * 0.75f
        mote.depth = depth
        mote.x = random.nextFloat() * width
        mote.y = random.nextFloat() * height
        mote.vx = -6f - random.nextFloat() * 14f
        mote.vy = -5f + random.nextFloat() * 12f
        mote.radius = 1.1f + depth * 2.1f
        mote.phase = random.nextFloat() * (2f * PI.toFloat())
        mote.shimmerSpeed = 0.8f + random.nextFloat() * 1.5f
        mote.brightness = 0.4f
    }
}

/**
 * Fixed-pool buoyant particle engine for [AmbientScene.EMBERS]: warm glowing embers rising from
 * below with swirling convection turbulence and smooth deflection around UI blocks.
 */
internal class EmbersSimulation(private val random: Random = Random.Default) {
    val embers = Array(MAX_EMBERS) { EmberParticle() }

    var timeSec: Float = 0f
        private set

    private var initialized = false

    fun step(
        dtSec: Float,
        width: Float,
        height: Float,
        playing: Boolean,
        targets: SceneTargets,
    ) {
        val dt = dtSec.coerceIn(0f, 0.033f)
        if (width <= 1f || height <= 1f || dt <= 0f) return

        if (!initialized) {
            for (i in embers.indices) {
                spawnEmber(embers[i], width, height, randomY = true)
            }
            initialized = true
        }

        val pace = if (playing) 1f else 0.35f
        timeSec += dt * pace

        for (e in embers) {
            if (!e.active) {
                spawnEmber(e, width, height, randomY = false)
                continue
            }
            e.age += dt * pace
            if (e.age >= e.maxAge || e.y < -30f) {
                spawnEmber(e, width, height, randomY = false)
                continue
            }

            e.prevX = e.x
            e.prevY = e.y

            val swirlX =
                sin(timeSec * e.swayFreq + e.phase) * 38f +
                    sin(timeSec * e.swayFreq * 2.1f + e.flickerPhase) * 16f
            var pushX = 0f
            pushX += deflectAround(e.x, e.y, targets.cover)
            pushX += deflectAround(e.x, e.y, targets.playButton)

            e.vx += ((swirlX + pushX) - e.vx) * (dt * 2.4f).coerceAtMost(1f)
            e.x += e.vx * dt * pace
            e.y += e.vy * dt * pace
        }
    }

    private fun spawnEmber(e: EmberParticle, width: Float, height: Float, randomY: Boolean) {
        val depth = 0.25f + random.nextFloat() * 0.75f
        val sx = width * (0.04f + random.nextFloat() * 0.92f)
        val sy = if (randomY) height * (0.15f + random.nextFloat() * 0.85f) else height + random.nextFloat() * 32f
        e.x = sx
        e.y = sy
        e.prevX = sx
        e.prevY = sy
        e.vx = (random.nextFloat() - 0.5f) * 24f
        e.vy = -(78f + depth * 125f)
        e.depth = depth
        e.radius = 1.1f + depth * 1.9f
        e.age = if (randomY) random.nextFloat() * 1.6f else 0f
        e.maxAge = 2.6f + random.nextFloat() * 2.6f
        e.phase = random.nextFloat() * (2f * PI.toFloat())
        e.swayFreq = 1.1f + random.nextFloat() * 1.5f
        e.flickerPhase = random.nextFloat() * (2f * PI.toFloat())
        e.active = true
    }

    private fun deflectAround(x: Float, y: Float, rect: ColliderRect): Float {
        if (rect.isEmpty) return 0f
        if (y < rect.top - 12f || y > rect.bottom + 24f) return 0f
        if (x < rect.left - 12f || x > rect.right + 12f) return 0f
        val center = (rect.left + rect.right) * 0.5f
        return if (x < center) -110f else 110f
    }
}

/**
 * Fixed-pool simulation for [AmbientScene.SNOWFALL]: 3-layer drifting snowflakes that settle gently
 * onto UI ledges when falling through the foreground, glisten, and melt away cleanly.
 */
internal class SnowfallSimulation(private val random: Random = Random.Default) {
    val flakes = Array(MAX_SNOWFLAKES) { SnowFlake() }
    val settled = Array(MAX_SETTLED_SNOW) { SettledSnow() }

    var timeSec: Float = 0f
        private set

    private var initialized = false
    private var settledCursor = 0

    fun step(
        dtSec: Float,
        width: Float,
        height: Float,
        playing: Boolean,
        targets: SceneTargets,
    ) {
        val dt = dtSec.coerceIn(0f, 0.033f)
        if (width <= 1f || height <= 1f || dt <= 0f) return

        if (!initialized) {
            for (f in flakes) resetFlake(f, width, height, randomY = true)
            initialized = true
        }

        val pace = if (playing) 1f else 0.42f
        timeSec += dt * pace
        val alpineBreeze = sin(timeSec * 0.35f) * 26f + 12f

        for (f in flakes) {
            val prevY = f.y
            val flutter = sin(timeSec * f.flutterSpeed + f.phase) * f.driftAmp
            f.x += (alpineBreeze + flutter) * dt * pace * f.depth
            f.y += f.vy * dt * pace

            var hitY: Float? = null
            if (f.depth >= SNOW_FOREGROUND_DEPTH) {
                hitY =
                    hitTop(f.x, prevY, f.y, targets.cover)
                        ?: hitTop(f.x, prevY, f.y, targets.seekBar)
                        ?: hitTop(f.x, prevY, f.y, targets.playButton)
            }

            if (hitY != null) {
                spawnSettled(f.x, hitY, f.radius * 0.85f)
                resetFlake(f, width, height, randomY = false)
            } else if (f.y - f.radius > height || f.x < -60f || f.x > width + 60f) {
                resetFlake(f, width, height, randomY = false)
            }
        }

        for (s in settled) {
            if (!s.active) continue
            s.age += dt
            if (s.age >= s.maxAge) s.active = false
        }
    }

    private fun resetFlake(f: SnowFlake, width: Float, height: Float, randomY: Boolean) {
        val depth = 0.22f + random.nextFloat() * 0.78f
        f.depth = depth
        f.x = random.nextFloat() * (width + 80f) - 40f
        f.y = if (randomY) random.nextFloat() * height else -12f - random.nextFloat() * 60f
        f.vy = 38f + depth * 66f
        f.radius = 1.2f + depth * 2.6f
        f.phase = random.nextFloat() * (2f * PI.toFloat())
        f.flutterSpeed = 0.9f + random.nextFloat() * 1.6f
        f.driftAmp = 14f + random.nextFloat() * 24f
    }

    private fun spawnSettled(x: Float, y: Float, radius: Float) {
        val s = settled[settledCursor]
        settledCursor = (settledCursor + 1) % settled.size
        s.x = x
        s.y = y
        s.radius = radius.coerceIn(1.2f, 3.2f)
        s.age = 0f
        s.maxAge = 2.6f + random.nextFloat() * 2.2f
        s.active = true
    }

    private fun hitTop(x: Float, prevY: Float, nextY: Float, rect: ColliderRect): Float? {
        if (rect.isEmpty || x < rect.left || x > rect.right) return null
        return if (prevY <= rect.top + 4f && nextY >= rect.top) rect.top else null
    }
}
