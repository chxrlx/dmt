package dev.jyotiraditya.dmt.playback

import androidx.annotation.OptIn
import androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import dev.jyotiraditya.dmt.domain.model.AudioDecoderPreference
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(UnstableApi::class)
class AudioDecoderPreferenceTest {
    @Test
    fun `extensionRendererMode and audioOffloadMode match decoder preference`() {
        assertEquals(
            DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON,
            AudioDecoderPreference.SYSTEM_FIRST.extensionRendererMode(),
        )
        assertEquals(
            AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED,
            AudioDecoderPreference.SYSTEM_FIRST.audioOffloadMode(),
        )

        assertEquals(
            DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER,
            AudioDecoderPreference.BUNDLED_FIRST.extensionRendererMode(),
        )
        assertEquals(
            AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED,
            AudioDecoderPreference.BUNDLED_FIRST.audioOffloadMode(),
        )

        assertEquals(
            DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF,
            AudioDecoderPreference.SYSTEM_ONLY.extensionRendererMode(),
        )
        assertEquals(
            AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED,
            AudioDecoderPreference.SYSTEM_ONLY.audioOffloadMode(),
        )
    }
}
