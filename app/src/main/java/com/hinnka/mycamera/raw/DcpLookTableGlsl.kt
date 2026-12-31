package com.hinnka.mycamera.raw

import android.opengl.GLES30
import com.hinnka.mycamera.lut.GlUniformCache

/**
 * Reusable GLSL ES 3.00 `sampler3D` DCP LookTable helper for custom rendering engines.
 *
 * Uses the real bundled Adobe DCP `LookTable` (tag 50982) already parsed by [EngineDcpLoader]
 * and uploaded by [DcpTextureResources.ensureLookTableTexture], applying authentic per-hue,
 * per-saturation, and per-value shifts in HSV space without treating sRGB pixels as raw sensor RGB.
 */
internal object DcpLookTableGlsl {
    const val TEXTURE_UNIT = 6

    const val UNIFORMS = """
        uniform bool uEngineLookEnabled;
        uniform highp sampler3D uEngineLookTexture;
        uniform ivec3 uEngineLookDivisions;
        uniform int uEngineLookEncoding;
    """

    const val FUNCTIONS = """
        vec3 engRgbToHsv(vec3 rgb) {
            float maxV = max(rgb.r, max(rgb.g, rgb.b));
            float minV = min(rgb.r, min(rgb.g, rgb.b));
            float d = maxV - minV;
            float h = 0.0;
            if (d > 1e-6) {
                if (maxV == rgb.r) h = mod((rgb.g - rgb.b) / d, 6.0);
                else if (maxV == rgb.g) h = ((rgb.b - rgb.r) / d) + 2.0;
                else h = ((rgb.r - rgb.g) / d) + 4.0;
            }
            float s = maxV > 1e-6 ? d / maxV : 0.0;
            return vec3(h, s, maxV);
        }

        vec3 engHsvToRgb(vec3 hsv) {
            float h = mod(hsv.x, 6.0);
            float s = max(hsv.y, 0.0);
            float v = max(hsv.z, 0.0);
            float c = v * s;
            float x = c * (1.0 - abs(mod(h, 2.0) - 1.0));
            vec3 rgb;
            if (h < 1.0) rgb = vec3(c, x, 0.0);
            else if (h < 2.0) rgb = vec3(x, c, 0.0);
            else if (h < 3.0) rgb = vec3(0.0, c, x);
            else if (h < 4.0) rgb = vec3(0.0, x, c);
            else if (h < 5.0) rgb = vec3(x, 0.0, c);
            else rgb = vec3(c, 0.0, x);
            return rgb + vec3(v - c);
        }

        vec3 applyEngineDcpLookTable(vec3 linearRgb, float strength) {
            if (!uEngineLookEnabled || strength <= 0.001) return linearRgb;
            int hDiv = uEngineLookDivisions.x;
            int sDiv = uEngineLookDivisions.y;
            int vDiv = uEngineLookDivisions.z;
            if (hDiv <= 0 || sDiv <= 0 || vDiv <= 0) return linearRgb;

            vec3 safeRgb = max(linearRgb, vec3(0.0));
            vec3 hsv = engRgbToHsv(safeRgb);
            float vEnc = hsv.z;
            float vLut = clamp(hsv.z, 0.0, 1.0);
            if (uEngineLookEncoding == 1 && vDiv > 1) {
                vEnc = vEnc <= 0.0031308 ? vEnc * 12.92 : 1.055 * pow(max(vEnc, 1e-6), 1.0 / 2.4) - 0.055;
                vLut = clamp(vEnc, 0.0, 1.0);
            }

            float hScaled = hsv.x * (float(hDiv) / 6.0);
            float sScaled = clamp(hsv.y, 0.0, 1.0) * float(max(sDiv - 1, 0));
            float vScaled = vLut * float(max(vDiv - 1, 0));

            int h0 = int(floor(hScaled));
            int h1 = h0 + 1;
            if (h0 >= hDiv - 1) { h0 = hDiv - 1; h1 = 0; }
            int s0 = min(int(floor(sScaled)), max(sDiv - 2, 0));
            int s1 = min(s0 + 1, sDiv - 1);
            int v0 = min(int(floor(vScaled)), max(vDiv - 2, 0));
            int v1 = min(v0 + 1, vDiv - 1);

            float hf = hScaled - float(h0);
            float sf = sScaled - float(s0);
            float vf = vScaled - float(v0);

            vec3 p000 = texelFetch(uEngineLookTexture, ivec3(s0, h0, v0), 0).rgb;
            vec3 p001 = texelFetch(uEngineLookTexture, ivec3(s0, h1, v0), 0).rgb;
            vec3 p010 = texelFetch(uEngineLookTexture, ivec3(s1, h0, v0), 0).rgb;
            vec3 p011 = texelFetch(uEngineLookTexture, ivec3(s1, h1, v0), 0).rgb;
            vec3 v000 = p000, v001 = p001, v010 = p010, v011 = p011;
            if (vDiv > 1) {
                vec3 p100 = texelFetch(uEngineLookTexture, ivec3(s0, h0, v1), 0).rgb;
                vec3 p101 = texelFetch(uEngineLookTexture, ivec3(s0, h1, v1), 0).rgb;
                vec3 p110 = texelFetch(uEngineLookTexture, ivec3(s1, h0, v1), 0).rgb;
                vec3 p111 = texelFetch(uEngineLookTexture, ivec3(s1, h1, v1), 0).rgb;
                v000 = mix(v000, p100, vf);
                v001 = mix(v001, p101, vf);
                v010 = mix(v010, p110, vf);
                v011 = mix(v011, p111, vf);
            }
            vec3 modify = mix(mix(v000, v001, hf), mix(v010, v011, hf), sf);

            vec3 outHsv;
            outHsv.x = mod(hsv.x + (modify.x * 6.0 / 360.0), 6.0);
            outHsv.y = clamp(hsv.y * modify.y, 0.0, 1.0);
            float vOut = max(vEnc * modify.z, 0.0);
            if (uEngineLookEncoding == 1 && vDiv > 1) {
                vOut = vOut <= 0.04045 ? vOut / 12.92 : pow(max((vOut + 0.055) / 1.055, 1e-6), 2.4);
            }
            outHsv.z = vOut;
            return mix(linearRgb, engHsvToRgb(outHsv), clamp(strength, 0.0, 1.0));
        }
    """

    fun bind(program: Int, dcpTextures: DcpTextureResources, table: DcpHueSatMap?) {
        val valid = table?.takeIf { it.isValid }
        val textureId = valid?.let(dcpTextures::ensureLookTableTexture) ?: dcpTextures.ensureDummyTexture()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + TEXTURE_UNIT)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, textureId)
        GLES30.glUniform1i(GlUniformCache.loc(program, "uEngineLookTexture"), TEXTURE_UNIT)
        GLES30.glUniform1i(GlUniformCache.loc(program, "uEngineLookEnabled"), if (valid != null) 1 else 0)
        if (valid != null) {
            GLES30.glUniform3i(
                GlUniformCache.loc(program, "uEngineLookDivisions"),
                valid.hueDivisions,
                valid.satDivisions,
                valid.valueDivisions,
            )
            GLES30.glUniform1i(GlUniformCache.loc(program, "uEngineLookEncoding"), valid.encoding)
        } else {
            GLES30.glUniform3i(GlUniformCache.loc(program, "uEngineLookDivisions"), 1, 1, 1)
            GLES30.glUniform1i(GlUniformCache.loc(program, "uEngineLookEncoding"), 0)
        }
    }
}
