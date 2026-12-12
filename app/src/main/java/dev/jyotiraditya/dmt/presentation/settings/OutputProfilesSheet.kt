package dev.jyotiraditya.dmt.presentation.settings

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.domain.model.AudioOutputDevice
import dev.jyotiraditya.dmt.domain.model.OutputAudioPrefs
import dev.jyotiraditya.dmt.domain.model.OutputDeviceKind
import dev.jyotiraditya.dmt.domain.model.OutputDeviceProfile
import dev.jyotiraditya.dmt.domain.model.SPEED_RANGE
import dev.jyotiraditya.dmt.domain.model.steppedSpeed
import dev.jyotiraditya.dmt.presentation.nowplaying.speedLabel
import dev.jyotiraditya.dmt.ui.components.Block
import dev.jyotiraditya.dmt.ui.components.DmtIcon
import dev.jyotiraditya.dmt.ui.components.DmtSheet
import dev.jyotiraditya.dmt.ui.components.SheetHeader
import dev.jyotiraditya.dmt.ui.components.Stepper
import dev.jyotiraditya.dmt.ui.components.TextLink
import dev.jyotiraditya.dmt.ui.components.WordToggle
import dev.jyotiraditya.dmt.ui.components.pressable
import dev.jyotiraditya.dmt.ui.icons.DmtIcons
import dev.jyotiraditya.dmt.ui.theme.Ground
import dev.jyotiraditya.dmt.ui.theme.Ink
import dev.jyotiraditya.dmt.ui.theme.LocalAccent
import dev.jyotiraditya.dmt.ui.theme.Margin
import dev.jyotiraditya.dmt.ui.theme.Muted
import dev.jyotiraditya.dmt.ui.theme.Surface2

@StringRes
internal fun OutputDeviceKind.fallbackLabelRes(): Int = when (this) {
    OutputDeviceKind.SPEAKER -> R.string.output_device_speaker
    OutputDeviceKind.WIRED -> R.string.output_device_wired
    OutputDeviceKind.USB -> R.string.output_device_usb
    OutputDeviceKind.BLUETOOTH -> R.string.output_device_bluetooth
    OutputDeviceKind.OTHER -> R.string.output_device_other
}

@Composable
private fun outputLabel(name: String, kind: OutputDeviceKind): String =
    name.ifBlank { stringResource(kind.fallbackLabelRes()) }

@Composable
private fun outputPrefsSummary(
    normalizeVolume: Boolean,
    speed: Float,
    keepPitch: Boolean,
): String {
    val speedText = stringResource(R.string.speed_value, speed.speedLabel())
    val gainText =
        if (normalizeVolume) stringResource(R.string.output_profiles_gain_on) else null
    val pitchText =
        if (keepPitch) {
            stringResource(R.string.output_profiles_keep_pitch_on)
        } else {
            stringResource(R.string.output_profiles_pitch_shifts)
        }
    return listOfNotNull(speedText, gainText, pitchText).joinToString(" · ")
}

/** Manages per-output-device playback preferences (ReplayGain, speed, keep pitch). */
@Composable
internal fun OutputProfilesSheet(
    enabled: Boolean,
    autoSave: Boolean,
    currentOutput: AudioOutputDevice?,
    currentPrefs: OutputAudioPrefs,
    profiles: Map<String, OutputDeviceProfile>,
    onToggleEnabled: () -> Unit,
    onToggleAutoSave: () -> Unit,
    onSaveCurrent: () -> Unit,
    onUpdateProfile: (OutputDeviceProfile) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val currentOutputName = currentOutput?.let { outputLabel(it.name, it.kind) }
    val sortedProfiles =
        remember(profiles, currentOutput?.id) {
            profiles.values.sortedWith(
                compareByDescending<OutputDeviceProfile> { it.deviceId == currentOutput?.id }
                    .thenByDescending { it.updatedAtMs },
            )
        }
    var expandedId by rememberSaveable { mutableStateOf<String?>(null) }

    DmtSheet(onDismiss = onDismiss) {
        SheetHeader(
            title = stringResource(R.string.output_profiles_title),
            meta = currentOutputName,
        )
        ToggleRow(
            label = stringResource(R.string.output_profiles_enable),
            hint = stringResource(R.string.output_profiles_enable_hint),
            checked = enabled,
            onToggle = onToggleEnabled,
        )
        if (enabled) {
            ToggleRow(
                label = stringResource(R.string.output_profiles_auto_save),
                hint = stringResource(R.string.output_profiles_auto_save_hint),
                checked = autoSave,
                onToggle = onToggleAutoSave,
            )
        }

        if (currentOutput != null) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier =
                    Modifier.fillMaxWidth()
                        .padding(horizontal = Margin, vertical = 10.dp)
                        .background(Surface2)
                        .padding(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    DmtIcon(
                        icon = DmtIcons.Device,
                        tint = LocalAccent.current.highlight,
                        size = 20.dp,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.output_profiles_current_heading),
                            style = MaterialTheme.typography.labelSmall,
                            color = Muted,
                        )
                        Text(
                            text = outputLabel(currentOutput.name, currentOutput.kind),
                            style = MaterialTheme.typography.titleMedium,
                            color = Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Text(
                    text =
                        outputPrefsSummary(
                            normalizeVolume = currentPrefs.normalizeVolume,
                            speed = currentPrefs.speed,
                            keepPitch = currentPrefs.keepPitch,
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted,
                )
                Block(
                    label = stringResource(R.string.output_profiles_save_current),
                    onClick = onSaveCurrent,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Text(
            text = stringResource(R.string.output_profiles_saved_section),
            style = MaterialTheme.typography.labelMedium,
            color = Muted,
            modifier = Modifier.padding(horizontal = Margin, vertical = 6.dp),
        )
        if (sortedProfiles.isEmpty()) {
            Text(
                text = stringResource(R.string.output_profiles_empty),
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
                modifier = Modifier.padding(horizontal = Margin, vertical = 6.dp),
            )
        } else {
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp)) {
                items(sortedProfiles, key = { it.deviceId }) { profile ->
                    val isActive = profile.deviceId == currentOutput?.id
                    val isExpanded = expandedId == profile.deviceId
                    SavedProfileItem(
                        profile = profile,
                        active = isActive,
                        expanded = isExpanded,
                        onToggleExpand = {
                            expandedId = if (isExpanded) null else profile.deviceId
                        },
                        onUpdate = onUpdateProfile,
                        onDelete = {
                            if (expandedId == profile.deviceId) expandedId = null
                            onDeleteProfile(profile.deviceId)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedProfileItem(
    profile: OutputDeviceProfile,
    active: Boolean,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onUpdate: (OutputDeviceProfile) -> Unit,
    onDelete: () -> Unit,
) {
    val speed = steppedSpeed(profile.speed)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier =
                Modifier.fillMaxWidth()
                    .pressable(
                        onClick = onToggleExpand,
                        sink = 0.985f,
                        label = outputLabel(profile.deviceName, profile.kind),
                    )
                    .padding(horizontal = Margin, vertical = 10.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = outputLabel(profile.deviceName, profile.kind),
                        style = MaterialTheme.typography.bodyLarge,
                        color = Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (active) {
                        Text(
                            text = stringResource(R.string.output_profiles_active_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = LocalAccent.current.highlight,
                        )
                    }
                }
                Text(
                    text =
                        outputPrefsSummary(
                            normalizeVolume = profile.normalizeVolume,
                            speed = speed,
                            keepPitch = profile.keepPitch,
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            DmtIcon(
                icon = if (expanded) DmtIcons.ChevronDown else DmtIcons.ChevronRight,
                tint = Muted,
                size = 18.dp,
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier =
                    Modifier.fillMaxWidth()
                        .padding(horizontal = Margin)
                        .padding(bottom = 10.dp)
                        .background(Surface2)
                        .padding(12.dp),
            ) {
                Stepper(
                    value = stringResource(R.string.speed_value, speed.speedLabel()),
                    onStep = { step ->
                        onUpdate(
                            profile.copy(
                                speed = steppedSpeed(speed, step),
                                updatedAtMs = System.currentTimeMillis(),
                            ),
                        )
                    },
                    lessLabel = stringResource(R.string.speed_slower),
                    moreLabel = stringResource(R.string.speed_faster),
                    canLess = speed > SPEED_RANGE.start,
                    canMore = speed < SPEED_RANGE.endInclusive,
                    valueLabel = stringResource(R.string.speed_reset),
                    onValueClick = {
                        onUpdate(
                            profile.copy(
                                speed = 1f,
                                updatedAtMs = System.currentTimeMillis(),
                            ),
                        )
                    },
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    WordToggle(
                        label = stringResource(R.string.settings_volume_levelling),
                        on = profile.normalizeVolume,
                        onClick = {
                            onUpdate(
                                profile.copy(
                                    normalizeVolume = !profile.normalizeVolume,
                                    updatedAtMs = System.currentTimeMillis(),
                                ),
                            )
                        },
                        field = Ground,
                    )
                    WordToggle(
                        label = stringResource(R.string.speed_keep_pitch),
                        on = profile.keepPitch,
                        onClick = {
                            onUpdate(
                                profile.copy(
                                    keepPitch = !profile.keepPitch,
                                    updatedAtMs = System.currentTimeMillis(),
                                ),
                            )
                        },
                        field = Ground,
                    )
                }
                TextLink(
                    label = stringResource(R.string.output_profiles_remove),
                    onClick = onDelete,
                )
            }
        }
    }
}
