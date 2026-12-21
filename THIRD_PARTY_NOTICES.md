# Third-Party Notices & Attributions

This build adapts GLSL algorithms and references from the following open-source projects:

- **mowerol/emulsion** — Color Balance RGB (darktable UCS) and 3-band Contrast Equalizer wavelet references (`src/engine/shaders/stages/colorbalance.glsl`, `src/engine/shaders/eq.frag.glsl`, `src/engine/shaders/stages/texture.glsl`). https://github.com/mowerol/emulsion
- **claudiofabian-sudo/grainlight** (MIT License) — 35mm PCG silver-halide organic grain and highlight halation GLSL shader reference. https://github.com/claudiofabian-sudo/grainlight
- **kuwacom/ray** — Optical bokeh shaping (swirly Helios-44, cat's-eye Noctilux, polygonal apertures, spherical glow) reference. https://github.com/kuwacom/ray
- **Mikayex/dt_ultrahdr** — Dual-target UltraHDR gainmap reference. https://github.com/Mikayex/dt_ultrahdr
- **Google ML Kit Subject Segmentation** — Foreground confidence mask API (`com.google.android.gms:play-services-mlkit-subject-segmentation:16.0.0-beta1`). https://developers.google.com/ml-kit/vision/subject-segmentation/android

## Bundled 33³ Open-Source Film Emulation LUTs (`app/src/main/assets/luts/open_film/`)

154 33×33×33 16-bit `.plut` LUTs converted losslessly from [Norton0924/OpenSourceLuts](https://huggingface.co/Norton0924/OpenSourceLuts) (original licenses stored in `app/src/main/assets/luts/open_film/LICENSES/`):

- **spektrafilm** by Andrea Volpato (14 LUTs, CC BY-SA 4.0) — https://github.com/andreavolpato/spektrafilm · Mid-gray matched & resampled by NicePhoto; converted to PLUT v3 format.
- **Spectral Film LUT** by Jan Lohse (39 LUTs, MIT License) — https://github.com/JanLohse/spectral_film_lut · Generated with `spectral_film_lut` 0.18.13, mid-gray matched by NicePhoto; converted to PLUT v3 format.
- **RawTherapee Film Simulation Collection** by Pat David, Pavlov Dmitry, Michael Ezra et al. (101 LUTs, CC BY-SA 4.0) — https://rawpedia.rawtherapee.com/Film_Simulation · Resampled from 144³ Hald CLUT PNGs to 33³ 16-bit by NicePhoto; converted to PLUT v3 format.

Film and brand names are used solely to indicate which stock each LUT approximates. None of the authors or this app are affiliated with or endorsed by the trademark owners. In line with the spektrafilm author's request, these LUTs are bundled freely for personal creative photography and are not sold as a paid LUT pack or used to train commercial AI models.
