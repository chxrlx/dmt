package dev.jyotiraditya.dmt.domain.model

import dev.jyotiraditya.dmt.core.model.ServerSource
import dev.jyotiraditya.dmt.core.model.SourceMode
import dev.jyotiraditya.dmt.core.model.Track
import java.text.Collator

enum class LibrarySort {
    TITLE,
    ARTIST,
    RECENT_ADDED,
    RECENT_MODIFIED,
    RECENT,
    ;

    /** The order this sort lists tracks in; names compare the way the device's language sorts. */
    val comparator: Comparator<Track>
        get() {
            val names = Collator.getInstance().apply { strength = Collator.PRIMARY }
            return when (this) {
                TITLE -> compareBy(names) { it.title }

                ARTIST -> compareBy<Track, String>(names) { it.artist }.thenBy(names) { it.title }

                RECENT_ADDED,
                RECENT,
                -> compareByDescending { it.dateAdded }

                RECENT_MODIFIED -> compareByDescending { it.dateModified }
            }
        }

    companion object {
        fun options(mode: SourceMode): List<LibrarySort> = when (mode) {
            SourceMode.LOCAL -> listOf(TITLE, ARTIST, RECENT_ADDED, RECENT_MODIFIED)

            SourceMode.JELLYFIN,
            SourceMode.SUBSONIC,
            -> listOf(TITLE, ARTIST, RECENT)
        }
    }
}

/** The colour of buttons, toggles and the now-playing marks. */
enum class AccentColor {
    GREEN,
    BLUE,
    RED,
    ORANGE,
    PURPLE,
    MONO,

    /** The system's colours, taken from the wallpaper. */
    WALLPAPER,

    /** The colour of the cover playing now. */
    COVER,
}

/** What holding the cover in the expanded player opens. */
enum class CoverLongPressAction {
    LYRICS,
    DETAILS,
    QUEUE,
    OFF,
}

/** Visual presentation style of the expanded player ("listening table"). */
enum class PlayerStyle {
    CLASSIC,
    VINYL,
    EDITORIAL,
    ATMOSPHERE,
}

/** Optional live ambient environment layered behind and around the expanded player. */
enum class AmbientScene {
    NONE,
    AUTO,
    STORM,
    NEBULA,
    AURORA,
    WINDOW_RAIN,
    RAINY_CHILL,
    SUNLIT,
    EMBERS,
    SNOWFALL,
}

/** Style of the subtle Hi-Fi acoustic visualizer inside the expanded player. */
enum class VisualizerStyle {
    AUTO,
    VU_BARS,
    TAPE_SCOPE,
    BASS_HALO,
    OFF,
}

/** Strategy for choosing between system/device decoders and the player's bundled FFmpeg engine. */
enum class AudioDecoderPreference {
    SYSTEM_FIRST,
    BUNDLED_FIRST,
    SYSTEM_ONLY,
}

/** Overall presentation layout and motion style across the top-level tabs. */
enum class AppUiStyle {
    CLASSIC,
    EDITORIAL,
}

/** Structural layout of the expanded now-playing screen. */
enum class PlayerLayout {
    MORPHING,
    LIVE_LYRICS,
    MODULAR,
    TABS,
}

/** Reading presentation for original, translated and romanized lyric tracks. */
enum class LyricsReadingMode {
    ORIGINAL,
    BILINGUAL,
    TRANSLATION_ONLY,
    ROMANIZED_TRANSLATION,
}

/** Kinetic animation style for synced lyrics in both inline strips and the full lyrics view. */
enum class LyricsMotionStyle {
    KINETIC_BOUNCE,
    SHINKAI_GLOW,
    CUT_IMPACT,
    WAVE_DRIFT,
    CINEMA_FOCUS,
    PRISM_GLITCH,
    NEON_SURGE,
    ECHO_TRAIL,
    INK_BRUSH,
    STAGE_FLIP,
    TYPE_PULSE,
    GRAVITY_DROP,
    SCENE_SYNC,
    CLASSIC,
}

/** A shelf shown on the Listen home screen, in user-chosen order. */
enum class HomeSection {
    ON_REPEAT,
    MOST_PLAYED,
    ARTISTS,
    NOT_HEARD,
    ;

    companion object {
        val DEFAULT_ORDER: List<HomeSection> = entries
    }
}

/** Deduplicates [order] and appends any missing [HomeSection] entries in default order. */
fun normalizeHomeOrder(order: List<HomeSection>): List<HomeSection> =
    (order.distinct() + HomeSection.entries).distinct()

data class DmtSettings(
    val accent: AccentColor = AccentColor.GREEN,
    val normalizeVolume: Boolean = false,
    val romanizedLyrics: Boolean = false,
    val singerColors: Boolean = true,
    val animatedArt: Boolean = false,
    val lyricsSource: LyricsSource = LyricsSource.DEFAULT,
    val stopOnDismiss: Boolean = false,
    /** The length the sleep timer was last started with, in minutes. */
    val sleepCustomMinutes: Int = 20,
    val sleepFinishSong: Boolean = true,
    val keepPitch: Boolean = true,
    val setupDone: Boolean = false,
    val hiddenFolders: Set<String> = emptySet(),
    val librarySort: LibrarySort = LibrarySort.TITLE,
    /** The servers added as sources, in the order they were added. */
    val sources: List<ServerSource> = emptyList(),
    /** The [ServerSource.id] of the source in use, or null for this device. */
    val activeSource: String? = null,
    val greetingName: String = "",
    val greetingTagline: String = "",
    val homeOrder: List<HomeSection> = HomeSection.DEFAULT_ORDER,
    val hiddenHomeSections: Set<HomeSection> = emptySet(),
    val hapticsEnabled: Boolean = true,
    val coverSwipeSkip: Boolean = true,
    val coverDoubleTapSeek: Boolean = true,
    val coverLongPress: CoverLongPressAction = CoverLongPressAction.LYRICS,
    val miniSwipeSkip: Boolean = true,
    val miniLiveLyrics: Boolean = true,
    val stageKeepScreenOn: Boolean = true,
    val stageShowClock: Boolean = true,
    val playerStyle: PlayerStyle = PlayerStyle.CLASSIC,
    val ambientScene: AmbientScene = AmbientScene.NONE,
    val ambientSceneTint: Boolean = true,
    val visualizerStyle: VisualizerStyle = VisualizerStyle.AUTO,
    val waveformSeekBar: Boolean = true,
    val albumMode: Boolean = false,
    val outputProfilesEnabled: Boolean = true,
    val outputProfilesAutoSave: Boolean = true,
    val decoderPreference: AudioDecoderPreference = AudioDecoderPreference.SYSTEM_FIRST,
    val uiStyle: AppUiStyle = AppUiStyle.EDITORIAL,
    val playerLayout: PlayerLayout = PlayerLayout.MODULAR,
    val lyricsMotion: LyricsMotionStyle = LyricsMotionStyle.KINETIC_BOUNCE,
    val lyricsReadingMode: LyricsReadingMode = LyricsReadingMode.BILINGUAL,
) {
    /** The signed-in server in use, or null while music comes from this device. */
    val server: ServerSource?
        get() = sources.firstOrNull { it.id == activeSource && it.signedIn }

    val sourceMode: SourceMode
        get() = server?.kind ?: SourceMode.LOCAL

    /** Adds [source], or replaces the saved source with the same id. */
    fun withSource(source: ServerSource): DmtSettings {
        val index = sources.indexOfFirst { it.id == source.id }
        return copy(
            sources =
                if (index < 0) {
                    sources + source
                } else {
                    sources.toMutableList().apply { set(index, source) }
                },
        )
    }

    /** Signs out of source [id], falling back to this device if it was in use. */
    fun signedOut(id: String): DmtSettings = copy(
        sources = sources.map { if (it.id == id) it.copy(secrets = emptyMap()) else it },
        activeSource = activeSource.takeIf { it != id },
    )

    /** Removes source [id], falling back to this device if it was in use. */
    fun without(id: String): DmtSettings = copy(
        sources = sources.filterNot { it.id == id },
        activeSource = activeSource.takeIf { it != id },
    )
}
