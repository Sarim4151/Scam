# Third-Party Notices & Attributions

This build adapts GLSL algorithms and references from the following open-source projects:

- **mowerol/emulsion** — Color Balance RGB (darktable UCS) and 3-band Contrast Equalizer wavelet references (`src/engine/shaders/stages/colorbalance.glsl`, `src/engine/shaders/eq.frag.glsl`, `src/engine/shaders/stages/texture.glsl`). https://github.com/mowerol/emulsion
- **claudiofabian-sudo/grainlight** (MIT License) — 35mm PCG silver-halide organic grain and highlight halation GLSL shader reference. https://github.com/claudiofabian-sudo/grainlight
- **kuwacom/ray** — Optical bokeh shaping (swirly Helios-44, cat's-eye Noctilux, polygonal apertures, spherical glow) reference. https://github.com/kuwacom/ray
- **Mikayex/dt_ultrahdr** — Dual-target UltraHDR gainmap reference. https://github.com/Mikayex/dt_ultrahdr
- **Google ML Kit Subject Segmentation** — Foreground confidence mask API (`com.google.android.gms:play-services-mlkit-subject-segmentation:16.0.0-beta1`). https://developers.google.com/ml-kit/vision/subject-segmentation/android
