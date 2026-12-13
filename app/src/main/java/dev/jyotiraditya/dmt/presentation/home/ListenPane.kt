package dev.jyotiraditya.dmt.presentation.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.core.common.rememberMinuteClock
import dev.jyotiraditya.dmt.core.model.Track
import dev.jyotiraditya.dmt.domain.model.Album
import dev.jyotiraditya.dmt.domain.model.AppUiStyle
import dev.jyotiraditya.dmt.domain.model.DmtStats
import dev.jyotiraditya.dmt.domain.model.HomeSection
import dev.jyotiraditya.dmt.domain.model.asCredit
import dev.jyotiraditya.dmt.presentation.library.TrackMenuNavigation
import dev.jyotiraditya.dmt.presentation.library.artistSummary
import dev.jyotiraditya.dmt.presentation.library.rememberTrackMenu
import dev.jyotiraditya.dmt.presentation.main.LocalContentBottom
import dev.jyotiraditya.dmt.presentation.nowplaying.rememberWantsPlayback
import dev.jyotiraditya.dmt.presentation.settings.HomeSignatureSheet
import dev.jyotiraditya.dmt.presentation.settings.display
import dev.jyotiraditya.dmt.ui.components.Artwork
import dev.jyotiraditya.dmt.ui.components.Block
import dev.jyotiraditya.dmt.ui.components.CoverTile
import dev.jyotiraditya.dmt.ui.components.DmtIcon
import dev.jyotiraditya.dmt.ui.components.EmptyState
import dev.jyotiraditya.dmt.ui.components.IconTap
import dev.jyotiraditya.dmt.ui.components.SectionHeading
import dev.jyotiraditya.dmt.ui.components.ShelfPlaceholders
import dev.jyotiraditya.dmt.ui.components.TextLink
import dev.jyotiraditya.dmt.ui.components.TrackRow
import dev.jyotiraditya.dmt.ui.components.pressable
import dev.jyotiraditya.dmt.ui.icons.DmtIcons
import dev.jyotiraditya.dmt.ui.theme.Ink
import dev.jyotiraditya.dmt.ui.theme.LocalAccent
import dev.jyotiraditya.dmt.ui.theme.LocalUiStyle
import dev.jyotiraditya.dmt.ui.theme.Margin
import dev.jyotiraditya.dmt.ui.theme.Muted
import dev.jyotiraditya.dmt.ui.theme.Surface
import dev.jyotiraditya.dmt.ui.theme.Surface2
import dev.jyotiraditya.dmt.util.DmtHaptics
import dev.jyotiraditya.dmt.util.LocalHapticsEnabled
import dev.jyotiraditya.dmt.util.asHoursMinutes
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

private const val MOST_PLAYED = 5
private val COVER = 156.dp

/** The home page: a greeting, then shelves of repeats, most played, artists and unplayed tracks. */
@Composable
fun ListenPane(
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenSources: () -> Unit,
    onOpenCapsule: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val shelves = state.shelves
    val openTrackMenu =
        rememberTrackMenu(TrackMenuNavigation(openAlbum = onOpenAlbum, openArtist = onOpenArtist))
    val playing = rememberWantsPlayback()
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    var customizing by remember { mutableStateOf(false) }
    var crateStack by remember { mutableStateOf<List<Album>?>(null) }

    if (customizing) {
        HomeSignatureSheet(
            greetingName = state.greetingName,
            greetingTagline = state.greetingTagline,
            homeOrder = state.homeOrder,
            hiddenSections = state.hiddenHomeSections,
            onSave = viewModel::updateHomeCustomization,
            onDismiss = { customizing = false },
        )
    }

    crateStack?.let { initialAlbums ->
        CrateDiggingSheet(
            initialAlbums = initialAlbums,
            playCounts = state.stats.counts,
            onReshuffle = viewModel::digCrate,
            onPlayAlbum = viewModel::playAlbum,
            onOpenAlbum = onOpenAlbum,
            onDismiss = { crateStack = null },
        )
    }

    if (LocalUiStyle.current == AppUiStyle.EDITORIAL) {
        EditorialListenContent(
            state = state,
            playing = playing,
            onShuffleAll = viewModel::shuffleAll,
            onOpenLibrary = onOpenLibrary,
            onOpenCapsule = onOpenCapsule,
            onCustomize = { customizing = true },
            onDigCrate = { crateStack = viewModel.digCrate().takeIf { it.isNotEmpty() } },
            onOpenAlbum = onOpenAlbum,
            onPlayAlbum = viewModel::playAlbum,
            onOpenArtist = onOpenArtist,
            onOpenSources = onOpenSources,
            onPlayTracks = viewModel::play,
            onTrackMenu = openTrackMenu,
        )
        return
    }

    LazyColumn(contentPadding = PaddingValues(bottom = LocalContentBottom.current)) {
        item(key = "greeting") {
            Greeting(
                stats = state.stats,
                trackCount = state.tracks.size,
                greetingName = state.greetingName,
                greetingTagline = state.greetingTagline,
                onShuffleAll = viewModel::shuffleAll,
                onOpenLibrary = onOpenLibrary,
                onOpenCapsule = onOpenCapsule,
                onCustomize = { customizing = true },
            )
        }
        if (state.albums.isNotEmpty()) {
            item(key = "crate_digging") {
                val previews = remember(state.albums) { state.albums.take(3) }
                CrateDiggingCard(
                    previewAlbums = previews,
                    onClick = {
                        DmtHaptics.click(view, haptics)
                        crateStack = viewModel.digCrate().takeIf { it.isNotEmpty() }
                    },
                    modifier = Modifier.padding(horizontal = Margin).padding(top = 18.dp),
                )
            }
        }

        when {
            state.scanning && state.tracks.isEmpty() ->
                item {
                    ShelfPlaceholders(
                        text = stringResource(R.string.library_scanning),
                        cover = COVER,
                    )
                }

            state.tracks.isEmpty() ->
                item {
                    EmptyState(
                        title = stringResource(R.string.home_empty_title),
                        body = stringResource(state.sourceMode.display.noTracks),
                        modifier = Modifier.padding(horizontal = Margin),
                        action = {
                            Block(
                                label = stringResource(R.string.home_empty_action),
                                onClick = onOpenSources,
                            )
                        },
                    )
                }

            else -> {
                val visibleSections =
                    state.homeOrder.filterNot { it in state.hiddenHomeSections }
                if (visibleSections.isEmpty()) {
                    item(key = "all_hidden") {
                        Column(
                            modifier = Modifier.padding(horizontal = Margin, vertical = 28.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.home_customize_all_hidden),
                                style = MaterialTheme.typography.bodyLarge,
                                color = Muted,
                            )
                            TextLink(
                                label = stringResource(R.string.home_customize_show_sections),
                                onClick = { customizing = true },
                            )
                        }
                    }
                } else {
                    visibleSections.forEach { section ->
                        when (section) {
                            HomeSection.ON_REPEAT ->
                                if (state.onRepeat.isNotEmpty()) {
                                    item(key = "repeat") {
                                        val heading =
                                            if (state.played) {
                                                R.string.home_on_repeat
                                            } else {
                                                R.string.home_recent
                                            }
                                        SectionHeading(stringResource(heading))
                                        CoverShelf(
                                            items = state.onRepeat,
                                            key = { it.id },
                                            cover = { it.tracks.first() },
                                            title = { it.name },
                                            meta = { it.artist },
                                            onClick = { onOpenAlbum(it.id) },
                                        )
                                    }
                                }

                            HomeSection.MOST_PLAYED ->
                                if (shelves.tracks.isNotEmpty()) {
                                    item(key = "most") {
                                        SectionHeading(stringResource(R.string.home_most_played))
                                    }
                                    itemsIndexed(
                                        shelves.tracks.take(MOST_PLAYED),
                                        key = { _, t -> "most:${t.id}" },
                                    ) { index, track ->
                                        TrackRow(
                                            track = track,
                                            meta = track.artist.asCredit(),
                                            current = track.id.toString() == state.nowPlayingId,
                                            playing = playing,
                                            onClick = { viewModel.play(shelves.tracks, index) },
                                            onLongClick = { openTrackMenu(track) },
                                        )
                                    }
                                }

                            HomeSection.ARTISTS ->
                                if (shelves.artists.isNotEmpty()) {
                                    item(key = "artists") {
                                        SectionHeading(stringResource(R.string.home_artists))
                                        CoverShelf(
                                            items = shelves.artists,
                                            key = { it.name },
                                            cover = { it.tracks.first() },
                                            title = { it.name },
                                            meta = { artistSummary(it) },
                                            onClick = { onOpenArtist(it.name) },
                                        )
                                    }
                                }

                            HomeSection.NOT_HEARD ->
                                if (shelves.fresh.isNotEmpty()) {
                                    item(key = "fresh") {
                                        SectionHeading(stringResource(R.string.home_not_heard))
                                        CoverShelf(
                                            items = shelves.fresh,
                                            key = { it.id },
                                            cover = { it },
                                            title = { it.title },
                                            meta = { it.artist.asCredit() },
                                            onClick = { track ->
                                                viewModel.play(
                                                    shelves.fresh,
                                                    shelves.fresh.indexOf(track),
                                                )
                                            },
                                        )
                                    }
                                }
                        }
                    }
                }
            }
        }
    }
}

/** The time of day's greeting, optional signature, listening totals, and the shuffle action. */
@Composable
private fun Greeting(
    stats: DmtStats,
    trackCount: Int,
    greetingName: String,
    greetingTagline: String,
    onShuffleAll: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenCapsule: () -> Unit,
    onCustomize: () -> Unit,
) {
    val now by rememberMinuteClock()
    val part =
        when (now.toLocalDateTime(TimeZone.currentSystemDefault()).hour) {
            in 5..11 -> R.string.home_greeting_morning
            in 12..16 -> R.string.home_greeting_afternoon
            in 17..21 -> R.string.home_greeting_evening
            else -> R.string.home_greeting_night
        }
    val greetingText =
        if (greetingName.isNotBlank()) {
            stringResource(R.string.home_greeting_named, stringResource(part), greetingName)
        } else {
            stringResource(part)
        }
    Column(modifier = Modifier.padding(horizontal = Margin).padding(top = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = greetingText,
                style = MaterialTheme.typography.headlineLarge,
                color = Ink,
                modifier = Modifier.weight(1f),
            )
            IconTap(
                icon = DmtIcons.Settings,
                description = stringResource(R.string.home_customize),
                onClick = onCustomize,
                ink = Muted,
                size = 40.dp,
                iconSize = 20.dp,
            )
        }
        if (greetingTagline.isNotBlank()) {
            Text(
                text = greetingTagline,
                style = MaterialTheme.typography.titleMedium,
                color = LocalAccent.current.highlight,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        val plays = stats.counts.values.sum()
        Text(
            text =
                if (stats.totalMs > 60_000L) {
                    stringResource(
                        R.string.home_greeting_together,
                        stats.totalMs.asHoursMinutes(),
                        pluralStringResource(R.plurals.count_plays, plays, plays),
                    )
                } else {
                    pluralStringResource(R.plurals.home_greeting_waiting, trackCount, trackCount)
                },
            style = MaterialTheme.typography.bodyLarge,
            color = Muted,
            modifier = Modifier.padding(top = if (greetingTagline.isNotBlank()) 4.dp else 6.dp),
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 20.dp),
        ) {
            if (trackCount > 0) {
                Block(
                    label = stringResource(R.string.home_shuffle_all),
                    icon = DmtIcons.Shuffle,
                    onClick = onShuffleAll,
                )
                TextLink(label = stringResource(R.string.home_see_library), onClick = onOpenLibrary)
            }
            TextLink(label = stringResource(R.string.capsule_title), onClick = onOpenCapsule)
        }
    }
}

/** A horizontally scrolling row of covers with captions. */
@Composable
private fun <T : Any> CoverShelf(
    items: List<T>,
    key: (T) -> Any,
    cover: (T) -> Track,
    title: (T) -> String,
    meta: @Composable (T) -> String,
    onClick: (T) -> Unit,
    size: Dp = COVER,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(horizontal = Margin),
    ) {
        items(items, key = key) { item ->
            CoverTile(
                cover = cover(item),
                title = title(item),
                subtitle = meta(item),
                onClick = { onClick(item) },
                modifier = Modifier.width(size),
            )
        }
    }
}

/** Compact record-crate card that launches interactive crate digging on Listen. */
@Composable
private fun CrateDiggingCard(
    previewAlbums: List<Album>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .fillMaxWidth()
                .background(Surface)
                .border(1.dp, Surface2)
                .pressable(onClick = onClick, sink = 0.985f, label = stringResource(R.string.crate_title))
                .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Box(modifier = Modifier.size(width = 62.dp, height = 46.dp), contentAlignment = Alignment.CenterStart) {
            previewAlbums.reversed().forEachIndexed { idx, album ->
                val reverseIdx = previewAlbums.size - 1 - idx
                Artwork(
                    track = album.tracks.firstOrNull(),
                    modifier =
                        Modifier.size(44.dp)
                            .offset(x = (reverseIdx * 9).dp)
                            .border(1.dp, Surface),
                )
            }
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.crate_title),
                style = MaterialTheme.typography.titleMedium,
                color = Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.crate_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        DmtIcon(icon = DmtIcons.Disc, tint = LocalAccent.current.highlight, size = 22.dp)
    }
}
