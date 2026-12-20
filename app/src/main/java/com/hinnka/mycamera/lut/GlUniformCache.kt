package com.hinnka.mycamera.lut

import android.opengl.GLES30
import java.util.concurrent.ConcurrentHashMap

/**
 * Caches GLES uniform locations per GL program ID so 120Hz preview rendering avoids
 * repeated `glGetUniformLocation` JNI lookups every frame.
 */
object GlUniformCache {
    private val cache = ConcurrentHashMap<Int, ConcurrentHashMap<String, Int>>()

    fun loc(program: Int, name: String): Int {
        if (program == 0) return -1
        val table = cache.getOrPut(program) { ConcurrentHashMap() }
        return table.getOrPut(name) { GLES30.glGetUniformLocation(program, name) }
    }

    fun invalidate(program: Int) {
        cache.remove(program)
    }
}
