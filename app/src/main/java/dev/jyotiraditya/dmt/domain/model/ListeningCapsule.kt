package dev.jyotiraditya.dmt.domain.model

import dev.jyotiraditya.dmt.core.model.UNKNOWN_GENRE
import java.util.Locale

const val DAY_MS = 86_400_000L
const val FORGOTTEN_GEM_DAYS = 14

enum class CapsulePeriod {
    MONTH,
    YEAR,
    ALL_TIME,
}

enum class QualityTier {
    ATMOS,
    DOLBY,
    HI_RES,
    LOSSLESS,
    LOSSY,
}

enum class DayPhase {
    MORNING,
    AFTERNOON,
    EVENING,
    LATE_NIGHT,
}

/** Maps a 0-23 local clock hour into its musical day phase. */
fun dayPhaseForHour(hourOfDay: Int): DayPhase = when (hourOfDay.coerceIn(0, 23)) {
    in 6..11 -> DayPhase.MORNING
    in 12..17 -> DayPhase.AFTERNOON
    in 18..22 -> DayPhase.EVENING
    else -> DayPhase.LATE_NIGHT
}

/** Classifies a played track into DMT's five audio DNA tiers. */
fun classifyQualityTier(
    mime: String,
    codecs: String,
    decoderName: String?,
    sampleRateHz: Int?,
): QualityTier = when (
    AudioQuality.of(
        codec = listOf(mime, codecs, decoderName.orEmpty()).joinToString(" "),
        sampleRateHz = sampleRateHz,
    )
) {
    AudioQuality.DOLBY_ATMOS -> QualityTier.ATMOS
    AudioQuality.DOLBY -> QualityTier.DOLBY
    AudioQuality.HI_RES_LOSSLESS -> QualityTier.HI_RES
    AudioQuality.LOSSLESS -> QualityTier.LOSSLESS
    null -> QualityTier.LOSSY
}

/** True when the user listened through at least ~78% of [trackDurationMs] or reached within 5s of end. */
fun isPlayCompleted(listenedMs: Long, trackDurationMs: Long): Boolean {
    if (listenedMs <= 0L) return false
    if (trackDurationMs <= 0L) return listenedMs >= 30_000L
    val threshold = (trackDurationMs * 0.78).toLong().coerceAtMost(trackDurationMs)
    return listenedMs >= threshold || (trackDurationMs - listenedMs) <= 5_000L
}

data class PlayHistoryEntry(
    val id: Long = 0L,
    val playedAtMs: Long,
    val hourOfDay: Int,
    val trackKey: String,
    val trackTitle: String,
    val artistName: String,
    val albumName: String,
    val genre: String,
    val listenedMs: Long,
    val trackDurationMs: Long,
    val completed: Boolean,
    val qualityTier: QualityTier,
    val outputDeviceId: String,
    val outputDeviceName: String,
    val outputDeviceKind: OutputDeviceKind,
)

data class ClockSlotSummary(
    val phase: DayPhase,
    val totalMs: Long,
    val share: Float,
    val topArtist: String?,
    val topGenre: String?,
)

data class RankedItem(
    val key: String,
    val title: String,
    val subtitle: String,
    val totalMs: Long,
    val plays: Int,
)

data class ForgottenGem(
    val trackKey: String,
    val title: String,
    val artist: String,
    val album: String,
    val historicalPlays: Int,
    val daysSinceLastPlay: Int,
)

data class QualityBreakdown(
    val tier: QualityTier,
    val totalMs: Long,
    val share: Float,
    val plays: Int,
)

data class DeviceBreakdown(
    val deviceId: String,
    val deviceName: String,
    val kind: OutputDeviceKind,
    val totalMs: Long,
    val share: Float,
    val plays: Int,
)

data class ListeningCapsule(
    val period: CapsulePeriod,
    val totalMs: Long,
    val totalSessions: Int,
    val completedSessions: Int,
    val completionRate: Float,
    val uniqueArtists: Int,
    val uniqueTracks: Int,
    val dominantPhase: DayPhase?,
    val clock: List<ClockSlotSummary>,
    val topArtists: List<RankedItem>,
    val topTracks: List<RankedItem>,
    val forgottenGems: List<ForgottenGem>,
    val qualityDna: List<QualityBreakdown>,
    val deviceDna: List<DeviceBreakdown>,
)

/** Computes the complete 100% local listening capsule for [period] anchored at [nowMs]. */
fun buildListeningCapsule(
    allHistory: List<PlayHistoryEntry>,
    period: CapsulePeriod,
    nowMs: Long,
): ListeningCapsule {
    val cutoffMs =
        when (period) {
            CapsulePeriod.MONTH -> nowMs - 30L * DAY_MS
            CapsulePeriod.YEAR -> nowMs - 365L * DAY_MS
            CapsulePeriod.ALL_TIME -> Long.MIN_VALUE
        }
    val periodHistory = allHistory.filter { it.playedAtMs >= cutoffMs }
    val totalMs = periodHistory.sumOf { it.listenedMs.coerceAtLeast(0L) }
    val totalSessions = periodHistory.size
    val completedSessions = periodHistory.count { it.completed }
    val completionRate =
        if (totalSessions > 0) completedSessions.toFloat() / totalSessions else 0f

    val uniqueArtists =
        periodHistory
            .mapNotNull { it.artistName.trim().takeIf(String::isNotEmpty)?.lowercase(Locale.ROOT) }
            .toSet()
            .size
    val uniqueTracks = periodHistory.map { it.trackKey }.toSet().size

    // Musical clock across the 4 day phases.
    val byPhase = periodHistory.groupBy { dayPhaseForHour(it.hourOfDay) }
    val clock =
        DayPhase.entries.map { phase ->
            val rows = byPhase[phase].orEmpty()
            val slotMs = rows.sumOf { it.listenedMs.coerceAtLeast(0L) }
            val topArtist =
                rows.filter { it.artistName.isNotBlank() }
                    .groupBy { it.artistName.trim().lowercase(Locale.ROOT) }
                    .values
                    .maxByOrNull { group -> group.sumOf { it.listenedMs } }
                    ?.firstOrNull()
                    ?.artistName
            val topGenre =
                rows.filter {
                    val clean = it.genre.trim()
                    clean.isNotEmpty() && !clean.equals(UNKNOWN_GENRE, ignoreCase = true)
                }
                    .groupBy { it.genre.trim().lowercase(Locale.ROOT) }
                    .values
                    .maxByOrNull { group -> group.sumOf { it.listenedMs } }
                    ?.firstOrNull()
                    ?.genre
            ClockSlotSummary(
                phase = phase,
                totalMs = slotMs,
                share = if (totalMs > 0L) slotMs.toFloat() / totalMs else 0f,
                topArtist = topArtist,
                topGenre = topGenre,
            )
        }
    val dominantPhase = clock.filter { it.totalMs > 0L }.maxByOrNull { it.totalMs }?.phase

    // Top artists & tracks ("obsessions").
    val topArtists =
        periodHistory
            .filter { it.artistName.isNotBlank() }
            .groupBy { it.artistName.trim().lowercase(Locale.ROOT) }
            .map { (key, rows) ->
                val display =
                    rows.groupingBy { it.artistName }.eachCount().maxByOrNull { it.value }?.key
                        ?: rows.first().artistName
                RankedItem(
                    key = key,
                    title = display,
                    subtitle = "",
                    totalMs = rows.sumOf { it.listenedMs.coerceAtLeast(0L) },
                    plays = rows.size,
                )
            }
            .sortedWith(compareByDescending<RankedItem> { it.totalMs }.thenByDescending { it.plays })
            .take(5)

    val topTracks =
        periodHistory
            .groupBy { it.trackKey }
            .map { (key, rows) ->
                val sample = rows.maxBy { it.playedAtMs }
                RankedItem(
                    key = key,
                    title = sample.trackTitle,
                    subtitle = sample.artistName,
                    totalMs = rows.sumOf { it.listenedMs.coerceAtLeast(0L) },
                    plays = rows.size,
                )
            }
            .sortedWith(compareByDescending<RankedItem> { it.totalMs }.thenByDescending { it.plays })
            .take(5)

    // Forgotten gems always look across all recorded local history.
    val gemCutoffMs = nowMs - FORGOTTEN_GEM_DAYS * DAY_MS
    val forgottenGems =
        allHistory
            .groupBy { it.trackKey }
            .mapNotNull { (key, rows) ->
                if (rows.size < 2) return@mapNotNull null
                val latest = rows.maxByOrNull { it.playedAtMs } ?: return@mapNotNull null
                if (latest.playedAtMs > gemCutoffMs) return@mapNotNull null
                val days = ((nowMs - latest.playedAtMs) / DAY_MS).toInt().coerceAtLeast(FORGOTTEN_GEM_DAYS)
                ForgottenGem(
                    trackKey = key,
                    title = latest.trackTitle,
                    artist = latest.artistName,
                    album = latest.albumName,
                    historicalPlays = rows.size,
                    daysSinceLastPlay = days,
                ) to latest.playedAtMs
            }
            .sortedWith(
                compareByDescending<Pair<ForgottenGem, Long>> { it.first.historicalPlays }
                    .thenBy { it.second },
            )
            .take(5)
            .map { it.first }

    // Quality DNA breakdown.
    val qualityDna =
        periodHistory
            .groupBy { it.qualityTier }
            .map { (tier, rows) ->
                val tierMs = rows.sumOf { it.listenedMs.coerceAtLeast(0L) }
                QualityBreakdown(
                    tier = tier,
                    totalMs = tierMs,
                    share = if (totalMs > 0L) tierMs.toFloat() / totalMs else 0f,
                    plays = rows.size,
                )
            }
            .sortedByDescending { it.totalMs }

    // Output device DNA breakdown.
    val deviceDna =
        periodHistory
            .groupBy { it.outputDeviceId }
            .map { (id, rows) ->
                val sample = rows.maxBy { it.playedAtMs }
                val devMs = rows.sumOf { it.listenedMs.coerceAtLeast(0L) }
                DeviceBreakdown(
                    deviceId = id,
                    deviceName = sample.outputDeviceName,
                    kind = sample.outputDeviceKind,
                    totalMs = devMs,
                    share = if (totalMs > 0L) devMs.toFloat() / totalMs else 0f,
                    plays = rows.size,
                )
            }
            .sortedByDescending { it.totalMs }

    return ListeningCapsule(
        period = period,
        totalMs = totalMs,
        totalSessions = totalSessions,
        completedSessions = completedSessions,
        completionRate = completionRate,
        uniqueArtists = uniqueArtists,
        uniqueTracks = uniqueTracks,
        dominantPhase = dominantPhase,
        clock = clock,
        topArtists = topArtists,
        topTracks = topTracks,
        forgottenGems = forgottenGems,
        qualityDna = qualityDna,
        deviceDna = deviceDna,
    )
}
