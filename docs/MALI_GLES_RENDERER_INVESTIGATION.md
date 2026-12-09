# Mali-G52 renderer investigation

Status: investigation only. No GLES backend has been implemented and no APK from this branch is claimed to run on Mali-G52.

## Device target

- Android 15, arm64-v8a
- MediaTek MT6769
- ARM Mali-G52 MC2
- OpenGL ES 3.2
- Vulkan 1.3 (API version alone does not imply support for optional Vulkan features)

## Confirmed upstream architecture

The upstream AeroGauge Recompiled project uses RT64 as its normal player renderer. Its renderer reference explicitly says that the software renderer in `src/stub_renderer.cpp` is for bounded tests and captures, not normal gameplay.

The Android target links RT64 and Plume with Vulkan enabled:
- `RT64_SDL_WINDOW_VULKAN`
- `PLUME_SDL_VULKAN_ENABLED`
- Android shared library target `aerogauge_modern`

The upstream patch inventory also describes Android-specific RT64/Plume Vulkan surface and presentation patches. Therefore, changing only the Android build flags or SDL window type cannot produce an OpenGL ES backend.

## Candidate approaches

### A. Port RT64's required renderer features to OpenGL ES
Not a small compatibility patch. RT64's documented public backends are D3D12, Vulkan, and Metal; it does not expose an OpenGL ES backend. This would require a new renderer backend or a major renderer replacement, including resource management, shader translation, synchronization, render targets, and presentation. It must not be represented as a quick build fix.

### B. Integrate a GLES-capable N64 RDP renderer
Investigate GLideN64 / GLES 3.x as a possible rendering foundation. This still requires an adapter between the recomp project's graphics-task/display-list path and the renderer's expected RSP/RDP interfaces, plus correct framebuffer, texture, depth, VI, and sync behavior. Compatibility and licensing must be reviewed before adoption.

### C. Expand the existing software renderer
The current stub renderer has deliberately bounded command coverage and is test-only. It is not a complete replacement. Expanding it to full AeroGauge gameplay may be useful as a diagnostic/reference path, but performance on the target phone is uncertain and it is not the preferred shipping path.

## Required implementation gates

1. Build a renderer-independent test harness for the exact AeroGauge graphics tasks used at boot, menus, and a race.
2. Choose one renderer path only after verifying its license, Android support, GLES version, and API boundary.
3. Implement an Android renderer adapter without changing generated game code or ROM-specific hooks.
4. Add host tests for display-list submission, framebuffer ownership, texture uploads, depth, VI presentation, resize, and lifecycle recovery.
5. Build ARM64 APK in CI and inspect native dependencies and packaged assets.
6. Test on a physical Mali-G52 device. A successful CI build is not a compatibility result.
7. Confirm boot, menus, one complete race, audio, touch controls, suspend/resume, save persistence, and sustained frame pacing before calling it usable.

## Security and ROM handling

The ROM is not stored in this repository's current root tree. The Android workflow downloads the user's own dump from Dropbox into a temporary runner workspace and removes the temporary file at the end. However, deleting the file from the latest commit does not erase it from earlier Git history. Repository visibility and history cleanup remain separate administrative tasks.

## Current conclusion

Do not create another APK from the current RT64/Vulkan source and call it Mali-compatible. The next engineering deliverable is a small renderer-interface proof of concept, not a release APK.

## Deeper integration and license review (2026-12-09)

### GLideN64: technically relevant, not a drop-in renderer

The upstream GLideN64 source has a real Android/EGL/OpenGL implementation:
- Its CMake enables `ANDROID`, defines `OS_ANDROID` and `EGL`, and compiles Android-specific EGL and framebuffer-readback sources.
- Its Mupen64Plus display-window backend requests an OpenGL context and owns its GL context/window lifecycle through Mupen64Plus Video Extension callbacks.
- Its graphics path implements N64 RSP/RDP command processing internally. It expects Mupen64Plus-style core structures and calls such as `InitiateGFX`, `ProcessDList`, `ProcessRDPList`, `RomOpen`, and framebuffer callbacks.

AeroGauge does not use that plugin ABI. Its runtime gives the renderer an `OSTask` through `RendererContext::send_dl`, with RDRAM, DMEM/IMEM and VI/DPC registers owned by its own runtime. Therefore an adapter would have to:
1. Create and own an Android EGL/GLES context without taking over the app's SDL/Android surface lifecycle.
2. Map the runtime's `OSTask` fields into GLideN64's expected RSP task/DMEM register layout.
3. Bridge RDRAM, DMEM, IMEM, DPC/VI registers, interrupts and framebuffer ownership.
4. Prevent the plugin from independently creating or swapping a window; present into the host surface instead.
5. Reproduce AeroGauge's game-specific hooks, especially its display-list depth correction, HUD rewrites, and full-track handling, at the correct point in the GLideN64 command pipeline.
6. Test F3DEX microcode behavior, since this game uses F3DEX v1, not F3DEX2.

That is a real integration project, not a library swap. GLideN64 is still valuable as a technical reference and a possible route only if the license issue below is resolved.

### License compatibility is a blocking review item

- AeroGauge Recompiled declares GNU GPL version 3 in its repository license.
- GLideN64's repository license states GNU GPL version 2, without an explicit "or any later version" grant in the license header.
- Do not combine or distribute these codebases as one linked work unless the relevant copyright holders provide a compatible licensing grant or qualified legal review confirms a permitted arrangement. This document does not make a legal determination.

RT64's repository declares the MIT license, so continuing with an RT64-native backend is the cleaner licensing direction for this project, subject to checking the exact pinned RT64 revision and all dependencies.

### RT64 backend scope: larger than adding a Plume option

The current RT64 CMake and Plume CMake describe Vulkan, D3D12 and Metal paths; Plume currently compiles `plume_vulkan.cpp` as its always-present backend and conditionally adds D3D12 or Metal. RT64 shader generation is also built around DXC output for DXIL/SPIR-V. There is no OpenGL ES backend hidden behind a CMake switch.

A genuine GLES path would require a new graphics backend across Plume/RT64, plus shader translation and replacements for Vulkan-specific resource, synchronization, render-pass, descriptor, and presentation behavior. The Mali device's GLES 3.2 is a useful target, but it does not make Vulkan-only code run on GLES.

### Updated engineering decision

Do not vendor GLideN64 into the GPLv3 AeroGauge build on the assumption that GPLv2 and GPLv3 are interchangeable. Keep it as a technical reference while checking whether a compatible permission exists. The primary implementation track remains an RT64/Plume OpenGL ES backend, but first produce a minimal feasibility branch/prototype for:
- creating a GLES 3.2 context on Android;
- compiling a minimal RT64 shader path to GLSL ES;
- creating a color/depth target and presenting it;
- proving the backend can submit one RT64 workload.

If RT64's Vulkan-specific assumptions make this proof too large, the fallback investigation is a clean-room GLES renderer with a documented command coverage plan, not a direct GLideN64 code import.

No Android APK should be generated as a purported Mali-compatible build until the GLES workload proof and physical-device validation pass.


## Exact pinned-source audit (2026-12-09)

The audit was checked against the exact RT64 gitlink recorded by the upstream AeroGauge tree, not an arbitrary latest RT64 checkout:

- AeroGauge upstream pins `lib/rt64` at `f0728a2520d5aa735886240de3fee75cc805f6d6`.
- At that RT64 revision, `src/contrib/plume` is pinned to `renderbag/plume` commit `51b1ad443b9f202c5cfc930ae25345d3f2ba7716`.
- The Plume CMake source list unconditionally compiles `plume_vulkan.cpp`; it appends `plume_metal.cpp` on Apple and `plume_d3d12.cpp` on Windows. There is no OpenGL or GLES source/backend option.
- Plume's RHI is a meaningful abstraction, but it is not a tiny wrapper: it includes command lists, buffer/texture allocation and views, descriptor sets, barriers, compute dispatch, graphics pipelines, swapchain acquire/present, and optional ray-tracing commands.
- RT64's shader build uses DXC to produce SPIR-V for the non-Windows path. The shader library embeds a substantial collection of compute and graphics SPIR-V modules. SPIRV-Cross is present as a dependency for Metal translation, but the current build does not produce GLSL ES or define a GLES shader format.
- RT64's shader/RHI paths also expose optional ray-tracing work. OpenGL ES 3.2 has compute shaders, but it does not provide a standard Vulkan-style hardware ray-tracing pipeline. The GLES backend must report ray tracing as unavailable and ensure the RT64 renderer safely skips every optional RT-only resource and dispatch path. That must be proven by code-path tests, not assumed.

### What a real GLES backend must cover

1. **Android surface lifecycle:** create/recreate EGL context and surface around the existing Android/SDL activity lifecycle; handle pause, resume, resize and context loss.
2. **Core RHI objects:** GLES implementations for buffers, textures, views, samplers, shader programs, pipeline layouts, descriptor-set binding, framebuffers and swapchain presentation.
3. **Command translation:** map RT64 command lists to GLES state changes and calls; implement buffer/texture copies, resolves, barriers and compute dispatch with correct ordering.
4. **Shader path:** generate GLSL ES 3.20 from the RT64 shader sources or translate compatible SPIR-V. A generic SPIRV-Cross invocation alone is not enough: descriptor sets, push constants, storage buffers, image formats, HLSL packing/layout, specialization constants and compute image access need explicit mapping and validation.
5. **Capability policy:** advertise only formats, sample counts, texture limits, compute limits and extensions actually supported by the device. Disable optional ray tracing and any unsupported HDR/MSAA path rather than exposing false capabilities.
6. **Game validation:** exercise the exact AeroGauge boot/menu/race workloads and game-specific framebuffer/depth behavior. A triangle-only demo proves EGL works, not that RT64 works.

### Recommended implementation sequence

- **Gate 0 — GLES device probe:** Android ARM64 app creates an EGL OpenGL ES 3.2 context, queries extensions/limits, compiles a small GLSL ES shader, creates color/depth attachments, draws, and presents. This is a device/API smoke test only.
- **Gate 1 — Plume GLES backend skeleton:** add a new backend without deleting or altering the Vulkan backend; compile it in CI and implement resource/context lifecycle.
- **Gate 2 — RHI conformance tests:** buffers, textures, shader bindings, render targets, depth, compute dispatch, barriers, copy/resolve and surface recreation.
- **Gate 3 — RT64 shader port:** build and validate the shader library for GLES; reject unsupported shader features at compile time.
- **Gate 4 — RT64 workload integration:** run real RT64 display-list and framebuffer work through the GLES backend.
- **Gate 5 — Android APK and physical Hot 60i testing:** boot, menus, full race, audio, touch, suspend/resume, save behavior and sustained frame pacing.

A GLES device probe can be delivered independently, but it must never be described as an AeroGauge renderer or a playable APK. The next meaningful code milestone is Gate 0 followed by a separate Plume backend branch. Keep Vulkan intact as a reference until the GLES path passes RT64 workload tests.


## Gate 0 implementation status (2026-12-09)

A standalone Java/GLSurfaceView probe now exists under `gles-probe/`. It reports the actual GLES major/minor version and GPU/vendor strings, compiles and links GLSL ES 3.20 vertex/fragment shaders, and continuously draws a triangle. It is intentionally separate from AeroGauge and does not link RT64.

A dedicated workflow, `.github/workflows/gles-probe.yml`, builds the probe without downloading the game ROM. The first CI attempt reached the Android SDK setup action but failed before compilation because that action invoked `sdkmanager tools`, which returned `Warning: Failed to find package 'tools'`. The workflow was changed to use the runner's preinstalled Android SDK directly and install only `platforms;android-35` and `build-tools;35.0.0`. A successful rerun and APK artifact are not yet confirmed.

The probe source and workflow are committed on `mali-gles-backend`. Until the CI build succeeds and the APK is run on the physical Hot 60i, Gate 0 remains **in progress**. Even a successful probe will only validate basic GLES 3.2 driver functionality; it will not validate RT64.


## RT64 shader pipeline audit at the pinned revision

The exact pinned RT64 CMake build confirms that non-Windows shaders are compiled from HLSL by DXC into Vulkan SPIR-V:

- `DXC_SPV_OPTS` targets Vulkan 1.0 and forces `-fvk-use-dx-layout`.
- Vertex shaders add `-fvk-invert-y`.
- The RT library path uses Vulkan 1.1 / SPIR-V 1.4 and explicitly enables ray-tracing and descriptor-indexing SPIR-V extensions.
- The shader library embeds many SPIR-V compute shaders (framebuffer change tracking, framebuffer reads/writes, RSP processing, texture decode/resolve, histogram and filters) as well as graphics shaders for composition, post-processing, video output and debug rendering.
- At runtime on Android/Linux, RT64's shader library selects SPIR-V as its shader format. It does not currently request GLSL ES.

### GLES shader translation implications

SPIRV-Cross is a plausible translation component, but not a drop-in switch. The GLES path would need to:

1. Translate each SPIR-V module to GLSL ES 3.20 with the required extensions and precision declarations.
2. Remap Vulkan descriptor-set/binding pairs to GLES texture units, image units and UBO/SSBO binding points.
3. Convert push-constant ranges into a stable UBO layout and upload path.
4. Validate DX layout / std430 compatibility and all shader structure offsets, especially packed N64 framebuffer and RSP data.
5. Handle storage images, image formats, atomics and compute barriers with GLES-supported formats and access rules.
6. Exclude RT-only shader libraries and pipeline creation on GLES, with capability checks that prevent accidental calls to `traceRays`, acceleration-structure creation and RT descriptor bindings.

A useful first translation experiment is not to translate the entire shader library at once: select a simple fullscreen vertex/pixel pair, compile it to SPIR-V with the existing DXC command, translate it to GLSL ES 3.20, then compile/link it in the Android probe. Next add one representative compute shader with storage-buffer or storage-image bindings. This isolates shader-translation compatibility before Plume backend work expands.

The existing probe was expanded to test an offscreen RGBA8 + depth24 framebuffer and a GLSL ES compute shader dispatch in addition to the fullscreen surface draw. These checks are API smoke tests only; they do not yet test SPIRV-Cross output or RT64 shaders.


## CI SDK setup correction — second failure and revised fix

The second probe workflow attempt (`48332600650`) failed in the SDK configuration step, before Gradle invoked the Android build. The failure was the hard-coded assumption that the runner had `$ANDROID_HOME/cmdline-tools/16.0/bin/sdkmanager`; the expected file was not present. No Java/Android source compilation was attempted in that run.

The workflow has now been changed to use `android-actions/setup-android@v4` with an explicit `packages: 'platform-tools'` input, then invoke `sdkmanager` from the action-provided PATH to install Android 35 and Build Tools 35.0.0. This also explicitly avoids the deprecated SDK package named `tools`, which Google no longer publishes. Checkout and Java setup actions were updated to current major versions. The updated workflow is committed, but a successful run/artifact has not yet been observed.

The probe's source has also been expanded to test:
- GLES 3.2 graphics shader compilation/linking and surface draw.
- An offscreen RGBA8 color attachment plus depth24 renderbuffer framebuffer.
- GLSL ES compute shader compilation, dispatch and a memory barrier.

These tests are still unverified on a real Mali-G52. The CI runner cannot certify the Hot 60i's driver behavior.
