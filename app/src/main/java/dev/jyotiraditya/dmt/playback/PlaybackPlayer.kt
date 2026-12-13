package dev.jyotiraditya.dmt.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import dev.jyotiraditya.dmt.domain.model.AudioDecoderPreference

private const val SEEK_HOLD_STEP_MS = 5_000L

@OptIn(UnstableApi::class)
internal fun AudioDecoderPreference.extensionRendererMode(): Int =
    when (this) {
        AudioDecoderPreference.SYSTEM_FIRST -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
        AudioDecoderPreference.BUNDLED_FIRST -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
        AudioDecoderPreference.SYSTEM_ONLY -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF
    }

@OptIn(UnstableApi::class)
internal fun AudioDecoderPreference.audioOffloadMode(): Int =
    when (this) {
        AudioDecoderPreference.BUNDLED_FIRST -> AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
        AudioDecoderPreference.SYSTEM_FIRST,
        AudioDecoderPreference.SYSTEM_ONLY,
        -> AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
    }

/** The music player built with the selected [decoderPreference] decoder & offload strategy. */
@OptIn(UnstableApi::class)
internal fun Context.buildMusicPlayer(
    dataSourceFactory: DataSource.Factory,
    decoderPreference: AudioDecoderPreference = AudioDecoderPreference.SYSTEM_FIRST,
): ExoPlayer {
    val renderers =
        object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink =
                DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(TeeAudioProcessor(LiveAudioTap)))
                    .build()
        }.setExtensionRendererMode(decoderPreference.extensionRendererMode())
            .setEnableDecoderFallback(true)
    val offload =
        AudioOffloadPreferences.Builder()
            .setAudioOffloadMode(decoderPreference.audioOffloadMode())
            .setIsGaplessSupportRequired(true)
            .build()
    val trackSelector =
        DefaultTrackSelector(this).apply {
            parameters = buildUponParameters().setAudioOffloadPreferences(offload).build()
        }
    val attributes =
        AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
    val handleAudioFocus = true
    return ExoPlayer.Builder(this, renderers)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
        .setAudioAttributes(attributes, handleAudioFocus)
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .setTrackSelector(trackSelector)
        .setSeekBackIncrementMs(SEEK_HOLD_STEP_MS)
        .setSeekForwardIncrementMs(SEEK_HOLD_STEP_MS)
        .build()
}
