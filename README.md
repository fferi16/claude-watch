# Claude Watch

**Your Claude plan usage on your wrist – a Wear OS watch face + companion app.**
**A Claude előfizetésed kerete a csuklódon – Wear OS számlap és app.**

[English](#english) · [Magyar](#magyar)

<p align="center">
  <img src="docs/face.png" width="260" alt="Watch face">
  <img src="docs/app.png" width="260" alt="App">
  <img src="docs/login.png" width="260" alt="QR sign-in">
</p>

> [!WARNING]
> **Unofficial project – not affiliated with, endorsed or supported by Anthropic.**
> It reads your usage from an **undocumented** endpoint and signs in with the OAuth flow of
> Claude Code. Anthropic's terms may not allow using a Claude subscription sign-in in third-party
> apps; doing so **could put your account at risk**. The endpoint can change or disappear at any time.
> For this reason the OAuth client ID is **not included** in this repository and no prebuilt APKs
> are published. Use at your own risk.
>
> **Nem hivatalos projekt – nincs kapcsolatban az Anthropic-kal.** Egy **nem dokumentált** végpontról
> olvassa a keretet, és a Claude Code bejelentkezési folyamatát használja. Az Anthropic feltételei nem
> feltétlenül engedik az előfizetéses belépés használatát külső appokban – ez **veszélyeztetheti a
> fiókodat**. Ezért a kliens-azonosító **nincs** a repóban, és kész APK sincs közzétéve. Csak saját
> felelősségre.

---

## English

### What it does

| | |
|---|---|
| **Watch face** | Time, date, battery, steps, and two rings: the **5‑hour limit** (coral→amber gradient with a glowing tip) and the **weekly limit** (thin sand ring). Two pills show the % used and the reset time. |
| **Pixel mascot** | Sits at the top. **Awake** normally · **asleep** (eyes closed, "z z") when the 5‑hour limit is full · **jumps** with sparkles for a minute when the limit resets. |
| **Vibration** | A short "ta‑da" when the limit resets, a long double buzz when a limit fills up. |
| **App** | A dashboard – not a copy of the face: big number, a bar with a marker for the elapsed part of the window, countdown to reset, and a **pace** estimate (*easy / on track / brisk / runs out before reset*, with the projected end value). Tap to refresh, **hold to sign in again**. |
| **Languages** | English and Hungarian – follows the watch language. |
| **Sign-in** | On the watch, with a QR code (see below). No PC needed. |

Data is refreshed every 15 minutes (JobScheduler, only with network), plus an exact alarm at the
reset moment. Everything runs on the watch itself – no phone app, no server.

### How sign-in works

1. Open **Claude Watch** on the watch. If you're not signed in, it shows a **QR code**.
2. Scan it with your phone. **Phone and watch must be on the same Wi‑Fi.**
   The QR opens a small page served *by the watch itself* on your local network.
3. Tap **Open Claude sign-in**, sign in and approve. Claude shows a code.
4. Copy the code, paste it into the watch's page, tap **Send to watch**. The watch vibrates – done.

Security notes: the page lives at a random, one-time path that only the QR contains; the pasted
code is checked against the login's `state`; the PKCE verifier never leaves the watch; the server
stops when the screen closes. Tokens are stored in the app's private storage and refreshed on the
watch only.

### Requirements

- Wear OS 5+ watch (WFF v2), tested on **Samsung Galaxy Watch7** (450×450).
- To build: Android SDK (platform 34, build-tools 34.0.0), **JDK 17–21** (not 25), Python 3 with Pillow (face generator), Windows PowerShell for the face build script.

### Build

```powershell
# 1. Client ID – NOT in the repo. Add it to local.properties (git-ignored):
#    sdk.dir=C\:/Android/Sdk
#    claude.clientId=<OAuth client id>
# 2. App
.\gradlew.bat assembleDebug
# 3. Watch face (generates the WFF XML + images, then packs and signs with the debug key)
.\face\build.ps1
```

Outputs: `app/build/outputs/apk/debug/app-debug.apk` and `out/claude-ora-face.apk`.

### Install on the watch

1. Watch: *Settings → Developer options → ADB debugging* and *Wireless debugging* on; pair once (`adb pair IP:PORT`).
2. Then:

```powershell
adb connect <watch-ip>:<port>
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r out/claude-ora-face.apk
```

3. Long-press the watch face → pick **Claude Watch**. Open the **Claude Watch** app and sign in with the QR code.

### Project layout

```
app/                  Android app (Kotlin): complication data sources, refresh job, alarms, vibration, UI, QR sign-in
  Api.kt              usage endpoint, token exchange / refresh
  Engine.kt           refresh, reset alarm, vibration, face update
  Complications.kt    RANGED_VALUE data for the face (value = %, title = "63%", text = reset time, min = -1 → jump)
  LoginActivity.kt    QR + tiny local web server for sign-in
  StatusView.kt       app dashboard (Canvas)
face/                 Watch Face Format v2 face (resource-only APK)
  gen_face.py         generates res/raw/watchface.xml + curved labels (EN default, HU in drawable-hu)
  build.ps1           aapt2 → zipalign → apksigner
assets.py             pixel mascot + icon images
docs/                 screenshots
```

### Credits & license

- Code: MIT – see [LICENSE](LICENSE).
- Font: [Barlow](https://github.com/jpt/barlow) by The Barlow Project Authors – SIL Open Font License 1.1, see [OFL-Barlow.txt](OFL-Barlow.txt).
- "Claude" is a trademark of Anthropic. This project is not affiliated with Anthropic.

---

## Magyar

### Mit tud?

| | |
|---|---|
| **Számlap** | Idő, dátum, akku, lépésszám és két ív: az **5 órás keret** (korall→borostyán színátmenet, izzó véggel) és a **heti keret** (vékony homokszínű ív). Két kapszula mutatja a felhasznált %-ot és a nullázás idejét. |
| **Pixel-figura** | Fent ül. Alapból **ébren** van · **alszik** (csukott szem, „z z”), ha betelt az 5 órás keret · nullázáskor egy percig **ugrál** szikrákkal. |
| **Rezgés** | Rövid „tá-dám” nullázáskor, hosszú dupla rezgés, ha egy keret betelt. |
| **App** | Műszerfal – nem a számlap másolata: nagy szám, sáv az időablakból eltelt rész jelölésével, visszaszámlálás a nullázásig és **tempó**-becslés (*kényelmes / rendben / élénk / a vége előtt elfogy*, várható végértékkel). Koppintás: frissítés, **nyomva tartás: újra belépés**. |
| **Nyelv** | Angol és magyar – az óra nyelvét követi. |
| **Belépés** | Az órán, QR-kóddal (lásd lent). Nem kell hozzá számítógép. |

Az adat 15 percenként frissül (JobScheduler, csak ha van hálózat), és nullázáskor egy pontos ébresztő
is fut. Minden az órán történik – nincs telefonos app és nincs szerver.

### Hogyan működik a belépés?

1. Nyisd meg az órán a **Claude Watch** appot. Ha nem vagy belépve, **QR-kódot** mutat.
2. Olvasd be a telefonnal. **A telefon és az óra legyen ugyanazon a Wi‑Fi-n.**
   A QR egy kis oldalt nyit meg, amit *maga az óra* szolgál ki a helyi hálózaton.
3. Koppints a **Claude belépés megnyitása** gombra, lépj be és engedélyezd. A Claude kiír egy kódot.
4. Másold ki, illeszd be az óra oldalán, és koppints a **Küldés az órára** gombra. Az óra rezeg – kész.

Biztonság: az oldal egy véletlenszerű, egyszer használatos címen van, amit csak a QR tartalmaz; a
beillesztett kódot az app a belépés `state` értékével ellenőrzi; a PKCE titok sosem hagyja el az órát;
a szerver leáll, amikor bezárod a képernyőt. A kulcsok az app privát tárolójában vannak, és csak az
óra frissíti őket.

### Követelmények

- Wear OS 5+ óra (WFF v2), kipróbálva: **Samsung Galaxy Watch7** (450×450).
- Fordításhoz: Android SDK (platform 34, build-tools 34.0.0), **JDK 17–21** (a 25 nem jó), Python 3 + Pillow (számlap-generátor), Windows PowerShell a számlap build szkripthez.

### Fordítás

```powershell
# 1. Kliens-azonosító – NINCS a repóban. Írd be a local.properties fájlba (git nem követi):
#    sdk.dir=C\:/Android/Sdk
#    claude.clientId=<OAuth kliens-azonosító>
# 2. App
.\gradlew.bat assembleDebug
# 3. Számlap (legenerálja a WFF XML-t és a képeket, majd becsomagolja és aláírja a debug kulccsal)
.\face\build.ps1
```

Eredmény: `app/build/outputs/apk/debug/app-debug.apk` és `out/claude-ora-face.apk`.

### Telepítés az órára

1. Az órán: *Beállítások → Fejlesztői beállítások → ADB hibakeresés* és *Vezeték nélküli hibakeresés* be; egyszer párosítsd (`adb pair IP:PORT`).
2. Utána:

```powershell
adb connect <óra-ip>:<port>
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r out/claude-ora-face.apk
```

3. Nyomd hosszan a számlapot → válaszd a **Claude Watch**-ot. Nyisd meg a **Claude Watch** appot, és lépj be a QR-kóddal.

### Felépítés

```
app/                  Android app (Kotlin): adatforrások a számlapnak, frissítés, ébresztők, rezgés, felület, QR-belépés
  Api.kt              keret-lekérdezés, kulcscsere / frissítés
  Engine.kt           frissítés, nullázási ébresztő, rezgés, számlap frissítése
  Complications.kt    RANGED_VALUE adat (value = %, title = „63%”, text = nullázás ideje, min = -1 → ugrás)
  LoginActivity.kt    QR + kis helyi webszerver a belépéshez
  StatusView.kt       az app műszerfala (Canvas)
face/                 Watch Face Format v2 számlap (csak erőforrás APK)
  gen_face.py         legenerálja a res/raw/watchface.xml-t és az íves feliratokat (angol alap, magyar a drawable-hu-ban)
  build.ps1           aapt2 → zipalign → apksigner
assets.py             pixel-figura és ikonok
docs/                 képernyőképek
```

### Köszönet és licenc

- Kód: MIT – lásd [LICENSE](LICENSE).
- Betűtípus: [Barlow](https://github.com/jpt/barlow), The Barlow Project Authors – SIL Open Font License 1.1, lásd [OFL-Barlow.txt](OFL-Barlow.txt).
- A „Claude” az Anthropic védjegye. Ez a projekt nem kapcsolódik az Anthropic-hoz.
