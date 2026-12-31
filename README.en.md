<div align="center">

[🇭🇺 Magyar](README.md) · **🇬🇧 English**

<img src="store/ZoRide-ikon.png" width="120" alt="ZoRide">

# 🚵‍♂️ ZoRide

### Record it. Follow it. Understand it.

**Workout recorder and analyser for Android, with a live companion app for the Garmin fenix 3 HR**

![Android](https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)
![Monkey C](https://img.shields.io/badge/Monkey%20C-CIQ%201.4-000000)
![Claude](https://img.shields.io/badge/AI%20coach-Claude%20Opus%205.6-D97757)
![Offline](https://img.shields.io/badge/offline-first-17B35A)

</div>

---

## 📸 Screenshots

| Home | Recording | Stats | Settings |
|:---:|:---:|:---:|:---:|
| <img src="docs/img/dashboard.png" width="200"> | <img src="docs/img/recording.png" width="200"> | <img src="docs/img/load.png" width="200"> | <img src="docs/img/settings-en.png" width="200"> |

*Made-up sample data; the map background is intentionally blank. Most screenshots show the Hungarian interface.*

## 💡 Why ZoRide?

An older but good watch (fenix 3 HR) plus an Android phone becomes a complete training system:

- 🆓 No subscription and no server of its own
- 📱 The phone is the big screen: map, route, live charts
- ⌚ The watch measures: wrist heart rate, its own FIT recording
- 🗃️ Your past in one place: Garmin, Health Connect and old export files
- 🚲 Built around an e-MTB: bike weight, surface, climbs, impacts

## 🌟 Features

### 🔴 Recording
- Cycling, running, walking/hiking and car modes
- Keeps recording with the screen off; recovers an interrupted recording
- Auto pause, live charts, fitness trend (watts per heartbeat)
- Speed, time, distance, heart rate, power, cadence, climb, acceleration, impact (G)

### 🗺️ Map and route
- CyclOSM cycling map with trails and contour lines
- Three modes: ⚪ detailed, 🟢 data saver, 🟠 offline
- GPX routes (also reversed), grade-coloured elevation profile
- Next climb, distance and ascent left, arrival time, off-route warning

### 🔄 Data
- Health Connect sync; FIT, FIT.GZ, CSV and ZIP import
- Garmin Personal API: activities, titles, sleep, daily data, VO₂max
- Duplicate merging, renaming, starring, deleting

### 📊 Analysis
- Year, month and week comparisons, records and best efforts
- Load and recovery, sleep, body composition, weekly plan
- 🤖 AI coach: summary, analysis and a 7-day suggestion

### 🎨 Look
Dark and light theme · five highlight colours · Hungarian and English · km or miles · kg or lb

## 📚 Documentation

- 📖 [User guide](docs/en/USER_GUIDE.md)
- 🆘 [Help and FAQ](docs/en/HELP.md)
- ✅ [Requirements](docs/en/REQUIREMENTS.md)
- 🛠️ [Technical documentation](docs/en/DOCUMENTATION.md)

## 🚀 Quick start

```bash
gradle testDebugUnitTest assembleDebug lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Then: **Settings** → weight and heart rate values → **Workout** → **Start**.

## 🔒 Privacy

Workout data stays on the phone. No ads, no tracking. Only map tiles, the temperature lookup and the services you turn on (Garmin, Claude) go out. See [data flows](docs/en/DOCUMENTATION.md#-external-services).

## ⚠️ Limits

- Power, calories, VO₂max, load and recovery time are **estimates**, not medical data.
- The watch app targets the **fenix 3 HR** only.
- The Garmin Personal API is for personal, non-commercial use.
- Personal project, no warranty. Not affiliated with, sponsored or endorsed by Garmin. Garmin and fenix are trademarks of Garmin Ltd. or its subsidiaries.

## 📄 License

[MIT](LICENSE). It covers this repository's own code only; the Garmin SDKs and map data are subject to their own terms.
