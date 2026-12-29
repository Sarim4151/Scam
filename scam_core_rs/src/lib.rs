use jni::objects::{JClass, JFloatArray, JIntArray};
use jni::sys::{jfloat, jint};
use jni::JNIEnv;
use rayon::prelude::*;

#[inline]
fn argb_luma(c: i32) -> f32 {
    let r = ((c >> 16) & 0xFF) as f32;
    let g = ((c >> 8) & 0xFF) as f32;
    let b = (c & 0xFF) as f32;
    0.299 * r + 0.587 * g + 0.114 * b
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
    let w = width as usize;
    let h = height as usize;
    if w < 3 || h < 3 {
        return 0.0;
    }
    let len = w.saturating_mul(h);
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
    mut env: JNIEnv,
    _class: JClass,
    pixels: JIntArray,
    width: jint,
    height: jint,
    strength: jfloat,
) -> jint {
    let w = width as usize;
    let h = height as usize;
    if w < 5 || h < 5 || strength <= 0.01 {
        return 0;
    }
    let len = w.saturating_mul(h);
    let mut px = vec![0i32; len];
    if env.get_int_array_region(&pixels, 0, &mut px).is_err() {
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
    mut env: JNIEnv,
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
    let w = width as usize;
    let h = height as usize;
    if w < 3 || h < 3 {
        return 0;
    }
    let len = w.saturating_mul(h);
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
                let wt = smooth[si].max(0.01);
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
