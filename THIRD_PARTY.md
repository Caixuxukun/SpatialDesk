# Embedded ReGlass rendering core

ReGlass 2.1.0, Minecraft 26.3 target

- Author: ReStudio / RedxAx
- Source: https://github.com/RedxAx/ReGlass
- Retrieved: 2026-10-23, master snapshot; observed Git tree `352a67f8ccfbfaa709f60cc354d26ca4a5f3af78`
- License: MIT; full notice in `src/main/resources/ReGlass-LICENSE.txt` and inside the built JAR.
- Source was preprocessed for 26.3 using the upstream build.
- SpatialDesk 0.3.0 vendors only the API, style/default configuration, animation/bounds helpers, GUI render state, scene/blur resources, and necessary rendering accessors/hooks. Packages are relocated to `dev.spatialdesk.glass` and shader identifiers to `spatialdesk_glass`.
- ReGlass's mod entrypoints, metadata, UI replacements, config screens/IO, key mappings and Mod Menu integration are not included. Redesign switches were removed and resource cleanup was added.
- WorldGlassRenderer extends the scene-blur service to perspective world panels. Its shader adapts the rounded-box distance/refraction calculations from ReGlass. Application pixels bypass optical effects; transparent texture regions reserve the title-bar and rim.
- No standalone or nested ReGlass mod JAR is used. Fabric API remains an external standard dependency. JNA and JNA Platform retain their own licensing inside the bundled dependency JARs.

The visual layout is inspired by the user's visionOS reference screenshot. Apple icons, trademarks and screenshot pixels are not bundled. Application icons are retrieved locally from Windows.

## desktop-screens capture and input core

- Source: https://github.com/MagiMigi/desktop-screens
- Fixed revision: eda14043c140d18994b970c4e5420d496d4e6155
- Copyright (c) 2026 MagiMigi; MIT License.
- Complete upstream license is embedded at `META-INF/licenses/desktop-screens-LICENSE`.
- Vendored classes: Win32, Monitor, Monitors, AppWindow, CursorShape, DesktopCapture, Duplication, GraphicsCapture, WindowCapture, PictureFeed, DesktopInput, InputSession.
- Relocated package from `com.desktopscreens.core` to `dev.spatialdesk.vendor.desktopscreens` to avoid collision with the original mod.
- Local changes: AppWindow gains an explicit live-handle factory; InputSession disables unrelated-window movement and broad foreground handling in single-window mode. Win32 foreground activation is exposed for returning from explicit launcher actions. Capture algorithms are otherwise unmodified.
- Original mod entrypoint, audio, networking, video codec modules and UI are not bundled. SpatialDesk has its own VDD backdrop, projection and integration code.
- SpatialDesk 0.8.0 adds foreground verification (including owned dialogs) to DesktopInput and suppresses opening-key repeats in InputSession. Capture algorithms remain unchanged.

## Independent virtual display driver package

- Upstream: https://github.com/MolotovCherry/virtual-display-rs/releases/tag/v0.3.1
- Pinned release: v0.3.1 (the installed INF reports driver version 0.3.0.0).
- This pinned release uses GNU AGPL v3; the license is included at `META-INF/licenses/virtual-display-rs-0.3.1-LICENSE`. Do not substitute the current repository's differently licensed HEAD.
- The original, unmodified installer archive and the full tagged source archive are distributed at `drivers/rs-0.3.1-installer.zip` and `drivers/rs-0.3.1-source.zip` respectively. The driver is separately installed into Windows, not linked into Minecraft.
- SpatialDesk's own Java IPC adapter and `helper/DisplayBroker.cs` use the release's UTF-8 message-pipe Add/Remove protocol. No upstream control GUI or driver source is incorporated into SpatialDesk's code.
- The broker restricts operations to at most four session-owned connector IDs, at 60 Hz. It does not expose arbitrary shell commands or registry writes. Its local pipe is restricted to the current user, with a per-launch random token; on client disconnect it removes its remaining owned monitors.
- The initial certificate trust and MSI installation require explicit user action. The mod never adds certificates or silently installs drivers.

- SpatialDesk 0.7.0 changes the embedded ReGlass precompute to quarter-resolution blur, with a direct world-scene input to avoid a redundant full-screen copy. A separate bounded GPU target projects complete glass surfaces for VDD backdrops.

## Distribution license scope

The root MIT LICENSE covers SpatialDesk's original code. It does not relicense bundled third-party components. ReGlass and desktop-screens retain their MIT copyright notices. The separately installed virtual-display-rs v0.3.1 driver remains AGPL-3.0; its complete corresponding source and original license accompany its installer in every distribution. JNA and JNA Platform preserve META-INF/LICENSE in their nested JARs.

Gradle wrapper scripts and wrapper JAR are build tooling under Apache-2.0; see LICENSES/Gradle-Apache-2.0.txt. Minecraft, Fabric API, Iris, shader packs, reference screenshots and operating-system application icons are not redistributed as project assets.
