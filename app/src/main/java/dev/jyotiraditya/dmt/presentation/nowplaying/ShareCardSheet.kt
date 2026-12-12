package dev.jyotiraditya.dmt.presentation.nowplaying

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.core.common.UiText
import dev.jyotiraditya.dmt.domain.model.Cover
import dev.jyotiraditya.dmt.domain.model.TrackMoment
import dev.jyotiraditya.dmt.ui.components.Block
import dev.jyotiraditya.dmt.ui.components.DmtSheet
import dev.jyotiraditya.dmt.ui.components.SheetHeader
import dev.jyotiraditya.dmt.ui.components.TextLink
import dev.jyotiraditya.dmt.ui.icons.DmtIcons
import dev.jyotiraditya.dmt.ui.theme.LocalAccent
import dev.jyotiraditya.dmt.ui.theme.Margin
import dev.jyotiraditya.dmt.ui.theme.Night
import dev.jyotiraditya.dmt.util.ShareCardInput
import dev.jyotiraditya.dmt.util.asTime
import dev.jyotiraditya.dmt.util.exportShareCardToCache
import dev.jyotiraditya.dmt.util.renderShareCardBitmap
import dev.jyotiraditya.dmt.util.saveShareCardToGallery
import kotlinx.coroutines.launch

/** Generates, previews and shares or exports an editorial 4:5 PNG card for [moment]. */
@Composable
internal fun ShareCardSheet(
    moment: TrackMoment,
    state: NowPlayingUiState,
    actions: NowPlayingActions,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accent = LocalAccent.current
    val palette = rememberAtmospherePalette(state.cover, fallback = accent.fill)
    val coverBitmap = (state.cover as? Cover.Ready)?.bitmap
    val duration = state.durationMs.coerceAtLeast(1L)
    val badge =
        stringResource(
            when {
                moment.isVerse -> R.string.share_card_badge_verse
                moment.endMs != null -> R.string.share_card_badge_loop
                else -> R.string.share_card_badge_moment
            },
        )
    val timestampLabel =
        if (moment.endMs != null && moment.endMs > moment.positionMs) {
            "${moment.positionMs.asTime()} – ${moment.endMs.asTime()}"
        } else {
            moment.positionMs.asTime()
        }
    val footerTag = stringResource(R.string.app_name)
    val accentArgb = accent.highlight.toArgb()
    val primaryGlowArgb = palette.primary.toArgb()
    val secondaryGlowArgb = palette.secondary.toArgb()

    var cardBitmap by remember(moment) { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(moment, coverBitmap, accentArgb, primaryGlowArgb, secondaryGlowArgb, badge) {
        cardBitmap = null
        cardBitmap =
            renderShareCardBitmap(
                ShareCardInput(
                    badge = badge,
                    trackTitle = moment.trackTitle.ifBlank { state.title },
                    artistName = moment.artistName.ifBlank { state.artist },
                    albumName = moment.albumName.ifBlank { state.album },
                    timestampLabel = timestampLabel,
                    label = moment.label,
                    quote = moment.quote,
                    isVerse = moment.isVerse,
                    positionFraction = (moment.positionMs.toFloat() / duration).coerceIn(0f, 1f),
                    endFraction = moment.endMs?.let { (it.toFloat() / duration).coerceIn(0f, 1f) },
                    coverBitmap = coverBitmap,
                    accentColorArgb = accentArgb,
                    primaryGlowArgb = primaryGlowArgb,
                    secondaryGlowArgb = secondaryGlowArgb,
                    footerTag = footerTag,
                ),
            )
    }

    val chooserTitle = stringResource(R.string.share_card_chooser_title)
    DmtSheet(onDismiss = onDismiss) {
        SheetHeader(
            title = stringResource(R.string.share_card_title),
            meta = listOf(moment.trackTitle.ifBlank { state.title }, timestampLabel)
                .filter { it.isNotBlank() }
                .joinToString(" · "),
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
                        contentDescription = stringResource(R.string.share_card_title),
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
                            .onFailure {
                                actions.notifyMessage(UiText(R.string.share_card_error_notice))
                            }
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
                        val saved =
                            saveShareCardToGallery(
                                context = context,
                                bitmap = bmp,
                                titleSlug = moment.trackTitle.ifBlank { state.title },
                            )
                        actions.notifyMessage(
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
