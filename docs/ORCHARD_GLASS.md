# Orchard Glass: phase 1 — legacy GPU capture lab

Status: experimental, opt-in and not a production renderer. The successful local-features branch remains unchanged. This branch adds a lab accessible via Orchard settings → Experimental → Orchard Glass Lab on API 29+. No glass is activated in actual chats, no premium feature changes, no app-wide preferences or new third-party dependencies.

## Reference device and constraints

Redmi Note 8 Pro, Android 11 (API 30), MediaTek Helio G90T, Mali-G76 MC4, 1080 × 2340 at 60 Hz. Target 16.67 ms total frame deadline. Android 10/API 29 is minimum for this lab, not a change to Orchard's app minimum SDK. Require the device's EGL/GLES 2 external texture extension and successful shader compilation; otherwise lab reports failure. Existing UI remains untouched. Device and driver behavior is unverified.

## Pipeline

- Reuse Telegram's `IBlur3Capture` callback contract and Android's native RenderNode/RecordingCanvas; synthetic content deliberately avoids unsafe background View traversal.
- HWUI HardwareRenderer on producer worker records a bounded scene, submits to a Surface backed by SurfaceTexture; EGL worker consumes GL_TEXTURE_EXTERNAL_OES, uses the producer transform and renders to one TextureView.
- The capture is capped at half linear resolution and 640 px longest edge. Five-tap lens-only blur, analytic SDF/gradient, circular lens displacement, Fresnel-inspired edge lighting. Outside the lens one texture sample; the preview renders the entire bounded sample area, not the entire app screen.
- One capture outstanding; coalesce changes; no idle frame loop, no bitmap readback, no allocation of full-screen pixel arrays. Producer and consumer are separated to avoid blocking the consumer during syncAndDraw. Shutdown keeps the consumer draining until producer destruction, no UI-thread join. A timeout reports failures; it cannot force a hung native driver to return.
- The lab always uses this legacy path, including API 33+, to compare devices. It does NOT replace Telegram's AGSL path or extend its production GlassEngine yet. Resize updates viewport but retains the original bounded capture dimensions until reopening. Lens is a demonstration, not final material calibration. The legacy renderer is intentionally not enabled on any production screen; the shader's color and shape settings are initial experimental values. Readout measures capture-to-delivery wall time, not GPU duration or FPS.

## Attribution

The original MIT-licensed Prismal shader (Saurav Sajeev, 2025) was reviewed at commit 93544d3b55cd2ca703e83c2c1a886049b8bc1ae9, file Prismal/src/main/res/raw/fragment_shader.glsl. Three optical functions (rounded rectangle SDF, analytic gradient and circular profile) adapted into GlassShaders.java. Its full MIT notice is retained at third_party/Prismal/LICENSE. No Prismal renderer/library was imported. Telegram and Cherrygram source and attribution are retained.

Sources:
- https://github.com/styropyr0/Prismal/tree/93544d3b55cd2ca703e83c2c1a886049b8bc1ae9
- https://developer.android.com/reference/android/graphics/HardwareRenderer
- https://developer.android.com/reference/android/graphics/SurfaceTexture
- https://www.mi.com/uk/redmi-note-8-pro/specs

## Acceptance gates (not yet passed)

1. Fast CI Java/Kotlin compile and host scheduling test.
2. ARM64 package validation; real signed test APK requires the existing release secrets.
3. On API 29 and Redmi API 30, open/close lab 20 times, move the sample, toggle glass, background/resume, rotate; verify correct orientation and refraction and no crash, black output, stuck threads or leaked buffers. Unsupported GPU should report failure and permit navigation.
4. Trace with Perfetto FrameTimeline on supported OS, otherwise gfxinfo framestats and system trace; test baseline vs opt-in using identical scroll traces, warmed device, fixed refresh rate, brightness and thermal state. Collect p50/p95/p99 frame durations, deadline misses, memory, CPU/GPU frequency and sustained thermal behavior. A lab delivery time is not a production benchmark.
5. Next phase only after hardware validation: main-thread recording of explicitly selected real content using existing Telegram regional capture/invalidation hooks; test texture transfer/compositing and avoid self-capture and sensitive external surfaces. One shared renderer per active window if proven feasible; no renderer per button. First real surface: navigation bar. No automatic app-wide activation before equivalent baseline performance.
6. Retain native AGSL API 33+ and classic fallback; add an independently measured quality controller, no forced device performance override.

Do not infer that a GLSL shader is fast merely because it runs on GPU. HWUI shares a process render thread; EGL synchronization, buffering and composition may be bottlenecks, especially on Mali and older drivers. If the experiment regresses responsiveness, do not ship it; consider a simpler hardware-accelerated mesh/bitmap fallback with bounded cost instead.

## Phase 2 — advanced offline material and diagnostics (v0.2)

The Redmi Note 8 Pro recording confirmed v0.1 shader execution and discrete capture delivery, not sustained FPS. v0.2 retains the original shader as a comparison mode and reuses the same HWUI/OES/EGL pipeline. The advanced shader directly incorporates Prismal's rounded-rectangle SDF, analytic gradient, circular lens and vibrancy functions from the pinned MIT source, with reduced-cost adaptations of its meniscus normal, Schlick Fresnel, RGB dispersion, secondary reflection and dual-specular rim. Kyant's independently adjustable lens depth/amount controls were reviewed as a design reference; no Kyant code or dependency is copied. The advanced lens has a nested selectable tab highlight, not yet real Telegram navigation. No shape merging, spring animation or true multipass Gaussian blur yet. Quality choices select reference, reduced advanced, dispersion and additional reflection. The material sliders are experimental and reference mode intentionally ignores them. Advanced shader compilation failure leaves the original shader available; diagnostics state the fallback. No new dependencies or permissions.

Offline lab adds a bounded 30-second display-vsync-driven scroll test (up to ~60 requests/s on 60 Hz), explicit stop, copyable rolling diagnostics and material controls. Capture still has one in flight; request posting is coalesced. Logs are local Logcat tag OrchardGlass and a bounded in-memory history (90 report entries). Timings: delivery wall time p50/p95/max for recent samples, producer record and syncAndDraw return time, consumer updateTexImage and EGL swap call duration, completed captures/s, requests and completions in each report window, HWUI result flags, GL renderer/version, output/capture dimensions, material settings, thermal status, battery saver and Java/native allocated heap. Not GPU timer queries, displayed frame rate, measured GPU memory or battery power. First/idle windows may be unrepresentative. Benchmark ends on pause, no idle loop. Compare v0.1/reference, glass disabled, Performance, Balanced, Ultra separately; screen recording itself can alter performance. Copy logs before closing the activity. Initial advanced compile and device validation still required.

ARM64 application Gradle conflict fixed by removing overlapping application flavor ndk ABI filters and retaining splits.abi selection; library native ARM64 filter is unchanged. Native packaging and valid release secrets still required.

The benchmark includes an end summary of total requests and completed captures over elapsed wall time. Counters may include an already in-flight sample at test start; they measure capture throughput, not displayed frames. Diagnostic reports explicitly label the glass on/off state.

## Phase 3 — Ultra hybrid material (v0.3)

Ultra is default; previous reference, Performance and Balanced remain selectable. The existing external texture capture backend is retained. QWEA0's MIT-licensed GlassLensRenderer.kt at 09006632f03cd07eb5341a27b16175eee0fcd1ab contributes the inverse-power bevel, local luminance tint and opposing angular highlight/inner glow equations, ported from AGSL to GLSL ES. Kyant Backdrop Shaders.kt at 28df770f7a7b4e5aec58b3a27e4e242c72739625 (Apache-2.0, copyright 2025 Kyant) contributes the seven-band spectral channel weights, ported to the same external-texture sampler with narrower edge offsets. Prismal remains the base optical geometry/normal/reflection code. Full upstream license notices in third_party/QWEA0 and third_party/Kyant and source notice; no new dependencies. References: https://github.com/QWEA0/Liquid-Glass-Android/tree/09006632f03cd07eb5341a27b16175eee0fcd1ab and https://github.com/Kyant0/AndroidLiquidGlass/tree/28df770f7a7b4e5aec58b3a27e4e242c72739625. No complete upstream renderer imported; no API 33 dependency. Ultra spectral toggle replaces two additional dispersion samples with seven spectral samples; actual driver cost must be measured. Performance and Balanced restrict dispersion/reflection by quality as before. Independent selection lens, adaptive tint, enhanced rim/shadow, reflection, spectral dispersion, elastic selection toggles and bevel/light angle controls. Native foreground labels/icons are drawn outside the capture at output resolution; animation uses bounded ValueAnimator overshoot, not a physical spring solver. No persistent sensor or idle animation. Recycled synthetic labels and capture callback/region reuse avoid some per-frame allocations. Still a synthetic lab, no live Telegram glass integration. Shader build/runtime and performance unverified until CI and device tests. Existing diagnostic windows retained and material flags reported; no GPU timer query or actual displayed FPS claim.
