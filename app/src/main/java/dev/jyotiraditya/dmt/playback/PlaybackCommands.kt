package dev.jyotiraditya.dmt.playback

import android.os.Bundle
import androidx.media3.session.SessionCommand

/**
 * The custom commands [PlaybackService] accepts, and the keys of the sleep timer it shares in its
 * session extras.
 */
object PlaybackCommands {
    /** When the sleep timer ends, in epoch milliseconds; 0 when it is off. */
    const val KEY_END_AT = "end_at"

    /** Whether the sleep timer lets the playing song finish first. */
    const val KEY_FINISH_SONG = "finish_song"

    /** Starts the sleep timer from [KEY_END_AT] and [KEY_FINISH_SONG], or stops it. */
    val SLEEP_SET = command("SLEEP_SET")

    /** Whether Album Mode (shuffle lock, side dividers, completion tracking) is active. */
    const val KEY_ALBUM_MODE = "album_mode"

    /** Applies [KEY_ALBUM_MODE] immediately inside [PlaybackService]. */
    val ALBUM_MODE_SET = command("ALBUM_MODE_SET")

    const val KEY_AB_MEDIA_ID = "ab_media_id"
    const val KEY_AB_START_MS = "ab_start_ms"
    const val KEY_AB_END_MS = "ab_end_ms"

    /** Sets or clears the active A -> B loop inside [PlaybackService]. */
    val AB_LOOP_SET = command("AB_LOOP_SET")

    private fun command(name: String) =
        SessionCommand("dev.jyotiraditya.dmt.command.$name", Bundle.EMPTY)
}
