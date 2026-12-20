package com.hinnka.mycamera.camera;

/** Conservative burst budget; tracked-subject motion is evidence of motion, never proof of stillness. */
public final class RawNightCapturePolicy {
    private RawNightCapturePolicy() {}
    public static final class Plan {
        public final int frames;
        public final long exposureCeilingNs;
        public final boolean motionLimited;
        private Plan(int frames, long exposureCeilingNs, boolean motionLimited) {
            this.frames = frames; this.exposureCeilingNs = exposureCeilingNs;
            this.motionLimited = motionLimited;
        }
    }
    public static Plan choose(int requestedFrames, long requestedCeilingNs, float trackedMotion,
                              boolean tripodQualified, int thermalStatus) {
        return choose(requestedFrames, requestedCeilingNs, trackedMotion, tripodQualified, thermalStatus, 15);
    }

    public static Plan choose(int requestedFrames, long requestedCeilingNs, float trackedMotion,
                              boolean tripodQualified, int thermalStatus, int maxBurstFrames) {
        int upperFrames = Math.max(3, maxBurstFrames);
        int frames = Math.max(3, Math.min(upperFrames, requestedFrames));
        long ceiling = Math.max(1_000_000L, Math.min(1_000_000_000L, requestedCeilingNs));
        if (!tripodQualified) ceiling = Math.min(ceiling, 125_000_000L);
        boolean moving = Float.isFinite(trackedMotion) && trackedMotion > .05f;
        if (moving) ceiling = Math.min(ceiling, trackedMotion > .16f ? 33_333_333L : 66_666_666L);
        if (thermalStatus >= 3) frames = 3;
        return new Plan(frames, ceiling, moving);
    }
    public static final class Exposure {
        public final int iso;
        public final long exposureNs;
        private Exposure(int iso, long exposureNs) { this.iso = iso; this.exposureNs = exposureNs; }
    }
    /** Preserve metered photons where achievable, obey the motion ceiling, and clamp to real sensor bounds. */
    public static Exposure allocateExposure(int iso, long exposureNs, int minimumIso, int maximumIso,
                                           long minimumExposureNs, long maximumExposureNs, long ceilingNs) {
        if (iso <= 0 || exposureNs <= 0 || minimumIso <= 0 || maximumIso < minimumIso ||
                minimumExposureNs <= 0 || maximumExposureNs < minimumExposureNs || ceilingNs <= 0)
            throw new IllegalArgumentException("Invalid RAW Night exposure bounds");
        long upper = Math.max(minimumExposureNs, Math.min(maximumExposureNs, ceilingNs));
        double product = (double)iso * exposureNs;
        long shutter = Math.max(minimumExposureNs, Math.min(upper, (long)(product / minimumIso)));
        double sensitivity = product / shutter;
        int targetIso = (int)Math.max(minimumIso, Math.min(maximumIso, Math.round(sensitivity)));
        return new Exposure(targetIso, shutter);
    }

}
