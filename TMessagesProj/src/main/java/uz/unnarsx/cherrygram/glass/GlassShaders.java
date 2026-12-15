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
/*
 * Portions adapted from QWEA0/Liquid-Glass-Android (MIT):
 * MIT License
 * 
 * Copyright (c) 2025-2026 pandadog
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
 * Portions adapted from Kyant Backdrop, Copyright 2025 Kyant.
 * Licensed under Apache License, Version 2.0 (https://www.apache.org/licenses/LICENSE-2.0).
 * Modified for GLSL ES 1.00 and Orchard; see third_party/Kyant/LICENSE.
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
            uniform vec4 uOptics; // bevel, spectral, adaptive tint, nested lens
            uniform vec4 uInteraction; // reflection, rim enhancement, press, light angle
            uniform vec4 uCinema; // gaussian blend, fusion, caustic, separation
            uniform sampler2D uBlurred;
            uniform vec3 uLive; // enabled, actual tab center (UV), actual tab width (UV)
            uniform vec4 uRegion; // region origin and extent in full captured backdrop (GL UV)
            uniform float uCorner; // fraction of maximum rounded corner radius
            uniform float uSurface; // multi-surface transmission and interactive optics
            uniform vec4 uCompound; // enabled, left and right width fractions, gap fraction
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
            
            vec2 backdropUV(vec2 uv) {
                vec2 inset = 0.5 / uInputSize * uRegion.zw;
                return clamp(uRegion.xy + uv*uRegion.zw,inset,vec2(1.0)-inset);
            }
            vec3 backdrop(vec2 uv) {
                return texture2D(uBackdrop, (uTransform * vec4(backdropUV(uv),0.0,1.0)).xy).rgb;
            }
            vec3 filtered(vec2 uv, vec2 tap) {
                vec3 rgb = backdrop(uv);
                if (uCinema.x > 0.001) {
                    return mix(rgb,texture2D(uBlurred,backdropUV(uv)).rgb,uCinema.x);
                }
                if (uMaterial.y > 0.01) {
                    rgb = rgb * 0.40 + (backdrop(uv+vec2(tap.x,0.0)) + backdrop(uv-vec2(tap.x,0.0))
                                     + backdrop(uv+vec2(0.0,tap.y)) + backdrop(uv-vec2(0.0,tap.y))) * 0.15;
                }
                return rgb;
            }
            // QWEA0 GlassLensRenderer: normalized inverse-power bevel profile, GLSL port.
            float bevelSlope(float t) {
                float falloff = 1.5;
                float gB = pow(5.0, -falloff);
                return (pow(1.0 + 4.0*t, -falloff) - gB) / (1.0-gB);
            }
            // Kyant Backdrop seven-band dispersion weights, normalized per channel.
            // AGSL content.eval becomes backdrop(); bounded displacement in UV.
            vec3 spectral(vec2 uv, vec2 delta) {
                vec3 r = backdrop(uv+delta);
                vec3 o = backdrop(uv+delta*(2.0/3.0));
                vec3 y = backdrop(uv+delta*(1.0/3.0));
                vec3 g = backdrop(uv);
                vec3 c = backdrop(uv-delta*(1.0/3.0));
                vec3 b = backdrop(uv-delta*(2.0/3.0));
                vec3 p = backdrop(uv-delta);
                return vec3((r.r+o.r+y.r+p.r*0.5)/3.5,
                            (o.g*0.5+y.g+g.g+c.g)/3.5,
                            (c.b+b.b+p.b)/3.0);
            }
            // QWEA0 GlassLensRenderer.kt, MIT: polynomial smooth minimum.
            float sminPoly(float a,float b,float k) {
                float h=clamp(0.5+0.5*(b-a)/k,0.0,1.0);
                return mix(b,a,h)-k*h*(1.0-h);
            }
            float fusedDistance(vec2 p,vec2 halfSize,float radius) {
                if(uCompound.x>0.5) {
                    // Real composer geometry, using QWEA0's previously ported smooth minimum.
                    float full=halfSize.x*2.0;
                    float lw=full*uCompound.y, rw=full*uCompound.z, gap=full*uCompound.w;
                    float mw=max(0.001,full-lw-rw-2.0*gap);
                    float lr=min(radius,lw*0.5),rr=min(radius,rw*0.5),mr=min(radius,mw*0.5);
                    float a=sdRoundedRectRealistic(p-vec2(-halfSize.x+lw*0.5,0.0),vec2(lw*0.5,halfSize.y),lr);
                    float b=sdRoundedRectRealistic(p-vec2((lw-rw)*0.5,0.0),vec2(mw*0.5,halfSize.y),mr);
                    float c=sdRoundedRectRealistic(p-vec2(halfSize.x-rw*0.5,0.0),vec2(rw*0.5,halfSize.y),rr);
                    float k=max(0.0001,radius*(0.66+0.28*uInteraction.z));
                    return sminPoly(sminPoly(a,b,k),c,k);
                }
                float d=sdRoundedRectRealistic(p,halfSize,radius);
                if(uCinema.y>0.5) {
                    vec2 orb=vec2((uStyle.y-1.5)*halfSize.x*0.5,radius*(1.12+uCinema.w*1.15));
                    float orbR=radius*(0.62+uInteraction.z*0.08);
                    d=sminPoly(d,length(p-orb)-orbR,max(radius*0.54,0.0001));
                }
                return d;
            }
            void main() {
                // All lengths normalized to the shorter display axis to avoid mediump overflow.
                float unit = max(1.0, min(uSize.x,uSize.y));
                vec2 scale = uSize / unit;
                vec2 halfSize = vec2(scale.x * 0.44, min(scale.x * 0.085, scale.y * 0.10));
                float radius = halfSize.y;
                vec2 p = (vUv - vec2(0.5, 0.20)) * scale;
                if (uLive.x > 0.5) {
                    halfSize = scale * 0.5 - vec2(1.0/unit);
                    radius = min(halfSize.x,halfSize.y)*clamp(uCorner,0.12,1.0);
                    p = (vUv-vec2(0.5))*scale;
                }
                float d = fusedDistance(p,halfSize,radius);
                float aa = 1.5 / unit;
                vec3 original = backdrop(vUv);
                if (uEnabled < 0.5 || d > aa) {
                    // Shallow contact shadow outside the pill, without another pass.
                    float shadow = uEnabled * uInteraction.y * (1.0-smoothstep(aa, radius*0.24+aa,max(d,aa))) * 0.16;
                    gl_FragColor = uLive.x>0.5 ? vec4(0.0) : vec4(original*(1.0-shadow),1.0);
                    return;
                }
                float edge = max(-d,0.0);
                float band = max(aa,radius * mix(0.35,0.95,uOptics.x));
                vec2 outward = gradSdRoundedRectRealistic(p,halfSize,radius);
                // Evaluate the merged field gradient only close to the secondary lens.
                if ((uCinema.y>0.5 && p.y>radius*0.30) || (uCompound.x>0.5 && d>-radius*0.94)) {
                    vec2 e=vec2(max(aa*0.75,0.0001),0.0);
                    vec2 n=vec2(fusedDistance(p+e.xy,halfSize,radius)-fusedDistance(p-e.xy,halfSize,radius),
                                fusedDistance(p+e.yx,halfSize,radius)-fusedDistance(p-e.yx,halfSize,radius));
                    if(length(n)>0.0001) outward=normalize(n);
                }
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
                // Mix Prismal's softened profile with QWEA0's inverse-power bevel.
                float slope = mix(lens,bevelSlope(deep),0.60);
                vec2 offset = (-outward*slope*0.29 + ray.xy*grazing*0.08)*radius*uMaterial.x/scale;
                // Bounded magnification inspired by QWEA0's no-fold refraction approach.
                // Keep the new surface-specific profile inside its physical bevel.
                if(uSurface>0.5) {
                    offset *= 1.0+0.22*uInteraction.z;
                    vec2 px=offset*scale;
                    float maxDisplacement=max(aa,band*0.52);
                    offset=px*min(1.0,maxDisplacement/max(length(px),0.00001))/scale;
                }
                vec2 uv = vUv+offset;
                vec2 tap = (uMaterial.y * 2.4)/uInputSize;
                vec3 color = filtered(uv,tap);
                // Prismal RGB dispersion: edge-only and disabled in performance tier.
                if (uQuality > 1.5 && uMaterial.z > 0.01 && grazing > 0.08) {
                    vec2 shift = outward * radius * 0.045 * uMaterial.z * grazing*grazing / scale;
                    if (uQuality > 2.5 && uOptics.y > 0.5) {
                        color = mix(color,spectral(uv,shift),0.72);
                    } else {
                        color.r = mix(color.r,backdrop(uv+shift).r,0.65);
                        color.b = mix(color.b,backdrop(uv-shift).b,0.65);
                    }
                }
                color = applyVibrancy(color,1.10);
                // Prismal-inspired secondary reflection and dual specular lobes.
                if (uQuality > 2.5 && uInteraction.x > 0.5) {
                    vec2 reflDelta = outward * radius * 0.25 * (0.25+F) / scale;
                    color = mix(color,backdrop(uv+reflDelta),min(0.22,F*grazing*0.36));
                }
                vec2 lightDir = vec2(cos(uInteraction.w),sin(uInteraction.w));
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
                // QWEA0 adaptive transmission tint: local luminance, not a global switch.
                if (uOptics.z > 0.5) {
                    float lumT = dot(color,vec3(0.2126,0.7152,0.0722));
                    float e = smoothstep(0.35,0.75,lumT);
                    color = mix(color,vec3(1.0-e),(0.14+0.08*e)*uStyle.x);
                } else {
                    color = mix(color,vec3(0.92,0.97,1.0),uStyle.x*0.35);
                }
                color = mix(color,vec3(0.95,0.98,1.0),F*0.07);
                color *= 1.0-0.09*grazing*(1.0-max(edgeLight,0.0));
                color += vec3(0.98,0.992,1.0)*uMaterial.w*(0.22*lit+0.15*opposite+0.045*(specP+specS)*grazing);
                // QWEA0 symmetric narrow angular lobes and inward glow.
                if (uInteraction.y > 0.5) {
                    float facing = dot(outward,-lightDir);
                    float lobeF = pow(max(facing,0.0),4.5);
                    float lobeB = pow(max(-facing,0.0),4.5);
                    float hair = clamp(1.0-abs(d+aa)/max(aa*1.6,0.0001),0.0,1.0);
                    float glow = smoothstep(aa,aa*2.0,edge)*pow(clamp(1.0-(edge-aa*2.0)/max(radius*0.17,aa),0.0,1.0),1.5);
                    color += vec3((hair*0.42*(lobeF+lobeB)+glow*0.11*lobeF)*uMaterial.w);
                }
                // Prismal directional caustic approximation and transmitted light, not ray tracing.
                if (uCinema.z>0.001) {
                    float causticDot=dot(normalize(vec3(-outward*menCirc,0.45)),Lp);
                    float caustic=pow(max(causticDot,0.0),7.0)*uCinema.z*grazing;
                    color+=caustic*vec3(1.0,0.96,0.90)*0.20;
                }
                // Higher-order directional rim, clear central transmission and a touch-responsive highlight.
                if(uSurface>0.5) {
                    float fine=1.0-smoothstep(aa*0.35,aa*1.35,edge);
                    float broad=exp(-edge/max(aa,radius*0.20))*grazing;
                    float glint=pow(max(0.0,dot(outward,lightDir)),9.0);
                    float under=pow(max(0.0,dot(outward,-lightDir)),5.0);
                    color+=vec3(1.0,0.99,0.96)*(fine*(0.15+0.32*glint)+broad*0.09*under)*uMaterial.w;
                    color*=1.0-0.045*broad*(1.0-glint);
                    color=mix(color,vec3(0.96,0.985,1.0),uInteraction.z*0.06*grazing);
                }
                // Independent refracting inner selection, with bounded press deformation.
                float cell = halfSize.x * 0.5;
                vec2 selected = p-vec2((uStyle.y-1.5)*cell,0.0);
                float sr = radius*0.77*(1.0+0.07*uInteraction.z);
                vec2 ss = vec2(cell*0.46*(1.0+0.07*uInteraction.z),sr);
                if(uLive.x>0.5) {
                    selected=p-vec2((uLive.y-0.5)*scale.x,0.0);
                    ss.x=max(aa,uLive.z*scale.x*0.5-aa*2.0);
                }
                float selection = sdRoundedRectRealistic(selected,ss,min(sr,ss.x));
                float selectedMask = 1.0-smoothstep(-aa,aa,selection);
                if (selectedMask > 0.001 && (uLive.x<0.5 || uLive.z>0.001)) {
                    float se = max(-selection,0.0);
                    float sg = 1.0-clamp(se/max(sr*0.72,aa),0.0,1.0);
                    vec2 sn = gradSdRoundedRectRealistic(selected,ss,min(sr,ss.x));
                    if (uOptics.w > 0.5) {
                        vec2 innerUv = uv-sn*sg*sg*sr*0.22*uMaterial.x/scale;
                        color = mix(color,filtered(innerUv,tap*0.7),selectedMask*0.68);
                    }
                    float selectedRim = selectedMask*(1.0-smoothstep(0.0,aa*2.0,se));
                    float innerLight = 0.35+0.65*abs(dot(sn,lightDir));
                    color = mix(color,vec3(0.95,0.98,1.0),selectedMask*0.13);
                    color += selectedRim*0.23*innerLight*uMaterial.w;
                }
                float coverage = 1.0-smoothstep(-aa,aa,d);
                gl_FragColor = uLive.x>0.5 ? vec4(clamp(color,0.0,1.0)*coverage,coverage) : vec4(mix(original,clamp(color,0.0,1.0),coverage),1.0);
            }
            """;
    // Prismal prismal_blur_h/v.glsl (MIT), adapted for OES input and a 9-tap cap.
    static final String BLUR_H = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            uniform samplerExternalOES uBackdrop;
            uniform mat4 uTransform;
            uniform vec2 uStep;
            uniform float uSigma;
            varying mediump vec2 vUv;
            vec3 sampleSrc(vec2 uv) {
                return texture2D(uBackdrop,(uTransform*vec4(clamp(uv,0.0,1.0),0.0,1.0)).xy).rgb;
            }
            void main() {
                float s=max(uSigma,0.5);
                float s2=s*s*2.0;
                vec3 col=sampleSrc(vUv);
                float norm=1.0;
                for(int i=1;i<=4;i++) {
                    float f=float(i);
                    float w=exp(-f*f/s2);
                    vec2 off=f*uStep;
                    col+=(sampleSrc(vUv+off)+sampleSrc(vUv-off))*w;
                    norm+=2.0*w;
                }
                gl_FragColor=vec4(col/norm,1.0);
            }
            """;
    static final String BLUR_V = """
            precision mediump float;
            uniform sampler2D uBackdrop;
            uniform vec2 uStep;
            uniform float uSigma;
            varying mediump vec2 vUv;
            void main() {
                float s=max(uSigma,0.5);
                float s2=s*s*2.0;
                vec3 col=texture2D(uBackdrop,vUv).rgb;
                float norm=1.0;
                for(int i=1;i<=4;i++) {
                    float f=float(i);
                    float w=exp(-f*f/s2);
                    vec2 off=f*uStep;
                    col+=(texture2D(uBackdrop,clamp(vUv+off,0.0,1.0)).rgb+
                          texture2D(uBackdrop,clamp(vUv-off,0.0,1.0)).rgb)*w;
                    norm+=2.0*w;
                }
                gl_FragColor=vec4(col/norm,1.0);
            }
            """;
}
