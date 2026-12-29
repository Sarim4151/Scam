use jni::objects::{JClass, JIntArray};
use jni::sys::{jfloat, jint};
use jni::JNIEnv;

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
