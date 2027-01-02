# 📖 User guide

[⬅️ Back](../README.md) · [🇭🇺 Magyar](hu/USER_GUIDE.md) · [🆘 Help](HELP.md)

## 1. 🚀 First start
1. **Settings:** language and units.
2. Your **weight** and **bike weight** (for power and calorie estimates).
3. **Resting and maximum heart rate** (for VO₂max and the plan).
4. Grant location, notification and Bluetooth permissions.
5. Old data: **Import** or **Sync**.

## 2. 📱 Screens

<img src="images/dashboard.png" width="260" alt="Home screen"> <img src="images/settings-en.png" width="260" alt="Settings">

| Tab | Content |
|---|---|
| 🏠 Home | headline numbers, last activity, month, year, weekly chart |
| 📜 Log | all activities, filter by sport and star |
| ▶️ Workout | recording, route, map |
| ⭐ Stats | comparisons, load, health, plan, AI |
| ⚙️ Settings | personal values, look, keys |

## 3. 🔴 Recording

<img src="images/recording.png" width="300" alt="Recording screen">

1. Open **Workout**, pick Cycling, Running, Walking or Car.
2. Press **● Start** (green). You may switch the screen off.
3. From the top: route panel (with a route), map, big numbers, surface and e-bike assist, acceleration and impact, charts.
4. While riding, tap the **surface** and the **assist level** whenever they change: the power estimate follows at once.
5. **Pause** (orange) and **Resume** (green); **■ Stop** (red) asks whether to save or discard.

When the ride stops by itself, the title at the top turns into **Auto pause**. The numbers stay where they are, and heart rate keeps coming from the watch.

## 4. 🗺️ Map
| Button or gesture | Effect |
|---|---|
| `+` `−`, two-finger pinch | zoom |
| two-finger twist | turn the map (every map, also in the log) |
| 🧭 | first sets a turned map back; while recording it then switches heading up ⇄ north up |
| 🗂️ | ⚪ detailed → 🟢 data saver → 🟠 offline |
| ◎ | back to your position (shown after dragging) |
| ⤢ | full screen, with small live graphs while recording |

## 5. ⛰️ Following a route
1. **Load route (GPX)**.
2. **⇩ Offline** downloads the map along the route (use wifi).
3. **To watch** sends it to the watch; ZoRide must be open there.
4. **Other** loads another file, **Remove** deletes the route from the phone and the watch.

These four actions stay visible while recording.

Profile colours: 🔵 downhill · 🟢 flat · 🟡 3% · 🟠 6% · 🔴 10%+

## 6. ⌚ Watch

Supported: **fenix 3 HR** (used on a real watch), **fenix 8 47 mm** and **fenix 9 Pro Solar 51 mm** (tried in the simulator only). The percentage beside the workout time is the **watch** battery; everything called *battery* or *charge* in the menu and on the Reserves screen means the **e-bike**.

### Buttons
| Button | Start screen | While recording |
|---|---|---|
| START (top right) | start | pause menu |
| BACK / LAP (bottom right) | exit | **new lap** |
| UP / DOWN | choose sport | change screen |
| long UP | settings | settings |

Pause menu: **Resume**, **Stop and save**, **Discard** (⚠️ discards immediately).

### Screens
| | |
|:---:|---|
| <img src="images/watch-main.png" width="200" alt="Main screen"> | **Main.** Time of day and watch battery beside the workout time. Average speed and distance. The large number on the left is the current speed; the **small number beside it** is the average of the **last full kilometre** (or mile). The large number on the right is the heart rate; the **small number beside it** is the **average heart rate** of the activity. Then cadence, power, grade. The dot shows the phone link. |
| <img src="images/watch-effort.png" width="200" alt="Now, average, max"> | **Now · average · max** of speed, heart rate and power. |
| <img src="images/watch-terrain.png" width="200" alt="Terrain"> | **Terrain.** Altitude, ascent and descent, steepest down and up, current grade, VO₂max, calories. |
| <img src="images/watch-laps.png" width="200" alt="Laps"> | **Laps.** Automatic kilometre (mile) laps until you first press BACK; from then on only your own laps. The top row `>` is the running lap: distance, time, average power. |
| <img src="images/watch-motion.png" width="200" alt="Motion"> | **Motion.** Impact (from the phone), acceleration and braking: now and maximum. |
| <img src="images/watch-reserves.png" width="200" alt="Reserves"> | **Reserves.** Estimated **e-bike** battery and range (`WATCH %` is the watch itself), distance and direction to the start (or distance left and arrival with a route), time to sunset, watch battery, clock. |

There is also a map screen with the travelled line and the route.

### Settings (long UP)
Assist and surface, fields of the main screen, auto pause, light, theme, remove route, and **My setup**: bike, bike weight, motor limit, battery capacity and charge, your weight, resting and maximum heart rate. After changing a value the watch returns to **My setup**. The watch and the phone keep **separate** settings, and the watch keeps them through app updates.

## 7. 🔄 Bringing in data
- ❤️ Health Connect: **Sync**, grant access once.
- 📦 Files: **Import** FIT, CSV or ZIP.
- 🟦 Garmin: **Settings → Garmin personal API key**, then automatic.

## 8. 📜 Log and activity details

<img src="images/detail.png" width="300" alt="Activity details"> <img src="images/fullchart.png" width="300" alt="Full screen chart">

Open an activity from the **Log**. First come distance, time, speed or pace, heart rate, ascent, highest point, cadence, power and temperature, then the best efforts, the map and the charts. Each chart shows **min · average · max**; while you touch it, it shows the value at your finger. **Zoom** opens it full screen. Further down: details, biggest climb, laps and zones.

## 9. 📊 Stats

<img src="images/load.png" width="260" alt="Load and recovery">

Current week/month against the same number of earlier days, year against year, estimated load and recovery, weekly plan with heart rate ranges. 

## 10. 🤖 AI coach
1. Create an API key in the [Claude Console](https://platform.claude.com/).
2. **Settings → Claude API key** → paste → **Save**.
3. **Stats → request an analysis.**

Calls are billed to you. Numbers are sent to Anthropic; names and routes are not.

## 💾 Backup and restore

**Settings → ZoRide → Back up to file** saves your activities, recordings, route and settings into one ZIP. **Restore** loads it on this or another phone and overwrites items with the same name. API keys and the Garmin sign-in are not included; enter them again. Keep the file private: it holds your tracks and health data.
