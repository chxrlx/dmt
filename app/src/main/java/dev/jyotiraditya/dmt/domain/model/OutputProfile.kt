package dev.jyotiraditya.dmt.domain.model

import kotlinx.serialization.Serializable
import java.util.Locale

/** Broad output route categories used to group and label audio hardware reliably. */
@Serializable
enum class OutputDeviceKind {
    SPEAKER,
    WIRED,
    USB,
    BLUETOOTH,
    OTHER,
}

/** A resolved active audio output target with a reconnect-stable identifier [id]. */
data class AudioOutputDevice(
    val id: String,
    val name: String,
    val kind: OutputDeviceKind,
)

/** Saved playback preferences associated with a specific [deviceId]. */
@Serializable
data class OutputDeviceProfile(
    val deviceId: String,
    val deviceName: String,
    val kind: OutputDeviceKind,
    val normalizeVolume: Boolean = false,
    val speed: Float = 1f,
    val keepPitch: Boolean = true,
    val updatedAtMs: Long = 0L,
)

/** Active audio settings governed by per-device output profiles. */
data class OutputAudioPrefs(
    val normalizeVolume: Boolean = false,
    val speed: Float = 1f,
    val keepPitch: Boolean = true,
)

/** Outcome of switching audio routes while output profiles are enabled. */
data class ProfileSwitchResult(
    val updatedProfiles: Map<String, OutputDeviceProfile>,
    val targetPrefs: OutputAudioPrefs,
    val appliedSavedProfile: OutputDeviceProfile?,
    val prefsChanged: Boolean,
)

/** Builds a reconnect-stable [AudioOutputDevice] identifier from Android route metadata. */
fun buildAudioOutputDevice(
    kind: OutputDeviceKind,
    rawProductName: String?,
    rawAddress: String?,
    phoneModel: String,
    rawType: Int,
): AudioOutputDevice = when (kind) {
    OutputDeviceKind.SPEAKER -> AudioOutputDevice(id = "speaker", name = "", kind = kind)

    OutputDeviceKind.WIRED -> AudioOutputDevice(id = "wired", name = "", kind = kind)

    OutputDeviceKind.BLUETOOTH -> {
        val trimmedName = rawProductName?.trim().orEmpty()
        val trimmedAddress = rawAddress?.trim().orEmpty()
        when {
            trimmedName.isNotEmpty() ->
                AudioOutputDevice(
                    id = "bt:${trimmedName.lowercase(Locale.ROOT)}",
                    name = trimmedName,
                    kind = kind,
                )

            trimmedAddress.isNotEmpty() ->
                AudioOutputDevice(
                    id = "bt:${trimmedAddress.lowercase(Locale.ROOT)}",
                    name = "",
                    kind = kind,
                )

            else -> AudioOutputDevice(id = "bt:default", name = "", kind = kind)
        }
    }

    OutputDeviceKind.USB -> {
        val trimmedName = rawProductName?.trim().orEmpty()
        if (trimmedName.isNotEmpty() && !trimmedName.equals(phoneModel.trim(), ignoreCase = true)) {
            AudioOutputDevice(
                id = "usb:${trimmedName.lowercase(Locale.ROOT)}",
                name = trimmedName,
                kind = kind,
            )
        } else {
            AudioOutputDevice(id = "usb:default", name = "", kind = kind)
        }
    }

    OutputDeviceKind.OTHER -> {
        val trimmedName = rawProductName?.trim().orEmpty()
        if (trimmedName.isNotEmpty()) {
            AudioOutputDevice(
                id = "other:${trimmedName.lowercase(Locale.ROOT)}",
                name = trimmedName,
                kind = kind,
            )
        } else {
            AudioOutputDevice(id = "other:$rawType", name = "", kind = kind)
        }
    }
}

/** Inserts or updates the profile for [device] using stepped [prefs]. */
fun upsertOutputProfile(
    existing: Map<String, OutputDeviceProfile>,
    device: AudioOutputDevice,
    prefs: OutputAudioPrefs,
    nowMs: Long,
): Map<String, OutputDeviceProfile> {
    val profile =
        OutputDeviceProfile(
            deviceId = device.id,
            deviceName = device.name,
            kind = device.kind,
            normalizeVolume = prefs.normalizeVolume,
            speed = steppedSpeed(prefs.speed),
            keepPitch = prefs.keepPitch,
            updatedAtMs = nowMs,
        )
    return existing + (device.id to profile)
}

/**
 * Resolves which audio prefs apply when playback routes from [previousDevice] to [newDevice].
 * Optionally snapshots an unsaved [previousDevice] before restoring saved or default prefs.
 */
fun resolveProfileSwitch(
    previousDevice: AudioOutputDevice?,
    newDevice: AudioOutputDevice,
    currentPrefs: OutputAudioPrefs,
    savedProfiles: Map<String, OutputDeviceProfile>,
    nowMs: Long,
    snapshotPrevious: Boolean = true,
): ProfileSwitchResult {
    val current = currentPrefs.copy(speed = steppedSpeed(currentPrefs.speed))
    if (previousDevice != null && previousDevice.id == newDevice.id) {
        return ProfileSwitchResult(
            updatedProfiles = savedProfiles,
            targetPrefs = current,
            appliedSavedProfile = null,
            prefsChanged = false,
        )
    }
    val profilesWithPrev =
        if (
            snapshotPrevious &&
                previousDevice != null &&
                previousDevice.id != newDevice.id &&
                previousDevice.id !in savedProfiles
        ) {
            upsertOutputProfile(savedProfiles, previousDevice, current, nowMs)
        } else {
            savedProfiles
        }

    val saved = profilesWithPrev[newDevice.id]
    val targetPrefs: OutputAudioPrefs
    val appliedSavedProfile: OutputDeviceProfile?
    when {
        saved != null -> {
            targetPrefs =
                OutputAudioPrefs(
                    normalizeVolume = saved.normalizeVolume,
                    speed = steppedSpeed(saved.speed),
                    keepPitch = saved.keepPitch,
                )
            appliedSavedProfile = saved
        }

        previousDevice != null && previousDevice.id != newDevice.id && previousDevice.id in profilesWithPrev -> {
            targetPrefs = OutputAudioPrefs()
            appliedSavedProfile = null
        }

        else -> {
            targetPrefs = current
            appliedSavedProfile = null
        }
    }

    return ProfileSwitchResult(
        updatedProfiles = profilesWithPrev,
        targetPrefs = targetPrefs,
        appliedSavedProfile = appliedSavedProfile,
        prefsChanged = targetPrefs != current,
    )
}
