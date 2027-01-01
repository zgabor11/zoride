# ✅ Követelményspecifikáció

[⬅️ Vissza](../../README.hu.md)

## 1. 🎯 Cél és hatókör
A ZoRide egy személyes edzésrendszer: rögzíti, összegyűjti és elemzi a kerékpáros, futó és gyalogos aktivitásokat, előfizetés és saját szerver nélkül.

**Hatókörön kívül:** közösségi funkciók, fiókkezelés, felhőszinkron, orvosi tanácsadás, iOS.

## 2. 👤 Felhasználó és helyzetek
- E-MTB-vel terepen járó kerékpáros, aki fut és túrázik is.
- **Menet közben:** kormányra szerelt telefon, egy pillantás, kesztyűs kéz.
- **Otthon:** visszanézés, összevetés, tervezés.

## 3. 📋 Funkcionális követelmények

### 🔴 Rögzítés
| ID | Követelmény | Elfogadási feltétel | Állapot |
|---|---|---|:---:|
| R-01 | Rögzítés telefon GPS-szel | kikapcsolt képernyőnél is fut | ✅ |
| R-02 | Automatikus szünet | 4 mp a határ alatt: szünet; 2 mp felette: folytatás | ✅ |
| R-03 | Kézi szünetet az automatika nem old fel | szünet marad | ✅ |
| R-04 | Megszakadt rögzítés helyreállítása | következő indításkor elmentve | ✅ |
| R-05 | Érzékelők (BLE pulzus, teljesítmény) | csatlakozás kézi beavatkozás nélkül | ✅ |

### 🗺️ Térkép és útvonal
| ID | Követelmény | Elfogadási feltétel | Állapot |
|---|---|---|:---:|
| M-01 | Rétegváltás | részletes / takarékos / offline, megmarad | ✅ |
| M-02 | Észak és középre | kis és nagy térképen | ✅ |
| M-03 | Offline letöltés | legfeljebb 600 csempe, egyesével | ✅ |
| M-04 | GPX követés | profil, hátralévő táv és szint | ✅ |
| M-05 | Letérés jelzése | jól látható figyelmeztetés | ✅ |

### 🔄 Adatok
| ID | Követelmény | Elfogadási feltétel | Állapot |
|---|---|---|:---:|
| D-01 | FIT / CSV / ZIP import | egymásba ágyazott ZIP is | ✅ |
| D-02 | Health Connect | engedély után automatikus | ✅ |
| D-03 | Garmin Personal API | óránként legfeljebb egyszer | ✅ |
| D-04 | Duplikátum-összevonás | a gazdagabb részletes fájl marad | ✅ |
| D-05 | Törölt import nem tér vissza | szinkron után sem | ✅ |
| D-06 | Kézi név megmarad | import nem írja felül | ✅ |

### 📊 Elemzés és AI
| ID | Követelmény | Elfogadási feltétel | Állapot |
|---|---|---|:---:|
| A-01 | Összevetések | év, hónap, hét azonos időszakra | ✅ |
| A-02 | Heti terv | az előző 4 hét alapján, hét közben nem változik | ✅ |
| A-03 | Fáradtság figyelembevétele | friss alvás/pulzus alapján könnyít | ✅ |
| A-04 | AI összegzés | csak gombnyomásra, saját kulccsal | 🧪 |
| A-05 | AI adatminimum | név és útvonal nem megy ki | ✅ |

### ⌚ Óra
| ID | Követelmény | Elfogadási feltétel | Állapot |
|---|---|---|:---:|
| W-01 | Saját FIT rögzítés | Garmin Connectben megjelenik | ✅ |
| W-02 | Élő adat a telefonra | megnyitott appnál | 🧪 |
| W-03 | Kilépés mentés/elvetés után | az app bezárul | ✅ |
| W-04 | Világítás kapcsoló | alapból kikapcsolva | ✅ |

> Jelmagyarázat: ✅ megvalósítva · 🧪 élesben nem teljesen ellenőrzött · ⚠️ részleges

## 4. ⚙️ Nem funkcionális követelmények

| Terület | Követelmény |
|---|---|
| 📴 Offline | rögzítés és előzmények hálózat nélkül |
| 🔐 Biztonság | API-kulcsok Android Keystore-ral titkosítva, rendszermentés kikapcsolva |
| 👆 Ergonómia | fontos adat görgetés nélkül, nagy gombok |
| 🌍 Nyelv | magyar és angol (az óra angol) |
| 🔋 Energia | takarékos térképmód, ritkított hálózati hívások |
| 📱 Android | 10+ (minSdk 29) |
| ⌚ Óra | fenix 3 HR, Connect IQ 1.4, szűk memória |
| 🧪 Minőség | egységtesztek és lint minden módosításnál |

## 5. 🚧 Nyitott tételek

| Súly | Leírás |
|---|---|
| 🟠 | Két, 5 percen belül induló valódi edzés a listában eggyé olvadhat |
| 🟠 | Hibás Garmin-letöltés is „importált” jelölést kaphat |
| 🟠 | Érzékelő nélkül a Bluetooth keresés végig futhat |
| 🟡 | Az adatvédelmi képernyő még nem említi az AI-küldést |
| 🟡 | A Health Connect minden megnyitáskor egy évet olvas újra |
