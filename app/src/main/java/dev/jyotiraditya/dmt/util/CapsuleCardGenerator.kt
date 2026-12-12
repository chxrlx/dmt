package dev.jyotiraditya.dmt.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

private const val CAPSULE_W = 1080
private const val CAPSULE_H = 1350
private const val CAPSULE_MARGIN = 88f

/** Data needed to render the 1080x1350 editorial Listening Capsule summary card. */
data class CapsuleCardInput(
    val periodBadge: String,
    val headlineTime: String,
    val sessionsSummary: String,
    val topArtistsHeading: String,
    val topArtists: List<String>,
    val clockHeading: String,
    val clockValue: String,
    val qualityHeading: String,
    val qualityRows: List<Pair<String, Float>>,
    val deviceHeading: String,
    val deviceValue: String,
    val accentColorArgb: Int,
    val footerTag: String = "dmt · 100% local",
)

/** Renders an editorial 4:5 (1080x1350) PNG summary card for the user's Listening Capsule. */
suspend fun renderCapsuleCardBitmap(input: CapsuleCardInput): Bitmap = withContext(Dispatchers.Default) {
    val bitmap = createBitmap(CAPSULE_W, CAPSULE_H, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    canvas.drawColor(0xFF0B0C0F.toInt())

    val topGlow =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader =
                RadialGradient(
                    CAPSULE_W * 0.16f,
                    CAPSULE_H * 0.16f,
                    CAPSULE_W * 0.85f,
                    intArrayOf(
                        ColorUtils.setAlphaComponent(input.accentColorArgb, 78),
                        0x00000000,
                    ),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
        }
    canvas.drawRect(0f, 0f, CAPSULE_W.toFloat(), CAPSULE_H.toFloat(), topGlow)

    val bottomGlow =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader =
                RadialGradient(
                    CAPSULE_W * 0.86f,
                    CAPSULE_H * 0.84f,
                    CAPSULE_W * 0.78f,
                    intArrayOf(
                        ColorUtils.setAlphaComponent(input.accentColorArgb, 42),
                        0x00000000,
                    ),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
        }
    canvas.drawRect(0f, 0f, CAPSULE_W.toFloat(), CAPSULE_H.toFloat(), bottomGlow)

    val borderPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = 0x1FFFFFFF
        }
    canvas.drawRect(36f, 36f, CAPSULE_W - 36f, CAPSULE_H - 36f, borderPaint)

    val inkColor = 0xFFF4F4F5.toInt()
    val mutedColor = 0xFFA1A1AA.toInt()
    val dividerPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x26FFFFFF
            strokeWidth = 2f
        }

    // Period badge + big headline time.
    val badgePaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = input.accentColorArgb
            textSize = 28f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.14f
        }
    canvas.drawText(input.periodBadge.uppercase(Locale.ROOT), CAPSULE_MARGIN, 114f, badgePaint)

    val timePaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 112f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
    canvas.drawText(input.headlineTime, CAPSULE_MARGIN, 232f, timePaint)

    val summaryPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor
            textSize = 30f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
    canvas.drawText(
        TextUtils.ellipsize(
            input.sessionsSummary,
            summaryPaint,
            CAPSULE_W - CAPSULE_MARGIN * 2f,
            TextUtils.TruncateAt.END,
        ).toString(),
        CAPSULE_MARGIN,
        286f,
        summaryPaint,
    )

    canvas.drawLine(CAPSULE_MARGIN, 336f, CAPSULE_W - CAPSULE_MARGIN, 336f, dividerPaint)

    // Top 3 artists numbered.
    val sectionLabelPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor
            textSize = 25f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.12f
        }
    val numPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = input.accentColorArgb
            textSize = 32f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
    val artistNamePaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 42f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

    var cursorY = 398f
    canvas.drawText(input.topArtistsHeading.uppercase(Locale.ROOT), CAPSULE_MARGIN, cursorY, sectionLabelPaint)
    cursorY += 56f
    val artistRows = input.topArtists.take(3)
    if (artistRows.isEmpty()) {
        canvas.drawText("—", CAPSULE_MARGIN, cursorY, artistNamePaint)
        cursorY += 64f
    } else {
        artistRows.forEachIndexed { idx, name ->
            canvas.drawText("0${idx + 1}", CAPSULE_MARGIN, cursorY, numPaint)
            val maxW = CAPSULE_W - CAPSULE_MARGIN * 2f - 76f
            val clipped = TextUtils.ellipsize(name, artistNamePaint, maxW, TextUtils.TruncateAt.END).toString()
            canvas.drawText(clipped, CAPSULE_MARGIN + 76f, cursorY, artistNamePaint)
            cursorY += 64f
        }
    }

    cursorY += 16f
    canvas.drawLine(CAPSULE_MARGIN, cursorY, CAPSULE_W - CAPSULE_MARGIN, cursorY, dividerPaint)
    cursorY += 60f

    // Quality DNA horizontal proportional bars.
    canvas.drawText(input.qualityHeading.uppercase(Locale.ROOT), CAPSULE_MARGIN, cursorY, sectionLabelPaint)
    cursorY += 48f
    val labelPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 28f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
    val pctPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor
            textSize = 26f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
    val trackBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x1FFFFFFF }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    val fullBarW = CAPSULE_W - CAPSULE_MARGIN * 2f

    input.qualityRows.take(4).forEachIndexed { idx, (label, share) ->
        val safeShare = share.coerceIn(0f, 1f)
        val pct = (safeShare * 100f).roundToInt()
        canvas.drawText(label, CAPSULE_MARGIN, cursorY, labelPaint)
        canvas.drawText("$pct%", CAPSULE_W - CAPSULE_MARGIN, cursorY, pctPaint)

        val barTop = cursorY + 14f
        val barH = 14f
        canvas.drawRect(CAPSULE_MARGIN, barTop, CAPSULE_MARGIN + fullBarW, barTop + barH, trackBgPaint)
        fillPaint.color =
            if (idx == 0) {
                input.accentColorArgb
            } else {
                ColorUtils.setAlphaComponent(inkColor, (200 - idx * 35).coerceIn(90, 220))
            }
        val fillW = (fullBarW * safeShare).coerceAtLeast(if (safeShare > 0f) 10f else 0f)
        canvas.drawRect(CAPSULE_MARGIN, barTop, CAPSULE_MARGIN + fillW, barTop + barH, fillPaint)
        cursorY += 68f
    }

    // Two-column footer metrics (Clock + Primary Device).
    val twoColTop = (CAPSULE_H - 270f).coerceAtLeast(cursorY + 18f)
    canvas.drawLine(CAPSULE_MARGIN, twoColTop, CAPSULE_W - CAPSULE_MARGIN, twoColTop, dividerPaint)

    val colWidth = (CAPSULE_W - CAPSULE_MARGIN * 2f - 40f) / 2f
    val rightColX = CAPSULE_MARGIN + colWidth + 40f
    val valPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 34f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

    canvas.drawText(input.clockHeading.uppercase(Locale.ROOT), CAPSULE_MARGIN, twoColTop + 56f, sectionLabelPaint)
    canvas.drawText(
        TextUtils.ellipsize(input.clockValue.ifBlank { "—" }, valPaint, colWidth, TextUtils.TruncateAt.END).toString(),
        CAPSULE_MARGIN,
        twoColTop + 104f,
        valPaint,
    )

    canvas.drawText(input.deviceHeading.uppercase(Locale.ROOT), rightColX, twoColTop + 56f, sectionLabelPaint)
    canvas.drawText(
        TextUtils.ellipsize(input.deviceValue.ifBlank { "—" }, valPaint, colWidth, TextUtils.TruncateAt.END).toString(),
        rightColX,
        twoColTop + 104f,
        valPaint,
    )

    // Bottom editorial footer.
    val footerTop = CAPSULE_H - 110f
    canvas.drawLine(CAPSULE_MARGIN, footerTop, CAPSULE_W - CAPSULE_MARGIN, footerTop, dividerPaint)
    val footerPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor
            textSize = 26f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.08f
        }
    canvas.drawText(input.footerTag, CAPSULE_MARGIN, footerTop + 52f, footerPaint)

    bitmap
}
