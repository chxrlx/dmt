package dev.jyotiraditya.dmt.data.repository

import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.jyotiraditya.dmt.data.source.local.KEY_ACCENT
import dev.jyotiraditya.dmt.data.source.local.KEY_ALBUM_MODE
import dev.jyotiraditya.dmt.data.source.local.KEY_AMBIENT_SCENE
import dev.jyotiraditya.dmt.data.source.local.KEY_AMBIENT_SCENE_TINT
import dev.jyotiraditya.dmt.data.source.local.KEY_COMPLETED_ALBUMS
import dev.jyotiraditya.dmt.data.source.local.KEY_COVER_DOUBLE_TAP_SEEK
import dev.jyotiraditya.dmt.data.source.local.KEY_COVER_LONG_PRESS
import dev.jyotiraditya.dmt.data.source.local.KEY_COVER_SWIPE_SKIP
import dev.jyotiraditya.dmt.data.source.local.KEY_DECODER_PREFERENCE
import dev.jyotiraditya.dmt.data.source.local.KEY_GREETING_NAME
import dev.jyotiraditya.dmt.data.source.local.KEY_GREETING_TAGLINE
import dev.jyotiraditya.dmt.data.source.local.KEY_HAPTICS
import dev.jyotiraditya.dmt.data.source.local.KEY_HIDDEN_FOLDERS
import dev.jyotiraditya.dmt.data.source.local.KEY_HIDDEN_HOME_SECTIONS
import dev.jyotiraditya.dmt.data.source.local.KEY_HOME_ORDER
import dev.jyotiraditya.dmt.data.source.local.KEY_LIBRARY_SORT
import dev.jyotiraditya.dmt.data.source.local.KEY_LYRICS_MOTION
import dev.jyotiraditya.dmt.data.source.local.KEY_LYRICS_READING_MODE
import dev.jyotiraditya.dmt.data.source.local.KEY_LYRICS_SOURCE
import dev.jyotiraditya.dmt.data.source.local.KEY_MINI_LIVE_LYRICS
import dev.jyotiraditya.dmt.data.source.local.KEY_MINI_SWIPE_SKIP
import dev.jyotiraditya.dmt.data.source.local.KEY_OUTPUT_PROFILES
import dev.jyotiraditya.dmt.data.source.local.KEY_OUTPUT_PROFILES_AUTO_SAVE
import dev.jyotiraditya.dmt.data.source.local.KEY_OUTPUT_PROFILES_ENABLED
import dev.jyotiraditya.dmt.data.source.local.KEY_PLAYER_LAYOUT
import dev.jyotiraditya.dmt.data.source.local.KEY_PLAYER_STYLE
import dev.jyotiraditya.dmt.data.source.local.KEY_SESSION
import dev.jyotiraditya.dmt.data.source.local.KEY_STAGE_KEEP_SCREEN_ON
import dev.jyotiraditya.dmt.data.source.local.KEY_STAGE_SHOW_CLOCK
import dev.jyotiraditya.dmt.data.source.local.KEY_UI_STYLE
import dev.jyotiraditya.dmt.data.source.local.KEY_VISUALIZER_STYLE
import dev.jyotiraditya.dmt.data.source.local.KEY_WAVEFORM_SEEK_BAR
import dev.jyotiraditya.dmt.data.source.local.decoded
import dev.jyotiraditya.dmt.data.source.local.encode
import dev.jyotiraditya.dmt.domain.model.AccentColor
import dev.jyotiraditya.dmt.domain.model.AlbumCompletion
import dev.jyotiraditya.dmt.domain.model.AmbientScene
import dev.jyotiraditya.dmt.domain.model.AppUiStyle
import dev.jyotiraditya.dmt.domain.model.AudioDecoderPreference
import dev.jyotiraditya.dmt.domain.model.CoverLongPressAction
import dev.jyotiraditya.dmt.domain.model.DmtSettings
import dev.jyotiraditya.dmt.domain.model.HomeSection
import dev.jyotiraditya.dmt.domain.model.LastSession
import dev.jyotiraditya.dmt.domain.model.LibrarySort
import dev.jyotiraditya.dmt.domain.model.LyricsMotionStyle
import dev.jyotiraditya.dmt.domain.model.LyricsReadingMode
import dev.jyotiraditya.dmt.domain.model.LyricsSource
import dev.jyotiraditya.dmt.domain.model.OutputDeviceKind
import dev.jyotiraditya.dmt.domain.model.OutputDeviceProfile
import dev.jyotiraditya.dmt.domain.model.PlayerLayout
import dev.jyotiraditya.dmt.domain.model.PlayerStyle
import dev.jyotiraditya.dmt.domain.model.VisualizerStyle
import dev.jyotiraditya.dmt.domain.model.normalizeHomeOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PreferencesRepositoryTest {

    @Test
    fun `legacy integer accent falls back to default without crashing`() {
        val prefs = preferencesOf(intPreferencesKey("accent") to 2)

        val settings = prefs.toSettings()

        assertEquals(AccentColor.GREEN, settings.accent)
    }

    @Test
    fun `mismatched preference types fall back cleanly to defaults`() {
        val prefs =
            preferencesOf(
                intPreferencesKey("sort") to 1,
                intPreferencesKey("lyrics_source") to 3,
                intPreferencesKey("hidden_folders") to 4,
                stringPreferencesKey("normalize_volume") to "true",
            )

        val settings = prefs.toSettings()

        assertEquals(LibrarySort.TITLE, settings.librarySort)
        assertEquals(LyricsSource.DEFAULT, settings.lyricsSource)
        assertEquals(emptySet<String>(), settings.hiddenFolders)
        assertFalse(settings.normalizeVolume)
    }

    @Test
    fun `valid typed preferences are read accurately`() {
        val prefs =
            preferencesOf(
                KEY_ACCENT to AccentColor.PURPLE.name,
                KEY_LIBRARY_SORT to LibrarySort.ARTIST.name,
                KEY_LYRICS_SOURCE to LyricsSource.LOCAL.name,
                KEY_HIDDEN_FOLDERS to setOf("/music/x"),
            )

        val settings = prefs.toSettings()

        assertEquals(AccentColor.PURPLE, settings.accent)
        assertEquals(LibrarySort.ARTIST, settings.librarySort)
        assertEquals(LyricsSource.LOCAL, settings.lyricsSource)
        assertEquals(setOf("/music/x"), settings.hiddenFolders)
    }

    @Test
    fun `decoded returns null when key holds non-string value`() {
        val prefs = preferencesOf(intPreferencesKey("session") to 1)

        assertNull(prefs.decoded<LastSession>(KEY_SESSION))
    }

    @Test
    fun `overwriting legacy integer accent persists new string accent`() {
        val legacy = preferencesOf(intPreferencesKey("accent") to 2)
        val updated =
            legacy.toMutablePreferences().apply {
                this[KEY_ACCENT] = AccentColor.BLUE.name
            }

        assertEquals(AccentColor.BLUE, updated.toSettings().accent)
    }

    @Test
    fun `normalizeHomeOrder preserves order deduplicates and appends missing sections`() {
        val normalized =
            normalizeHomeOrder(
                listOf(HomeSection.NOT_HEARD, HomeSection.ARTISTS, HomeSection.NOT_HEARD),
            )

        assertEquals(
            listOf(
                HomeSection.NOT_HEARD,
                HomeSection.ARTISTS,
                HomeSection.ON_REPEAT,
                HomeSection.MOST_PLAYED,
            ),
            normalized,
        )
    }

    @Test
    fun `home customization ignores unknown section names and mismatched types`() {
        val prefs =
            preferencesOf(
                intPreferencesKey("greeting_name") to 7,
                KEY_HOME_ORDER to "ARTISTS,UNKNOWN_SECTION,ON_REPEAT",
                KEY_HIDDEN_HOME_SECTIONS to setOf("NOT_HEARD", "BOGUS"),
            )

        val settings = prefs.toSettings()

        assertEquals("", settings.greetingName)
        assertEquals("", settings.greetingTagline)
        assertEquals(
            listOf(
                HomeSection.ARTISTS,
                HomeSection.ON_REPEAT,
                HomeSection.MOST_PLAYED,
                HomeSection.NOT_HEARD,
            ),
            settings.homeOrder,
        )
        assertEquals(setOf(HomeSection.NOT_HEARD), settings.hiddenHomeSections)
    }

    @Test
    fun `write and toSettings round-trip trims signature and preserves sections`() {
        val written =
            preferencesOf().toMutablePreferences().apply {
                write(
                    DmtSettings(
                        greetingName = "  Carlos  ",
                        greetingTagline = "  Modo noche  ",
                        homeOrder = listOf(HomeSection.MOST_PLAYED, HomeSection.ON_REPEAT),
                        hiddenHomeSections = setOf(HomeSection.NOT_HEARD),
                    ),
                )
            }

        assertEquals("Carlos", written[KEY_GREETING_NAME])
        assertEquals("Modo noche", written[KEY_GREETING_TAGLINE])

        val restored = written.toSettings()
        assertEquals("Carlos", restored.greetingName)
        assertEquals("Modo noche", restored.greetingTagline)
        assertEquals(
            listOf(
                HomeSection.MOST_PLAYED,
                HomeSection.ON_REPEAT,
                HomeSection.ARTISTS,
                HomeSection.NOT_HEARD,
            ),
            restored.homeOrder,
        )
        assertEquals(setOf(HomeSection.NOT_HEARD), restored.hiddenHomeSections)
    }

    @Test
    fun `gesture and haptics preferences round-trip and handle mismatched types`() {
        val defaults = preferencesOf().toSettings()
        assertEquals(true, defaults.hapticsEnabled)
        assertEquals(true, defaults.coverSwipeSkip)
        assertEquals(true, defaults.coverDoubleTapSeek)
        assertEquals(CoverLongPressAction.LYRICS, defaults.coverLongPress)

        val written =
            preferencesOf().toMutablePreferences().apply {
                write(
                    DmtSettings(
                        hapticsEnabled = false,
                        coverSwipeSkip = false,
                        coverDoubleTapSeek = false,
                        coverLongPress = CoverLongPressAction.DETAILS,
                    ),
                )
            }
        assertEquals(false, written[KEY_HAPTICS])
        assertEquals(false, written[KEY_COVER_SWIPE_SKIP])
        assertEquals(false, written[KEY_COVER_DOUBLE_TAP_SEEK])
        assertEquals(CoverLongPressAction.DETAILS.name, written[KEY_COVER_LONG_PRESS])

        val restored = written.toSettings()
        assertFalse(restored.hapticsEnabled)
        assertFalse(restored.coverSwipeSkip)
        assertFalse(restored.coverDoubleTapSeek)
        assertEquals(CoverLongPressAction.DETAILS, restored.coverLongPress)

        val malformed =
            preferencesOf(
                stringPreferencesKey("haptics_enabled") to "yes",
                intPreferencesKey("cover_long_press") to 3,
            ).toSettings()
        assertEquals(true, malformed.hapticsEnabled)
        assertEquals(CoverLongPressAction.LYRICS, malformed.coverLongPress)
    }

    @Test
    fun `player style round-trips and falls back cleanly on unknown or wrong-type keys`() {
        assertEquals(PlayerStyle.CLASSIC, preferencesOf().toSettings().playerStyle)

        PlayerStyle.entries.forEach { style ->
            val written =
                preferencesOf().toMutablePreferences().apply {
                    write(DmtSettings(playerStyle = style))
                }
            assertEquals(style.name, written[KEY_PLAYER_STYLE])
            assertEquals(style, written.toSettings().playerStyle)
        }

        val unknown = preferencesOf(KEY_PLAYER_STYLE to "CASSETTE").toSettings()
        assertEquals(PlayerStyle.CLASSIC, unknown.playerStyle)

        val wrongType = preferencesOf(intPreferencesKey("player_style") to 2).toSettings()
        assertEquals(PlayerStyle.CLASSIC, wrongType.playerStyle)
    }

    @Test
    fun `ambient scene round-trips and falls back cleanly on unknown or wrong-type keys`() {
        assertEquals(AmbientScene.NONE, preferencesOf().toSettings().ambientScene)

        AmbientScene.entries.forEach { scene ->
            val written =
                preferencesOf().toMutablePreferences().apply {
                    write(DmtSettings(ambientScene = scene))
                }
            assertEquals(scene.name, written[KEY_AMBIENT_SCENE])
            assertEquals(scene, written.toSettings().ambientScene)
        }

        val unknown = preferencesOf(KEY_AMBIENT_SCENE to "BLIZZARD").toSettings()
        assertEquals(AmbientScene.NONE, unknown.ambientScene)

        val wrongType = preferencesOf(intPreferencesKey("ambient_scene") to 1).toSettings()
        assertEquals(AmbientScene.NONE, wrongType.ambientScene)
    }

    @Test
    fun `ambient scene tint defaults to true, round-trips false and falls back cleanly on wrong type`() {
        assertTrue(preferencesOf().toSettings().ambientSceneTint)

        val disabled =
            preferencesOf().toMutablePreferences().apply {
                write(DmtSettings(ambientSceneTint = false))
            }
        assertEquals(false, disabled[KEY_AMBIENT_SCENE_TINT])
        assertFalse(disabled.toSettings().ambientSceneTint)

        val wrongType = preferencesOf(stringPreferencesKey("ambient_scene_tint") to "false").toSettings()
        assertTrue(wrongType.ambientSceneTint)
    }

    @Test
    fun `waveform seek bar round-trips and defaults to true on missing or malformed key`() {
        assertEquals(true, preferencesOf().toSettings().waveformSeekBar)

        val disabled =
            preferencesOf().toMutablePreferences().apply {
                write(DmtSettings(waveformSeekBar = false))
            }
        assertEquals(false, disabled[KEY_WAVEFORM_SEEK_BAR])
        assertFalse(disabled.toSettings().waveformSeekBar)

        val malformed = preferencesOf(stringPreferencesKey("waveform_seek_bar") to "no").toSettings()
        assertEquals(true, malformed.waveformSeekBar)
    }

    @Test
    fun `album mode and completed albums round-trip and survive malformed types`() {
        assertFalse(preferencesOf().toSettings().albumMode)

        val enabled =
            preferencesOf().toMutablePreferences().apply {
                write(DmtSettings(albumMode = true))
            }
        assertEquals(true, enabled[KEY_ALBUM_MODE])
        assertEquals(true, enabled.toSettings().albumMode)

        val malformedMode = preferencesOf(stringPreferencesKey("album_mode") to "yes").toSettings()
        assertFalse(malformedMode.albumMode)

        val withCompletions =
            preferencesOf().toMutablePreferences().apply {
                encode(
                    KEY_COMPLETED_ALBUMS,
                    mapOf(
                        "a1" to
                            AlbumCompletion(
                                albumId = "a1",
                                albumName = "Kind of Blue",
                                artistName = "Miles Davis",
                                count = 2,
                                lastCompletedAtMs = 999L,
                            ),
                    ),
                )
            }
        val restored = withCompletions.completedAlbums()
        assertEquals(1, restored.size)
        assertEquals(2, restored["a1"]?.count)

        val malformedCompleted =
            preferencesOf(intPreferencesKey("completed_albums") to 42).completedAlbums()
        assertEquals(emptyMap<String, AlbumCompletion>(), malformedCompleted)
    }

    @Test
    fun `output profile settings and saved profiles round-trip and survive malformed types`() {
        val defaults = preferencesOf().toSettings()
        assertEquals(true, defaults.outputProfilesEnabled)
        assertEquals(true, defaults.outputProfilesAutoSave)

        val disabled =
            preferencesOf().toMutablePreferences().apply {
                write(DmtSettings(outputProfilesEnabled = false, outputProfilesAutoSave = false))
            }
        assertEquals(false, disabled[KEY_OUTPUT_PROFILES_ENABLED])
        assertEquals(false, disabled[KEY_OUTPUT_PROFILES_AUTO_SAVE])
        assertFalse(disabled.toSettings().outputProfilesEnabled)
        assertFalse(disabled.toSettings().outputProfilesAutoSave)

        val malformedFlags =
            preferencesOf(
                stringPreferencesKey("output_profiles_enabled") to "yes",
                intPreferencesKey("output_profiles_auto_save") to 0,
            ).toSettings()
        assertEquals(true, malformedFlags.outputProfilesEnabled)
        assertEquals(true, malformedFlags.outputProfilesAutoSave)

        val storedProfiles =
            preferencesOf().toMutablePreferences().apply {
                encode(
                    KEY_OUTPUT_PROFILES,
                    mapOf(
                        "bt:xm5" to
                            OutputDeviceProfile(
                                deviceId = "bt:xm5",
                                deviceName = "XM5",
                                kind = OutputDeviceKind.BLUETOOTH,
                                normalizeVolume = true,
                                speed = 1.25f,
                                keepPitch = false,
                                updatedAtMs = 456L,
                            ),
                    ),
                )
            }
        val restoredProfiles = storedProfiles.outputProfiles()
        assertEquals(1, restoredProfiles.size)
        assertEquals(1.25f, restoredProfiles["bt:xm5"]!!.speed, 0.001f)
        assertEquals(false, restoredProfiles["bt:xm5"]!!.keepPitch)

        val malformedProfiles =
            preferencesOf(intPreferencesKey("output_profiles") to 9).outputProfiles()
        assertEquals(emptyMap<String, OutputDeviceProfile>(), malformedProfiles)
    }

    @Test
    fun `decoder preference defaults to SYSTEM_FIRST, round-trips entries and ignores malformed values`() {
        assertEquals(AudioDecoderPreference.SYSTEM_FIRST, preferencesOf().toSettings().decoderPreference)

        val bundled =
            preferencesOf().toMutablePreferences().apply {
                write(DmtSettings(decoderPreference = AudioDecoderPreference.BUNDLED_FIRST))
            }
        assertEquals("BUNDLED_FIRST", bundled[KEY_DECODER_PREFERENCE])
        assertEquals(AudioDecoderPreference.BUNDLED_FIRST, bundled.toSettings().decoderPreference)

        val systemOnly =
            preferencesOf().toMutablePreferences().apply {
                write(DmtSettings(decoderPreference = AudioDecoderPreference.SYSTEM_ONLY))
            }
        assertEquals(AudioDecoderPreference.SYSTEM_ONLY, systemOnly.toSettings().decoderPreference)

        val malformedString =
            preferencesOf(stringPreferencesKey("decoder_preference") to "UNKNOWN").toSettings()
        assertEquals(AudioDecoderPreference.SYSTEM_FIRST, malformedString.decoderPreference)

        val malformedType =
            preferencesOf(intPreferencesKey("decoder_preference") to 3).toSettings()
        assertEquals(AudioDecoderPreference.SYSTEM_FIRST, malformedType.decoderPreference)
    }

    @Test
    fun `ui style defaults to EDITORIAL, round-trips entries and ignores malformed values`() {
        assertEquals(AppUiStyle.EDITORIAL, preferencesOf().toSettings().uiStyle)

        val classic =
            preferencesOf().toMutablePreferences().apply {
                write(DmtSettings(uiStyle = AppUiStyle.CLASSIC))
            }
        assertEquals("CLASSIC", classic[KEY_UI_STYLE])
        assertEquals(AppUiStyle.CLASSIC, classic.toSettings().uiStyle)

        val malformedString =
            preferencesOf(stringPreferencesKey("ui_style") to "FUTURE").toSettings()
        assertEquals(AppUiStyle.EDITORIAL, malformedString.uiStyle)

        val malformedType =
            preferencesOf(intPreferencesKey("ui_style") to 7).toSettings()
        assertEquals(AppUiStyle.EDITORIAL, malformedType.uiStyle)
    }

    @Test
    fun `player layout defaults to MODULAR, round-trips entries and ignores malformed values`() {
        assertEquals(PlayerLayout.MODULAR, preferencesOf().toSettings().playerLayout)

        val tabs =
            preferencesOf().toMutablePreferences().apply {
                write(DmtSettings(playerLayout = PlayerLayout.TABS))
            }
        assertEquals("TABS", tabs[KEY_PLAYER_LAYOUT])
        assertEquals(PlayerLayout.TABS, tabs.toSettings().playerLayout)

        val morphing =
            preferencesOf().toMutablePreferences().apply {
                write(DmtSettings(playerLayout = PlayerLayout.MORPHING))
            }
        assertEquals("MORPHING", morphing[KEY_PLAYER_LAYOUT])
        assertEquals(PlayerLayout.MORPHING, morphing.toSettings().playerLayout)

        val liveLyrics =
            preferencesOf().toMutablePreferences().apply {
                write(DmtSettings(playerLayout = PlayerLayout.LIVE_LYRICS))
            }
        assertEquals("LIVE_LYRICS", liveLyrics[KEY_PLAYER_LAYOUT])
        assertEquals(PlayerLayout.LIVE_LYRICS, liveLyrics.toSettings().playerLayout)

        val modular =
            preferencesOf().toMutablePreferences().apply {
                write(DmtSettings(playerLayout = PlayerLayout.MODULAR))
            }
        assertEquals("MODULAR", modular[KEY_PLAYER_LAYOUT])
        assertEquals(PlayerLayout.MODULAR, modular.toSettings().playerLayout)

        val malformedString =
            preferencesOf(stringPreferencesKey("player_layout") to "UNKNOWN").toSettings()
        assertEquals(PlayerLayout.MODULAR, malformedString.playerLayout)

        val malformedType =
            preferencesOf(intPreferencesKey("player_layout") to 5).toSettings()
        assertEquals(PlayerLayout.MODULAR, malformedType.playerLayout)
    }

    @Test
    fun `lyrics motion defaults to KINETIC_BOUNCE, round-trips all styles and ignores malformed values`() {
        assertEquals(LyricsMotionStyle.KINETIC_BOUNCE, preferencesOf().toSettings().lyricsMotion)

        for (style in LyricsMotionStyle.entries) {
            val saved =
                preferencesOf().toMutablePreferences().apply {
                    write(DmtSettings(lyricsMotion = style))
                }
            assertEquals(style.name, saved[KEY_LYRICS_MOTION])
            assertEquals(style, saved.toSettings().lyricsMotion)
        }

        val malformedString =
            preferencesOf(stringPreferencesKey("lyrics_motion") to "UNKNOWN").toSettings()
        assertEquals(LyricsMotionStyle.KINETIC_BOUNCE, malformedString.lyricsMotion)

        val malformedType =
            preferencesOf(intPreferencesKey("lyrics_motion") to 9).toSettings()
        assertEquals(LyricsMotionStyle.KINETIC_BOUNCE, malformedType.lyricsMotion)
    }

    @Test
    fun `mini player gestures and live lyrics default true, round-trip false and ignore malformed types`() {
        val defaults = preferencesOf().toSettings()
        assertTrue(defaults.miniSwipeSkip)
        assertTrue(defaults.miniLiveLyrics)

        val disabled =
            preferencesOf().toMutablePreferences().apply {
                write(DmtSettings(miniSwipeSkip = false, miniLiveLyrics = false))
            }
        assertEquals(false, disabled[KEY_MINI_SWIPE_SKIP])
        assertEquals(false, disabled[KEY_MINI_LIVE_LYRICS])
        val decoded = disabled.toSettings()
        assertFalse(decoded.miniSwipeSkip)
        assertFalse(decoded.miniLiveLyrics)

        val malformed =
            preferencesOf(
                stringPreferencesKey("mini_swipe_skip") to "false",
                intPreferencesKey("mini_live_lyrics") to 0,
            ).toSettings()
        assertTrue(malformed.miniSwipeSkip)
        assertTrue(malformed.miniLiveLyrics)
    }

    @Test
    fun `visualizer style defaults to AUTO, round-trips all entries and ignores malformed values`() {
        assertEquals(VisualizerStyle.AUTO, preferencesOf().toSettings().visualizerStyle)

        for (style in VisualizerStyle.entries) {
            val saved =
                preferencesOf().toMutablePreferences().apply {
                    write(DmtSettings(visualizerStyle = style))
                }
            assertEquals(style.name, saved[KEY_VISUALIZER_STYLE])
            assertEquals(style, saved.toSettings().visualizerStyle)
        }

        val malformedString =
            preferencesOf(stringPreferencesKey("visualizer_style") to "PRISM").toSettings()
        assertEquals(VisualizerStyle.AUTO, malformedString.visualizerStyle)

        val malformedType =
            preferencesOf(intPreferencesKey("visualizer_style") to 4).toSettings()
        assertEquals(VisualizerStyle.AUTO, malformedType.visualizerStyle)
    }

    @Test
    fun `stage mode settings default true, round-trip false and ignore malformed types`() {
        val defaults = preferencesOf().toSettings()
        assertTrue(defaults.stageKeepScreenOn)
        assertTrue(defaults.stageShowClock)

        val disabled =
            preferencesOf().toMutablePreferences().apply {
                write(DmtSettings(stageKeepScreenOn = false, stageShowClock = false))
            }
        assertEquals(false, disabled[KEY_STAGE_KEEP_SCREEN_ON])
        assertEquals(false, disabled[KEY_STAGE_SHOW_CLOCK])
        val decoded = disabled.toSettings()
        assertFalse(decoded.stageKeepScreenOn)
        assertFalse(decoded.stageShowClock)

        val malformed =
            preferencesOf(
                stringPreferencesKey("stage_keep_screen_on") to "false",
                intPreferencesKey("stage_show_clock") to 0,
            ).toSettings()
        assertTrue(malformed.stageKeepScreenOn)
        assertTrue(malformed.stageShowClock)
    }

    @Test
    fun `lyrics reading mode defaults to BILINGUAL, round-trips all modes and ignores malformed values`() {
        assertEquals(LyricsReadingMode.BILINGUAL, preferencesOf().toSettings().lyricsReadingMode)

        for (mode in LyricsReadingMode.entries) {
            val saved =
                preferencesOf().toMutablePreferences().apply {
                    write(DmtSettings(lyricsReadingMode = mode))
                }
            assertEquals(mode.name, saved[KEY_LYRICS_READING_MODE])
            assertEquals(mode, saved.toSettings().lyricsReadingMode)
        }

        val malformedString =
            preferencesOf(stringPreferencesKey("lyrics_reading_mode") to "UNKNOWN").toSettings()
        assertEquals(LyricsReadingMode.BILINGUAL, malformedString.lyricsReadingMode)

        val malformedType =
            preferencesOf(intPreferencesKey("lyrics_reading_mode") to 5).toSettings()
        assertEquals(LyricsReadingMode.BILINGUAL, malformedType.lyricsReadingMode)
    }
}
