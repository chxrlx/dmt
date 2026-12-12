package dev.jyotiraditya.dmt.presentation.capsule

import android.content.Intent
import android.graphics.Bitmap
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.core.common.UiText
import dev.jyotiraditya.dmt.domain.model.CapsulePeriod
import dev.jyotiraditya.dmt.domain.model.ClockSlotSummary
import dev.jyotiraditya.dmt.domain.model.DayPhase
import dev.jyotiraditya.dmt.domain.model.DeviceBreakdown
import dev.jyotiraditya.dmt.domain.model.ForgottenGem
import dev.jyotiraditya.dmt.domain.model.ListeningCapsule
import dev.jyotiraditya.dmt.domain.model.QualityBreakdown
import dev.jyotiraditya.dmt.domain.model.QualityTier
import dev.jyotiraditya.dmt.domain.model.RankedItem
import dev.jyotiraditya.dmt.presentation.main.LocalContentBottom
import dev.jyotiraditya.dmt.presentation.settings.fallbackLabelRes
import dev.jyotiraditya.dmt.ui.components.Block
import dev.jyotiraditya.dmt.ui.components.DmtSheet
import dev.jyotiraditya.dmt.ui.components.EmptyState
import dev.jyotiraditya.dmt.ui.components.SectionHeading
import dev.jyotiraditya.dmt.ui.components.SheetHeader
import dev.jyotiraditya.dmt.ui.components.TextLink
import dev.jyotiraditya.dmt.ui.components.WordToggle
import dev.jyotiraditya.dmt.ui.components.pressable
import dev.jyotiraditya.dmt.ui.icons.DmtIcons
import dev.jyotiraditya.dmt.ui.theme.Ground
import dev.jyotiraditya.dmt.ui.theme.Ink
import dev.jyotiraditya.dmt.ui.theme.LocalAccent
import dev.jyotiraditya.dmt.ui.theme.Margin
import dev.jyotiraditya.dmt.ui.theme.Muted
import dev.jyotiraditya.dmt.ui.theme.Night
import dev.jyotiraditya.dmt.ui.theme.Numerals
import dev.jyotiraditya.dmt.ui.theme.Surface
import dev.jyotiraditya.dmt.ui.theme.Surface2
import dev.jyotiraditya.dmt.util.CapsuleCardInput
import dev.jyotiraditya.dmt.util.DmtHaptics
import dev.jyotiraditya.dmt.util.LocalHapticsEnabled
import dev.jyotiraditya.dmt.util.asHoursMinutes
import dev.jyotiraditya.dmt.util.exportShareCardToCache
import dev.jyotiraditya.dmt.util.renderCapsuleCardBitmap
import dev.jyotiraditya.dmt.util.saveShareCardToGallery
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** 100% local personal listening analytics screen ("Your capsule"). */
@Composable
fun CapsuleScreen(
    onOpenArtist: (String) -> Unit,
    viewModel: CapsuleViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val capsule = state.capsule
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    var sharing by rememberSaveable { mutableStateOf(false) }

    if (sharing) {
        CapsuleShareSheet(
            capsule = capsule,
            onNotify = viewModel::notify,
            onDismiss = { sharing = false },
        )
    }

    LazyColumn(contentPadding = PaddingValues(bottom = LocalContentBottom.current)) {
        item(key = "header") {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = Margin).padding(top = 16.dp),
            ) {
                Text(
                    text = stringResource(R.string.capsule_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = Ink,
                )
                Text(
                    text = stringResource(R.string.capsule_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Muted,
                    modifier = Modifier.padding(top = 4.dp),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 16.dp),
                ) {
                    CapsulePeriod.entries.forEach { period ->
                        WordToggle(
                            label = stringResource(period.labelRes()),
                            on = state.period == period,
                            onClick = {
                                DmtHaptics.tick(view, haptics)
                                viewModel.selectPeriod(period)
                            },
                            field = Ground,
                        )
                    }
                }
                if (capsule.totalSessions > 0) {
                    Block(
                        label = stringResource(R.string.capsule_export_card),
                        icon = DmtIcons.Share,
                        onClick = {
                            DmtHaptics.click(view, haptics)
                            sharing = true
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                    )
                }
            }
        }

        if (capsule.totalSessions == 0) {
            item(key = "empty") {
                EmptyState(
                    title = stringResource(R.string.capsule_empty_title),
                    body = stringResource(R.string.capsule_empty_body),
                    modifier = Modifier.padding(horizontal = Margin),
                )
            }
            return@LazyColumn
        }

        // Hero stats summary card.
        item(key = "hero") {
            HeroSummaryCard(
                capsule = capsule,
                modifier = Modifier.padding(horizontal = Margin).padding(top = 16.dp),
            )
        }

        // Musical clock across day phases.
        item(key = "clock_head") { SectionHeading(stringResource(R.string.capsule_clock_title)) }
        items(capsule.clock, key = { "clock:${it.phase.name}" }) { slot ->
            ClockSlotRow(slot = slot, dominant = slot.phase == capsule.dominantPhase)
        }

        // Obsessions: top artists & top tracks.
        if (capsule.topArtists.isNotEmpty()) {
            item(key = "artists_head") { SectionHeading(stringResource(R.string.capsule_top_artists)) }
            items(capsule.topArtists, key = { "art:${it.key}" }) { item ->
                RankedRow(
                    item = item,
                    clickable = true,
                    onClick = { onOpenArtist(item.title) },
                )
            }
        }
        if (capsule.topTracks.isNotEmpty()) {
            item(key = "tracks_head") { SectionHeading(stringResource(R.string.capsule_top_tracks)) }
            items(capsule.topTracks, key = { "trk:${it.key}" }) { item ->
                RankedRow(item = item, clickable = false, onClick = {})
            }
        }

        // Forgotten gems (heard historically >=2x, dormant >=14 days).
        item(key = "gems_head") { SectionHeading(stringResource(R.string.capsule_forgotten_gems)) }
        if (capsule.forgottenGems.isEmpty()) {
            item(key = "gems_empty") {
                Text(
                    text = stringResource(R.string.capsule_forgotten_gems_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted,
                    modifier = Modifier.padding(horizontal = Margin, vertical = 4.dp),
                )
            }
        } else {
            items(capsule.forgottenGems, key = { "gem:${it.trackKey}" }) { gem ->
                ForgottenGemRow(gem = gem)
            }
        }

        // Audio quality DNA.
        if (capsule.qualityDna.isNotEmpty()) {
            item(key = "quality_head") { SectionHeading(stringResource(R.string.capsule_quality_dna)) }
            items(capsule.qualityDna, key = { "q:${it.tier.name}" }) { row ->
                QualityDnaRow(row = row)
            }
        }

        // Output devices DNA.
        if (capsule.deviceDna.isNotEmpty()) {
            item(key = "devices_head") { SectionHeading(stringResource(R.string.capsule_device_dna)) }
            items(capsule.deviceDna, key = { "dev:${it.deviceId}" }) { row ->
                DeviceDnaRow(row = row)
            }
        }
    }
}

@Composable
private fun HeroSummaryCard(capsule: ListeningCapsule, modifier: Modifier = Modifier) {
    val accent = LocalAccent.current.highlight
    val completionPct = (capsule.completionRate * 100f).roundToInt()
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth().background(Surface2).padding(16.dp),
    ) {
        Text(
            text = capsule.totalMs.asHoursMinutes(),
            style = MaterialTheme.typography.displaySmall,
            color = Ink,
        )
        Text(
            text =
                pluralStringResource(
                    R.plurals.capsule_sessions_summary,
                    capsule.totalSessions,
                    capsule.totalSessions,
                    completionPct,
                ),
            style = MaterialTheme.typography.bodyMedium,
            color = accent,
        )
        Text(
            text =
                stringResource(
                    R.string.capsule_variety_summary,
                    capsule.uniqueArtists,
                    capsule.uniqueTracks,
                ),
            style = MaterialTheme.typography.bodySmall,
            color = Muted,
        )
    }
}

@Composable
private fun ClockSlotRow(slot: ClockSlotSummary, dominant: Boolean) {
    val accent = LocalAccent.current.highlight
    val pct = (slot.share * 100f).roundToInt()
    val detail =
        buildList {
            slot.topArtist?.let(::add)
            slot.topGenre?.let(::add)
        }.joinToString(" · ")
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = Margin, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(slot.phase.labelRes()),
                style = MaterialTheme.typography.titleSmall,
                color = if (dominant) accent else Ink,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${slot.totalMs.asHoursMinutes()} · $pct%",
                style = Numerals,
                color = Muted,
            )
        }
        ProportionBar(fraction = slot.share, highlight = dominant)
        if (detail.isNotBlank()) {
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RankedRow(item: RankedItem, clickable: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier =
            Modifier.fillMaxWidth()
                .then(
                    if (clickable) {
                        Modifier.pressable(onClick = onClick, sink = 0.985f, label = item.title)
                    } else {
                        Modifier
                    },
                )
                .padding(horizontal = Margin, vertical = 10.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyLarge,
                color = Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.subtitle.isNotBlank()) {
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            text = "${item.plays}× · ${item.totalMs.asHoursMinutes()}",
            style = Numerals,
            color = Muted,
        )
    }
}

@Composable
private fun ForgottenGemRow(gem: ForgottenGem) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = Margin, vertical = 10.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = gem.title,
                style = MaterialTheme.typography.bodyLarge,
                color = Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOf(gem.artist, gem.album).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text =
                stringResource(
                    R.string.capsule_forgotten_meta,
                    gem.historicalPlays,
                    gem.daysSinceLastPlay,
                ),
            style = Numerals,
            color = LocalAccent.current.highlight,
        )
    }
}

@Composable
private fun QualityDnaRow(row: QualityBreakdown) {
    val pct = (row.share * 100f).roundToInt()
    val highlight = row.tier == QualityTier.ATMOS || row.tier == QualityTier.HI_RES
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = Margin, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(row.tier.labelRes()),
                style = MaterialTheme.typography.titleSmall,
                color = if (highlight) LocalAccent.current.highlight else Ink,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${row.totalMs.asHoursMinutes()} · $pct%",
                style = Numerals,
                color = Muted,
            )
        }
        ProportionBar(fraction = row.share, highlight = highlight)
    }
}

@Composable
private fun DeviceDnaRow(row: DeviceBreakdown) {
    val pct = (row.share * 100f).roundToInt()
    val deviceLabel = row.deviceName.ifBlank { stringResource(row.kind.fallbackLabelRes()) }
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = Margin, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = deviceLabel,
                style = MaterialTheme.typography.titleSmall,
                color = Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${row.totalMs.asHoursMinutes()} · $pct%",
                style = Numerals,
                color = Muted,
            )
        }
        ProportionBar(fraction = row.share, highlight = false)
    }
}

@Composable
private fun ProportionBar(fraction: Float, highlight: Boolean) {
    val clamped = fraction.coerceIn(0f, 1f)
    val fill = if (highlight) LocalAccent.current.highlight else Ink.copy(alpha = 0.72f)
    Box(modifier = Modifier.fillMaxWidth().height(6.dp).background(Surface2)) {
        if (clamped > 0f) {
            Box(
                modifier =
                    Modifier.fillMaxWidth(clamped.coerceAtLeast(0.02f))
                        .fillMaxHeight()
                        .background(fill),
            )
        }
    }
}

@Composable
private fun CapsuleShareSheet(
    capsule: ListeningCapsule,
    onNotify: (UiText) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accent = LocalAccent.current
    val accentArgb = accent.highlight.toArgb()

    val periodBadge = stringResource(capsule.period.labelRes())
    val headlineTime = capsule.totalMs.asHoursMinutes()
    val completionPct = (capsule.completionRate * 100f).roundToInt()
    val sessionsSummary =
        pluralStringResource(
            R.plurals.capsule_sessions_summary,
            capsule.totalSessions,
            capsule.totalSessions,
            completionPct,
        )
    val topArtistsHeading = stringResource(R.string.capsule_top_artists)
    val topArtists = capsule.topArtists.take(3).map { it.title }
    val clockHeading = stringResource(R.string.capsule_clock_title)
    val clockValue = capsule.dominantPhase?.let { stringResource(it.labelRes()) }.orEmpty()
    val qualityHeading = stringResource(R.string.capsule_quality_dna)
    val qualityRows =
        capsule.qualityDna.take(4).map { stringResource(it.tier.labelRes()) to it.share }
    val deviceHeading = stringResource(R.string.capsule_device_dna)
    val topDevice = capsule.deviceDna.firstOrNull()
    val deviceValue =
        topDevice?.let { it.deviceName.ifBlank { stringResource(it.kind.fallbackLabelRes()) } }.orEmpty()
    val footerTag = stringResource(R.string.capsule_card_footer)
    val chooserTitle = stringResource(R.string.share_card_chooser_title)

    var cardBitmap by remember(capsule) { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(capsule, accentArgb, periodBadge) {
        cardBitmap = null
        cardBitmap =
            renderCapsuleCardBitmap(
                CapsuleCardInput(
                    periodBadge = periodBadge,
                    headlineTime = headlineTime,
                    sessionsSummary = sessionsSummary,
                    topArtistsHeading = topArtistsHeading,
                    topArtists = topArtists,
                    clockHeading = clockHeading,
                    clockValue = clockValue,
                    qualityHeading = qualityHeading,
                    qualityRows = qualityRows,
                    deviceHeading = deviceHeading,
                    deviceValue = deviceValue,
                    accentColorArgb = accentArgb,
                    footerTag = footerTag,
                ),
            )
    }

    DmtSheet(onDismiss = onDismiss) {
        SheetHeader(
            title = stringResource(R.string.capsule_export_card),
            meta = "$periodBadge · $headlineTime",
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = Margin),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier.widthIn(max = 260.dp)
                        .fillMaxWidth(0.74f)
                        .aspectRatio(4f / 5f)
                        .background(Night),
            ) {
                val bmp = cardBitmap
                if (bmp != null) {
                    val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = stringResource(R.string.capsule_export_card),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    CircularProgressIndicator(color = accent.highlight)
                }
            }
            Block(
                label = stringResource(R.string.share_card_share),
                icon = DmtIcons.Share,
                enabled = cardBitmap != null && !busy,
                onClick = {
                    val bmp = cardBitmap ?: return@Block
                    busy = true
                    scope.launch {
                        runCatching { exportShareCardToCache(context, bmp) }
                            .onSuccess { uri ->
                                val send =
                                    Intent(Intent.ACTION_SEND).apply {
                                        type = "image/png"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                context.startActivity(Intent.createChooser(send, chooserTitle))
                            }
                            .onFailure { onNotify(UiText(R.string.share_card_error_notice)) }
                        busy = false
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            TextLink(
                label = stringResource(R.string.share_card_save_gallery),
                onClick = {
                    val bmp = cardBitmap ?: return@TextLink
                    if (busy) return@TextLink
                    busy = true
                    scope.launch {
                        val saved = saveShareCardToGallery(context, bmp, "capsule")
                        onNotify(
                            UiText(
                                if (saved) {
                                    R.string.share_card_saved_notice
                                } else {
                                    R.string.share_card_error_notice
                                },
                            ),
                        )
                        busy = false
                    }
                },
            )
        }
    }
}

@StringRes
private fun CapsulePeriod.labelRes(): Int = when (this) {
    CapsulePeriod.MONTH -> R.string.capsule_period_month
    CapsulePeriod.YEAR -> R.string.capsule_period_year
    CapsulePeriod.ALL_TIME -> R.string.capsule_period_all
}

@StringRes
private fun DayPhase.labelRes(): Int = when (this) {
    DayPhase.MORNING -> R.string.capsule_phase_morning
    DayPhase.AFTERNOON -> R.string.capsule_phase_afternoon
    DayPhase.EVENING -> R.string.capsule_phase_evening
    DayPhase.LATE_NIGHT -> R.string.capsule_phase_late_night
}

@StringRes
private fun QualityTier.labelRes(): Int = when (this) {
    QualityTier.ATMOS -> R.string.capsule_tier_atmos
    QualityTier.DOLBY -> R.string.capsule_tier_dolby
    QualityTier.HI_RES -> R.string.capsule_tier_hires
    QualityTier.LOSSLESS -> R.string.capsule_tier_lossless
    QualityTier.LOSSY -> R.string.capsule_tier_lossy
}
