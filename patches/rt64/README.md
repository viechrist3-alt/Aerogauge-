# Local RT64 / Plume patches

This folder contains changes that must be applied to the RT64 submodule in the upstream AeroGauge source checkout. The configuration repository is not the C++ source tree.

- Upstream source repository: `alondero/aerogauge-recomp`
- Source commit pinned during GLES development: `2072f94169544d02ffc2e2e1b249fbdfe302d63e`
- RT64 submodule commit pinned by that source: `f0728a2520d5aa735886240de3fee75cc805f6d6`
- Patch target: `source/lib/rt64`

Add patches in dependency order and list each filename in `series.txt`. The Android workflow runs `git apply --check` before applying each patch, so an incompatible patch fails early rather than silently changing the wrong source. Keep Vulkan patches and the existing upstream Android patch series intact. Do not describe a patch as a working backend until the complete target builds and runs on the Hot 60i.

There are intentionally no implementation patches in this folder yet. The first implementation milestone is RT64 API selection plus SDL/EGL window creation; the full Plume GLES RHI follows as a separate, much larger milestone.
