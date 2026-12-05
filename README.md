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
> are published – the installer builds the app on your own PC. Use at your own risk.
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
- Windows PC for the installer (Android SDK, JDK 17–21, adb – see below). Python 3 + Pillow only if you change the face design (`gen_face.py`).

### Install (Windows installer)

The installer **builds the app on your own PC** with your own client ID and installs it on the watch over
Wi‑Fi – no prebuilt APKs are distributed.

1. Install the prerequisites (once):
   - [Android Studio](https://developer.android.com/studio) (or the SDK command-line tools) with **SDK Platform 34** and **Build-Tools 34.0.0**
   - **JDK 17–21**, e.g. `winget install EclipseAdoptium.Temurin.21.JDK`
   - adb – included in the SDK (`platform-tools`), or `winget install Google.PlatformTools`
2. On the watch: *Settings → Developer options* → **ADB debugging** and **Wireless debugging** ON. Watch and PC on the same Wi‑Fi.
3. Download the source ([latest release](https://github.com/fferi16/claude-watch/releases/latest) → *Source code (zip)*), unzip, and double-click **`install.bat`**.
4. The installer asks for:
   - the **client ID** (saved only to `local.properties` on your PC, never committed),
   - on first use, the watch's **pairing address + code** (*Wireless debugging → Pair new device*),
   - the watch's **address** (IP:port shown under *Wireless debugging*).
5. It builds (first run downloads Gradle – a few minutes), installs the app and the face, switches to the
   face and opens the app → **sign in with the QR code**.

Tip: keep the watch screen on during installation – Wear OS drops Wi‑Fi when it sleeps (the installer retries).

Non-interactive: `.\install.ps1 -Watch 192.168.1.50:41234 -ClientId <id> [-PairAddress IP:PORT -PairCode 123456] [-SkipBuild]`

### Manual build

```powershell
# local.properties (git-ignored):
#    sdk.dir=C\:/Android/Sdk
#    claude.clientId=<OAuth client id>
.\gradlew.bat assembleDebug          # app  → app/build/outputs/apk/debug/app-debug.apk
.aceuild.ps1                      # face → out/claude-ora-face.apk  (-NoGen: skip the Python generator)
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r out/claude-ora-face.apk
```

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
install.ps1 / .bat    Windows installer (build on your PC + install over Wi-Fi ADB)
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
- Windows gép a telepítőhöz (Android SDK, JDK 17–21, adb – lásd lent). Python 3 + Pillow csak akkor kell, ha a számlap dizájnját módosítod (`gen_face.py`).

### Telepítés (Windows telepítő)

A telepítő **a saját gépeden fordítja le** az appot a saját kliens-azonosítóddal, és Wi‑Fi-n felteszi az órára –
kész APK-t nem terjesztünk.

1. Előfeltételek (egyszer):
   - [Android Studio](https://developer.android.com/studio) (vagy az SDK parancssori eszközei), benne **SDK Platform 34** és **Build-Tools 34.0.0**
   - **JDK 17–21**, pl. `winget install EclipseAdoptium.Temurin.21.JDK`
   - adb – benne van az SDK-ban (`platform-tools`), vagy `winget install Google.PlatformTools`
2. Az órán: *Beállítások → Fejlesztői beállítások* → **ADB hibakeresés** és **Vezeték nélküli hibakeresés** BE. Az óra és a gép ugyanazon a Wi‑Fi-n.
3. Töltsd le a forrást ([legújabb kiadás](https://github.com/fferi16/claude-watch/releases/latest) → *Source code (zip)*), csomagold ki, és kattints duplán az **`install.bat`**-ra.
4. A telepítő megkérdezi:
   - a **kliens-azonosítót** (csak a gépeden, a `local.properties` fájlban tárolja, sosem kerül a gitbe),
   - első alkalommal az óra **párosítási címét és kódját** (*Vezeték nélküli hibakeresés → Új eszköz párosítása*),
   - az óra **címét** (IP:port a *Vezeték nélküli hibakeresés* alatt).
5. Lefordít (első futáskor letölti a Gradle-t – pár perc), telepíti az appot és a számlapot, átvált a számlapra
   és megnyitja az appot → **lépj be a QR-kóddal**.

Tipp: telepítés közben tartsd ébren az óra kijelzőjét – alváskor a Wear OS lekapcsolja a Wi‑Fi-t (a telepítő újrapróbálja).

Paraméterekkel: `.\install.ps1 -Watch 192.168.1.50:41234 -ClientId <azonosító> [-PairAddress IP:PORT -PairCode 123456] [-SkipBuild]`

### Kézi fordítás

```powershell
# local.properties (a git nem követi):
#    sdk.dir=C\:/Android/Sdk
#    claude.clientId=<OAuth kliens-azonosító>
.\gradlew.bat assembleDebug          # app      → app/build/outputs/apk/debug/app-debug.apk
.aceuild.ps1                      # számlap  → out/claude-ora-face.apk  (-NoGen: Python-generátor nélkül)
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r out/claude-ora-face.apk
```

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
install.ps1 / .bat    Windows telepítő (fordítás a gépeden + telepítés Wi-Fi ADB-vel)
docs/                 képernyőképek
```

### Köszönet és licenc

- Kód: MIT – lásd [LICENSE](LICENSE).
- Betűtípus: [Barlow](https://github.com/jpt/barlow), The Barlow Project Authors – SIL Open Font License 1.1, lásd [OFL-Barlow.txt](OFL-Barlow.txt).
- A „Claude” az Anthropic védjegye. Ez a projekt nem kapcsolódik az Anthropic-hoz.
