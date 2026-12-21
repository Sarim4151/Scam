package com.hinnka.mycamera.utils

import androidx.exifinterface.media.ExifInterface
import java.io.File

/**
 * Strips sensitive metadata (GPS coordinates, device serial/unique ID, maker notes,
 * and optionally capture timestamps) from a copied JPEG before sharing externally,
 * while preserving original gallery EXIF intact.
 */
object ExifPrivacyScrubber {
    private val SENSITIVE_TAGS = listOf(
        ExifInterface.TAG_GPS_LATITUDE,
        ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE,
        ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE,
        ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_TIMESTAMP,
        ExifInterface.TAG_GPS_DATESTAMP,
        ExifInterface.TAG_GPS_PROCESSING_METHOD,
        ExifInterface.TAG_GPS_SPEED,
        ExifInterface.TAG_GPS_DEST_LATITUDE,
        ExifInterface.TAG_GPS_DEST_LONGITUDE,
        ExifInterface.TAG_CAMERA_OWNER_NAME,
        ExifInterface.TAG_BODY_SERIAL_NUMBER,
        ExifInterface.TAG_LENS_SERIAL_NUMBER,
        ExifInterface.TAG_MAKER_NOTE,
        ExifInterface.TAG_USER_COMMENT,
        ExifInterface.TAG_IMAGE_UNIQUE_ID,
    )

    private val TIMESTAMP_TAGS = listOf(
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_SUBSEC_TIME,
        ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
        ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,
        ExifInterface.TAG_OFFSET_TIME,
        ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
        ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
    )

    fun scrubFile(file: File, stripTimestamps: Boolean = true): Boolean = runCatching {
        if (!file.isFile || !file.canWrite()) return false
        val exif = ExifInterface(file.absolutePath)
        SENSITIVE_TAGS.forEach { tag -> exif.setAttribute(tag, null) }
        if (stripTimestamps) {
            TIMESTAMP_TAGS.forEach { tag -> exif.setAttribute(tag, null) }
        }
        exif.saveAttributes()
        true
    }.getOrDefault(false)

    fun createScrubbedShareCopy(source: File, cacheDir: File, stripTimestamps: Boolean = true): File? = runCatching {
        if (!source.isFile) return null
        val outDir = File(cacheDir, "scrubbed_share").apply { mkdirs() }
        val copy = File(outDir, source.name)
        source.copyTo(copy, overwrite = true)
        if (scrubFile(copy, stripTimestamps)) copy else null
    }.getOrNull()
}
