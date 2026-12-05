# Claude Watch – installer / telepítő
# Builds the app + watch face ON THIS PC with your own OAuth client ID, then installs both on the watch over Wi-Fi ADB.
# A saját gépeden fordítja le az appot és a számlapot a megadott kliens-azonosítóval, majd Wi-Fi ADB-vel felteszi az órára.
#
#   .\install.bat                                   (interactive / párbeszédes)
#   .\install.ps1 -Watch 192.168.1.50:41234 [-ClientId ...] [-PairAddress IP:PORT -PairCode 123456] [-SkipBuild]
param(
    [string]$Watch,
    [string]$ClientId,
    [string]$PairAddress,
    [string]$PairCode,
    [switch]$SkipBuild
)
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$hu = (Get-Culture).Name -like 'hu*'
function Say([string]$en, [string]$hun = '', [string]$color = 'Gray') { Write-Host ($(if ($hu -and $hun) { $hun } else { $en })) -ForegroundColor $color }
function Step([string]$en, [string]$hun) { Write-Host ''; Say "== $en" "== $hun" 'Cyan' }
function Fail([string]$en, [string]$hun) { Say "ERROR: $en" "HIBA: $hun" 'Red'; exit 1 }
function Ask([string]$en, [string]$hun) { Read-Host ($(if ($hu) { $hun } else { $en })) }

Say 'Claude Watch installer' 'Claude Watch telepítő' 'Yellow'
Say 'Unofficial project, not affiliated with Anthropic. Use at your own risk (see README).' `
    'Nem hivatalos projekt, nincs köze az Anthropic-hoz. Csak saját felelősségre (lásd README).' 'DarkYellow'

# --- 1. tools / eszközök ------------------------------------------------------------------------------------
Step 'Checking tools' 'Eszközök ellenőrzése'
$sdk = @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT, "$env:LOCALAPPDATA\Android\Sdk", 'C:\Android\Sdk') |
    Where-Object { $_ -and (Test-Path (Join-Path $_ 'platforms\android-34\android.jar')) } | Select-Object -First 1
if (-not $SkipBuild) {
    if (-not $sdk) { Fail 'Android SDK with platform 34 not found. Install Android Studio (or the command-line tools) and set ANDROID_HOME.' `
                          'Nem találom az Android SDK-t (platform 34). Telepítsd az Android Studiót (vagy a parancssori eszközöket), és állítsd be az ANDROID_HOME-ot.' }
    if (-not (Test-Path (Join-Path $sdk 'build-tools\34.0.0'))) { Fail 'build-tools 34.0.0 missing (SDK Manager).' 'Hiányzik a build-tools 34.0.0 (SDK Manager).' }
    $env:ANDROID_HOME = $sdk
    # JDK 17–21 (Gradle 8.7 does not run on newer Java / újabb Javán nem fut)
    function JavaMajor($dir) {
        $rel = Join-Path $dir 'release'
        if (-not (Test-Path $rel)) { return 0 }
        $m = Select-String -Path $rel -Pattern 'JAVA_VERSION="(\d+)' | Select-Object -First 1
        if ($m) { [int]$m.Matches[0].Groups[1].Value } else { 0 }
    }
    $cands = @($env:JAVA_HOME) + (Get-ChildItem 'C:\Program Files\Eclipse Adoptium', 'C:\Program Files\Java', 'C:\Program Files\Microsoft' -Directory -ErrorAction SilentlyContinue | ForEach-Object FullName) +
             @("C:\Program Files\Android\Android Studio\jbr")
    $jdk = $cands | Where-Object { $_ -and (Test-Path (Join-Path $_ 'bin\java.exe')) -and ((JavaMajor $_) -ge 17) -and ((JavaMajor $_) -le 21) } | Select-Object -First 1
    if (-not $jdk) { Fail 'JDK 17-21 not found. Install e.g.:  winget install EclipseAdoptium.Temurin.21.JDK' `
                          'Nem találok 17-21-es JDK-t. Telepítsd pl.:  winget install EclipseAdoptium.Temurin.21.JDK' }
    $env:JAVA_HOME = $jdk
    Say "SDK: $sdk`nJDK: $jdk"
}
$adb = @((Join-Path "$sdk" 'platform-tools\adb.exe'), (Get-Command adb -ErrorAction SilentlyContinue | ForEach-Object Source)) |
    Where-Object { $_ -and (Test-Path $_) } | Select-Object -First 1
if (-not $adb) { Fail 'adb not found. Install:  winget install Google.PlatformTools' 'Nem találom az adb-t. Telepítés:  winget install Google.PlatformTools' }
Say "adb: $adb"

# --- 2. client ID / kliens-azonosító ------------------------------------------------------------------------
$lp = Join-Path $root 'local.properties'
if (-not $SkipBuild) {
    Step 'OAuth client ID' 'OAuth kliens-azonosító'
    $props = if (Test-Path $lp) { Get-Content $lp -Encoding UTF8 } else { @() }
    $existing = ($props | Where-Object { $_ -match '^claude\.clientId=(.+)$' } | ForEach-Object { $Matches[1].Trim() }) | Select-Object -First 1
    if (-not $ClientId) { $ClientId = $existing }
    if (-not $ClientId) {
        Say 'Not included in the repo (see README). It is stored only in local.properties on this PC.' `
            'Nincs benne a repóban (lásd README). Csak ezen a gépen, a local.properties fájlban tárolódik.'
        $ClientId = (Ask 'Client ID' 'Kliens-azonosító').Trim()
    }
    if ($ClientId -notmatch '^[0-9a-fA-F-]{20,}$') { Fail 'This does not look like a client ID.' 'Ez nem tűnik kliens-azonosítónak.' }
    $props = @($props | Where-Object { $_ -notmatch '^(sdk\.dir|claude\.clientId)=' })
    $props += 'sdk.dir=' + ($sdk -replace '\\', '/' -replace ':', '\:')
    $props += "claude.clientId=$ClientId"
    [IO.File]::WriteAllLines($lp, $props)
    Say 'Saved to local.properties (git-ignored).' 'Elmentve a local.properties fájlba (a git nem követi).'
}

# --- 3. build / fordítás ------------------------------------------------------------------------------------
$appApk = Join-Path $root 'app\build\outputs\apk\debug\app-debug.apk'
$faceApk = Join-Path $root 'out\claude-ora-face.apk'
if (-not $SkipBuild) {
    Step 'Building the app (first run downloads Gradle, a few minutes)' 'Az app fordítása (első futáskor letölti a Gradle-t, pár perc)'
    Push-Location $root
    try { & (Join-Path $root 'gradlew.bat') -q assembleDebug; if ($LASTEXITCODE) { Fail 'Gradle build failed.' 'A Gradle fordítás sikertelen.' } }
    finally { Pop-Location }
    Step 'Building the watch face' 'A számlap fordítása'
    & (Join-Path $root 'face\build.ps1') -NoGen
}
foreach ($f in $appApk, $faceApk) { if (-not (Test-Path $f)) { Fail "Missing: $f" "Hiányzik: $f" } }

# --- 4. watch connection / kapcsolódás az órához ------------------------------------------------------------
Step 'Connecting to the watch' 'Kapcsolódás az órához'
if (-not $Watch) {
    Say 'On the watch: Settings > Developer options > Wireless debugging ON. Watch and PC on the same Wi-Fi.' `
        'Az órán: Beállítások > Fejlesztői beállítások > Vezeték nélküli hibakeresés BE. Az óra és a gép ugyanazon a Wi-Fi-n.'
    if (-not $PairAddress) {
        $p = Ask 'First time with this PC? Enter the PAIRING address (IP:port from "Pair new device"), or press Enter to skip' `
                 'Először párosítod ezzel a géppel? Add meg a PÁROSÍTÁSI címet (IP:port, "Új eszköz párosítása"), vagy Enter = kihagyás'
        if ($p) { $PairAddress = $p.Trim(); $PairCode = (Ask 'Pairing code' 'Párosító kód').Trim() }
    }
}
if ($PairAddress) {
    & $adb pair $PairAddress $PairCode
    if ($LASTEXITCODE) { Fail 'Pairing failed.' 'A párosítás sikertelen.' }
}
if (-not $Watch) {
    $Watch = (Ask 'Watch address shown under "Wireless debugging" (IP:port)' 'Az óra címe a "Vezeték nélküli hibakeresés" alatt (IP:port)').Trim()
}
& $adb connect $Watch | Out-Host
$state = (& $adb -s $Watch get-state 2>$null)
if ($state -ne 'device') { Fail "Cannot reach the watch at $Watch (wake it up and check the port)." "Nem érem el az órát: $Watch (ébreszd fel, és nézd meg a portot)." }

# --- 5. install / telepítés ---------------------------------------------------------------------------------
Step 'Installing' 'Telepítés'
& $adb -s $Watch shell input keyevent KEYCODE_WAKEUP | Out-Null
foreach ($f in $appApk, $faceApk) {
    $ok = $false
    for ($try = 1; $try -le 3 -and -not $ok; $try++) {
        if ($try -gt 1) {   # a Wear OS gyakran elaltatja a Wi-Fi-t / Wear OS often drops Wi-Fi when the screen sleeps
            Say "Watch went offline, reconnecting ($try/3)... tap the watch screen to keep it awake." `
                "Az óra lekapcsolódott, újracsatlakozás ($try/3)... koppints az óra kijelzőjére, hogy ébren maradjon." 'DarkYellow'
            & $adb disconnect $Watch | Out-Null; Start-Sleep 3
            & $adb connect $Watch | Out-Null; Start-Sleep 2
            & $adb -s $Watch shell input keyevent KEYCODE_WAKEUP 2>$null | Out-Null
        }
        & $adb -s $Watch install -r --no-incremental $f | Out-Host
        $ok = ($LASTEXITCODE -eq 0)
    }
    if (-not $ok) { Fail "Install failed: $f" "Telepítés sikertelen: $f" }
}
& $adb -s $Watch shell am broadcast -a com.google.android.wearable.app.DEBUG_SURFACE --es operation set-watchface --es watchFaceId hu.feri.claudeora.face | Out-Null
& $adb -s $Watch shell am start -n hu.feri.claudeora/.MainActivity | Out-Null

Write-Host ''
Say 'Done! The Claude Watch app is open on the watch.' 'Kész! A Claude Watch app megnyílt az órán.' 'Green'
Say '  1. If it shows a QR code: scan it with your phone (same Wi-Fi), sign in to Claude, paste the code.' `
    '  1. Ha QR-kódot mutat: olvasd be a telefonnal (ugyanaz a Wi-Fi), lépj be a Claude-ba, illeszd be a kódot.'
Say '  2. If the face did not switch: long-press the watch face and pick "Claude Watch".' `
    '  2. Ha nem váltott a számlap: nyomd hosszan a számlapot, és válaszd a "Claude Watch"-ot.'
