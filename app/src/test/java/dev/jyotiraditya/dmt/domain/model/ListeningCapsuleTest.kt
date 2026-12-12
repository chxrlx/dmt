package dev.jyotiraditya.dmt.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningCapsuleTest {

    @Test
    fun `classifyQualityTier identifies Atmos Dolby HiRes Lossless and Lossy`() {
        assertEquals(
            QualityTier.ATMOS,
            classifyQualityTier(
                mime = "audio/eac3",
                codecs = "ec+3",
                decoderName = "c2.dolby.eac3.decoder.eac3-joc",
                sampleRateHz = 48_000,
            ),
        )
        assertEquals(
            QualityTier.DOLBY,
            classifyQualityTier(
                mime = "audio/ac4",
                codecs = "ac-4",
                decoderName = "c2.dolby.ac4.decoder",
                sampleRateHz = 48_000,
            ),
        )
        assertEquals(
            QualityTier.HI_RES,
            classifyQualityTier(
                mime = "audio/flac",
                codecs = "",
                decoderName = "OMX.google.flac.decoder",
                sampleRateHz = 96_000,
            ),
        )
        assertEquals(
            QualityTier.LOSSLESS,
            classifyQualityTier(
                mime = "audio/flac",
                codecs = "",
                decoderName = null,
                sampleRateHz = 44_100,
            ),
        )
        assertEquals(
            QualityTier.LOSSY,
            classifyQualityTier(
                mime = "audio/mpeg",
                codecs = "mp3",
                decoderName = null,
                sampleRateHz = 44_100,
            ),
        )
    }

    @Test
    fun `dayPhaseForHour covers all four phases including midnight wrap`() {
        assertEquals(DayPhase.MORNING, dayPhaseForHour(6))
        assertEquals(DayPhase.MORNING, dayPhaseForHour(11))
        assertEquals(DayPhase.AFTERNOON, dayPhaseForHour(12))
        assertEquals(DayPhase.AFTERNOON, dayPhaseForHour(17))
        assertEquals(DayPhase.EVENING, dayPhaseForHour(18))
        assertEquals(DayPhase.EVENING, dayPhaseForHour(22))
        assertEquals(DayPhase.LATE_NIGHT, dayPhaseForHour(23))
        assertEquals(DayPhase.LATE_NIGHT, dayPhaseForHour(0))
        assertEquals(DayPhase.LATE_NIGHT, dayPhaseForHour(5))
    }

    @Test
    fun `isPlayCompleted checks 78 percent threshold and 5s end grace window`() {
        assertFalse(isPlayCompleted(0L, 200_000L))
        assertFalse(isPlayCompleted(100_000L, 200_000L))
        assertTrue(isPlayCompleted(160_000L, 200_000L))
        assertTrue(isPlayCompleted(7_000L, 10_000L)) // within 5s of end
        assertFalse(isPlayCompleted(10_000L, 0L))
        assertTrue(isPlayCompleted(35_000L, 0L))
    }

    @Test
    fun `buildListeningCapsule filters periods computes clock obsessions forgotten gems quality and devices`() {
        val now = 1_000_000_000_000L
        fun entry(
            daysAgo: Long,
            hour: Int,
            trackKey: String,
            title: String,
            artist: String,
            genre: String,
            ms: Long,
            completed: Boolean,
            tier: QualityTier,
            deviceId: String,
            deviceName: String,
            kind: OutputDeviceKind,
        ) = PlayHistoryEntry(
            playedAtMs = now - daysAgo * DAY_MS,
            hourOfDay = hour,
            trackKey = trackKey,
            trackTitle = title,
            artistName = artist,
            albumName = "Album",
            genre = genre,
            listenedMs = ms,
            trackDurationMs = ms,
            completed = completed,
            qualityTier = tier,
            outputDeviceId = deviceId,
            outputDeviceName = deviceName,
            outputDeviceKind = kind,
        )

        val history =
            listOf(
                // Recent month plays (evening dominance, Atmos on XM5)
                entry(1, 20, "t1", "Midnight City", "M83", "Synthwave", 240_000L, true, QualityTier.ATMOS, "bt:xm5", "XM5", OutputDeviceKind.BLUETOOTH),
                entry(2, 21, "t1", "Midnight City", "M83", "Synthwave", 240_000L, true, QualityTier.ATMOS, "bt:xm5", "XM5", OutputDeviceKind.BLUETOOTH),
                entry(5, 9, "t2", "So What", "Miles Davis", "Jazz", 120_000L, false, QualityTier.HI_RES, "usb:ka13", "FiiO KA13", OutputDeviceKind.USB),
                // Old forgotten gem (20 days ago, played 2x; outside 30-day? No, 20 is in MONTH, let's put it 45 days ago -> in YEAR & ALL_TIME!)
                entry(45, 23, "t3", "Old Gem", "Burial", "Electronic", 180_000L, true, QualityTier.LOSSLESS, "speaker", "", OutputDeviceKind.SPEAKER),
                entry(46, 0, "t3", "Old Gem", "Burial", "Electronic", 180_000L, true, QualityTier.LOSSLESS, "speaker", "", OutputDeviceKind.SPEAKER),
                // Very old play (400 days ago -> ALL_TIME only)
                entry(400, 14, "t4", "Ancient Song", "Artist Old", "Rock", 100_000L, true, QualityTier.LOSSY, "speaker", "", OutputDeviceKind.SPEAKER),
            )

        val month = buildListeningCapsule(history, CapsulePeriod.MONTH, now)
        assertEquals(600_000L, month.totalMs)
        assertEquals(3, month.totalSessions)
        assertEquals(2, month.completedSessions)
        assertEquals(2f / 3f, month.completionRate, 0.001f)
        assertEquals(DayPhase.EVENING, month.dominantPhase)
        assertEquals("M83", month.topArtists.first().title)
        assertEquals("Midnight City", month.topTracks.first().title)
        assertEquals(1, month.forgottenGems.size)
        assertEquals("t3", month.forgottenGems.single().trackKey)
        assertEquals(45, month.forgottenGems.single().daysSinceLastPlay)

        val qualityShareSum = month.qualityDna.sumOf { it.share.toDouble() }.toFloat()
        assertEquals(1f, qualityShareSum, 0.001f)
        val deviceShareSum = month.deviceDna.sumOf { it.share.toDouble() }.toFloat()
        assertEquals(1f, deviceShareSum, 0.001f)

        val year = buildListeningCapsule(history, CapsulePeriod.YEAR, now)
        assertEquals(5, year.totalSessions)

        val allTime = buildListeningCapsule(history, CapsulePeriod.ALL_TIME, now)
        assertEquals(6, allTime.totalSessions)
    }
}
