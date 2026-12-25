# FastBeat — Google Play Store Visual Assets

All images in this directory are rendered directly from FastBeat's Jetpack Compose theme and UI components using **100% synthetic, copyright-safe metadata** and **procedural vector/Canvas artwork** (zero personal data, zero commercial album covers or movie posters).

---

## Upload Mapping for Google Play Console

### 1. Feature Graphic (`1024 × 500 px`)
| File | Dimensions | Play Console Section |
| :--- | :--- | :--- |
| `00_feature_banner.jpeg` | `1024 × 500 px` | **Main store listing → Feature graphic** |

### 2. Phone Screenshots (`1530 × 2720 px`, 9:16 Portrait — Ordered by Conversion Priority)
Upload in numerical order (`01` → `08`) so the top 3 features appear immediately without scrolling:

| Slot | File | Feature Showcased | Marketing Hook |
| :--- | :--- | :--- | :--- |
| **1** | `01_phone_audio_player.jpeg` | Hero Audio Player & Smart Queue | *"100% Offline • Zero Ads — Pure Offline Music With Smart Auto-Queue"* |
| **2** | `02_phone_video_player.jpeg` | 4K Media3 Video Player | *"Cinema-Grade Video — Gestures, Subtitles & PiP"* |
| **3** | `03_phone_audio_trimmer.jpeg` | Shrink-It Ringtone & Audio Cutter | *"Trim Songs & Ringtones — Multi-Part Waveform Cutter"* |
| **4** | `04_phone_equalizer.jpeg` | Equalizer, Bass Boost & Virtualizer | *"Studio-Tuned Equalizer — Bass Boost & Virtualizer"* |
| **5** | `05_phone_analytics.jpeg` | On-Device Listening Analytics ("Me") | *"Your Listening Insights — Streaks & Trends, Privately"* |
| **6** | `06_phone_library.jpeg` | Smart Playlists, Decades & Library | *"Every File, Organized — Decades, Folders & Queues"* |
| **7** | `07_phone_gallery.jpeg` | Photo & Animated GIF Gallery | *"Instant Offline Gallery — Folders, GIFs & Pinch-Zoom"* |
| **8** | `08_phone_themes.jpeg` | 3 Neon Themes + Dark & Light Modes | *"3 Signature Neon Themes — In Dark & Crisp Light Mode"* |

### 3. 7-inch & 10-inch Tablet / Foldable Screenshots (`2560 × 1600 px`, 16:10 Landscape)
Uploading these unlocks Google Play's **Large-Screen / Tablet-Optimized** store visibility:

| Slot | File | Feature Showcased |
| :--- | :--- | :--- |
| **1** | `09_tablet_video_player.jpeg` | Adaptive Two-Pane Video Folders + Widescreen Player |
| **2** | `10_tablet_audio_analytics.jpeg` | Two-Column Now Playing + Live Analytics & Library Stats |

---

## How to Regenerate Baseline Compose Snapshots

If you update headlines, copy, or UI styles in `app/src/test/java/com/local/offlinemediaplayer/snapshots/`:

1. Create an empty `snapshots/.regenerate` marker file (normal unit test runs automatically skip generation when `.jpeg` or `.png` assets already exist).
2. Run:
   ```powershell
   .\gradlew.bat :app:testDebugUnitTest --tests com.local.offlinemediaplayer.snapshots.PlayStoreSnapshotGeneratorTest
   ```
3. Remove `snapshots/.regenerate` once done so normal unit test runs skip snapshot disk writes.
