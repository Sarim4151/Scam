use jni::objects::{JClass, JFloatArray, JIntArray, JShortArray};
use jni::sys::{jfloat, jint, jlong, jstring};
use jni::JNIEnv;
use rayon::prelude::*;

#[inline]
fn argb_luma(c: i32) -> f32 {
    let r = ((c >> 16) & 0xFF) as f32;
    let g = ((c >> 8) & 0xFF) as f32;
    let b = (c & 0xFF) as f32;
    0.299 * r + 0.587 * g + 0.114 * b
}

/// ARM64 NEON SIMD 4-pixel-at-a-time BT.601 luminance extraction.
/// Falls back cleanly to parallel scalar math on non-aarch64 targets.
fn extract_luma_fast(px: &[i32]) -> Vec<f32> {
    #[cfg(target_arch = "aarch64")]
    {
        use std::arch::aarch64::*;
        let len = px.len();
        let mut out = vec![0.0f32; len];
        let chunks = len / 4;
        unsafe {
            let wr = vdupq_n_f32(0.299);
            let wg = vdupq_n_f32(0.587);
            let wb = vdupq_n_f32(0.114);
            let mask = vdupq_n_u32(0xFF);
            for i in 0..chunks {
                let base = i * 4;
                let p = vld1q_u32(px.as_ptr().add(base) as *const u32);
                let r = vcvtq_f32_u32(vandq_u32(vshrq_n_u32(p, 16), mask));
                let g = vcvtq_f32_u32(vandq_u32(vshrq_n_u32(p, 8), mask));
                let b = vcvtq_f32_u32(vandq_u32(p, mask));
                let l = vmlaq_f32(vmlaq_f32(vmulq_f32(r, wr), g, wg), b, wb);
                vst1q_f32(out.as_mut_ptr().add(base), l);
            }
        }
        for i in (chunks * 4)..len {
            out[i] = argb_luma(px[i]);
        }
        out
    }
    #[cfg(not(target_arch = "aarch64"))]
    {
        px.par_iter().map(|&c| argb_luma(c)).collect()
    }
}

/// Reports active Rust acceleration capabilities (architecture + SIMD + thread pool).
#[no_mangle]
pub extern "system" fn Java_com_hinnka_mycamera_nativebridge_RustImageEngine_nativeEngineInfo(
    env: JNIEnv,
    _class: JClass,
) -> jstring {
    #[cfg(target_arch = "aarch64")]
    let label = "scam_core_rs · ARM64 NEON · rayon";
    #[cfg(not(target_arch = "aarch64"))]
    let label = "scam_core_rs · scalar · rayon";
    env.new_string(label)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

/// Exact f64-precision Laplacian variance sharpness metric for lucky-imaging frame picking.
#[no_mangle]
pub extern "system" fn Java_com_hinnka_mycamera_nativebridge_RustImageEngine_nativeLaplacianSharpness(
    env: JNIEnv,
    _class: JClass,
    pixels: JIntArray,
    width: jint,
    height: jint,
) -> jfloat {
    if width < 3 || height < 3 {
        return 0.0;
    }
    let w = width as usize;
    let h = height as usize;
    let Some(len) = w.checked_mul(h) else {
        return 0.0;
    };
    let mut px = vec![0i32; len];
    if env.get_int_array_region(&pixels, 0, &mut px).is_err() {
        return 0.0;
    }

    let mut luma = Vec::with_capacity(len);
    for &p in &px {
        luma.push(argb_luma(p));
    }

    let mut sum: f64 = 0.0;
    let mut sum_sq: f64 = 0.0;
    let mut count: u64 = 0;

    for y in 1..(h - 1) {
        let row = y * w;
        for x in 1..(w - 1) {
            let i = row + x;
            let lap = (luma[i - w] + luma[i + w] + luma[i - 1] + luma[i + 1] - 4.0 * luma[i]) as f64;
            sum += lap;
            sum_sq += lap * lap;
            count += 1;
        }
    }

    if count == 0 {
        return 0.0;
    }
    let mean = sum / (count as f64);
    ((sum_sq / (count as f64)) - mean * mean).max(0.0) as jfloat
}

/// High-precision f32 dual-scale edge-gated text-contrast rescue:
/// boosts fine 1px & 2px letter strokes cleanly while suppressing halos and flat-area noise.
#[no_mangle]
pub extern "system" fn Java_com_hinnka_mycamera_nativebridge_RustImageEngine_nativeAdaptiveTextContrastRescue(
    env: JNIEnv,
    _class: JClass,
    pixels: JIntArray,
    width: jint,
    height: jint,
    strength: jfloat,
) -> jint {
    let w = width as usize;
    let h = height as usize;
    if width < 5 || height < 5 || !(strength > 0.01 && strength.is_finite()) {
        return 0;
    }
    let Some(len) = w.checked_mul(h) else {
        return 0;
    };
    if env.get_array_length(&pixels).unwrap_or(0) < len as jint {
        return 0;
    }
    let mut px = vec![0i32; len];
    if env.get_int_array_region(&pixels, 0, &mut px).is_err() {
        let _ = env.exception_clear();
        return 0;
    }

    let mut luma = Vec::with_capacity(len);
    for &p in &px {
        luma.push(argb_luma(p));
    }

    let gain = strength.clamp(0.0, 0.85);
    let mut out = px.clone();

    for y in 2..(h - 2) {
        let row = y * w;
        for x in 2..(w - 2) {
            let i = row + x;
            let cl = luma[i];

            // Fine 1px cross neighborhood + wider 2px ring for dual-scale stroke pop
            let avg1 = 0.25 * (luma[i - 1] + luma[i + 1] + luma[i - w] + luma[i + w]);
            let avg2 = 0.25 * (luma[i - 2] + luma[i + 2] + luma[i - 2 * w] + luma[i + 2 * w]);
            let detail1 = cl - avg1;
            let detail2 = cl - avg2;
            let detail = 0.72 * detail1 + 0.28 * detail2;

            let abs_d = detail.abs();
            if abs_d < 5.5 {
                continue;
            }
            // Smooth gate: ignores sensor noise (<5.5), gently boosts text edges, clamps overshoot halos
            let mask = ((abs_d - 5.5) / 14.0).clamp(0.0, 1.0);
            let delta = (detail * gain * mask).clamp(-18.0, 18.0);

            let c = px[i];
            let a = (c >> 24) & 0xFF;
            let r = (((c >> 16) & 0xFF) as f32 + delta).round().clamp(0.0, 255.0) as i32;
            let g = (((c >> 8) & 0xFF) as f32 + delta).round().clamp(0.0, 255.0) as i32;
            let b = ((c & 0xFF) as f32 + delta).round().clamp(0.0, 255.0) as i32;
            out[i] = (a << 24) | (r << 16) | (g << 8) | b;
        }
    }

    if env.set_int_array_region(&pixels, 0, &out).is_ok() {
        1
    } else {
        0
    }
}

/// Step 2: Multi-threaded (`rayon`) Focus Fusion accumulate pass across all CPU cores:
/// BT.709 luminance -> hybrid Laplacian+Sobel sharpness energy -> Gaussian 3x3 feather ->
/// aligned weighted RGB accumulation into `accR/accG/accB/accW`.
#[no_mangle]
pub extern "system" fn Java_com_hinnka_mycamera_nativebridge_RustImageEngine_nativeFocusFusionAccumulate(
    env: JNIEnv,
    _class: JClass,
    pixels: JIntArray,
    width: jint,
    height: jint,
    shift_x: jint,
    shift_y: jint,
    acc_r: JFloatArray,
    acc_g: JFloatArray,
    acc_b: JFloatArray,
    acc_w: JFloatArray,
) -> jint {
    if width < 3 || height < 3 {
        return 0;
    }
    let w = width as usize;
    let h = height as usize;
    let Some(len) = w.checked_mul(h) else {
        return 0;
    };
    let mut px = vec![0i32; len];
    let mut ar = vec![0f32; len];
    let mut ag = vec![0f32; len];
    let mut ab = vec![0f32; len];
    let mut aw = vec![0f32; len];
    if env.get_int_array_region(&pixels, 0, &mut px).is_err()
        || env.get_float_array_region(&acc_r, 0, &mut ar).is_err()
        || env.get_float_array_region(&acc_g, 0, &mut ag).is_err()
        || env.get_float_array_region(&acc_b, 0, &mut ab).is_err()
        || env.get_float_array_region(&acc_w, 0, &mut aw).is_err()
    {
        return 0;
    }

    // 1. Parallel BT.709 luminance
    let lum: Vec<f32> = px
        .par_iter()
        .map(|&c| {
            0.2126 * (((c >> 16) & 0xFF) as f32)
                + 0.7152 * (((c >> 8) & 0xFF) as f32)
                + 0.0722 * ((c & 0xFF) as f32)
        })
        .collect();

    // 2. Parallel hybrid Laplacian + Sobel focus energy
    let mut energy = vec![0.01f32; len];
    energy.par_chunks_mut(w).enumerate().for_each(|(y, row)| {
        if y == 0 || y >= h - 1 {
            return;
        }
        let yw = y * w;
        for x in 1..(w - 1) {
            let i = yw + x;
            let lap = (4.0 * lum[i] - lum[i - 1] - lum[i + 1] - lum[i - w] - lum[i + w]).abs();
            let gx = (lum[i + 1] - lum[i - 1]).abs();
            let gy = (lum[i + w] - lum[i - w]).abs();
            let e = lap * 0.72 + (gx + gy) * 0.28;
            row[x] = e * e * (1.0 + 0.015 * e) + 0.01;
        }
    });

    // 3. Parallel Gaussian 3x3 feather ([1,2,1; 2,4,2; 1,2,1] / 16) for halo-free transitions
    let mut smooth = vec![0.01f32; len];
    smooth.par_chunks_mut(w).enumerate().for_each(|(y, row)| {
        if y == 0 || y >= h - 1 {
            return;
        }
        let yw = y * w;
        for x in 1..(w - 1) {
            let i = yw + x;
            row[x] = (energy[i - w - 1]
                + 2.0 * energy[i - w]
                + energy[i - w + 1]
                + 2.0 * energy[i - 1]
                + 4.0 * energy[i]
                + 2.0 * energy[i + 1]
                + energy[i + w - 1]
                + 2.0 * energy[i + w]
                + energy[i + w + 1])
                * 0.0625;
        }
    });

    // 4. Parallel aligned RGB accumulation
    let sx_off = shift_x as isize;
    let sy_off = shift_y as isize;
    let max_x = (w - 1) as isize;
    let max_y = (h - 1) as isize;

    ar.par_chunks_mut(w)
        .zip(ag.par_chunks_mut(w))
        .zip(ab.par_chunks_mut(w))
        .zip(aw.par_chunks_mut(w))
        .enumerate()
        .for_each(|(y, (((r_row, g_row), b_row), w_row))| {
            let sy = (y as isize - sy_off).clamp(0, max_y) as usize;
            let src_row = sy * w;
            for x in 0..w {
                let sx = (x as isize - sx_off).clamp(0, max_x) as usize;
                let si = src_row + sx;
                let e = smooth[si].max(0.01);
                // Squared winner-take-all energy weighting suppresses blurry background halos on sharp edges
                let wt = (e * e).max(0.001);
                let c = px[si];
                r_row[x] += (((c >> 16) & 0xFF) as f32) * wt;
                g_row[x] += (((c >> 8) & 0xFF) as f32) * wt;
                b_row[x] += ((c & 0xFF) as f32) * wt;
                w_row[x] += wt;
            }
        });

    if env.set_float_array_region(&acc_r, 0, &ar).is_ok()
        && env.set_float_array_region(&acc_g, 0, &ag).is_ok()
        && env.set_float_array_region(&acc_b, 0, &ab).is_ok()
        && env.set_float_array_region(&acc_w, 0, &aw).is_ok()
    {
        1
    } else {
        0
    }
}

/// Step 3a: Parallel coarse-to-fine SAD translation aligner (`rayon`).
/// Returns `(shiftX as i32) << 32 | (shiftY as u32)` as `jlong`.
#[no_mangle]
pub extern "system" fn Java_com_hinnka_mycamera_nativebridge_RustImageEngine_nativeAlignTranslationSad(
    env: JNIEnv,
    _class: JClass,
    ref_pixels: JIntArray,
    cand_pixels: JIntArray,
    width: jint,
    height: jint,
    max_shift: jint,
) -> jlong {
    if width < 16 || height < 16 || max_shift <= 0 {
        return 0;
    }
    let w = width as usize;
    let h = height as usize;
    let Some(len) = w.checked_mul(h) else {
        return 0;
    };
    let mut rpx = vec![0i32; len];
    let mut cpx = vec![0i32; len];
    if env.get_int_array_region(&ref_pixels, 0, &mut rpx).is_err()
        || env.get_int_array_region(&cand_pixels, 0, &mut cpx).is_err()
    {
        return 0;
    }

    let rlum: Vec<f32> = extract_luma_fast(&rpx);
    let clum: Vec<f32> = extract_luma_fast(&cpx);

    let ms = max_shift.clamp(1, 96) as isize;
    let coarse_step = 4usize;

    // Coarse search (step 4)
    let mut coarse_candidates = Vec::new();
    let mut cy = -ms;
    while cy <= ms {
        let mut cx = -ms;
        while cx <= ms {
            coarse_candidates.push((cx, cy));
            cx += coarse_step as isize;
        }
        cy += coarse_step as isize;
    }

    let margin = ms as usize + 4;
    if w <= margin * 2 + 4 || h <= margin * 2 + 4 {
        return 0;
    }

    let (best_cx, best_cy) = coarse_candidates
        .par_iter()
        .map(|&(dx, dy)| {
            let mut sad = 0.0f64;
            let mut cnt = 0u64;
            let mut y = margin;
            while y < h - margin {
                let ry = y * w;
                let cy_i = (y as isize + dy) as usize * w;
                let mut x = margin;
                while x < w - margin {
                    let cx_i = (x as isize + dx) as usize;
                    sad += (rlum[ry + x] - clum[cy_i + cx_i]).abs() as f64;
                    cnt += 1;
                    x += coarse_step;
                }
                y += coarse_step;
            }
            let score = if cnt > 0 { sad / (cnt as f64) } else { f64::MAX };
            ((dx, dy), score)
        })
        .min_by(|a, b| a.1.partial_cmp(&b.1).unwrap_or(std::cmp::Ordering::Equal))
        .map(|v| v.0)
        .unwrap_or((0, 0));

    // Fine search (+/- 3px around coarse winner, step 2 for speed)
    let mut fine_candidates = Vec::new();
    for dy in (best_cy - 3)..=(best_cy + 3) {
        for dx in (best_cx - 3)..=(best_cx + 3) {
            if dx.abs() <= ms && dy.abs() <= ms {
                fine_candidates.push((dx, dy));
            }
        }
    }

    let (best_dx, best_dy) = fine_candidates
        .par_iter()
        .map(|&(dx, dy)| {
            let mut sad = 0.0f64;
            let mut cnt = 0u64;
            let mut y = margin;
            while y < h - margin {
                let ry = y * w;
                let cy_i = (y as isize + dy) as usize * w;
                let mut x = margin;
                while x < w - margin {
                    let cx_i = (x as isize + dx) as usize;
                    sad += (rlum[ry + x] - clum[cy_i + cx_i]).abs() as f64;
                    cnt += 1;
                    x += 2;
                }
                y += 2;
            }
            let score = if cnt > 0 { sad / (cnt as f64) } else { f64::MAX };
            ((dx, dy), score)
        })
        .min_by(|a, b| a.1.partial_cmp(&b.1).unwrap_or(std::cmp::Ordering::Equal))
        .map(|v| v.0)
        .unwrap_or((best_cx, best_cy));

    (((best_dx as i32) as i64) << 32) | (((best_dy as i32) as u32) as i64)
}

/// Step 3b: Parallel Huber / ghost-rejecting frame accumulator (`rayon`).
/// Averages static detail cleanly while suppressing moving objects and residual handshake ghosts.
#[no_mangle]
pub extern "system" fn Java_com_hinnka_mycamera_nativebridge_RustImageEngine_nativeRobustBurstMerge(
    env: JNIEnv,
    _class: JClass,
    ref_pixels: JIntArray,
    cand_pixels: JIntArray,
    width: jint,
    height: jint,
    shift_x: jint,
    shift_y: jint,
    huber_delta: jfloat,
    acc_r: JFloatArray,
    acc_g: JFloatArray,
    acc_b: JFloatArray,
    acc_w: JFloatArray,
) -> jint {
    if width < 2 || height < 2 {
        return 0;
    }
    let w = width as usize;
    let h = height as usize;
    let Some(len) = w.checked_mul(h) else {
        return 0;
    };
    let mut rpx = vec![0i32; len];
    let mut cpx = vec![0i32; len];
    let mut ar = vec![0f32; len];
    let mut ag = vec![0f32; len];
    let mut ab = vec![0f32; len];
    let mut aw = vec![0f32; len];
    if env.get_int_array_region(&ref_pixels, 0, &mut rpx).is_err()
        || env.get_int_array_region(&cand_pixels, 0, &mut cpx).is_err()
        || env.get_float_array_region(&acc_r, 0, &mut ar).is_err()
        || env.get_float_array_region(&acc_g, 0, &mut ag).is_err()
        || env.get_float_array_region(&acc_b, 0, &mut ab).is_err()
        || env.get_float_array_region(&acc_w, 0, &mut aw).is_err()
    {
        return 0;
    }

    let delta = huber_delta.max(4.0);
    let inv_delta = 1.0 / delta;
    let sx_off = shift_x as isize;
    let sy_off = shift_y as isize;
    let max_x = (w - 1) as isize;
    let max_y = (h - 1) as isize;

    ar.par_chunks_mut(w)
        .zip(ag.par_chunks_mut(w))
        .zip(ab.par_chunks_mut(w))
        .zip(aw.par_chunks_mut(w))
        .enumerate()
        .for_each(|(y, (((r_row, g_row), b_row), w_row))| {
            let dst_row = y * w;
            let sy = (y as isize + sy_off).clamp(0, max_y) as usize;
            let src_row = sy * w;
            for x in 0..w {
                let sx = (x as isize + sx_off).clamp(0, max_x) as usize;
                let rc = rpx[dst_row + x];
                let cc = cpx[src_row + sx];
                let dy_lum = (argb_luma(rc) - argb_luma(cc)).abs();
                let wt = if dy_lum <= delta {
                    1.0
                } else {
                    // Robust Huber-style decay rejects ghosting cleanly
                    let ratio = (dy_lum * inv_delta).min(6.0);
                    (1.0 / (ratio * ratio)).max(0.02)
                };
                r_row[x] += (((cc >> 16) & 0xFF) as f32) * wt;
                g_row[x] += (((cc >> 8) & 0xFF) as f32) * wt;
                b_row[x] += ((cc & 0xFF) as f32) * wt;
                w_row[x] += wt;
            }
        });

    if env.set_float_array_region(&acc_r, 0, &ar).is_ok()
        && env.set_float_array_region(&acc_g, 0, &ag).is_ok()
        && env.set_float_array_region(&acc_b, 0, &ab).is_ok()
        && env.set_float_array_region(&acc_w, 0, &aw).is_ok()
    {
        1
    } else {
        0
    }
}

/// Step 4: Tiled CLAHE (Contrast Limited Adaptive Histogram Equalization) on luminance
/// with bilinear CDF interpolation between tile centers (zero block seams, hue-preserving).
#[no_mangle]
pub extern "system" fn Java_com_hinnka_mycamera_nativebridge_RustImageEngine_nativeClaheLuminance(
    env: JNIEnv,
    _class: JClass,
    pixels: JIntArray,
    width: jint,
    height: jint,
    grid_size: jint,
    clip_limit: jfloat,
    blend_strength: jfloat,
) -> jint {
    let w = width as usize;
    let h = height as usize;
    if width < 16 || height < 16 || !(blend_strength > 0.01 && blend_strength.is_finite()) {
        return 0;
    }
    let Some(len) = w.checked_mul(h) else {
        return 0;
    };
    if env.get_array_length(&pixels).unwrap_or(0) < len as jint {
        return 0;
    }
    let mut px = vec![0i32; len];
    if env.get_int_array_region(&pixels, 0, &mut px).is_err() {
        let _ = env.exception_clear();
        return 0;
    }

    let gx = grid_size.clamp(2, 16) as usize;
    let gy = gx;
    let tile_w = (w as f32) / (gx as f32);
    let tile_h = (h as f32) / (gy as f32);

    // Parallel/NEON luminance extraction
    let lum: Vec<f32> = extract_luma_fast(&px);

    // Build clipped & redistributed CDF LUT per tile (256 bins)
    let mut cdfs = vec![0.0f32; gx * gy * 256];
    let clip_factor = if clip_limit.is_finite() { clip_limit.clamp(1.0, 6.0) } else { 2.0 };
    cdfs.par_chunks_mut(256).enumerate().for_each(|(tid, lut)| {
        let tx = tid % gx;
        let ty = tid / gx;
        let x0 = ((tx as f32) * tile_w).floor() as usize;
        let x1 = (((tx + 1) as f32) * tile_w).ceil().min(w as f32) as usize;
        let y0 = ((ty as f32) * tile_h).floor() as usize;
        let y1 = (((ty + 1) as f32) * tile_h).ceil().min(h as f32) as usize;

        let mut hist = [0u32; 256];
        let mut total = 0u32;
        for y in y0..y1 {
            let row = y * w;
            for x in x0..x1 {
                let b = lum[row + x].round().clamp(0.0, 255.0) as usize;
                hist[b] += 1;
                total += 1;
            }
        }
        if total == 0 {
            for i in 0..256 {
                lut[i] = i as f32;
            }
            return;
        }
        let max_bin = ((total as f32 / 256.0) * clip_factor).max(1.0) as u32;
        let mut excess = 0u32;
        for b in hist.iter_mut() {
            if *b > max_bin {
                excess += *b - max_bin;
                *b = max_bin;
            }
        }
        let inc = excess / 256;
        let rem = (excess % 256) as usize;
        for (i, b) in hist.iter_mut().enumerate() {
            *b += inc + if i < rem { 1 } else { 0 };
        }
        let inv_total = 255.0 / (total as f32);
        let mut cum = 0u32;
        for i in 0..256 {
            cum += hist[i];
            lut[i] = (cum as f32) * inv_total;
        }
    });

    // Parallel bilinear CDF mapping + hue-preserving RGB scaling
    let alpha = blend_strength.clamp(0.0, 1.0);
    let mut out = vec![0i32; len];
    out.par_chunks_mut(w).enumerate().for_each(|(y, row)| {
        let fy = ((y as f32) + 0.5) / tile_h - 0.5;
        let ty0 = fy.floor().clamp(0.0, (gy - 1) as f32) as usize;
        let ty1 = (ty0 + 1).min(gy - 1);
        let wy = (fy - (ty0 as f32)).clamp(0.0, 1.0);
        let wy0 = 1.0 - wy;
        let base = y * w;

        for x in 0..w {
            let fx = ((x as f32) + 0.5) / tile_w - 0.5;
            let tx0 = fx.floor().clamp(0.0, (gx - 1) as f32) as usize;
            let tx1 = (tx0 + 1).min(gx - 1);
            let wx = (fx - (tx0 as f32)).clamp(0.0, 1.0);
            let wx0 = 1.0 - wx;

            let i = base + x;
            let old_l = lum[i];
            let bin = old_l.round().clamp(0.0, 255.0) as usize;
            let c00 = cdfs[(ty0 * gx + tx0) * 256 + bin];
            let c10 = cdfs[(ty0 * gx + tx1) * 256 + bin];
            let c01 = cdfs[(ty1 * gx + tx0) * 256 + bin];
            let c11 = cdfs[(ty1 * gx + tx1) * 256 + bin];
            let eq_l = wy0 * (wx0 * c00 + wx * c10) + wy * (wx0 * c01 + wx * c11);
            let new_l = old_l + (eq_l - old_l) * alpha;
            let scale = if old_l > 1.0 {
                (new_l / old_l).clamp(0.4, 2.5)
            } else {
                1.0
            };
            let c = px[i];
            let a = (c >> 24) & 0xFF;
            let r = (((c >> 16) & 0xFF) as f32 * scale).round().clamp(0.0, 255.0) as i32;
            let g = (((c >> 8) & 0xFF) as f32 * scale).round().clamp(0.0, 255.0) as i32;
            let b = ((c & 0xFF) as f32 * scale).round().clamp(0.0, 255.0) as i32;
            row[x] = (a << 24) | (r << 16) | (g << 8) | b;
        }
    });

    if env.set_int_array_region(&pixels, 0, &out).is_ok() {
        1
    } else {
        0
    }
}

/// Step 5: Stateful 1st-order high-pass audio filter with soft limiter (`tanh`).
/// Returns packed `(prevX.to_bits() as u64) << 32 | (prevY.to_bits() as u64)` as `jlong`.
#[no_mangle]
pub extern "system" fn Java_com_hinnka_mycamera_nativebridge_RustImageEngine_nativeHighPassFilterI16(
    env: JNIEnv,
    _class: JClass,
    samples: JShortArray,
    sample_rate: jint,
    cutoff_hz: jfloat,
    prev_x_bits: jint,
    prev_y_bits: jint,
) -> jlong {
    let mut prev_x = {
        let v = f32::from_bits(prev_x_bits as u32);
        if v.is_finite() { v } else { 0.0 }
    };
    let mut prev_y = {
        let v = f32::from_bits(prev_y_bits as u32);
        if v.is_finite() { v } else { 0.0 }
    };
    let len = env.get_array_length(&samples).unwrap_or(0) as usize;
    if len == 0 || sample_rate <= 0 || !(cutoff_hz > 1.0 && cutoff_hz.is_finite()) {
        return ((prev_x.to_bits() as u64 as i64) << 32) | (prev_y.to_bits() as u64 as i64);
    }
    let mut buf = vec![0i16; len];
    if env.get_short_array_region(&samples, 0, &mut buf).is_err() {
        return ((prev_x.to_bits() as u64 as i64) << 32) | (prev_y.to_bits() as u64 as i64);
    }

    let rc = 1.0 / (2.0 * std::f64::consts::PI * (cutoff_hz as f64));
    let dt = 1.0 / (sample_rate as f64);
    let alpha = (rc / (rc + dt)) as f32;

    for s in buf.iter_mut() {
        let x = (*s as f32) / 32768.0;
        let y = alpha * (prev_y + x - prev_x);
        prev_x = x;
        prev_y = y;
        // Soft limiter prevents harsh digital clipping on wind gusts
        let limited = y.tanh();
        *s = (limited * 32767.0).round().clamp(-32768.0, 32767.0) as i16;
    }

    let _ = env.set_short_array_region(&samples, 0, &buf);
    ((prev_x.to_bits() as u64 as i64) << 32) | (prev_y.to_bits() as u64 as i64)
}

/// Step 6: Parallel isolated hot-pixel suppression + gentle chroma speckle cleanup (`rayon`).
/// Preserves true stars/edges while removing single-pixel high-ISO spikes and color blotches.
#[no_mangle]
pub extern "system" fn Java_com_hinnka_mycamera_nativebridge_RustImageEngine_nativeRemoveHotPixelsAndCleanChroma(
    env: JNIEnv,
    _class: JClass,
    pixels: JIntArray,
    width: jint,
    height: jint,
    hot_threshold: jfloat,
) -> jint {
    if width < 3 || height < 3 {
        return 0;
    }
    let w = width as usize;
    let h = height as usize;
    let Some(len) = w.checked_mul(h) else {
        return 0;
    };
    if env.get_array_length(&pixels).unwrap_or(0) < len as jint {
        return 0;
    }
    let mut px = vec![0i32; len];
    if env.get_int_array_region(&pixels, 0, &mut px).is_err() {
        let _ = env.exception_clear();
        return 0;
    }

    let thresh = if hot_threshold.is_finite() { hot_threshold.clamp(12.0, 120.0) } else { 42.0 };
    let mut out = px.clone();

    out.par_chunks_mut(w).enumerate().for_each(|(y, row)| {
        if y == 0 || y >= h - 1 {
            return;
        }
        let yw = y * w;
        for x in 1..(w - 1) {
            let i = yw + x;
            let c = px[i];
            let a = (c >> 24) & 0xFF;
            let r = ((c >> 16) & 0xFF) as f32;
            let g = ((c >> 8) & 0xFF) as f32;
            let b = (c & 0xFF) as f32;
            let l = 0.299 * r + 0.587 * g + 0.114 * b;

            let n0 = px[i - w];
            let n1 = px[i + w];
            let n2 = px[i - 1];
            let n3 = px[i + 1];

            let mut lums = [argb_luma(n0), argb_luma(n1), argb_luma(n2), argb_luma(n3)];
            lums.sort_by(|u, v| u.partial_cmp(v).unwrap_or(std::cmp::Ordering::Equal));
            let med_l = 0.5 * (lums[1] + lums[2]);

            if (l - med_l).abs() > thresh && (lums[3] - lums[0]) < thresh * 0.65 {
                // Isolated hot/dead pixel: replace cleanly with neighbor average
                let ar = (((n0 >> 16) & 0xFF) + ((n1 >> 16) & 0xFF) + ((n2 >> 16) & 0xFF) + ((n3 >> 16) & 0xFF)) / 4;
                let ag = (((n0 >> 8) & 0xFF) + ((n1 >> 8) & 0xFF) + ((n2 >> 8) & 0xFF) + ((n3 >> 8) & 0xFF)) / 4;
                let ab = ((n0 & 0xFF) + (n1 & 0xFF) + (n2 & 0xFF) + (n3 & 0xFF)) / 4;
                row[x] = (a << 24) | (ar << 16) | (ag << 8) | ab;
            } else {
                // Gentle chroma-only speckle smoothing preserving luma sharpness
                let avg_r = (((n0 >> 16) & 0xFF) + ((n1 >> 16) & 0xFF) + ((n2 >> 16) & 0xFF) + ((n3 >> 16) & 0xFF)) as f32 * 0.25;
                let avg_g = (((n0 >> 8) & 0xFF) + ((n1 >> 8) & 0xFF) + ((n2 >> 8) & 0xFF) + ((n3 >> 8) & 0xFF)) as f32 * 0.25;
                let avg_b = ((n0 & 0xFF) + (n1 & 0xFF) + (n2 & 0xFF) + (n3 & 0xFF)) as f32 * 0.25;
                let avg_l = 0.299 * avg_r + 0.587 * avg_g + 0.114 * avg_b;
                let nr = (l + (avg_r - avg_l) * 0.35 + (r - l) * 0.65).round().clamp(0.0, 255.0) as i32;
                let ng = (l + (avg_g - avg_l) * 0.35 + (g - l) * 0.65).round().clamp(0.0, 255.0) as i32;
                let nb = (l + (avg_b - avg_l) * 0.35 + (b - l) * 0.65).round().clamp(0.0, 255.0) as i32;
                row[x] = (a << 24) | (nr << 16) | (ng << 8) | nb;
            }
        }
    });

    if env.set_int_array_region(&pixels, 0, &out).is_ok() {
        1
    } else {
        0
    }
}

/// HDR+ / Sabre-inspired overlapping-tile L1 alignment & confidence temporal merge (`rayon` + NEON).
/// Handles local motion (leaves, people, camera roll) per tile with zero ghosting and clean SNR lift.
#[no_mangle]
pub extern "system" fn Java_com_hinnka_mycamera_nativebridge_RustImageEngine_nativeTiledL1AlignMerge(
    env: JNIEnv,
    _class: JClass,
    ref_pixels: JIntArray,
    cand_pixels: JIntArray,
    width: jint,
    height: jint,
    tile_size: jint,
    search_radius: jint,
    noise_sigma: jfloat,
    acc_r: JFloatArray,
    acc_g: JFloatArray,
    acc_b: JFloatArray,
    acc_w: JFloatArray,
) -> jint {
    if width < 16 || height < 16 {
        return 0;
    }
    let w = width as usize;
    let h = height as usize;
    let ts = tile_size.clamp(16, 64) as usize;
    if w < ts || h < ts {
        return 0;
    }
    let Some(len) = w.checked_mul(h) else {
        return 0;
    };
    let mut rpx = vec![0i32; len];
    let mut cpx = vec![0i32; len];
    let mut ar = vec![0f32; len];
    let mut ag = vec![0f32; len];
    let mut ab = vec![0f32; len];
    let mut aw = vec![0f32; len];
    if env.get_int_array_region(&ref_pixels, 0, &mut rpx).is_err()
        || env.get_int_array_region(&cand_pixels, 0, &mut cpx).is_err()
        || env.get_float_array_region(&acc_r, 0, &mut ar).is_err()
        || env.get_float_array_region(&acc_g, 0, &mut ag).is_err()
        || env.get_float_array_region(&acc_b, 0, &mut ab).is_err()
        || env.get_float_array_region(&acc_w, 0, &mut aw).is_err()
    {
        return 0;
    }

    let rlum = extract_luma_fast(&rpx);
    let clum = extract_luma_fast(&cpx);

    let stride = (ts / 2).max(8);
    let sr = search_radius.clamp(2, 16) as isize;
    let sigma = noise_sigma.max(4.0);
    let inv_sigma2 = 1.0 / (sigma * sigma);

    let cols = ((w.saturating_sub(ts) + stride - 1) / stride) + 1;
    let rows = ((h.saturating_sub(ts) + stride - 1) / stride) + 1;

    // Parallel per-tile L1 motion vector search (step-2 inside tile for blazing speed)
    let tile_shifts: Vec<(isize, isize)> = (0..(rows * cols))
        .into_par_iter()
        .map(|tid| {
            let tx = tid % cols;
            let ty = tid / cols;
            let x0 = (tx * stride).min(w - ts);
            let y0 = (ty * stride).min(h - ts);

            let mut best_dx = 0isize;
            let mut best_dy = 0isize;
            let mut best_l1 = f32::MAX;

            for dy in -sr..=sr {
                for dx in -sr..=sr {
                    let mut sum = 0.0f32;
                    let mut y = 0usize;
                    while y < ts {
                        let ry = y0 + y;
                        let cy = (ry as isize + dy).clamp(0, (h - 1) as isize) as usize;
                        let r_row = ry * w;
                        let c_row = cy * w;
                        let mut x = 0usize;
                        while x < ts {
                            let rx = x0 + x;
                            let cx = (rx as isize + dx).clamp(0, (w - 1) as isize) as usize;
                            sum += (rlum[r_row + rx] - clum[c_row + cx]).abs();
                            x += 2;
                        }
                        y += 2;
                    }
                    if sum < best_l1 {
                        best_l1 = sum;
                        best_dx = dx;
                        best_dy = dy;
                    }
                }
            }
            (best_dx, best_dy)
        })
        .collect();

    // Parallel row-wise pairwise Wiener / confidence merge using nearest tile shift
    let max_x = (w - 1) as isize;
    let max_y = (h - 1) as isize;
    ar.par_chunks_mut(w)
        .zip(ag.par_chunks_mut(w))
        .zip(ab.par_chunks_mut(w))
        .zip(aw.par_chunks_mut(w))
        .enumerate()
        .for_each(|(y, (((r_row, g_row), b_row), w_row))| {
            let ty = (y / stride).min(rows - 1);
            let dst_row = y * w;
            for x in 0..w {
                let tx = (x / stride).min(cols - 1);
                let (dx, dy) = tile_shifts[ty * cols + tx];
                let sx = (x as isize + dx).clamp(0, max_x) as usize;
                let sy = (y as isize + dy).clamp(0, max_y) as usize;
                let cc = cpx[sy * w + sx];
                let diff = rlum[dst_row + x] - clum[sy * w + sx];
                // Wiener-style confidence: static noise merges at ~1.0, moving ghost drops to ~0
                let d2 = diff * diff;
                let wt = (1.0 / (1.0 + d2 * inv_sigma2)).clamp(0.01, 1.0);
                r_row[x] += (((cc >> 16) & 0xFF) as f32) * wt;
                g_row[x] += (((cc >> 8) & 0xFF) as f32) * wt;
                b_row[x] += ((cc & 0xFF) as f32) * wt;
                w_row[x] += wt;
            }
        });

    if env.set_float_array_region(&acc_r, 0, &ar).is_ok()
        && env.set_float_array_region(&acc_g, 0, &ag).is_ok()
        && env.set_float_array_region(&acc_b, 0, &ab).is_ok()
        && env.set_float_array_region(&acc_w, 0, &aw).is_ok()
    {
        1
    } else {
        0
    }
}


/// Snap Camera HDR `nativeProcessLowlightmedian`-inspired parallel temporal median merge (`rayon`).
/// Accepts a flat packed buffer of `frame_count` ARGB frames (`frame_count * w * h` ints),
/// rejects ghost outliers beyond `ghost_threshold` from frame 0, and writes the clean merged
/// pixels back into `out_pixels` (`w * h` ints).
#[no_mangle]
pub extern "system" fn Java_com_hinnka_mycamera_nativebridge_RustImageEngine_nativeTemporalMedianMerge(
    env: JNIEnv,
    _class: JClass,
    frames_flat: JIntArray,
    frame_count: jint,
    width: jint,
    height: jint,
    ghost_threshold: jfloat,
    out_pixels: JIntArray,
) -> jint {
    if width < 2 || height < 2 || frame_count < 2 {
        return 0;
    }
    let w = width as usize;
    let h = height as usize;
    let fc = frame_count.clamp(2, 16) as usize;
    let Some(frame_len) = w.checked_mul(h) else {
        return 0;
    };
    let Some(total_len) = frame_len.checked_mul(fc) else {
        return 0;
    };
    let flat_len = env.get_array_length(&frames_flat).unwrap_or(0) as usize;
    let out_len = env.get_array_length(&out_pixels).unwrap_or(0) as usize;
    if flat_len < total_len || out_len < frame_len {
        return 0;
    }
    let mut flat = vec![0i32; total_len];
    if env.get_int_array_region(&frames_flat, 0, &mut flat).is_err() {
        return 0;
    }
    let g_thresh = if ghost_threshold.is_finite() {
        ghost_threshold.clamp(8.0, 200.0)
    } else {
        36.0
    };
    let mut out = vec![0i32; frame_len];

    out.par_chunks_mut(w).enumerate().for_each(|(y, row)| {
        let base = y * w;
        let mut rs = [0u8; 16];
        let mut gs = [0u8; 16];
        let mut bs = [0u8; 16];
        for x in 0..w {
            let idx = base + x;
            let ref_c = flat[idx];
            let ref_l = argb_luma(ref_c);
            let mut k = 0usize;
            rs[k] = ((ref_c >> 16) & 0xFF) as u8;
            gs[k] = ((ref_c >> 8) & 0xFF) as u8;
            bs[k] = (ref_c & 0xFF) as u8;
            k += 1;
            for f in 1..fc {
                let c = flat[f * frame_len + idx];
                if (argb_luma(c) - ref_l).abs() <= g_thresh {
                    rs[k] = ((c >> 16) & 0xFF) as u8;
                    gs[k] = ((c >> 8) & 0xFF) as u8;
                    bs[k] = (c & 0xFF) as u8;
                    k += 1;
                }
            }
            rs[..k].sort_unstable();
            gs[..k].sort_unstable();
            bs[..k].sort_unstable();
            let mid = k / 2;
            let r = if k % 2 == 0 {
                (rs[mid - 1] as i32 + rs[mid] as i32) / 2
            } else {
                rs[mid] as i32
            };
            let g = if k % 2 == 0 {
                (gs[mid - 1] as i32 + gs[mid] as i32) / 2
            } else {
                gs[mid] as i32
            };
            let b = if k % 2 == 0 {
                (bs[mid - 1] as i32 + bs[mid] as i32) / 2
            } else {
                bs[mid] as i32
            };
            let a = (ref_c >> 24) & 0xFF;
            row[x] = (a << 24) | (r << 16) | (g << 8) | b;
        }
    });

    if env.set_int_array_region(&out_pixels, 0, &out).is_ok() {
        1
    } else {
        0
    }
}

/// GCam `deblur`-inspired lightweight edge-gated, halo-clamped luminance deconvolution (`rayon`).
/// Tightens mild handheld micro-shake in Night shots without inflating shadow noise or ringing lamps.
#[no_mangle]
pub extern "system" fn Java_com_hinnka_mycamera_nativebridge_RustImageEngine_nativeMotionDeblur(
    env: JNIEnv,
    _class: JClass,
    pixels: JIntArray,
    width: jint,
    height: jint,
    strength: jfloat,
) -> jint {
    if width < 3 || height < 3 || !strength.is_finite() || strength <= 0.01 {
        return 0;
    }
    let w = width as usize;
    let h = height as usize;
    let Some(len) = w.checked_mul(h) else {
        return 0;
    };
    if env.get_array_length(&pixels).unwrap_or(0) < len as jint {
        return 0;
    }
    let mut px = vec![0i32; len];
    if env.get_int_array_region(&pixels, 0, &mut px).is_err() {
        let _ = env.exception_clear();
        return 0;
    }
    let lum = extract_luma_fast(&px);
    let amt = strength.clamp(0.0, 1.0) * 0.85;
    let mut out = px.clone();

    out.par_chunks_mut(w).enumerate().for_each(|(y, row)| {
        if y == 0 || y >= h - 1 {
            return;
        }
        let yw = y * w;
        for x in 1..(w - 1) {
            let i = yw + x;
            let c_l = lum[i];
            // Suppress amplification inside ultra-dark noisy flat regions
            if c_l < 14.0 {
                continue;
            }
            let avg_n = 0.25 * (lum[i - w] + lum[i + w] + lum[i - 1] + lum[i + 1]);
            let hp = c_l - avg_n;
            // Noise gate + soft halo clamp
            if hp.abs() < 3.0 {
                continue;
            }
            let boost = (hp * amt).clamp(-18.0, 18.0);
            let new_l = (c_l + boost).clamp(0.0, 255.0);
            let scale = if c_l > 1.0 { (new_l / c_l).clamp(0.65, 1.5) } else { 1.0 };
            let c = px[i];
            let a = (c >> 24) & 0xFF;
            let r = (((c >> 16) & 0xFF) as f32 * scale).round().clamp(0.0, 255.0) as i32;
            let g = (((c >> 8) & 0xFF) as f32 * scale).round().clamp(0.0, 255.0) as i32;
            let b = ((c & 0xFF) as f32 * scale).round().clamp(0.0, 255.0) as i32;
            row[x] = (a << 24) | (r << 16) | (g << 8) | b;
        }
    });

    if env.set_int_array_region(&pixels, 0, &out).is_ok() {
        1
    } else {
        0
    }
}


/// Snap Camera HDR `nativeProcessHdr`-inspired Mertens exposure fusion (`rayon`).
/// Fuses `frame_count` (2..5) bracketed ARGB frames using per-pixel well-exposedness,
/// local contrast, and saturation weights — zero RAW required.
#[no_mangle]
pub extern "system" fn Java_com_hinnka_mycamera_nativebridge_RustImageEngine_nativeExposureFusionHdr(
    env: JNIEnv,
    _class: JClass,
    frames_flat: JIntArray,
    frame_count: jint,
    width: jint,
    height: jint,
    out_pixels: JIntArray,
) -> jint {
    if width < 3 || height < 3 || frame_count < 2 {
        return 0;
    }
    let w = width as usize;
    let h = height as usize;
    let fc = frame_count.clamp(2, 5) as usize;
    let Some(frame_len) = w.checked_mul(h) else {
        return 0;
    };
    let Some(total_len) = frame_len.checked_mul(fc) else {
        return 0;
    };
    let flat_len = env.get_array_length(&frames_flat).unwrap_or(0) as usize;
    let out_len = env.get_array_length(&out_pixels).unwrap_or(0) as usize;
    if flat_len < total_len || out_len < frame_len {
        return 0;
    }
    let mut flat = vec![0i32; total_len];
    if env.get_int_array_region(&frames_flat, 0, &mut flat).is_err() {
        return 0;
    }
    let mut out = vec![0i32; frame_len];
    const INV_2_SIGMA2: f32 = 1.0 / (2.0 * 0.2 * 0.2);

    out.par_chunks_mut(w).enumerate().for_each(|(y, row)| {
        let base = y * w;
        for x in 0..w {
            let idx = base + x;
            let mut sum_r = 0.0f32;
            let mut sum_g = 0.0f32;
            let mut sum_b = 0.0f32;
            let mut sum_w = 0.0f32;
            for f in 0..fc {
                let off = f * frame_len + idx;
                let c = flat[off];
                let r = ((c >> 16) & 0xFF) as f32 / 255.0;
                let g = ((c >> 8) & 0xFF) as f32 / 255.0;
                let b = (c & 0xFF) as f32 / 255.0;
                let er = (-(r - 0.5) * (r - 0.5) * INV_2_SIGMA2).exp();
                let eg = (-(g - 0.5) * (g - 0.5) * INV_2_SIGMA2).exp();
                let eb = (-(b - 0.5) * (b - 0.5) * INV_2_SIGMA2).exp();
                let exposed = er * eg * eb;
                let mu = (r + g + b) / 3.0;
                let sat = (((r - mu) * (r - mu) + (g - mu) * (g - mu) + (b - mu) * (b - mu)) / 3.0).sqrt();
                let contrast = if y > 0 && y + 1 < h && x > 0 && x + 1 < w {
                    let fbase = f * frame_len;
                    let c_l = argb_luma(c) / 255.0;
                    let avg = 0.25 * (
                        argb_luma(flat[fbase + idx - w]) +
                        argb_luma(flat[fbase + idx + w]) +
                        argb_luma(flat[fbase + idx - 1]) +
                        argb_luma(flat[fbase + idx + 1])
                    ) / 255.0;
                    (c_l - avg).abs()
                } else {
                    0.05
                };
                let wt = (exposed * (0.2 + sat) * (0.1 + contrast)).max(1e-4);
                sum_r += r * wt;
                sum_g += g * wt;
                sum_b += b * wt;
                sum_w += wt;
            }
            let inv = 1.0 / sum_w.max(1e-5);
            let rr = (sum_r * inv * 255.0).round().clamp(0.0, 255.0) as i32;
            let gg = (sum_g * inv * 255.0).round().clamp(0.0, 255.0) as i32;
            let bb = (sum_b * inv * 255.0).round().clamp(0.0, 255.0) as i32;
            let a = (flat[idx] >> 24) & 0xFF;
            row[x] = (a << 24) | (rr << 16) | (gg << 8) | bb;
        }
    });

    if env.set_int_array_region(&out_pixels, 0, &out).is_ok() {
        1
    } else {
        0
    }
}


/// Parallel Rust (`rayon`) Night Sight LUT tone-lift + dark reddish-brown noise-floor neutralization.
/// Eliminates Kotlin GC churn on 12 MP dark frames by running the 256-entry LUT across all CPU cores.
#[no_mangle]
pub extern "system" fn Java_com_hinnka_mycamera_nativebridge_RustImageEngine_nativeNightToneLift(
    env: JNIEnv,
    _class: JClass,
    pixels: JIntArray,
    width: jint,
    height: jint,
    lut_arr: JIntArray,
) -> jint {
    if width < 2 || height < 2 {
        return 0;
    }
    let w = width as usize;
    let h = height as usize;
    let Some(len) = w.checked_mul(h) else {
        return 0;
    };
    let lut_len = env.get_array_length(&lut_arr).unwrap_or(0) as usize;
    if lut_len < 256 || env.get_array_length(&pixels).unwrap_or(0) < len as jint {
        return 0;
    }
    let mut lut = [0i32; 256];
    if env.get_int_array_region(&lut_arr, 0, &mut lut).is_err() {
        return 0;
    }
    let mut px = vec![0i32; len];
    if env.get_int_array_region(&pixels, 0, &mut px).is_err() {
        return 0;
    }

    px.par_chunks_mut(w).for_each(|row| {
        for p in row.iter_mut() {
            let c = *p;
            let orig_r = (c >> 16) & 0xFF;
            let orig_g = (c >> 8) & 0xFF;
            let orig_b = c & 0xFF;
            let mut r = lut[orig_r as usize].clamp(0, 255);
            let mut g = lut[orig_g as usize].clamp(0, 255);
            let mut b = lut[orig_b as usize].clamp(0, 255);
            let orig_max = orig_r.max(orig_g).max(orig_b);
            if orig_max < 28 {
                let y = (0.299 * r as f32 + 0.587 * g as f32 + 0.114 * b as f32).round() as i32;
                r = (r * 25 + y * 75) / 100;
                g = (g * 25 + y * 75) / 100;
                b = (b * 25 + y * 75) / 100;
            }
            let a = (c >> 24) & 0xFF;
            *p = (a << 24) | (r << 16) | (g << 8) | b;
        }
    });

    if env.set_int_array_region(&pixels, 0, &px).is_ok() {
        1
    } else {
        0
    }
}


/// Parallel Rust (`rayon`) fused Night Sight LUT tone-lift + shadow tint cleanup + optional YCbCr skin-safe balance.
#[no_mangle]
pub extern "system" fn Java_com_hinnka_mycamera_nativebridge_RustImageEngine_nativeNightToneLiftAndSkin(
    env: JNIEnv,
    _class: JClass,
    pixels: JIntArray,
    width: jint,
    height: jint,
    lut_arr: JIntArray,
    skin_restore: jint,
) -> jint {
    if width < 2 || height < 2 {
        return 0;
    }
    let w = width as usize;
    let h = height as usize;
    let Some(len) = w.checked_mul(h) else {
        return 0;
    };
    let lut_len = env.get_array_length(&lut_arr).unwrap_or(0) as usize;
    if lut_len < 256 || env.get_array_length(&pixels).unwrap_or(0) < len as jint {
        return 0;
    }
    let mut lut = [0i32; 256];
    if env.get_int_array_region(&lut_arr, 0, &mut lut).is_err() {
        return 0;
    }
    let mut px = vec![0i32; len];
    if env.get_int_array_region(&pixels, 0, &mut px).is_err() {
        return 0;
    }
    let do_skin = skin_restore != 0;

    px.par_chunks_mut(w).for_each(|row| {
        for p in row.iter_mut() {
            let c = *p;
            let orig_r = (c >> 16) & 0xFF;
            let orig_g = (c >> 8) & 0xFF;
            let orig_b = c & 0xFF;
            let mut r = lut[orig_r as usize].clamp(0, 255);
            let mut g = lut[orig_g as usize].clamp(0, 255);
            let mut b = lut[orig_b as usize].clamp(0, 255);
            let orig_max = orig_r.max(orig_g).max(orig_b);
            if orig_max < 28 {
                let y = (0.299 * r as f32 + 0.587 * g as f32 + 0.114 * b as f32).round() as i32;
                r = (r * 25 + y * 75) / 100;
                g = (g * 25 + y * 75) / 100;
                b = (b * 25 + y * 75) / 100;
            } else if do_skin {
                let rf = r as f32;
                let gf = g as f32;
                let bf = b as f32;
                let y = 0.299 * rf + 0.587 * gf + 0.114 * bf;
                if y >= 28.0 && y <= 235.0 {
                    let cb = 128.0 - 0.168736 * rf - 0.331264 * gf + 0.5 * bf;
                    let cr = 128.0 + 0.5 * rf - 0.418688 * gf - 0.081312 * bf;
                    if (77.0..=127.0).contains(&cb) && (133.0..=173.0).contains(&cr) {
                        r = (rf * 0.94 + y * 0.06).round().clamp(0.0, 255.0) as i32;
                        g = (gf * 0.96 + y * 0.04).round().clamp(0.0, 255.0) as i32;
                        b = (bf * 0.94 + y * 0.06).round().clamp(0.0, 255.0) as i32;
                    }
                }
            }
            let a = (c >> 24) & 0xFF;
            *p = (a << 24) | (r << 16) | (g << 8) | b;
        }
    });

    if env.set_int_array_region(&pixels, 0, &px).is_ok() {
        1
    } else {
        0
    }
}

/// Parallel Rust (`rayon`) full-resolution AI delta transfer: applies (enhanced - original_small)
/// onto full-res ARGB pixels without downsampling native 12-50 MP sharpness.
#[no_mangle]
pub extern "system" fn Java_com_hinnka_mycamera_nativebridge_RustImageEngine_nativeApplyAiDeltaTransfer(
    env: JNIEnv,
    _class: JClass,
    full_pixels: JIntArray,
    full_w: jint,
    full_h: jint,
    orig_small: JIntArray,
    enh_small: JIntArray,
    small_w: jint,
    small_h: jint,
) -> jint {
    if full_w < 1 || full_h < 1 || small_w < 1 || small_h < 1 {
        return 0;
    }
    let wf = full_w as usize;
    let hf = full_h as usize;
    let ws = small_w as usize;
    let hs = small_h as usize;
    let (Some(len_f), Some(len_s)) = (wf.checked_mul(hf), ws.checked_mul(hs)) else {
        return 0;
    };
    if env.get_array_length(&full_pixels).unwrap_or(0) < len_f as jint
        || env.get_array_length(&orig_small).unwrap_or(0) < len_s as jint
        || env.get_array_length(&enh_small).unwrap_or(0) < len_s as jint
    {
        return 0;
    }
    let mut fp = vec![0i32; len_f];
    let mut op = vec![0i32; len_s];
    let mut ep = vec![0i32; len_s];
    if env.get_int_array_region(&full_pixels, 0, &mut fp).is_err()
        || env.get_int_array_region(&orig_small, 0, &mut op).is_err()
        || env.get_int_array_region(&enh_small, 0, &mut ep).is_err()
    {
        return 0;
    }

    fp.par_chunks_mut(wf).enumerate().for_each(|(y, row)| {
        let sy = (y * hs / hf).min(hs - 1);
        let s_row = sy * ws;
        for (x, p) in row.iter_mut().enumerate() {
            let sx = (x * ws / wf).min(ws - 1);
            let si = s_row + sx;
            let oc = op[si];
            let ec = ep[si];
            let dr = ((ec >> 16) & 0xFF) - ((oc >> 16) & 0xFF);
            let dg = ((ec >> 8) & 0xFF) - ((oc >> 8) & 0xFF);
            let db = (ec & 0xFF) - (oc & 0xFF);
            let fc = *p;
            let rr = (((fc >> 16) & 0xFF) + dr).clamp(0, 255);
            let gg = (((fc >> 8) & 0xFF) + dg).clamp(0, 255);
            let bb = ((fc & 0xFF) + db).clamp(0, 255);
            *p = (0xFF << 24) | (rr << 16) | (gg << 8) | bb;
        }
    });

    if env.set_int_array_region(&full_pixels, 0, &fp).is_ok() {
        1
    } else {
        0
    }
}

/// Single-copy fused Night Sight Rust (`rayon`) pipeline:
/// 1) Adaptive LUT tone lift + near-black tint cleanup + optional YCbCr skin-safe balance
/// 2) Isolated hot-pixel removal + chroma speckle smoothing
/// 3) Optional 8x8 tiled CLAHE luminance boost
/// Eliminates redundant JNI array copies across all three stages.
#[no_mangle]
pub extern "system" fn Java_com_hinnka_mycamera_nativebridge_RustImageEngine_nativeNightSightFused(
    env: JNIEnv,
    _class: JClass,
    pixels: JIntArray,
    width: jint,
    height: jint,
    lut_arr: JIntArray,
    skin_restore: jint,
    hot_threshold: jfloat,
    clahe_blend: jfloat,
    clahe_clip: jfloat,
) -> jint {
    if width < 16 || height < 16 {
        return 0;
    }
    let w = width as usize;
    let h = height as usize;
    let Some(len) = w.checked_mul(h) else {
        return 0;
    };
    let lut_len = env.get_array_length(&lut_arr).unwrap_or(0) as usize;
    if lut_len < 256 || env.get_array_length(&pixels).unwrap_or(0) < len as jint {
        return 0;
    }
    let mut lut = [0i32; 256];
    if env.get_int_array_region(&lut_arr, 0, &mut lut).is_err() {
        return 0;
    }
    let mut px = vec![0i32; len];
    if env.get_int_array_region(&pixels, 0, &mut px).is_err() {
        return 0;
    }
    let do_skin = skin_restore != 0;

    // Stage 1: Tone lift + shadow tint cleanup + optional skin-safe balance (in-place)
    px.par_chunks_mut(w).for_each(|row| {
        for p in row.iter_mut() {
            let c = *p;
            let orig_r = (c >> 16) & 0xFF;
            let orig_g = (c >> 8) & 0xFF;
            let orig_b = c & 0xFF;
            let mut r = lut[orig_r as usize].clamp(0, 255);
            let mut g = lut[orig_g as usize].clamp(0, 255);
            let mut b = lut[orig_b as usize].clamp(0, 255);
            let orig_max = orig_r.max(orig_g).max(orig_b);
            if orig_max < 28 {
                let y = (0.299 * r as f32 + 0.587 * g as f32 + 0.114 * b as f32).round() as i32;
                r = (r * 25 + y * 75) / 100;
                g = (g * 25 + y * 75) / 100;
                b = (b * 25 + y * 75) / 100;
            } else if do_skin {
                let rf = r as f32;
                let gf = g as f32;
                let bf = b as f32;
                let y = 0.299 * rf + 0.587 * gf + 0.114 * bf;
                if y >= 28.0 && y <= 235.0 {
                    let cb = 128.0 - 0.168736 * rf - 0.331264 * gf + 0.5 * bf;
                    let cr = 128.0 + 0.5 * rf - 0.418688 * gf - 0.081312 * bf;
                    if (77.0..=127.0).contains(&cb) && (133.0..=173.0).contains(&cr) {
                        r = (rf * 0.94 + y * 0.06).round().clamp(0.0, 255.0) as i32;
                        g = (gf * 0.96 + y * 0.04).round().clamp(0.0, 255.0) as i32;
                        b = (bf * 0.94 + y * 0.06).round().clamp(0.0, 255.0) as i32;
                    }
                }
            }
            let a = (c >> 24) & 0xFF;
            *p = (a << 24) | (r << 16) | (g << 8) | b;
        }
    });

    // Stage 2: Hot-pixel removal + chroma speckle cleanup
    let thresh = if hot_threshold.is_finite() { hot_threshold.clamp(12.0, 120.0) } else { 42.0 };
    let mut cleaned = px.clone();
    cleaned.par_chunks_mut(w).enumerate().for_each(|(y, row)| {
        if y == 0 || y >= h - 1 {
            return;
        }
        let yw = y * w;
        for x in 1..(w - 1) {
            let i = yw + x;
            let c = px[i];
            let a = (c >> 24) & 0xFF;
            let r = ((c >> 16) & 0xFF) as f32;
            let g = ((c >> 8) & 0xFF) as f32;
            let b = (c & 0xFF) as f32;
            let l = 0.299 * r + 0.587 * g + 0.114 * b;
            let n0 = px[i - w];
            let n1 = px[i + w];
            let n2 = px[i - 1];
            let n3 = px[i + 1];
            let mut lums = [argb_luma(n0), argb_luma(n1), argb_luma(n2), argb_luma(n3)];
            lums.sort_by(|u, v| u.partial_cmp(v).unwrap_or(std::cmp::Ordering::Equal));
            let med_l = 0.5 * (lums[1] + lums[2]);
            if (l - med_l).abs() > thresh && (lums[3] - lums[0]) < thresh * 0.65 {
                let ar = (((n0 >> 16) & 0xFF) + ((n1 >> 16) & 0xFF) + ((n2 >> 16) & 0xFF) + ((n3 >> 16) & 0xFF)) / 4;
                let ag = (((n0 >> 8) & 0xFF) + ((n1 >> 8) & 0xFF) + ((n2 >> 8) & 0xFF) + ((n3 >> 8) & 0xFF)) / 4;
                let ab = ((n0 & 0xFF) + (n1 & 0xFF) + (n2 & 0xFF) + (n3 & 0xFF)) / 4;
                row[x] = (a << 24) | (ar << 16) | (ag << 8) | ab;
            } else {
                let avg_r = (((n0 >> 16) & 0xFF) + ((n1 >> 16) & 0xFF) + ((n2 >> 16) & 0xFF) + ((n3 >> 16) & 0xFF)) as f32 * 0.25;
                let avg_g = (((n0 >> 8) & 0xFF) + ((n1 >> 8) & 0xFF) + ((n2 >> 8) & 0xFF) + ((n3 >> 8) & 0xFF)) as f32 * 0.25;
                let avg_b = ((n0 & 0xFF) + (n1 & 0xFF) + (n2 & 0xFF) + (n3 & 0xFF)) as f32 * 0.25;
                let avg_l = 0.299 * avg_r + 0.587 * avg_g + 0.114 * avg_b;
                let nr = (l + (avg_r - avg_l) * 0.35 + (r - l) * 0.65).round().clamp(0.0, 255.0) as i32;
                let ng = (l + (avg_g - avg_l) * 0.35 + (g - l) * 0.65).round().clamp(0.0, 255.0) as i32;
                let nb = (l + (avg_b - avg_l) * 0.35 + (b - l) * 0.65).round().clamp(0.0, 255.0) as i32;
                row[x] = (a << 24) | (nr << 16) | (ng << 8) | nb;
            }
        }
    });

    // Stage 3: Optional 8x8 tiled CLAHE luminance boost reusing the same buffer
    let alpha = if clahe_blend.is_finite() { clahe_blend.clamp(0.0, 1.0) } else { 0.0 };
    if alpha > 0.02 {
        let gx = 8usize;
        let gy = 8usize;
        let tile_w = (w as f32) / (gx as f32);
        let tile_h = (h as f32) / (gy as f32);
        let lum = extract_luma_fast(&cleaned);
        let mut cdfs = vec![0.0f32; gx * gy * 256];
        let clip_factor = if clahe_clip.is_finite() { clahe_clip.clamp(1.0, 6.0) } else { 2.0 };
        cdfs.par_chunks_mut(256).enumerate().for_each(|(tid, cdf)| {
            let tx = tid % gx;
            let ty = tid / gx;
            let x0 = ((tx as f32) * tile_w).floor() as usize;
            let x1 = (((tx + 1) as f32) * tile_w).ceil().min(w as f32) as usize;
            let y0 = ((ty as f32) * tile_h).floor() as usize;
            let y1 = (((ty + 1) as f32) * tile_h).ceil().min(h as f32) as usize;
            let mut hist = [0u32; 256];
            let mut total = 0u32;
            for y in y0..y1 {
                let row = y * w;
                for x in x0..x1 {
                    hist[lum[row + x].round().clamp(0.0, 255.0) as usize] += 1;
                    total += 1;
                }
            }
            if total == 0 {
                for i in 0..256 { cdf[i] = i as f32; }
                return;
            }
            let max_bin = ((total as f32 / 256.0) * clip_factor).max(1.0) as u32;
            let mut excess = 0u32;
            for b in hist.iter_mut() {
                if *b > max_bin { excess += *b - max_bin; *b = max_bin; }
            }
            let inc = excess / 256;
            let rem = (excess % 256) as usize;
            for (i, b) in hist.iter_mut().enumerate() {
                *b += inc + if i < rem { 1 } else { 0 };
            }
            let inv_total = 255.0 / (total as f32);
            let mut cum = 0u32;
            for i in 0..256 { cum += hist[i]; cdf[i] = (cum as f32) * inv_total; }
        });
        cleaned.par_chunks_mut(w).enumerate().for_each(|(y, row)| {
            let fy = ((y as f32) + 0.5) / tile_h - 0.5;
            let ty0 = fy.floor().clamp(0.0, (gy - 1) as f32) as usize;
            let ty1 = (ty0 + 1).min(gy - 1);
            let wy = (fy - (ty0 as f32)).clamp(0.0, 1.0);
            let wy0 = 1.0 - wy;
            let base = y * w;
            for x in 0..w {
                let fx = ((x as f32) + 0.5) / tile_w - 0.5;
                let tx0 = fx.floor().clamp(0.0, (gx - 1) as f32) as usize;
                let tx1 = (tx0 + 1).min(gx - 1);
                let wx = (fx - (tx0 as f32)).clamp(0.0, 1.0);
                let wx0 = 1.0 - wx;
                let old_l = lum[base + x];
                let bin = old_l.round().clamp(0.0, 255.0) as usize;
                let c00 = cdfs[(ty0 * gx + tx0) * 256 + bin];
                let c10 = cdfs[(ty0 * gx + tx1) * 256 + bin];
                let c01 = cdfs[(ty1 * gx + tx0) * 256 + bin];
                let c11 = cdfs[(ty1 * gx + tx1) * 256 + bin];
                let eq_l = wy0 * (wx0 * c00 + wx * c10) + wy * (wx0 * c01 + wx * c11);
                let new_l = old_l + (eq_l - old_l) * alpha;
                let scale = if old_l > 1.0 { (new_l / old_l).clamp(0.4, 2.5) } else { 1.0 };
                let c = row[x];
                let a = (c >> 24) & 0xFF;
                let r = (((c >> 16) & 0xFF) as f32 * scale).round().clamp(0.0, 255.0) as i32;
                let g = (((c >> 8) & 0xFF) as f32 * scale).round().clamp(0.0, 255.0) as i32;
                let b = ((c & 0xFF) as f32 * scale).round().clamp(0.0, 255.0) as i32;
                row[x] = (a << 24) | (r << 16) | (g << 8) | b;
            }
        });
    }

    if env.set_int_array_region(&pixels, 0, &cleaned).is_ok() {
        1
    } else {
        0
    }
}

/// Parallel Rust (`rayon`) Snap-style HDR editor tone pass: Shadows, Highlights, Warmth, Vignette.
/// Makes live slider dragging in Gallery Detail instant even at high resolution.
#[no_mangle]
pub extern "system" fn Java_com_hinnka_mycamera_nativebridge_RustImageEngine_nativeSnapHdrEdit(
    env: JNIEnv,
    _class: JClass,
    pixels: JIntArray,
    width: jint,
    height: jint,
    shadows: jfloat,
    highlights: jfloat,
    warmth: jfloat,
    vignette: jfloat,
) -> jint {
    if width < 2 || height < 2 {
        return 0;
    }
    let w = width as usize;
    let h = height as usize;
    let Some(len) = w.checked_mul(h) else {
        return 0;
    };
    let arr_len = env.get_array_length(&pixels).unwrap_or(0) as usize;
    if arr_len < len {
        return 0;
    }
    let mut px = vec![0i32; len];
    if env.get_int_array_region(&pixels, 0, &mut px).is_err() {
        return 0;
    }
    let s = if shadows.is_finite() { shadows.clamp(-1.0, 1.0) } else { 0.0 };
    let hl = if highlights.is_finite() { highlights.clamp(-1.0, 1.0) } else { 0.0 };
    let wm = if warmth.is_finite() { warmth.clamp(-1.0, 1.0) } else { 0.0 };
    let vg = if vignette.is_finite() { vignette.clamp(0.0, 1.0) } else { 0.0 };

    let sh_gamma = (1.0 - s * 0.42).clamp(0.55, 1.55);
    let hl_factor = 1.0 + hl * 0.35;
    let warm_r = (1.0 + wm * 0.14).clamp(0.84, 1.18);
    let warm_b = (1.0 - wm * 0.14).clamp(0.84, 1.18);
    let half_w = (w as f32) * 0.5;
    let half_h = (h as f32) * 0.5;
    let inv_cx = 1.0 / half_w.max(1.0);
    let inv_cy = 1.0 / half_h.max(1.0);

    px.par_chunks_mut(w).enumerate().for_each(|(y, row)| {
        let ny = (y as f32 - half_h) * inv_cy;
        let ny2 = ny * ny;
        for (x, p) in row.iter_mut().enumerate() {
            let c = *p;
            let a = (c >> 24) & 0xFF;
            let mut r = ((c >> 16) & 0xFF) as f32 / 255.0;
            let mut g = ((c >> 8) & 0xFF) as f32 / 255.0;
            let mut b = (c & 0xFF) as f32 / 255.0;
            if s != 0.0 {
                r = r.powf(sh_gamma);
                g = g.powf(sh_gamma);
                b = b.powf(sh_gamma);
            }
            if hl != 0.0 {
                let l = 0.299 * r + 0.587 * g + 0.114 * b;
                let hw = ((l - 0.55) / 0.45).clamp(0.0, 1.0);
                let mul = 1.0 + (hl_factor - 1.0) * hw;
                r *= mul;
                g *= mul;
                b *= mul;
            }
            if wm != 0.0 {
                r *= warm_r;
                b *= warm_b;
            }
            if vg > 0.01 {
                let nx = (x as f32 - half_w) * inv_cx;
                let d2 = (nx * nx + ny2).clamp(0.0, 1.4);
                let vm = (1.0 - vg * 0.55 * d2).clamp(0.25, 1.0);
                r *= vm;
                g *= vm;
                b *= vm;
            }
            let ri = (r * 255.0).round().clamp(0.0, 255.0) as i32;
            let gi = (g * 255.0).round().clamp(0.0, 255.0) as i32;
            let bi = (b * 255.0).round().clamp(0.0, 255.0) as i32;
            *p = (a << 24) | (ri << 16) | (gi << 8) | bi;
        }
    });

    if env.set_int_array_region(&pixels, 0, &px).is_ok() {
        1
    } else {
        0
    }
}

struct PyrPlane {
    w: usize,
    h: usize,
    r: Vec<f32>,
    g: Vec<f32>,
    b: Vec<f32>,
}

fn pyr_downsample(src: &PyrPlane) -> PyrPlane {
    let nw = (src.w / 2).max(2);
    let nh = (src.h / 2).max(2);
    let mut r = vec![0.0f32; nw * nh];
    let mut g = vec![0.0f32; nw * nh];
    let mut b = vec![0.0f32; nw * nh];
    let sw = src.w;
    let sh = src.h;
    r.par_chunks_mut(nw)
        .zip(g.par_chunks_mut(nw))
        .zip(b.par_chunks_mut(nw))
        .enumerate()
        .for_each(|(y, ((rr, rg), rb))| {
            let y0 = (y * 2).min(sh - 1);
            let y1 = (y0 + 1).min(sh - 1);
            let row0 = y0 * sw;
            let row1 = y1 * sw;
            for x in 0..nw {
                let x0 = (x * 2).min(sw - 1);
                let x1 = (x0 + 1).min(sw - 1);
                let i00 = row0 + x0;
                let i10 = row0 + x1;
                let i01 = row1 + x0;
                let i11 = row1 + x1;
                rr[x] = 0.25 * (src.r[i00] + src.r[i10] + src.r[i01] + src.r[i11]);
                rg[x] = 0.25 * (src.g[i00] + src.g[i10] + src.g[i01] + src.g[i11]);
                rb[x] = 0.25 * (src.b[i00] + src.b[i10] + src.b[i01] + src.b[i11]);
            }
        });
    PyrPlane { w: nw, h: nh, r, g, b }
}

fn pyr_upsample(src: &PyrPlane, tw: usize, th: usize) -> PyrPlane {
    let mut r = vec![0.0f32; tw * th];
    let mut g = vec![0.0f32; tw * th];
    let mut b = vec![0.0f32; tw * th];
    let sw = src.w;
    let sh = src.h;
    let sx_scale = (sw.saturating_sub(1)) as f32 / tw.saturating_sub(1).max(1) as f32;
    let sy_scale = (sh.saturating_sub(1)) as f32 / th.saturating_sub(1).max(1) as f32;
    r.par_chunks_mut(tw)
        .zip(g.par_chunks_mut(tw))
        .zip(b.par_chunks_mut(tw))
        .enumerate()
        .for_each(|(y, ((rr, rg), rb))| {
            let fy = y as f32 * sy_scale;
            let y0 = (fy as usize).min(sh - 1);
            let y1 = (y0 + 1).min(sh - 1);
            let wy = fy - y0 as f32;
            let wy0 = 1.0 - wy;
            let row0 = y0 * sw;
            let row1 = y1 * sw;
            for x in 0..tw {
                let fx = x as f32 * sx_scale;
                let x0 = (fx as usize).min(sw - 1);
                let x1 = (x0 + 1).min(sw - 1);
                let wx = fx - x0 as f32;
                let wx0 = 1.0 - wx;
                let i00 = row0 + x0;
                let i10 = row0 + x1;
                let i01 = row1 + x0;
                let i11 = row1 + x1;
                rr[x] = wy0 * (wx0 * src.r[i00] + wx * src.r[i10])
                    + wy * (wx0 * src.r[i01] + wx * src.r[i11]);
                rg[x] = wy0 * (wx0 * src.g[i00] + wx * src.g[i10])
                    + wy * (wx0 * src.g[i01] + wx * src.g[i11]);
                rb[x] = wy0 * (wx0 * src.b[i00] + wx * src.b[i10])
                    + wy * (wx0 * src.b[i01] + wx * src.b[i11]);
            }
        });
    PyrPlane { w: tw, h: th, r, g, b }
}

/// Dinesh 1.30.0 / Helicon PMax-inspired 4-level Laplacian Pyramid Focus Stacker (`rayon` parallel).
/// `flat_frames`: `frame_count` aligned ARGB frames concatenated back-to-back (`frame_count * w * h`).
#[no_mangle]
pub extern "system" fn Java_com_hinnka_mycamera_nativebridge_RustImageEngine_nativePyramidFocusStack(
    env: JNIEnv,
    _class: JClass,
    flat_frames: JIntArray,
    frame_count: jint,
    width: jint,
    height: jint,
    out_pixels: JIntArray,
) -> jint {
    if frame_count < 2 || frame_count > 15 || width < 16 || height < 16 {
        return 0;
    }
    let fc = frame_count as usize;
    let w0 = width as usize;
    let h0 = height as usize;
    let n0 = match w0.checked_mul(h0) {
        Some(v) if v <= 16_800_000 => v,
        _ => return 0,
    };
    let total = match n0.checked_mul(fc) {
        Some(v) if v <= 64_000_000 => v,
        _ => return 0,
    };
    let in_len = env
        .get_array_length(&flat_frames)
        .map_err(|_| { let _ = env.exception_clear(); })
        .unwrap_or(0)
        .max(0) as usize;
    let out_len = env
        .get_array_length(&out_pixels)
        .map_err(|_| { let _ = env.exception_clear(); })
        .unwrap_or(0)
        .max(0) as usize;
    if in_len < total || out_len < n0 {
        return 0;
    }

    let mut flat = vec![0i32; total];
    if env.get_int_array_region(&flat_frames, 0, &mut flat).is_err() {
        let _ = env.exception_clear();
        return 0;
    }

    const LEVELS: usize = 4;
    const DETAIL: usize = LEVELS - 1;
    let mut best_l: Vec<Option<PyrPlane>> = (0..DETAIL).map(|_| None).collect();
    let mut best_e: Vec<Option<Vec<f32>>> = (0..DETAIL).map(|_| None).collect();
    let mut base_sum: Option<PyrPlane> = None;

    for f in 0..fc {
        let slice = &flat[f * n0..(f + 1) * n0];
        let mut r0 = vec![0.0f32; n0];
        let mut g0 = vec![0.0f32; n0];
        let mut b0 = vec![0.0f32; n0];
        r0.par_iter_mut()
            .zip(g0.par_iter_mut())
            .zip(b0.par_iter_mut())
            .zip(slice.par_iter())
            .for_each(|(((r, g), b), &c)| {
                *r = ((c >> 16) & 0xFF) as f32;
                *g = ((c >> 8) & 0xFF) as f32;
                *b = (c & 0xFF) as f32;
            });

        let mut gauss: Vec<PyrPlane> = Vec::with_capacity(LEVELS);
        gauss.push(PyrPlane { w: w0, h: h0, r: r0, g: g0, b: b0 });
        for lvl in 1..LEVELS {
            let next = pyr_downsample(&gauss[lvl - 1]);
            gauss.push(next);
        }

        let top = &gauss[LEVELS - 1];
        if let Some(ref mut acc) = base_sum {
            acc.r
                .par_iter_mut()
                .zip(acc.g.par_iter_mut())
                .zip(acc.b.par_iter_mut())
                .zip(top.r.par_iter())
                .zip(top.g.par_iter())
                .zip(top.b.par_iter())
                .for_each(|(((((ar, ag), ab), &tr), &tg), &tb)| {
                    *ar += tr;
                    *ag += tg;
                    *ab += tb;
                });
        } else {
            base_sum = Some(PyrPlane {
                w: top.w,
                h: top.h,
                r: top.r.clone(),
                g: top.g.clone(),
                b: top.b.clone(),
            });
        }

        for lvl in 0..DETAIL {
            let cur = &gauss[lvl];
            let up = pyr_upsample(&gauss[lvl + 1], cur.w, cur.h);
            let n = cur.w * cur.h;
            let bl = best_l[lvl].get_or_insert_with(|| PyrPlane {
                w: cur.w,
                h: cur.h,
                r: vec![0.0f32; n],
                g: vec![0.0f32; n],
                b: vec![0.0f32; n],
            });
            let be = best_e[lvl].get_or_insert_with(|| vec![-1.0f32; n]);
            bl.r.par_iter_mut()
                .zip(bl.g.par_iter_mut())
                .zip(bl.b.par_iter_mut())
                .zip(be.par_iter_mut())
                .enumerate()
                .for_each(|(i, (((lr, lg), lb), e_best))| {
                    let dr = cur.r[i] - up.r[i];
                    let dg = cur.g[i] - up.g[i];
                    let db = cur.b[i] - up.b[i];
                    let energy = (0.299 * dr + 0.587 * dg + 0.114 * db).abs()
                        + 0.15 * (dr.abs() + dg.abs() + db.abs());
                    if energy > *e_best {
                        *e_best = energy;
                        *lr = dr;
                        *lg = dg;
                        *lb = db;
                    }
                });
        }
    }

    let mut recon = match base_sum {
        Some(p) => p,
        None => return 0,
    };
    let inv_n = 1.0 / (fc as f32);
    recon.r.par_iter_mut().for_each(|v| *v *= inv_n);
    recon.g.par_iter_mut().for_each(|v| *v *= inv_n);
    recon.b.par_iter_mut().for_each(|v| *v *= inv_n);

    for lvl in (0..DETAIL).rev() {
        let band = match best_l[lvl].as_ref() {
            Some(b) => b,
            None => return 0,
        };
        let mut up = pyr_upsample(&recon, band.w, band.h);
        up.r.par_iter_mut()
            .zip(up.g.par_iter_mut())
            .zip(up.b.par_iter_mut())
            .zip(band.r.par_iter())
            .zip(band.g.par_iter())
            .zip(band.b.par_iter())
            .for_each(|(((((ur, ug), ub), &br), &bg), &bb)| {
                *ur += br;
                *ug += bg;
                *ub += bb;
            });
        recon = up;
    }

    let mut out = vec![0i32; n0];
    out.par_iter_mut().enumerate().for_each(|(i, px)| {
        let r = recon.r[i].round().clamp(0.0, 255.0) as i32;
        let g = recon.g[i].round().clamp(0.0, 255.0) as i32;
        let b = recon.b[i].round().clamp(0.0, 255.0) as i32;
        *px = (0xFF << 24) | (r << 16) | (g << 8) | b;
    });

    if env.set_int_array_region(&out_pixels, 0, &out).is_ok() {
        1
    } else {
        let _ = env.exception_clear();
        0
    }
}

/// Fused parallel Night Sight post-process (`rayon`):
/// 1. Isolated hot-pixel & dark-current pedestal suppression
/// 2. Warm sodium/LED light-pollution sky gradient subtraction
/// 3. Adaptive Wiener low-SNR dark-sky denoising (preserves stars & edges)
/// 4. Halo-free PSF tightening on bright pinpoint stars & distant lamps
#[no_mangle]
pub extern "system" fn Java_com_hinnka_mycamera_nativebridge_RustImageEngine_nativeNightPostProcessLinearRgb(
    mut env: JNIEnv,
    _class: JClass,
    rgb: jni::objects::JFloatArray,
    width: jint,
    height: jint,
    do_hot_pixel: jint,
    do_light_pollution: jint,
    do_wiener: jint,
    do_psf_deconv: jint,
) -> jint {
    let w = width as usize;
    let h = height as usize;
    if w < 4 || h < 4 {
        return 0;
    }
    let px_count = match w.checked_mul(h) {
        Some(n) if n <= 24_000_000 => n,
        _ => return 0,
    };
    let len = match px_count.checked_mul(3) {
        Some(n) => n,
        None => return 0,
    };
    let arr_len = match env.get_array_length(&rgb) {
        Ok(l) => l as usize,
        Err(_) => {
            let _ = env.exception_clear();
            return 0;
        }
    };
    if arr_len < len {
        return 0;
    }
    let mut buf = vec![0.0f32; len];
    if env.get_float_array_region(&rgb, 0, &mut buf).is_err() {
        let _ = env.exception_clear();
        return 0;
    }
    let stride = w * 3;

    if do_hot_pixel != 0 {
        let src = buf.clone();
        buf.par_chunks_mut(stride).enumerate().for_each(|(y, row)| {
            if y == 0 || y + 1 >= h {
                return;
            }
            let row_off = y * stride;
            for x in 1..w - 1 {
                let base = x * 3;
                let idx = row_off + base;
                for c in 0..3 {
                    let v = src[idx + c];
                    let n_avg = 0.25 * (src[idx - 3 + c] + src[idx + 3 + c] + src[idx - stride + c] + src[idx + stride + c]);
                    if v > n_avg * 2.8 + 0.04 {
                        row[base + c] = n_avg;
                    }
                }
            }
        });
    }

    if do_light_pollution != 0 {
        let step_px = (px_count / 4096).max(1);
        let mut sr = 0.0f64;
        let mut sg = 0.0f64;
        let mut sb = 0.0f64;
        let mut cnt = 0usize;
        let mut p = 0usize;
        while p + 2 < len {
            let r = buf[p];
            let g = buf[p + 1];
            let b = buf[p + 2];
            let y = 0.2126 * r + 0.7152 * g + 0.0722 * b;
            if (0.008..=0.16).contains(&y) {
                sr += r as f64;
                sg += g as f64;
                sb += b as f64;
                cnt += 1;
            }
            p += step_px * 3;
        }
        if cnt >= 32 {
            let avg_r = (sr / cnt as f64) as f32;
            let avg_g = (sg / cnt as f64) as f32;
            let avg_b = (sb / cnt as f64) as f32;
            let min_c = avg_r.min(avg_g).min(avg_b);
            let sub_r = ((avg_r - min_c) * 0.45).clamp(0.0, 0.035);
            let sub_g = ((avg_g - min_c) * 0.45).clamp(0.0, 0.025);
            let sub_b = ((avg_b - min_c) * 0.45).clamp(0.0, 0.020);
            buf.par_chunks_mut(3).for_each(|px| {
                let y = 0.2126 * px[0] + 0.7152 * px[1] + 0.0722 * px[2];
                let bg_w = 1.0 - (y / 0.30).clamp(0.0, 1.0);
                px[0] = (px[0] - sub_r * bg_w).max(0.0);
                px[1] = (px[1] - sub_g * bg_w).max(0.0);
                px[2] = (px[2] - sub_b * bg_w).max(0.0);
            });
        }
    }

    if do_wiener != 0 {
        let src = buf.clone();
        let noise_var = 0.00035f32;
        buf.par_chunks_mut(stride).enumerate().for_each(|(y, row)| {
            if y == 0 || y + 1 >= h {
                return;
            }
            let row_off = y * stride;
            for x in 1..w - 1 {
                let base = x * 3;
                let idx = row_off + base;
                let l = 0.2126 * src[idx] + 0.7152 * src[idx + 1] + 0.0722 * src[idx + 2];
                if l < 0.22 {
                    for c in 0..3 {
                        let v = src[idx + c];
                        let n_avg = 0.25 * (src[idx - 3 + c] + src[idx + 3 + c] + src[idx - stride + c] + src[idx + stride + c]);
                        let diff = v - n_avg;
                        let sig_var = (diff * diff - noise_var).max(0.0);
                        let w_gain = sig_var / (sig_var + noise_var);
                        row[base + c] = n_avg + w_gain * diff;
                    }
                }
            }
        });
    }

    if do_psf_deconv != 0 {
        let src = buf.clone();
        buf.par_chunks_mut(stride).enumerate().for_each(|(y, row)| {
            if y == 0 || y + 1 >= h {
                return;
            }
            let row_off = y * stride;
            for x in 1..w - 1 {
                let base = x * 3;
                let idx = row_off + base;
                let l = 0.2126 * src[idx] + 0.7152 * src[idx + 1] + 0.0722 * src[idx + 2];
                if l > 0.42 {
                    for c in 0..3 {
                        let v = src[idx + c];
                        let n_avg = 0.25 * (src[idx - 3 + c] + src[idx + 3 + c] + src[idx - stride + c] + src[idx + stride + c]);
                        let boost = ((v - n_avg) * 0.28).clamp(-0.08, 0.14);
                        row[base + c] = (v + boost).clamp(0.0, 1.0);
                    }
                }
            }
        });
    }

    if env.set_float_array_region(&rgb, 0, &buf).is_ok() {
        1
    } else {
        let _ = env.exception_clear();
        0
    }
}

/// Parallel Rust (`rayon`) 256-bin luminance histogram (zero Kotlin GC pressure).
#[no_mangle]
pub extern "system" fn Java_com_hinnka_mycamera_nativebridge_RustImageEngine_nativeComputeLumaHistogram256(
    mut env: JNIEnv,
    _class: JClass,
    pixels: JIntArray,
    width: jint,
    height: jint,
    stride_step: jint,
    out_bins: JIntArray,
) -> jint {
    let w = width as usize;
    let h = height as usize;
    let step = (stride_step as usize).max(1);
    let len = match w.checked_mul(h) {
        Some(n) if n > 0 && n <= 64_000_000 => n,
        _ => return 0,
    };
    let arr_len = match env.get_array_length(&pixels) {
        Ok(l) => l as usize,
        Err(_) => { let _ = env.exception_clear(); return 0; }
    };
    let out_len = match env.get_array_length(&out_bins) {
        Ok(l) => l as usize,
        Err(_) => { let _ = env.exception_clear(); return 0; }
    };
    if arr_len < len || out_len < 256 {
        return 0;
    }
    let mut buf = vec![0i32; len];
    if env.get_int_array_region(&pixels, 0, &mut buf).is_err() {
        let _ = env.exception_clear();
        return 0;
    }
    let hist = buf
        .par_chunks(16_384)
        .fold(
            || [0i32; 256],
            |mut local, chunk| {
                let mut i = 0usize;
                while i < chunk.len() {
                    let px = chunk[i] as u32;
                    let r = (px >> 16) & 0xFF;
                    let g = (px >> 8) & 0xFF;
                    let b = px & 0xFF;
                    let y = ((54 * r + 183 * g + 19 * b) >> 8) as usize;
                    local[y.min(255)] += 1;
                    i += step;
                }
                local
            },
        )
        .reduce(
            || [0i32; 256],
            |mut a, b| {
                for i in 0..256 {
                    a[i] += b[i];
                }
                a
            },
        );
    if env.set_int_array_region(&out_bins, 0, &hist).is_ok() {
        1
    } else {
        let _ = env.exception_clear();
        0
    }
}

/// Parallel Rust (`rayon`) band-safe Pro Color Grading kernel:
/// WB gains + smooth exposure recovery + ASC CDL + 0.18-pivot contrast +
/// 3-way Lift/Gamma/Gain wheels + Oklab subtractive saturation / film density + skin protection.
#[no_mangle]
pub extern "system" fn Java_com_hinnka_mycamera_nativebridge_RustImageEngine_nativeProColorGradeArgb(
    mut env: JNIEnv,
    _class: JClass,
    pixels: JIntArray,
    count: jint,
    params: jni::objects::JFloatArray,
    slices: jni::objects::JFloatArray,
) -> jint {
    let n = count as usize;
    if n == 0 || n > 16_000_000 {
        return 0;
    }
    let p_len = match env.get_array_length(&pixels) {
        Ok(l) => l as usize,
        Err(_) => { let _ = env.exception_clear(); return 0; }
    };
    let cfg_len = match env.get_array_length(&params) {
        Ok(l) => l as usize,
        Err(_) => { let _ = env.exception_clear(); return 0; }
    };
    let sl_len = match env.get_array_length(&slices) {
        Ok(l) => l as usize,
        Err(_) => { let _ = env.exception_clear(); return 0; }
    };
    if p_len < n || cfg_len < 20 || sl_len < 18 {
        return 0;
    }
    let mut cfg = [0.0f32; 20];
    if env.get_float_array_region(&params, 0, &mut cfg).is_err() {
        let _ = env.exception_clear();
        return 0;
    }
    let mut sl = [0.0f32; 18];
    if env.get_float_array_region(&slices, 0, &mut sl).is_err() {
        let _ = env.exception_clear();
        return 0;
    }
    let mut buf = vec![0i32; n];
    if env.get_int_array_region(&pixels, 0, &mut buf).is_err() {
        let _ = env.exception_clear();
        return 0;
    }

    let mut lut = [0.0f32; 256];
    for i in 0..256 {
        let v = i as f32 / 255.0;
        lut[i] = if v <= 0.04045 { v / 12.92 } else { ((v + 0.055) / 1.055).powf(2.4) };
    }
    let (wr, wg, wb, exp_corr) = (cfg[0], cfg[1], cfg[2], cfg[3]);
    let (slope, offset, power, contrast) = (cfg[4], cfg[5], cfg[6], cfg[7]);
    let (sat, density, skin_prot) = (cfg[8], cfg[9], cfg[10]);
    let (lr, lg, lb) = (cfg[11], cfg[12], cfg[13]);
    let (mr, mg, mb) = (cfg[14], cfg[15], cfg[16]);
    let (gr, gg, gb) = (cfg[17], cfg[18], cfg[19]);
    let centers: [f32; 6] = [0.45, 0.92, 1.65, 2.48, -2.55, -1.65];
    let widths: [f32; 6] = [0.50, 0.45, 0.50, 0.58, 0.55, 0.58];
    let has_slices = sl.iter().any(|&v| v.abs() >= 0.003);
    let smoothstep = |e0: f32, e1: f32, x: f32| -> f32 {
        let t = ((x - e0) / (e1 - e0)).clamp(0.0, 1.0);
        t * t * (3.0 - 2.0 * t)
    };
    let wrap_hue = |a: f32, b: f32| -> f32 {
        let mut d = a - b;
        let pi = std::f32::consts::PI;
        let two_pi = 2.0 * pi;
        while d > pi { d -= two_pi; }
        while d < -pi { d += two_pi; }
        d
    };
    let lin_to_srgb = |v: f32| -> f32 {
        let c = v.clamp(0.0, 1.0);
        if c <= 0.0031308 { c * 12.92 } else { 1.055 * c.powf(1.0 / 2.4) - 0.055 }
    };

    buf.par_iter_mut().for_each(|px_ref| {
        let px = *px_ref as u32;
        let mut r = lut[((px >> 16) & 0xFF) as usize] * wr;
        let mut g = lut[((px >> 8) & 0xFF) as usize] * wg;
        let mut b = lut[(px & 0xFF) as usize] * wb;
        if exp_corr.abs() >= 0.005 {
            let luma = (0.2126 * r + 0.7152 * g + 0.0722 * b).max(0.0);
            let gain = if exp_corr > 0.0 {
                let sw = 1.0 - smoothstep(0.08, 0.72, luma);
                1.0 + exp_corr * (0.45 + 1.35 * sw)
            } else {
                let hw = smoothstep(0.18, 0.85, luma);
                (1.0 + exp_corr * (0.28 + 0.42 * hw)).max(0.28)
            };
            r *= gain; g *= gain; b *= gain;
        }
        r = (r * slope + offset).max(0.0).powf(power);
        g = (g * slope + offset).max(0.0).powf(power);
        b = (b * slope + offset).max(0.0).powf(power);
        if (contrast - 1.0).abs() >= 0.005 {
            let pivot = 0.18f32;
            r = pivot * (r.max(1e-6) / pivot).powf(contrast);
            g = pivot * (g.max(1e-6) / pivot).powf(contrast);
            b = pivot * (b.max(1e-6) / pivot).powf(contrast);
        }
        let lum = (0.2126 * r + 0.7152 * g + 0.0722 * b).clamp(0.0, 1.0);
        let ws = (1.0 - lum) * (1.0 - lum);
        let wm = 4.0 * lum * (1.0 - lum);
        let wh = lum * lum;
        r = (r + lr * ws + mr * wm + gr * wh).max(0.0);
        g = (g + lg * ws + mg * wm + gg * wh).max(0.0);
        b = (b + lb * ws + mb * wm + gb * wh).max(0.0);

        let lp = (0.41216561 * r + 0.53627521 * g + 0.05145757 * b).max(0.0).cbrt();
        let mp = (0.21185911 * r + 0.68071896 * g + 0.10740658 * b).max(0.0).cbrt();
        let sp = (0.08830979 * r + 0.28184787 * g + 0.63026136 * b).max(0.0).cbrt();
        let mut o_l = 0.21045426 * lp + 0.79361779 * mp - 0.00407205 * sp;
        let oa = 1.97799850 * lp - 2.42859221 * mp + 0.45059371 * sp;
        let ob = 0.02590404 * lp + 0.78277177 * mp - 0.80867577 * sp;
        let mut chroma = (oa * oa + ob * ob).sqrt();
        let mut hue = if chroma > 1e-5 { ob.atan2(oa) } else { 0.0 };
        let skin_w = 1.0 - smoothstep(0.18, 0.55, wrap_hue(hue, 0.92).abs());
        chroma *= 1.0 + (sat - 1.0) * (1.0 - skin_prot * 0.45 * skin_w);
        o_l -= chroma * density * 0.14 * (1.0 - skin_prot * 0.35 * skin_w);
        if has_slices {
            let mut dh = 0.0f32; let mut ds = 0.0f32; let mut dd = 0.0f32;
            for i in 0..6 {
                let d = wrap_hue(hue, centers[i]).abs();
                if d < widths[i] {
                    let wv = 1.0 - smoothstep(0.0, widths[i], d);
                    dh += sl[i * 3] * wv;
                    ds += sl[i * 3 + 1] * wv;
                    dd += sl[i * 3 + 2] * wv;
                }
            }
            hue += dh;
            chroma *= (1.0 + ds).max(0.0);
            o_l = (o_l - chroma * dd * 0.16).max(0.0);
        }
        let na = chroma * hue.cos();
        let nb = chroma * hue.sin();
        let ol = o_l.max(0.0);
        let l3 = ol + 0.39633778 * na + 0.21580376 * nb;
        let m3 = ol - 0.10556135 * na - 0.06385417 * nb;
        let s3 = ol - 0.08948418 * na - 1.29148555 * nb;
        let (lf, mf, sf) = (l3 * l3 * l3, m3 * m3 * m3, s3 * s3 * s3);
        let out_r = (lin_to_srgb(4.07674166 * lf - 3.30771159 * mf + 0.23096993 * sf) * 255.0 + 0.5).clamp(0.0, 255.0) as u32;
        let out_g = (lin_to_srgb(-1.26843800 * lf + 2.60975740 * mf - 0.34131940 * sf) * 255.0 + 0.5).clamp(0.0, 255.0) as u32;
        let out_b = (lin_to_srgb(-0.00419609 * lf - 0.70341861 * mf + 1.70761470 * sf) * 255.0 + 0.5).clamp(0.0, 255.0) as u32;
        *px_ref = ((px & 0xFF00_0000) | (out_r << 16) | (out_g << 8) | out_b) as i32;
    });

    if env.set_int_array_region(&pixels, 0, &buf).is_ok() {
        1
    } else {
        let _ = env.exception_clear();
        0
    }
}

/// Parallel Rust (`rayon`) separable sliding-window box blur for float planes.
#[no_mangle]
pub extern "system" fn Java_com_hinnka_mycamera_nativebridge_RustImageEngine_nativeBoxBlurFloat(
    mut env: JNIEnv,
    _class: JClass,
    src_arr: jni::objects::JFloatArray,
    dst_arr: jni::objects::JFloatArray,
    width: jint,
    height: jint,
    radius: jint,
) -> jint {
    let w = width as usize;
    let h = height as usize;
    let r = (radius as usize).clamp(1, 20);
    let len = match w.checked_mul(h) {
        Some(n) if n > 0 && n <= 48_000_000 => n,
        _ => return 0,
    };
    let s_len = match env.get_array_length(&src_arr) {
        Ok(l) => l as usize,
        Err(_) => { let _ = env.exception_clear(); return 0; }
    };
    let d_len = match env.get_array_length(&dst_arr) {
        Ok(l) => l as usize,
        Err(_) => { let _ = env.exception_clear(); return 0; }
    };
    if s_len < len || d_len < len {
        return 0;
    }
    let mut src = vec![0.0f32; len];
    if env.get_float_array_region(&src_arr, 0, &mut src).is_err() {
        let _ = env.exception_clear();
        return 0;
    }
    let mut tmp = vec![0.0f32; len];
    tmp.par_chunks_mut(w).enumerate().for_each(|(y, row_out)| {
        let row_off = y * w;
        let mut sum = 0.0f32;
        let mut count = 0usize;
        for x in 0..w.min(r) {
            sum += src[row_off + x];
            count += 1;
        }
        for x in 0..w {
            if x + r < w { sum += src[row_off + x + r]; count += 1; }
            if x > r { sum -= src[row_off + x - r - 1]; count -= 1; }
            row_out[x] = if count > 0 { sum / count as f32 } else { 0.0 };
        }
    });
    let mut dst = vec![0.0f32; len];
    // Transpose-free parallel vertical pass grouped by column strips
    let chunk_w = 64usize;
    let num_chunks = (w + chunk_w - 1) / chunk_w;
    let col_results: Vec<(usize, Vec<f32>)> = (0..num_chunks)
        .into_par_iter()
        .map(|ci| {
            let x0 = ci * chunk_w;
            let x1 = (x0 + chunk_w).min(w);
            let cw = x1 - x0;
            let mut local = vec![0.0f32; cw * h];
            for (lx, x) in (x0..x1).enumerate() {
                let mut sum = 0.0f32;
                let mut count = 0usize;
                for y in 0..h.min(r) {
                    sum += tmp[y * w + x];
                    count += 1;
                }
                for y in 0..h {
                    if y + r < h { sum += tmp[(y + r) * w + x]; count += 1; }
                    if y > r { sum -= tmp[(y - r - 1) * w + x]; count -= 1; }
                    local[y * cw + lx] = if count > 0 { sum / count as f32 } else { 0.0 };
                }
            }
            (x0, local)
        })
        .collect();
    for (x0, local) in col_results {
        let cw = (x0 + chunk_w).min(w) - x0;
        for y in 0..h {
            let dst_off = y * w + x0;
            let src_off = y * cw;
            dst[dst_off..dst_off + cw].copy_from_slice(&local[src_off..src_off + cw]);
        }
    }
    if env.set_float_array_region(&dst_arr, 0, &dst).is_ok() {
        1
    } else {
        let _ = env.exception_clear();
        0
    }
}

/// Parallel Rust (`rayon`) depth-guided Portrait Optics pass (when selfie multiclass masks aren't used).
#[no_mangle]
pub extern "system" fn Java_com_hinnka_mycamera_nativebridge_RustImageEngine_nativePortraitOpticsPass(
    mut env: JNIEnv,
    _class: JClass,
    pixels: JIntArray,
    width: jint,
    height: jint,
    depth_vals: jni::objects::JFloatArray,
    d_width: jint,
    d_height: jint,
    params: jni::objects::JFloatArray,
) -> jint {
    let (w, h) = (width as usize, height as usize);
    let (dw, dh) = (d_width as usize, d_height as usize);
    let len = match w.checked_mul(h) {
        Some(n) if n > 0 && n <= 32_000_000 => n,
        _ => return 0,
    };
    let dlen = match dw.checked_mul(dh) {
        Some(n) if n > 0 && n <= 16_000_000 => n,
        _ => return 0,
    };
    if env.get_array_length(&pixels).unwrap_or(0) as usize < len
        || env.get_array_length(&depth_vals).unwrap_or(0) as usize < dlen
        || env.get_array_length(&params).unwrap_or(0) as usize < 14
    {
        let _ = env.exception_clear();
        return 0;
    }
    let mut cfg = [0.0f32; 14];
    let mut d = vec![0.0f32; dlen];
    let mut buf = vec![0i32; len];
    if env.get_float_array_region(&params, 0, &mut cfg).is_err()
        || env.get_float_array_region(&depth_vals, 0, &mut d).is_err()
        || env.get_int_array_region(&pixels, 0, &mut buf).is_err()
    {
        let _ = env.exception_clear();
        return 0;
    }
    let (min_v, span, edge_soft, bg_mode) = (cfg[0], cfg[1].max(1e-4), cfg[2], cfg[3] as i32);
    let (spec_boost, loca, key_on, key_x, key_y, key_int) = (cfg[4], cfg[5] > 0.5, cfg[6] > 0.5, cfg[7], cfg[8], cfg[9]);
    let (rim_on, rim_warm, rim_int, eye_pop) = (cfg[10] > 0.5, cfg[11] > 0.5, cfg[12], cfg[13]);
    let (inv_w, inv_h) = (1.0 / (w.max(1) as f32), 1.0 / (h.max(1) as f32));
    let smoothstep = |e0: f32, e1: f32, x: f32| -> f32 {
        let t = ((x - e0) / (e1 - e0).max(1e-4)).clamp(0.0, 1.0);
        t * t * (3.0 - 2.0 * t)
    };
    buf.par_chunks_mut(w).enumerate().for_each(|(y, row)| {
        let ny = y as f32 * inv_h;
        let dy = ((ny * dh as f32) as usize).min(dh - 1);
        let d_row = dy * dw;
        for (x, px_ref) in row.iter_mut().enumerate() {
            let nx = x as f32 * inv_w;
            let dx = ((nx * dw as f32) as usize).min(dw - 1);
            let near = ((d[d_row + dx] - min_v) / span).clamp(0.0, 1.0);
            let bg = smoothstep(0.45 - edge_soft * 0.5, 0.45 + edge_soft * 0.5, 1.0 - near);
            let fg = 1.0 - bg;
            let px = *px_ref as u32;
            let mut r = ((px >> 16) & 0xFF) as f32 / 255.0;
            let mut g = ((px >> 8) & 0xFF) as f32 / 255.0;
            let mut b = (px & 0xFF) as f32 / 255.0;
            let luma = 0.2126 * r + 0.7152 * g + 0.0722 * b;
            if bg > 0.01 {
                match bg_mode {
                    1 => { let t = bg * 0.88; r += (luma - r) * t; g += (luma - g) * t; b += (luma - b) * t; }
                    2 => { r += (luma - r) * bg; g += (luma - g) * bg; b += (luma - b) * bg; }
                    3 => { let dim = 1.0 - bg * 0.58; r *= dim; g *= dim; b *= dim; }
                    _ => {}
                }
                if spec_boost > 0.02 && luma > 0.68 {
                    let lift = (luma - 0.68) * spec_boost * bg * 0.45;
                    r += lift; g += lift; b += lift;
                }
            }
            if loca {
                let band = (1.0 - (bg - 0.5).abs() * 2.0).clamp(0.0, 1.0);
                if band > 0.2 { g += band * 0.022; r -= band * 0.010; b += band * 0.014; }
            }
            if key_on && fg > 0.05 {
                let d2 = (nx - key_x) * (nx - key_x) + (ny - key_y) * (ny - key_y);
                let gain = 1.0 + (-d2 / 0.22).exp() * key_int * 0.28 * fg;
                r *= gain; g *= gain; b *= gain;
            }
            if rim_on && fg > 0.1 && bg > 0.15 {
                let d2 = (nx - 0.80) * (nx - 0.80) + (ny - 0.30) * (ny - 0.30);
                let rim = (-d2 / 0.30).exp() * (bg * fg * 4.0).clamp(0.0, 1.0) * rim_int * 0.42;
                if rim_warm { r += rim * 1.15; g += rim * 0.85; b += rim * 0.50; }
                else { r += rim * 0.55; g += rim * 0.90; b += rim * 1.25; }
            }
            if eye_pop > 0.02 && fg > 0.35 {
                let pop = eye_pop * 0.14 * fg;
                r += (r - 0.5) * pop; g += (g - 0.5) * pop; b += (b - 0.5) * pop;
            }
            let ri = (r.clamp(0.0, 1.0) * 255.0) as u32;
            let gi = (g.clamp(0.0, 1.0) * 255.0) as u32;
            let bi = (b.clamp(0.0, 1.0) * 255.0) as u32;
            *px_ref = (0xFF00_0000 | (ri << 16) | (gi << 8) | bi) as i32;
        }
    });
    if env.set_int_array_region(&pixels, 0, &buf).is_ok() {
        1
    } else {
        let _ = env.exception_clear();
        0
    }
}
