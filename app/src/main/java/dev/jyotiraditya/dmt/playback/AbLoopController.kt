package dev.jyotiraditya.dmt.playback

import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import dev.jyotiraditya.dmt.domain.model.AbLoopState
import dev.jyotiraditya.dmt.domain.model.normalizeAbLoop
import dev.jyotiraditya.dmt.domain.model.shouldWrapAbLoop
import dev.jyotiraditya.dmt.library.takeIfSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Watches [player] playback inside an exact A -> B segment and wraps seamlessly back to A when B
 * is reached or playback hits track end.
 */
@OptIn(UnstableApi::class)
internal class AbLoopController(
    private val scope: CoroutineScope,
    private var player: ExoPlayer,
    private val onChange: () -> Unit,
) {
    private var job: Job? = null
    private var listening = false

    var state: AbLoopState = AbLoopState()
        private set

    private val listener =
        object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying && state.isActive) startMonitor() else job?.cancel()
            }

            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                if (state.isActive && player.isPlaying) startMonitor()
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                if (state.isActive && player.isPlaying) startMonitor()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (state.hasStart && mediaItem?.mediaId != state.mediaId) {
                    clear()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (
                    playbackState == Player.STATE_ENDED &&
                        state.isActive &&
                        player.currentMediaItem?.mediaId == state.mediaId
                ) {
                    player.seekTo(checkNotNull(state.startMs))
                    player.play()
                }
            }
        }

    fun set(loop: AbLoopState) {
        val durationMs = player.duration.takeIfSet() ?: Long.MAX_VALUE
        val normalized = normalizeAbLoop(loop.mediaId, loop.startMs, loop.endMs, durationMs)
        if (normalized == state) return

        job?.cancel()
        state = normalized
        if (normalized.hasStart || normalized.isActive) {
            attachListener()
        } else {
            detachListener()
        }
        if (normalized.isActive) {
            val activeId = player.currentMediaItem?.mediaId
            if (shouldWrapAbLoop(normalized, activeId, player.currentPosition)) {
                player.seekTo(checkNotNull(normalized.startMs))
            }
            if (player.isPlaying) startMonitor()
        }
        onChange()
    }

    fun clear() {
        val hadState = state.hasStart || state.isActive
        job?.cancel()
        detachListener()
        state = AbLoopState()
        if (hadState) onChange()
    }

    /** Rebinds A-B monitoring to a newly swapped [newPlayer] without dropping the active loop. */
    fun attachPlayer(newPlayer: ExoPlayer) {
        if (player === newPlayer) return
        job?.cancel()
        detachListener()
        player = newPlayer
        if (state.hasStart || state.isActive) {
            attachListener()
        }
        if (state.isActive && newPlayer.isPlaying) {
            startMonitor()
        }
    }

    fun extras(): Bundle = Bundle().apply {
        putString(PlaybackCommands.KEY_AB_MEDIA_ID, state.mediaId)
        putLong(PlaybackCommands.KEY_AB_START_MS, state.startMs ?: -1L)
        putLong(PlaybackCommands.KEY_AB_END_MS, state.endMs ?: -1L)
    }

    private fun startMonitor() {
        job?.cancel()
        if (!state.isActive || !player.isPlaying) return
        job = scope.launch {
            while (state.isActive && player.isPlaying) {
                val activeId = player.currentMediaItem?.mediaId
                val start = state.startMs ?: break
                val end = state.endMs ?: break
                if (activeId != state.mediaId) {
                    clear()
                    break
                }
                val pos = player.currentPosition
                if (shouldWrapAbLoop(state, activeId, pos)) {
                    player.seekTo(start)
                    delay(40L)
                    continue
                }
                val speed = player.playbackParameters.speed.coerceAtLeast(0.25f)
                val remainingMs = ((end - pos).coerceAtLeast(0L) / speed).toLong()
                val sleepMs =
                    if (remainingMs > 200L) (remainingMs - 100L).coerceAtMost(400L) else 25L
                delay(sleepMs)
            }
        }
    }

    private fun attachListener() {
        if (!listening) {
            player.addListener(listener)
            listening = true
        }
    }

    private fun detachListener() {
        if (listening) {
            player.removeListener(listener)
            listening = false
        }
    }
}
