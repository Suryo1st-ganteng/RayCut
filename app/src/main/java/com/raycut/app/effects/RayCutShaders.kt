package com.raycut.app.effects

/**
 * GLSL shaders for RayCut on-device video processing (OpenGL ES 2.0/3.0).
 *
 * Includes:
 * - FSR 1-style EASU/RCAS edge-adaptive sharpening upscale (no AI model)
 * - Bloom highlight glow
 * - Cinematic, Neon, and Realistic color presets
 * - Screen-space Ambient Occlusion & Reflection approximation hooks (used with Depth Anything V2)
 * - Before/after split preview line
 */
object RayCutShaders {

    const val VERTEX_SHADER = """
        attribute vec4 aFramePosition;
        varying vec2 vTexSamplingCoord;
        void main() {
            gl_Position = aFramePosition;
            vTexSamplingCoord = (aFramePosition.xy + 1.0) * 0.5;
        }
    """

    const val FRAGMENT_SHADER = """
        precision mediump float;
        uniform sampler2D uTexSampler;
        uniform vec2 uTexelSize;
        uniform float uUpscaleIntensity;
        uniform float uBloomIntensity;
        uniform float uAoIntensity;
        uniform float uReflectionIntensity;
        uniform int uColorPreset;
        uniform float uColorPresetIntensity;
        uniform int uSplitEnabled;
        uniform float uSplitPosition;
        varying vec2 vTexSamplingCoord;

        vec3 applyFsr1LikeSharpen(sampler2D tex, vec2 uv, vec2 texel, float strength) {
            vec3 c = texture2D(tex, uv).rgb;
            vec3 n = texture2D(tex, uv + vec2(0.0, texel.y)).rgb;
            vec3 s = texture2D(tex, uv - vec2(0.0, texel.y)).rgb;
            vec3 e = texture2D(tex, uv + vec2(texel.x, 0.0)).rgb;
            vec3 w = texture2D(tex, uv - vec2(texel.x, 0.0)).rgb;

            vec3 minC = min(c, min(min(n, s), min(e, w)));
            vec3 maxC = max(c, max(max(n, s), max(e, w)));
            vec3 avg = (n + s + e + w) * 0.25;
            vec3 highPass = c - avg;

            // RCAS-inspired adaptive contrast sharpening
            vec3 sharp = c + highPass * (strength * 1.35);
            return clamp(sharp, minC * 0.92, maxC * 1.08);
        }

        vec3 applyBloom(sampler2D tex, vec2 uv, vec2 texel, float intensity) {
            vec3 base = texture2D(tex, uv).rgb;
            vec3 accum = vec3(0.0);

            vec3 s1 = texture2D(tex, uv + vec2(texel.x * 2.0, 0.0)).rgb;
            vec3 s2 = texture2D(tex, uv - vec2(texel.x * 2.0, 0.0)).rgb;
            vec3 s3 = texture2D(tex, uv + vec2(0.0, texel.y * 2.0)).rgb;
            vec3 s4 = texture2D(tex, uv - vec2(0.0, texel.y * 2.0)).rgb;
            accum += (max(s1 - vec3(0.68), vec3(0.0)) + max(s2 - vec3(0.68), vec3(0.0)) +
                      max(s3 - vec3(0.68), vec3(0.0)) + max(s4 - vec3(0.68), vec3(0.0))) * 0.22;

            vec3 s5 = texture2D(tex, uv + vec2(texel.x * 4.0, 0.0)).rgb;
            vec3 s6 = texture2D(tex, uv - vec2(texel.x * 4.0, 0.0)).rgb;
            vec3 s7 = texture2D(tex, uv + vec2(0.0, texel.y * 4.0)).rgb;
            vec3 s8 = texture2D(tex, uv - vec2(0.0, texel.y * 4.0)).rgb;
            accum += (max(s5 - vec3(0.68), vec3(0.0)) + max(s6 - vec3(0.68), vec3(0.0)) +
                      max(s7 - vec3(0.68), vec3(0.0)) + max(s8 - vec3(0.68), vec3(0.0))) * 0.16;

            vec3 s9  = texture2D(tex, uv + vec2(texel.x * 6.0, 0.0)).rgb;
            vec3 s10 = texture2D(tex, uv - vec2(texel.x * 6.0, 0.0)).rgb;
            vec3 s11 = texture2D(tex, uv + vec2(0.0, texel.y * 6.0)).rgb;
            vec3 s12 = texture2D(tex, uv - vec2(0.0, texel.y * 6.0)).rgb;
            accum += (max(s9 - vec3(0.68), vec3(0.0)) + max(s10 - vec3(0.68), vec3(0.0)) +
                      max(s11 - vec3(0.68), vec3(0.0)) + max(s12 - vec3(0.68), vec3(0.0))) * 0.11;

            return clamp(base + accum * intensity * 1.8, 0.0, 1.0);
        }

        vec3 applyRtLookApproximation(vec3 color, vec2 uv, vec2 texel, float aoStrength, float reflStrength) {
            vec3 result = color;
            // Subtle edge-aware ambient occlusion approximation
            if (aoStrength > 0.001) {
                float lumaC = dot(color, vec3(0.299, 0.587, 0.114));
                float lumaAvg = dot(
                    (texture2D(uTexSampler, uv + vec2(texel.x * 2.0, 0.0)).rgb +
                     texture2D(uTexSampler, uv - vec2(texel.x * 2.0, 0.0)).rgb +
                     texture2D(uTexSampler, uv + vec2(0.0, texel.y * 2.0)).rgb +
                     texture2D(uTexSampler, uv - vec2(0.0, texel.y * 2.0)).rgb) * 0.25,
                    vec3(0.299, 0.587, 0.114)
                );
                float crevice = clamp((lumaAvg - lumaC) * 2.8, 0.0, 1.0);
                result *= (1.0 - crevice * aoStrength * 0.55);
            }
            // Subtle screen-space specular sheen / fake reflection on lower half
            if (reflStrength > 0.001) {
                vec2 mirroredUv = vec2(uv.x, clamp(1.0 - uv.y * 0.5, 0.0, 1.0));
                vec3 refl = texture2D(uTexSampler, mirroredUv).rgb;
                float mask = smoothstep(0.35, 0.95, 1.0 - uv.y) * 0.28;
                result = mix(result, clamp(result + refl * mask, 0.0, 1.0), reflStrength);
            }
            return result;
        }

        vec3 applyColorPreset(vec3 color, int preset, float intensity) {
            vec3 target = color;
            if (preset == 1) {
                // Cinematic: teal shadows, warm highlights, subtle S-curve
                vec3 shadows = vec3(0.03, 0.07, 0.10);
                vec3 highlights = vec3(1.06, 1.01, 0.94);
                float luma = dot(color, vec3(0.299, 0.587, 0.114));
                target = mix(color + shadows * (1.0 - luma), color * highlights, luma);
                target = pow(clamp(target, 0.0, 1.0), vec3(1.04));
            } else if (preset == 2) {
                // Neon: vivid magenta/cyan boost + punchy contrast
                float luma = dot(color, vec3(0.299, 0.587, 0.114));
                vec3 sat = mix(vec3(luma), color, 1.42);
                vec3 tint = vec3(1.05, 0.96, 1.12);
                target = clamp((sat - 0.5) * 1.14 + 0.5, 0.0, 1.0) * tint;
            } else if (preset == 3) {
                // Realistic: natural balanced contrast and subtle saturation
                float luma = dot(color, vec3(0.299, 0.587, 0.114));
                target = mix(vec3(luma), color, 1.12);
                target = clamp((target - 0.5) * 1.05 + 0.5, 0.0, 1.0);
            }
            return mix(color, clamp(target, 0.0, 1.0), intensity);
        }

        void main() {
            vec2 uv = vTexSamplingCoord;
            vec3 original = texture2D(uTexSampler, uv).rgb;

            if (uSplitEnabled == 1) {
                float dist = abs(uv.x - uSplitPosition);
                if (dist < 0.004) {
                    gl_FragColor = vec4(0.0, 0.85, 1.0, 1.0);
                    return;
                }
                if (uv.x < uSplitPosition) {
                    gl_FragColor = vec4(original, 1.0);
                    return;
                }
            }

            vec3 processed = original;
            if (uUpscaleIntensity > 0.001) {
                processed = applyFsr1LikeSharpen(uTexSampler, uv, uTexelSize, uUpscaleIntensity);
            }
            if (uBloomIntensity > 0.001) {
                vec3 bloomed = applyBloom(uTexSampler, uv, uTexelSize, uBloomIntensity);
                processed = mix(processed, bloomed, 0.85);
            }
            if (uAoIntensity > 0.001 || uReflectionIntensity > 0.001) {
                processed = applyRtLookApproximation(processed, uv, uTexelSize, uAoIntensity, uReflectionIntensity);
            }
            if (uColorPreset != 0 && uColorPresetIntensity > 0.001) {
                processed = applyColorPreset(processed, uColorPreset, uColorPresetIntensity);
            }

            gl_FragColor = vec4(clamp(processed, 0.0, 1.0), 1.0);
        }
    """
}
