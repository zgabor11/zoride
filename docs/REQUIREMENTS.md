# ✅ Requirements

[⬅️ Back](../README.md) · [🇭🇺 Magyar](hu/REQUIREMENTS.md)

## 🎯 Goal and scope
A personal training system that records, collects and analyses cycling, running and walking, with no subscription and no own server.

**Out of scope:** social features, accounts, cloud sync, medical advice, iOS.

## 📋 Functional requirements
| ID | Requirement | Acceptance | Status |
|---|---|---|:---:|
| R-01 | GPS recording on the phone | runs with screen off | ✅ |
| R-02 | Auto pause | 4 s below the limit pauses, 2 s above resumes | ✅ |
| R-03 | Manual pause is kept | automation never resumes it | ✅ |
| R-04 | Recovery of interrupted recording | saved at next start | ✅ |
| M-01 | Map layers | detailed / saver / offline, remembered | ✅ |
| M-02 | Offline prefetch | at most 600 tiles, one at a time | ✅ |
| M-03 | GPX following | profile, distance and ascent left, off-route alert | ✅ |
| D-01 | File import | FIT, CSV, nested ZIP | ✅ |
| D-02 | Garmin Personal API | at most hourly | ✅ |
| D-03 | Duplicate merging | the richer detail file is kept | ✅ |
| D-04 | Deleted imports stay deleted | also after sync | ✅ |
| A-01 | Weekly plan | based on the previous 4 weeks, eased when tired | ✅ |
| A-02 | AI summary | only on button press, user's own key, no names or routes | 🧪 |
| W-01 | Watch FIT recording | appears in Garmin Connect | ✅ |
| W-02 | Live data to phone | while the watch app is open | 🧪 |
| W-03 | Manual laps | BACK starts a new lap; automatic laps stop | 🧪 |
| W-04 | Route loading during a ride | no out-of-memory with a long track | 🧪 |
| W-05 | Main screen extras | average heart rate, last kilometre, clock, battery | 🧪 |
| W-06 | fenix 8 47 mm, fenix 9 Pro Solar 51 mm | same screens, scaled; simulator only so far | 🧪 |
| R-05 | E-bike assist level | selectable while riding, used by the estimates | ✅ |
| R-06 | Pause message | does not move the numbers | ✅ |
| M-04 | Turnable maps | two fingers; compass sets back | 🧪 |
| H-01 | Activity details order | key numbers, best efforts, map, charts | ✅ |
| H-02 | Chart values | min · average · max when not touched | 🧪 |

✅ implemented · 🧪 not fully verified on devices

## ⚙️ Non-functional
Offline recording and history · API keys encrypted with Android Keystore, backup disabled · key data visible without scrolling · Android 10+ · fenix 3 HR, Connect IQ 1.4 · unit tests and lint on each change.

## 🚧 Open items
| Severity | Item |
|---|---|
| 🟠 | Two real workouts starting within 5 minutes may be merged in the list |
| 🟠 | A faulty Garmin download may be marked as imported |
| 🟠 | Bluetooth scanning may run all ride when a sensor is absent |
| 🟡 | The privacy screen does not mention the AI request |
| 🟡 | Health Connect re-reads a whole year on each resume |
