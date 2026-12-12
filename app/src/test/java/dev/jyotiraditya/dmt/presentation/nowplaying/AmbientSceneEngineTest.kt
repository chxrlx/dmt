package dev.jyotiraditya.dmt.presentation.nowplaying

import androidx.compose.ui.graphics.Color
import dev.jyotiraditya.dmt.domain.model.AmbientScene
import dev.jyotiraditya.dmt.domain.model.PlayerStyle
import dev.jyotiraditya.dmt.ui.theme.Night
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class AmbientSceneEngineTest {
    @Test
    fun `effectivePlayerField applies dark scene grounds regardless of cover style`() {
        val cover = Color(0xFF4F7A65)
        assertEquals(cover, effectivePlayerField(cover, PlayerStyle.CLASSIC, AmbientScene.NONE))
        assertEquals(Night, effectivePlayerField(cover, PlayerStyle.ATMOSPHERE, AmbientScene.NONE))
        assertEquals(StormNight, effectivePlayerField(cover, PlayerStyle.CLASSIC, AmbientScene.STORM))
        assertEquals(StormNight, effectivePlayerField(cover, PlayerStyle.VINYL, AmbientScene.STORM))
        assertEquals(NebulaVoid, effectivePlayerField(cover, PlayerStyle.EDITORIAL, AmbientScene.NEBULA))
        assertEquals(RainyNight, effectivePlayerField(cover, PlayerStyle.CLASSIC, AmbientScene.RAINY_CHILL))
        assertEquals(SunlitDusk, effectivePlayerField(cover, PlayerStyle.VINYL, AmbientScene.SUNLIT))
        assertEquals(EmberCharcoal, effectivePlayerField(cover, PlayerStyle.EDITORIAL, AmbientScene.EMBERS))
        assertEquals(WinterNight, effectivePlayerField(cover, PlayerStyle.ATMOSPHERE, AmbientScene.SNOWFALL))
    }

    @Test
    fun `foreground raindrops colliding with cover top edge spawn temporary splashes`() {
        val sim = StormSimulation(Random(42))
        val cover = ColliderRect(left = 100f, top = 300f, right = 400f, bottom = 600f)
        val targets = SceneTargets(cover = cover)

        // Seed raindrops, then force one foreground drop right above the cover's top edge.
        sim.step(0.016f, width = 500f, height = 900f, playing = true, targets = targets)
        val drop = sim.raindrops.first()
        drop.depth = 0.9f
        drop.x = 250f
        drop.y = 299f
        drop.vx = 0f
        drop.vy = 1200f

        sim.step(0.016f, width = 500f, height = 900f, playing = true, targets = targets)

        val spawned = sim.splashes.count { it.active }
        assertTrue("Expected splash particles after cover collision", spawned >= 2)
        assertEquals(MAX_SPLASHES, sim.splashes.size)

        // Splashes and ripples must expire cleanly rather than accumulating indefinitely.
        assertTrue(sim.ripples.any { it.active })
        repeat(24) {
            sim.step(0.025f, width = 500f, height = 900f, playing = false, targets = SceneTargets())
        }
        assertTrue(sim.splashes.none { it.active })
        assertTrue(sim.ripples.none { it.active })
    }

    @Test
    fun `edge drops near cover rim spawn sliding beads that stay bounded and expire`() {
        val sim = StormSimulation(Random(11))
        val cover = ColliderRect(left = 100f, top = 300f, right = 400f, bottom = 520f)
        val targets = SceneTargets(cover = cover)

        sim.step(0.016f, width = 500f, height = 900f, playing = true, targets = targets)
        // Saturate edge hits on the left rim to ensure at least one EdgeBead forms deterministically.
        repeat(16) {
            val drop = sim.raindrops[it]
            drop.depth = 0.92f
            drop.x = 106f
            drop.y = 299f
            drop.vx = 0f
            drop.vy = 1300f
        }
        sim.step(0.016f, width = 500f, height = 900f, playing = true, targets = targets)

        assertEquals(MAX_EDGE_BEADS, sim.edgeBeads.size)
        val activeBead = sim.edgeBeads.firstOrNull { it.active }
        assertTrue("Expected at least one edge bead after rim hits", activeBead != null)
        val startY = activeBead!!.y

        sim.step(0.03f, width = 500f, height = 900f, playing = false, targets = SceneTargets())
        assertTrue("Edge bead should slide downward along the cover rim", activeBead.y > startY)

        repeat(60) {
            sim.step(0.03f, width = 500f, height = 900f, playing = false, targets = SceneTargets())
        }
        assertTrue(sim.edgeBeads.none { it.active })
    }

    @Test
    fun `triggerBolt builds jagged bolt and sparks that bounce and expire cleanly`() {
        val sim = StormSimulation(Random(7))
        val targets =
            SceneTargets(
                cover = ColliderRect(100f, 160f, 400f, 460f),
                seekBar = ColliderRect(60f, 540f, 440f, 560f),
            )

        sim.triggerBolt(width = 500f, height = 900f, impactX = 250f, impactY = 160f)

        assertTrue(sim.bolt.active)
        assertTrue(sim.bolt.segments.size >= 18)
        assertTrue(sim.bolt.crackles.isNotEmpty())
        assertEquals(0f, sim.boltRevealFraction(), 0.0001f)
        assertTrue(sim.boltIntensity() >= 0f)
        assertEquals(MAX_SPARKS, sim.sparks.size)
        assertTrue(sim.sparks.count { it.active } in 24..30)

        sim.step(0.024f, width = 500f, height = 900f, playing = false, targets = SceneTargets())
        assertEquals(0.5f, sim.boltRevealFraction(), 0.05f)
        sim.step(0.030f, width = 500f, height = 900f, playing = false, targets = SceneTargets())
        assertEquals(1f, sim.boltRevealFraction(), 0.0001f)

        // Advance past bolt duration while sparks fall and cool down.
        repeat(80) {
            sim.step(0.02f, width = 500f, height = 900f, playing = false, targets = targets)
        }
        assertFalse(sim.bolt.active)
        assertEquals(0f, sim.boltIntensity(), 0.0001f)
        assertTrue(sim.sparks.none { it.active })
    }

    @Test
    fun `step returns true when bolt cooldown triggers while playing and never triggers when paused`() {
        val sim = StormSimulation(Random(99))
        val targets = SceneTargets(cover = ColliderRect(80f, 180f, 380f, 480f))

        // While paused, no bolts should ever strike even over long durations.
        var pausedStrikes = 0
        repeat(400) {
            if (sim.step(0.03f, width = 500f, height = 900f, playing = false, targets = targets)) {
                pausedStrikes++
            }
        }
        assertEquals(0, pausedStrikes)

        // While playing over ~12 seconds, at least one lightning strike must fire.
        var playingStrikes = 0
        repeat(400) {
            if (sim.step(0.03f, width = 500f, height = 900f, playing = true, targets = targets)) {
                playingStrikes++
            }
        }
        assertTrue("Expected at least one strike while playing", playingStrikes >= 1)
    }

    @Test
    fun `buildNebulaStars is deterministic with power-law magnitudes and 5 flare hero stars`() {
        val first = buildNebulaStars()
        val second = buildNebulaStars()
        assertEquals(first, second)
        assertEquals(96, first.size)
        assertEquals(5, first.count { it.flare })
        assertTrue(first.all { it.xFrac in 0f..1f && it.yFrac in 0f..1f && it.radiusScale > 0f && it.magnitude in 0.15f..1f })
    }

    @Test
    fun `rainy chill spawns expiring ripples and keeps window drops inside viewport`() {
        val sim = RainyChillSimulation(Random(21))
        val cover = ColliderRect(100f, 300f, 400f, 600f)
        sim.step(0.016f, width = 500f, height = 900f, playing = true, targets = SceneTargets(cover = cover))

        val drop = sim.drops.first()
        drop.depth = 0.9f
        drop.x = 240f
        drop.y = 299f
        drop.vx = 0f
        drop.vy = 600f
        sim.step(0.016f, width = 500f, height = 900f, playing = true, targets = SceneTargets(cover = cover))

        assertTrue(sim.ripples.any { it.active })
        assertTrue(sim.splashes.any { it.active })
        repeat(20) {
            sim.step(0.025f, width = 500f, height = 900f, playing = false, targets = SceneTargets())
        }
        assertTrue(sim.ripples.none { it.active })
        assertTrue(sim.splashes.none { it.active })
        assertEquals(MAX_WINDOW_DROPS, sim.windowDrops.size)
        assertTrue(sim.windowDrops.all { it.x in 0f..500f && it.radius > 0f })
    }

    @Test
    fun `sunlit simulation sunbeamIntensityAt peaks along diagonal shaft and bounds motes`() {
        val inBeam = sunbeamIntensityAt(xFrac = 0.65f, yFrac = 0.35f, timeSec = 1f)
        val outBeam = sunbeamIntensityAt(xFrac = 0.10f, yFrac = 0.10f, timeSec = 1f)
        assertTrue("Expected upper-right diagonal beam ($inBeam) > dark corner ($outBeam)", inBeam > outBeam)

        val sim = SunlitSimulation(Random(5))
        repeat(20) {
            sim.step(0.02f, width = 500f, height = 900f, playing = true, targets = SceneTargets(cover = ColliderRect(100f, 200f, 400f, 500f)))
        }
        assertEquals(MAX_SUN_MOTES, sim.motes.size)
        assertTrue(sim.motes.all { it.brightness in 0f..1f })
    }

    @Test
    fun `embers rise upward and deflect around cover collider within pool cap`() {
        val sim = EmbersSimulation(Random(33))
        val cover = ColliderRect(120f, 220f, 380f, 480f)
        sim.step(0.016f, width = 500f, height = 900f, playing = true, targets = SceneTargets(cover = cover))

        val e = sim.embers.first()
        e.x = 240f
        e.y = 400f
        e.age = 0.2f
        e.maxAge = 3.0f
        val startY = e.y
        sim.step(0.03f, width = 500f, height = 900f, playing = true, targets = SceneTargets(cover = cover))
        assertTrue("Ember should rise upward", e.y < startY)
        assertEquals(MAX_EMBERS, sim.embers.size)
    }

    @Test
    fun `snowfall settles onto cover top and melts cleanly without overflow`() {
        val sim = SnowfallSimulation(Random(17))
        val cover = ColliderRect(100f, 300f, 400f, 600f)
        sim.step(0.016f, width = 500f, height = 900f, playing = true, targets = SceneTargets(cover = cover))

        val f = sim.flakes.first()
        f.depth = 0.88f
        f.x = 250f
        f.y = 299f
        f.vy = 180f
        sim.step(0.02f, width = 500f, height = 900f, playing = true, targets = SceneTargets(cover = cover))

        assertEquals(MAX_SETTLED_SNOW, sim.settled.size)
        assertTrue(sim.settled.any { it.active })

        // Melt all settled snow over ~5 seconds with no further collisions.
        repeat(180) {
            sim.step(0.03f, width = 500f, height = 900f, playing = false, targets = SceneTargets())
        }
        assertTrue(sim.settled.none { it.active })
    }
}
