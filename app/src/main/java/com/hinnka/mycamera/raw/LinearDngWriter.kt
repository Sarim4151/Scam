package com.hinnka.mycamera.raw

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Writes scene-referred aligned/merged linear RGB float buffers as a 16-bit uncompressed
 * Linear DNG (PhotometricInterpretation = 34892 LinearRaw, SamplesPerPixel = 3, BitsPerSample = 16).
 */
object LinearDngWriter {
    private const val TAG_IMAGE_WIDTH = 256
    private const val TAG_IMAGE_LENGTH = 257
    private const val TAG_BITS_PER_SAMPLE = 258
    private const val TAG_COMPRESSION = 259
    private const val TAG_PHOTOMETRIC = 262
    private const val TAG_STRIP_OFFSETS = 273
    private const val TAG_SAMPLES_PER_PIXEL = 277
    private const val TAG_ROWS_PER_STRIP = 278
    private const val TAG_STRIP_BYTE_COUNTS = 279
    private const val TAG_DNG_VERSION = 50706
    private const val TAG_AS_SHOT_NEUTRAL = 50728

    private const val TYPE_BYTE = 1
    private const val TYPE_SHORT = 3
    private const val TYPE_LONG = 4
    private const val TYPE_RATIONAL = 5

    fun write(
        outFile: File,
        linearRgb: FloatArray,
        width: Int,
        height: Int,
    ): Boolean {
        if (width <= 0 || height <= 0 || linearRgb.size < width * height * 3) return false
        return runCatching {
            val pixelBytes = width * height * 3 * 2
            val entryCount = 11
            val ifdOffset = 8
            val ifdSize = 2 + entryCount * 12 + 4
            val extraOffset = ifdOffset + ifdSize
            val bitsOffset = extraOffset            // 6 bytes (3 shorts)
            val neutralOffset = bitsOffset + 8      // 24 bytes (3 rationals)
            val stripOffset = neutralOffset + 24

            val header = ByteBuffer.allocate(stripOffset).order(ByteOrder.LITTLE_ENDIAN)
            // TIFF Little-Endian header
            header.put('I'.code.toByte()).put('I'.code.toByte())
            header.putShort(42)
            header.putInt(ifdOffset)

            header.putShort(entryCount.toShort())
            fun putTag(tag: Int, type: Int, count: Int, valueOrOffset: Int) {
                header.putShort(tag.toShort())
                header.putShort(type.toShort())
                header.putInt(count)
                header.putInt(valueOrOffset)
            }
            putTag(TAG_IMAGE_WIDTH, TYPE_LONG, 1, width)
            putTag(TAG_IMAGE_LENGTH, TYPE_LONG, 1, height)
            putTag(TAG_BITS_PER_SAMPLE, TYPE_SHORT, 3, bitsOffset)
            putTag(TAG_COMPRESSION, TYPE_SHORT, 1, 1) // Uncompressed
            putTag(TAG_PHOTOMETRIC, TYPE_SHORT, 1, 34892) // LinearRaw
            putTag(TAG_STRIP_OFFSETS, TYPE_LONG, 1, stripOffset)
            putTag(TAG_SAMPLES_PER_PIXEL, TYPE_SHORT, 1, 3)
            putTag(TAG_ROWS_PER_STRIP, TYPE_LONG, 1, height)
            putTag(TAG_STRIP_BYTE_COUNTS, TYPE_LONG, 1, pixelBytes)
            putTag(TAG_DNG_VERSION, TYPE_BYTE, 4, 0x00000401) // 1.4.0.0 LE
            putTag(TAG_AS_SHOT_NEUTRAL, TYPE_RATIONAL, 3, neutralOffset)
            header.putInt(0) // next IFD

            // BitsPerSample [16, 16, 16]
            header.position(bitsOffset)
            header.putShort(16).putShort(16).putShort(16)
            // AsShotNeutral [1/1, 1/1, 1/1]
            header.position(neutralOffset)
            repeat(3) { header.putInt(1).putInt(1) }

            BufferedOutputStream(FileOutputStream(outFile), 256 * 1024).use { bos ->
                bos.write(header.array())
                val rowBuf = ByteBuffer.allocate(width * 3 * 2).order(ByteOrder.LITTLE_ENDIAN)
                var srcIdx = 0
                for (y in 0 until height) {
                    rowBuf.clear()
                    for (x in 0 until width * 3) {
                        val v = (linearRgb[srcIdx++].coerceIn(0f, 1f) * 65535f + 0.5f).toInt().coerceIn(0, 65535)
                        rowBuf.putShort(v.toShort())
                    }
                    bos.write(rowBuf.array())
                }
            }
            true
        }.getOrElse { false }
    }
}
