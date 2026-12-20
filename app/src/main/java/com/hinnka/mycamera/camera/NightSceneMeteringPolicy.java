package com.hinnka.mycamera.camera;

/** Sensor-referred capture gain; deliberately never applied to rendered pixels. */
public final class NightSceneMeteringPolicy {
    private NightSceneMeteringPolicy() {}
    public static double gain(double median, double p99, double captureEv) {
        if (!Double.isFinite(median) || !Double.isFinite(p99) || !Double.isFinite(captureEv)
                || median < 0 || median > 1 || p99 <= 0 || p99 < median || p99 > 1)
            throw new IllegalArgumentException("Unreliable Night scene measurement");
        double target = .04 * Math.pow(2.0, captureEv);
        return Math.min(Math.max(1, Math.min(8, target / median)), Math.max(1, .95 / p99));
    }
}
