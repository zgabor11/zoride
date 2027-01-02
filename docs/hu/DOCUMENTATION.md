# 🛠️ Műszaki dokumentáció

[⬅️ Vissza](../../README.hu.md)

## 🧩 Felépítés

```mermaid
flowchart LR
  W["⌚ fenix 3 HR<br/>watch/app"] <-->|Connect IQ| P["📱 ZoRide app"]
  S["💓 BLE érzékelők"] --> P
  HC["❤️ Health Connect"] --> P
  G["🟦 Garmin Personal API"] --> P
  I["📦 FIT / CSV / ZIP"] --> P
  P --> F[("💾 workouts.json + FIT")]
  P --> M["🗺️ CyclOSM / HOT"]
  P -->|gombnyomásra| C["🤖 Claude API"]
```

## 📂 Mappák

| Mappa | Tartalom |
|---|---|
| `app/` | Android app (Kotlin, Jetpack Compose) |
| `watch/app/` | élő órás alkalmazás (Monkey C) |
| `watch/widget/` | órás widget |
| `store/` | Connect IQ Store képek |
| `docs/` | dokumentáció |

## 🧱 Modulok (`app/src/main/java/hu/zg/edzes`)

| Terület | Fájl | Feladat |
|---|---|---|
| 🔴 | `RecorderService`, `Track` | előtér-szolgáltatás, felvétel |
| 🔴 | `AutoPause`, `Sensors`, `Impact` | szünet, BLE, ütés |
| 🗺️ | `RouteMap`, `Route`, `RouteProfile` | csempék, követés, profil |
| 💾 | `Sources`, `Workouts`, `Fit` | tárolás, összevonás, FIT |
| 💾 | `Health`, `GarminApi` | külső adatforrások |
| 📊 | `Metrics`, `Power`, `Pace` | számítások |
| 📊 | `Dashboard`, `DetailScreen`, `Charts`, `LiveCharts` | felület |
| 📊 | `WeekPlan`, `GarminAnalysis`, `Ai` | terv, megállapítások, AI |
| ⌚ | `Watch`, `WatchLink`, `WatchLive` | órakapcsolat |
| 🎨 | `Theme`, `Lang`, `Shell`, `SettingsScreen` | megjelenés |

## 💾 Adatmodell

`Workout`: kezdés (ms), sportág, méter, másodperc, átlagpulzus, emelkedés, HRV, teljesítménycsúcsok, normalizált watt, név.

| Hely | Tartalom |
|---|---|
| `files/workouts.json` | aktivitáslista |
| `files/fit/<kezdés_ms>.fit` | részletes felvétel |
| `files/garmin/*.json` | Garmin napi adatok |
| `files/ai.txt` | utolsó AI válasz |
| `shared_prefs` | beállítások, törölt és csillagozott elemek, titkosított kulcsok |

### 🔁 Írási szabály
A listát csak a `Store.update { }` módosítja: a friss állapoton dolgozik, egyszerre egy szál. A lassú beolvasás előtte történik.

### 🧬 Összevonás
- **Iker bejegyzés:** 2 percen belül indul, táv ±5%, idő ±15%; sportágtól függetlenül egy.
- **Új import:** azonos sportág, 5 percen belüli kezdés vagy időbeli átfedés.
- **FIT-párosítás:** pontos kezdés, vagy 5 percen belül, legalább félig átfedve és közel azonos távval.

## 🧮 Becslések

| Érték | Módszer |
|---|---|
| Watt (kerékpár) | gördülés + emelkedés + légellenállás: `F = m·g·(crr + lejtő) + 0,3·v²`, `P = F·v / 0,95` |
| Watt (futás) | `1,04 · súly · sebesség · (1 + 3·|lejtő|)` |
| Kalória | kerékpárnál a mechanikai kJ; másnál MET alapján |
| VO₂max | ACSM oxigénigény a pulzustartalék arányára vetítve; legalább 6 perc |
| Pulzustartomány | Karvonen: `nyugalmi + (max − nyugalmi) · %` |
| Heti terv | 4 hetes átlag +10%; erős hét (>130%) után 70% |

## 🛰️ Útvonalkövetés
50 m-nél rosszabb GPS-pontosságnál a pozíciót nem veszi figyelembe. A vonalat a telefon és az óra ugyanazzal a logikával követi; az óra egyszerűsített, egész számos pontlistát kap a memória miatt.

## 🌐 Külső szolgáltatások és adatforgalom

| Szolgáltatás | Mikor | Mit küld | Hitelesítés |
|---|---|---|---|
| CyclOSM / HOT | térkép | csempe-koordináták | nincs |
| Hőmérséklet | rögzítés közben, ritkán | hozzávetőleges hely | nincs |
| Garmin Personal API | megnyitáskor | lekérések | saját kulcs → token |
| Claude `claude-opus-5-6` | gombnyomásra | heti és napi számok | saját kulcs |

🗺️ A térképszerverek közösségi szolgáltatások: a tömeges letöltést kerüld.

## 🔑 Engedélyek
Hely (rögzítés), előtér-szolgáltatás és értesítés, Bluetooth (óra, érzékelők), mozgásfelismerés (lépés), Health Connect olvasás, internet.

## 🏗️ Fordítás

### 📱 Telefon
JDK 17+, Android SDK, Gradle 8.10.2.
```bash
gradle testDebugUnitTest assembleDebug lintDebug
```

### ⌚ Óra
Connect IQ SDK 9.3.1 és saját fejlesztői kulcs.
```bash
cd watch/app
java -jar <SDK>/bin/monkeybrains.jar -e -f monkey.jungle -o ../ZoRide.iq -y <developer_key.der> -l 0 -r
```

> 🔑 A fejlesztői kulcs, az APK/IQ csomagok és a személyes adatok (`adat/`) nincsenek a tárban.

## 🧪 Tesztek
`app/src/test`: FIT feldolgozás, Garmin, gesztusok, ütés, metrikák, útvonal, felvétel, heti terv, összevonás, nagyítás.
