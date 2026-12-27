package com.yazan.core.llm

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.ai.assistance.llama.LlamaSession
import com.ai.assistance.operit.api.chat.llmprovider.LlamaProvider
import com.yazan.core.state.BackgroundTaskStatus
import com.yazan.core.state.YazanStateBus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Copies any user-picked .gguf Uri into Operit's real LlamaProvider model directory
 * (/sdcard/Download/Operit/models/llama/) so llama.cpp actually loads and runs it.
 */
object LocalGgufImporter {
    data class ImportResult(
        val fileName: String,
        val absolutePath: String,
        val sizeBytes: Long,
    )

    fun resolveDisplayName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val name = cursor.getString(0)?.trim()
                if (!name.isNullOrBlank()) return name
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "yazan_local.gguf" } ?: "yazan_local.gguf"
    }

    suspend fun importGguf(context: Context, uri: Uri): Result<ImportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val rawName = resolveDisplayName(context, uri)
            val safeName = if (rawName.lowercase().endsWith(".gguf")) rawName else "$rawName.gguf"
            val dir = LlamaProvider.getModelsDir()
            if (!dir.exists() && !dir.mkdirs()) {
                error("تعذّر إنشاء مجلد النماذج: ${dir.absolutePath} — امنح إذن إدارة جميع الملفات أولاً")
            }

            val dest = File(dir, safeName)
            val taskId = "gguf_import"
            YazanStateBus.upsertBackgroundTask(
                BackgroundTaskStatus(taskId, "استيراد $safeName", 5, "جارٍ تجهيز الملف...")
            )

            var totalExpected = -1L
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) {
                    totalExpected = cursor.getLong(0)
                }
            }

            val input = context.contentResolver.openInputStream(uri)
                ?: error("تعذّر قراءة ملف GGUF من المسار المختار")

            var copied = 0L
            try {
                input.use { src ->
                    FileOutputStream(dest).use { dst ->
                        val buffer = ByteArray(1024 * 256)
                        var lastPercent = -1
                        while (true) {
                            val read = src.read(buffer)
                            if (read < 0) break
                            dst.write(buffer, 0, read)
                            copied += read
                            if (totalExpected > 0) {
                                val pct = ((copied * 100L) / totalExpected).toInt().coerceIn(5, 99)
                                if (pct != lastPercent) {
                                    lastPercent = pct
                                    YazanStateBus.upsertBackgroundTask(
                                        BackgroundTaskStatus(
                                            taskId,
                                            "استيراد $safeName",
                                            pct,
                                            "${copied / (1024 * 1024)} MB / ${totalExpected / (1024 * 1024)} MB",
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
                if (copied <= 0L || !dest.exists() || dest.length() <= 0L) {
                    error("الملف المنسوخ فارغ — تأكد من صلاحية التخزين وسلامة ملف .gguf")
                }
            } catch (err: Throwable) {
                runCatching { if (dest.exists()) dest.delete() }
                throw err
            }

            YazanStateBus.upsertBackgroundTask(
                BackgroundTaskStatus(taskId, "اكتمل $safeName", 100, "${copied / (1024 * 1024)} MB", isDone = true)
            )
            ImportResult(safeName, dest.absolutePath, copied)
        }.onFailure {
            YazanStateBus.removeBackgroundTask("gguf_import")
        }
    }

    fun listInstalledModels(): List<File> {
        val dir = LlamaProvider.getModelsDir()
        if (!dir.exists()) return emptyList()
        return dir.listFiles { f -> f.isFile && f.name.lowercase().endsWith(".gguf") }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    /** Safe defaults tuned for Samsung Galaxy S24 FE (8 GB real LPDDR5X RAM). */
    fun s24FeConfig(): LlamaSession.Config = LlamaSession.Config(
        nThreads = 6,
        nCtx = 4096,
        nBatch = 512,
        nUBatch = 256,
        nGpuLayers = 0,
        useMmap = true,
        flashAttention = false,
        kvUnified = true,
        offloadKqv = false,
    )
}
