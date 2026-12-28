package com.hinnka.mycamera.gallery

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Persistent per-photo store for stacked AI edits made inside Gallery Edit.
 * Keeps the original photo untouched while allowing the main Gallery Export button
 * to export the exact multi-model AI result automatically.
 */
object GalleryAiEditStore {
    private const val DIR_NAME = "gallery_ai_edits"

    private fun storeDir(context: Context): File =
        File(context.filesDir, DIR_NAME).apply { mkdirs() }

    private fun safeKey(photoId: String): String =
        photoId.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(120)

    fun imageFile(context: Context, photoId: String): File =
        File(storeDir(context), "${safeKey(photoId)}.jpg")

    private fun stepsFile(context: Context, photoId: String): File =
        File(storeDir(context), "${safeKey(photoId)}.steps.txt")

    fun hasEditedLayer(context: Context, photoId: String): Boolean {
        val file = imageFile(context, photoId)
        return file.exists() && file.length() > 0L
    }

    suspend fun saveEditedLayer(
        context: Context,
        photoId: String,
        bitmap: Bitmap,
        appliedSteps: List<String>,
        quality: Int = 97,
    ): Boolean = withContext(Dispatchers.IO) {
        if (bitmap.isRecycled) return@withContext false
        val target = imageFile(context, photoId)
        val tmp = File(target.parentFile, "${target.name}.tmp")
        val ok = runCatching {
            tmp.outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(85, 100), out)
            }
        }.getOrDefault(false)
        if (!ok || !tmp.exists() || tmp.length() <= 0L) {
            tmp.delete()
            return@withContext false
        }
        val moved = tmp.renameTo(target) || run {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
            true
        }
        if (moved) {
            val stepsOk = runCatching {
                val sf = stepsFile(context, photoId)
                val sfTmp = File(sf.parentFile, "${sf.name}.tmp")
                sfTmp.writeText(appliedSteps.joinToString("\n"), Charsets.UTF_8)
                sfTmp.renameTo(sf) || run {
                    sfTmp.copyTo(sf, overwrite = true)
                    sfTmp.delete()
                    true
                }
            }.getOrDefault(false)
            return@withContext stepsOk
        }
        moved
    }

    suspend fun loadEditedBitmap(context: Context, photoId: String): Bitmap? = withContext(Dispatchers.IO) {
        val file = imageFile(context, photoId)
        if (!file.exists() || file.length() <= 0L) return@withContext null
        runCatching {
            BitmapFactory.decodeFile(file.absolutePath)
        }.getOrNull()
    }

    fun loadAppliedSteps(context: Context, photoId: String): List<String> {
        val file = stepsFile(context, photoId)
        if (!file.exists() || file.length() <= 0L) return emptyList()
        return runCatching {
            file.readLines(Charsets.UTF_8).map { it.trim() }.filter { it.isNotEmpty() }
        }.getOrDefault(emptyList())
    }

    fun clearEditedLayer(context: Context, photoId: String) {
        runCatching { imageFile(context, photoId).delete() }
        runCatching { stepsFile(context, photoId).delete() }
    }
}
