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