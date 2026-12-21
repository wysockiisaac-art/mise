package app.mise.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import app.mise.data.RecipeWithDetails
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Sharing a recipe as text, a PDF (for printing) or a recipe file, through Android's Share menu. */
object Sharing {

    /** Runs [item] for each of [items] (with its place in the list), and [header] before each new group. */
    private inline fun <T> withSections(items: List<T>, section: (T) -> String?, header: (String) -> Unit, item: (Int, T) -> Unit) {
        var current: String? = null
        items.forEachIndexed { i, it ->
            val s = section(it)?.takeIf { name -> name.isNotBlank() }
            if (s != current) {
                current = s
                s?.let(header)
            }
            item(i, it)
        }
    }

    fun recipeText(details: RecipeWithDetails, scale: Double = 1.0): String = buildString {
        val r = details.recipe
        appendLine(r.title)
        val meta = listOfNotNull(
            r.servings?.let { s -> "Serves ${Format.quantity(s * scale, null)}" },
            r.totalMinutes?.let { "Total ${Format.minutes(it)}" },
        )
        if (meta.isNotEmpty()) appendLine(meta.joinToString(" · "))
        appendLine()
        appendLine("INGREDIENTS")
        withSections(details.orderedIngredients, { it.section }, { appendLine(); appendLine("$it:") }) { _, ing ->
            val amount = Format.amount(ing, scale)
            appendLine("• " + if (amount != null) "$amount ${ing.name}" else ing.raw)
        }
        appendLine()
        appendLine("STEPS")
        withSections(details.orderedSteps, { it.section }, { appendLine(); appendLine("$it:") }) { i, step ->
            appendLine("${i + 1}. ${step.text}")
        }
        if (r.notes.isNotBlank()) {
            appendLine()
            appendLine("NOTES")
            appendLine(r.notes)
        }
        r.sourceUrl?.let {
            appendLine()
            appendLine("Source: $it")
        }
    }.trim()

    fun shareText(context: Context, subject: String, text: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(send, "Share"))
    }

    fun shareFile(context: Context, file: File, mimeType: String, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, title))
    }

    /** Writes a recipe file (JSON-LD) to the cache for sharing. */
    suspend fun writeRecipeFile(context: Context, name: String, json: String): File = withContext(Dispatchers.IO) {
        val file = File(shareDir(context), safeName(name) + ".recipe.json")
        file.writeText(json)
        file
    }

    /** A clean, printable A4 PDF of the recipe. */
    suspend fun writePdf(context: Context, details: RecipeWithDetails, scale: Double = 1.0): File =
        withContext(Dispatchers.IO) {
            val pageWidth = 595
            val pageHeight = 842
            val margin = 48
            val width = pageWidth - margin * 2

            val titlePaint = TextPaint().apply {
                textSize = 22f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                isAntiAlias = true
            }
            val headingPaint = TextPaint().apply {
                textSize = 13f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                isAntiAlias = true
            }
            val bodyPaint = TextPaint().apply {
                textSize = 11f
                isAntiAlias = true
            }
            val mutedPaint = TextPaint(bodyPaint).apply { color = 0xFF5C5C58.toInt() }
            val subheadingPaint = TextPaint(bodyPaint).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }

            val r = details.recipe
            val blocks = mutableListOf<Pair<String, TextPaint>>()
            blocks += r.title to titlePaint
            val meta = listOfNotNull(
                r.servings?.let { s -> "Serves ${Format.quantity(s * scale, null)}" },
                r.prepMinutes?.let { "Prep ${Format.minutes(it)}" },
                r.cookMinutes?.let { "Cook ${Format.minutes(it)}" },
                r.totalMinutes?.let { "Total ${Format.minutes(it)}" },
            )
            if (meta.isNotEmpty()) blocks += meta.joinToString("  ·  ") to mutedPaint
            blocks += "Ingredients" to headingPaint
            withSections(details.orderedIngredients, { it.section }, { blocks += it to subheadingPaint }) { _, ing ->
                val amount = Format.amount(ing, scale)
                blocks += ("•  " + if (amount != null) "$amount ${ing.name}" else ing.raw) to bodyPaint
            }
            blocks += "Steps" to headingPaint
            withSections(details.orderedSteps, { it.section }, { blocks += it to subheadingPaint }) { i, step ->
                blocks += "${i + 1}.  ${step.text}" to bodyPaint
            }
            if (r.notes.isNotBlank()) {
                blocks += "Notes" to headingPaint
                blocks += r.notes to bodyPaint
            }
            r.sourceUrl?.let { blocks += "Source: $it" to mutedPaint }

            val pdf = PdfDocument()
            var pageNumber = 1
            var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            var y = margin.toFloat()
            for ((text, paint) in blocks) {
                val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(2f, 1f)
                    .build()
                val spaceBefore = when {
                    paint === headingPaint -> 14f
                    paint === subheadingPaint -> 9f
                    else -> 4f
                }
                if (y + spaceBefore + layout.height > pageHeight - margin) {
                    pdf.finishPage(page)
                    pageNumber += 1
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                    y = margin.toFloat()
                }
                y += spaceBefore
                page.canvas.save()
                page.canvas.translate(margin.toFloat(), y)
                layout.draw(page.canvas)
                page.canvas.restore()
                y += layout.height
            }
            pdf.finishPage(page)
            val file = File(shareDir(context), safeName(r.title) + ".pdf")
            file.outputStream().use { pdf.writeTo(it) }
            pdf.close()
            file
        }

    /**
     * The recipe as one tall picture to text to family: the cover photo, title, ingredients and
     * steps. A long method is cut short with a pointer to the source, so the picture stays readable.
     */
    suspend fun writeCard(context: Context, details: RecipeWithDetails, scale: Double = 1.0): File {
        val r = details.recipe
        val cover = r.imageUrl?.let { loadBitmap(context, it) }
        return withContext(Dispatchers.Default) {
            val width = 1080
            val margin = 72
            val textWidth = width - margin * 2
            fun paint(size: Float, bold: Boolean = false, color: Int = INK) = TextPaint().apply {
                textSize = size
                typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
                this.color = color
                isAntiAlias = true
            }
            val title = paint(64f, bold = true)
            val heading = paint(40f, bold = true)
            val body = paint(36f)
            val muted = paint(32f, color = MUTED)
            val subheading = paint(36f, bold = true)

            val blocks = mutableListOf<Triple<String, TextPaint, Float>>()
            blocks += Triple(r.title, title, 0f)
            val meta = listOfNotNull(
                app.mise.domain.RecipeCategory.fromStored(r.category)?.label,
                r.servings?.let { s -> "Serves ${Format.quantity(s * scale, null)}" },
                r.totalMinutes?.let { Format.minutes(it) },
                r.rating?.let { "\u2605".repeat(it) },
            )
            if (meta.isNotEmpty()) blocks += Triple(meta.joinToString("  \u00b7  "), muted, 16f)
            if (details.ingredients.isNotEmpty()) {
                blocks += Triple("Ingredients", heading, 48f)
                withSections(details.orderedIngredients, { it.section }, { blocks += Triple(it, subheading, 28f) }) { _, ing ->
                    val amount = Format.amount(ing, scale)
                    blocks += Triple("\u2022  " + if (amount != null) "$amount ${ing.name}" else ing.raw, body, 12f)
                }
            }
            val steps = details.orderedSteps
            if (steps.isNotEmpty()) {
                blocks += Triple("Steps", heading, 48f)
                withSections(steps.take(MAX_CARD_STEPS), { it.section }, { blocks += Triple(it, subheading, 28f) }) { i, step ->
                    blocks += Triple("${i + 1}.  ${step.text}", body, 16f)
                }
                if (steps.size > MAX_CARD_STEPS) {
                    val more = "\u2026and ${steps.size - MAX_CARD_STEPS} more steps" + if (r.sourceUrl != null) " at the source" else ""
                    blocks += Triple(more, muted, 16f)
                }
            }
            r.sourceUrl?.let { url ->
                val host = runCatching { java.net.URI(url).host?.removePrefix("www.") }.getOrNull() ?: url
                blocks += Triple(host, muted, 48f)
            }

            val layouts = blocks.map { (text, p, space) ->
                StaticLayout.Builder.obtain(text, 0, text.length, p, textWidth)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(6f, 1f)
                    .build() to space
            }
            val coverHeight = if (cover != null) width * 3 / 4 else 0
            val textHeight = layouts.sumOf { (l, space) -> l.height + space.toInt() }
            val height = (coverHeight + margin + textHeight + margin).coerceAtMost(MAX_CARD_HEIGHT)

            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(PAPER)
            if (cover != null) {
                // Centre-crop the photo into the top of the card.
                val scaleBy = maxOf(width.toFloat() / cover.width, coverHeight.toFloat() / cover.height)
                val w = width / scaleBy
                val h = coverHeight / scaleBy
                val left = ((cover.width - w) / 2).toInt()
                val top = ((cover.height - h) / 2).toInt()
                canvas.drawBitmap(
                    cover,
                    Rect(left, top, left + w.toInt(), top + h.toInt()),
                    Rect(0, 0, width, coverHeight),
                    Paint(Paint.FILTER_BITMAP_FLAG),
                )
            }
            var y = (coverHeight + margin).toFloat()
            for ((layout, space) in layouts) {
                y += space
                if (y + layout.height > height - margin) break
                canvas.save()
                canvas.translate(margin.toFloat(), y)
                layout.draw(canvas)
                canvas.restore()
                y += layout.height
            }
            val file = File(shareDir(context), safeName(r.title) + ".png")
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            file
        }
    }

    /** The cover, from the web or the phone; null if it can't be loaded, and the card is made without it. */
    private suspend fun loadBitmap(context: Context, urlOrPath: String): Bitmap? {
        val request = ImageRequest.Builder(context)
            .data(imageModel(urlOrPath))
            .size(1080)
            .allowHardware(false)
            .build()
        val result = context.imageLoader.execute(request) as? SuccessResult ?: return null
        return result.drawable.toBitmap()
    }

    private const val MAX_CARD_STEPS = 12
    private const val MAX_CARD_HEIGHT = 5400
    private const val INK = 0xFF1F1F1C.toInt()
    private const val MUTED = 0xFF5C5C58.toInt()
    private const val PAPER = 0xFFFFFDF8.toInt()

    private fun shareDir(context: Context): File = File(context.cacheDir, "shared").apply { mkdirs() }

    private fun safeName(name: String): String =
        name.replace(Regex("""[^A-Za-z0-9 _-]"""), "").trim().replace(' ', '-').ifBlank { "recipe" }.take(60)
}
