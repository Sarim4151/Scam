#include <jni.h>
#include <cmath>
#include <algorithm>
#include <limits>
#include <vector>

namespace {

inline float huberWeight(float diff, float sigma) {
    float ad = std::fabs(diff);
    float thresh = 2.0f * std::max(sigma, 1e-4f);
    if (ad <= thresh) return 1.0f;
    return thresh / ad;
}

} // namespace

extern "C" JNIEXPORT jboolean JNICALL
Java_com_hinnka_mycamera_raw_NativeBurstSuperRes_alignAndMergeNative(
    JNIEnv* env,
    jclass /*clazz*/,
    jfloatArray refFrame,
    jobjectArray altFrames,
    jint width,
    jint height,
    jfloat noiseAlpha,
    jfloat noiseBeta,
    jfloatArray outMerged
) {
    if (!refFrame || !altFrames || !outMerged || width <= 0 || height <= 0) {
        return JNI_FALSE;
    }
    const int64_t pixelCount64 = static_cast<int64_t>(width) * static_cast<int64_t>(height);
    if (pixelCount64 <= 0 || pixelCount64 > std::numeric_limits<int>::max()) {
        return JNI_FALSE;
    }
    const int pixelCount = static_cast<int>(pixelCount64);
    if (env->GetArrayLength(refFrame) < pixelCount || env->GetArrayLength(outMerged) < pixelCount) {
        return JNI_FALSE;
    }
    jfloat* refPtr = env->GetFloatArrayElements(refFrame, nullptr);
    jfloat* outPtr = env->GetFloatArrayElements(outMerged, nullptr);
    if (!refPtr || !outPtr) {
        if (refPtr) env->ReleaseFloatArrayElements(refFrame, refPtr, JNI_ABORT);
        if (outPtr) env->ReleaseFloatArrayElements(outMerged, outPtr, JNI_ABORT);
        return JNI_FALSE;
    }

    std::vector<float> weightSum(pixelCount, 1.0f);
    for (int i = 0; i < pixelCount; ++i) {
        outPtr[i] = refPtr[i];
    }

    const jsize numAlts = env->GetArrayLength(altFrames);
    const int tile = 16;
    const int searchRad = 4;

    for (jsize f = 0; f < numAlts; ++f) {
        auto altArr = static_cast<jfloatArray>(env->GetObjectArrayElement(altFrames, f));
        if (!altArr) continue;
        if (env->GetArrayLength(altArr) < pixelCount) {
            env->DeleteLocalRef(altArr);
            continue;
        }
        jfloat* altPtr = env->GetFloatArrayElements(altArr, nullptr);
        if (!altPtr) {
            env->DeleteLocalRef(altArr);
            continue;
        }

        // Tile-based coarse-to-fine block alignment + robust Poisson-Gaussian merge
        #pragma omp parallel for schedule(dynamic, 2)
        for (int ty = 0; ty < height; ty += tile) {
            const int th = std::min(tile, height - ty);
            for (int tx = 0; tx < width; tx += tile) {
                const int tw = std::min(tile, width - tx);
                int bestDx = 0;
                int bestDy = 0;
                double bestSad = 1e30;

                for (int dy = -searchRad; dy <= searchRad; dy += 2) {
                    for (int dx = -searchRad; dx <= searchRad; dx += 2) {
                        double sad = 0.0;
                        int samples = 0;
                        for (int y = 0; y < th; y += 2) {
                            const int ry = ty + y;
                            const int ay = std::clamp(ry + dy, 0, height - 1);
                            const float* rRow = refPtr + ry * width;
                            const float* aRow = altPtr + ay * width;
                            for (int x = 0; x < tw; x += 2) {
                                const int rx = tx + x;
                                const int ax = std::clamp(rx + dx, 0, width - 1);
                                sad += std::fabs(rRow[rx] - aRow[ax]);
                                ++samples;
                            }
                        }
                        if (samples > 0 && sad < bestSad) {
                            bestSad = sad;
                            bestDx = dx;
                            bestDy = dy;
                        }
                    }
                }

                // Fine 1-pixel refinement around coarse minimum
                const int cDx = bestDx;
                const int cDy = bestDy;
                for (int dy = cDy - 1; dy <= cDy + 1; ++dy) {
                    for (int dx = cDx - 1; dx <= cDx + 1; ++dx) {
                        double sad = 0.0;
                        for (int y = 0; y < th; y += 2) {
                            const int ry = ty + y;
                            const int ay = std::clamp(ry + dy, 0, height - 1);
                            const float* rRow = refPtr + ry * width;
                            const float* aRow = altPtr + ay * width;
                            for (int x = 0; x < tw; x += 2) {
                                const int rx = tx + x;
                                const int ax = std::clamp(rx + dx, 0, width - 1);
                                sad += std::fabs(rRow[rx] - aRow[ax]);
                            }
                        }
                        if (sad < bestSad) {
                            bestSad = sad;
                            bestDx = dx;
                            bestDy = dy;
                        }
                    }
                }

                // Robust Wiener/Huber accumulation using SENSOR_NOISE_PROFILE (alpha, beta)
                for (int y = 0; y < th; ++y) {
                    const int ry = ty + y;
                    const int ay = std::clamp(ry + bestDy, 0, height - 1);
                    const int rOff = ry * width;
                    const int aOff = ay * width;
                    for (int x = 0; x < tw; ++x) {
                        const int rx = tx + x;
                        const int ax = std::clamp(rx + bestDx, 0, width - 1);
                        const float rv = refPtr[rOff + rx];
                        const float av = altPtr[aOff + ax];
                        if (!std::isfinite(rv) || !std::isfinite(av)) continue;
                        const float sigma = std::sqrt(std::max(noiseAlpha * std::max(rv, 0.0f) + noiseBeta, 1e-8f));
                        const float w = huberWeight(av - rv, sigma);
                        outPtr[rOff + rx] += av * w;
                        weightSum[rOff + rx] += w;
                    }
                }
            }
        }

        env->ReleaseFloatArrayElements(altArr, altPtr, JNI_ABORT);
        env->DeleteLocalRef(altArr);
    }

    #pragma omp parallel for
    for (int i = 0; i < pixelCount; ++i) {
        outPtr[i] /= std::max(weightSum[i], 1e-6f);
    }

    env->ReleaseFloatArrayElements(refFrame, refPtr, JNI_ABORT);
    env->ReleaseFloatArrayElements(outMerged, outPtr, 0);
    return JNI_TRUE;
}
