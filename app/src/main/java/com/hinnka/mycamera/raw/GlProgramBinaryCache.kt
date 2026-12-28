package com.hinnka.mycamera.raw

import android.content.Context
import android.opengl.GLES30
import android.os.Build
import com.hinnka.mycamera.utils.PLog
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.concurrent.Executors

/**
 * Persistent OpenGL ES 3.0 shader program binary cache (`glProgramBinary` / `glGetProgramBinary`)
 * plus TBDR tile-discard helper (`glInvalidateFramebuffer`) for ARM Mali / Adreno GPUs.
 *
 * Zero image-quality impact: caches the exact compiled GPU machine code keyed by
 * `(Build.FINGERPRINT, GL_RENDERER, GL_VERSION, shaderSourceHash)`. Falls back silently to
 * normal GLSL compilation if the driver or OS updates or any cached blob is invalid.
 */
internal object GlProgramBinaryCache {
    private const val TAG = "GlProgramBinaryCache"
    private const val CACHE_DIR_NAME = "gl_program_binaries"
    private const val MAX_BINARY_BYTES = 4 * 1024 * 1024 // 4 MB safety ceiling per program
    private const val MAX_CACHE_FILES = 160

    @Volatile
    private var cacheDir: File? = null

    private val writerExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "GlBinaryCacheWriter").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }
    }

    private val colorAttachment0 = intArrayOf(GLES30.GL_COLOR_ATTACHMENT0)

    fun init(context: Context) {
        val dir = File(context.applicationContext.cacheDir, CACHE_DIR_NAME)
        runCatching { if (!dir.exists()) dir.mkdirs() }
        cacheDir = dir
    }

    /**
     * Tells tile-based GPUs (Mali / Adreno) that [GLES30.GL_COLOR_ATTACHMENT0] is dead after the
     * current pass has finished reading it, avoiding wasteful DRAM write-back. Bit-identical output.
     */
    private val defaultColorAttachment = intArrayOf(GLES30.GL_COLOR)

    fun invalidateColorAttachment(framebufferTarget: Int = GLES30.GL_FRAMEBUFFER) {
        runCatching {
            val bound = IntArray(1)
            GLES30.glGetIntegerv(GLES30.GL_FRAMEBUFFER_BINDING, bound, 0)
            val att = if (bound[0] == 0) defaultColorAttachment else colorAttachment0
            GLES30.glInvalidateFramebuffer(framebufferTarget, 1, att, 0)
        }
    }

    fun computeKey(name: String, vertexSource: String?, fragmentOrComputeSource: String): String {
        val renderer = runCatching { GLES30.glGetString(GLES30.GL_RENDERER) }.getOrNull().orEmpty()
        val version = runCatching { GLES30.glGetString(GLES30.GL_VERSION) }.getOrNull().orEmpty()
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(Build.FINGERPRINT.toByteArray(Charsets.UTF_8))
        digest.update(0)
        digest.update(renderer.toByteArray(Charsets.UTF_8))
        digest.update(0)
        digest.update(version.toByteArray(Charsets.UTF_8))
        digest.update(0)
        digest.update(name.toByteArray(Charsets.UTF_8))
        digest.update(0)
        if (vertexSource != null) {
            digest.update(vertexSource.toByteArray(Charsets.UTF_8))
            digest.update(0)
        }
        digest.update(fragmentOrComputeSource.toByteArray(Charsets.UTF_8))
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Attempts to load and link a previously cached program binary.
     * Returns a valid GL program handle on hit, or `0` on miss/failure (safe fallback).
     */
    fun tryLoadProgram(key: String): Int {
        val dir = cacheDir ?: return 0
        val file = File(dir, "$key.bin")
        if (!file.isFile || file.length() <= 8L || file.length() > MAX_BINARY_BYTES) return 0

        val raw = runCatching { file.readBytes() }.getOrNull() ?: return 0
        if (raw.size <= 8) return 0

        val header = ByteBuffer.wrap(raw, 0, 8).order(ByteOrder.LITTLE_ENDIAN)
        val format = header.int
        val length = header.int
        if (length <= 0 || length != raw.size - 8) {
            runCatching { file.delete() }
            return 0
        }

        val program = GLES30.glCreateProgram()
        if (program == 0) return 0
        return try {
            val buf = ByteBuffer.allocateDirect(length).order(ByteOrder.nativeOrder())
            buf.put(raw, 8, length)
            buf.position(0)
            GLES30.glProgramBinary(program, format, buf, length)
            val binaryErr = GLES30.glGetError()
            val linked = IntArray(1)
            GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, linked, 0)
            if (binaryErr == GLES30.GL_NO_ERROR && linked[0] != GLES30.GL_FALSE) {
                program
            } else {
                GLES30.glDeleteProgram(program)
                runCatching { file.delete() }
                0
            }
        } catch (t: Throwable) {
            PLog.w(TAG, "Failed loading cached binary $key: ${t.message}")
            GLES30.glDeleteProgram(program)
            runCatching { file.delete() }
            0
        }
    }

    /**
     * Extracts the linked program binary on the current GL thread and persists it asynchronously.
     */
    fun saveProgramBinary(program: Int, key: String) {
        val dir = cacheDir ?: return
        if (program == 0) return
        val lenOut = IntArray(1)
        runCatching {
            GLES30.glGetProgramiv(program, GLES30.GL_PROGRAM_BINARY_LENGTH, lenOut, 0)
        }.onFailure { return }
        val expectedLen = lenOut[0]
        if (expectedLen <= 0 || expectedLen > MAX_BINARY_BYTES) return

        val numFormats = IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_NUM_PROGRAM_BINARY_FORMATS, numFormats, 0)
        if (numFormats[0] <= 0) return

        val actualLen = IntArray(1)
        val formatOut = IntArray(1)
        val buf = ByteBuffer.allocateDirect(expectedLen).order(ByteOrder.nativeOrder())
        val ok = runCatching {
            GLES30.glGetProgramBinary(program, expectedLen, actualLen, 0, formatOut, 0, buf)
            GLES30.glGetError() == GLES30.GL_NO_ERROR
        }.getOrDefault(false)
        if (!ok || actualLen[0] <= 0 || actualLen[0] > expectedLen) return

        val bytes = ByteArray(8 + actualLen[0])
        ByteBuffer.wrap(bytes, 0, 8).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(formatOut[0])
            .putInt(actualLen[0])
        buf.position(0)
        buf.get(bytes, 8, actualLen[0])

        writerExecutor.execute {
            runCatching {
                if (!dir.exists()) dir.mkdirs()
                val existing = dir.listFiles()
                if (existing != null && existing.size >= MAX_CACHE_FILES) {
                    existing.sortedBy { it.lastModified() }.take(existing.size - MAX_CACHE_FILES + 16).forEach { it.delete() }
                }
                val tmp = File(dir, "$key.tmp")
                val target = File(dir, "$key.bin")
                tmp.writeBytes(bytes)
                if (!tmp.renameTo(target)) {
                    runCatching { tmp.delete() }
                }
            }
        }
    }
}
