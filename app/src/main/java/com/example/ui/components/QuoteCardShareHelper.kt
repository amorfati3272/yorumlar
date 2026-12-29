package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.data.local.AggregatedCommentEntity
import java.io.File
import java.io.FileOutputStream

object QuoteCardShareHelper {

    fun shareCommentAsImage(
        context: Context,
        comment: AggregatedCommentEntity,
        displayedText: String,
        includeMediaTitle: Boolean,
        sentimentLabelText: String,
        chooserTitle: String
    ) {
        runCatching {
            val bitmap = renderQuoteBitmap(
                comment = comment,
                displayedText = displayedText,
                includeMediaTitle = includeMediaTitle,
                sentimentLabelText = sentimentLabelText
            )
            val dir = File(context.cacheDir, "shared_quotes").apply { mkdirs() }
            val outFile = File(dir, "yorumlar_quote_${comment.id.take(10)}.png")
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 96, fos)
            }
            bitmap.recycle()

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )

            val captionTitle = if (includeMediaTitle && comment.mediaTitle.isNotBlank()) {
                "${comment.mediaTitle} • "
            } else ""
            val shareCaption = "\"$displayedText\"\n— @${comment.author} ($captionTitle${comment.sourceName})"

            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, shareCaption)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, chooserTitle))
        }
    }

    fun shareCommentAsText(
        context: Context,
        comment: AggregatedCommentEntity,
        displayedText: String,
        includeMediaTitle: Boolean,
        chooserTitle: String
    ) {
        val titlePart = if (includeMediaTitle && comment.mediaTitle.isNotBlank()) {
            "${comment.mediaTitle} • "
        } else ""
        val shareBody = "\"$displayedText\"\n— @${comment.author} ($titlePart${comment.sourceName})"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareBody)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, chooserTitle))
        }
    }

    private fun renderQuoteBitmap(
        comment: AggregatedCommentEntity,
        displayedText: String,
        includeMediaTitle: Boolean,
        sentimentLabelText: String
    ): Bitmap {
        val width = 1080
        val height = 1350
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // 1. Deep cinema night gradient background
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(
                    Color.parseColor("#0B111A"),
                    Color.parseColor("#16202C"),
                    Color.parseColor("#0F1824")
                ),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // 2. Subtle atmospheric glow behind card
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                100f, 100f, 980f, 450f,
                Color.parseColor("#22F5B841"),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(width * 0.22f, height * 0.18f, 420f, glowPaint)

        // 3. Elevated inner cinema card
        val cardMargin = 68f
        val cardRect = RectF(cardMargin, 108f, width - cardMargin, height - 118f)
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1A2535")
        }
        canvas.drawRoundRect(cardRect, 48f, 48f, cardPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = Color.parseColor("#33F5B841")
        }
        canvas.drawRoundRect(cardRect, 48f, 48f, borderPaint)

        // 4. Magnet-inspired top accent bar (crimson red -> cinema gold -> cobalt blue)
        val accentRect = RectF(cardRect.left + 64f, cardRect.top + 48f, cardRect.right - 64f, cardRect.top + 56f)
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                accentRect.left, 0f, accentRect.right, 0f,
                intArrayOf(
                    Color.parseColor("#E53935"),
                    Color.parseColor("#F5B841"),
                    Color.parseColor("#1E88E5")
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(accentRect, 4f, 4f, accentPaint)

        val contentLeft = cardRect.left + 64f
        val contentWidth = (cardRect.width() - 128f).toInt()

        // 5. Source pill + Sentiment pill
        var headerY = cardRect.top + 104f
        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F5B841")
            textSize = 32f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val sourceLabel = comment.sourceName.take(26)
        val sourceWidth = badgeTextPaint.measureText(sourceLabel) + 52f
        val sourceRect = RectF(contentLeft, headerY, contentLeft + sourceWidth, headerY + 60f)
        val sourceBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#29F5B841")
        }
        canvas.drawRoundRect(sourceRect, 20f, 20f, sourceBgPaint)
        canvas.drawText(sourceLabel, sourceRect.left + 26f, sourceRect.top + 42f, badgeTextPaint)

        if (sentimentLabelText.isNotBlank()) {
            val (sFg, sBg) = when (comment.sentimentLabel) {
                "POSITIVE" -> Color.parseColor("#4ADE80") to Color.parseColor("#244ADE80")
                "NEGATIVE" -> Color.parseColor("#F87171") to Color.parseColor("#24F87171")
                else -> Color.parseColor("#94A3B8") to Color.parseColor("#2494A3B8")
            }
            val sPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = sFg
                textSize = 30f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val sLabel = sentimentLabelText.take(22)
            val sWidth = sPaint.measureText(sLabel) + 48f
            val sRect = RectF(cardRect.right - 64f - sWidth, headerY, cardRect.right - 64f, headerY + 60f)
            val sBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = sBg }
            canvas.drawRoundRect(sRect, 30f, 30f, sBgPaint)
            canvas.drawText(sLabel, sRect.left + 24f, sRect.top + 41f, sPaint)
        }

        // 6. Media Title (if visible)
        headerY += 98f
        if (includeMediaTitle && comment.mediaTitle.isNotBlank()) {
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#FFFFFF")
                textSize = 44f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val trimmedTitle = if (comment.mediaTitle.length > 34) {
                comment.mediaTitle.take(33) + "…"
            } else comment.mediaTitle
            canvas.drawText(trimmedTitle, contentLeft, headerY + 34f, titlePaint)
            headerY += 74f
        }

        // 7. Decorative golden quotation mark
        val quoteMarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#55F5B841")
            textSize = 140f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        canvas.drawText("“", contentLeft - 8f, headerY + 94f, quoteMarkPaint)

        // 8. Main quote body (adaptive font size for short vs long reviews)
        val cleanQuote = displayedText.trim().take(520).let {
            if (displayedText.trim().length > 520) "$it…" else it
        }
        val bodyFontSize = when {
            cleanQuote.length < 130 -> 48f
            cleanQuote.length < 260 -> 42f
            cleanQuote.length < 380 -> 37f
            else -> 33f
        }
        val quoteTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F1F5F9")
            textSize = bodyFontSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val layout = StaticLayout.Builder
            .obtain(cleanQuote, 0, cleanQuote.length, quoteTextPaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(14f, 1.0f)
            .setMaxLines(12)
            .build()

        canvas.save()
        canvas.translate(contentLeft, headerY + 86f)
        layout.draw(canvas)
        canvas.restore()

        // 9. Divider + Author + Yorumlar brand footer
        val footerTop = cardRect.bottom - 154f
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2A3A50")
            strokeWidth = 2f
        }
        canvas.drawLine(contentLeft, footerTop, cardRect.right - 64f, footerTop, dividerPaint)

        val authorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            textSize = 34f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val epPart = if (comment.episodeLabel.isNotBlank() && !comment.episodeLabel.equals("Genel", ignoreCase = true)) {
            " • ${comment.episodeLabel}"
        } else ""
        canvas.drawText(
            "— @${comment.author.take(26)}$epPart".take(42),
            contentLeft,
            footerTop + 62f,
            authorPaint
        )

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F5B841")
            textSize = 32f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("YORUMLAR", cardRect.right - 64f, footerTop + 114f, brandPaint)

        val subBrandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#7D8FA6")
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        canvas.drawText("Dizi & Film İzleyici Yorumları", contentLeft, footerTop + 114f, subBrandPaint)

        return bitmap
    }
}
