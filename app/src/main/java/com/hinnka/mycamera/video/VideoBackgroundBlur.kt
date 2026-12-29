package com.hinnka.mycamera.video

import android.opengl.GLES30
import com.hinnka.mycamera.utils.PLog

enum class VideoBackgroundBlurStyle(
    val label: String,
    val strength: Float,
    val focusRadius: Float,
    val modeIndex: Int,
) {
    OFF("Off", 0f, 1f, 0),
    NATURAL("Natural", 0.35f, 0.34f, 1),
    CINEMA("Cinema", 0.55f, 0.28f, 1),
    PORTRAIT("Portrait", 0.72f, 0.24f, 2),
    DREAMY("Dreamy", 0.65f, 0.26f, 3),
    TILT_SHIFT("Tilt-Shift", 0.60f, 0.24f, 4),
    ;

    fun next(): VideoBackgroundBlurStyle {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

/**
 * Single-pass lightweight GLES30 subtle background blur for Video mode.
 * Zero GPU cost when [VideoBackgroundBlurStyle.OFF].
 */
internal class VideoBackgroundBlurGl(private val tag: String) {
    data class Output(val textureId: Int, val framebufferId: Int)

    private var programId = 0
    private var texUniform = -1
    private var texelUniform = -1
    private var strengthUniform = -1
    private var radiusUniform = -1
    private var modeUniform = -1
    private var depthMaskUniform = -1
    private var hasDepthMaskUniform = -1
    private var depthTexId = 0
    private var lastDepthVersion = -1L
    private var depthAllocW = 0
    private var depthAllocH = 0
    private var depthUploadBuf: java.nio.ByteBuffer? = null
    private var fboId = 0
    private var texId = 0
    private var allocW = 0
    private var allocH = 0

    private val vertexShader = """
        #version 300 es
        layout(location = 0) in vec4 aPosition;
        layout(location = 1) in vec2 aTexCoord;
        out vec2 vTexCoord;
        void main() {
            vTexCoord = aTexCoord;
            gl_Position = aPosition;
        }
    """.trimIndent()

    private val fragmentShader = """
        #version 300 es
        precision highp float;
        in vec2 vTexCoord;
        uniform sampler2D uTexture;
        uniform vec2 uTexelSize;
        uniform float uStrength;
        uniform float uFocusRadius;
        uniform int uMode;
        uniform sampler2D uDepthMask;
        uniform float uHasDepthMask;
        out vec4 fragColor;

        void main() {
            vec2 c = vTexCoord - vec2(0.5);
            float mask;
            if (uHasDepthMask > 0.5 && uMode != 4) {
                // Depth disparity: 1.0 = near subject (sharp), 0.0 = far background (blurred)
                float nearness = texture(uDepthMask, vTexCoord).r;
                float farDist = 1.0 - nearness;
                mask = smoothstep(uFocusRadius * 0.65, uFocusRadius * 0.65 + 0.38, farDist);
            } else if (uMode == 4) {
                // Tilt-Shift horizontal focus band
                mask = smoothstep(uFocusRadius, uFocusRadius + 0.30, abs(c.y));
            } else if (uMode == 2) {
                // Portrait vertical-oval focus zone
                vec2 p = vec2(c.x * 1.25, c.y * 0.90);
                mask = smoothstep(uFocusRadius, uFocusRadius + 0.34, length(p));
            } else {
                // Natural / Cinema / Dreamy radial soft falloff
                mask = smoothstep(uFocusRadius, uFocusRadius + 0.42, length(c));
            }

            vec3 sharp = texture(uTexture, vTexCoord).rgb;
            float r = mask * uStrength * 5.0;
            if (r < 0.05) {
                fragColor = vec4(sharp, 1.0);
                return;
            }

            vec2 stepUv = uTexelSize * r;
            vec3 acc = sharp * 0.20;
            acc += texture(uTexture, clamp(vTexCoord + vec2(stepUv.x, 0.0), 0.0, 1.0)).rgb * 0.12;
            acc += texture(uTexture, clamp(vTexCoord - vec2(stepUv.x, 0.0), 0.0, 1.0)).rgb * 0.12;
            acc += texture(uTexture, clamp(vTexCoord + vec2(0.0, stepUv.y), 0.0, 1.0)).rgb * 0.12;
            acc += texture(uTexture, clamp(vTexCoord - vec2(0.0, stepUv.y), 0.0, 1.0)).rgb * 0.12;
            acc += texture(uTexture, clamp(vTexCoord + stepUv * 0.72, 0.0, 1.0)).rgb * 0.08;
            acc += texture(uTexture, clamp(vTexCoord - stepUv * 0.72, 0.0, 1.0)).rgb * 0.08;
            acc += texture(uTexture, clamp(vTexCoord + vec2(stepUv.x, -stepUv.y) * 0.72, 0.0, 1.0)).rgb * 0.08;
            acc += texture(uTexture, clamp(vTexCoord + vec2(-stepUv.x, stepUv.y) * 0.72, 0.0, 1.0)).rgb * 0.08;

            if (uMode == 3) {
                // Dreamy: neutral highlight bloom lift so active engine colors match identically on subject & background
                float lum = dot(acc, vec3(0.2126, 0.7152, 0.0722));
                acc += max(lum - 0.65, 0.0) * vec3(0.14) * mask;
            }
            fragColor = vec4(mix(sharp, acc, mask), 1.0);
        }
    """.trimIndent()

    fun renderToTexture(
        sourceTextureId: Int,
        width: Int,
        height: Int,
        style: VideoBackgroundBlurStyle,
        drawQuad: (Int) -> Unit,
    ): Output? {
        if (style == VideoBackgroundBlurStyle.OFF || width <= 0 || height <= 0) return null
        if (!ensureProgram() || !ensureFbo(width, height)) return null

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboId)
        GLES30.glViewport(0, 0, width, height)
        GLES30.glUseProgram(programId)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sourceTextureId)
        GLES30.glUniform1i(texUniform, 0)
        GLES30.glUniform2f(texelUniform, 1f / width.toFloat(), 1f / height.toFloat())
        GLES30.glUniform1f(strengthUniform, style.strength)
        GLES30.glUniform1f(radiusUniform, style.focusRadius)
        GLES30.glUniform1i(modeUniform, style.modeIndex)

        val liveMask = VideoRecorder.latestDepthMask
        if (liveMask != null && liveMask.width > 0 && liveMask.height > 0) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
            uploadDepthMaskIfNeeded(liveMask)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, depthTexId)
            GLES30.glUniform1i(depthMaskUniform, 1)
            GLES30.glUniform1f(hasDepthMaskUniform, 1f)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sourceTextureId)
        } else {
            GLES30.glUniform1f(hasDepthMaskUniform, 0f)
        }
        drawQuad(programId)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        return Output(texId, fboId)
    }

    private fun ensureProgram(): Boolean {
        if (programId != 0) return true
        val vs = compile(GLES30.GL_VERTEX_SHADER, vertexShader)
        val fs = compile(GLES30.GL_FRAGMENT_SHADER, fragmentShader)
        if (vs == 0 || fs == 0) {
            if (vs != 0) GLES30.glDeleteShader(vs)
            if (fs != 0) GLES30.glDeleteShader(fs)
            return false
        }
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        val status = IntArray(1)
        GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            PLog.w(tag, "VideoBackgroundBlurGl link failed: ${GLES30.glGetProgramInfoLog(prog)}")
            GLES30.glDeleteProgram(prog)
            return false
        }
        programId = prog
        texUniform = GLES30.glGetUniformLocation(prog, "uTexture")
        texelUniform = GLES30.glGetUniformLocation(prog, "uTexelSize")
        strengthUniform = GLES30.glGetUniformLocation(prog, "uStrength")
        radiusUniform = GLES30.glGetUniformLocation(prog, "uFocusRadius")
        modeUniform = GLES30.glGetUniformLocation(prog, "uMode")
        depthMaskUniform = GLES30.glGetUniformLocation(prog, "uDepthMask")
        hasDepthMaskUniform = GLES30.glGetUniformLocation(prog, "uHasDepthMask")
        return true
    }

    private fun uploadDepthMaskIfNeeded(mask: VideoDepthMask) {
        if (depthTexId == 0) {
            val ids = IntArray(1)
            GLES30.glGenTextures(1, ids, 0)
            depthTexId = ids[0]
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, depthTexId)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        }
        if (mask.maskBytes.size < mask.width * mask.height) return
        if (mask.version == lastDepthVersion && depthAllocW == mask.width && depthAllocH == mask.height) return
        val needed = mask.width * mask.height
        val buf = depthUploadBuf?.takeIf { it.capacity() >= needed }
            ?: java.nio.ByteBuffer.allocateDirect(needed).also { depthUploadBuf = it }
        buf.clear()
        buf.put(mask.maskBytes, 0, needed)
        buf.flip()
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, depthTexId)
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
        if (depthAllocW != mask.width || depthAllocH != mask.height) {
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_R8, mask.width, mask.height, 0, GLES30.GL_RED, GLES30.GL_UNSIGNED_BYTE, buf)
            depthAllocW = mask.width
            depthAllocH = mask.height
        } else {
            GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, mask.width, mask.height, GLES30.GL_RED, GLES30.GL_UNSIGNED_BYTE, buf)
        }
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 4)
        lastDepthVersion = mask.version
    }

    private fun ensureFbo(width: Int, height: Int): Boolean {
        if (fboId != 0 && texId != 0 && allocW == width && allocH == height) return true
        releaseFbo()
        val fbos = IntArray(1)
        val texs = IntArray(1)
        GLES30.glGenFramebuffers(1, fbos, 0)
        GLES30.glGenTextures(1, texs, 0)
        fboId = fbos[0]
        texId = texs[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, width, height, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboId)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, texId, 0)
        val ok = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        if (!ok) {
            releaseFbo()
            return false
        }
        allocW = width
        allocH = height
        return true
    }

    private fun compile(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            PLog.w(tag, "VideoBackgroundBlurGl compile failed: ${GLES30.glGetShaderInfoLog(shader)}")
            GLES30.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    private fun releaseFbo() {
        if (fboId != 0) {
            GLES30.glDeleteFramebuffers(1, intArrayOf(fboId), 0)
            fboId = 0
        }
        if (texId != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(texId), 0)
            texId = 0
        }
        allocW = 0
        allocH = 0
    }

    fun release() {
        releaseFbo()
        if (depthTexId != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(depthTexId), 0)
            depthTexId = 0
            depthAllocW = 0
            depthAllocH = 0
            lastDepthVersion = -1L
        }
        if (programId != 0) {
            GLES30.glDeleteProgram(programId)
            programId = 0
        }
    }
}
