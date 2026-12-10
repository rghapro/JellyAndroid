<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="Jelly for Android App Icon" width="128" height="128" />
</p>

<h1 align="center">Jelly for Android</h1>

**Jelly for Android** is the native Kotlin + Jetpack Compose chord chart and sheet music companion app for **PeanutButter** (macOS multitrack workstation), implementing the `JellySync v1` protocol at full feature parity with [Jelly for iPad](https://github.com/rghapro/Jelly).

## Features
- **Fast Stage Wi-Fi Discovery & Smart Reconnect:** Automatically finds PeanutButter hosts on stage Wi-Fi (`_peanutbutter._tcp`) via Android NSD + active mDNS probing, with a 60-second auto-reconnect timeout, 1-tap **Stop Reconnecting**, and 1-tap **Reconnect**.
- **Live Arrangement, Transport & Section Sync:** Follows PeanutButter's active song, live transposed key, section order, live beat & section bar counter (`Bar X/Y` with last-bar orange warning), loops, directional cues (*Build*, *All In*, *Hits*), amber queued section jumps (`NEXT: ...`), and configurable Auto-Link flip lead time.
- **Multi-Chart Variants & Offline MusicXML:** Switch between Chord Charts, PDFs, and MusicXML scores per song, set a **Preferred Part** (with grouped Strings, Brass, Woodwinds, and Rhythm & Vocals presets plus 1-tap **Always Prefer**), and render MusicXML completely offline with live transposition, part hiding, and bar-by-bar measure highlights.
- **Smooth Swipe & Page-Turner Navigation:** Swipe left/right smoothly between songs with each song's Roadmap sliding in alongside its chart, or flip pages hands-free with a Bluetooth pedal / hardware arrow keys.
- **Per-Musician Display Controls & Stylus Ink:** Independent Capo (0–7), Chords vs. Nashville Numbers (`1`, `4`, `5`, `6m`), Chords + Lyrics / Chords Only / Lyrics Only, Sharp/Flat preference, 1- or 2-column layout with custom card placement, Dark/Light stage theme, and per-part stylus ink annotations.
- **Offline Library, Custom Sets & Cloud Folder Sync:** 3-tab `Live | Sets | Library` sidebar with auto-saved synced charts, a custom setlist builder with per-song key overrides and `.jellyset` sharing, multi-file import (`.jellyset`, `.jellychart`, `.pdf`, `.musicxml`/`.xml`, ChordPro, plain text), Open-in-Jelly (`ACTION_VIEW`) from Files/Drive, and Cloud/Local Folder Sync.

## Building & Running on Your Android Tablet
1. Open the `JellyAndroid` folder in **Android Studio** (or use Gradle from the terminal).
2. Enable **USB Debugging** in your tablet's **Developer Options** and connect it via USB.
3. Build, test, and install:
   ```bash
   ./gradlew testDebugUnitTest assembleDebug
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

## Requirements
- Android 8.0+ (API 26+) — optimized for Android tablets (Android 14+ recommended for fastest NSD resolution)
- JDK 17 / Android Gradle Plugin

## License
See [LICENSE](LICENSE).
