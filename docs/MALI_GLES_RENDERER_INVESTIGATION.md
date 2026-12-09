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
