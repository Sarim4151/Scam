package com.hinnka.mycamera.ui.gallery

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.hinnka.mycamera.utils.PLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Lossless keyframe-aligned MP4 trimmer using [MediaExtractor] + [MediaMuxer].
 * Copies encoded video/audio samples directly — zero re-encoding quality loss.
 */
object VideoLosslessTrimmer {
    private const val TAG = "VideoLosslessTrimmer"

    suspend fun trimToMediaStore(
        context: Context,
        sourceUri: Uri,
        startMs: Long,
        endMs: Long,
    ): Uri? = withContext(Dispatchers.IO) {
        if (endMs <= startMs) return@withContext null
        val startUs = startMs.coerceAtLeast(0L) * 1000L
        val endUs = endMs * 1000L
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var outUri: Uri? = null
        val resolver = context.contentResolver
        try {
            extractor.setDataSource(context, sourceUri, null)
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, "SCAM_TRIM_${stamp}.mp4")
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/Scam_Trimmed")
                }
            }
            outUri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
            val pfd = resolver.openFileDescriptor(outUri, "w") ?: run {
                resolver.delete(outUri, null, null)
                return@withContext null
            }
            pfd.use { fd ->
                val trackIndexMap = mutableMapOf<Int, Int>()
                var maxBufSize = 256 * 1024
                val localMuxer = MediaMuxer(fd.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                muxer = localMuxer
                for (i in 0 until extractor.trackCount) {
                    val fmt = extractor.getTrackFormat(i)
                    val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                    if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                        if (fmt.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                            maxBufSize = maxOf(maxBufSize, fmt.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                        }
                        extractor.selectTrack(i)
                        trackIndexMap[i] = localMuxer.addTrack(fmt)
                    }
                }
                if (trackIndexMap.isEmpty()) {
                    resolver.delete(outUri, null, null)
                    return@withContext null
                }
                localMuxer.start()
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                val buf = ByteBuffer.allocate(maxBufSize.coerceIn(64 * 1024, 4 * 1024 * 1024))
                val info = MediaCodec.BufferInfo()
                while (true) {
                    val track = extractor.sampleTrackIndex
                    if (track < 0) break
                    val sampleTimeUs = extractor.sampleTime
                    if (sampleTimeUs > endUs) break
                    val size = extractor.readSampleData(buf, 0)
                    if (size < 0) break
                    val dstTrack = trackIndexMap[track]
                    if (dstTrack != null && sampleTimeUs >= startUs) {
                        info.offset = 0
                        info.size = size
                        info.presentationTimeUs = (sampleTimeUs - startUs).coerceAtLeast(0L)
                        info.flags = extractor.sampleFlags
                        localMuxer.writeSampleData(dstTrack, buf, info)
                    }
                    extractor.advance()
                }
                localMuxer.stop()
            }
            PLog.i(TAG, "Lossless trim saved: ${startMs}ms..${endMs}ms")
            outUri
        } catch (e: Exception) {
            PLog.w(TAG, "Lossless trim failed: ${e.message}")
            outUri?.let { runCatching { resolver.delete(it, null, null) } }
            null
        } finally {
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }
}
