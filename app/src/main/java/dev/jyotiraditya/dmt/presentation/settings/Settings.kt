package dev.jyotiraditya.dmt.presentation.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jyotiraditya.dmt.BuildConfig
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.core.model.SourceMode
import dev.jyotiraditya.dmt.domain.model.CoverLongPressAction
import dev.jyotiraditya.dmt.domain.model.HomeSection
import dev.jyotiraditya.dmt.domain.model.OutputAudioPrefs
import dev.jyotiraditya.dmt.presentation.main.LocalContentBottom
import dev.jyotiraditya.dmt.presentation.navigation.Destination
import dev.jyotiraditya.dmt.presentation.nowplaying.CompletedAlbumsSheet
import dev.jyotiraditya.dmt.ui.icons.DmtIcons
import dev.jyotiraditya.dmt.util.AppLocale

/** Settings, each page inside it opened through [onOpen]; [cover] is the colour playing now. */
@Composable
fun SettingsScreen(
    cover: Color,
    onOpen: (Destination) -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings = state.settings
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val currentLanguage = remember(configuration) { AppLocale.current(context) }
    var pickingAccent by remember { mutableStateOf(false) }
    var pickingPlayerStyle by remember { mutableStateOf(false) }
    var pickingPlayerLayout by remember { mutableStateOf(false) }
    var pickingUiStyle by remember { mutableStateOf(false) }
    var pickingAmbientScene by remember { mutableStateOf(false) }
    var pickingVisualizer by remember { mutableStateOf(false) }
    var pickingLyricsMotion by remember { mutableStateOf(false) }
    var pickingReadingMode by remember { mutableStateOf(false) }
    var pickingLanguage by remember { mutableStateOf(false) }
    var customizingHome by remember { mutableStateOf(false) }
    var configuringGestures by remember { mutableStateOf(false) }
    var pickingCompletedAlbums by remember { mutableStateOf(false) }
    var managingOutputProfiles by remember { mutableStateOf(false) }
    var pickingAudioDecoder by remember { mutableStateOf(false) }
    val openEqualizer = rememberEqualizerLauncher()

    if (pickingAccent) {
        AccentSheet(
            current = settings.accent,
            cover = cover,
            onPick = { accent -> viewModel.update { it.copy(accent = accent) } },
            onDismiss = { pickingAccent = false },
        )
    }

    if (pickingPlayerStyle) {
        PlayerStyleSheet(
            current = settings.playerStyle,
            onPick = { style -> viewModel.update { it.copy(playerStyle = style) } },
            onDismiss = { pickingPlayerStyle = false },
        )
    }

    if (pickingPlayerLayout) {
        PlayerLayoutSheet(
            current = settings.playerLayout,
            onPick = { layout -> viewModel.update { it.copy(playerLayout = layout) } },
            onDismiss = { pickingPlayerLayout = false },
        )
    }

    if (pickingUiStyle) {
        UiStyleSheet(
            current = settings.uiStyle,
            onPick = { style -> viewModel.update { it.copy(uiStyle = style) } },
            onDismiss = { pickingUiStyle = false },
        )
    }

    if (pickingAmbientScene) {
        AmbientSceneSheet(
            current = settings.ambientScene,
            tintWithCover = settings.ambientSceneTint,
            onToggleTint = { viewModel.update { it.copy(ambientSceneTint = !it.ambientSceneTint) } },
            onPick = { scene -> viewModel.update { it.copy(ambientScene = scene) } },
            onDismiss = { pickingAmbientScene = false },
        )
    }

    if (pickingVisualizer) {
        VisualizerSheet(
            current = settings.visualizerStyle,
            onPick = { visualizer -> viewModel.update { it.copy(visualizerStyle = visualizer) } },
            onDismiss = { pickingVisualizer = false },
        )
    }

    if (pickingLyricsMotion) {
        LyricsMotionSheet(
            current = settings.lyricsMotion,
            onPick = { motion -> viewModel.update { it.copy(lyricsMotion = motion) } },
            onDismiss = { pickingLyricsMotion = false },
        )
    }

    if (pickingReadingMode) {
        LyricsReadingModeSheet(
            current = settings.lyricsReadingMode,
            onPick = { mode -> viewModel.update { it.copy(lyricsReadingMode = mode) } },
            onDismiss = { pickingReadingMode = false },
        )
    }

    if (pickingLanguage) {
        LanguageSheet(
            current = currentLanguage,
            onPick = { language -> AppLocale.apply(context, language) },
            onDismiss = { pickingLanguage = false },
        )
    }

    if (customizingHome) {
        HomeSignatureSheet(
            greetingName = settings.greetingName,
            greetingTagline = settings.greetingTagline,
            homeOrder = settings.homeOrder,
            hiddenSections = settings.hiddenHomeSections,
            onSave = { name, tagline, order, hidden ->
                viewModel.update {
                    it.copy(
                        greetingName = name,
                        greetingTagline = tagline,
                        homeOrder = order,
                        hiddenHomeSections = hidden,
                    )
                }
            },
            onDismiss = { customizingHome = false },
        )
    }

    if (configuringGestures) {
        PlayerGesturesSheet(
            settings = settings,
            onUpdate = viewModel::update,
            onDismiss = { configuringGestures = false },
        )
    }

    if (pickingCompletedAlbums) {
        CompletedAlbumsSheet(
            completed = state.completedAlbums,
            onDismiss = { pickingCompletedAlbums = false },
        )
    }

    if (pickingAudioDecoder) {
        AudioDecoderSheet(
            current = settings.decoderPreference,
            onPick = { choice -> viewModel.update { it.copy(decoderPreference = choice) } },
            onDismiss = { pickingAudioDecoder = false },
        )
    }

    if (managingOutputProfiles) {
        OutputProfilesSheet(
            enabled = settings.outputProfilesEnabled,
            autoSave = settings.outputProfilesAutoSave,
            currentOutput = state.currentOutput,
            currentPrefs =
                OutputAudioPrefs(
                    normalizeVolume = settings.normalizeVolume,
                    speed = state.currentSpeed,
                    keepPitch = settings.keepPitch,
                ),
            profiles = state.outputProfiles,
            onToggleEnabled = {
                viewModel.update { it.copy(outputProfilesEnabled = !it.outputProfilesEnabled) }
            },
            onToggleAutoSave = {
                viewModel.update { it.copy(outputProfilesAutoSave = !it.outputProfilesAutoSave) }
            },
            onSaveCurrent = viewModel::saveCurrentOutputProfile,
            onUpdateProfile = viewModel::updateOutputProfile,
            onDeleteProfile = viewModel::deleteOutputProfile,
            onDismiss = { managingOutputProfiles = false },
        )
    }

    LazyColumn(contentPadding = PaddingValues(bottom = LocalContentBottom.current)) {
        item { GroupHeading(stringResource(R.string.settings_section_library)) }
        item {
            LinkRow(
                label = stringResource(R.string.sources_title),
                value = settings.server?.name ?: stringResource(R.string.source_kind_local),
                onClick = { onOpen(Destination.Sources) },
            )
        }
        item {
            RescanRow(
                scanning = state.scanning,
                last = state.lastScan,
                onRescan = viewModel::rescan,
            )
        }
        item {
            LinkRow(
                label = stringResource(R.string.permissions_title),
                value = null,
                onClick = { onOpen(Destination.Permissions) },
            )
        }
        if (settings.sourceMode == SourceMode.LOCAL) {
            item {
                val hidden = settings.hiddenFolders.size
                LinkRow(
                    label = stringResource(R.string.folders_title),
                    value =
                        if (hidden == 0) {
                            stringResource(R.string.folders_all_shown)
                        } else {
                            pluralStringResource(R.plurals.folders_hidden_count, hidden, hidden)
                        },
                    onClick = { onOpen(Destination.LibraryFolders) },
                )
            }
        }

        item { GroupHeading(stringResource(R.string.settings_section_playback)) }
        item {
            ToggleRow(
                label = stringResource(R.string.settings_volume_levelling),
                hint = stringResource(R.string.settings_volume_levelling_hint),
                checked = settings.normalizeVolume,
                onToggle = { viewModel.update { it.copy(normalizeVolume = !it.normalizeVolume) } },
            )
        }
        item {
            ToggleRow(
                label = stringResource(R.string.settings_stop_on_dismiss),
                hint = stringResource(R.string.settings_stop_on_dismiss_hint),
                checked = settings.stopOnDismiss,
                onToggle = { viewModel.update { it.copy(stopOnDismiss = !it.stopOnDismiss) } },
            )
        }
        if (openEqualizer != null) {
            item {
                LinkRow(
                    label = stringResource(R.string.settings_equalizer),
                    value = null,
                    onClick = openEqualizer,
                    icon = DmtIcons.ArrowOut,
                )
            }
        }
        item {
            LinkRow(
                label = stringResource(R.string.settings_audio_decoder),
                value = stringResource(settings.decoderPreference.label),
                onClick = { pickingAudioDecoder = true },
            )
        }
        item {
            ToggleRow(
                label = stringResource(R.string.settings_album_mode),
                hint = stringResource(R.string.settings_album_mode_hint),
                checked = settings.albumMode,
                onToggle = { viewModel.setAlbumMode(!settings.albumMode) },
            )
        }
        item {
            val savedCount = state.outputProfiles.size
            LinkRow(
                label = stringResource(R.string.settings_output_profiles),
                value =
                    when {
                        !settings.outputProfilesEnabled -> stringResource(R.string.output_profiles_off)
                        savedCount == 0 -> stringResource(R.string.output_profiles_none)
                        else -> pluralStringResource(R.plurals.output_profiles_saved_count, savedCount, savedCount)
                    },
                onClick = { managingOutputProfiles = true },
            )
        }
        item {
            val distinctAlbums = state.completedAlbums.size
            val totalCompletions = state.completedAlbums.values.sumOf { it.count }
            LinkRow(
                label = stringResource(R.string.settings_completed_albums),
                value =
                    if (distinctAlbums == 0) {
                        stringResource(R.string.album_completed_none)
                    } else {
                        pluralStringResource(
                            R.plurals.album_completed_albums_summary,
                            distinctAlbums,
                            distinctAlbums,
                            totalCompletions,
                        )
                    },
                onClick = { pickingCompletedAlbums = true },
            )
        }
        item {
            LinkRow(
                label = stringResource(R.string.capsule_title),
                value = stringResource(R.string.capsule_settings_value),
                onClick = { onOpen(Destination.Capsule) },
            )
        }
        item {
            val anyActive =
                settings.hapticsEnabled ||
                    settings.coverSwipeSkip ||
                    settings.miniSwipeSkip ||
                    settings.coverDoubleTapSeek ||
                    settings.coverLongPress != CoverLongPressAction.OFF
            LinkRow(
                label = stringResource(R.string.settings_gestures_haptics),
                value =
                    stringResource(
                        if (anyActive) {
                            R.string.settings_gestures_summary_on
                        } else {
                            R.string.settings_gestures_summary_off
                        },
                    ),
                onClick = { configuringGestures = true },
            )
        }

        item { GroupHeading(stringResource(R.string.settings_section_look)) }
        item {
            LinkRow(
                label = stringResource(R.string.settings_ui_style),
                value = stringResource(settings.uiStyle.label),
                onClick = { pickingUiStyle = true },
            )
        }
        item {
            LinkRow(
                label = stringResource(R.string.settings_accent),
                value = stringResource(settings.accent.title),
                onClick = { pickingAccent = true },
            )
        }
        item {
            LinkRow(
                label = stringResource(R.string.settings_player_style),
                value = stringResource(settings.playerStyle.title),
                onClick = { pickingPlayerStyle = true },
            )
        }
        item {
            LinkRow(
                label = stringResource(R.string.settings_player_layout),
                value = stringResource(settings.playerLayout.label),
                onClick = { pickingPlayerLayout = true },
            )
        }
        item {
            LinkRow(
                label = stringResource(R.string.settings_ambient_scene),
                value = stringResource(settings.ambientScene.title),
                onClick = { pickingAmbientScene = true },
            )
        }
        item {
            LinkRow(
                label = stringResource(R.string.settings_visualizer),
                value = stringResource(settings.visualizerStyle.title),
                onClick = { pickingVisualizer = true },
            )
        }
        item {
            LinkRow(
                label = stringResource(R.string.settings_lyrics_motion),
                value = stringResource(settings.lyricsMotion.label),
                onClick = { pickingLyricsMotion = true },
            )
        }
        item {
            LinkRow(
                label = stringResource(R.string.settings_lyrics_reading_mode),
                value = stringResource(settings.lyricsReadingMode.label),
                onClick = { pickingReadingMode = true },
            )
        }
        item {
            ToggleRow(
                label = stringResource(R.string.settings_waveform_seekbar),
                hint = stringResource(R.string.settings_waveform_seekbar_hint),
                checked = settings.waveformSeekBar,
                onToggle = { viewModel.update { it.copy(waveformSeekBar = !it.waveformSeekBar) } },
            )
        }
        item {
            ToggleRow(
                label = stringResource(R.string.settings_mini_live_lyrics),
                hint = stringResource(R.string.settings_mini_live_lyrics_hint),
                checked = settings.miniLiveLyrics,
                onToggle = { viewModel.update { it.copy(miniLiveLyrics = !it.miniLiveLyrics) } },
            )
        }
        item {
            LinkRow(
                label = stringResource(R.string.settings_language),
                value = currentLanguage.nativeName ?: stringResource(R.string.language_system),
                onClick = { pickingLanguage = true },
            )
        }
        item {
            val shown = HomeSection.entries.size - settings.hiddenHomeSections.size
            LinkRow(
                label = stringResource(R.string.settings_home_screen),
                value =
                    settings.greetingName.takeIf { it.isNotBlank() }
                        ?: stringResource(
                            R.string.settings_home_sections_count,
                            shown,
                            HomeSection.entries.size,
                        ),
                onClick = { customizingHome = true },
            )
        }
        item {
            ToggleRow(
                label = stringResource(R.string.settings_animated_art),
                hint = stringResource(R.string.settings_animated_art_hint),
                checked = settings.animatedArt,
                onToggle = { viewModel.update { it.copy(animatedArt = !it.animatedArt) } },
                info = stringResource(R.string.settings_animated_art_info),
            )
        }
        item {
            ToggleRow(
                label = stringResource(R.string.settings_romanized_lyrics),
                hint = stringResource(R.string.settings_romanized_lyrics_hint),
                checked = settings.romanizedLyrics,
                onToggle = { viewModel.update { it.copy(romanizedLyrics = !it.romanizedLyrics) } },
            )
        }
        item {
            ToggleRow(
                label = stringResource(R.string.settings_singer_colors),
                hint = stringResource(R.string.settings_singer_colors_hint),
                checked = settings.singerColors,
                onToggle = { viewModel.update { it.copy(singerColors = !it.singerColors) } },
            )
        }

        item { About(onOpenLicenses = { onOpen(Destination.Licenses) }) }
    }
}

/** The app's version, who made it, and the open-source licenses. */
@Composable
private fun About(onOpenLicenses: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    val creditUrl = stringResource(R.string.about_credit_url)
    GroupHeading(stringResource(R.string.settings_section_about))
    InfoRow(label = stringResource(R.string.about_version), value = BuildConfig.VERSION_NAME)
    LinkRow(
        label = stringResource(R.string.about_developer),
        value = stringResource(R.string.about_credit_name),
        onClick = { runCatching { uriHandler.openUri(creditUrl) } },
        icon = DmtIcons.ArrowOut,
    )
    LinkRow(
        label = stringResource(R.string.licenses_title),
        value = null,
        onClick = onOpenLicenses,
    )
}
