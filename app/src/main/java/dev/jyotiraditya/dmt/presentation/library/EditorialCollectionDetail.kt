package dev.jyotiraditya.dmt.presentation.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.core.model.Track
import dev.jyotiraditya.dmt.domain.model.Album
import dev.jyotiraditya.dmt.domain.model.Artist
import dev.jyotiraditya.dmt.domain.model.Playlist
import dev.jyotiraditya.dmt.domain.model.albumTracksInOrder
import dev.jyotiraditya.dmt.domain.model.asCredit
import dev.jyotiraditya.dmt.domain.model.trackNoteKey
import dev.jyotiraditya.dmt.presentation.common.SleeveNoteCard
import dev.jyotiraditya.dmt.presentation.common.TrackListActions
import dev.jyotiraditya.dmt.presentation.home.coverVerticalParallaxOffset
import dev.jyotiraditya.dmt.presentation.home.washFadeFraction
import dev.jyotiraditya.dmt.presentation.main.LocalContentBottom
import dev.jyotiraditya.dmt.presentation.nowplaying.rememberWantsPlayback
import dev.jyotiraditya.dmt.ui.components.Artwork
import dev.jyotiraditya.dmt.ui.components.DmtIcon
import dev.jyotiraditya.dmt.ui.components.IconTap
import dev.jyotiraditya.dmt.ui.components.PlayingBars
import dev.jyotiraditya.dmt.ui.components.pressable
import dev.jyotiraditya.dmt.ui.components.rememberFieldColor
import dev.jyotiraditya.dmt.ui.icons.DmtIcons
import dev.jyotiraditya.dmt.ui.motion.sharedElement
import dev.jyotiraditya.dmt.ui.theme.CoverPalette
import dev.jyotiraditya.dmt.ui.theme.Ground
import dev.jyotiraditya.dmt.ui.theme.Ink
import dev.jyotiraditya.dmt.ui.theme.Margin
import dev.jyotiraditya.dmt.ui.theme.Muted
import dev.jyotiraditya.dmt.ui.theme.Night
import dev.jyotiraditya.dmt.ui.theme.Numerals
import dev.jyotiraditya.dmt.ui.theme.Surface
import dev.jyotiraditya.dmt.ui.theme.Surface2
import dev.jyotiraditya.dmt.ui.theme.fitShare
import dev.jyotiraditya.dmt.ui.theme.poster
import dev.jyotiraditya.dmt.ui.theme.rememberCollectionPalette
import dev.jyotiraditya.dmt.util.DmtHaptics
import dev.jyotiraditya.dmt.util.LocalHapticsEnabled
import dev.jyotiraditya.dmt.util.asTime

/** Picks up to [limit] tracks representing distinct albums/covers for geometric detail mosaics. */
internal fun distinctCoverSeeds(tracks: List<Track>, limit: Int = 4): List<Track> {
    if (tracks.isEmpty() || limit <= 0) return emptyList()
    val seen = LinkedHashSet<String>()
    val result = ArrayList<Track>(limit)
    for (track in tracks) {
        val key =
            if (track.album.isNotBlank()) {
                "${track.album.trim().lowercase()}|${track.artist.trim().lowercase()}"
            } else {
                "id:${track.id}"
            }
        if (seen.add(key)) {
            result.add(track)
            if (result.size >= limit) break
        }
    }
    return result
}

/** Returns true when [tracks] spans two or more distinct disc numbers. */
internal fun hasMultipleDiscs(tracks: List<Track>): Boolean =
    tracks.map { it.discNumber.coerceAtLeast(1) }.distinct().size > 1

/** Architectural flat Editorial detail page for an album: centered cover, artist link and disc headers. */
@Composable
internal fun EditorialAlbumDetail(
    album: Album,
    state: CollectionUiState,
    actions: TrackListActions,
    navigation: TrackMenuNavigation,
    onOpenArtist: (String) -> Unit,
    onPlayAlbumMode: () -> Unit,
    onEditNote: () -> Unit,
) {
    val orderedTracks = remember(album.tracks) { albumTracksInOrder(album) }
    val seed = orderedTracks.firstOrNull()
    val palette = rememberCollectionPalette(rememberFieldColor(seed))
    val listState = rememberLazyListState()
    var headerHeightPx by remember { mutableFloatStateOf(0f) }
    val playing = rememberWantsPlayback()
    val openTrackMenu = rememberTrackMenu(navigation)
    val multiDisc = remember(orderedTracks) { hasMultipleDiscs(orderedTracks) }
    val completionBadge =
        if (state.completedCount > 0) {
            pluralStringResource(R.plurals.album_completed_count, state.completedCount, state.completedCount)
        } else {
            null
        }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(bottom = LocalContentBottom.current),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "album_head") {
            val coverParallax =
                rememberCoverInnerParallaxModifier(
                    listState = listState,
                    scrollRangePx = headerHeightPx,
                    maxShiftDp = 10.dp,
                    scale = 1.09f,
                )
            EditorialDetailParallaxBand(
                palette = palette,
                listState = listState,
                headerHeightPx = { headerHeightPx },
                onHeaderHeightChanged = { headerHeightPx = it },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.detail_kind_album),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.highlight,
                        modifier = Modifier.weight(1f),
                    )
                    if (completionBadge != null) {
                        Text(
                            text = completionBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.highlight,
                            modifier =
                                Modifier
                                    .background(Night.copy(alpha = 0.72f))
                                    .border(1.dp, palette.highlight.copy(alpha = 0.45f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth(0.58f)
                                .widthIn(max = 240.dp)
                                .aspectRatio(1f)
                                .border(1.dp, Surface2)
                                .sharedElement(albumCoverKey(album.id))
                                .clipToBounds(),
                    ) {
                        Artwork(
                            track = seed,
                            modifier = Modifier.fillMaxSize().then(coverParallax),
                        )
                    }
                }

                Row(
                    modifier = Modifier.padding(top = 18.dp).height(IntrinsicSize.Min),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Spacer(
                        modifier =
                            Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .background(palette.highlight),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = album.name,
                            style = poster(fitShare(album.name, 0.09f)),
                            color = Ink,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (album.artist.isNotBlank()) {
                            Text(
                                text = album.artist,
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.highlight,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier =
                                    Modifier
                                        .padding(top = 4.dp)
                                        .pressable(
                                            onClick = { onOpenArtist(album.artist) },
                                            label = album.artist,
                                        ),
                            )
                        }
                        Text(
                            text = tracksSummary(orderedTracks),
                            style = MaterialTheme.typography.bodySmall,
                            color = Muted,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }

                if (orderedTracks.isNotEmpty()) {
                    EditorialDetailPrimaryActions(
                        accent = palette.highlight,
                        onPlay = { actions.play(orderedTracks, 0) },
                        onShuffle = { actions.shuffle(orderedTracks) },
                        modifier = Modifier.padding(top = 18.dp),
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 10.dp),
                ) {
                    if (orderedTracks.isNotEmpty()) {
                        EditorialSecondaryChip(
                            icon = DmtIcons.Disc,
                            label = stringResource(R.string.album_mode_title),
                            accent = palette.highlight,
                            onClick = onPlayAlbumMode,
                        )
                        EditorialSecondaryChip(
                            icon = DmtIcons.AddToQueue,
                            label = stringResource(R.string.action_queue),
                            accent = palette.highlight,
                            onClick = { actions.enqueue(orderedTracks, album.name) },
                        )
                    }
                    EditorialSecondaryChip(
                        icon = DmtIcons.Note,
                        label =
                            stringResource(
                                if (state.albumNote != null) {
                                    R.string.sleeve_note_edit_short
                                } else {
                                    R.string.sleeve_note_add_short
                                },
                            ),
                        accent = palette.highlight,
                        highlighted = state.albumNote != null,
                        onClick = onEditNote,
                    )
                }
            }
        }

        state.albumNote?.let { note ->
            item(key = "album_note") {
                SleeveNoteCard(
                    heading = stringResource(R.string.sleeve_note_album_heading),
                    note = note,
                    emptyPrompt = stringResource(R.string.sleeve_note_album_empty),
                    onClick = onEditNote,
                    modifier = Modifier.padding(horizontal = Margin).padding(top = 14.dp),
                )
            }
        }

        item(key = "album_tracks_heading") {
            EditorialDetailSectionHeading(
                index = "01",
                title = stringResource(R.string.detail_section_tracks),
                count = orderedTracks.size,
                accent = palette.highlight,
            )
        }

        itemsIndexed(orderedTracks, key = { _, track -> track.id }) { index, track ->
            val currentDisc = track.discNumber.coerceAtLeast(1)
            val prevDisc = if (index > 0) orderedTracks[index - 1].discNumber.coerceAtLeast(1) else null
            if (multiDisc && currentDisc != prevDisc) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Margin)
                            .padding(top = if (index == 0) 4.dp else 14.dp, bottom = 6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.detail_disc_heading, currentDisc),
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.highlight,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Spacer(modifier = Modifier.weight(1f).height(1.dp).background(Surface2))
                }
            } else if (index > 0) {
                Spacer(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Margin)
                            .height(1.dp)
                            .background(Surface2),
                )
            }
            EditorialDetailTrackRow(
                track = track,
                number = track.trackNumber.takeIf { it > 0 } ?: (index + 1),
                meta = "${track.artist.asCredit()} · ${track.durationMs.asTime()}",
                current = track.id.toString() == state.nowPlayingId,
                playing = playing,
                hasNote = trackNoteKey(track) in state.noteKeys,
                accent = palette.highlight,
                onClick = { actions.play(orderedTracks, index) },
                onLongClick = { openTrackMenu(track) },
            )
        }
    }
}

/** Architectural flat Editorial detail page for an artist: 2x2 discography mosaic and album cards. */
@Composable
internal fun EditorialArtistDetail(
    artist: Artist,
    actions: TrackListActions,
    onOpenAlbum: (String) -> Unit,
) {
    val albums = artist.discography
    val seeds = remember(artist.tracks) { distinctCoverSeeds(artist.tracks, limit = 4) }
    val palette = rememberCollectionPalette(rememberFieldColor(seeds.firstOrNull()))
    val listState = rememberLazyListState()
    var headerHeightPx by remember { mutableFloatStateOf(0f) }
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(bottom = LocalContentBottom.current),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "artist_head") {
            val mosaicParallax =
                rememberCoverInnerParallaxModifier(
                    listState = listState,
                    scrollRangePx = headerHeightPx,
                    maxShiftDp = 4.dp,
                    scale = 1.08f,
                )
            EditorialDetailParallaxBand(
                palette = palette,
                listState = listState,
                headerHeightPx = { headerHeightPx },
                onHeaderHeightChanged = { headerHeightPx = it },
            ) {
                Text(
                    text = stringResource(R.string.detail_kind_artist),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.highlight,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                ) {
                    EditorialMosaicArtwork(
                        seeds = seeds,
                        size = 104.dp,
                        innerParallaxModifier = mosaicParallax,
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Row(
                        modifier = Modifier.weight(1f).height(IntrinsicSize.Min),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Spacer(
                            modifier =
                                Modifier
                                    .width(3.dp)
                                    .fillMaxHeight()
                                    .background(palette.highlight),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = artist.name,
                                style = MaterialTheme.typography.headlineMedium,
                                color = Ink,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = artistSummary(artist),
                                style = MaterialTheme.typography.bodySmall,
                                color = Muted,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }

                if (artist.tracks.isNotEmpty()) {
                    EditorialDetailPrimaryActions(
                        accent = palette.highlight,
                        onPlay = { actions.play(artist.tracks, 0) },
                        onShuffle = { actions.shuffle(artist.tracks) },
                        modifier = Modifier.padding(top = 18.dp),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 10.dp),
                    ) {
                        EditorialSecondaryChip(
                            icon = DmtIcons.AddToQueue,
                            label = stringResource(R.string.action_queue),
                            accent = palette.highlight,
                            onClick = { actions.enqueue(artist.tracks, artist.name) },
                        )
                    }
                }
            }
        }

        item(key = "artist_discography_heading") {
            EditorialDetailSectionHeading(
                index = "01",
                title = stringResource(R.string.detail_section_discography),
                count = albums.size,
                accent = palette.highlight,
            )
        }

        itemsIndexed(albums, key = { _, album -> album.id }) { index, album ->
            if (index > 0) {
                Spacer(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Margin)
                            .height(1.dp)
                            .background(Surface2),
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .animateItem()
                        .pressable(
                            onClick = { onOpenAlbum(album.id) },
                            sink = 0.985f,
                            label = album.name,
                        )
                        .padding(horizontal = Margin, vertical = 10.dp),
            ) {
                Artwork(
                    track = album.tracks.firstOrNull(),
                    modifier =
                        Modifier
                            .size(76.dp)
                            .border(1.dp, Surface2)
                            .sharedElement(albumCoverKey(album.id)),
                )
                Column(modifier = Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
                    Text(
                        text = album.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = Ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = tracksSummary(album.tracks),
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier
                            .size(32.dp)
                            .background(Surface)
                            .border(1.dp, Surface2)
                            .pressable(
                                onClick = {
                                    DmtHaptics.click(view, haptics)
                                    val ordered = albumTracksInOrder(album)
                                    if (ordered.isNotEmpty()) actions.play(ordered, 0)
                                },
                                role = Role.Button,
                                sink = 0.92f,
                                label = stringResource(R.string.home_editorial_play_album, album.name),
                            ),
                ) {
                    DmtIcon(icon = DmtIcons.Play, tint = palette.highlight, size = 16.dp)
                }
                Spacer(modifier = Modifier.width(6.dp))
                DmtIcon(icon = DmtIcons.ChevronRight, tint = Muted, size = 18.dp)
            }
        }
    }
}

/** Architectural flat Editorial detail page for a playlist: 2x2 track mosaic, add/remove & actions. */
@Composable
internal fun EditorialPlaylistDetail(
    playlist: Playlist,
    state: CollectionUiState,
    viewModel: CollectionViewModel,
) {
    var picking by remember { mutableStateOf(false) }
    if (picking) {
        PickerSheet(
            playlist = playlist,
            library = state.tracks,
            onAdd = { viewModel.addToPlaylist(playlist.name, it) },
            onDismiss = { picking = false },
        )
    }

    val seeds = remember(playlist.tracks) { distinctCoverSeeds(playlist.tracks, limit = 4) }
    val palette = rememberCollectionPalette(rememberFieldColor(seeds.firstOrNull()))
    val listState = rememberLazyListState()
    var headerHeightPx by remember { mutableFloatStateOf(0f) }
    val playing = rememberWantsPlayback()

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(bottom = LocalContentBottom.current),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "playlist_head") {
            val mosaicParallax =
                rememberCoverInnerParallaxModifier(
                    listState = listState,
                    scrollRangePx = headerHeightPx,
                    maxShiftDp = 4.dp,
                    scale = 1.08f,
                )
            EditorialDetailParallaxBand(
                palette = palette,
                listState = listState,
                headerHeightPx = { headerHeightPx },
                onHeaderHeightChanged = { headerHeightPx = it },
            ) {
                Text(
                    text = stringResource(R.string.detail_kind_playlist),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.highlight,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                ) {
                    EditorialMosaicArtwork(
                        seeds = seeds,
                        size = 104.dp,
                        innerParallaxModifier = mosaicParallax,
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Row(
                        modifier = Modifier.weight(1f).height(IntrinsicSize.Min),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Spacer(
                            modifier =
                                Modifier
                                    .width(3.dp)
                                    .fillMaxHeight()
                                    .background(palette.highlight),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = playlist.name,
                                style = MaterialTheme.typography.headlineMedium,
                                color = Ink,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = tracksSummary(playlist.tracks),
                                style = MaterialTheme.typography.bodySmall,
                                color = Muted,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }

                if (playlist.tracks.isNotEmpty()) {
                    EditorialDetailPrimaryActions(
                        accent = palette.highlight,
                        onPlay = { viewModel.play(playlist.tracks, 0) },
                        onShuffle = { viewModel.shuffle(playlist.tracks) },
                        modifier = Modifier.padding(top = 18.dp),
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 10.dp),
                ) {
                    EditorialSecondaryChip(
                        icon = DmtIcons.Plus,
                        label = stringResource(R.string.playlist_add),
                        accent = palette.highlight,
                        highlighted = true,
                        onClick = { picking = true },
                    )
                    if (playlist.tracks.isNotEmpty()) {
                        EditorialSecondaryChip(
                            icon = DmtIcons.AddToQueue,
                            label = stringResource(R.string.action_queue),
                            accent = palette.highlight,
                            onClick = { viewModel.enqueue(playlist.tracks, playlist.name) },
                        )
                    }
                }
            }
        }

        if (playlist.tracks.isNotEmpty()) {
            item(key = "playlist_tracks_heading") {
                EditorialDetailSectionHeading(
                    index = "01",
                    title = stringResource(R.string.detail_section_tracks),
                    count = playlist.tracks.size,
                    accent = palette.highlight,
                )
            }
        }

        itemsIndexed(playlist.tracks, key = { _, track -> track.id }) { index, track ->
            if (index > 0) {
                Spacer(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Margin)
                            .height(1.dp)
                            .background(Surface2),
                )
            }
            EditorialDetailTrackRow(
                track = track,
                number = null,
                meta = trackSummary(track, album = false),
                current = track.id.toString() == state.nowPlayingId,
                playing = playing,
                hasNote = trackNoteKey(track) in state.noteKeys,
                accent = palette.highlight,
                onClick = { viewModel.play(playlist.tracks, index) },
                onLongClick = null,
                trailing = {
                    IconTap(
                        icon = DmtIcons.Close,
                        description = stringResource(R.string.playlist_remove),
                        iconSize = 18.dp,
                        onClick = { viewModel.removeFromPlaylist(playlist.name, track) },
                    )
                },
            )
        }
    }
}

/** Compact horizontal Editorial detail view tailored for genres and folders. */
@Composable
internal fun EditorialCompactCollectionDetail(
    kindLabel: String,
    title: String,
    subtitle: String?,
    tracks: List<Track>,
    nowPlayingId: String?,
    noteKeys: Set<String>,
    actions: TrackListActions,
    navigation: TrackMenuNavigation,
) {
    val seeds = remember(tracks) { distinctCoverSeeds(tracks, limit = 4) }
    val palette = rememberCollectionPalette(rememberFieldColor(seeds.firstOrNull()))
    val listState = rememberLazyListState()
    var headerHeightPx by remember { mutableFloatStateOf(0f) }
    val playing = rememberWantsPlayback()
    val openTrackMenu = rememberTrackMenu(navigation)

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(bottom = LocalContentBottom.current),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "compact_head") {
            val mosaicParallax =
                rememberCoverInnerParallaxModifier(
                    listState = listState,
                    scrollRangePx = headerHeightPx,
                    maxShiftDp = 4.dp,
                    scale = 1.08f,
                )
            EditorialDetailParallaxBand(
                palette = palette,
                listState = listState,
                headerHeightPx = { headerHeightPx },
                onHeaderHeightChanged = { headerHeightPx = it },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    EditorialMosaicArtwork(
                        seeds = seeds,
                        size = 84.dp,
                        innerParallaxModifier = mosaicParallax,
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Row(
                        modifier = Modifier.weight(1f).height(IntrinsicSize.Min),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Spacer(
                            modifier =
                                Modifier
                                    .width(3.dp)
                                    .fillMaxHeight()
                                    .background(palette.highlight),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = kindLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.highlight,
                            )
                            Text(
                                text = title,
                                style = MaterialTheme.typography.headlineSmall,
                                color = Ink,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                            if (!subtitle.isNullOrBlank()) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                            Text(
                                text = tracksSummary(tracks),
                                style = MaterialTheme.typography.bodySmall,
                                color = Muted,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                }

                if (tracks.isNotEmpty()) {
                    EditorialDetailPrimaryActions(
                        accent = palette.highlight,
                        onPlay = { actions.play(tracks, 0) },
                        onShuffle = { actions.shuffle(tracks) },
                        modifier = Modifier.padding(top = 16.dp),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 10.dp),
                    ) {
                        EditorialSecondaryChip(
                            icon = DmtIcons.AddToQueue,
                            label = stringResource(R.string.action_queue),
                            accent = palette.highlight,
                            onClick = { actions.enqueue(tracks, title) },
                        )
                    }
                }
            }
        }

        item(key = "compact_tracks_heading") {
            EditorialDetailSectionHeading(
                index = "01",
                title = stringResource(R.string.detail_section_tracks),
                count = tracks.size,
                accent = palette.highlight,
            )
        }

        itemsIndexed(tracks, key = { _, track -> track.id }) { index, track ->
            if (index > 0) {
                Spacer(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Margin)
                            .height(1.dp)
                            .background(Surface2),
                )
            }
            EditorialDetailTrackRow(
                track = track,
                number = null,
                meta = trackSummary(track),
                current = track.id.toString() == nowPlayingId,
                playing = playing,
                hasNote = trackNoteKey(track) in noteKeys,
                accent = palette.highlight,
                onClick = { actions.play(tracks, index) },
                onLongClick = { openTrackMenu(track) },
            )
        }
    }
}

@Composable
private fun rememberCoverInnerParallaxModifier(
    listState: LazyListState,
    scrollRangePx: Float,
    maxShiftDp: Dp,
    scale: Float = 1.09f,
): Modifier {
    val maxShiftPx = with(LocalDensity.current) { maxShiftDp.toPx() }
    return Modifier.graphicsLayer {
        scaleX = scale
        scaleY = scale
        val scrollPx =
            if (listState.firstVisibleItemIndex == 0) {
                listState.firstVisibleItemScrollOffset.toFloat()
            } else {
                scrollRangePx
            }
        translationY =
            coverVerticalParallaxOffset(
                scrollOffsetPx = scrollPx,
                scrollRangePx = scrollRangePx,
                maxShiftPx = maxShiftPx,
            )
    }
}

@Composable
private fun EditorialMosaicArtwork(
    seeds: List<Track>,
    size: Dp,
    modifier: Modifier = Modifier,
    innerParallaxModifier: Modifier = Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .size(size)
                .background(Surface)
                .border(1.dp, Surface2)
                .clipToBounds(),
    ) {
        when {
            seeds.size >= 4 -> {
                Column(
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                    modifier = Modifier.fillMaxSize().background(Ground).then(innerParallaxModifier),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(1.dp),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    ) {
                        Artwork(track = seeds[0], modifier = Modifier.weight(1f).fillMaxHeight())
                        Artwork(track = seeds[1], modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(1.dp),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    ) {
                        Artwork(track = seeds[2], modifier = Modifier.weight(1f).fillMaxHeight())
                        Artwork(track = seeds[3], modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }

            seeds.size >= 2 -> {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(1.dp),
                    modifier = Modifier.fillMaxSize().background(Ground).then(innerParallaxModifier),
                ) {
                    Artwork(track = seeds[0], modifier = Modifier.weight(1f).fillMaxHeight())
                    Artwork(track = seeds[1], modifier = Modifier.weight(1f).fillMaxHeight())
                }
            }

            seeds.size == 1 -> {
                Artwork(track = seeds[0], modifier = Modifier.fillMaxSize().then(innerParallaxModifier))
            }

            else -> {
                DmtIcon(icon = DmtIcons.Playlist, tint = Muted, size = size * 0.36f)
            }
        }
    }
}

@Composable
private fun EditorialDetailParallaxBand(
    palette: CoverPalette,
    listState: LazyListState,
    headerHeightPx: () -> Float,
    onHeaderHeightChanged: (Float) -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .onSizeChanged { onHeaderHeightChanged(it.height.toFloat()) }
                .drawBehind {
                    drawRect(Ground)
                    val range = headerHeightPx()
                    val scrollPx =
                        if (listState.firstVisibleItemIndex == 0) {
                            listState.firstVisibleItemScrollOffset.toFloat()
                        } else {
                            range
                        }
                    val washAlpha = washFadeFraction(scrollPx, range)
                    if (washAlpha > 0.001f) {
                        drawRect(palette.wash.copy(alpha = washAlpha))
                    }
                },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Margin)
                    .padding(top = 18.dp, bottom = 20.dp),
            content = content,
        )
        Spacer(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(palette.hairline.copy(alpha = 0.72f)),
        )
    }
}

@Composable
private fun EditorialDetailPrimaryActions(
    accent: Color,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .weight(1f)
                    .height(IntrinsicSize.Min)
                    .background(lerp(Surface, accent, 0.07f))
                    .border(1.dp, Surface2)
                    .pressable(
                        onClick = {
                            DmtHaptics.click(view, haptics)
                            onPlay()
                        },
                        role = Role.Button,
                        sink = 0.985f,
                        label = stringResource(R.string.action_play),
                    ),
        ) {
            Spacer(modifier = Modifier.width(3.dp).fillMaxHeight().background(accent))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            ) {
                DmtIcon(icon = DmtIcons.Play, tint = accent, size = 18.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.action_play),
                    style = MaterialTheme.typography.titleSmall,
                    color = Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .weight(1f)
                    .background(Surface)
                    .border(1.dp, Surface2)
                    .pressable(
                        onClick = {
                            DmtHaptics.click(view, haptics)
                            onShuffle()
                        },
                        role = Role.Button,
                        sink = 0.985f,
                        label = stringResource(R.string.player_shuffle),
                    )
                    .padding(horizontal = 12.dp, vertical = 12.dp),
        ) {
            DmtIcon(icon = DmtIcons.Shuffle, tint = Ink, size = 18.dp)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.player_shuffle),
                style = MaterialTheme.typography.titleSmall,
                color = Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun EditorialSecondaryChip(
    icon: Int,
    label: String,
    accent: Color,
    highlighted: Boolean = false,
    onClick: () -> Unit,
) {
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    val border = if (highlighted) accent.copy(alpha = 0.5f) else Surface2
    val tint = if (highlighted) accent else Ink
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .background(Surface)
                .border(1.dp, border)
                .pressable(
                    onClick = {
                        DmtHaptics.tick(view, haptics)
                        onClick()
                    },
                    role = Role.Button,
                    sink = 0.96f,
                    label = label,
                )
                .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        DmtIcon(icon = icon, tint = tint, size = 15.dp)
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun EditorialDetailSectionHeading(
    index: String,
    title: String,
    count: Int,
    accent: Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Margin)
                .padding(top = 18.dp, bottom = 10.dp),
    ) {
        Text(text = index, style = Numerals, color = accent)
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = Ink,
            modifier = Modifier.weight(1f),
        )
        Text(text = "$count", style = Numerals, color = Muted)
    }
}

@Composable
private fun EditorialDetailTrackRow(
    track: Track,
    number: Int?,
    meta: String,
    current: Boolean,
    playing: Boolean,
    hasNote: Boolean,
    accent: Color,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .pressable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                    sink = 0.985f,
                    label = track.title,
                ),
    ) {
        Spacer(
            modifier =
                Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(if (current) accent else Color.Transparent),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f).padding(start = 13.dp, end = Margin, top = 10.dp, bottom = 10.dp),
        ) {
            if (number != null) {
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier.size(width = 32.dp, height = 38.dp),
                ) {
                    if (current) {
                        PlayingBars(playing = playing, color = accent, modifier = Modifier.size(14.dp))
                    } else {
                        Text(text = "%02d".format(number), style = Numerals, color = Muted)
                    }
                }
            } else {
                Artwork(
                    track = track,
                    modifier = Modifier.size(44.dp).border(1.dp, Surface2),
                )
                Spacer(modifier = Modifier.width(12.dp))
            }
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (current) accent else Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (current && number == null) {
                        PlayingBars(
                            playing = playing,
                            color = accent,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                    if (hasNote) {
                        DmtIcon(icon = DmtIcons.Note, tint = accent, size = 13.dp)
                    }
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = Muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            trailing?.invoke()
        }
    }
}
