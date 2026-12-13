package dev.jyotiraditya.dmt.presentation.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.domain.model.AppUiStyle
import dev.jyotiraditya.dmt.presentation.common.SleeveNoteCard
import dev.jyotiraditya.dmt.presentation.common.SleeveNoteSheet
import dev.jyotiraditya.dmt.presentation.navigation.Destination
import dev.jyotiraditya.dmt.presentation.navigation.Shelf
import dev.jyotiraditya.dmt.ui.components.ScrollMemory
import dev.jyotiraditya.dmt.ui.components.TextLink
import dev.jyotiraditya.dmt.ui.theme.LocalUiStyle
import dev.jyotiraditya.dmt.ui.theme.Margin

/** The shared-element key of an album's cover, used by its tiles and its page header. */
internal fun albumCoverKey(id: String): String = "cover:album:$id"

/** Track menu navigation that opens albums and artists on top of the screen shown. */
internal fun trackMenuNavigation(onOpen: (Destination) -> Unit) = TrackMenuNavigation(
    openAlbum = { onOpen(Destination.Album(it)) },
    openArtist = { onOpen(Destination.Artist(it)) },
)

/** The library's first screen: the search box and shelf tabs over the shelf or search results. */
@Composable
fun LibraryScreen(
    shelf: Shelf,
    onShelf: (Shelf) -> Unit,
    onOpen: (Destination) -> Unit,
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val searching = state.results.searching
    BackHandler(enabled = searching) { viewModel.clearSearch() }
    if (LocalUiStyle.current == AppUiStyle.EDITORIAL) {
        EditorialLibraryContent(
            shelf = shelf,
            onShelf = onShelf,
            state = state,
            search = viewModel.search,
            viewModel = viewModel,
            onOpen = onOpen,
        )
        return
    }
    Column {
        LibraryHead(
            state = state,
            search = viewModel.search,
            shelf = shelf,
            onShelf = onShelf,
        )
        ScrollMemory("shelf:${shelf.name}:$searching") {
            Shelf(shelf = shelf, state = state, viewModel = viewModel, onOpen = onOpen)
        }
    }
}

/** An album, artist, genre, folder or playlist opened from the library. */
@Composable
fun CollectionScreen(
    destination: Destination,
    onOpen: (Destination) -> Unit,
    viewModel: CollectionViewModel =
        hiltViewModel<CollectionViewModel, CollectionViewModel.Factory>(
            creationCallback = { it.create(destination) },
        ),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val navigation = trackMenuNavigation(onOpen)
    val editorial = LocalUiStyle.current == AppUiStyle.EDITORIAL
    when (val collection = state.collection) {
        is Collection.OfAlbum ->
            with(collection.album) {
                var editingNote by remember(id) { mutableStateOf(false) }
                if (editingNote) {
                    SleeveNoteSheet(
                        title = name,
                        subtitle = artist,
                        initialBody = state.albumNote?.body.orEmpty(),
                        onSave = { viewModel.saveAlbumNote(this, it) },
                        onDelete = { viewModel.deleteAlbumNote(this) },
                        onDismiss = { editingNote = false },
                    )
                }
                if (editorial) {
                    EditorialAlbumDetail(
                        album = this,
                        state = state,
                        actions = viewModel,
                        navigation = navigation,
                        onOpenArtist = { artistName -> onOpen(Destination.Artist(artistName)) },
                        onPlayAlbumMode = { viewModel.playInAlbumMode(this) },
                        onEditNote = { editingNote = true },
                    )
                    return
                }
                val badge =
                    if (state.completedCount > 0) {
                        pluralStringResource(
                            R.plurals.album_completed_count,
                            state.completedCount,
                            state.completedCount,
                        )
                    } else {
                        null
                    }
                TracksDetail(
                    title = name,
                    meta = artist,
                    tracks = tracks,
                    numbered = true,
                    nowPlayingId = state.nowPlayingId,
                    actions = viewModel,
                    navigation = navigation,
                    coverKey = albumCoverKey(id),
                    badge = badge,
                    noteKeys = state.noteKeys,
                    headAction = { ink ->
                        if (tracks.isNotEmpty()) {
                            TextLink(
                                label = stringResource(R.string.album_mode_title),
                                color = ink,
                                onClick = { viewModel.playInAlbumMode(this) },
                            )
                        }
                        TextLink(
                            label =
                                stringResource(
                                    if (state.albumNote != null) {
                                        R.string.sleeve_note_edit_short
                                    } else {
                                        R.string.sleeve_note_add_short
                                    },
                                ),
                            color = ink,
                            onClick = { editingNote = true },
                        )
                    },
                    headerExtra =
                        state.albumNote?.let { note ->
                            {
                                SleeveNoteCard(
                                    heading = stringResource(R.string.sleeve_note_album_heading),
                                    note = note,
                                    emptyPrompt = stringResource(R.string.sleeve_note_album_empty),
                                    onClick = { editingNote = true },
                                    modifier = Modifier.padding(horizontal = Margin).padding(top = 14.dp),
                                )
                            }
                        },
                )
            }

        is Collection.OfArtist ->
            if (editorial) {
                EditorialArtistDetail(
                    artist = collection.artist,
                    actions = viewModel,
                    onOpenAlbum = { onOpen(Destination.Album(it, artist = collection.artist.name)) },
                )
            } else {
                ArtistDetail(
                    artist = collection.artist,
                    actions = viewModel,
                    onOpenAlbum = { onOpen(Destination.Album(it, artist = collection.artist.name)) },
                )
            }

        is Collection.OfGenre ->
            with(collection.genre) {
                if (editorial) {
                    EditorialCompactCollectionDetail(
                        kindLabel = stringResource(R.string.detail_kind_genre),
                        title = name,
                        subtitle = null,
                        tracks = tracks,
                        nowPlayingId = state.nowPlayingId,
                        noteKeys = state.noteKeys,
                        actions = viewModel,
                        navigation = navigation,
                    )
                } else {
                    TracksDetail(
                        title = name,
                        meta = stringResource(R.string.collection_genre),
                        tracks = tracks,
                        numbered = false,
                        nowPlayingId = state.nowPlayingId,
                        actions = viewModel,
                        navigation = navigation,
                        noteKeys = state.noteKeys,
                    )
                }
            }

        is Collection.OfFolder ->
            with(collection.folder) {
                if (editorial) {
                    EditorialCompactCollectionDetail(
                        kindLabel = stringResource(R.string.detail_kind_folder),
                        title = folderTitle(this),
                        subtitle = location,
                        tracks = tracks,
                        nowPlayingId = state.nowPlayingId,
                        noteKeys = state.noteKeys,
                        actions = viewModel,
                        navigation = navigation,
                    )
                } else {
                    TracksDetail(
                        title = folderTitle(this),
                        meta = location,
                        tracks = tracks,
                        numbered = false,
                        nowPlayingId = state.nowPlayingId,
                        actions = viewModel,
                        navigation = navigation,
                        noteKeys = state.noteKeys,
                    )
                }
            }

        is Collection.OfPlaylist ->
            if (editorial) {
                EditorialPlaylistDetail(
                    playlist = collection.playlist,
                    state = state,
                    viewModel = viewModel,
                )
            } else {
                PlaylistDetail(
                    playlist = collection.playlist,
                    state = state,
                    viewModel = viewModel,
                )
            }

        null -> Unit
    }
}
