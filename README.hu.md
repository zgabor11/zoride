<div align="center">

[🇬🇧 English](README.md) · **🇭🇺 Magyar**

<img src="store/ZoRide-ikon.png" width="120" alt="ZoRide">

# 🚵‍♂️ ZoRide

### Rögzítsd. Kövesd. Értsd meg.

**Edzésrögzítő és elemző Androidra, élő társalkalmazással a Garmin fenix 3 HR órán**

![Android](https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)
![Monkey C](https://img.shields.io/badge/Monkey%20C-CIQ%201.4-000000)
![CI](https://github.com/zgabor11/zoride/actions/workflows/ci.yml/badge.svg)
![Claude](https://img.shields.io/badge/AI%20edz%C5%91-Claude%20Opus%205.6-D97757)
![Offline](https://img.shields.io/badge/offline-first-17B35A)
![Nyelv](https://img.shields.io/badge/nyelv-HU%20%7C%20EN-1E88FF)

</div>

---

## 📑 Tartalom

- [Miért ZoRide?](#-miért-zoride)
- [Funkciók](#-funkciók)
- [Az óra](#-az-óra)
- [Dokumentáció](#-dokumentáció)
- [Gyors indulás](#-gyors-indulás)
- [Adatvédelem](#-adatvédelem)
- [Korlátok](#-korlátok)

## 📸 Képernyőképek

| Kezdőlap | Rögzítés | Elemzés | Beállítás (angolul) |
|:---:|:---:|:---:|:---:|
| <img src="docs/images/dashboard.png" width="200"> | <img src="docs/images/recording.png" width="200"> | <img src="docs/images/load.png" width="200"> | <img src="docs/images/settings-en.png" width="200"> |

*A képek kitalált mintaadatokkal készültek; a térképháttér szándékosan üres.*

## 💡 Miért ZoRide?

Egy régebbi, de jó órából (fenix 3 HR) és egy Android telefonból teljes edzésrendszer lesz:

- 🆓 **Nincs előfizetés** és nincs saját szerver.
- 📱 **A telefon a nagy kijelző:** térkép, útvonal, élő grafikonok.
- ⌚ **Az óra a mérő:** csuklópulzus, saját FIT rögzítés.
- 🗃️ **Egy helyen a múlt:** Garmin, Health Connect és régi exportfájlok.
- 🚲 **E-MTB-re szabva:** kerékpársúly, talajtípus, emelkedők, ütésmérés.

## 🌟 Funkciók

### 🔴 Rögzítés
- Kerékpár, futás, séta/túra és autó mód
- Fut kikapcsolt képernyőnél is, megszakadás után a felvételt visszaállítja
- Automatikus szünet lassú haladásnál
- Sebesség, idő, táv, átlag, pulzus, watt, fordulat/lépés
- Emelkedés, ereszkedés, magasság, gyorsulás, lassulás, ütés (G)
- Kalória, zsír- és szénhidrátbecslés, hőmérséklet
- Élő grafikonok, köztük **fittség** (watt / szívverés)
- Talajtípus menet közben váltható

### 🗺️ Térkép és útvonal
- Kerékpáros **CyclOSM** térkép ösvényekkel és szintvonalakkal
- Három mód: ⚪ részletes, 🟢 takarékos, 🟠 offline
- GPX útvonal, fordított irányban is
- Meredekség szerint színezett magassági profil
- Következő emelkedő, hátralévő táv és szint, várható érkezés
- Letérés-jelzés vörös kerettel, kanyarnyilak
- Útvonal küldése az órára, térkép előre letöltése

### 🔄 Adatok
- Health Connect szinkron
- FIT, FIT.GZ, CSV és ZIP import (Garmin és Strava export is)
- Garmin Personal API: új aktivitások, címek, alvás, napi adatok, VO₂max
- Duplikátumok összevonása
- Átnevezés, csillagozás, törlés

### 📊 Elemzés
- Évek, hónapok és hetek összevetése
- Rekordok és legjobb szakaszok (1–40 km)
- Terhelés és regeneráció, nyugalmi HRV
- Alvás és testösszetétel
- Heti terv pulzustartományokkal
- 🤖 **AI edző:** összegzés, elemzés, 7 napos javaslat

### 🎨 Megjelenés
Sötét és világos téma · öt kiemelőszín · magyar és angol · km vagy mérföld · kg vagy lb

## ⌚ Az óra

| Elem | Leírás |
|---|---|
| 📟 Több adatlap | idő, táv, sebesség, pulzus, watt, emelkedés, VAM, G, lépés |
| 🧩 Állítható mezők | a fő képernyő hét helye sportáganként |
| 🧭 Útvonal | a telefonról küldött vonal és a letérés |
| ⏱️ Körök | kilométerenként vagy mérföldenként |
| 💤 Összegző | mentés után eredmény és becsült pihenőidő |
| 📡 Élő kapcsolat | adatküldés a telefonra Connect IQ-n |

## 📚 Dokumentáció

| Dokumentum | Kinek? |
|---|---|
| 📖 [Felhasználói útmutató](docs/hu/USER_GUIDE.md) | aki használja |
| 🆘 [Súgó és GYIK](docs/hu/HELP.md) | ha valami nem megy |
| ✅ [Követelmények](docs/hu/REQUIREMENTS.md) | mit kell tudnia |
| 🛠️ [Műszaki dokumentáció](docs/hu/DOCUMENTATION.md) | aki fejleszti |
| 🏗️ [Architektúra és ábrák](docs/ARCHITECTURE.md) | aki fejleszti |
| 📝 [Változásnapló](CHANGELOG.md) | mi változott |
| 🔒 [Adatvédelmi tájékoztató](PRIVACY.md) | mindenki |
| 🏪 [Play Áruház teendők](docs/PLAY_STORE.md) | aki kiadja |

## 🚀 Gyors indulás

📦 [A legfrissebb APK letöltése](https://github.com/zgabor11/zoride/releases/latest/download/ZoRide.apk) · vagy fordítsd le magad:

```bash
git clone <ez a tár>
cd zoride
sh gradlew testDebugUnitTest assembleDebug lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Utána: **Beállítás** → testsúly és pulzusértékek → **Edzés** → **● Indítás**.

## 🔒 Adatvédelem

Az edzésadatok a telefonon maradnak. Nincs reklám és követés. Kifelé csak a térképcsempék, a hőmérséklet-lekérés és az általad bekapcsolt szolgáltatások (Garmin, Claude) forgalma megy. Részletek: [adatforgalom](docs/hu/DOCUMENTATION.md#-külső-szolgáltatások-és-adatforgalom).

## ⚠️ Korlátok

- A watt, kalória, VO₂max, terhelés és pihenőidő **becslés**, nem mérés és nem orvosi adat.
- Az órás app csak **fenix 3 HR**-re készült.
- A Garmin Personal API személyes, nem kereskedelmi használatra szól.
- Személyes projekt, garancia nélkül. Nem áll kapcsolatban a Garminnal, a Garmin nem támogatja és nem hagyta jóvá. A Garmin és a fenix a Garmin Ltd. vagy leányvállalatai védjegye.

## 📄 Licenc

[MIT](LICENSE). A licenc csak a saját kódra vonatkozik; a Garmin SDK-k és a térképadatok a saját feltételeik szerint használhatók.

## 🆕 Újdonságok (2.4 után)

- Minden térkép két ujjal forgatható; az iránytű visszaállítja.
- **Napló:** elöl a fő számok és a legjobb szakaszok, utána a térkép és a grafikonok.
- Grafikon: érintés közben az érték, elengedve min · átlag · max.
- Óra: a pulzus melletti kis szám az átlagpulzus, a sebesség melletti az utolsó teljes km átlaga; fenix 8 (47 mm) és fenix 9 Pro Solar (51 mm) támogatás (eddig csak szimulátorban); pontos idő és töltöttség, nagyobb színes számok, **BACK = kézi kör**.

![Órás képernyők](docs/images/watch-screens.png)
