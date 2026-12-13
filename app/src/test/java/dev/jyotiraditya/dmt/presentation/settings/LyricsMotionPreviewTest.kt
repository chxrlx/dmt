package dev.jyotiraditya.dmt.presentation.settings

import dev.jyotiraditya.dmt.domain.model.AmbientScene
import dev.jyotiraditya.dmt.domain.model.LyricsMotionStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsMotionPreviewTest {
    @Test
    fun `buildMotionPreviewWords splits Spanish and English sample phrases with valid non-overlapping timings`() {
        for (sample in listOf("La luz", "Feel it")) {
            val words = buildMotionPreviewWords(sample)
            assertEquals(2, words.size)
            assertEquals(0, words[0].start)
            assertEquals(sample.substringBefore(' ').length, words[0].end)
            assertTrue(words[0].startMs >= 240L)
            assertTrue(words[0].endMs <= words[1].startMs)
            assertTrue(words[1].endMs <= 1860L)
            assertEquals(sample.length, words[1].end)
        }
        assertTrue(buildMotionPreviewWords("   ").isEmpty())
    }

    @Test
    fun `previewMotionForLoop resolves active scenes directly and cycles neutral SCENE_SYNC cleanly`() {
        assertEquals(
            LyricsMotionStyle.NEON_SURGE,
            previewMotionForLoop(LyricsMotionStyle.NEON_SURGE, AmbientScene.STORM, loopIndex = 3),
        )
        assertEquals(
            LyricsMotionStyle.PRISM_GLITCH,
            previewMotionForLoop(LyricsMotionStyle.SCENE_SYNC, AmbientScene.STORM, loopIndex = 0),
        )
        val cycled = (0 until 4).map { previewMotionForLoop(LyricsMotionStyle.SCENE_SYNC, null, it) }
        assertEquals(4, cycled.distinct().size)
    }

    @Test
    fun `stageFlipPreviewRotationX tilts positive before singing flat during focus and negative in tail`() {
        assertEquals(22f, stageFlipPreviewRotationX(100L), 0.001f)
        assertEquals(0f, stageFlipPreviewRotationX(1000L), 0.001f)
        assertEquals(-14f, stageFlipPreviewRotationX(2180L), 0.001f)
    }
}
