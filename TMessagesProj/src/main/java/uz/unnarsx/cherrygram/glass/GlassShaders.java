/* Orchard Messenger experimental graphics code. GPL-3.0-or-later. */
package uz.unnarsx.cherrygram.glass;

/**
 * Reduced-cost GLES 2 lens. The rounded-rectangle SDF, analytic gradient and
 * circular lens profile are adapted from Prismal by Saurav Sajeev (MIT).
 * See third_party/Prismal/LICENSE and docs/ORCHARD_GLASS.md for provenance.
 */
/*
 * MIT License
 * 
 * Copyright (c) 2025 Saurav Sajeev
 * 
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 * 
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 * 
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 * 
 */
final class GlassShaders {
    private GlassShaders() {}
    static final String VERTEX = """
            attribute vec2 aPosition;
            varying mediump vec2 vUv;
            void main() {
                vUv = aPosition * 0.5 + 0.5;
                gl_Position = vec4(aPosition, 0.0, 1.0);
            }
            """;

    static final String FRAGMENT = """
            #extension GL_OES_EGL_image_external : require
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif
            uniform samplerExternalOES uBackdrop;
            uniform mat4 uTransform;
            uniform vec2 uSize;
            uniform vec2 uInputSize;
            uniform float uEnabled;
            varying mediump vec2 vUv;

            float sdRoundedRect(vec2 coord, vec2 halfSize, float radius) {
                vec2 q = abs(coord) - (halfSize - vec2(radius));
                return length(max(q, 0.0)) - radius + min(max(q.x, q.y), 0.0);
            }
            vec2 gradRoundedRect(vec2 coord, vec2 halfSize, float radius) {
                vec2 q = abs(coord) - (halfSize - vec2(radius));
                if (q.x >= 0.0 || q.y >= 0.0) {
                    vec2 m = max(q, 0.0);
                    float len = length(m);
                    if (len < 0.0001) return vec2(0.0);
                    return sign(coord) * m / len;
                }
                float gx = step(q.y, q.x);
                return sign(coord) * vec2(gx, 1.0 - gx);
            }
            float circleProfile(float x) {
                x = clamp(x, 0.0, 1.0);
                return 1.0 - sqrt(max(0.0, 1.0 - x * x));
            }
            vec3 backdrop(vec2 uv) {
                vec2 inset = 0.5 / uInputSize;
                vec2 safeUv = clamp(uv, inset, 1.0 - inset);
                return texture2D(uBackdrop, (uTransform * vec4(safeUv, 0.0, 1.0)).xy).rgb;
            }
            void main() {
                vec2 p = (vUv - vec2(0.5, 0.28)) * uSize;
                vec2 halfSize = vec2(uSize.x * 0.43, min(uSize.x * 0.105, uSize.y * 0.13));
                float radius = halfSize.y;
                float d = sdRoundedRect(p, halfSize, radius);
                if (uEnabled < 0.5 || d > 1.0) {
                    gl_FragColor = vec4(backdrop(vUv), 1.0);
                    return;
                }
                float edge = max(-d, 0.0);
                float band = max(2.0, radius * 0.55);
                vec2 direction = gradRoundedRect(p, halfSize, radius);
                float profile = circleProfile(1.0 - clamp(edge / band, 0.0, 1.0));
                vec2 uv = vUv - direction * profile * radius * 0.85 / uSize;
                // Five taps, confined to the lens. Avoid RGB dispersion in this tier.
                vec2 tap = 1.6 / uInputSize;
                vec3 rgb = backdrop(uv) * 0.40;
                rgb += backdrop(uv + vec2(tap.x, 0.0)) * 0.15;
                rgb += backdrop(uv - vec2(tap.x, 0.0)) * 0.15;
                rgb += backdrop(uv + vec2(0.0, tap.y)) * 0.15;
                rgb += backdrop(uv - vec2(0.0, tap.y)) * 0.15;
                float grazing = 1.0 - clamp(edge / band, 0.0, 1.0);
                float f = grazing * grazing;
                float fresnel = 0.04 + 0.96 * f * f * grazing;
                float light = 0.5 + 0.5 * dot(direction, vec2(-0.6, 0.8));
                float rim = 1.0 - smoothstep(0.0, max(1.0, radius * 0.075), edge);
                rgb = mix(rgb, vec3(0.92, 0.97, 1.0), 0.13 + fresnel * 0.12);
                rgb = mix(rgb, vec3(1.0), rim * (0.18 + 0.48 * light));
                float coverage = 1.0 - smoothstep(-1.0, 1.0, d);
                gl_FragColor = vec4(mix(backdrop(vUv), rgb, coverage), 1.0);
            }
            """;
}
