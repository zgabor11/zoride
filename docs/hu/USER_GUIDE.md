# 📖 Felhasználói útmutató

[⬅️ Vissza](../../README.hu.md) · [🆘 Súgó](HELP.md)

## 📑 Tartalom
1. [Első indítás](#1--első-indítás) · 2. [A képernyők](#2--a-képernyők) · 3. [Edzés](#3--edzés) · 4. [Térkép](#4-️-térkép) · 5. [Útvonal](#5-️-útvonal-követése) · 6. [Óra](#6--az-óra) · 7. [Adatok](#7--adatok-behozása) · 8. [Elemzés](#8--elemzés) · 9. [AI edző](#9--ai-edző) · 10. [Beállítások](#10-️-beállítások)

---

## 1. 🚀 Első indítás
1. **Beállítás → Nyelv, mértékegységek.**
2. **Testsúly** és **kerékpár súlya** (a watt- és kalóriabecsléshez).
3. **Nyugalmi és maximális pulzus** (a VO₂max és a terv pontosságához).
4. Engedélyek: hely, értesítés, Bluetooth.
5. Ha van régi adatod: **Importálás** vagy **Szinkron**.

> 💡 Tipp: a jó pulzusértékek a legtöbb becslést javítják.

## 2. 📱 A képernyők

| Fül | Mit találsz |
|---|---|
| 🏠 **Kezdőlap** | fő számok, utolsó aktivitás, hónap, év, heti bontás |
| 📜 **Előzmény** | minden aktivitás, sportág- és csillagszűrővel |
| ▶️ **Edzés** | rögzítés, útvonal, térkép |
| ⭐ **Elemzés** | összevetés, terhelés, egészség, terv, AI |
| ⚙️ **Beállítás** | személyes adatok, megjelenés, kulcsok |

## 3. 🔴 Edzés

### Indítás
1. **Edzés** fül.
2. Válassz: 🚴 Kerékpár · 🏃 Futás · 🥾 Séta, túra · 🚗 Autó.
3. **● Indítás.** A képernyőt lekapcsolhatod.

### Menet közben
- ⬆️ Felül az **emelkedők**, ha van útvonal.
- 🗺️ Alatta a **térkép**; a ⤢ gombbal teljes képernyő.
- 🔢 Utána a **nagy számok**: sebesség, idő, táv, pulzus, watt, átlag, fordulat.
- 🪨 Lejjebb a **talaj**: aszfalt, murva, hegyi ösvény, sár.
- 📈 Legalul grafikonok és részidők.

### Befejezés
**Szünet** → folytatás vagy mentés. Mentés után összegzőt látsz.

## 4. 🗺️ Térkép

| Gomb | Hatás |
|---|---|
| `+` `−` | nagyítás |
| 🗂️ | ⚪ részletes → 🟢 takarékos → 🟠 offline |
| 🧭 | észak felül ⇄ menetirány felül |
| ◎ | vissza a saját helyedre (elhúzás után látszik) |
| ⤢ | teljes képernyő, élő adatokkal |

📶 **Mobiladat:** a már látott csempék a telefonon maradnak, ismert körön alig fogyaszt.

## 5. ⛰️ Útvonal követése
1. **Útvonal betöltése (GPX).**
2. **⇩ Offline:** a térkép előre letöltése (otthon, wifin).
3. **Órára:** a vonal átküldése (az órán legyen nyitva a ZoRide).
4. **Másik** / **Törlés:** csere vagy eltávolítás.

**Profil színei:** 🔵 lejtő · 🟢 sík · 🟡 3% · 🟠 6% · 🔴 10%+

**Menet közben:** hátralévő táv és szint, a következő emelkedő teteje, várható érkezés. Letérésnél vörös keret és irány a vonalhoz.

## 6. ⌚ Az óra

### Gombok
| Gomb | Kezdőképernyőn | Rögzítés közben |
|---|---|---|
| ▶️ START | indítás | szünet-menü |
| ↩️ BACK | kilépés | kör (lap) |
| UP / DOWN | sportág választása | lapozás |
| UP hosszan | beállítások | beállítások |

### Szünet-menü
Felül az eddigi idő, táv, átlagsebesség (gyalog tempó) és átlagpulzus látszik.

- **Resume:** folytatás
- **Save:** mentés → összegző → pihenőidő → bezárás
- **Discard:** külön **DISCARD?** képernyő kérdez rá; alapból a *No, keep it* van kijelölve, eldobni a *Yes, discard* pontot kell választani
- **Start:** légvonalbeli táv és irány a rajthoz (ha van GPS)
- **Settings:** a beállítások

### Beállítások
Assist (e-bike) · Surface · mezők sportáganként · Auto pause · Light (always/button) · Theme · Remove route (ha van útvonal) · **My setup:** Bike · Bike weight · Limit, akku és töltöttség (e-bike) · Weight · Rest HR · Max HR

UP / DOWN lépked, START lépteti a kijelölt értéket.

## 7. 🔄 Adatok behozása

| Forrás | Hogyan |
|---|---|
| ❤️ Health Connect | **Szinkron**, egyszer engedélyezed |
| 📦 Fájl | **Importálás**: FIT, CSV, ZIP |
| 🟦 Garmin | **Beállítás → Garmin személyes API-kulcs**; utána magától |

Az ismétlődő aktivitásokat az app összevonja. A törölt importált elem nem jön vissza.

## 8. 📊 Elemzés
- **Összevetés:** a folyó hét/hónap az előző ugyanannyi napjával.
- **Évek:** január 1-től a mai napig, évek egymás mellett.
- **Terhelés és regeneráció:** pulzusból és időből becsült.
- **Heti terv:** könnyű, hosszú és kemény napok pulzustartománnyal; fáradtságnál könnyít.
- **Aktivitás megnyitása:** útvonal, görbék, körök, zónák, legjobb szakaszok.

## 9. 🤖 AI edző
1. [Claude Console](https://platform.claude.com/) → API-kulcs.
2. **Beállítás → Claude API-kulcs** → beillesztés → **Mentés**.
3. **Elemzés → Elemzés kérése.**

Kapsz **összegzést**, **elemzést** és **7 napos javaslatot**. A hívás fizetős, és számok mennek az Anthropichoz (név és útvonal nem).

## 10. ⚙️ Beállítások
Nyelv · mértékegységek · háttér (sötét/világos) · kiemelőszín · testsúly · kerékpár típusa és súlya · pulzus · automatikus szünet · érzékelők · kulcsok · adatok.

## 💾 Mentés és visszaállítás

**Beállítások → ZoRide → Mentés fájlba**: az aktivitások, felvételek, az útvonal és a beállítások egyetlen ZIP fájlba kerülnek. A **Visszaállítás** ezt tölti be ezen vagy másik telefonon, és felülírja az azonos nevűeket. API-kulcs és Garmin-belépés nincs benne, azokat újra meg kell adni. A fájlt tartsd titokban: nyomvonalakat és egészségadatokat tartalmaz.
