# LIQUID_ISLAND

Native Android Dynamic Island app built in **Kotlin + Jetpack Compose** (Min SDK 31, Target SDK 35) with clean MVVM architecture and strict crash-safety.

## Phase 1 Features

1. **Setup Wizard & Permissions**
   - Onboarding checklist for **Display Over Other Apps** (`SYSTEM_ALERT_WINDOW`), **Notification Access** (`NotificationListenerService`), and **Unrestricted Battery** exemption.
   - Built-in **Android 13+ "Allow restricted settings" helper** with direct App Info navigation for sideloaded APKs.
   - `specialUse` Foreground Service (`OverlayForegroundService`) keeping the overlay alive safely.

2. **Cutout-Aware Overlay Pill & Calibrator**
   - Hardware-accelerated `WindowManager` black pill positioned over the punch-hole camera.
   - **Cutout Calibrator** with live **0.1 dp precision** sliders and nudge buttons for X-offset, Y-offset, width, height, and corner radius, persisted via Preferences **DataStore**.
   - Smooth Jetpack Compose **spring physics** for tap-to-expand and long-press-to-extend animations.

3. **Persistent Media Pill (Brave Browser Fix)**
   - Monitors active `MediaSession` instances via `NotificationListenerService` + `MediaSessionManager`.
   - Caches title, artist, safely downscaled album art (`max 256×256`), package name, and `MediaSession.Token` in memory.
   - Keeps the music pill pinned with **Play / Pause / Next / Previous** controls even when playback pauses and the app removes its media notification (e.g., Brave Browser).
   - Tapping **Play** on a cached/dismissed session dispatches `KeyEvent.KEYCODE_MEDIA_PLAY` directly to that package first, then launches the app's main intent after **1.2 seconds** if playback does not resume.
   - Extracts a subtle dominant glow color from album art using **AndroidX Palette**.

## Build & CI

GitHub Actions (`.github/workflows/build.yml`) compiles with **JDK 17**, runs unit tests, and uploads `app-debug.apk` as a downloadable artifact on every push.

To build locally:

```bash
./gradlew testDebugUnitTest assembleDebug
```