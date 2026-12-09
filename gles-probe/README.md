# AeroGauge GLES 3.2 device probe

Standalone Android driver smoke test for the Infinix Hot 60i target.

It checks the reported GLES major/minor version, compiles and links a GLSL ES 3.20 vertex/fragment shader, and draws a triangle. It does not link RT64 and is not a playable AeroGauge build.

Build with the **Build Android GLES 3.2 Probe** GitHub Actions workflow. Install the resulting APK on the target phone and report the status text shown at the top of the screen.

CI rerun marker: Android SDK setup now uses the runner's preinstalled command-line tools and installs only the required platform and build-tools packages.
