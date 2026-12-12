package dev.jyotiraditya.dmt.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.core.common.UiText
import dev.jyotiraditya.dmt.data.repository.LibraryRepository
import dev.jyotiraditya.dmt.data.repository.PlaybackRepository
import dev.jyotiraditya.dmt.data.repository.PreferencesRepository
import dev.jyotiraditya.dmt.data.repository.TrackMediaRepository
import dev.jyotiraditya.dmt.domain.model.AlbumCompletion
import dev.jyotiraditya.dmt.domain.model.AudioOutputDevice
import dev.jyotiraditya.dmt.domain.model.DmtSettings
import dev.jyotiraditya.dmt.domain.model.LibraryScan
import dev.jyotiraditya.dmt.domain.model.OutputAudioPrefs
import dev.jyotiraditya.dmt.domain.model.OutputDeviceProfile
import dev.jyotiraditya.dmt.domain.model.steppedSpeed
import dev.jyotiraditya.dmt.presentation.main.Notices
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val settings: DmtSettings = DmtSettings(),
    val scanning: Boolean = false,
    /** The last library scan that finished, or null before any. */
    val lastScan: LibraryScan? = null,
    val completedAlbums: Map<String, AlbumCompletion> = emptyMap(),
    val outputProfiles: Map<String, OutputDeviceProfile> = emptyMap(),
    val currentOutput: AudioOutputDevice? = null,
    val currentSpeed: Float = 1f,
)

@HiltViewModel
class SettingsViewModel
@Inject
constructor(
    private val libraryRepository: LibraryRepository,
    private val preferences: PreferencesRepository,
    private val playback: PlaybackRepository,
    private val trackMediaRepository: TrackMediaRepository,
    private val notices: Notices,
) : ViewModel() {

    private val outputState =
        combine(
            preferences.outputProfiles,
            trackMediaRepository.outputDevices(),
            preferences.speed,
            ::Triple,
        )

    val state: StateFlow<SettingsUiState> =
        combine(
            preferences.loadedSettings,
            libraryRepository.scanning,
            libraryRepository.lastScan,
            preferences.stats.map { it.completedAlbums }.distinctUntilChanged(),
            outputState,
            ::stateOf,
        )
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                stateOf(
                    preferences.loadedSettings.value,
                    libraryRepository.scanning.value,
                    libraryRepository.lastScan.value,
                    preferences.stats.value.completedAlbums,
                    Triple(
                        preferences.outputProfiles.value,
                        trackMediaRepository.currentOutputDevice(),
                        1f,
                    ),
                ),
            )

    fun update(transform: (DmtSettings) -> DmtSettings) {
        viewModelScope.launch { preferences.update(transform) }
    }

    fun setAlbumMode(enabled: Boolean) = playback.setAlbumMode(enabled)

    fun saveCurrentOutputProfile() {
        val currentState = state.value
        val device = currentState.currentOutput ?: trackMediaRepository.currentOutputDevice()
        val settings = currentState.settings
        val profile =
            OutputDeviceProfile(
                deviceId = device.id,
                deviceName = device.name,
                kind = device.kind,
                normalizeVolume = settings.normalizeVolume,
                speed = steppedSpeed(currentState.currentSpeed),
                keepPitch = settings.keepPitch,
                updatedAtMs = System.currentTimeMillis(),
            )
        viewModelScope.launch {
            preferences.saveOutputProfile(profile)
            val deviceArg: Any = device.name.ifBlank { UiText(device.kind.fallbackLabelRes()) }
            notices.notify(UiText(R.string.output_profile_saved_notice, deviceArg))
        }
    }

    fun updateOutputProfile(profile: OutputDeviceProfile) {
        viewModelScope.launch {
            preferences.saveOutputProfile(profile)
            if (profile.deviceId == state.value.currentOutput?.id) {
                preferences.applyOutputPrefs(
                    OutputAudioPrefs(
                        normalizeVolume = profile.normalizeVolume,
                        speed = profile.speed,
                        keepPitch = profile.keepPitch,
                    ),
                )
                playback.applyPlaybackSpeed(profile.speed, profile.keepPitch)
            }
        }
    }

    fun deleteOutputProfile(deviceId: String) {
        viewModelScope.launch { preferences.deleteOutputProfile(deviceId) }
    }

    fun rescan() = libraryRepository.rescan()
}

private fun stateOf(
    settings: DmtSettings?,
    scanning: Boolean,
    lastScan: LibraryScan?,
    completedAlbums: Map<String, AlbumCompletion>,
    output: Triple<Map<String, OutputDeviceProfile>, AudioOutputDevice, Float>,
) = SettingsUiState(
    settings = settings ?: DmtSettings(),
    scanning = scanning,
    lastScan = lastScan,
    completedAlbums = completedAlbums,
    outputProfiles = output.first,
    currentOutput = output.second,
    currentSpeed = output.third,
)
