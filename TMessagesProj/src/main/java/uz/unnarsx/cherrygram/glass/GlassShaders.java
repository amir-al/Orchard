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

    // Original v0.1 reference, retained unchanged.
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
    // Adapted from Prismal fragment_shader.glsl at 93544d3; MIT notice above.
    static final String ADVANCED = """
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
            uniform float uQuality;
            uniform vec4 uMaterial; // refraction, blur, dispersion, lighting
            uniform vec2 uStyle; // tint, selection
            varying mediump vec2 vUv;
            
            float sdRoundedRectRealistic(vec2 coord, vec2 halfSize, float radius) {
                vec2 cornerCoord = abs(coord) - (halfSize - vec2(radius));
                float outside = length(max(cornerCoord, 0.0)) - radius;
                float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);
                return outside + inside;
            }
            
            vec2 gradSdRoundedRectRealistic(vec2 coord, vec2 halfSize, float radius) {
                vec2 cornerCoord = abs(coord) - (halfSize - vec2(radius));
                if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {
                    vec2 m = max(cornerCoord, 0.0);
                    float len = length(m);
                    if (len < 1e-5) return vec2(0.0);
                    return sign(coord) * (m / len);
                } else {
                    float gradX = step(cornerCoord.y, cornerCoord.x);
                    return sign(coord) * vec2(gradX, 1.0 - gradX);
                }
            }
            
            float circleMapRealistic(float x) {
                x = clamp(x, 0.0, 1.0);
                return 1.0 - sqrt(max(0.0, 1.0 - x * x));
            }
            
            vec3 applyVibrancy(vec3 rgb, float sat) {
                if (sat <= 1.001) return rgb;
                float L = dot(rgb, vec3(0.213, 0.715, 0.072));
                return clamp(mix(vec3(L), rgb, sat), 0.0, 1.0);
            }
            
            vec3 backdrop(vec2 uv) {
                vec2 inset = 0.5 / uInputSize;
                return texture2D(uBackdrop, (uTransform * vec4(clamp(uv, inset, 1.0-inset),0.0,1.0)).xy).rgb;
            }
            vec3 filtered(vec2 uv, vec2 tap) {
                vec3 rgb = backdrop(uv);
                if (uMaterial.y > 0.01) {
                    rgb = rgb * 0.40 + (backdrop(uv+vec2(tap.x,0.0)) + backdrop(uv-vec2(tap.x,0.0))
                                     + backdrop(uv+vec2(0.0,tap.y)) + backdrop(uv-vec2(0.0,tap.y))) * 0.15;
                }
                return rgb;
            }
            void main() {
                // All lengths normalized to the shorter display axis to avoid mediump overflow.
                float unit = max(1.0, min(uSize.x,uSize.y));
                vec2 scale = uSize / unit;
                vec2 halfSize = vec2(scale.x * 0.44, min(scale.x * 0.085, scale.y * 0.10));
                float radius = halfSize.y;
                vec2 p = (vUv - vec2(0.5, 0.20)) * scale;
                float d = sdRoundedRectRealistic(p,halfSize,radius);
                float aa = 1.5 / unit;
                vec3 original = backdrop(vUv);
                if (uEnabled < 0.5 || d > aa) {
                    gl_FragColor = vec4(original,1.0);
                    return;
                }
                float edge = max(-d,0.0);
                float band = max(aa,radius * 0.70);
                vec2 outward = gradSdRoundedRectRealistic(p,halfSize,radius);
                float deep = clamp(edge/band,0.0,1.0);
                float grazing = 1.0-deep;
                // Prismal circular lens profile and reduced-cost meniscus normal.
                float menCirc = sqrt(max(0.0,1.0-deep*deep));
                vec3 N = normalize(vec3(-outward*menCirc*0.95,0.26+0.74*deep));
                vec3 V = vec3(0.0,0.0,1.0);
                float cosVN = clamp(dot(N,V),0.0,1.0);
                float r0 = 0.04;
                float F = r0+(1.0-r0)*pow(1.0-cosVN,5.0);
                float lens = circleMapRealistic(grazing);
                // Soften the steep boundary of the circular profile, avoid v0.1 overstretch.
                lens = mix(lens,grazing*grazing,0.65);
                vec3 ray = refract(-V,N,1.0/1.5);
                vec2 offset = (-outward*lens*0.40 + ray.xy*grazing*0.12)*radius*uMaterial.x/scale;
                vec2 uv = vUv+offset;
                vec2 tap = (uMaterial.y * 2.4)/uInputSize;
                vec3 color = filtered(uv,tap);
                // Prismal RGB dispersion: edge-only and disabled in performance tier.
                if (uQuality > 1.5 && uMaterial.z > 0.01 && grazing > 0.08) {
                    vec2 shift = outward * radius * 0.055 * uMaterial.z * grazing / scale;
                    color.r = mix(color.r,backdrop(uv+shift).r,0.75);
                    color.b = mix(color.b,backdrop(uv-shift).b,0.75);
                }
                color = applyVibrancy(color,1.10);
                // Prismal-inspired secondary reflection and dual specular lobes.
                if (uQuality > 2.5) {
                    vec2 reflDelta = outward * radius * 0.25 * (0.25+F) / scale;
                    color = mix(color,backdrop(uv+reflDelta),min(0.22,F*grazing*0.36));
                }
                vec2 lightDir = normalize(vec2(-0.65,0.76));
                vec3 Lp = normalize(vec3(lightDir,1.45));
                vec3 Ls = normalize(vec3(-lightDir*0.62+vec2(0.41,0.33),0.74));
                vec3 Hp = normalize(Lp+V);
                vec3 Hs = normalize(Ls+V);
                float specP = pow(max(dot(N,Hp),0.0),24.0);
                float specS = pow(max(dot(N,Hs),0.0),16.0)*0.48;
                float rim = 1.0-smoothstep(0.0,max(aa*1.6,radius*0.065),edge);
                float edgeLight = dot(outward,lightDir);
                float lit = pow(max(edgeLight,0.0),3.6)*rim;
                float opposite = pow(max(-edgeLight,0.0),3.6)*rim*(0.7+0.3*F);
                color = mix(color,vec3(0.92,0.97,1.0),uStyle.x*0.35+F*0.07);
                color *= 1.0-0.09*grazing*(1.0-max(edgeLight,0.0));
                color += vec3(0.98,0.992,1.0)*uMaterial.w*(0.22*lit+0.15*opposite+0.045*(specP+specS)*grazing);
                // Nested selected-tab lens; geometry changes only on explicit interaction.
                float cell = halfSize.x * 0.48;
                vec2 selected = p-vec2((uStyle.y-1.5)*cell,0.0);
                float selection = sdRoundedRectRealistic(selected,vec2(cell*0.47,radius*0.82),radius*0.78);
                float selectedMask = 1.0-smoothstep(-aa,aa,selection);
                float selectedRim = selectedMask*(1.0-smoothstep(0.0,aa*2.0,max(-selection,0.0)));
                color = mix(color,vec3(0.95,0.98,1.0),selectedMask*0.17);
                color += selectedRim*0.14;
                float coverage = 1.0-smoothstep(-aa,aa,d);
                gl_FragColor = vec4(mix(original,clamp(color,0.0,1.0),coverage),1.0);
            }
            """;
}
