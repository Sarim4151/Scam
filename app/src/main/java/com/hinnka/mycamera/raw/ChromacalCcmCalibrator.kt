package com.hinnka.mycamera.raw

import kotlin.math.abs

/**
 * Chromacal-inspired ColorChecker 3x3 Color Correction Matrix (CCM) calibrator.
 *
 * Fits a regularized least-squares 3x3 matrix mapping measured linear camera RGB patches
 * to reference target RGB patches (e.g. ColorChecker 24) and normalizes row sums to
 * `1.0` so D65 neutral whites stay cast-free.
 */
object ChromacalCcmCalibrator {

    /**
     * Fits a row-major 3x3 CCM mapping [measuredRgb] (`N x 3`) → [referenceRgb] (`N x 3`).
     * Returns identity matrix if inputs are invalid or underdetermined.
     */
    fun fitNeutralCcm(
        measuredRgb: List<FloatArray>,
        referenceRgb: List<FloatArray>,
        ridgeLambda: Float = 1e-4f,
    ): FloatArray {
        val n = minOf(measuredRgb.size, referenceRgb.size)
        if (n < 3) return identity()

        // Normal equations: (X^T X + lambda * I) * M = X^T Y
        val xtx = Array(3) { DoubleArray(3) }
        val xty = Array(3) { DoubleArray(3) }
        val lam = ridgeLambda.coerceAtLeast(0f).toDouble()

        for (i in 0 until n) {
            val x = measuredRgb[i]
            val y = referenceRgb[i]
            if (x.size < 3 || y.size < 3) continue
            if (!x[0].isFinite() || !x[1].isFinite() || !x[2].isFinite()) continue
            if (!y[0].isFinite() || !y[1].isFinite() || !y[2].isFinite()) continue
            for (r in 0..2) {
                for (c in 0..2) {
                    xtx[r][c] += x[r].toDouble() * x[c].toDouble()
                    xty[r][c] += x[r].toDouble() * y[c].toDouble()
                }
            }
        }
        for (d in 0..2) xtx[d][d] += lam

        val out = FloatArray(9)
        for (outChannel in 0..2) {
            val rhs = DoubleArray(3) { r -> xty[r][outChannel] }
            val sol = solve3x3(xtx, rhs) ?: return identity()
            val rowSum = sol[0] + sol[1] + sol[2]
            val norm = if (rowSum.isFinite() && abs(rowSum) > 1e-4) 1.0 / rowSum else 1.0
            out[outChannel * 3 + 0] = (sol[0] * norm).toFloat()
            out[outChannel * 3 + 1] = (sol[1] * norm).toFloat()
            out[outChannel * 3 + 2] = (sol[2] * norm).toFloat()
        }
        return out
    }

    private fun solve3x3(aIn: Array<DoubleArray>, bIn: DoubleArray): DoubleArray? {
        val a = Array(3) { r -> doubleArrayOf(aIn[r][0], aIn[r][1], aIn[r][2], bIn[r]) }
        for (col in 0..2) {
            var pivot = col
            for (r in col + 1..2) {
                if (abs(a[r][col]) > abs(a[pivot][col])) pivot = r
            }
            if (abs(a[pivot][col]) < 1e-10) return null
            val tmp = a[col]
            a[col] = a[pivot]
            a[pivot] = tmp
            val div = a[col][col]
            for (c in col..3) a[col][c] /= div
            for (r in 0..2) {
                if (r == col) continue
                val f = a[r][col]
                for (c in col..3) a[r][c] -= f * a[col][c]
            }
        }
        return doubleArrayOf(a[0][3], a[1][3], a[2][3])
    }

    private fun identity() = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
}
