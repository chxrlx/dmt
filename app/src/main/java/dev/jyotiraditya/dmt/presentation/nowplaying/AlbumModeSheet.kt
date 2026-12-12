package dev.jyotiraditya.dmt.presentation.nowplaying

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.domain.model.AlbumCompletion
import dev.jyotiraditya.dmt.domain.model.AlbumSection
import dev.jyotiraditya.dmt.domain.model.VinylSide
import dev.jyotiraditya.dmt.domain.model.albumSectionsForTracks
import dev.jyotiraditya.dmt.presentation.settings.ToggleRow
import dev.jyotiraditya.dmt.ui.components.Block
import dev.jyotiraditya.dmt.ui.components.DmtSheet
import dev.jyotiraditya.dmt.ui.components.SheetHeader
import dev.jyotiraditya.dmt.ui.components.pressable
import dev.jyotiraditya.dmt.ui.icons.DmtIcons
import dev.jyotiraditya.dmt.ui.theme.Ink
import dev.jyotiraditya.dmt.ui.theme.LocalAccent
import dev.jyotiraditya.dmt.ui.theme.Margin
import dev.jyotiraditya.dmt.ui.theme.Muted
import dev.jyotiraditya.dmt.ui.theme.Numerals
import dev.jyotiraditya.dmt.ui.theme.Surface2

@Composable
internal fun albumSectionLabel(section: AlbumSection): String = when {
    section.side != null -> {
        val sideName =
            stringResource(
                if (section.side == VinylSide.A) R.string.album_side_a else R.string.album_side_b,
            )
        stringResource(R.string.album_section_disc_side, section.disc, sideName)
    }

    else -> stringResource(R.string.album_section_disc, section.disc)
}

@Composable
internal fun albumSectionShortLabel(section: AlbumSection): String {
    val sideLetter =
        when (section.side) {
            VinylSide.A -> "A"
            VinylSide.B -> "B"
            null -> null
        }
    return when {
        !section.multiDisc && sideLetter != null ->
            stringResource(R.string.album_section_side_short, sideLetter)

        section.multiDisc && sideLetter != null ->
            stringResource(R.string.album_section_disc_side_short, section.disc, sideLetter)

        else -> stringResource(R.string.album_section_disc, section.disc)
    }
}

/** Quick Album Mode controls, current LP position and local album completion history. */
@Composable
internal fun AlbumModeSheet(
    state: NowPlayingUiState,
    actions: NowPlayingActions,
    onDismiss: () -> Unit,
) {
    val albumMode = state.settings.albumMode
    val currentTrack = state.track
    val currentAlbum = currentTrack?.let(state.library::albumOf)
    val sections =
        remember(currentAlbum?.id, currentAlbum?.tracks) {
            currentAlbum?.tracks?.let(::albumSectionsForTracks).orEmpty()
        }
    val currentSection = currentTrack?.id?.let(sections::get)
    val sortedCompleted =
        remember(state.completedAlbums) {
            state.completedAlbums.values.sortedByDescending { it.lastCompletedAtMs }
        }
    val completedTotal = remember(sortedCompleted) { sortedCompleted.sumOf { it.count } }

    DmtSheet(onDismiss = onDismiss) {
        val statusText =
            buildList {
                add(stringResource(if (albumMode) R.string.album_mode_on else R.string.album_mode_off))
                if (albumMode && currentSection != null) {
                    add(albumSectionLabel(currentSection))
                }
            }.joinToString(" · ")
        SheetHeader(
            title = stringResource(R.string.album_mode_title),
            meta = statusText,
        )
        ToggleRow(
            label = stringResource(R.string.album_mode_title),
            hint = stringResource(R.string.album_mode_hint),
            checked = albumMode,
            onToggle = { actions.setAlbumMode(!albumMode) },
        )

        if (currentAlbum != null && currentTrack != null) {
            val indexInAlbum = currentAlbum.tracks.indexOfFirst { it.id == currentTrack.id }
            val positionText =
                if (indexInAlbum >= 0) {
                    stringResource(
                        R.string.album_mode_track_progress,
                        indexInAlbum + 1,
                        currentAlbum.tracks.size,
                    )
                } else {
                    null
                }
            val currentCompletionCount = state.completedAlbums[currentAlbum.id]?.count ?: 0
            val detailParts =
                buildList {
                    positionText?.let(::add)
                    currentSection?.let { add(albumSectionLabel(it)) }
                    if (currentCompletionCount > 0) {
                        add(
                            pluralStringResource(
                                R.plurals.album_completed_count,
                                currentCompletionCount,
                                currentCompletionCount,
                            ),
                        )
                    }
                }
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier =
                    Modifier.fillMaxWidth()
                        .padding(horizontal = Margin, vertical = 10.dp)
                        .background(Surface2)
                        .padding(14.dp),
            ) {
                Text(
                    text = currentAlbum.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (detailParts.isNotEmpty()) {
                    Text(
                        text = detailParts.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Block(
                    label = stringResource(R.string.album_mode_play_from_start),
                    icon = DmtIcons.Play,
                    onClick = {
                        actions.playAlbumInAlbumMode(currentAlbum.tracks)
                        dismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Column(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Margin, vertical = 6.dp),
            ) {
                Text(
                    text = stringResource(R.string.album_completed_section),
                    style = MaterialTheme.typography.labelMedium,
                    color = Muted,
                    modifier = Modifier.weight(1f),
                )
                if (completedTotal > 0) {
                    Text(
                        text = "$completedTotal×",
                        style = Numerals,
                        color = LocalAccent.current.highlight,
                    )
                }
            }
            if (sortedCompleted.isEmpty()) {
                Text(
                    text = stringResource(R.string.album_completed_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted,
                    modifier = Modifier.padding(horizontal = Margin, vertical = 6.dp),
                )
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp)) {
                    items(sortedCompleted, key = { it.albumId }) { item ->
                        val libraryAlbum = state.library.album(item.albumId)
                        CompletedAlbumRow(
                            item = item,
                            clickable = libraryAlbum != null,
                            onClick = {
                                if (libraryAlbum != null) {
                                    actions.playAlbumInAlbumMode(libraryAlbum.tracks)
                                    dismiss()
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

/** Read-only history sheet opened from Settings showing every album finished in full. */
@Composable
internal fun CompletedAlbumsSheet(
    completed: Map<String, AlbumCompletion>,
    onDismiss: () -> Unit,
) {
    val sorted = remember(completed) { completed.values.sortedByDescending { it.lastCompletedAtMs } }
    val totalPlays = remember(sorted) { sorted.sumOf { it.count } }
    DmtSheet(onDismiss = onDismiss) {
        SheetHeader(
            title = stringResource(R.string.settings_completed_albums),
            meta =
                if (sorted.isEmpty()) {
                    stringResource(R.string.album_completed_none)
                } else {
                    pluralStringResource(
                        R.plurals.album_completed_albums_summary,
                        sorted.size,
                        sorted.size,
                        totalPlays,
                    )
                },
        )
        if (sorted.isEmpty()) {
            Text(
                text = stringResource(R.string.album_completed_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = Muted,
                modifier = Modifier.padding(horizontal = Margin, vertical = 8.dp),
            )
        } else {
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                items(sorted, key = { it.albumId }) { item ->
                    CompletedAlbumRow(item = item, clickable = false, onClick = {})
                }
            }
        }
    }
}

@Composable
private fun CompletedAlbumRow(
    item: AlbumCompletion,
    clickable: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier =
            Modifier.fillMaxWidth()
                .then(
                    if (clickable) {
                        Modifier.pressable(onClick = onClick, sink = 0.985f, label = item.albumName)
                    } else {
                        Modifier
                    },
                )
                .padding(horizontal = Margin, vertical = 10.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.albumName,
                style = MaterialTheme.typography.bodyLarge,
                color = Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.artistName.isNotBlank()) {
                Text(
                    text = item.artistName,
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            text = "${item.count}×",
            style = Numerals,
            color = LocalAccent.current.highlight,
        )
    }
}
