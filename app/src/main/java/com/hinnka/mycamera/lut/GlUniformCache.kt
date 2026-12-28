package com.hinnka.mycamera.lut

import android.opengl.EGL14
import android.opengl.GLES30
import java.util.concurrent.ConcurrentHashMap

/**
 * Caches GLES uniform locations per EGL context + GL program ID so 120Hz preview rendering
 * avoids repeated `glGetUniformLocation` JNI lookups every frame without cross-context collisions.
 */
object GlUniformCache {
    private val cache = ConcurrentHashMap<Long, ConcurrentHashMap<Int, ConcurrentHashMap<String, Int>>>()

    private fun currentContextHandle(): Long =
        runCatching { EGL14.eglGetCurrentContext()?.nativeHandle ?: 0L }.getOrDefault(0L)

    fun loc(program: Int, name: String): Int {
        if (program == 0) return -1
        val ctx = currentContextHandle()
        if (ctx == 0L) return GLES30.glGetUniformLocation(program, name)
        val byProgram = cache.computeIfAbsent(ctx) { ConcurrentHashMap() }
        val table = byProgram.computeIfAbsent(program) { ConcurrentHashMap() }
        return table.computeIfAbsent(name) { GLES30.glGetUniformLocation(program, name) }
    }

    fun invalidate(program: Int) {
        if (program == 0) return
        val ctx = currentContextHandle()
        if (ctx != 0L) {
            cache[ctx]?.remove(program)
        } else {
            cache.values.forEach { it.remove(program) }
        }
    }

    fun invalidateContext(contextHandle: Long) {
        if (contextHandle != 0L) {
            cache.remove(contextHandle)
        }
    }
}
