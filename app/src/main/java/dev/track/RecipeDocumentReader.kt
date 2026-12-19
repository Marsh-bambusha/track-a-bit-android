package dev.track

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

internal suspend fun readRecipeDocument(context: Context, uri: Uri): String = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    val mime = resolver.getType(uri) ?: android.webkit.MimeTypeMap.getSingleton()
        .getMimeTypeFromExtension(uri.lastPathSegment?.substringAfterLast('.')?.lowercase(java.util.Locale.ROOT)).orEmpty()
    when {
        mime.startsWith("text/") -> checkNotNull(resolver.openInputStream(uri)).bufferedReader().use {
            val buffer = CharArray(32001)
            var size = 0
            while (size < buffer.size) {
                val read = it.read(buffer, size, buffer.size - size)
                if (read < 0) break
                size += read
            }
            require(size <= 32000) { "Recipe text exceeds 32,000 characters." }
            String(buffer, 0, size)
        }
        mime == "application/pdf" -> recognizePdf(context, uri)
        mime.startsWith("image/") -> TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).use {
            it.read(InputImage.fromFilePath(context, uri)).take(32000)
        }
        else -> error("Choose a text file, PDF or image.")
    }
}

private suspend fun recognizePdf(context: Context, uri: Uri): String {
    val file = File.createTempFile("recipe-", ".pdf", context.cacheDir)
    try {
        checkNotNull(context.contentResolver.openInputStream(uri)).use { input ->
            file.outputStream().use { output ->
                val bytes = ByteArray(8192)
                var total = 0
                while (true) {
                    val length = input.read(bytes)
                    if (length < 0) break
                    total += length
                    require(total <= 20 * 1024 * 1024) { "Choose a PDF smaller than 20 MB." }
                    output.write(bytes, 0, length)
                }
            }
        }
        val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        val renderer = try { PdfRenderer(descriptor) } catch (e: Exception) { descriptor.close(); throw e }
        return renderer.use { pdf ->
            require(pdf.pageCount <= 8) { "Choose a PDF with up to eight pages." }
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).use { reader ->
                buildString {
                    repeat(pdf.pageCount) { index ->
                        pdf.openPage(index).use { page ->
                            val scale = 1800f / maxOf(page.width, page.height)
                            val bitmap = Bitmap.createBitmap((page.width * scale).toInt().coerceAtLeast(1),
                                (page.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                            bitmap.eraseColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            appendLine(reader.read(InputImage.fromBitmap(bitmap, 0)))
                        }
                    }
                }.take(32000)
            }
        }
    } finally {
        file.delete()
    }
}

private suspend fun TextRecognizer.read(image: InputImage): String = suspendCancellableCoroutine { continuation ->
    process(image)
        .addOnSuccessListener { if (continuation.isActive) continuation.resume(it.text) }
        .addOnFailureListener { if (continuation.isActive) continuation.resumeWithException(it) }
        .addOnCanceledListener { continuation.cancel() }
}
