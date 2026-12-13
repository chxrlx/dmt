package dev.jyotiraditya.dmt.presentation.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.core.model.Track
import dev.jyotiraditya.dmt.domain.model.Artist
import dev.jyotiraditya.dmt.domain.model.Folder
import dev.jyotiraditya.dmt.domain.model.Genre
import dev.jyotiraditya.dmt.domain.model.LibrarySort
import dev.jyotiraditya.dmt.domain.model.albumHasAnyNote
import dev.jyotiraditya.dmt.domain.model.filterAnnotatedAlbums
import dev.jyotiraditya.dmt.domain.model.trackNoteKey
import dev.jyotiraditya.dmt.presentation.main.LocalContentBottom
import dev.jyotiraditya.dmt.presentation.navigation.Destination
import dev.jyotiraditya.dmt.presentation.navigation.Shelf
import dev.jyotiraditya.dmt.presentation.nowplaying.rememberWantsPlayback
import dev.jyotiraditya.dmt.presentation.settings.display
import dev.jyotiraditya.dmt.ui.components.Artwork
import dev.jyotiraditya.dmt.ui.components.CoverTile
import dev.jyotiraditya.dmt.ui.components.DmtIcon
import dev.jyotiraditya.dmt.ui.components.EmptyState
import dev.jyotiraditya.dmt.ui.components.RowPlaceholders
import dev.jyotiraditya.dmt.ui.components.SearchBox
import dev.jyotiraditya.dmt.ui.components.TextLink
import dev.jyotiraditya.dmt.ui.components.TrackRow
import dev.jyotiraditya.dmt.ui.components.WordToggle
import dev.jyotiraditya.dmt.ui.components.pressable
import dev.jyotiraditya.dmt.ui.icons.DmtIcons
import dev.jyotiraditya.dmt.ui.motion.sharedElement
import dev.jyotiraditya.dmt.ui.theme.Ground
import dev.jyotiraditya.dmt.ui.theme.Ink
import dev.jyotiraditya.dmt.ui.theme.LocalCoverPalette
import dev.jyotiraditya.dmt.ui.theme.Margin
import dev.jyotiraditya.dmt.ui.theme.Muted
import dev.jyotiraditya.dmt.ui.theme.Numerals
import dev.jyotiraditya.dmt.ui.theme.Surface
import dev.jyotiraditya.dmt.ui.theme.Surface2
import dev.jyotiraditya.dmt.util.DmtHaptics
import dev.jyotiraditya.dmt.util.LocalHapticsEnabled
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Interpolates horizontal tab bounds `(left, right)` in real time for a pager position & offset. */
internal fun pagerIndicatorBounds(
    tabBounds: Map<Int, Pair<Float, Float>>,
    currentPage: Int,
    offsetFraction: Float,
): Pair<Float, Float>? {
    val base = tabBounds[currentPage] ?: return null
    val offset = if (offsetFraction.isFinite()) offsetFraction.coerceIn(-1f, 1f) else 0f
    if (offset == 0f) return base

    val targetPage = if (offset > 0f) currentPage + 1 else currentPage - 1
    val target = tabBounds[targetPage] ?: return base
    val t = if (offset > 0f) offset else -offset
    val left = base.first + (target.first - base.first) * t
    val right = base.second + (target.second - base.second) * t
    return left to right
}

/**
 * Reorganized flat Editorial library: live swipeable shelves via [HorizontalPager], ephemeral
 * pager-coupled tab indicator synchronized with the active cover palette, artwork-backed artist
 * rows, 2x/3x album grid toggle, and animated item reorderings.
 */
@Composable
internal fun EditorialLibraryContent(
    shelf: Shelf,
    onShelf: (Shelf) -> Unit,
    state: LibraryUiState,
    search: TextFieldState,
    viewModel: LibraryViewModel,
    onOpen: (Destination) -> Unit,
) {
    val library = state.library
    val shelves =
        remember(library.genres.isNotEmpty(), library.folders.isNotEmpty()) {
            Shelf.entries.filter {
                when (it) {
                    Shelf.GENRES -> library.genres.isNotEmpty()

                    Shelf.FOLDERS,
                    Shelf.PLAYLISTS,
                    -> library.folders.isNotEmpty()

                    else -> true
                }
            }
        }
    val initialPage = shelves.indexOf(shelf).coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = initialPage) { shelves.size }
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    val playing = rememberWantsPlayback()
    val openTrackMenu = rememberTrackMenu(trackMenuNavigation(onOpen))
    var actions by remember { mutableStateOf<Pair<String, List<Track>>?>(null) }

    LaunchedEffect(shelf, shelves) {
        val target = shelves.indexOf(shelf)
        if (target >= 0 && target != pagerState.currentPage && !pagerState.isScrollInProgress) {
            pagerState.scrollToPage(target)
        }
    }

    LaunchedEffect(pagerState.settledPage, shelves) {
        val settled = shelves.getOrNull(pagerState.settledPage)
        if (settled != null && settled != shelf) {
            DmtHaptics.tick(view, haptics)
            onShelf(settled)
        }
    }

    actions?.let { (title, tracks) ->
        ActionSheet(
            title = title,
            tracks = tracks,
            actions = viewModel,
            onDismiss = { actions = null },
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        EditorialLibraryHead(
            state = state,
            search = search,
            shelves = shelves,
            pagerState = pagerState,
            onSelectTab = { index ->
                DmtHaptics.tick(view, haptics)
                scope.launch { pagerState.animateScrollToPage(index) }
            },
        )

        AnimatedContent(
            targetState = state.results.searching,
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
            label = "editorialSearchMode",
            modifier = Modifier.weight(1f),
        ) { searching ->
            if (searching) {
                LazyColumn(contentPadding = PaddingValues(bottom = LocalContentBottom.current)) {
                    results(state, playing, viewModel, onOpen, openTrackMenu)
                }
            } else {
                HorizontalPager(
                    state = pagerState,
                    key = { index -> shelves[index].name },
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    when (shelves[page]) {
                        Shelf.ALBUMS ->
                            EditorialAlbumsShelf(
                                state = state,
                                onOpen = onOpen,
                                onAlbumLongClick = { albumName, tracks ->
                                    actions = albumName to tracks
                                },
                            )

                        Shelf.ARTISTS ->
                            EditorialArtistsLibraryShelf(
                                artists = state.results.artists,
                                onOpenArtist = { onOpen(Destination.Artist(it)) },
                                onLongClickArtist = { artist ->
                                    actions = artist.name to artist.tracks
                                },
                            )

                        Shelf.TRACKS ->
                            EditorialTracksShelf(
                                state = state,
                                playing = playing,
                                viewModel = viewModel,
                                openTrackMenu = openTrackMenu,
                            )

                        Shelf.GENRES ->
                            EditorialGenresShelf(
                                genres = state.results.genres,
                                onOpenGenre = { onOpen(Destination.Genre(it)) },
                                onLongClickGenre = { genre ->
                                    actions = genre.name to genre.tracks
                                },
                            )

                        Shelf.FOLDERS ->
                            EditorialFoldersShelf(
                                folders = state.results.folders,
                                onOpenFolder = { onOpen(Destination.Folder(it)) },
                                onLongClickFolder = { label, tracks ->
                                    actions = label to tracks
                                },
                            )

                        Shelf.PLAYLISTS ->
                            LazyColumn(
                                contentPadding = PaddingValues(bottom = LocalContentBottom.current),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                playlists(state.playlists, viewModel, onOpen)
                            }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorialLibraryHead(
    state: LibraryUiState,
    search: TextFieldState,
    shelves: List<Shelf>,
    pagerState: PagerState,
    onSelectTab: (Int) -> Unit,
) {
    val coverPalette = LocalCoverPalette.current
    val scrollState = rememberScrollState()
    val tabBounds = remember { mutableStateMapOf<Int, Pair<Float, Float>>() }
    val barAlpha = remember { Animatable(0f) }
    val barScale = remember { Animatable(0f) }
    var hasScrolledOnce by remember { mutableStateOf(false) }

    LaunchedEffect(pagerState.currentPage, shelves) {
        val bounds = tabBounds[pagerState.currentPage] ?: return@LaunchedEffect
        val tabCenter = (bounds.first + bounds.second) / 2f
        val targetScroll = (tabCenter - scrollState.viewportSize / 2f).toInt().coerceAtLeast(0)
        scrollState.animateScrollTo(targetScroll, tween(260, easing = FastOutSlowInEasing))
    }

    LaunchedEffect(pagerState.isScrollInProgress) {
        if (pagerState.isScrollInProgress) {
            hasScrolledOnce = true
            barAlpha.snapTo(1f)
            barScale.snapTo(1f)
        } else if (hasScrolledOnce) {
            delay(200L)
            coroutineScope {
                launch { barScale.animateTo(0f, tween(340, easing = FastOutSlowInEasing)) }
                launch { barAlpha.animateTo(0f, tween(320, easing = FastOutSlowInEasing)) }
            }
        }
    }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(Ground)
                .padding(top = 10.dp),
    ) {
        SearchBox(
            state = search,
            hint = stringResource(R.string.search_hint),
            modifier = Modifier.padding(horizontal = Margin),
        )
        AnimatedVisibility(
            visible = search.text.isBlank(),
            enter = expandVertically(tween(220)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(140)),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(scrollState)
                        .padding(horizontal = Margin)
                        .padding(top = 6.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    shelves.forEachIndexed { index, item ->
                        val selected = index == pagerState.currentPage
                        val textColor by
                            animateColorAsState(
                                targetValue = if (selected) Ink else Muted,
                                animationSpec = tween(180),
                                label = "libTabInk",
                            )
                        val count = shelfItemCount(state, item)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier =
                                Modifier
                                    .onGloballyPositioned { coords ->
                                        val x = coords.positionInParent().x
                                        tabBounds[index] = x to (x + coords.size.width)
                                    }
                                    .pressable(
                                        onClick = { onSelectTab(index) },
                                        role = Role.Tab,
                                        label = stringResource(item.label),
                                    )
                                    .padding(vertical = 12.dp),
                        ) {
                            Text(
                                text = stringResource(item.label),
                                style = MaterialTheme.typography.titleSmall,
                                color = textColor,
                            )
                            if (count > 0) {
                                Text(
                                    text = "$count",
                                    style = Numerals,
                                    color = if (selected) coverPalette.highlight else Muted.copy(alpha = 0.7f),
                                )
                            }
                        }
                    }
                }
                Canvas(modifier = Modifier.matchParentSize()) {
                    val alpha = barAlpha.value
                    val scale = barScale.value
                    if (alpha > 0.01f && scale > 0.01f) {
                        val bounds =
                            pagerIndicatorBounds(
                                tabBounds = tabBounds,
                                currentPage = pagerState.currentPage,
                                offsetFraction = pagerState.currentPageOffsetFraction,
                            ) ?: return@Canvas
                        val center = (bounds.first + bounds.second) / 2f
                        val halfWidth = ((bounds.second - bounds.first) / 2f) * scale
                        if (halfWidth > 0.5f) {
                            val strokeHeight = 2.dp.toPx()
                            val bottomMargin = 4.dp.toPx()
                            drawRect(
                                color = coverPalette.highlight.copy(alpha = alpha),
                                topLeft = Offset(center - halfWidth, size.height - bottomMargin - strokeHeight),
                                size = Size(halfWidth * 2f, strokeHeight),
                            )
                        }
                    }
                }
            }
        }
        Spacer(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(coverPalette.hairline.copy(alpha = 0.55f)),
        )
    }
}

private fun shelfItemCount(state: LibraryUiState, shelf: Shelf): Int =
    when (shelf) {
        Shelf.TRACKS -> state.library.tracks.size
        Shelf.ALBUMS -> state.library.albums.size
        Shelf.ARTISTS -> state.library.artists.size
        Shelf.GENRES -> state.library.genres.size
        Shelf.FOLDERS -> state.library.folders.size
        Shelf.PLAYLISTS -> state.playlists.size
    }

@Composable
private fun EditorialAlbumsShelf(
    state: LibraryUiState,
    onOpen: (Destination) -> Unit,
    onAlbumLongClick: (String, List<Track>) -> Unit,
) {
    val coverPalette = LocalCoverPalette.current
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current

    if (state.scanning && state.library.albums.isEmpty()) {
        LazyColumn(contentPadding = PaddingValues(bottom = LocalContentBottom.current)) {
            item { RowPlaceholders(text = stringResource(R.string.library_scanning)) }
        }
        return
    }
    if (state.library.albums.isEmpty()) {
        LazyColumn(contentPadding = PaddingValues(bottom = LocalContentBottom.current)) {
            item {
                EmptyState(
                    title = stringResource(R.string.home_empty_title),
                    body = stringResource(state.sourceMode.display.noTracks),
                    modifier = Modifier.padding(horizontal = Margin, vertical = 20.dp),
                )
            }
        }
        return
    }

    var onlyAnnotated by rememberSaveable { mutableStateOf(false) }
    var viewingDiary by rememberSaveable { mutableStateOf(false) }
    var gridColumns by rememberSaveable { mutableIntStateOf(2) }
    val annotatedAlbums =
        remember(state.results.albums, state.noteKeys) {
            filterAnnotatedAlbums(state.results.albums, state.noteKeys)
        }
    val activeFilter = onlyAnnotated && state.noteKeys.isNotEmpty()
    val shownAlbums = if (activeFilter) annotatedAlbums else state.results.albums

    if (viewingDiary) {
        SleeveDiarySheet(
            notes = state.allNotes,
            library = state.library,
            onOpenAlbum = { albumId ->
                viewingDiary = false
                onOpen(Destination.Album(albumId))
            },
            onDismiss = { viewingDiary = false },
        )
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(gridColumns),
        horizontalArrangement = Arrangement.spacedBy(if (gridColumns == 3) 10.dp else 14.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        contentPadding =
            PaddingValues(
                start = Margin,
                end = Margin,
                top = 12.dp,
                bottom = LocalContentBottom.current,
            ),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "editorial_albums_bar", span = { GridItemSpan(maxLineSpan) }) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (state.noteKeys.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        WordToggle(
                            label = stringResource(R.string.sleeve_notes_filter_all),
                            on = !activeFilter,
                            onClick = { onlyAnnotated = false },
                            field = Ground,
                        )
                        WordToggle(
                            label =
                                stringResource(
                                    R.string.sleeve_notes_filter_annotated,
                                    annotatedAlbums.size,
                                ),
                            on = activeFilter,
                            onClick = { onlyAnnotated = !onlyAnnotated },
                            field = Ground,
                        )
                    }
                    TextLink(
                        label = stringResource(R.string.sleeve_notes_diary_link),
                        onClick = { viewingDiary = true },
                        color = coverPalette.highlight,
                    )
                } else {
                    Text(
                        text =
                            pluralStringResource(
                                R.plurals.count_albums,
                                shownAlbums.size,
                                shownAlbums.size,
                            ),
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                        modifier = Modifier.weight(1f),
                    )
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier
                            .background(Surface)
                            .border(1.dp, Surface2)
                            .pressable(
                                onClick = {
                                    DmtHaptics.tick(view, haptics)
                                    gridColumns = if (gridColumns == 2) 3 else 2
                                },
                                role = Role.Button,
                                sink = 0.94f,
                                label = stringResource(R.string.library_grid_toggle),
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.library_grid_density, gridColumns),
                        style = Numerals,
                        color = coverPalette.highlight,
                    )
                }
            }
        }

        items(shownAlbums, key = { it.id }) { album ->
            CoverTile(
                cover = album.tracks.firstOrNull(),
                title = album.name,
                subtitle = album.artist,
                titleLines = 2,
                hasNote = albumHasAnyNote(album, state.noteKeys),
                onClick = { onOpen(Destination.Album(album.id)) },
                onLongClick = { onAlbumLongClick(album.name, album.tracks) },
                coverModifier =
                    Modifier
                        .border(1.dp, Surface2)
                        .sharedElement(albumCoverKey(album.id)),
                modifier = Modifier.animateItem(),
            )
        }
    }
}

@Composable
private fun EditorialArtistsLibraryShelf(
    artists: List<Artist>,
    onOpenArtist: (String) -> Unit,
    onLongClickArtist: (Artist) -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(bottom = LocalContentBottom.current),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(artists, key = { _, artist -> artist.name }) { index, artist ->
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
                            onClick = { onOpenArtist(artist.name) },
                            onLongClick = { onLongClickArtist(artist) },
                            sink = 0.985f,
                            label = artist.name,
                        )
                        .padding(horizontal = Margin, vertical = 10.dp),
            ) {
                Artwork(
                    track = artist.tracks.firstOrNull(),
                    modifier = Modifier.size(50.dp).border(1.dp, Surface2),
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = artist.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = artistSummary(artist),
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                DmtIcon(icon = DmtIcons.ChevronRight, tint = Muted, size = 18.dp)
            }
        }
    }
}

@Composable
private fun EditorialTracksShelf(
    state: LibraryUiState,
    playing: Boolean,
    viewModel: LibraryViewModel,
    openTrackMenu: (Track) -> Unit,
) {
    val coverPalette = LocalCoverPalette.current
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    val tracks = state.library.tracks

    LazyColumn(
        contentPadding = PaddingValues(bottom = LocalContentBottom.current),
        modifier = Modifier.fillMaxSize(),
    ) {
        when {
            state.scanning && tracks.isEmpty() -> {
                item { RowPlaceholders(text = stringResource(R.string.library_scanning)) }
            }

            tracks.isEmpty() -> {
                item {
                    EmptyState(
                        title = stringResource(R.string.home_empty_title),
                        body = stringResource(state.sourceMode.display.noTracks),
                        modifier = Modifier.padding(horizontal = Margin, vertical = 20.dp),
                    )
                }
            }

            else -> {
                val shown = state.results.tracks
                item(key = "editorial_tracks_actions") {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = Margin).padding(top = 12.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier =
                                    Modifier
                                        .weight(1f)
                                        .height(IntrinsicSize.Min)
                                        .background(lerp(Surface, coverPalette.highlight, 0.06f))
                                        .border(1.dp, Surface2)
                                        .pressable(
                                            onClick = {
                                                DmtHaptics.click(view, haptics)
                                                viewModel.play(shown, 0)
                                            },
                                            role = Role.Button,
                                            sink = 0.985f,
                                            label = stringResource(R.string.action_play),
                                        ),
                            ) {
                                Spacer(
                                    modifier =
                                        Modifier
                                            .width(3.dp)
                                            .fillMaxHeight()
                                            .background(coverPalette.highlight),
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                                ) {
                                    DmtIcon(
                                        icon = DmtIcons.Play,
                                        tint = coverPalette.highlight,
                                        size = 18.dp,
                                    )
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
                                                viewModel.shuffle(shown)
                                            },
                                            role = Role.Button,
                                            sink = 0.985f,
                                            label = stringResource(R.string.player_shuffle),
                                        )
                                        .padding(horizontal = 12.dp, vertical = 11.dp),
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

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        ) {
                            Text(
                                text = tracksSummary(tracks),
                                style = MaterialTheme.typography.bodySmall,
                                color = Muted,
                                modifier = Modifier.weight(1f),
                            )
                            var sorting by remember { mutableStateOf(false) }
                            TextLink(
                                label = stringResource(R.string.sort_by, stringResource(state.sort.labelRes())),
                                onClick = { sorting = true },
                                color = coverPalette.highlight,
                            )
                            if (sorting) {
                                SortSheet(
                                    selected = state.sort,
                                    options = LibrarySort.options(state.sourceMode),
                                    onPick = viewModel::sortBy,
                                    onDismiss = { sorting = false },
                                )
                            }
                        }
                    }
                }

                itemsIndexed(shown, key = { _, track -> track.id }) { index, track ->
                    TrackRow(
                        track = track,
                        meta = trackSummary(track),
                        current = track.id.toString() == state.nowPlayingId,
                        playing = playing,
                        hasNote = trackNoteKey(track) in state.noteKeys,
                        onClick = { viewModel.play(shown, index) },
                        onLongClick = { openTrackMenu(track) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorialGenresShelf(
    genres: List<Genre>,
    onOpenGenre: (String) -> Unit,
    onLongClickGenre: (Genre) -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(bottom = LocalContentBottom.current),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(genres, key = { _, genre -> genre.name }) { index, genre ->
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
                            onClick = { onOpenGenre(genre.name) },
                            onLongClick = { onLongClickGenre(genre) },
                            sink = 0.985f,
                            label = genre.name,
                        )
                        .padding(horizontal = Margin, vertical = 14.dp),
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = genre.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = tracksSummary(genre.tracks),
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                DmtIcon(icon = DmtIcons.ChevronRight, tint = Muted, size = 18.dp)
            }
        }
    }
}

@Composable
private fun EditorialFoldersShelf(
    folders: List<Folder>,
    onOpenFolder: (String) -> Unit,
    onLongClickFolder: (String, List<Track>) -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(bottom = LocalContentBottom.current),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(folders, key = { _, folder -> folder.path }) { index, folder ->
            val title = folderTitle(folder)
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
                            onClick = { onOpenFolder(folder.path) },
                            onLongClick = { onLongClickFolder(title, folder.tracks) },
                            sink = 0.985f,
                            label = title,
                        )
                        .padding(horizontal = Margin, vertical = 14.dp),
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = folderSummary(folder),
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                DmtIcon(icon = DmtIcons.ChevronRight, tint = Muted, size = 18.dp)
            }
        }
    }
}
