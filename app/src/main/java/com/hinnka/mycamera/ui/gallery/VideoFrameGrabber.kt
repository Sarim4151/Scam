package com.hinnka.mycamera.ui.gallery

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.hinnka.mycamera.utils.PLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Extracts a full-resolution still frame from a video URI and saves it to DCIM/Scam_FrameGrabs.
 */
object VideoFrameGrabber {
    private const val TAG = "VideoFrameGrabber"

    suspend fun grabAndSaveFrame(
        context: Context,
        videoUri: Uri,
        positionMs: Long = 0L,
    ): Uri? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        var bitmap: Bitmap? = null
        try {
            retriever.setDataSource(context, videoUri)
            val timeUs = positionMs.coerceAtLeast(0L) * 1000L
            bitmap = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
            val frame = bitmap ?: return@withContext null

            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
            val fileName = "SCAM_FRAME_${stamp}.jpg"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.DATE_TAKEN, System.currentTimeMillis())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/Scam_FrameGrabs")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val outUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
            val ok = try {
                resolver.openOutputStream(outUri)?.use { out ->
                    frame.compress(Bitmap.CompressFormat.JPEG, 96, out)
                } == true
            } catch (e: Exception) {
                false
            }
            if (!ok) {
                runCatching { resolver.delete(outUri, null, null) }
                return@withContext null
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val doneValues = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                runCatching { resolver.update(outUri, doneValues, null, null) }
            }
            PLog.i(TAG, "Saved video frame grab: $fileName (${frame.width}x${frame.height})")
            outUri
        } catch (e: Exception) {
            PLog.w(TAG, "Failed to grab video frame: ${e.message}")
            null
        } finally {
            runCatching { retriever.release() }
            bitmap?.let { if (!it.isRecycled) it.recycle() }
        }
    }
}
