<div align="center">

<img src="app/src/main/res/drawable/app_icon_foreground_1796338614966.jpg" alt="PulseSync Logo" width="128" height="128" style="border-radius: 28px;" />

# PulseSync

**Bio-Acoustic Music & Heart Rate Variability Research Studio for Android**

[![Platform](https://img.shields.io/badge/Platform-Android%2010%2B%20(API%2029%2B)-0B111E?style=for-the-badge&logo=android&logoColor=34D399)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4-0B111E?style=for-the-badge&logo=kotlin&logoColor=38BDF8)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-0B111E?style=for-the-badge&logo=jetpackcompose&logoColor=38BDF8)](https://developer.android.com/jetpack/compose)
[![Bluetooth LE](https://img.shields.io/badge/BLE%20GATT-0x180D%20HRV-0B111E?style=for-the-badge&logo=bluetooth&logoColor=FB7185)](https://www.bluetooth.com/specifications/specs/heart-rate-service-1-0/)
[![Room DB](https://img.shields.io/badge/Storage-Room%20SQLite-0B111E?style=for-the-badge&logo=sqlite&logoColor=34D399)](https://developer.android.com/training/data-storage/room)
[![Export](https://img.shields.io/badge/Research%20Logs-RFC--4180%20CSV-0B111E?style=for-the-badge&logo=files&logoColor=BAE6FD)](#research-csv-schema)

<p>
  Capture live internal playback audio from music apps like <strong>Pandora</strong> and <strong>YouTube</strong> while recording millisecond-accurate heartbeat and RR-interval telemetry over <strong>Bluetooth Low Energy</strong> — visualized in real time and exported to AI-ready CSV logs.
</p>

<img src="app/src/main/res/drawable/studio_wave_banner_1796338615631.jpg" alt="PulseSync Bio-Acoustic Studio Banner" width="100%" />

</div>

---

## Overview

**PulseSync** (`com.PulseSync`) bridges everyday streaming music listening with autonomic biofeedback research. Rather than locking users into a closed audio catalog, PulseSync runs an `AudioPlaybackCapture` foreground pipeline alongside a real-time Bluetooth LE Heart Rate Service (`0x180D`) client. Every incoming heartbeat and RR-interval is fused with live spectral and rhythmic audio features, rendered at 60 fps on custom Compose canvases, stored locally in Room SQLite, and exported as clean time-aligned CSV datasets built to inform future AI-driven wellness music generation.

---

## Core Capabilities

| Subsystem | Capabilities |
| :--- | :--- |
| **External Audio Capture & Transport** | • Internal system audio capture (`AudioPlaybackCapture` / `MediaProjection`) at `44.1 kHz` 16-bit PCM.<br>• Quick-launch chips for **Pandora**, **YouTube**, **YouTube Music**, and **Spotify**.<br>• Universal media key transport controls (`Previous`, `Play/Pause`, `Next`) via `AudioManager`.<br>• Automatic silent-buffer detection warning if a third-party app restricts capture (`ALLOW_CAPTURE_BY_NONE`). |
| **Real-Time Acoustic DSP** | • Hann-windowed 1024-point radix-2 FFT implemented in pure Kotlin.<br>• Live 64-point oscilloscope waveform + 32-band logarithmic frequency spectrum.<br>• Real-time **RMS Loudness (dBFS)**, **Spectral Centroid (Hz)**, **Bass / Mid / Treble** energy ratios, and spectral-flux **Audio Tempo (BPM)** estimation. |
| **Bluetooth LE Heart Rate & HRV** | • Physical BLE peripheral scanner & GATT client for standard Heart Rate Service (`0x180D`) and Battery Service (`0x180F`).<br>• Decodes `0x2A37` Heart Rate Measurement packets including 8/16-bit BPM, sensor contact flags, and `1/1024 s` RR-intervals.<br>• Sliding 30-second HRV engine computing **RMSSD**, **SDNN**, **pNN50**, and **Poincaré SD1 / SD2** with physiological ectopic/motion artifact filtering (`>25%` jump or `<300 ms` / `>2000 ms`). |
| **Research Visualizations** | • **Acoustic Analyzer**: Dual-layer oscilloscope waveform and 32-band spectrum bars.<br>• **RR Tachogram**: Scrolling beat-to-beat millisecond interval chart highlighting filtered artifacts.<br>• **Poincaré Plot**: Real-time $RR_n$ vs $RR_{n+1}$ scatter plot with identity line and rotated SD1/SD2 dispersion ellipse. |
| **Session Archive & CSV Export** | • Local-first Room SQLite persistence across `RecordingSession`, `TelemetrySample`, and `TrackMarker` tables.<br>• Live track tagging (`Source App`, `Track Title`, `Artist`, `Mood/Genre`) and one-tap timestamped event markers (`Track Switch`, `Chorus Drop`, `Deep Calm`, `Tempo Shift`).<br>• One-tap RFC-4180 `.csv` export via Android Share Sheet (`FileProvider`) or Storage Access Framework (`CreateDocument`). |

---

## Architecture

Source code lives under `app/src/main/java/com/PulseSync/` following an MVVM + Repository architecture:

```
┌────────────────────────────────────────────────────────────────────────────┐
│                        Jetpack Compose UI (com.PulseSync.ui)               │
│   LiveStudioScreen        SessionsHistoryScreen     SessionInspectorScreen │
│   • TelemetryCanvases     • Search & Archive        • Full HRV Replay      │
│   • BleScannerModalSheet  • Studio Wave Banner      • Share / Save CSV     │
└──────────────┬──────────────────────┬─────────────────────────┬────────────┘
               │ StateFlow            │ StateFlow               │ StateFlow
               ▼                      ▼                         ▼
┌────────────────────────────────────────────────────────────────────────────┐
│                   ViewModels (com.PulseSync.ui.viewmodel)                  │
│          LiveSessionViewModel              SessionsViewModel               │
└────────┬───────────────────────┬──────────────────────────┬────────────────┘
         │                       │                          │
         ▼                       ▼                          ▼
┌───────────────────┐ ┌──────────────────────┐ ┌─────────────────────────────┐
│ com.PulseSync.ble │ │ com.PulseSync.audio  │ │    com.PulseSync.data       │
│ • BleHeartRateMgr │ │ • AudioHrvCaptureSvc │ │ • PulseSyncDatabase (Room)  │
│ • Hr0x2A37Parser  │ │ • AudioDspAnalyzer   │ │ • SessionDao & Repository   │
│ • RealTimeHrvEng  │ │ • AudioCaptureBus    │ │ • CsvExporter (RFC-4180)    │
└───────────────────┘ │ • ExternalMusicCtrl  │ └─────────────────────────────┘
                      └──────────────────────┘
```

---

## Research CSV Schema

Exported files (`pulsesync_<title>_<yyyyMMdd_HHmmss>.csv`) use standard RFC-4180 formatting with 23 synchronized columns per beat row for direct ingestion into `pandas`, `R`, or generative audio conditioning pipelines:

| Column | Unit / Type | Description |
| :--- | :--- | :--- |
| `timestamp_utc_ms` | `Long` (ms) | Wall-clock UTC epoch timestamp of the heartbeat packet |
| `elapsed_ms` | `Long` (ms) | Milliseconds elapsed since session recording started |
| `hr_bpm` | `Int` (BPM) | Instantaneous heart rate reported by the BLE sensor |
| `rr_interval_ms` | `Float` (ms) | Beat-to-beat RR interval decoded from `1/1024 s` units (`0` if strap omits RR) |
| `rmssd_ms` | `Float` (ms) | Rolling 30s Root Mean Square of Successive Differences |
| `sdnn_ms` | `Float` (ms) | Rolling 30s Standard Deviation of NN intervals |
| `pnn50_pct` | `Float` (%) | Percentage of successive NN intervals differing by $> 50\text{ ms}$ |
| `poincare_sd1_ms` | `Float` (ms) | Short-term beat-to-beat Poincaré dispersion |
| `poincare_sd2_ms` | `Float` (ms) | Long-term continuous Poincaré dispersion |
| `artifact_flag` | `0 \| 1` | `1` if beat exceeded physiological bounds or $>25\%$ rolling median jump |
| `sensor_contact` | `0 \| 1` | Electrode skin contact status from GATT flags |
| `source_app` | `String` | Tagged playback app (e.g., `Pandora`, `YouTube`, `YT Music`, `Spotify`) |
| `track_title` | `String` | Tagged track title |
| `track_artist` | `String` | Tagged artist or channel |
| `mood_genre_tag` | `String` | Session/track mood or genre label (e.g., `Deep Calm`, `Focus`) |
| `event_marker` | `String` | Timestamped annotation (`Session Start`, `Chorus Drop`, `Track Switch`, etc.) |
| `audio_rms_db` | `Float` (dBFS) | Captured audio RMS loudness (`-90.0` to `0.0`) |
| `spectral_centroid_hz` | `Float` (Hz) | Magnitude-weighted spectral center of mass |
| `bass_energy` | `Float` (`0..1`) | Normalized proportion of energy in `20–250 Hz` |
| `mid_energy` | `Float` (`0..1`) | Normalized proportion of energy in `250–4000 Hz` |
| `treble_energy` | `Float` (`0..1`) | Normalized proportion of energy in `4000–20000 Hz` |
| `estimated_audio_bpm` | `Float` (BPM) | Spectral-flux onset tempo estimate (`65–180` BPM) |
| `audio_capture_silent` | `0 \| 1` | `1` when captured PCM frame falls below `-72 dBFS` |

---

## Permissions & Platform Notes

- **Bluetooth Low Energy**: Requests `BLUETOOTH_SCAN` (with `android:usesPermissionFlags="neverForLocation"`) and `BLUETOOTH_CONNECT` on Android 12+, with `ACCESS_FINE_LOCATION` scoped to `maxSdkVersion="30"` for legacy devices.
- **Internal Audio Capture**: Requires `RECORD_AUDIO` and system `MediaProjection` user consent inside a declared `mediaProjection|connectedDevice` foreground service (Android 10 / API 29+). If a third-party app explicitly blocks capture (`ALLOW_CAPTURE_BY_NONE`), Android supplies zeroed PCM frames and PulseSync surfaces an inline silent-buffer diagnostic.
- **Privacy & Policy Hygiene**: No `BIND_NOTIFICATION_LISTENER_SERVICE`, no `QUERY_ALL_PACKAGES` (uses targeted `<queries>` for supported music apps), and zero-permission Storage Access Framework / `FileProvider` CSV exports.

---

## Building & Testing

Run unit tests (GATT `0x2A37` parser, HRV math & artifact filtering, FFT DSP centroid accuracy, RFC-4180 CSV escaping, and Robolectric resource checks) and build the debug APK using Gradle:

```bash
# Run JVM unit & Robolectric tests
gradle :app:testDebugUnitTest

# Build debug APK
gradle :app:assembleDebug
```
