package dev.jyotiraditya.dmt.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OutputProfileTest {

    @Test
    fun `buildAudioOutputDevice builds reconnect-stable ids across device kinds`() {
        val speaker = buildAudioOutputDevice(OutputDeviceKind.SPEAKER, "25053PC47G", null, "25053PC47G", 2)
        assertEquals("speaker", speaker.id)
        assertEquals("", speaker.name)

        val wired = buildAudioOutputDevice(OutputDeviceKind.WIRED, "Phone", null, "25053PC47G", 3)
        assertEquals("wired", wired.id)
        assertEquals("", wired.name)

        val namedBt = buildAudioOutputDevice(OutputDeviceKind.BLUETOOTH, " Sony WH-1000XM5 ", "AA:BB:CC:11:22:33", "25053PC47G", 8)
        assertEquals("bt:sony wh-1000xm5", namedBt.id)
        assertEquals("Sony WH-1000XM5", namedBt.name)

        val addrBt = buildAudioOutputDevice(OutputDeviceKind.BLUETOOTH, "  ", "AA:BB:CC:11:22:33", "25053PC47G", 8)
        assertEquals("bt:aa:bb:cc:11:22:33", addrBt.id)
        assertEquals("", addrBt.name)

        val usbSameAsModel = buildAudioOutputDevice(OutputDeviceKind.USB, "25053PC47G", null, "25053PC47G", 11)
        assertEquals("usb:default", usbSameAsModel.id)
        assertEquals("", usbSameAsModel.name)

        val usbDac = buildAudioOutputDevice(OutputDeviceKind.USB, "FiiO KA13", null, "25053PC47G", 11)
        assertEquals("usb:fiio ka13", usbDac.id)
        assertEquals("FiiO KA13", usbDac.name)

        val other = buildAudioOutputDevice(OutputDeviceKind.OTHER, "", null, "25053PC47G", 19)
        assertEquals("other:19", other.id)
    }

    @Test
    fun `upsertOutputProfile steps speed cleanly and overwrites matching device`() {
        val bt = AudioOutputDevice("bt:xm5", "XM5", OutputDeviceKind.BLUETOOTH)
        val first = upsertOutputProfile(emptyMap(), bt, OutputAudioPrefs(normalizeVolume = true, speed = 1.24f, keepPitch = false), 100L)
        assertEquals(1.25f, first["bt:xm5"]!!.speed, 0.001f)
        assertTrue(first["bt:xm5"]!!.normalizeVolume)
        assertFalse(first["bt:xm5"]!!.keepPitch)

        val second = upsertOutputProfile(first, bt, OutputAudioPrefs(normalizeVolume = false, speed = 1.0f, keepPitch = true), 200L)
        assertEquals(1, second.size)
        assertEquals(1.0f, second["bt:xm5"]!!.speed, 0.001f)
        assertEquals(200L, second["bt:xm5"]!!.updatedAtMs)
    }

    @Test
    fun `resolveProfileSwitch handles speaker-BT-speaker-BT round trip and prevents leaks`() {
        val speaker = AudioOutputDevice("speaker", "", OutputDeviceKind.SPEAKER)
        val btOne = AudioOutputDevice("bt:xm5", "XM5", OutputDeviceKind.BLUETOOTH)
        val btTwo = AudioOutputDevice("bt:buds", "Pixel Buds", OutputDeviceKind.BLUETOOTH)

        // Start on speaker with 1.0x -> connect BT -> adjust BT to 1.25x + ReplayGain -> disconnect to speaker.
        val connectBt =
            resolveProfileSwitch(
                previousDevice = speaker,
                newDevice = btOne,
                currentPrefs = OutputAudioPrefs(normalizeVolume = false, speed = 1f, keepPitch = true),
                savedProfiles = emptyMap(),
                nowMs = 100L,
            )
        // Speaker is snapshotted cleanly; unsaved BT stays at 1.0x without spurious change.
        assertNotNull(connectBt.updatedProfiles["speaker"])
        assertFalse(connectBt.prefsChanged)

        val afterAdjustBt =
            upsertOutputProfile(
                connectBt.updatedProfiles,
                btOne,
                OutputAudioPrefs(normalizeVolume = true, speed = 1.25f, keepPitch = true),
                200L,
            )

        val backToSpeaker =
            resolveProfileSwitch(
                previousDevice = btOne,
                newDevice = speaker,
                currentPrefs = OutputAudioPrefs(normalizeVolume = true, speed = 1.25f, keepPitch = true),
                savedProfiles = afterAdjustBt,
                nowMs = 300L,
            )
        assertTrue(backToSpeaker.prefsChanged)
        assertNotNull(backToSpeaker.appliedSavedProfile)
        assertEquals(OutputAudioPrefs(normalizeVolume = false, speed = 1f, keepPitch = true), backToSpeaker.targetPrefs)

        val reconnectBt =
            resolveProfileSwitch(
                previousDevice = speaker,
                newDevice = btOne,
                currentPrefs = backToSpeaker.targetPrefs,
                savedProfiles = backToSpeaker.updatedProfiles,
                nowMs = 400L,
            )
        assertTrue(reconnectBt.prefsChanged)
        assertEquals(OutputAudioPrefs(normalizeVolume = true, speed = 1.25f, keepPitch = true), reconnectBt.targetPrefs)

        // Switching to a second unsaved BT device resets to clean defaults rather than leaking XM5's 1.25x.
        val switchToBtTwo =
            resolveProfileSwitch(
                previousDevice = btOne,
                newDevice = btTwo,
                currentPrefs = reconnectBt.targetPrefs,
                savedProfiles = reconnectBt.updatedProfiles,
                nowMs = 500L,
            )
        assertTrue(switchToBtTwo.prefsChanged)
        assertNull(switchToBtTwo.appliedSavedProfile)
        assertEquals(OutputAudioPrefs(), switchToBtTwo.targetPrefs)

        // When auto-save is off, unsaved previous output is NOT snapshotted.
        val manualOnly =
            resolveProfileSwitch(
                previousDevice = btTwo,
                newDevice = speaker,
                currentPrefs = OutputAudioPrefs(normalizeVolume = false, speed = 1.5f, keepPitch = false),
                savedProfiles = emptyMap(),
                nowMs = 600L,
                snapshotPrevious = false,
            )
        assertTrue(manualOnly.updatedProfiles.isEmpty())
        assertFalse(manualOnly.prefsChanged)

        // Same device switch is a no-op.
        val sameDevice =
            resolveProfileSwitch(
                previousDevice = speaker,
                newDevice = speaker,
                currentPrefs = OutputAudioPrefs(normalizeVolume = true, speed = 1.1f, keepPitch = true),
                savedProfiles = reconnectBt.updatedProfiles,
                nowMs = 700L,
            )
        assertFalse(sameDevice.prefsChanged)
    }
}
