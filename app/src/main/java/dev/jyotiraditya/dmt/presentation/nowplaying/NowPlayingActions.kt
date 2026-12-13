package dev.jyotiraditya.dmt.presentation.nowplaying

import dev.jyotiraditya.dmt.core.common.UiText
import dev.jyotiraditya.dmt.core.model.Track
import dev.jyotiraditya.dmt.domain.model.AbLoopState
import dev.jyotiraditya.dmt.domain.model.DmtSettings
import dev.jyotiraditya.dmt.domain.model.LyricsSource

/** What the player sheet can do with what plays. */
interface NowPlayingActions {
    /** Seeks to [fraction] of the item playing. */
    fun seek(fraction: Float)

    fun jumpTo(index: Int)

    /** Moves the item at player index [from] to index [to]. */
    fun move(from: Int, to: Int)

    fun remove(index: Int)

    /** Removes everything queued after the item playing. */
    fun clearUpcoming()

    /** Starts the sleep timer for [minutes], or stops it at 0. */
    fun setSleep(minutes: Int)

    /** Stops playback when the song playing ends. */
    fun sleepAtSongEnd()

    fun setSpeed(speed: Float)

    /** Shows lyrics from [source]: an online one for this track only, others from now on. */
    fun pickLyricsSource(source: LyricsSource)

    /** Reads again which sources have lyrics, as files may have been added while it played. */
    fun refreshLyricsSources()

    fun updateSettings(transform: (DmtSettings) -> DmtSettings)

    fun setAlbumMode(enabled: Boolean)

    fun playAlbumInAlbumMode(tracks: List<Track>)

    fun notifyShuffleLocked()

    fun seekToMs(positionMs: Long)

    fun setAbLoop(loop: AbLoopState)

    fun clearAbLoop()

    fun setPracticeSpeed(speed: Float)

    fun saveMoment(
        positionMs: Long,
        endMs: Long? = null,
        label: String,
        quote: String = "",
        isVerse: Boolean = false,
    )

    fun deleteMoment(id: Long)

    fun saveTrackNote(body: String)

    fun saveAlbumNote(body: String)

    fun nudgeLyricsOffset(deltaMs: Long)

    fun resetLyricsOffset()

    fun linkLyricsTranslation(fileName: String, rawContent: String)

    fun unlinkLyricsTranslation()

    fun notifyMessage(message: UiText)
}
