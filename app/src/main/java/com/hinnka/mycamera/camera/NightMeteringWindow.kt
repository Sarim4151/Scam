package com.hinnka.mycamera.camera

/** Fresh, unlocked hardware-AE results only; stable unknown-AE metadata has its own gate. */
internal class NightMeteringWindow(private var lastFrame: Long) {
    data class Measurement(val iso: Int, val exposureNs: Long)
    var samples = 0
        private set
    private var stable = 0
    private var settledRun = 0
    private var previousProduct = 0.0
    fun offer(frame: Long, iso: Int, exposureNs: Long, autoUnlocked: Boolean, settled: Boolean?): Measurement? {
        if (frame <= lastFrame) return null
        lastFrame = frame
        if (!autoUnlocked || iso <= 0 || exposureNs <= 0L) {
            stable = 0; settledRun = 0; previousProduct = 0.0
            return null
        }
        val product = iso.toDouble() * exposureNs
        stable = if (previousProduct > 0 && kotlin.math.abs(product / previousProduct - 1.0) < .10) stable + 1 else 0
        previousProduct = product
        settledRun = if (settled == true) settledRun + 1 else 0
        samples++
        return if (settledRun >= 3 || (settled == null && stable >= 2)) Measurement(iso, exposureNs) else null
    }
}
