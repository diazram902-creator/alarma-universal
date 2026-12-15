package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

enum class AlarmMediaKind {
    MP3,
    VIDEO
}

data class ImportedMedia(
    val kind: AlarmMediaKind,
    val filePath: String,
    val displayName: String,
    val durationMs: Long,
    val thumbnailPath: String? = null
)

class AlarmMediaManager(private val context: Context) {

    private val mp3Dir: File
        get() = File(context.filesDir, "alarm_sounds").apply {
            if (!exists()) mkdirs()
        }

    private val videoDir: File
        get() = File(context.filesDir, "alarm_videos").apply {
            if (!exists()) mkdirs()
        }

    private val thumbDir: File
        get() = File(context.filesDir, "alarm_thumbs").apply {
            if (!exists()) mkdirs()
        }

    suspend fun importMp3FromUri(uri: Uri): Result<ImportedMedia> = withContext(Dispatchers.IO) {
        runCatching {
            val rawName = queryDisplayName(uri) ?: "sonido_alarma.mp3"
            val displayName = ensureExtension(rawName, ".mp3")
            val safeFileName = sanitizeFileName(displayName)
            val uniqueFile = File(mp3Dir, "${System.currentTimeMillis()}__$safeFileName")

            copyUriToFile(uri, uniqueFile)
            val durationMs = extractDurationMs(uniqueFile.absolutePath)

            ImportedMedia(
                kind = AlarmMediaKind.MP3,
                filePath = uniqueFile.absolutePath,
                displayName = displayName,
                durationMs = durationMs
            )
        }
    }

    suspend fun importVideoFromUri(uri: Uri): Result<ImportedMedia> = withContext(Dispatchers.IO) {
        runCatching {
            val rawName = queryDisplayName(uri) ?: "video_alarma.mp4"
            val displayName = ensureExtension(rawName, ".mp4")
            val safeFileName = sanitizeFileName(displayName)
            val timestamp = System.currentTimeMillis()
            val uniqueFile = File(videoDir, "${timestamp}__$safeFileName")

            copyUriToFile(uri, uniqueFile)
            val durationMs = extractDurationMs(uniqueFile.absolutePath)
            val thumbPath = generateAndSaveVideoThumbnail(uniqueFile.absolutePath, timestamp)

            ImportedMedia(
                kind = AlarmMediaKind.VIDEO,
                filePath = uniqueFile.absolutePath,
                displayName = displayName,
                durationMs = durationMs,
                thumbnailPath = thumbPath
            )
        }
    }

    suspend fun listSavedMp3s(): List<ImportedMedia> = withContext(Dispatchers.IO) {
        val files = mp3Dir.listFiles()?.filter { it.isFile && it.length() > 0L } ?: emptyList()
        files.sortedByDescending { it.lastModified() }.map { file ->
            val cleanName = file.name.substringAfter("__", file.name)
            ImportedMedia(
                kind = AlarmMediaKind.MP3,
                filePath = file.absolutePath,
                displayName = cleanName,
                durationMs = extractDurationMs(file.absolutePath)
            )
        }
    }

    suspend fun listSavedVideos(): List<ImportedMedia> = withContext(Dispatchers.IO) {
        val files = videoDir.listFiles()?.filter { it.isFile && it.length() > 0L } ?: emptyList()
        files.sortedByDescending { it.lastModified() }.map { file ->
            val prefix = file.name.substringBefore("__", "")
            val cleanName = file.name.substringAfter("__", file.name)
            val thumbFile = File(thumbDir, "thumb_$prefix.jpg").takeIf { it.exists() }
            ImportedMedia(
                kind = AlarmMediaKind.VIDEO,
                filePath = file.absolutePath,
                displayName = cleanName,
                durationMs = extractDurationMs(file.absolutePath),
                thumbnailPath = thumbFile?.absolutePath
            )
        }
    }

    suspend fun deleteSavedMedia(media: ImportedMedia): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val target = File(media.filePath)
            val allowedDir = if (media.kind == AlarmMediaKind.MP3) mp3Dir else videoDir
            val deletedMain = if (target.exists() && target.parentFile?.absolutePath == allowedDir.absolutePath) {
                target.delete()
            } else {
                false
            }
            media.thumbnailPath?.let { path ->
                val thumb = File(path)
                if (thumb.exists() && thumb.parentFile?.absolutePath == thumbDir.absolutePath) {
                    thumb.delete()
                }
            }
            deletedMain
        }.getOrDefault(false)
    }

    private fun copyUriToFile(uri: Uri, destination: File) {
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(destination).use { output ->
                input.copyTo(output)
            }
        } ?: error("No se pudo abrir el archivo seleccionado")

        if (!destination.exists() || destination.length() == 0L) {
            destination.delete()
            error("El archivo seleccionado está vacío")
        }
    }

    private fun generateAndSaveVideoThumbnail(videoPath: String, timestamp: Long): String? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(videoPath)
            val frame = retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
            if (frame != null) {
                val thumbFile = File(thumbDir, "thumb_$timestamp.jpg")
                FileOutputStream(thumbFile).use { out ->
                    frame.compress(Bitmap.CompressFormat.JPEG, 82, out)
                }
                frame.recycle()
                thumbFile.absolutePath
            } else null
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun ensureExtension(name: String, defaultExt: String): String {
        val trimmed = name.trim().ifEmpty { "archivo$defaultExt" }
        return if (trimmed.contains('.')) trimmed else "$trimmed$defaultExt"
    }

    private fun sanitizeFileName(name: String): String {
        return name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80)
    }

    private fun extractDurationMs(filePath: String): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(filePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    companion object {
        fun formatDuration(durationMs: Long): String {
            if (durationMs <= 0L) return ""
            val totalSeconds = (durationMs / 1000L).toInt()
            val mins = totalSeconds / 60
            val secs = totalSeconds % 60
            return String.format("%d:%02d", mins, secs)
        }
    }
}
