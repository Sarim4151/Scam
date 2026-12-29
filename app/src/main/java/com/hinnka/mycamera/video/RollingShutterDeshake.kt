package com.hinnka.mycamera.video

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.opengl.GLES30
import com.hinnka.mycamera.utils.PLog
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lightweight gyro-assisted rolling-shutter row-skew correction (GLSL fragment shader).
 * Compensates pitch (X), yaw (Y), and roll (Z) angular velocities across the sensor
 * readout window (~16ms default) with zero CPU frame copies.
 */
object GyroRollingShutterTracker : SensorEventListener {
    private var sensorManager: SensorManager? = null
    private var registered = false

    @Volatile var omegaX: Float = 0f
    @Volatile var omegaY: Float = 0f
    @Volatile var omegaZ: Float = 0f

    @Synchronized
    fun ensureStarted(context: Context) {
        if (registered) return
        val sm = context.applicationContext.getSystemService(SensorManager::class.java) ?: return
        val gyro = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE) ?: return
        sensorManager = sm
        registered = runCatching {
            sm.registerListener(this, gyro, SensorManager.SENSOR_DELAY_GAME)
        }.getOrDefault(false)
    }

    @Synchronized
    fun stop() {
        if (!registered) return
        runCatching { sensorManager?.unregisterListener(this) }
        registered = false
        omegaX = 0f
        omegaY = 0f
        omegaZ = 0f
    }

    override fun onSensorChanged(event: SensorEvent?) {
        val v = event?.values ?: return
        if (v.size < 3) return
        // Mild EMA smoothing to suppress MEMS jitter while tracking fast pans cleanly
        omegaX = omegaX * 0.55f + v[0] * 0.45f
        omegaY = omegaY * 0.55f + v[1] * 0.45f
        omegaZ = omegaZ * 0.55f + v[2] * 0.45f
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}

internal class RollingShutterDeshakeGl(private val tag: String) {
    data class Output(val textureId: Int, val framebufferId: Int)

    private var programId = 0
    private var texUniform = -1
    private var gyroUniform = -1
    private var readoutUniform = -1
    private var focalInvUniform = -1
    private var marginUniform = -1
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
        uniform vec3 uGyroRate;
        uniform float uReadoutSec;
        uniform float uFocalInv;
        uniform float uMargin;
        out vec4 fragColor;
        void main() {
            vec2 centered = vTexCoord - vec2(0.5);
            // Subtle margin zoom to avoid black border exposure during rapid skew correction
            float zoom = 1.0 / (1.0 + clamp(uMargin, 0.0, 0.12));
            vec2 baseUv = centered * zoom + vec2(0.5);
            float rowOffset = (baseUv.y - 0.5) * uReadoutSec;
            float rollAngle = clamp(uGyroRate.z * rowOffset, -0.06, 0.06);
            float ca = cos(rollAngle);
            float sa = sin(rollAngle);
            vec2 c = baseUv - vec2(0.5);
            vec2 rot = vec2(c.x * ca - c.y * sa, c.x * sa + c.y * ca) + vec2(0.5);
            float dx = clamp(uGyroRate.y * rowOffset * uFocalInv, -0.04, 0.04);
            float dy = clamp(uGyroRate.x * rowOffset * uFocalInv, -0.04, 0.04);
            vec2 sampleUv = clamp(rot + vec2(dx, dy), vec2(0.001), vec2(0.999));
            fragColor = texture(uTexture, sampleUv);
        }
    """.trimIndent()

    fun renderToTexture(
        sourceTextureId: Int,
        width: Int,
        height: Int,
        omegaX: Float,
        omegaY: Float,
        omegaZ: Float,
        readoutSec: Float = 0.016f,
        drawQuad: (Int) -> Unit,
    ): Output? {
        if (width <= 0 || height <= 0) return null
        if (!ensureProgram() || !ensureFbo(width, height)) return null
        val mag = kotlin.math.sqrt(omegaX * omegaX + omegaY * omegaY + omegaZ * omegaZ)
        val margin = (mag * readoutSec * 0.6f).coerceIn(0.01f, 0.06f)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboId)
        GLES30.glViewport(0, 0, width, height)
        GLES30.glUseProgram(programId)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sourceTextureId)
        GLES30.glUniform1i(texUniform, 0)
        GLES30.glUniform3f(gyroUniform, omegaX, omegaY, omegaZ)
        GLES30.glUniform1f(readoutUniform, readoutSec)
        GLES30.glUniform1f(focalInvUniform, 0.85f)
        GLES30.glUniform1f(marginUniform, margin)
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
            PLog.w(tag, "RollingShutterDeshakeGl link failed: ${GLES30.glGetProgramInfoLog(prog)}")
            GLES30.glDeleteProgram(prog)
            return false
        }
        programId = prog
        texUniform = GLES30.glGetUniformLocation(prog, "uTexture")
        gyroUniform = GLES30.glGetUniformLocation(prog, "uGyroRate")
        readoutUniform = GLES30.glGetUniformLocation(prog, "uReadoutSec")
        focalInvUniform = GLES30.glGetUniformLocation(prog, "uFocalInv")
        marginUniform = GLES30.glGetUniformLocation(prog, "uMargin")
        return true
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
            PLog.w(tag, "RollingShutterDeshakeGl compile failed: ${GLES30.glGetShaderInfoLog(shader)}")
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
        if (programId != 0) {
            GLES30.glDeleteProgram(programId)
            programId = 0
        }
    }
}
