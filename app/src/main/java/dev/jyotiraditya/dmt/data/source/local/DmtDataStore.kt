package dev.jyotiraditya.dmt.data.source.local

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.serialization.json.Json

val Context.dmtStore by preferencesDataStore(name = "dmt")

/** How structured values are written into the store. */
internal val StoreJson = Json { ignoreUnknownKeys = true }

val KEY_NORMALIZE = booleanPreferencesKey("normalize_volume")
val KEY_ANIMATED_ART = booleanPreferencesKey("animated_art")
val KEY_LYRICS_SOURCE = stringPreferencesKey("lyrics_source")
val KEY_ROMANIZED_LYRICS = booleanPreferencesKey("romanized_lyrics")
val KEY_SINGER_COLORS = booleanPreferencesKey("singer_colors")
val KEY_STOP_ON_DISMISS = booleanPreferencesKey("stop_on_dismiss")
val KEY_SETUP_DONE = booleanPreferencesKey("setup_done")
val KEY_HIDDEN_FOLDERS = stringSetPreferencesKey("hidden_folders")

val KEY_SPEED = floatPreferencesKey("speed")
val KEY_KEEP_PITCH = booleanPreferencesKey("keep_pitch")
val KEY_SLEEP_CUSTOM_MINUTES = intPreferencesKey("sleep_custom_minutes")
val KEY_SLEEP_FINISH_SONG = booleanPreferencesKey("sleep_finish_song")
val KEY_STAT_TOTAL = longPreferencesKey("stat_total_ms")
val KEY_LIBRARY_GENERATION = longPreferencesKey("library_generation")
val KEY_LAST_SCAN_AT = longPreferencesKey("last_scan_at")
val KEY_LAST_SCAN_TRACKS = intPreferencesKey("last_scan_tracks")
val KEY_PLAY_COUNTS = stringPreferencesKey("play_counts")
val KEY_SESSION = stringPreferencesKey("session")
val KEY_LIBRARY_SORT = stringPreferencesKey("sort")
val KEY_ACCENT = stringPreferencesKey("accent")
val KEY_JELLYFIN_DEVICE_ID = stringPreferencesKey("jellyfin_device_id")
val KEY_SOURCES = stringPreferencesKey("sources")
val KEY_ACTIVE_SOURCE = stringPreferencesKey("active_source")
val KEY_GREETING_NAME = stringPreferencesKey("greeting_name")
val KEY_GREETING_TAGLINE = stringPreferencesKey("greeting_tagline")
val KEY_HOME_ORDER = stringPreferencesKey("home_order")
val KEY_HIDDEN_HOME_SECTIONS = stringSetPreferencesKey("hidden_home_sections")
val KEY_HAPTICS = booleanPreferencesKey("haptics_enabled")
val KEY_COVER_SWIPE_SKIP = booleanPreferencesKey("cover_swipe_skip")
val KEY_COVER_DOUBLE_TAP_SEEK = booleanPreferencesKey("cover_double_tap_seek")
val KEY_COVER_LONG_PRESS = stringPreferencesKey("cover_long_press")
val KEY_PLAYER_STYLE = stringPreferencesKey("player_style")
val KEY_AMBIENT_SCENE = stringPreferencesKey("ambient_scene")
val KEY_AMBIENT_SCENE_TINT = booleanPreferencesKey("ambient_scene_tint")
val KEY_VISUALIZER_STYLE = stringPreferencesKey("visualizer_style")
val KEY_WAVEFORM_SEEK_BAR = booleanPreferencesKey("waveform_seek_bar")
val KEY_ALBUM_MODE = booleanPreferencesKey("album_mode")
val KEY_COMPLETED_ALBUMS = stringPreferencesKey("completed_albums")
val KEY_OUTPUT_PROFILES_ENABLED = booleanPreferencesKey("output_profiles_enabled")
val KEY_OUTPUT_PROFILES_AUTO_SAVE = booleanPreferencesKey("output_profiles_auto_save")
val KEY_OUTPUT_PROFILES = stringPreferencesKey("output_profiles")
val KEY_DECODER_PREFERENCE = stringPreferencesKey("decoder_preference")
val KEY_UI_STYLE = stringPreferencesKey("ui_style")
val KEY_PLAYER_LAYOUT = stringPreferencesKey("player_layout")
val KEY_LYRICS_MOTION = stringPreferencesKey("lyrics_motion")
val KEY_LYRICS_READING_MODE = stringPreferencesKey("lyrics_reading_mode")
val KEY_MINI_SWIPE_SKIP = booleanPreferencesKey("mini_swipe_skip")
val KEY_MINI_LIVE_LYRICS = booleanPreferencesKey("mini_live_lyrics")
val KEY_STAGE_KEEP_SCREEN_ON = booleanPreferencesKey("stage_keep_screen_on")
val KEY_STAGE_SHOW_CLOCK = booleanPreferencesKey("stage_show_clock")

/**
 * Reads [key] only when the stored value has type [T], returning null if absent or stored under
 * a different type by an older version of the app (such as the legacy integer "accent" key).
 */
internal inline fun <reified T> Preferences.safeGet(key: Preferences.Key<T>): T? =
    asMap()[key] as? T

/** Reads a string set at [key], returning null if absent or stored under a different type. */
internal fun Preferences.safeGetStringSet(key: Preferences.Key<Set<String>>): Set<String>? =
    (asMap()[key] as? Set<*>)?.filterIsInstance<String>()?.toSet()

/** The stored value at [key] read as [T], or null when absent or unreadable. */
internal inline fun <reified T> Preferences.decoded(key: Preferences.Key<String>): T? =
    safeGet(key)?.let {
        try {
            StoreJson.decodeFromString<T>(it)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

/** Stores [value] at [key] as JSON. */
internal inline fun <reified T> MutablePreferences.encode(key: Preferences.Key<String>, value: T) {
    this[key] = StoreJson.encodeToString(value)
}
