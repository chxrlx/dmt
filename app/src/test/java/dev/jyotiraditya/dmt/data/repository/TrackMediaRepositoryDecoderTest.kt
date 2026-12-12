package dev.jyotiraditya.dmt.data.repository

import dev.jyotiraditya.dmt.domain.model.ActiveAudioDecoder
import dev.jyotiraditya.dmt.domain.model.Spec
import org.junit.Assert.assertEquals
import org.junit.Test

class TrackMediaRepositoryDecoderTest {

    private val dolbyAc4Vendor =
        CodecDetails(name = "c2.dolby.ac4.decoder", hardware = false, vendor = true, maxInstances = 8)
    private val qtiAacHw =
        CodecDetails(name = "c2.qti.aac.hw.decoder", hardware = true, vendor = true, maxInstances = 16)

    @Test
    fun `active vendor software ac4 decoder reports vendor and non-hardware`() {
        val specs =
            resolveDecoderSpecs(
                mime = "audio/ac4",
                activeDecoder = ActiveAudioDecoder(name = "c2.dolby.ac4.decoder"),
                findCodecByName = { if (it == "c2.dolby.ac4.decoder") dolbyAc4Vendor else null },
                findCodecByMime = { null },
                supportsFfmpeg = { false },
            )

        assertEquals(
            listOf(
                Spec("DEC", "c2.dolby.ac4.decoder"),
                Spec("HW", "NO"),
                Spec("IMPL", "VENDOR"),
                Spec("INST", "8"),
            ),
            specs,
        )
    }

    @Test
    fun `active ffmpeg decoder is reported even when vendor codec exists in MediaCodecList`() {
        val specs =
            resolveDecoderSpecs(
                mime = "audio/ac4",
                activeDecoder = ActiveAudioDecoder(name = "ffmpeg7.1-ac4"),
                findCodecByName = { dolbyAc4Vendor },
                findCodecByMime = { dolbyAc4Vendor },
                supportsFfmpeg = { true },
            )

        assertEquals(
            listOf(
                Spec("DEC", "MEDIA3 FFMPEG"),
                Spec("HW", "NO"),
                Spec("IMPL", "BUNDLED"),
            ),
            specs,
        )
    }

    @Test
    fun `active hardware offload reports offload and hardware yes`() {
        val specs =
            resolveDecoderSpecs(
                mime = "audio/mpeg",
                activeDecoder = ActiveAudioDecoder(offload = true),
                findCodecByName = { null },
                findCodecByMime = { null },
                supportsFfmpeg = { false },
            )

        assertEquals(
            listOf(
                Spec("DEC", "AUDIO OFFLOAD"),
                Spec("HW", "YES"),
                Spec("IMPL", "OFFLOAD"),
            ),
            specs,
        )
    }

    @Test
    fun `active hardware vendor codec reports hardware yes and vendor`() {
        val specs =
            resolveDecoderSpecs(
                mime = "audio/mp4a-latm",
                activeDecoder = ActiveAudioDecoder(name = "c2.qti.aac.hw.decoder"),
                findCodecByName = { if (it == "c2.qti.aac.hw.decoder") qtiAacHw else null },
                findCodecByMime = { null },
                supportsFfmpeg = { false },
            )

        assertEquals(
            listOf(
                Spec("DEC", "c2.qti.aac.hw.decoder"),
                Spec("HW", "YES"),
                Spec("IMPL", "VENDOR"),
                Spec("INST", "16"),
            ),
            specs,
        )
    }

    @Test
    fun `null active decoder falls back to codec list then ffmpeg then none`() {
        val fromList =
            resolveDecoderSpecs(
                mime = "audio/ac4",
                activeDecoder = null,
                findCodecByName = { null },
                findCodecByMime = { dolbyAc4Vendor },
                supportsFfmpeg = { true },
            )
        assertEquals(
            listOf(
                Spec("DEC", "c2.dolby.ac4.decoder"),
                Spec("HW", "NO"),
                Spec("IMPL", "VENDOR"),
                Spec("INST", "8"),
            ),
            fromList,
        )

        val fromFfmpeg =
            resolveDecoderSpecs(
                mime = "audio/ac4",
                activeDecoder = null,
                findCodecByName = { null },
                findCodecByMime = { null },
                supportsFfmpeg = { true },
            )
        assertEquals(
            listOf(
                Spec("DEC", "MEDIA3 FFMPEG"),
                Spec("HW", "NO"),
                Spec("IMPL", "BUNDLED"),
            ),
            fromFfmpeg,
        )

        val none =
            resolveDecoderSpecs(
                mime = "audio/ac4",
                activeDecoder = null,
                findCodecByName = { null },
                findCodecByMime = { null },
                supportsFfmpeg = { false },
            )
        assertEquals(listOf(Spec("DEC", "NONE", hot = true)), none)
    }
}
