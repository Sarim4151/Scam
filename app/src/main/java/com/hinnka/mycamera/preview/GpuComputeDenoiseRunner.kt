package com.hinnka.mycamera.preview

import android.content.Context
import android.opengl.GLES31
import com.hinnka.mycamera.utils.PLog

/**
 * Real OpenGL ES 3.10 compute-shader runner executing `assets/shaders/bilateral_denoise_cs.glsl`
 * directly on GPU (Mali-G615, Adreno) via `glDispatchCompute` with `GL_SHADER_IMAGE_ACCESS_BARRIER_BIT`.
 * Must be called on a thread with an active EGL/GLES 3.1 context.
 */
class GpuComputeDenoiseRunner(context: Context) {
    private val appContext: Context = context.applicationContext
    private var programId: Int = 0
    private var initFailed: Boolean = false

    fun ensureCompiled(): Boolean {
        if (programId != 0) return true
        if (initFailed) return false
        val src = GpuComputeDenoiseShader.loadSource(appContext) ?: run {
            initFailed = true
            return false
        }
        val shader = GLES31.glCreateShader(GLES31.GL_COMPUTE_SHADER)
        if (shader == 0) {
            initFailed = true
            return false
        }
        return try {
            GLES31.glShaderSource(shader, src)
            GLES31.glCompileShader(shader)
            val compiled = IntArray(1)
            GLES31.glGetShaderiv(shader, GLES31.GL_COMPILE_STATUS, compiled, 0)
            if (compiled[0] == 0) {
                PLog.w(TAG, "Compute shader compile failed: ${GLES31.glGetShaderInfoLog(shader)}")
                initFailed = true
                return false
            }
            val prog = GLES31.glCreateProgram()
            if (prog == 0) {
                initFailed = true
                return false
            }
            GLES31.glAttachShader(prog, shader)
            GLES31.glLinkProgram(prog)
            val linked = IntArray(1)
            GLES31.glGetProgramiv(prog, GLES31.GL_LINK_STATUS, linked, 0)
            if (linked[0] == 0) {
                PLog.w(TAG, "Compute program link failed: ${GLES31.glGetProgramInfoLog(prog)}")
                GLES31.glDeleteProgram(prog)
                initFailed = true
                return false
            }
            programId = prog
            true
        } catch (t: Throwable) {
            PLog.w(TAG, "Compute shader unavailable on this GPU: ${t.message}")
            initFailed = true
            false
        } finally {
            GLES31.glDeleteShader(shader)
        }
    }

    /**
     * Dispatches 5×5 edge-preserving bilateral denoising from [inputTexId] into [outputTexId].
     * Both textures must be immutable `GL_RGBA8` storage (`glTexStorage2D`) of size [width]×[height].
     */
    fun dispatch(
        inputTexId: Int,
        outputTexId: Int,
        width: Int,
        height: Int,
        sigmaSpatial: Float = 1.6f,
        sigmaRange: Float = 0.08f,
    ): Boolean {
        if (width <= 0 || height <= 0 || inputTexId == 0 || outputTexId == 0 || inputTexId == outputTexId) return false
        if (!ensureCompiled()) return false
        return try {
            val safeSpatial = if (sigmaSpatial.isFinite()) sigmaSpatial.coerceIn(0.4f, 4.0f) else 1.6f
            val safeRange = if (sigmaRange.isFinite()) sigmaRange.coerceIn(0.01f, 0.35f) else 0.08f
            while (GLES31.glGetError() != GLES31.GL_NO_ERROR) { /* drain prior errors */ }
            GLES31.glUseProgram(programId)
            GLES31.glUniform1f(0, safeSpatial)
            GLES31.glUniform1f(1, safeRange)
            GLES31.glBindImageTexture(0, inputTexId, 0, false, 0, GLES31.GL_READ_ONLY, GLES31.GL_RGBA8)
            GLES31.glBindImageTexture(1, outputTexId, 0, false, 0, GLES31.GL_WRITE_ONLY, GLES31.GL_RGBA8)
            val gx = (width + 7) / 8
            val gy = (height + 7) / 8
            GLES31.glDispatchCompute(gx, gy, 1)
            GLES31.glMemoryBarrier(
                GLES31.GL_SHADER_IMAGE_ACCESS_BARRIER_BIT or GLES31.GL_TEXTURE_FETCH_BARRIER_BIT
            )
            GLES31.glGetError() == GLES31.GL_NO_ERROR
        } catch (t: Throwable) {
            PLog.w(TAG, "Compute dispatch skipped: ${t.message}")
            false
        }
    }

    fun release() {
        if (programId != 0) {
            runCatching { GLES31.glDeleteProgram(programId) }
            programId = 0
        }
    }

    companion object {
        private const val TAG = "GpuComputeDenoise"
    }
}
