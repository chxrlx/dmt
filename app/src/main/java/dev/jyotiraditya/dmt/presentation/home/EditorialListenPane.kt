package dev.jyotiraditya.dmt.presentation.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.unit.dp
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.core.common.rememberMinuteClock
import dev.jyotiraditya.dmt.core.model.Track
import dev.jyotiraditya.dmt.domain.model.Album
import dev.jyotiraditya.dmt.domain.model.Artist
import dev.jyotiraditya.dmt.domain.model.DmtStats
import dev.jyotiraditya.dmt.domain.model.HomeSection
import dev.jyotiraditya.dmt.domain.model.asCredit
import dev.jyotiraditya.dmt.presentation.library.artistSummary
import dev.jyotiraditya.dmt.presentation.main.LocalContentBottom
import dev.jyotiraditya.dmt.presentation.settings.display
import dev.jyotiraditya.dmt.ui.components.Artwork
import dev.jyotiraditya.dmt.ui.components.Block
import dev.jyotiraditya.dmt.ui.components.DmtIcon
import dev.jyotiraditya.dmt.ui.components.EmptyState
import dev.jyotiraditya.dmt.ui.components.IconTap
import dev.jyotiraditya.dmt.ui.components.PlayingBars
import dev.jyotiraditya.dmt.ui.components.ShelfPlaceholders
import dev.jyotiraditya.dmt.ui.components.TextLink
import dev.jyotiraditya.dmt.ui.components.pressable
import dev.jyotiraditya.dmt.ui.icons.DmtIcons
import dev.jyotiraditya.dmt.ui.theme.Ground
import dev.jyotiraditya.dmt.ui.theme.Ink
import dev.jyotiraditya.dmt.ui.theme.LocalCoverPalette
import dev.jyotiraditya.dmt.ui.theme.Margin
import dev.jyotiraditya.dmt.ui.theme.Muted
import dev.jyotiraditya.dmt.ui.theme.Night
import dev.jyotiraditya.dmt.ui.theme.Numerals
import dev.jyotiraditya.dmt.ui.theme.Surface
import dev.jyotiraditya.dmt.ui.theme.Surface2
import dev.jyotiraditya.dmt.util.DmtHaptics
import dev.jyotiraditya.dmt.util.LocalHapticsEnabled
import dev.jyotiraditya.dmt.util.asHoursMinutes
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

private const val EDITORIAL_MOST_PLAYED = 5
private val EDITORIAL_ALBUM_CARD_WIDTH = 172.dp
private val EDITORIAL_ARTIST_CARD_WIDTH = 228.dp
private val EDITORIAL_DISCOVERY_CARD_WIDTH = 268.dp

/**
 * Computes continuous vertical parallax shift inside a clipped square cover frame across the full
 * [scrollRangePx] of a scrolling header, avoiding mid-scroll clamp walls.
 */
internal fun coverVerticalParallaxOffset(
    scrollOffsetPx: Float,
    scrollRangePx: Float,
    maxShiftPx: Float,
): Float {
    if (!scrollOffsetPx.isFinite() || !scrollRangePx.isFinite() || !maxShiftPx.isFinite()) return 0f
    if (scrollOffsetPx <= 0f || scrollRangePx <= 0f || maxShiftPx <= 0f) return 0f
    val progress = (scrollOffsetPx / scrollRangePx).coerceIn(0f, 1f)
    return progress * maxShiftPx
}

/**
 * Computes smooth opacity `[1f -> 0f]` for a decorative background wash across [scrollRangePx]
 * without fading foreground typography or interactive controls.
 */
internal fun washFadeFraction(
    scrollOffsetPx: Float,
    scrollRangePx: Float,
): Float {
    if (!scrollOffsetPx.isFinite() || !scrollRangePx.isFinite()) return 1f
    if (scrollOffsetPx <= 0f) return 1f
    if (scrollRangePx <= 0f) return 0f
    return (1f - (scrollOffsetPx / scrollRangePx).coerceIn(0f, 1f))
}

/**
 * Computes opposing horizontal parallax translation inside a clipped square cover frame as the
 * card glides across [viewportCenterPx].
 */
internal fun horizontalCoverParallaxOffset(
    itemCenterPx: Float,
    viewportCenterPx: Float,
    viewportHalfWidthPx: Float,
    maxShiftPx: Float,
): Float {
    if (
        !itemCenterPx.isFinite() ||
            !viewportCenterPx.isFinite() ||
            !viewportHalfWidthPx.isFinite() ||
            !maxShiftPx.isFinite()
    ) {
        return 0f
    }
    if (viewportHalfWidthPx <= 0f || maxShiftPx <= 0f) return 0f
    val fraction = ((itemCenterPx - viewportCenterPx) / viewportHalfWidthPx).coerceIn(-1f, 1f)
    return -fraction * maxShiftPx
}

/**
 * Architectural flat Editorial home screen: cover-tinted top hero band with vertical scroll
 * parallax, crisp 2-column action tiles, integrated crate card, horizontal cover parallax on
 * albums, ranked top tracks, and horizontal artist / discovery blocks.
 */
@Composable
internal fun EditorialListenContent(
    state: HomeUiState,
    playing: Boolean,
    onShuffleAll: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenCapsule: () -> Unit,
    onCustomize: () -> Unit,
    onDigCrate: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onPlayAlbum: (Album) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenSources: () -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onTrackMenu: (Track) -> Unit,
) {
    val listState = rememberLazyListState()
    val coverPalette = LocalCoverPalette.current
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(bottom = LocalContentBottom.current),
    ) {
        item(key = "editorial_hero") {
            EditorialHeroBand(
                listState = listState,
                stats = state.stats,
                trackCount = state.tracks.size,
                greetingName = state.greetingName,
                greetingTagline = state.greetingTagline,
                onShuffleAll = {
                    DmtHaptics.click(view, haptics)
                    onShuffleAll()
                },
                onOpenCapsule = {
                    DmtHaptics.click(view, haptics)
                    onOpenCapsule()
                },
                onCustomize = {
                    DmtHaptics.tick(view, haptics)
                    onCustomize()
                },
            )
        }

        if (state.albums.isNotEmpty()) {
            item(key = "editorial_crate") {
                val previews = remember(state.albums) { state.albums.take(3) }
                EditorialCrateStrip(
                    previewAlbums = previews,
                    accentColor = coverPalette.highlight,
                    onClick = {
                        DmtHaptics.click(view, haptics)
                        onDigCrate()
                    },
                    modifier = Modifier.padding(horizontal = Margin).padding(top = 16.dp),
                )
            }
        }

        when {
            state.scanning && state.tracks.isEmpty() ->
                item(key = "editorial_scanning") {
                    ShelfPlaceholders(
                        text = stringResource(R.string.library_scanning),
                        cover = EDITORIAL_ALBUM_CARD_WIDTH,
                    )
                }

            state.tracks.isEmpty() ->
                item(key = "editorial_empty") {
                    EmptyState(
                        title = stringResource(R.string.home_empty_title),
                        body = stringResource(state.sourceMode.display.noTracks),
                        modifier = Modifier.padding(horizontal = Margin, vertical = 20.dp),
                        action = {
                            Block(
                                label = stringResource(R.string.home_empty_action),
                                onClick = onOpenSources,
                            )
                        },
                    )
                }

            else -> {
                val visibleSections = state.homeOrder.filterNot { it in state.hiddenHomeSections }
                val activeSections = visibleSections.filter { section ->
                    when (section) {
                        HomeSection.ON_REPEAT -> state.onRepeat.isNotEmpty()
                        HomeSection.MOST_PLAYED -> state.shelves.tracks.isNotEmpty()
                        HomeSection.ARTISTS -> state.shelves.artists.isNotEmpty()
                        HomeSection.NOT_HEARD -> state.shelves.fresh.isNotEmpty()
                    }
                }

                if (visibleSections.isEmpty()) {
                    item(key = "editorial_all_hidden") {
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
                                onClick = onCustomize,
                            )
                        }
                    }
                } else {
                    activeSections.forEachIndexed { sectionIndex, section ->
                        val sectionNumber = "%02d".format(sectionIndex + 1)
                        val showLibraryAction = sectionIndex == 0
                        when (section) {
                            HomeSection.ON_REPEAT -> {
                                item(key = "editorial_repeat") {
                                    val heading =
                                        if (state.played) {
                                            R.string.home_on_repeat
                                        } else {
                                            R.string.home_recent
                                        }
                                    EditorialSectionHeader(
                                        index = sectionNumber,
                                        title = stringResource(heading),
                                        accent = coverPalette.highlight,
                                        actionLabel =
                                            if (showLibraryAction) {
                                                stringResource(R.string.home_see_library)
                                            } else {
                                                null
                                            },
                                        onAction = if (showLibraryAction) onOpenLibrary else null,
                                    )
                                    ParallaxAlbumShelf(
                                        albums = state.onRepeat,
                                        accent = coverPalette.highlight,
                                        onOpenAlbum = onOpenAlbum,
                                        onPlayAlbum = { album ->
                                            DmtHaptics.click(view, haptics)
                                            onPlayAlbum(album)
                                        },
                                    )
                                }
                            }

                            HomeSection.MOST_PLAYED -> {
                                item(key = "editorial_most") {
                                    val topTracks = state.shelves.tracks.take(EDITORIAL_MOST_PLAYED)
                                    EditorialSectionHeader(
                                        index = sectionNumber,
                                        title = stringResource(R.string.home_most_played),
                                        accent = coverPalette.highlight,
                                        actionLabel =
                                            if (showLibraryAction) {
                                                stringResource(R.string.home_see_library)
                                            } else {
                                                null
                                            },
                                        onAction = if (showLibraryAction) onOpenLibrary else null,
                                    )
                                    EditorialTopTracksBlock(
                                        tracks = topTracks,
                                        nowPlayingId = state.nowPlayingId,
                                        playing = playing,
                                        accent = coverPalette.highlight,
                                        onPlay = { index -> onPlayTracks(state.shelves.tracks, index) },
                                        onTrackMenu = onTrackMenu,
                                        modifier = Modifier.padding(horizontal = Margin),
                                    )
                                }
                            }

                            HomeSection.ARTISTS -> {
                                item(key = "editorial_artists") {
                                    EditorialSectionHeader(
                                        index = sectionNumber,
                                        title = stringResource(R.string.home_artists),
                                        accent = coverPalette.highlight,
                                        actionLabel =
                                            if (showLibraryAction) {
                                                stringResource(R.string.home_see_library)
                                            } else {
                                                null
                                            },
                                        onAction = if (showLibraryAction) onOpenLibrary else null,
                                    )
                                    EditorialArtistsShelf(
                                        artists = state.shelves.artists,
                                        hairline = coverPalette.hairline,
                                        onOpenArtist = onOpenArtist,
                                    )
                                }
                            }

                            HomeSection.NOT_HEARD -> {
                                item(key = "editorial_fresh") {
                                    EditorialSectionHeader(
                                        index = sectionNumber,
                                        title = stringResource(R.string.home_not_heard),
                                        accent = coverPalette.highlight,
                                        actionLabel =
                                            if (showLibraryAction) {
                                                stringResource(R.string.home_see_library)
                                            } else {
                                                null
                                            },
                                        onAction = if (showLibraryAction) onOpenLibrary else null,
                                    )
                                    EditorialDiscoveryShelf(
                                        tracks = state.shelves.fresh,
                                        nowPlayingId = state.nowPlayingId,
                                        playing = playing,
                                        accent = coverPalette.highlight,
                                        onPlay = { index -> onPlayTracks(state.shelves.fresh, index) },
                                        onTrackMenu = onTrackMenu,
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

@Composable
private fun EditorialHeroBand(
    listState: LazyListState,
    stats: DmtStats,
    trackCount: Int,
    greetingName: String,
    greetingTagline: String,
    onShuffleAll: () -> Unit,
    onOpenCapsule: () -> Unit,
    onCustomize: () -> Unit,
) {
    val coverPalette = LocalCoverPalette.current
    var heroHeightPx by remember { mutableFloatStateOf(0f) }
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
    val plays = stats.counts.values.sum()
    val summaryText =
        if (stats.totalMs > 60_000L) {
            stringResource(
                R.string.home_greeting_together,
                stats.totalMs.asHoursMinutes(),
                pluralStringResource(R.plurals.count_plays, plays, plays),
            )
        } else {
            pluralStringResource(R.plurals.home_greeting_waiting, trackCount, trackCount)
        }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .onSizeChanged { heroHeightPx = it.height.toFloat() }
                .drawBehind {
                    drawRect(Ground)
                    val scrollPx =
                        if (listState.firstVisibleItemIndex == 0) {
                            listState.firstVisibleItemScrollOffset.toFloat()
                        } else {
                            heroHeightPx
                        }
                    val washAlpha = washFadeFraction(scrollPx, heroHeightPx)
                    if (washAlpha > 0.001f) {
                        drawRect(coverPalette.wash.copy(alpha = washAlpha))
                    }
                },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Margin)
                    .padding(top = 18.dp, bottom = 20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text =
                        stringResource(
                            if (coverPalette.active) {
                                R.string.home_editorial_eyebrow_playing
                            } else {
                                R.string.home_editorial_eyebrow_collection
                            },
                        ),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (coverPalette.active) coverPalette.highlight else Muted,
                    modifier = Modifier.weight(1f),
                )
                IconTap(
                    icon = DmtIcons.Settings,
                    description = stringResource(R.string.home_customize),
                    onClick = onCustomize,
                    ink = Muted,
                    size = 36.dp,
                    iconSize = 19.dp,
                )
            }

            Row(
                modifier = Modifier.padding(top = 8.dp).height(IntrinsicSize.Min),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(
                    modifier =
                        Modifier
                            .width(3.dp)
                            .fillMaxHeight()
                            .background(coverPalette.highlight),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = greetingText,
                        style = MaterialTheme.typography.headlineLarge,
                        color = Ink,
                    )
                    if (greetingTagline.isNotBlank()) {
                        Text(
                            text = greetingTagline,
                            style = MaterialTheme.typography.titleMedium,
                            color = coverPalette.highlight,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    Text(
                        text = summaryText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Muted,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }

            if (trackCount > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    EditorialActionTile(
                        title = stringResource(R.string.home_editorial_shuffle_short),
                        subtitle = pluralStringResource(R.plurals.count_tracks, trackCount, trackCount),
                        icon = DmtIcons.Shuffle,
                        accent = coverPalette.highlight,
                        emphasized = true,
                        onClick = onShuffleAll,
                        modifier = Modifier.weight(1f),
                    )
                    EditorialActionTile(
                        title = stringResource(R.string.capsule_title),
                        subtitle =
                            if (stats.totalMs > 60_000L) {
                                stats.totalMs.asHoursMinutes()
                            } else {
                                stringResource(R.string.home_editorial_capsule_hint)
                            },
                        icon = DmtIcons.Disc,
                        accent = coverPalette.highlight,
                        emphasized = false,
                        onClick = onOpenCapsule,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        Spacer(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(coverPalette.hairline.copy(alpha = 0.7f)),
        )
    }
}

@Composable
private fun EditorialActionTile(
    title: String,
    subtitle: String,
    icon: Int,
    accent: Color,
    emphasized: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .height(IntrinsicSize.Min)
                .background(if (emphasized) lerp(Surface, accent, 0.06f) else Surface)
                .border(1.dp, Surface2)
                .pressable(onClick = onClick, role = Role.Button, sink = 0.985f, label = title),
    ) {
        if (emphasized) {
            Spacer(
                modifier =
                    Modifier
                        .width(3.dp)
                        .fillMaxHeight()
                        .background(accent),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 12.dp),
        ) {
            DmtIcon(
                icon = icon,
                tint = if (emphasized) accent else Ink,
                size = 20.dp,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun EditorialCrateStrip(
    previewAlbums: List<Album>,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .background(Surface)
                .border(1.dp, Surface2)
                .pressable(
                    onClick = onClick,
                    sink = 0.985f,
                    label = stringResource(R.string.crate_title),
                ),
    ) {
        Spacer(
            modifier =
                Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(accentColor),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 12.dp),
        ) {
            Box(
                modifier = Modifier.size(width = 62.dp, height = 46.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                previewAlbums.reversed().forEachIndexed { idx, album ->
                    val reverseIdx = previewAlbums.size - 1 - idx
                    Artwork(
                        track = album.tracks.firstOrNull(),
                        modifier =
                            Modifier
                                .size(44.dp)
                                .offset(x = (reverseIdx * 9).dp)
                                .border(1.dp, Surface),
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_editorial_discover_eyebrow),
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                )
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
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            DmtIcon(icon = DmtIcons.ChevronRight, tint = Muted, size = 20.dp)
        }
    }
}

@Composable
private fun EditorialSectionHeader(
    index: String,
    title: String,
    accent: Color,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 14.dp)) {
        Spacer(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Margin)
                    .height(1.dp)
                    .background(Surface2),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = Margin).padding(top = 14.dp),
        ) {
            Text(
                text = index,
                style = Numerals,
                color = accent,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (actionLabel != null && onAction != null) {
                TextLink(label = actionLabel, onClick = onAction, color = accent)
            }
        }
    }
}

@Composable
private fun ParallaxAlbumShelf(
    albums: List<Album>,
    accent: Color,
    onOpenAlbum: (String) -> Unit,
    onPlayAlbum: (Album) -> Unit,
) {
    val rowState = rememberLazyListState()
    val maxShiftPx = with(LocalDensity.current) { 7.dp.toPx() }
    LazyRow(
        state = rowState,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(horizontal = Margin),
    ) {
        items(albums, key = { it.id }) { album ->
            Column(
                modifier =
                    Modifier
                        .width(EDITORIAL_ALBUM_CARD_WIDTH)
                        .animateItem()
                        .pressable(onClick = { onOpenAlbum(album.id) }, label = album.name),
            ) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .border(1.dp, Surface2)
                            .clipToBounds(),
                ) {
                    Artwork(
                        track = album.tracks.firstOrNull(),
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = 1.09f
                                    scaleY = 1.09f
                                    val info = rowState.layoutInfo
                                    val itemInfo = info.visibleItemsInfo.firstOrNull { it.key == album.id }
                                    if (itemInfo != null) {
                                        val viewportCenter =
                                            (info.viewportStartOffset + info.viewportEndOffset) / 2f
                                        val viewportHalf =
                                            ((info.viewportEndOffset - info.viewportStartOffset) / 2f)
                                                .coerceAtLeast(1f)
                                        val itemCenter = itemInfo.offset + itemInfo.size / 2f
                                        translationX =
                                            horizontalCoverParallaxOffset(
                                                itemCenterPx = itemCenter,
                                                viewportCenterPx = viewportCenter,
                                                viewportHalfWidthPx = viewportHalf,
                                                maxShiftPx = maxShiftPx,
                                            )
                                    }
                                },
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier =
                            Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp)
                                .size(30.dp)
                                .background(Night.copy(alpha = 0.84f))
                                .border(1.dp, accent.copy(alpha = 0.55f))
                                .pressable(
                                    onClick = { onPlayAlbum(album) },
                                    role = Role.Button,
                                    sink = 0.9f,
                                    label = stringResource(R.string.home_editorial_play_album, album.name),
                                ),
                    ) {
                        DmtIcon(icon = DmtIcons.Play, tint = accent, size = 16.dp)
                    }
                }
                Text(
                    text = album.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 10.dp),
                )
                Text(
                    text = album.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun EditorialTopTracksBlock(
    tracks: List<Track>,
    nowPlayingId: String?,
    playing: Boolean,
    accent: Color,
    onPlay: (Int) -> Unit,
    onTrackMenu: (Track) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(Surface)
                .border(1.dp, Surface2),
    ) {
        tracks.forEachIndexed { index, track ->
            val current = track.id.toString() == nowPlayingId
            if (index > 0) {
                Spacer(modifier = Modifier.fillMaxWidth().height(1.dp).background(Surface2))
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .pressable(
                            onClick = { onPlay(index) },
                            onLongClick = { onTrackMenu(track) },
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
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = "%02d".format(index + 1),
                        style = Numerals,
                        color = if (current || index == 0) accent else Muted,
                        modifier = Modifier.width(28.dp),
                    )
                    Artwork(track = track, modifier = Modifier.size(44.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (current) accent else Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = track.artist.asCredit(),
                            style = MaterialTheme.typography.bodySmall,
                            color = Muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (current) {
                        PlayingBars(
                            playing = playing,
                            color = accent,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorialArtistsShelf(
    artists: List<Artist>,
    hairline: Color,
    onOpenArtist: (String) -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(horizontal = Margin),
    ) {
        items(artists, key = { it.name }) { artist ->
            Column(
                modifier =
                    Modifier
                        .width(EDITORIAL_ARTIST_CARD_WIDTH)
                        .animateItem()
                        .background(Surface)
                        .border(1.dp, Surface2)
                        .pressable(
                            onClick = { onOpenArtist(artist.name) },
                            sink = 0.985f,
                            label = artist.name,
                        ),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(10.dp),
                ) {
                    Artwork(track = artist.tracks.firstOrNull(), modifier = Modifier.size(58.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                        Text(
                            text = artist.name,
                            style = MaterialTheme.typography.titleSmall,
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
                Spacer(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(hairline.copy(alpha = 0.85f)),
                )
            }
        }
    }
}

@Composable
private fun EditorialDiscoveryShelf(
    tracks: List<Track>,
    nowPlayingId: String?,
    playing: Boolean,
    accent: Color,
    onPlay: (Int) -> Unit,
    onTrackMenu: (Track) -> Unit,
) {
    val indexed = remember(tracks) { tracks.withIndex().toList().chunked(2) }
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(horizontal = Margin),
    ) {
        items(indexed, key = { pair -> pair.first().value.id }) { pair ->
            Column(
                modifier =
                    Modifier
                        .width(EDITORIAL_DISCOVERY_CARD_WIDTH)
                        .animateItem()
                        .background(Surface)
                        .border(1.dp, Surface2),
            ) {
                pair.forEachIndexed { slot, entry ->
                    if (slot > 0) {
                        Spacer(modifier = Modifier.fillMaxWidth().height(1.dp).background(Surface2))
                    }
                    val track = entry.value
                    val current = track.id.toString() == nowPlayingId
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .pressable(
                                    onClick = { onPlay(entry.index) },
                                    onLongClick = { onTrackMenu(track) },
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
                            modifier = Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 10.dp),
                        ) {
                            Artwork(track = track, modifier = Modifier.size(44.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (current) accent else Ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = track.artist.asCredit(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (current) {
                                PlayingBars(
                                    playing = playing,
                                    color = accent,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
