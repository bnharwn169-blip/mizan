package com.yazan.core.media

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class YazanBookDocument(
    val title: String,
    val totalPages: Int,
    val uriString: String,
    val pages: List<String>,
)

/**
 * Real PDF & plain-text reader powered by Operit's bundled PDFBox library.
 */
object YazanPdfEngine {
    suspend fun loadDocument(context: Context, uri: Uri, maxPages: Int = 250): Result<YazanBookDocument> =
        withContext(Dispatchers.IO) {
            runCatching {
                PDFBoxResourceLoader.init(context.applicationContext)
                val title = resolveName(context, uri)
                val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
                val isPdf = mime.contains("pdf") || title.lowercase().endsWith(".pdf")

                val input = context.contentResolver.openInputStream(uri)
                    ?: error("تعذّر فتح الملف المختار")

                input.use { stream ->
                    if (!isPdf) {
                        val raw = stream.bufferedReader(Charsets.UTF_8).readText()
                        val chunks = raw.chunked(1800).ifEmpty { listOf("(ملف فارغ)") }
                        return@runCatching YazanBookDocument(
                            title = title,
                            totalPages = chunks.size,
                            uriString = uri.toString(),
                            pages = chunks,
                        )
                    }

                    PDDocument.load(stream).use { doc ->
                        val total = doc.numberOfPages.coerceAtLeast(1)
                        val count = total.coerceAtMost(maxPages)
                        val stripper = PDFTextStripper()
                        val extracted = buildList(count) {
                            for (page in 1..count) {
                                stripper.startPage = page
                                stripper.endPage = page
                                val text = runCatching { stripper.getText(doc) }.getOrDefault("").trim()
                                add(text.ifEmpty { "(هذه الصفحة صورة أو فارغة — يمكنك استخدام قراءة الشاشة/OCR)" })
                            }
                        }
                        YazanBookDocument(
                            title = title,
                            totalPages = count,
                            uriString = uri.toString(),
                            pages = extracted,
                        )
                    }
                }
            }
        }

    private fun resolveName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val n = c.getString(0)?.trim()
                if (!n.isNullOrBlank()) return n
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "مستند"
    }
}
