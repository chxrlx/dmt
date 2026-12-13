package dev.jyotiraditya.dmt.data.repository

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.jyotiraditya.dmt.data.source.local.KEY_ACCENT
import dev.jyotiraditya.dmt.data.source.local.KEY_ACTIVE_SOURCE
import dev.jyotiraditya.dmt.data.source.local.KEY_ALBUM_MODE
import dev.jyotiraditya.dmt.data.source.local.KEY_AMBIENT_SCENE
import dev.jyotiraditya.dmt.data.source.local.KEY_AMBIENT_SCENE_TINT
import dev.jyotiraditya.dmt.data.source.local.KEY_ANIMATED_ART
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
import dev.jyotiraditya.dmt.data.source.local.KEY_JELLYFIN_DEVICE_ID
import dev.jyotiraditya.dmt.data.source.local.KEY_KEEP_PITCH
import dev.jyotiraditya.dmt.data.source.local.KEY_LAST_SCAN_AT
import dev.jyotiraditya.dmt.data.source.local.KEY_LAST_SCAN_TRACKS
import dev.jyotiraditya.dmt.data.source.local.KEY_LIBRARY_GENERATION
import dev.jyotiraditya.dmt.data.source.local.KEY_LIBRARY_SORT
import dev.jyotiraditya.dmt.data.source.local.KEY_LYRICS_MOTION
import dev.jyotiraditya.dmt.data.source.local.KEY_LYRICS_READING_MODE
import dev.jyotiraditya.dmt.data.source.local.KEY_LYRICS_SOURCE
import dev.jyotiraditya.dmt.data.source.local.KEY_MINI_LIVE_LYRICS
import dev.jyotiraditya.dmt.data.source.local.KEY_MINI_SWIPE_SKIP
import dev.jyotiraditya.dmt.data.source.local.KEY_NORMALIZE
import dev.jyotiraditya.dmt.data.source.local.KEY_OUTPUT_PROFILES
import dev.jyotiraditya.dmt.data.source.local.KEY_OUTPUT_PROFILES_AUTO_SAVE
import dev.jyotiraditya.dmt.data.source.local.KEY_OUTPUT_PROFILES_ENABLED
import dev.jyotiraditya.dmt.data.source.local.KEY_PLAY_COUNTS
import dev.jyotiraditya.dmt.data.source.local.KEY_ROMANIZED_LYRICS
import dev.jyotiraditya.dmt.data.source.local.KEY_PLAYER_LAYOUT
import dev.jyotiraditya.dmt.data.source.local.KEY_PLAYER_STYLE
import dev.jyotiraditya.dmt.data.source.local.KEY_SESSION
import dev.jyotiraditya.dmt.data.source.local.KEY_SETUP_DONE
import dev.jyotiraditya.dmt.data.source.local.KEY_SINGER_COLORS
import dev.jyotiraditya.dmt.data.source.local.KEY_SLEEP_CUSTOM_MINUTES
import dev.jyotiraditya.dmt.data.source.local.KEY_SLEEP_FINISH_SONG
import dev.jyotiraditya.dmt.data.source.local.KEY_SOURCES
import dev.jyotiraditya.dmt.data.source.local.KEY_SPEED
import dev.jyotiraditya.dmt.data.source.local.KEY_STAGE_KEEP_SCREEN_ON
import dev.jyotiraditya.dmt.data.source.local.KEY_STAGE_SHOW_CLOCK
import dev.jyotiraditya.dmt.data.source.local.KEY_STAT_TOTAL
import dev.jyotiraditya.dmt.data.source.local.KEY_STOP_ON_DISMISS
import dev.jyotiraditya.dmt.data.source.local.KEY_UI_STYLE
import dev.jyotiraditya.dmt.data.source.local.KEY_VISUALIZER_STYLE
import dev.jyotiraditya.dmt.data.source.local.KEY_WAVEFORM_SEEK_BAR
import dev.jyotiraditya.dmt.data.source.local.decoded
import dev.jyotiraditya.dmt.data.source.local.dmtStore
import dev.jyotiraditya.dmt.data.source.local.encode
import dev.jyotiraditya.dmt.data.source.local.encodeSources
import dev.jyotiraditya.dmt.data.source.local.safeGet
import dev.jyotiraditya.dmt.data.source.local.safeGetStringSet
import dev.jyotiraditya.dmt.data.source.local.toSources
import dev.jyotiraditya.dmt.di.ApplicationScope
import dev.jyotiraditya.dmt.domain.model.AccentColor
import dev.jyotiraditya.dmt.domain.model.AlbumCompletion
import dev.jyotiraditya.dmt.domain.model.AmbientScene
import dev.jyotiraditya.dmt.domain.model.AppUiStyle
import dev.jyotiraditya.dmt.domain.model.AudioDecoderPreference
import dev.jyotiraditya.dmt.domain.model.CoverLongPressAction
import dev.jyotiraditya.dmt.domain.model.DmtSettings
import dev.jyotiraditya.dmt.domain.model.DmtStats
import dev.jyotiraditya.dmt.domain.model.HomeSection
import dev.jyotiraditya.dmt.domain.model.LastSession
import dev.jyotiraditya.dmt.domain.model.LibraryScan
import dev.jyotiraditya.dmt.domain.model.LibrarySort
import dev.jyotiraditya.dmt.domain.model.LyricsMotionStyle
import dev.jyotiraditya.dmt.domain.model.LyricsReadingMode
import dev.jyotiraditya.dmt.domain.model.LyricsSource
import dev.jyotiraditya.dmt.domain.model.OutputAudioPrefs
import dev.jyotiraditya.dmt.domain.model.OutputDeviceProfile
import dev.jyotiraditya.dmt.domain.model.PlayerLayout
import dev.jyotiraditya.dmt.domain.model.PlayerStyle
import dev.jyotiraditya.dmt.domain.model.VisualizerStyle
import dev.jyotiraditya.dmt.domain.model.mergeAlbumCompletion
import dev.jyotiraditya.dmt.domain.model.normalizeHomeOrder
import dev.jyotiraditya.dmt.domain.model.steppedSpeed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.uuid.Uuid

private const val COUNTED_LISTEN_MS = 30_000L

@Singleton
class PreferencesRepository
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    @ApplicationScope scope: CoroutineScope,
) {

    val settings: Flow<DmtSettings> =
        context.dmtStore.data.map { it.toSettings() }.distinctUntilChanged()

    /** The settings as last read from storage, or null before the first read. */
    val loadedSettings: StateFlow<DmtSettings?> =
        settings.stateIn(scope, SharingStarted.Eagerly, null)

    suspend fun save(settings: DmtSettings) {
        context.dmtStore.edit { it.write(settings) }
    }

    /** Changes the saved settings with [transform], reading and writing them in one step. */
    suspend fun update(transform: (DmtSettings) -> DmtSettings) {
        context.dmtStore.edit { it.write(transform(it.toSettings())) }
    }

    suspend fun savedSpeed(): Float = context.dmtStore.data.first().safeGet(KEY_SPEED) ?: 1f

    suspend fun saveSpeed(speed: Float) {
        context.dmtStore.edit { it[KEY_SPEED] = speed }
    }

    val speed: Flow<Float> =
        context.dmtStore.data
            .map { steppedSpeed(it.safeGet(KEY_SPEED) ?: 1f) }
            .distinctUntilChanged()

    val outputProfiles: StateFlow<Map<String, OutputDeviceProfile>> =
        context.dmtStore.data
            .map { it.outputProfiles() }
            .distinctUntilChanged()
            .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    suspend fun readOutputProfiles(): Map<String, OutputDeviceProfile> =
        context.dmtStore.data.first().outputProfiles()

    suspend fun saveOutputProfiles(profiles: Map<String, OutputDeviceProfile>) {
        context.dmtStore.edit { it.encode(KEY_OUTPUT_PROFILES, profiles) }
    }

    suspend fun saveOutputProfile(profile: OutputDeviceProfile) {
        context.dmtStore.edit { prefs ->
            prefs.encode(KEY_OUTPUT_PROFILES, prefs.outputProfiles() + (profile.deviceId to profile))
        }
    }

    suspend fun deleteOutputProfile(deviceId: String) {
        context.dmtStore.edit { prefs ->
            prefs.encode(KEY_OUTPUT_PROFILES, prefs.outputProfiles() - deviceId)
        }
    }

    suspend fun applyOutputPrefs(prefs: OutputAudioPrefs) {
        context.dmtStore.edit { store ->
            store[KEY_NORMALIZE] = prefs.normalizeVolume
            store[KEY_KEEP_PITCH] = prefs.keepPitch
            store[KEY_SPEED] = steppedSpeed(prefs.speed)
        }
    }

    /** This install's id, created on first use. */
    suspend fun installId(): String {
        val prefs =
            context.dmtStore.edit {
                if (it.safeGet(KEY_JELLYFIN_DEVICE_ID) == null) {
                    it[KEY_JELLYFIN_DEVICE_ID] = Uuid.random().toHexString()
                }
            }
        return checkNotNull(prefs.safeGet(KEY_JELLYFIN_DEVICE_ID))
    }

    suspend fun lastSession(): LastSession? =
        context.dmtStore.data.first().decoded<LastSession>(KEY_SESSION)?.takeIf {
            it.queueIds.isNotEmpty()
        }

    suspend fun saveSession(session: LastSession) {
        context.dmtStore.edit { it.encode(KEY_SESSION, session) }
    }

    suspend fun libraryGeneration(): Long =
        context.dmtStore.data.first().safeGet(KEY_LIBRARY_GENERATION) ?: -1L

    suspend fun setLibraryGeneration(generation: Long) {
        context.dmtStore.edit { prefs -> prefs[KEY_LIBRARY_GENERATION] = generation }
    }

    /** When the library was last scanned and how many tracks it held, or null before any scan. */
    suspend fun lastScan(): LibraryScan? {
        val prefs = context.dmtStore.data.first()
        val at = prefs.safeGet(KEY_LAST_SCAN_AT) ?: return null
        return LibraryScan(atMs = at, tracks = prefs.safeGet(KEY_LAST_SCAN_TRACKS) ?: 0)
    }

    suspend fun saveLastScan(scan: LibraryScan) {
        context.dmtStore.edit { prefs ->
            prefs[KEY_LAST_SCAN_AT] = scan.atMs
            prefs[KEY_LAST_SCAN_TRACKS] = scan.tracks
        }
    }

    suspend fun recordPlayback(playedMs: Long, trackId: Long?) {
        context.dmtStore.edit { prefs ->
            prefs[KEY_STAT_TOTAL] = (prefs.safeGet(KEY_STAT_TOTAL) ?: 0L) + playedMs
            if (playedMs >= COUNTED_LISTEN_MS && trackId != null) {
                val counts = prefs.playCounts()
                prefs.encode(KEY_PLAY_COUNTS, counts + (trackId to (counts[trackId] ?: 0) + 1))
            }
        }
    }

    suspend fun recordAlbumCompleted(
        albumId: String,
        albumName: String,
        artistName: String,
        completedAtMs: Long = System.currentTimeMillis(),
    ) {
        context.dmtStore.edit { prefs ->
            val updated =
                mergeAlbumCompletion(
                    existing = prefs.completedAlbums(),
                    albumId = albumId,
                    albumName = albumName,
                    artistName = artistName,
                    completedAtMs = completedAtMs,
                )
            prefs.encode(KEY_COMPLETED_ALBUMS, updated)
        }
    }

    val stats: StateFlow<DmtStats> =
        context.dmtStore.data
            .map { prefs ->
                DmtStats(
                    totalMs = prefs.safeGet(KEY_STAT_TOTAL) ?: 0L,
                    counts = prefs.playCounts(),
                    completedAlbums = prefs.completedAlbums(),
                )
            }
            .distinctUntilChanged()
            .stateIn(scope, SharingStarted.Eagerly, DmtStats())
}

internal fun Preferences.toSettings(): DmtSettings = DmtSettings(
    accent = safeGet(KEY_ACCENT).toEnum(AccentColor.GREEN),
    normalizeVolume = safeGet(KEY_NORMALIZE) ?: false,
    romanizedLyrics = safeGet(KEY_ROMANIZED_LYRICS) ?: false,
    singerColors = safeGet(KEY_SINGER_COLORS) ?: true,
    animatedArt = safeGet(KEY_ANIMATED_ART) ?: false,
    // Online sources are picked per track and never saved.
    lyricsSource =
        safeGet(KEY_LYRICS_SOURCE).toEnum(LyricsSource.DEFAULT).takeIf { !it.online }
            ?: LyricsSource.DEFAULT,
    stopOnDismiss = safeGet(KEY_STOP_ON_DISMISS) ?: false,
    sleepCustomMinutes = safeGet(KEY_SLEEP_CUSTOM_MINUTES) ?: 20,
    sleepFinishSong = safeGet(KEY_SLEEP_FINISH_SONG) ?: true,
    keepPitch = safeGet(KEY_KEEP_PITCH) ?: true,
    setupDone = safeGet(KEY_SETUP_DONE) ?: false,
    hiddenFolders = safeGetStringSet(KEY_HIDDEN_FOLDERS) ?: emptySet(),
    librarySort = safeGet(KEY_LIBRARY_SORT).toEnum(LibrarySort.TITLE),
    sources = safeGet(KEY_SOURCES)?.toSources().orEmpty(),
    activeSource = safeGet(KEY_ACTIVE_SOURCE),
    greetingName = safeGet(KEY_GREETING_NAME).orEmpty(),
    greetingTagline = safeGet(KEY_GREETING_TAGLINE).orEmpty(),
    homeOrder = safeGet(KEY_HOME_ORDER).toHomeOrder(),
    hiddenHomeSections =
        safeGetStringSet(KEY_HIDDEN_HOME_SECTIONS)
            ?.mapNotNull { name -> HomeSection.entries.firstOrNull { it.name == name } }
            ?.toSet()
            .orEmpty(),
    hapticsEnabled = safeGet(KEY_HAPTICS) ?: true,
    coverSwipeSkip = safeGet(KEY_COVER_SWIPE_SKIP) ?: true,
    coverDoubleTapSeek = safeGet(KEY_COVER_DOUBLE_TAP_SEEK) ?: true,
    coverLongPress = safeGet(KEY_COVER_LONG_PRESS).toEnum(CoverLongPressAction.LYRICS),
    playerStyle = safeGet(KEY_PLAYER_STYLE).toEnum(PlayerStyle.CLASSIC),
    ambientScene = safeGet(KEY_AMBIENT_SCENE).toEnum(AmbientScene.NONE),
    ambientSceneTint = safeGet(KEY_AMBIENT_SCENE_TINT) ?: true,
    visualizerStyle = safeGet(KEY_VISUALIZER_STYLE).toEnum(VisualizerStyle.AUTO),
    waveformSeekBar = safeGet(KEY_WAVEFORM_SEEK_BAR) ?: true,
    albumMode = safeGet(KEY_ALBUM_MODE) ?: false,
    outputProfilesEnabled = safeGet(KEY_OUTPUT_PROFILES_ENABLED) ?: true,
    outputProfilesAutoSave = safeGet(KEY_OUTPUT_PROFILES_AUTO_SAVE) ?: true,
    decoderPreference = safeGet(KEY_DECODER_PREFERENCE).toEnum(AudioDecoderPreference.SYSTEM_FIRST),
    uiStyle = safeGet(KEY_UI_STYLE).toEnum(AppUiStyle.EDITORIAL),
    playerLayout = safeGet(KEY_PLAYER_LAYOUT).toEnum(PlayerLayout.MODULAR),
    lyricsMotion = safeGet(KEY_LYRICS_MOTION).toEnum(LyricsMotionStyle.KINETIC_BOUNCE),
    lyricsReadingMode = safeGet(KEY_LYRICS_READING_MODE).toEnum(LyricsReadingMode.BILINGUAL),
    miniSwipeSkip = safeGet(KEY_MINI_SWIPE_SKIP) ?: true,
    miniLiveLyrics = safeGet(KEY_MINI_LIVE_LYRICS) ?: true,
    stageKeepScreenOn = safeGet(KEY_STAGE_KEEP_SCREEN_ON) ?: true,
    stageShowClock = safeGet(KEY_STAGE_SHOW_CLOCK) ?: true,
)

internal fun MutablePreferences.write(settings: DmtSettings) {
    this[KEY_ACCENT] = settings.accent.name
    this[KEY_NORMALIZE] = settings.normalizeVolume
    this[KEY_ROMANIZED_LYRICS] = settings.romanizedLyrics
    this[KEY_SINGER_COLORS] = settings.singerColors
    this[KEY_ANIMATED_ART] = settings.animatedArt
    this[KEY_LYRICS_SOURCE] = settings.lyricsSource.name
    this[KEY_STOP_ON_DISMISS] = settings.stopOnDismiss
    this[KEY_SLEEP_CUSTOM_MINUTES] = settings.sleepCustomMinutes
    this[KEY_SLEEP_FINISH_SONG] = settings.sleepFinishSong
    this[KEY_KEEP_PITCH] = settings.keepPitch
    this[KEY_SETUP_DONE] = settings.setupDone
    this[KEY_HIDDEN_FOLDERS] = settings.hiddenFolders
    this[KEY_LIBRARY_SORT] = settings.librarySort.name
    this[KEY_SOURCES] = settings.sources.encodeSources()
    putOrRemove(KEY_ACTIVE_SOURCE, settings.activeSource)
    putOrRemove(KEY_GREETING_NAME, settings.greetingName.trim().takeIf { it.isNotEmpty() })
    putOrRemove(KEY_GREETING_TAGLINE, settings.greetingTagline.trim().takeIf { it.isNotEmpty() })
    this[KEY_HOME_ORDER] = normalizeHomeOrder(settings.homeOrder).joinToString(",") { it.name }
    this[KEY_HIDDEN_HOME_SECTIONS] = settings.hiddenHomeSections.mapTo(mutableSetOf()) { it.name }
    this[KEY_HAPTICS] = settings.hapticsEnabled
    this[KEY_COVER_SWIPE_SKIP] = settings.coverSwipeSkip
    this[KEY_COVER_DOUBLE_TAP_SEEK] = settings.coverDoubleTapSeek
    this[KEY_COVER_LONG_PRESS] = settings.coverLongPress.name
    this[KEY_PLAYER_STYLE] = settings.playerStyle.name
    this[KEY_AMBIENT_SCENE] = settings.ambientScene.name
    this[KEY_AMBIENT_SCENE_TINT] = settings.ambientSceneTint
    this[KEY_VISUALIZER_STYLE] = settings.visualizerStyle.name
    this[KEY_WAVEFORM_SEEK_BAR] = settings.waveformSeekBar
    this[KEY_ALBUM_MODE] = settings.albumMode
    this[KEY_OUTPUT_PROFILES_ENABLED] = settings.outputProfilesEnabled
    this[KEY_OUTPUT_PROFILES_AUTO_SAVE] = settings.outputProfilesAutoSave
    this[KEY_DECODER_PREFERENCE] = settings.decoderPreference.name
    this[KEY_UI_STYLE] = settings.uiStyle.name
    this[KEY_PLAYER_LAYOUT] = settings.playerLayout.name
    this[KEY_LYRICS_MOTION] = settings.lyricsMotion.name
    this[KEY_LYRICS_READING_MODE] = settings.lyricsReadingMode.name
    this[KEY_MINI_SWIPE_SKIP] = settings.miniSwipeSkip
    this[KEY_MINI_LIVE_LYRICS] = settings.miniLiveLyrics
    this[KEY_STAGE_KEEP_SCREEN_ON] = settings.stageKeepScreenOn
    this[KEY_STAGE_SHOW_CLOCK] = settings.stageShowClock
}

private fun String?.toHomeOrder(): List<HomeSection> {
    val parsed =
        this?.split(',')?.mapNotNull { name ->
            HomeSection.entries.firstOrNull { it.name == name }
        }.orEmpty()
    return normalizeHomeOrder(parsed)
}

/** How many times each track has been played, by track id. */
private fun Preferences.playCounts(): Map<Long, Int> =
    decoded<Map<Long, Int>>(KEY_PLAY_COUNTS).orEmpty()

/** Locally completed albums, keyed by album id. */
internal fun Preferences.completedAlbums(): Map<String, AlbumCompletion> =
    decoded<Map<String, AlbumCompletion>>(KEY_COMPLETED_ALBUMS).orEmpty()

/** Per-output-device playback profiles, keyed by reconnect-stable device id. */
internal fun Preferences.outputProfiles(): Map<String, OutputDeviceProfile> =
    decoded<Map<String, OutputDeviceProfile>>(KEY_OUTPUT_PROFILES).orEmpty()

/** The entry of [E] with this name, or [default] when there is none. */
private inline fun <reified E : Enum<E>> String?.toEnum(default: E): E =
    enumValues<E>().firstOrNull { it.name == this } ?: default

private fun <T> MutablePreferences.putOrRemove(key: Preferences.Key<T>, value: T?) {
    if (value != null) this[key] = value else remove(key)
}
