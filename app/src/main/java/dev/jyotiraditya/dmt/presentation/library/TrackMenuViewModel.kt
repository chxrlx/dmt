package dev.jyotiraditya.dmt.presentation.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.core.common.UiText
import dev.jyotiraditya.dmt.core.model.Track
import dev.jyotiraditya.dmt.data.repository.LibraryRepository
import dev.jyotiraditya.dmt.data.repository.PlaylistRepository
import dev.jyotiraditya.dmt.data.repository.SleeveNoteRepository
import dev.jyotiraditya.dmt.domain.model.Album
import dev.jyotiraditya.dmt.domain.model.Artist
import dev.jyotiraditya.dmt.domain.model.Playlist
import dev.jyotiraditya.dmt.domain.model.SleeveNote
import dev.jyotiraditya.dmt.domain.model.trackNoteKey
import dev.jyotiraditya.dmt.presentation.common.TrackActions
import dev.jyotiraditya.dmt.presentation.common.TrackListActions
import dev.jyotiraditya.dmt.presentation.main.Notices
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The long-press menu of a single track: queue it, write a note, add to a playlist, or open album. */
@HiltViewModel
class TrackMenuViewModel
@Inject
constructor(
    private val libraryRepository: LibraryRepository,
    private val playlistRepository: PlaylistRepository,
    private val sleeveNoteRepository: SleeveNoteRepository,
    private val notices: Notices,
    actions: TrackActions,
) : ViewModel(),
    TrackListActions by actions {

    val playlists: StateFlow<List<Playlist>> = playlistRepository.playlists

    fun albumOf(track: Track): Album? = libraryRepository.library.value.albumOf(track)

    fun artistOf(track: Track): Artist? = libraryRepository.library.value.artistOf(track)

    fun noteForTrack(track: Track): Flow<SleeveNote?> = sleeveNoteRepository.noteForTrack(track)

    fun playNext(track: Track) = playNext(listOf(track), track.title)

    fun enqueue(track: Track) = enqueue(listOf(track), track.title)

    fun addToPlaylist(name: String, track: Track) {
        viewModelScope.launch { playlistRepository.addTrack(name, track) }
    }

    fun saveTrackNote(track: Track, body: String) {
        viewModelScope.launch {
            val saved = sleeveNoteRepository.saveTrackNote(track, body)
            notices.notify(
                UiText(
                    if (saved) R.string.sleeve_note_saved_notice else R.string.sleeve_note_deleted_notice,
                ),
            )
        }
    }

    fun deleteTrackNote(track: Track) {
        viewModelScope.launch {
            sleeveNoteRepository.deleteNote(trackNoteKey(track))
            notices.notify(UiText(R.string.sleeve_note_deleted_notice))
        }
    }
}
