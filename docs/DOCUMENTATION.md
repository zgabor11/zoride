# 🛠️ Technical documentation

[⬅️ Back](../README.md) · [🇭🇺 Magyar](hu/DOCUMENTATION.md)

## 🧩 Architecture
```mermaid
flowchart LR
  W["⌚ fenix 3 HR"] <-->|Connect IQ| P["📱 ZoRide"]
  S["💓 BLE sensors"] --> P
  HC["❤️ Health Connect"] --> P
  G["🟦 Garmin Personal API"] --> P
  I["📦 FIT / CSV / ZIP"] --> P
  P --> F[("💾 workouts.json + FIT")]
  P --> M["🗺️ CyclOSM / HOT"]
  P -->|on request| C["🤖 Claude API"]
```

## 🧱 Modules (`app/src/main/java/hu/zg/edzes`)
| Area | Files |
|---|---|
| Recording | `RecorderService`, `Track`, `AutoPause`, `Sensors`, `Impact` |
| Map and route | `RouteMap`, `Route`, `RouteProfile` |
| Data | `Sources`, `Workouts`, `Fit`, `Health`, `GarminApi` |
| Analysis | `Metrics`, `Power`, `Dashboard`, `WeekPlan`, `Ai` |
| Watch link | `Watch`, `WatchLink`, `WatchLive` |

The watch app is in `watch-live/` (Monkey C).

## 💾 Storage
`files/workouts.json` (list), `files/fit/<start_ms>.fit` (details), `files/garmin/*.json`, encrypted keys in preferences. The list is changed only through `Store.update { }`, which works on the fresh state, one thread at a time.

## 🧮 Estimates
| Value | Method |
|---|---|
| Cycling power | rolling + climbing + air drag, `P = F·v / 0.95` |
| Calories | mechanical kJ for cycling, MET otherwise |
| VO₂max | ACSM oxygen cost against heart rate reserve, at least 6 minutes |
| Heart rate ranges | Karvonen |
| Weekly plan | 4-week average +10%; 70% after a heavy week |

## 🌐 External services
| Service | When | Sent |
|---|---|---|
| CyclOSM / HOT | map | tile coordinates |
| Temperature | while recording, rarely | approximate position |
| Garmin Personal API | on open | requests with your key |
| Claude `claude-opus-5-6` | on button press | weekly and daily numbers |

## 🏗️ Build
JDK 17+, Android SDK, Gradle 8.10.2:
```bash
gradle testDebugUnitTest assembleDebug lintDebug
```
Watch (Connect IQ SDK 9.3.1, your own developer key):
```bash
cd watch-live
java -jar <SDK>/bin/monkeybrains.jar -e -f monkey.jungle -o ../ZoRide.iq -y <developer_key.der> -l 0 -r
```
Keys, packages and personal data are not in the repository.
