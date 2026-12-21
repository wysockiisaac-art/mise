package app.mise.importer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/** Photo storage, downscaling, on-device text recognition and PDF page rendering. */
class ScanTools(private val context: Context) {

    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    val photoDir: File get() = File(context.filesDir, "photos").apply { mkdirs() }

    /** Copies a picked or shared image into the app's own storage (so it survives) as a JPEG; returns its path. */
    suspend fun savePhoto(uri: Uri): String = withContext(Dispatchers.IO) {
        val bitmap = decodeScaled(uri, maxSide = 2000) ?: throw IllegalStateException("Couldn't open that image.")
        val file = File(photoDir, "${UUID.randomUUID()}.jpg")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        bitmap.recycle()
        file.absolutePath
    }

    /**
     * Downloads a web image into the app's own storage as a JPEG; returns its path, or null if it
     * couldn't be fetched or decoded. Used for images whose links stop working after a few days.
     */
    suspend fun saveRemotePhoto(url: String, dir: File = photoDir): String? = withContext(Dispatchers.IO) {
        runCatching {
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) Simmer")
            }
            val bytes = try {
                if (connection.responseCode !in 200..299) return@runCatching null
                connection.inputStream.use { it.readBytes() }
            } finally {
                connection.disconnect()
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 2000) sample *= 2
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: return@runCatching null
            val file = File(dir, "${UUID.randomUUID()}.jpg")
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            bitmap.recycle()
            file.absolutePath
        }.getOrNull()
    }

    /**
     * On-device OCR of a web picture, as text blocks in reading order (each block's lines joined
     * with spaces). The picture is downloaded to the cache and deleted afterwards.
     */
    suspend fun slideTextFromUrl(url: String): SlideRecipes.Slide {
        val dir = File(context.cacheDir, "post-images").apply { mkdirs() }
        val path = saveRemotePhoto(url, dir) ?: return SlideRecipes.Slide(url, emptyList())
        return try {
            val image = InputImage.fromFilePath(context, Uri.fromFile(File(path)))
            val blocks = recognizer.process(image).await().textBlocks
            SlideRecipes.Slide(
                imageUrl = url,
                blocks = blocks.map { block -> block.lines.joinToString(" ") { it.text } },
                // Where each line sits and how big its letters are: headings are the largest text.
                lines = blocks.flatMap { block ->
                    block.lines.mapNotNull { line ->
                        line.boundingBox?.let { SlideRecipes.Line(line.text, it.top, it.left, it.height()) }
                    }
                },
            )
        } finally {
            File(path).delete()
        }
    }

    /** The text layer of a PDF (empty for scanned PDFs, which are only pictures). */
    suspend fun pdfText(uri: Uri): String = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.use { input ->
            PDDocument.load(input).use { doc ->
                PDFTextStripper().apply { endPage = minOf(doc.numberOfPages, 20) }.getText(doc)
            }
        } ?: throw IllegalStateException("Couldn't open that PDF.")
    }

    /** On-device OCR (ML Kit). Works offline; best on printed text. */
    suspend fun recognizeText(path: String): String {
        val image = InputImage.fromFilePath(context, Uri.fromFile(File(path)))
        return recognizer.process(image).await().text
    }

    suspend fun recognizeText(bitmap: Bitmap): String =
        recognizer.process(InputImage.fromBitmap(bitmap, 0)).await().text

    suspend fun readBytes(uri: Uri): ByteArray = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Couldn't open that file.")
    }

    /** Renders up to [maxPages] PDF pages to bitmaps for offline OCR. */
    suspend fun renderPdfPages(uri: Uri, maxPages: Int = 10): List<Bitmap> = withContext(Dispatchers.IO) {
        val descriptor: ParcelFileDescriptor = context.contentResolver.openFileDescriptor(uri, "r")
            ?: throw IllegalStateException("Couldn't open that PDF.")
        descriptor.use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                (0 until minOf(renderer.pageCount, maxPages)).map { index ->
                    renderer.openPage(index).use { page ->
                        val scale = 2 // ~144 dpi: enough for OCR
                        val bitmap = Bitmap.createBitmap(page.width * scale, page.height * scale, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmap
                    }
                }
            }
        }
    }

    fun deletePhoto(path: String) {
        val file = File(path)
        if (file.parentFile == photoDir) file.delete()
    }

    /** Scratch space for a video being turned into cover choices. Cleared each time. */
    fun freshFrameDir(): File = File(context.cacheDir, "frames").apply {
        deleteRecursively()
        mkdirs()
    }

    /** Evenly spaced stills from [video] (skipping the very start and end), as JPEGs beside it. */
    suspend fun videoFrames(video: File, count: Int = 8): List<String> = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(video.absolutePath)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?: return@withContext emptyList()
            (1..count).mapNotNull { i ->
                val atUs = durationMs * 1000 * i / (count + 1)
                val frame = retriever.getFrameAtTime(atUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return@mapNotNull null
                val longSide = maxOf(frame.width, frame.height)
                val scaled = if (longSide > 1280) {
                    val ratio = 1280f / longSide
                    Bitmap.createScaledBitmap(frame, (frame.width * ratio).toInt(), (frame.height * ratio).toInt(), true)
                        .also { if (it != frame) frame.recycle() }
                } else {
                    frame
                }
                val file = File(video.parentFile, "frame-$i.jpg")
                file.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                scaled.recycle()
                file.absolutePath
            }.distinct()
        } catch (e: Exception) {
            emptyList()
        } finally {
            retriever.release()
        }
    }

    /**
     * Makes sure a cover chosen during review lives in the photo folder: a picked image
     * (content://) or a video frame in the cache is copied in. Anything else is returned as is.
     */
    suspend fun keepPhoto(pathOrUri: String): String = when {
        pathOrUri.startsWith("content://") -> savePhoto(Uri.parse(pathOrUri))
        pathOrUri.startsWith("/") && File(pathOrUri).parentFile != photoDir -> withContext(Dispatchers.IO) {
            val target = File(photoDir, "${UUID.randomUUID()}.jpg")
            File(pathOrUri).copyTo(target)
            target.absolutePath
        }
        else -> pathOrUri
    }

    private fun decodeScaled(uri: Uri, maxSide: Int): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // With inJustDecodeBounds the decode always returns null; only the sizes in [bounds] matter.
        val boundsStream = resolver.openInputStream(uri) ?: return null
        boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxSide || bounds.outHeight / (sample * 2) >= maxSide) sample *= 2
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val longSide = maxOf(decoded.width, decoded.height)
        if (longSide <= maxSide) return decoded
        val ratio = maxSide.toFloat() / longSide
        val scaled = Bitmap.createScaledBitmap(decoded, (decoded.width * ratio).toInt(), (decoded.height * ratio).toInt(), true)
        if (scaled != decoded) decoded.recycle()
        return scaled
    }
}
