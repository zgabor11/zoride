<div align="center">

**🇬🇧 English** · [🇭🇺 Magyar](README.hu.md)

<img src="store/ZoRide-ikon.png" width="120" alt="ZoRide">

# 🚵‍♂️ ZoRide

### Record it. Follow it. Understand it.

**Workout recorder and analyser for Android, with a live companion app for the Garmin fenix 3 HR**

![Android](https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)
![Monkey C](https://img.shields.io/badge/Monkey%20C-CIQ%201.4-000000)
![CI](https://github.com/zgabor11/zoride/actions/workflows/ci.yml/badge.svg)
![Claude](https://img.shields.io/badge/AI%20coach-Claude%20Opus%205.6-D97757)
![Offline](https://img.shields.io/badge/offline-first-17B35A)

</div>

---

## 📸 Screenshots

### 📱 Phone

| Home | Recording | Activity in the log |
|:---:|:---:|:---:|
| <img src="docs/images/dashboard.png" width="250" alt="Home screen"> | <img src="docs/images/recording.png" width="250" alt="Recording screen"> | <img src="docs/images/detail.png" width="250" alt="Activity details"> |

| Chart, full screen | Load and recovery | Settings |
|:---:|:---:|:---:|
| <img src="docs/images/fullchart.png" width="250" alt="Full screen chart"> | <img src="docs/images/load.png" width="250" alt="Load estimate"> | <img src="docs/images/settings-en.png" width="250" alt="Settings"> |

### ⌚ Watch (fenix 3 HR)

<img src="docs/images/watch-screens.png" width="732" alt="Main, now/average/max, terrain, laps, motion and reserves screens">

*All pictures show made-up sample data; the phone map background is intentionally blank.*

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
- E-bike assist level (Off, Eco, Tour, eMTB, Turbo) selectable while riding; power and VO₂max follow it
- Strong start, pause and stop buttons; the pause message replaces the title, so no number moves

### 🗺️ Map and route
- CyclOSM cycling map with trails and contour lines
- Three modes: ⚪ detailed, 🟢 data saver, 🟠 offline
- GPX routes (also reversed), grade-coloured elevation profile
- Turn every map with two fingers; the compass button sets it back
- Next climb, distance and ascent left, arrival time, off-route warning

### 🔄 Data
- Health Connect sync; FIT, FIT.GZ, CSV and ZIP import
- Garmin Personal API: activities, titles, sleep, daily data, VO₂max
- Duplicate merging, renaming, starring, deleting

### ⌚ Watch app
- fenix 3 HR, fenix 8 47 mm and fenix 9 Pro Solar 51 mm (the last two in the simulator only)
- Small number beside the heart rate: its average; small number beside the speed: the last full kilometre
- Time of day and watch battery next to the workout time
- Seven screens with large coloured numbers; manual laps on BACK
- Estimated e-bike battery and range, sunset countdown, distance and direction back to the start

### 📊 Analysis
- The log opens with the key numbers and best efforts, then the map and charts
- Charts show min · average · max; touch to read a single point
- Year, month and week comparisons, records and best efforts
- Load and recovery, sleep, body composition, weekly plan
- 🤖 AI coach: summary, analysis and a 7-day suggestion

### 🎨 Look
Dark and light theme · five highlight colours · Hungarian and English · km or miles · kg or lb

## 📚 Documentation

- 🏗️ [Architecture and diagrams](docs/ARCHITECTURE.md)
- 📝 [Changelog](CHANGELOG.md)
- 🔒 [Privacy policy](PRIVACY.md)
- 🏪 [Google Play checklist](docs/PLAY_STORE.md)
- 📖 [User guide](docs/USER_GUIDE.md)
- 🆘 [Help and FAQ](docs/HELP.md)
- ✅ [Requirements](docs/REQUIREMENTS.md)
- 🛠️ [Technical documentation](docs/DOCUMENTATION.md)
- 🏗️ [Architecture and diagrams](docs/ARCHITECTURE.md)
- 📝 [Changelog](CHANGELOG.md)
- 🔒 [Privacy policy](PRIVACY.md)
- 🏪 [Google Play checklist](docs/PLAY_STORE.md)

## 🚀 Quick start

📦 [Download the latest APK](https://github.com/zgabor11/zoride/releases/latest/download/ZoRide.apk) · or build it yourself:

```bash
sh gradlew testDebugUnitTest assembleDebug lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Then: **Settings** → weight and heart rate values → **Workout** → **Start**.

## 🔒 Privacy

Workout data stays on the phone. No ads, no tracking. Only map tiles, the temperature lookup and the services you turn on (Garmin, Claude) go out. See [data flows](docs/DOCUMENTATION.md#-external-services).

## ⚠️ Limits

- Power, calories, VO₂max, load and recovery time are **estimates**, not medical data.
- The watch app is used on the **fenix 3 HR**; fenix 8 47 mm and fenix 9 Pro Solar 51 mm have only been tried in the simulator.
- The Garmin Personal API is for personal, non-commercial use.
- Personal project, no warranty. Not affiliated with, sponsored or endorsed by Garmin. Garmin and fenix are trademarks of Garmin Ltd. or its subsidiaries.

## 📄 License

[MIT](LICENSE). It covers this repository's own code only; the Garmin SDKs and map data are subject to their own terms.
