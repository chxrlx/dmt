package dev.jyotiraditya.dmt.presentation.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.jyotiraditya.dmt.core.model.SourceMode
import dev.jyotiraditya.dmt.core.model.Track
import dev.jyotiraditya.dmt.data.repository.LibraryRepository
import dev.jyotiraditya.dmt.data.repository.PlaybackRepository
import dev.jyotiraditya.dmt.data.repository.PreferencesRepository
import dev.jyotiraditya.dmt.domain.model.Album
import dev.jyotiraditya.dmt.domain.model.DmtSettings
import dev.jyotiraditya.dmt.domain.model.DmtStats
import dev.jyotiraditya.dmt.domain.model.HomeSection
import dev.jyotiraditya.dmt.domain.model.HomeShelves
import dev.jyotiraditya.dmt.domain.model.LibrarySnapshot
import dev.jyotiraditya.dmt.domain.model.albumTracksInOrder
import dev.jyotiraditya.dmt.domain.model.homeShelves
import dev.jyotiraditya.dmt.domain.model.normalizeHomeOrder
import dev.jyotiraditya.dmt.domain.model.pickCrateAlbums
import dev.jyotiraditya.dmt.presentation.common.TrackActions
import dev.jyotiraditya.dmt.presentation.common.TrackListActions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val SHELF_SIZE = 12

data class HomeUiState(
    val scanning: Boolean = false,
    val tracks: List<Track> = emptyList(),
    val albums: List<Album> = emptyList(),
    val shelves: HomeShelves = HomeShelves(),
    /** The most played albums, or the newest until any have been played. */
    val onRepeat: List<Album> = emptyList(),
    /** Whether [onRepeat] holds played albums rather than the newest. */
    val played: Boolean = false,
    val stats: DmtStats = DmtStats(),
    val sourceMode: SourceMode = SourceMode.LOCAL,
    val nowPlayingId: String? = null,
    val greetingName: String = "",
    val greetingTagline: String = "",
    val homeOrder: List<HomeSection> = HomeSection.DEFAULT_ORDER,
    val hiddenHomeSections: Set<HomeSection> = emptySet(),
)

private data class HomePrefs(
    val sourceMode: SourceMode = SourceMode.LOCAL,
    val greetingName: String = "",
    val greetingTagline: String = "",
    val homeOrder: List<HomeSection> = HomeSection.DEFAULT_ORDER,
    val hiddenHomeSections: Set<HomeSection> = emptySet(),
)

private fun DmtSettings?.toHomePrefs(): HomePrefs = if (this == null) {
    HomePrefs()
} else {
    HomePrefs(
        sourceMode = sourceMode,
        greetingName = greetingName,
        greetingTagline = greetingTagline,
        homeOrder = normalizeHomeOrder(homeOrder),
        hiddenHomeSections = hiddenHomeSections,
    )
}

@HiltViewModel
class HomeViewModel
@Inject
constructor(
    libraryRepository: LibraryRepository,
    private val preferences: PreferencesRepository,
    playback: PlaybackRepository,
    actions: TrackActions,
) : ViewModel(),
    TrackListActions by actions {

    val state: StateFlow<HomeUiState> =
        combine(
            libraryRepository.library,
            libraryRepository.scanning,
            preferences.stats,
            preferences.loadedSettings.map { it.toHomePrefs() }.distinctUntilChanged(),
            playback.nowPlaying.map { it.mediaId }.distinctUntilChanged(),
            ::stateOf,
        )
            .flowOn(Dispatchers.Default)
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                stateOf(
                    libraryRepository.library.value,
                    libraryRepository.scanning.value,
                    preferences.stats.value,
                    preferences.loadedSettings.value.toHomePrefs(),
                    playback.nowPlaying.value.mediaId,
                ),
            )

    fun shuffleAll() = shuffle(state.value.tracks)

    /** Picks a random crate batch of albums, favouring unheard and lightly played records. */
    fun digCrate(excludeIds: Set<String> = emptySet()): List<Album> =
        pickCrateAlbums(
            albums = state.value.albums,
            counts = state.value.stats.counts,
            excludeIds = excludeIds,
        )

    /** Plays [album] cleanly from its first disc and first track. */
    fun playAlbum(album: Album) {
        val ordered = albumTracksInOrder(album)
        if (ordered.isNotEmpty()) play(ordered, 0)
    }

    fun updateHomeCustomization(
        greetingName: String,
        greetingTagline: String,
        homeOrder: List<HomeSection>,
        hiddenHomeSections: Set<HomeSection>,
    ) {
        viewModelScope.launch {
            preferences.update {
                it.copy(
                    greetingName = greetingName,
                    greetingTagline = greetingTagline,
                    homeOrder = normalizeHomeOrder(homeOrder),
                    hiddenHomeSections = hiddenHomeSections,
                )
            }
        }
    }
}

private fun stateOf(
    library: LibrarySnapshot,
    scanning: Boolean,
    stats: DmtStats,
    homePrefs: HomePrefs,
    nowPlayingId: String?,
): HomeUiState {
    val shelves = homeShelves(library.tracks, library.albums, library.artists, stats.counts)
    return HomeUiState(
        scanning = scanning,
        tracks = library.tracks,
        albums = library.albums,
        shelves = shelves,
        onRepeat =
            shelves.albums.ifEmpty {
                library.albums
                    .sortedByDescending { album -> album.tracks.maxOf { it.dateAdded } }
                    .take(SHELF_SIZE)
            },
        played = shelves.albums.isNotEmpty(),
        stats = stats,
        sourceMode = homePrefs.sourceMode,
        nowPlayingId = nowPlayingId,
        greetingName = homePrefs.greetingName,
        greetingTagline = homePrefs.greetingTagline,
        homeOrder = homePrefs.homeOrder,
        hiddenHomeSections = homePrefs.hiddenHomeSections,
    )
}
