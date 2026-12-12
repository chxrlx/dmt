package dev.jyotiraditya.dmt.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private const val CARD_WIDTH = 1080
private const val CARD_HEIGHT = 1350
private const val CARD_MARGIN = 88f
private const val COVER_SIDE = 320f
private const val MAX_CACHED_CARDS = 5

/** Data required to render a clean editorial PNG card for a saved moment or verse. */
data class ShareCardInput(
    val badge: String,
    val trackTitle: String,
    val artistName: String,
    val albumName: String,
    val timestampLabel: String,
    val label: String,
    val quote: String,
    val isVerse: Boolean,
    val positionFraction: Float,
    val endFraction: Float?,
    val coverBitmap: Bitmap?,
    val accentColorArgb: Int,
    val primaryGlowArgb: Int,
    val secondaryGlowArgb: Int,
    val footerTag: String = "dmt",
)

/** Picks a balanced quote text size in px based on character length so verses fit cleanly. */
fun computeShareCardQuoteTextSizePx(quoteLength: Int): Float = when {
    quoteLength <= 45 -> 72f
    quoteLength <= 95 -> 60f
    quoteLength <= 160 -> 50f
    else -> 42f
}

/** Renders an editorial 1080x1350 ARGB_8888 PNG bitmap representing a musical memory card. */
suspend fun renderShareCardBitmap(input: ShareCardInput): Bitmap = withContext(Dispatchers.Default) {
    val bitmap = createBitmap(CARD_WIDTH, CARD_HEIGHT, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    // Nocturnal OLED canvas with subtle dual radial glows sampled from album cover colors.
    canvas.drawColor(0xFF0B0C0F.toInt())

    val primaryGlowPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader =
                RadialGradient(
                    CARD_WIDTH * 0.18f,
                    CARD_HEIGHT * 0.22f,
                    CARD_WIDTH * 0.85f,
                    intArrayOf(
                        ColorUtils.setAlphaComponent(input.primaryGlowArgb, 84),
                        0x00000000,
                    ),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
        }
    canvas.drawRect(0f, 0f, CARD_WIDTH.toFloat(), CARD_HEIGHT.toFloat(), primaryGlowPaint)

    val secondaryGlowPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader =
                RadialGradient(
                    CARD_WIDTH * 0.86f,
                    CARD_HEIGHT * 0.80f,
                    CARD_WIDTH * 0.80f,
                    intArrayOf(
                        ColorUtils.setAlphaComponent(input.secondaryGlowArgb, 68),
                        0x00000000,
                    ),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
        }
    canvas.drawRect(0f, 0f, CARD_WIDTH.toFloat(), CARD_HEIGHT.toFloat(), secondaryGlowPaint)

    // Subtle editorial inner border hairline.
    val borderPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = 0x1FFFFFFF
        }
    canvas.drawRect(36f, 36f, CARD_WIDTH - 36f, CARD_HEIGHT - 36f, borderPaint)

    val inkColor = 0xFFF4F4F5.toInt()
    val mutedColor = 0xFFA1A1AA.toInt()
    val hairlineColor = 0x26FFFFFF

    // Top bar: badge on left, timestamp on right.
    val topY = 104f
    val badgePaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = input.accentColorArgb
            textSize = 28f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.14f
        }
    canvas.drawText(input.badge.uppercase(Locale.ROOT), CARD_MARGIN, topY, badgePaint)

    val timePaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 30f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
    canvas.drawText(input.timestampLabel, CARD_WIDTH - CARD_MARGIN, topY, timePaint)

    // Cover + track header block.
    val headerTop = 158f
    val coverRect = RectF(CARD_MARGIN, headerTop, CARD_MARGIN + COVER_SIDE, headerTop + COVER_SIDE)
    val cover = input.coverBitmap?.software()
    if (cover != null && cover.width > 0 && cover.height > 0) {
        val side = minOf(cover.width, cover.height)
        val srcLeft = (cover.width - side) / 2
        val srcTop = (cover.height - side) / 2
        val src = Rect(srcLeft, srcTop, srcLeft + side, srcTop + side)
        val dst =
            Rect(
                coverRect.left.toInt(),
                coverRect.top.toInt(),
                coverRect.right.toInt(),
                coverRect.bottom.toInt(),
            )
        canvas.drawBitmap(cover, src, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    } else {
        val fallbackPaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF17191F.toInt()
            }
        canvas.drawRect(coverRect, fallbackPaint)
        val monoPaint =
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = input.accentColorArgb
                textSize = 96f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
        val initial = input.trackTitle.firstOrNull()?.uppercaseChar()?.toString() ?: "D"
        canvas.drawText(initial, coverRect.centerX(), coverRect.centerY() + 34f, monoPaint)
    }
    canvas.drawRect(coverRect, borderPaint)

    val metaX = CARD_MARGIN + COVER_SIDE + 44f
    val metaWidth = (CARD_WIDTH - CARD_MARGIN - metaX).toInt().coerceAtLeast(100)
    val trackTitlePaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 46f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
    val titleLayout =
        StaticLayout.Builder.obtain(
            input.trackTitle.ifBlank { input.footerTag },
            0,
            input.trackTitle.ifBlank { input.footerTag }.length,
            trackTitlePaint,
            metaWidth,
        )
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.12f)
            .setMaxLines(2)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()

    val artistPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFD4D4D8.toInt()
            textSize = 32f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
    val artistLayout =
        StaticLayout.Builder.obtain(
            input.artistName,
            0,
            input.artistName.length,
            artistPaint,
            metaWidth,
        )
            .setMaxLines(2)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()

    val albumPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor
            textSize = 26f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
    val albumLayout =
        StaticLayout.Builder.obtain(
            input.albumName,
            0,
            input.albumName.length,
            albumPaint,
            metaWidth,
        )
            .setMaxLines(2)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()

    val totalMetaH =
        titleLayout.height +
            (if (input.artistName.isNotBlank()) 16 + artistLayout.height else 0) +
            (if (input.albumName.isNotBlank()) 10 + albumLayout.height else 0)
    var cursorY = headerTop + ((COVER_SIDE - totalMetaH) / 2f).coerceAtLeast(0f)

    canvas.save()
    canvas.translate(metaX, cursorY)
    titleLayout.draw(canvas)
    canvas.restore()
    cursorY += titleLayout.height

    if (input.artistName.isNotBlank()) {
        cursorY += 16f
        canvas.save()
        canvas.translate(metaX, cursorY)
        artistLayout.draw(canvas)
        canvas.restore()
        cursorY += artistLayout.height
    }
    if (input.albumName.isNotBlank()) {
        cursorY += 10f
        canvas.save()
        canvas.translate(metaX, cursorY)
        albumLayout.draw(canvas)
        canvas.restore()
    }

    // Divider below cover header.
    val dividerPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = hairlineColor
            strokeWidth = 2f
        }
    val midTop = headerTop + COVER_SIDE + 54f
    canvas.drawLine(CARD_MARGIN, midTop, CARD_WIDTH - CARD_MARGIN, midTop, dividerPaint)

    // Main feature area: quote OR stylized moment waveform.
    val contentTop = midTop + 68f
    val footerTop = CARD_HEIGHT - 134f
    val contentMaxWidth = (CARD_WIDTH - CARD_MARGIN * 2f).toInt()

    if (input.quote.isNotBlank()) {
        val barX = CARD_MARGIN
        val textX = CARD_MARGIN + 38f
        val textWidth = (contentMaxWidth - 38).coerceAtLeast(200)
        val quoteSize = computeShareCardQuoteTextSizePx(input.quote.length)
        val quotePaint =
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkColor
                textSize = quoteSize
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
        val quoteLayout =
            StaticLayout.Builder.obtain(input.quote, 0, input.quote.length, quotePaint, textWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(6f, 1.18f)
                .setMaxLines(7)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build()

        val labelPaint =
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = mutedColor
                textSize = 28f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            }
        val hasLabel = input.label.isNotBlank() && !input.label.equals(input.quote, ignoreCase = true)
        val totalQuoteHeight = quoteLayout.height + if (hasLabel) 56f else 0f
        val areaHeight = (footerTop - contentTop - 40f).coerceAtLeast(100f)
        val quoteStartY = contentTop + ((areaHeight - totalQuoteHeight) / 2f).coerceAtLeast(0f)

        val accentBarPaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = input.accentColorArgb
            }
        canvas.drawRect(barX, quoteStartY + 6f, barX + 6f, quoteStartY + quoteLayout.height, accentBarPaint)

        canvas.save()
        canvas.translate(textX, quoteStartY)
        quoteLayout.draw(canvas)
        canvas.restore()

        if (hasLabel) {
            canvas.drawText(input.label, textX, quoteStartY + quoteLayout.height + 46f, labelPaint)
        }
    } else {
        val momentTitle = input.label.ifBlank { input.badge }
        val momentPaint =
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkColor
                textSize = 64f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
        val momentLayout =
            StaticLayout.Builder.obtain(
                momentTitle,
                0,
                momentTitle.length,
                momentPaint,
                contentMaxWidth,
            )
                .setMaxLines(3)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build()

        val barAreaHeight = 160f
        val totalBlockH = momentLayout.height + 64f + barAreaHeight
        val areaHeight = (footerTop - contentTop - 40f).coerceAtLeast(100f)
        val blockStartY = contentTop + ((areaHeight - totalBlockH) / 2f).coerceAtLeast(0f)

        canvas.save()
        canvas.translate(CARD_MARGIN, blockStartY)
        momentLayout.draw(canvas)
        canvas.restore()

        val waveTop = blockStartY + momentLayout.height + 64f
        val waveCenterY = waveTop + barAreaHeight / 2f
        val barCount = 44
        val waveWidth = CARD_WIDTH - CARD_MARGIN * 2f
        val step = waveWidth / barCount
        val barWidth = (step * 0.56f).coerceAtLeast(4f)
        val startFrac = input.positionFraction.coerceIn(0f, 1f)
        val endFrac = input.endFraction?.coerceIn(startFrac, 1f)
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until barCount) {
            val f = i.toFloat() / (barCount - 1)
            val amp = 0.28f + 0.68f * kotlin.math.abs(kotlin.math.sin(i * 0.53f + startFrac * 6.28f))
            val h = barAreaHeight * amp
            val highlighted =
                if (endFrac != null) {
                    f in (startFrac - 0.015f)..(endFrac + 0.015f)
                } else {
                    kotlin.math.abs(f - startFrac) < 0.03f
                }
            barPaint.color =
                when {
                    highlighted -> input.accentColorArgb
                    f <= startFrac -> 0xB3FFFFFF.toInt()
                    else -> 0x33FFFFFF
                }
            val left = CARD_MARGIN + i * step
            canvas.drawRect(left, waveCenterY - h / 2f, left + barWidth, waveCenterY + h / 2f, barPaint)
        }
    }

    // Editorial footer.
    canvas.drawLine(CARD_MARGIN, footerTop, CARD_WIDTH - CARD_MARGIN, footerTop, dividerPaint)
    val footerPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor
            textSize = 28f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.08f
        }
    canvas.drawText(input.footerTag, CARD_MARGIN, footerTop + 56f, footerPaint)

    val brandRightPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = input.accentColorArgb
            textSize = 26f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            textAlign = Paint.Align.RIGHT
        }
    canvas.drawText(
        "${CARD_WIDTH}×${CARD_HEIGHT}",
        CARD_WIDTH - CARD_MARGIN,
        footerTop + 56f,
        brandRightPaint,
    )

    bitmap
}

/** Writes [bitmap] as a PNG into cache/share_cards, pruning older files, and returns its FileProvider Uri. */
suspend fun exportShareCardToCache(context: Context, bitmap: Bitmap): Uri =
    withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "share_cards").apply { mkdirs() }
        val existing = dir.listFiles()?.sortedByDescending { it.lastModified() }.orEmpty()
        existing.drop(MAX_CACHED_CARDS - 1).forEach { it.delete() }

        val file = File(dir, "dmt_card_${System.currentTimeMillis()}.png")
        file.outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

/** Saves [bitmap] into Pictures/DMT via MediaStore so it appears in the device gallery. */
suspend fun saveShareCardToGallery(
    context: Context,
    bitmap: Bitmap,
    titleSlug: String,
): Boolean = withContext(Dispatchers.IO) {
    val safeSlug =
        titleSlug
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "moment" }
            .take(40)
    val fileName = "dmt_${safeSlug}_${System.currentTimeMillis()}.png"
    val resolver = context.contentResolver
    val values =
        ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/DMT")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        ?: return@withContext false
    return@withContext runCatching {
        resolver.openOutputStream(uri)?.use { out ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out))
        } ?: error("Null gallery stream")
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        true
    }.getOrElse {
        resolver.delete(uri, null, null)
        false
    }
}
