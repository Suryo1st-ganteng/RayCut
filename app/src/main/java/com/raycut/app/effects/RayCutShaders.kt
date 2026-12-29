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
        uniform float uMsaaIntensity;
        uniform int uSplitEnabled;
        uniform float uSplitPosition;
        uniform float uRealIntensity;
        uniform float uRealFog;
        uniform float uRealBgBlur;
        uniform float uRealFilmic;
        uniform float uRealGrain;
        uniform float uRealVignette;
        uniform float uRealMotionBlur;
        uniform int uHudExcludeEnabled;
        uniform float uHudTop;
        uniform float uHudBottom;
        varying vec2 vTexSamplingCoord;

        vec3 applyMsaa4x4(sampler2D tex, vec2 uv, vec2 texel, float strength) {
            vec3 c = texture2D(tex, uv).rgb;
            vec3 sum = vec3(0.0);
            float totalW = 0.0;
            float lumaC = dot(c, vec3(0.299, 0.587, 0.114));

            // Unrolled 4x4 sub-pixel kernel (edge-aware smoothing for jagged edges & particles)
            vec2 o0  = vec2(-1.5, -1.5) * texel;
            vec2 o1  = vec2(-0.5, -1.5) * texel;
            vec2 o2  = vec2( 0.5, -1.5) * texel;
            vec2 o3  = vec2( 1.5, -1.5) * texel;
            vec2 o4  = vec2(-1.5, -0.5) * texel;
            vec2 o5  = vec2(-0.5, -0.5) * texel;
            vec2 o6  = vec2( 0.5, -0.5) * texel;
            vec2 o7  = vec2( 1.5, -0.5) * texel;
            vec2 o8  = vec2(-1.5,  0.5) * texel;
            vec2 o9  = vec2(-0.5,  0.5) * texel;
            vec2 o10 = vec2( 0.5,  0.5) * texel;
            vec2 o11 = vec2( 1.5,  0.5) * texel;
            vec2 o12 = vec2(-1.5,  1.5) * texel;
            vec2 o13 = vec2(-0.5,  1.5) * texel;
            vec2 o14 = vec2( 0.5,  1.5) * texel;
            vec2 o15 = vec2( 1.5,  1.5) * texel;

            vec3 s0  = texture2D(tex, uv + o0).rgb;  float w0  = exp(-abs(dot(s0,  vec3(0.299,0.587,0.114)) - lumaC) * 7.0) * 0.5;
            vec3 s1  = texture2D(tex, uv + o1).rgb;  float w1  = exp(-abs(dot(s1,  vec3(0.299,0.587,0.114)) - lumaC) * 7.0) * 0.75;
            vec3 s2  = texture2D(tex, uv + o2).rgb;  float w2  = exp(-abs(dot(s2,  vec3(0.299,0.587,0.114)) - lumaC) * 7.0) * 0.75;
            vec3 s3  = texture2D(tex, uv + o3).rgb;  float w3  = exp(-abs(dot(s3,  vec3(0.299,0.587,0.114)) - lumaC) * 7.0) * 0.5;
            vec3 s4  = texture2D(tex, uv + o4).rgb;  float w4  = exp(-abs(dot(s4,  vec3(0.299,0.587,0.114)) - lumaC) * 7.0) * 0.75;
            vec3 s5  = texture2D(tex, uv + o5).rgb;  float w5  = exp(-abs(dot(s5,  vec3(0.299,0.587,0.114)) - lumaC) * 7.0) * 1.25;
            vec3 s6  = texture2D(tex, uv + o6).rgb;  float w6  = exp(-abs(dot(s6,  vec3(0.299,0.587,0.114)) - lumaC) * 7.0) * 1.25;
            vec3 s7  = texture2D(tex, uv + o7).rgb;  float w7  = exp(-abs(dot(s7,  vec3(0.299,0.587,0.114)) - lumaC) * 7.0) * 0.75;
            vec3 s8  = texture2D(tex, uv + o8).rgb;  float w8  = exp(-abs(dot(s8,  vec3(0.299,0.587,0.114)) - lumaC) * 7.0) * 0.75;
            vec3 s9  = texture2D(tex, uv + o9).rgb;  float w9  = exp(-abs(dot(s9,  vec3(0.299,0.587,0.114)) - lumaC) * 7.0) * 1.25;
            vec3 s10 = texture2D(tex, uv + o10).rgb; float w10 = exp(-abs(dot(s10, vec3(0.299,0.587,0.114)) - lumaC) * 7.0) * 1.25;
            vec3 s11 = texture2D(tex, uv + o11).rgb; float w11 = exp(-abs(dot(s11, vec3(0.299,0.587,0.114)) - lumaC) * 7.0) * 0.75;
            vec3 s12 = texture2D(tex, uv + o12).rgb; float w12 = exp(-abs(dot(s12, vec3(0.299,0.587,0.114)) - lumaC) * 7.0) * 0.5;
            vec3 s13 = texture2D(tex, uv + o13).rgb; float w13 = exp(-abs(dot(s13, vec3(0.299,0.587,0.114)) - lumaC) * 7.0) * 0.75;
            vec3 s14 = texture2D(tex, uv + o14).rgb; float w14 = exp(-abs(dot(s14, vec3(0.299,0.587,0.114)) - lumaC) * 7.0) * 0.75;
            vec3 s15 = texture2D(tex, uv + o15).rgb; float w15 = exp(-abs(dot(s15, vec3(0.299,0.587,0.114)) - lumaC) * 7.0) * 0.5;

            sum = s0*w0 + s1*w1 + s2*w2 + s3*w3 +
                  s4*w4 + s5*w5 + s6*w6 + s7*w7 +
                  s8*w8 + s9*w9 + s10*w10 + s11*w11 +
                  s12*w12 + s13*w13 + s14*w14 + s15*w15;
            totalW = w0 + w1 + w2 + w3 + w4 + w5 + w6 + w7 +
                     w8 + w9 + w10 + w11 + w12 + w13 + w14 + w15;

            vec3 smoothed = sum / max(totalW, 0.001);
            return mix(c, smoothed, clamp(strength, 0.0, 1.0));
        }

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

            // Strong RCAS-inspired adaptive contrast sharpening + micro-clarity
            vec3 sharp = c + highPass * (strength * 2.8);
            vec3 clampedSharp = clamp(sharp, minC * 0.80, maxC * 1.20);
            float luma = dot(clampedSharp, vec3(0.299, 0.587, 0.114));
            vec3 microContrast = (clampedSharp - 0.5) * (1.0 + strength * 0.18) + 0.5;
            vec3 vivid = mix(vec3(luma), microContrast, 1.0 + strength * 0.16);
            return clamp(vivid, 0.0, 1.0);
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

        vec3 applyRealisticPreset(vec3 color, sampler2D tex, vec2 uv, vec2 texel) {
            float k = clamp(uRealIntensity, 0.0, 1.0);
            bool inHud = (uHudExcludeEnabled == 1) && (uv.y <= uHudTop || uv.y >= (1.0 - uHudBottom));
            vec3 outC = color;

            // Light background blur (skipped on marked HUD area)
            if (!inHud && uRealBgBlur > 0.001) {
                vec3 blur = (
                    texture2D(tex, uv + vec2(texel.x * 2.5, 0.0)).rgb +
                    texture2D(tex, uv - vec2(texel.x * 2.5, 0.0)).rgb +
                    texture2D(tex, uv + vec2(0.0, texel.y * 2.5)).rgb +
                    texture2D(tex, uv - vec2(0.0, texel.y * 2.5)).rgb
                ) * 0.25;
                float edgeMask = smoothstep(0.18, 0.72, distance(uv, vec2(0.5, 0.55)));
                outC = mix(outC, blur, edgeMask * uRealBgBlur * k * 0.65);
            }

            // Light horizontal motion blur (skipped on HUD)
            if (!inHud && uRealMotionBlur > 0.001) {
                vec3 mb = (
                    texture2D(tex, uv + vec2(texel.x * 3.0, 0.0)).rgb +
                    texture2D(tex, uv - vec2(texel.x * 3.0, 0.0)).rgb +
                    outC
                ) / 3.0;
                outC = mix(outC, mb, uRealMotionBlur * k * 0.45);
            }

            // Distance fog (subtle atmospheric haze toward top horizon)
            if (uRealFog > 0.001) {
                float fogMask = smoothstep(0.35, 0.98, uv.y) * 0.28 * uRealFog * k;
                vec3 fogColor = vec3(0.62, 0.68, 0.76);
                outC = mix(outC, fogColor, fogMask);
            }

            // Filmic tone mapping (ACES-inspired curve)
            if (uRealFilmic > 0.001) {
                vec3 x = max(outC, vec3(0.0));
                vec3 aces = clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
                outC = mix(outC, aces, uRealFilmic * k * 0.85);
            }

            // Film grain
            if (uRealGrain > 0.001) {
                float n = fract(sin(dot(uv * 512.0, vec2(12.9898, 78.233))) * 43758.5453) - 0.5;
                outC = clamp(outC + vec3(n * 0.06 * uRealGrain * k), 0.0, 1.0);
            }

            // Vignette
            if (uRealVignette > 0.001) {
                float d = distance(uv, vec2(0.5, 0.5));
                float vig = smoothstep(0.38, 0.88, d);
                outC *= (1.0 - vig * 0.42 * uRealVignette * k);
            }

            return clamp(outC, 0.0, 1.0);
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
            if (uMsaaIntensity > 0.001) {
                processed = applyMsaa4x4(uTexSampler, uv, uTexelSize, uMsaaIntensity);
            }
            if (uUpscaleIntensity > 0.001) {
                vec3 sharp = applyFsr1LikeSharpen(uTexSampler, uv, uTexelSize, uUpscaleIntensity);
                processed = (uMsaaIntensity > 0.001) ? mix(processed, sharp, 0.65) : sharp;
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
            if (uRealIntensity > 0.001) {
                processed = applyRealisticPreset(processed, uTexSampler, uv, uTexelSize);
            }

            gl_FragColor = vec4(clamp(processed, 0.0, 1.0), 1.0);
        }
    """
}
