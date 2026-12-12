package dev.jyotiraditya.dmt.presentation.nowplaying

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

internal const val MAX_RAINDROPS = 108
internal const val MAX_SPLASHES = 60
internal const val MAX_RIPPLES = 20
internal const val MAX_EDGE_BEADS = 12
internal const val MAX_SPARKS = 64
internal const val BOLT_DURATION_SEC = 0.46f
internal const val BOLT_REVEAL_SEC = 0.048f
internal const val BOLT_MIN_COOLDOWN_SEC = 4.2f
internal const val BOLT_MAX_COOLDOWN_SEC = 8.6f

private const val RAIN_FOREGROUND_DEPTH = 0.65f
private const val RAIN_GRAVITY_PX = 590f
private const val SPARK_GRAVITY_PX = 940f
private const val BEAD_ACCEL_PX = 210f

/** Pure-Kotlin axis-aligned UI collider bounds inside the player viewport. */
internal data class ColliderRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float
        get() = (right - left).coerceAtLeast(0f)

    val height: Float
        get() = (bottom - top).coerceAtLeast(0f)

    val isEmpty: Boolean
        get() = width <= 1f || height <= 1f

    companion object {
        val Empty = ColliderRect(0f, 0f, 0f, 0f)
    }
}

/** Snapshot of interactive UI bounds that rain drops, lightning bolts and sparks react to. */
internal data class SceneTargets(
    val cover: ColliderRect = ColliderRect.Empty,
    val seekBar: ColliderRect = ColliderRect.Empty,
    val playButton: ColliderRect = ColliderRect.Empty,
)

internal class RainDrop(
    var x: Float = 0f,
    var y: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var length: Float = 0f,
    var depth: Float = 0.5f,
    var alpha: Float = 0.25f,
)

internal class SplashParticle(
    var x: Float = 0f,
    var y: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var age: Float = 0f,
    var maxAge: Float = 0.35f,
    var radius: Float = 2f,
    var active: Boolean = false,
)

internal class ImpactRipple(
    var x: Float = 0f,
    var y: Float = 0f,
    var age: Float = 0f,
    var maxAge: Float = 0.18f,
    var maxWidth: Float = 14f,
    var active: Boolean = false,
)

internal class EdgeBead(
    var x: Float = 0f,
    var y: Float = 0f,
    var vy: Float = 0f,
    var stopY: Float = 0f,
    var radius: Float = 2.2f,
    var age: Float = 0f,
    var maxAge: Float = 1.1f,
    var active: Boolean = false,
)

internal class SparkParticle(
    var x: Float = 0f,
    var y: Float = 0f,
    var prevX: Float = 0f,
    var prevY: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var age: Float = 0f,
    var maxAge: Float = 0.7f,
    var heat: Float = 1f,
    var active: Boolean = false,
)

internal data class BoltSegment(
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    val thickness: Float,
    val branch: Boolean,
    val revealAt: Float,
)

internal class LightningBolt {
    val segments = ArrayList<BoltSegment>(48)
    val crackles = ArrayList<BoltSegment>(8)
    var impactX: Float = 0f
    var impactY: Float = 0f
    var age: Float = 0f
    var duration: Float = BOLT_DURATION_SEC
    var active: Boolean = false
}

/** Starfield entry for the cosmic nebula backdrop. */
internal data class NebulaStar(
    val xFrac: Float,
    val yFrac: Float,
    val radiusScale: Float,
    val magnitude: Float,
    val phase: Float,
    val speed: Float,
    val tempSlot: Int,
    val flare: Boolean,
)

/**
 * Builds a deterministic starfield following a realistic brightness power-law: many faint distant
 * pinpoints, a scatter of medium glowing stars, and 5 bright hero stars with soft diffraction rays.
 */
internal fun buildNebulaStars(count: Int = 96, seed: Int = 1337): List<NebulaStar> {
    val rng = Random(seed)
    return List(count) { index ->
        val flare = index < 5
        val magnitude =
            if (flare) {
                0.86f + rng.nextFloat() * 0.14f
            } else {
                0.18f + rng.nextFloat().pow(2.4f) * 0.65f
            }
        val radiusScale =
            if (flare) {
                1.35f + rng.nextFloat() * 0.45f
            } else {
                0.55f + magnitude * 0.95f
            }
        NebulaStar(
            xFrac = rng.nextFloat(),
            yFrac = rng.nextFloat(),
            radiusScale = radiusScale,
            magnitude = magnitude,
            phase = rng.nextFloat() * (2f * PI.toFloat()),
            speed = 0.45f + rng.nextFloat() * 1.45f,
            tempSlot = index % 4,
            flare = flare,
        )
    }
}

/**
 * Fixed-pool 2D particle and lightning simulation for [AmbientScene.STORM]. Zero per-frame heap
 * allocations after initialization and fully bounded particle lifetimes.
 */
internal class StormSimulation(private val random: Random = Random.Default) {
    val raindrops = Array(MAX_RAINDROPS) { RainDrop() }
    val splashes = Array(MAX_SPLASHES) { SplashParticle() }
    val ripples = Array(MAX_RIPPLES) { ImpactRipple() }
    val edgeBeads = Array(MAX_EDGE_BEADS) { EdgeBead() }
    val sparks = Array(MAX_SPARKS) { SparkParticle() }
    val bolt = LightningBolt()

    var cloudFlash: Float = 0f
        private set
    var cloudFlashX: Float = 0.5f
        private set
    var cloudFlashY: Float = 0.18f
        private set
    var timeSec: Float = 0f
        private set
    var nextBoltInSec: Float = 2.6f
        private set
    var gustStrength: Float = -95f
        private set

    private var initialized = false
    private var splashCursor = 0
    private var rippleCursor = 0
    private var beadCursor = 0
    private var sparkCursor = 0
    private var gustTarget = -105f
    private var gustTimerSec = 1.8f
    private var distantFlickerInSec = 1.9f
    private var flickerBurstsRemaining = 0

    /**
     * Advances the storm physics by [dtSec] inside a `[width] x [height]` viewport. Returns `true`
     * on the exact step when a new lightning bolt strikes so UI haptics can fire in sync.
     */
    fun step(
        dtSec: Float,
        width: Float,
        height: Float,
        playing: Boolean,
        targets: SceneTargets,
    ): Boolean {
        val dt = dtSec.coerceIn(0f, 0.033f)
        if (width <= 1f || height <= 1f || dt <= 0f) return false

        if (!initialized) {
            seedRaindrops(width, height)
            initialized = true
        }

        val intensity = if (playing) 1f else 0.52f
        timeSec += dt * (if (playing) 1f else 0.42f)

        gustTimerSec -= dt
        if (gustTimerSec <= 0f) {
            gustTarget = (-155f + random.nextFloat() * 195f) * intensity
            gustTimerSec = 1.5f + random.nextFloat() * 2.0f
        }
        gustStrength += (gustTarget - gustStrength) * (dt * 1.6f).coerceAtMost(1f)
        val windX = (gustStrength + 28f * sin(timeSec * 0.85f)) * intensity

        updateRain(dt, width, height, windX, intensity, targets)
        updateSplashes(dt, windX * 0.25f)
        updateRipples(dt)
        updateEdgeBeads(dt)
        updateSparks(dt, windX, targets)

        cloudFlash = (cloudFlash - dt * 2.35f).coerceAtLeast(0f)
        if (bolt.active) {
            bolt.age += dt
            if (bolt.age >= bolt.duration) bolt.active = false
        }

        if (!playing) {
            flickerBurstsRemaining = 0
            return false
        }

        distantFlickerInSec -= dt
        if (distantFlickerInSec <= 0f) {
            if (flickerBurstsRemaining <= 0) {
                cloudFlashX = 0.14f + random.nextFloat() * 0.72f
                cloudFlashY = 0.08f + random.nextFloat() * 0.22f
                flickerBurstsRemaining = 1 + random.nextInt(3)
            }
            cloudFlash = maxOf(cloudFlash, 0.30f + random.nextFloat() * 0.38f)
            flickerBurstsRemaining--
            distantFlickerInSec =
                if (flickerBurstsRemaining > 0) {
                    0.07f + random.nextFloat() * 0.09f
                } else {
                    2.2f + random.nextFloat() * 3.8f
                }
        }

        nextBoltInSec -= dt
        if (nextBoltInSec <= 0f) {
            val (ix, iy) = pickStrikeTarget(width, height, targets)
            triggerBolt(width, height, ix, iy)
            nextBoltInSec =
                BOLT_MIN_COOLDOWN_SEC +
                    random.nextFloat() * (BOLT_MAX_COOLDOWN_SEC - BOLT_MIN_COOLDOWN_SEC)
            return true
        }
        return false
    }

    /** Generates a stepped-leader lightning bolt to ([impactX], [impactY]) with sparks & crackles. */
    fun triggerBolt(width: Float, height: Float, impactX: Float, impactY: Float) {
        val clampedX = impactX.coerceIn(0f, width)
        val clampedY = impactY.coerceIn(0f, height)
        bolt.segments.clear()
        bolt.crackles.clear()

        val startX =
            (clampedX + (random.nextFloat() - 0.5f) * 0.44f * width).coerceIn(12f, width - 12f)
        buildJaggedPath(
            x1 = startX,
            y1 = 0f,
            x2 = clampedX,
            y2 = clampedY,
            jitterSpan = width * 0.11f,
            steps = 18,
            startThickness = 1.25f,
            endThickness = 0.65f,
            branch = false,
            revealStart = 0f,
            revealEnd = 1f,
            dest = bolt.segments,
        )

        // Forked secondary branches + small micro-twigs off the main stepped leader.
        val branchCount = 2 + random.nextInt(3)
        for (b in 0 until branchCount) {
            val idx = 3 + random.nextInt(10)
            val anchor = bolt.segments.getOrNull(idx) ?: continue
            val dirX = if (random.nextBoolean()) 1f else -1f
            val bx2 =
                (anchor.x2 + dirX * width * (0.06f + random.nextFloat() * 0.12f))
                    .coerceIn(8f, width - 8f)
            val by2 =
                (anchor.y2 + height * (0.07f + random.nextFloat() * 0.13f))
                    .coerceAtMost(height * 0.92f)
            buildJaggedPath(
                x1 = anchor.x2,
                y1 = anchor.y2,
                x2 = bx2,
                y2 = by2,
                jitterSpan = width * 0.045f,
                steps = 6,
                startThickness = 0.58f,
                endThickness = 0.25f,
                branch = true,
                revealStart = anchor.revealAt,
                revealEnd = (anchor.revealAt + 0.35f).coerceAtMost(1f),
                dest = bolt.segments,
            )
        }

        // Localized electric discharge crackles radiating off the impact site.
        val crackleCount = 3 + random.nextInt(2)
        for (c in 0 until crackleCount) {
            val angle = -PI.toFloat() * (0.12f + random.nextFloat() * 0.76f)
            val len = 18f + random.nextFloat() * 34f
            val midAngle = angle + (random.nextFloat() - 0.5f) * 0.65f
            val mx = (clampedX + cos(midAngle) * len * 0.5f).coerceIn(4f, width - 4f)
            val my = (clampedY + sin(midAngle) * len * 0.5f).coerceIn(4f, height - 4f)
            val ex = (clampedX + cos(angle) * len).coerceIn(4f, width - 4f)
            val ey = (clampedY + sin(angle) * len).coerceIn(4f, height - 4f)
            bolt.crackles.add(BoltSegment(clampedX, clampedY, mx, my, 0.42f, branch = true, revealAt = 0.9f))
            bolt.crackles.add(BoltSegment(mx, my, ex, ey, 0.32f, branch = true, revealAt = 0.95f))
        }

        bolt.impactX = clampedX
        bolt.impactY = clampedY
        bolt.age = 0f
        bolt.duration = BOLT_DURATION_SEC
        bolt.active = true

        cloudFlash = 0.96f
        cloudFlashX = (clampedX / width).coerceIn(0.1f, 0.9f)
        cloudFlashY = 0.14f

        emitSparks(clampedX, clampedY, count = 24 + random.nextInt(6))
    }

    /** Progressively extends the stepped leader from cloud (`0f`) to target (`1f`) over ~48ms. */
    fun boltRevealFraction(): Float {
        if (!bolt.active) return 0f
        return (bolt.age / BOLT_REVEAL_SEC).coerceIn(0f, 1f)
    }

    /** Double-flicker brightness curve over the active bolt's lifetime in `0f..1f`. */
    fun boltIntensity(): Float {
        if (!bolt.active || bolt.duration <= 0f) return 0f
        val u = (bolt.age / bolt.duration).coerceIn(0f, 1f)
        return when {
            u < 0.06f -> u / 0.06f
            u < 0.18f -> 1f - 0.62f * ((u - 0.06f) / 0.12f)
            u < 0.28f -> 0.38f + 0.56f * ((u - 0.18f) / 0.10f)
            else -> 0.94f * (1f - ((u - 0.28f) / 0.72f)).let { it * it }
        }.coerceIn(0f, 1f)
    }

    private fun seedRaindrops(width: Float, height: Float) {
        for (i in raindrops.indices) {
            resetDrop(raindrops[i], width, height, randomY = true)
        }
    }

    private fun resetDrop(drop: RainDrop, width: Float, height: Float, randomY: Boolean) {
        val depth = 0.20f + random.nextFloat() * 0.80f
        drop.depth = depth
        drop.x = random.nextFloat() * (width + 220f) - 60f
        drop.y = if (randomY) random.nextFloat() * height else -20f - random.nextFloat() * 110f
        drop.vy = 660f + depth * 920f
        drop.vx = -65f - depth * 75f
        drop.length = 12f + depth * 32f
        drop.alpha = 0.10f + depth * 0.34f
    }

    private fun updateRain(
        dt: Float,
        width: Float,
        height: Float,
        windX: Float,
        intensity: Float,
        targets: SceneTargets,
    ) {
        for (drop in raindrops) {
            val prevY = drop.y
            drop.x += (drop.vx + windX * drop.depth) * dt * intensity
            drop.y += drop.vy * dt * intensity

            var hitY: Float? = null
            var hitCover = false
            if (drop.depth >= RAIN_FOREGROUND_DEPTH) {
                val coverHit = checkTopCollision(drop.x, prevY, drop.y, targets.cover)
                if (coverHit != null) {
                    hitY = coverHit
                    hitCover = true
                } else {
                    hitY =
                        checkTopCollision(drop.x, prevY, drop.y, targets.seekBar)
                            ?: checkTopCollision(drop.x, prevY, drop.y, targets.playButton)
                }
            }

            if (hitY != null) {
                emitSplashes(drop.x, hitY, count = 2 + random.nextInt(2))
                emitRipple(drop.x, hitY, maxWidth = 10f + drop.depth * 10f)
                if (hitCover && !targets.cover.isEmpty) {
                    maybeSpawnCoverEdgeBead(drop.x, targets.cover)
                }
                resetDrop(drop, width, height, randomY = false)
            } else if (drop.y - drop.length > height || drop.x < -220f || drop.x > width + 220f) {
                resetDrop(drop, width, height, randomY = false)
            }
        }
    }

    private fun checkTopCollision(
        x: Float,
        prevY: Float,
        nextY: Float,
        rect: ColliderRect,
    ): Float? {
        if (rect.isEmpty) return null
        if (x < rect.left || x > rect.right) return null
        return if (prevY <= rect.top + 6f && nextY >= rect.top) rect.top else null
    }

    private fun emitSplashes(x: Float, y: Float, count: Int) {
        for (i in 0 until count) {
            val p = splashes[splashCursor]
            splashCursor = (splashCursor + 1) % splashes.size
            p.x = x + (random.nextFloat() - 0.5f) * 6f
            p.y = y
            p.vx = (random.nextFloat() - 0.5f) * 190f
            p.vy = -85f - random.nextFloat() * 155f
            p.age = 0f
            p.maxAge = 0.22f + random.nextFloat() * 0.18f
            p.radius = 1.4f + random.nextFloat() * 1.4f
            p.active = true
        }
    }

    private fun emitRipple(x: Float, y: Float, maxWidth: Float) {
        val r = ripples[rippleCursor]
        rippleCursor = (rippleCursor + 1) % ripples.size
        r.x = x
        r.y = y
        r.age = 0f
        r.maxAge = 0.18f
        r.maxWidth = maxWidth
        r.active = true
    }

    private fun maybeSpawnCoverEdgeBead(x: Float, cover: ColliderRect) {
        val edgeZone = cover.width * 0.14f
        val leftRim = x <= cover.left + edgeZone
        val rightRim = x >= cover.right - edgeZone
        if (!leftRim && !rightRim) return
        if (random.nextFloat() > 0.38f) return

        val b = edgeBeads[beadCursor]
        beadCursor = (beadCursor + 1) % edgeBeads.size
        b.x = if (leftRim) cover.left + 1.5f else cover.right - 1.5f
        b.y = cover.top + 2f
        b.vy = 24f + random.nextFloat() * 24f
        b.stopY = cover.bottom
        b.radius = 1.8f + random.nextFloat() * 0.9f
        b.age = 0f
        b.maxAge = 0.90f + random.nextFloat() * 0.45f
        b.active = true
    }

    private fun updateSplashes(dt: Float, windDrift: Float) {
        for (p in splashes) {
            if (!p.active) continue
            p.age += dt
            if (p.age >= p.maxAge) {
                p.active = false
                continue
            }
            p.vx += windDrift * dt * 0.35f
            p.vy += RAIN_GRAVITY_PX * dt
            p.x += p.vx * dt
            p.y += p.vy * dt
        }
    }

    private fun updateRipples(dt: Float) {
        for (r in ripples) {
            if (!r.active) continue
            r.age += dt
            if (r.age >= r.maxAge) r.active = false
        }
    }

    private fun updateEdgeBeads(dt: Float) {
        for (b in edgeBeads) {
            if (!b.active) continue
            b.age += dt
            b.vy = (b.vy + BEAD_ACCEL_PX * dt).coerceAtMost(260f)
            b.y += b.vy * dt
            if (b.age >= b.maxAge || b.y > b.stopY + 18f) {
                b.active = false
            }
        }
    }

    private fun emitSparks(x: Float, y: Float, count: Int) {
        for (i in 0 until count) {
            val s = sparks[sparkCursor]
            sparkCursor = (sparkCursor + 1) % sparks.size
            val angle = -PI.toFloat() * (0.08f + random.nextFloat() * 0.84f)
            val speed = 155f + random.nextFloat() * 440f
            s.x = x
            s.y = y
            s.prevX = x
            s.prevY = y
            s.vx = cos(angle) * speed
            s.vy = sin(angle) * speed
            s.age = 0f
            s.maxAge = 0.45f + random.nextFloat() * 0.58f
            s.heat = 0.72f + random.nextFloat() * 0.28f
            s.active = true
        }
    }

    private fun updateSparks(dt: Float, windX: Float, targets: SceneTargets) {
        for (s in sparks) {
            if (!s.active) continue
            s.age += dt
            if (s.age >= s.maxAge) {
                s.active = false
                continue
            }
            s.prevX = s.x
            s.prevY = s.y
            s.vx = s.vx * (1f - 1.2f * dt).coerceAtLeast(0f) + windX * 0.45f * dt
            s.vy += SPARK_GRAVITY_PX * dt
            s.x += s.vx * dt
            s.y += s.vy * dt

            if (s.vy > 0f) {
                val bounceY =
                    checkTopCollision(s.x, s.prevY, s.y, targets.seekBar)
                        ?: checkTopCollision(s.x, s.prevY, s.y, targets.playButton)
                if (bounceY != null) {
                    s.y = bounceY - 1f
                    s.vy = -s.vy * 0.42f
                    s.vx *= 0.78f
                }
            }
        }
    }

    private fun pickStrikeTarget(
        width: Float,
        height: Float,
        targets: SceneTargets,
    ): Pair<Float, Float> {
        val roll = random.nextFloat()
        if (!targets.cover.isEmpty && (roll < 0.65f || (targets.playButton.isEmpty && targets.seekBar.isEmpty))) {
            val insetX = targets.cover.left + targets.cover.width * (0.12f + random.nextFloat() * 0.76f)
            return insetX to targets.cover.top
        }
        if (!targets.playButton.isEmpty && (roll < 0.90f || targets.seekBar.isEmpty)) {
            val bx = targets.playButton.left + targets.playButton.width * (0.2f + random.nextFloat() * 0.6f)
            return bx to targets.playButton.top
        }
        if (!targets.seekBar.isEmpty) {
            val sx = targets.seekBar.left + targets.seekBar.width * (0.15f + random.nextFloat() * 0.70f)
            return sx to targets.seekBar.top
        }
        return (width * (0.25f + random.nextFloat() * 0.5f)) to (height * 0.24f)
    }

    private fun buildJaggedPath(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        jitterSpan: Float,
        steps: Int,
        startThickness: Float,
        endThickness: Float,
        branch: Boolean,
        revealStart: Float,
        revealEnd: Float,
        dest: MutableList<BoltSegment>,
    ) {
        var px = x1
        var py = y1
        val totalDist = hypot(x2 - x1, y2 - y1).coerceAtLeast(1f)
        val perpX = -(y2 - y1) / totalDist
        val perpY = (x2 - x1) / totalDist

        for (i in 1..steps) {
            val t = i.toFloat() / steps
            val baseX = x1 + (x2 - x1) * t
            val baseY = y1 + (y2 - y1) * t
            val envelope = if (i == steps) 0f else sin(t * PI.toFloat())
            val jitter = (random.nextFloat() - 0.5f) * 2f * jitterSpan * envelope
            val nx = baseX + perpX * jitter
            val ny = baseY + perpY * jitter
            dest.add(
                BoltSegment(
                    x1 = px,
                    y1 = py,
                    x2 = nx,
                    y2 = ny,
                    thickness = startThickness + (endThickness - startThickness) * t,
                    branch = branch,
                    revealAt = revealStart + (revealEnd - revealStart) * ((i - 1).toFloat() / steps),
                ),
            )
            px = nx
            py = ny
        }
    }
}
