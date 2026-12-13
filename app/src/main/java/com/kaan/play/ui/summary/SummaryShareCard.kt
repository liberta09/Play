package com.kaan.play.ui.summary

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.kaan.play.R
import com.kaan.play.data.library.PlaySummary
import com.kaan.play.data.library.SummaryTitle
import com.kaan.play.data.tmdb.TmdbImages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/**
 * Play Özeti paylaşım kartı: 1080×1920 PNG. Yalnızca özet sayıları, en çok izlenen dizi ve ilk 3 afiş; profil adı ve kişisel
 * bilgi yok. Afiş yüklenemezse yerine boş kutu çizilir (kart yine üretilir).
 */
object SummaryShareCard {

    const val WIDTH = 1080
    const val HEIGHT = 1920
    private const val MARGIN = 100f
    private const val POSTER_TIMEOUT_MS = 8_000L

    private const val BG = 0xFF07111A.toInt()
    private const val ACCENT = 0xFF00E5FF.toInt()
    private const val SURFACE = 0xFF0F1E2E.toInt()
    private const val BORDER = 0xFF1E3A5F.toInt()
    private const val TEXT = 0xFFFFFFFF.toInt()
    private const val MUTED = 0xFF9FB3C8.toInt()

    /** Kartı çizer ve `cacheDir/summary` altına yazar; hata olursa null. [context] arayüz dilinde olmalı. */
    suspend fun create(context: Context, summary: PlaySummary): File? = runCatching {
        val posters = loadPosters(context, summary)
        withContext(Dispatchers.Default) {
            val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
            draw(Canvas(bitmap), context, summary, posters)
            withContext(Dispatchers.IO) { write(context, summary.year, bitmap) }.also { bitmap.recycle() }
        }
    }.getOrNull()

    private fun write(context: Context, year: Int, bitmap: Bitmap): File {
        val dir = File(context.cacheDir, "summary").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "play-summary-$year.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return file
    }

    private suspend fun loadPosters(context: Context, summary: PlaySummary): Map<String, Bitmap> {
        val wanted = (listOfNotNull(summary.topSeries) + summary.topTitles).distinctBy { it.key }
        val loader = SingletonImageLoader.get(context)
        val out = HashMap<String, Bitmap>()
        for (title in wanted) {
            val url = TmdbImages.url(title.posterPath, TmdbImages.Size.Poster) ?: continue
            val bitmap = runCatching {
                withTimeoutOrNull(POSTER_TIMEOUT_MS) {
                    val request = ImageRequest.Builder(context).data(url).allowHardware(false).build()
                    (loader.execute(request) as? SuccessResult)?.image?.toBitmap()
                }
            }.getOrNull()
            if (bitmap != null) out[title.key] = bitmap
        }
        return out
    }

    private fun paint(size: Float, color: Int, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun Canvas.text(value: String, x: Float, y: Float, p: TextPaint, maxWidth: Float) {
        val fitted = TextUtils.ellipsize(value, p, maxWidth, TextUtils.TruncateAt.END).toString()
        drawText(fitted, x, y, p)
    }

    private fun draw(canvas: Canvas, context: Context, summary: PlaySummary, posters: Map<String, Bitmap>) {
        val res = context.resources
        val width = WIDTH - 2 * MARGIN
        canvas.drawColor(BG)

        // Başlık + küçük logo.
        drawLogo(canvas, context)
        var y = 330f
        canvas.text(context.getString(R.string.summary_entry_title, summary.year), MARGIN, y, paint(76f, TEXT, bold = true), width)
        canvas.drawRoundRect(RectF(MARGIN, y + 36f, MARGIN + 140f, y + 46f), 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ACCENT })

        // Toplam saat.
        y += 240f
        val hours = summary.totalHours
        canvas.text(res.getQuantityString(R.plurals.summary_hours, hours, hours), MARGIN, y, paint(150f, ACCENT, bold = true), width)
        y += 70f
        canvas.text(context.getString(R.string.summary_hours_label), MARGIN, y, paint(44f, MUTED), width)

        // Film / dizi / bölüm.
        y += 170f
        val column = width / 3f
        val stats = listOf(
            summary.moviesFinished to R.plurals.summary_movies_label,
            summary.seriesCount to R.plurals.summary_series_label,
            summary.episodeCount to R.plurals.summary_episodes_label,
        )
        stats.forEachIndexed { i, (count, label) ->
            val x = MARGIN + i * column
            canvas.text(count.toString(), x, y, paint(96f, TEXT, bold = true), column - 20f)
            canvas.text(res.getQuantityString(label, count), x, y + 56f, paint(38f, MUTED), column - 20f)
        }
        y += 56f

        summary.topSeries?.let { series ->
            y += 110f
            canvas.text(context.getString(R.string.summary_top_series), MARGIN, y, paint(40f, MUTED), width)
            y += 36f
            val poster = RectF(MARGIN, y, MARGIN + 180f, y + 270f)
            drawPoster(canvas, posters[series.key], poster)
            val textX = poster.right + 40f
            val textWidth = WIDTH - MARGIN - textX
            canvas.text(series.title, textX, y + 110f, paint(54f, TEXT, bold = true), textWidth)
            canvas.text(
                res.getQuantityString(R.plurals.summary_episodes_count, series.episodes, series.episodes),
                textX, y + 180f, paint(44f, ACCENT), textWidth,
            )
            y += 270f
        }

        if (summary.topTitles.isNotEmpty()) {
            y += 100f
            canvas.text(context.getString(R.string.summary_top_titles), MARGIN, y, paint(40f, MUTED), width)
            y += 36f
            val posterWidth = 240f
            val gap = (width - 3 * posterWidth) / 2f
            val titlePaint = paint(34f, TEXT)
            summary.topTitles.forEachIndexed { i, title: SummaryTitle ->
                val x = MARGIN + i * (posterWidth + gap)
                val rect = RectF(x, y, x + posterWidth, y + posterWidth * 1.5f)
                drawPoster(canvas, posters[title.key], rect)
                canvas.text(title.title, x, rect.bottom + 52f, titlePaint, posterWidth)
            }
        }
    }

    private fun drawLogo(canvas: Canvas, context: Context) {
        val logo = runCatching { BitmapFactory.decodeResource(context.resources, R.drawable.logo) }.getOrNull() ?: return
        val height = 84f
        val logoWidth = height * logo.width / logo.height
        val dst = RectF(MARGIN - 10f, 110f, MARGIN - 10f + logoWidth, 110f + height)
        canvas.drawBitmap(logo, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        logo.recycle()
    }

    private fun drawPoster(canvas: Canvas, bitmap: Bitmap?, rect: RectF) {
        val radius = 28f
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SURFACE }
        canvas.drawRoundRect(rect, radius, radius, fill)
        if (bitmap != null) {
            val save = canvas.save()
            val path = android.graphics.Path().apply { addRoundRect(rect, radius, radius, android.graphics.Path.Direction.CW) }
            canvas.clipPath(path)
            // Ortadan 2:3 kırp.
            val srcRatio = bitmap.width.toFloat() / bitmap.height
            val dstRatio = rect.width() / rect.height()
            val src = if (srcRatio > dstRatio) {
                val w = (bitmap.height * dstRatio).toInt()
                android.graphics.Rect((bitmap.width - w) / 2, 0, (bitmap.width + w) / 2, bitmap.height)
            } else {
                val h = (bitmap.width / dstRatio).toInt()
                android.graphics.Rect(0, (bitmap.height - h) / 2, bitmap.width, (bitmap.height + h) / 2)
            }
            canvas.drawBitmap(bitmap, src, rect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            canvas.restoreToCount(save)
        }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BORDER; style = Paint.Style.STROKE; strokeWidth = 3f }
        canvas.drawRoundRect(rect, radius, radius, stroke)
    }
}
