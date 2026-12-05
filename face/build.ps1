# Óralap (WFF) csomag építése: python gen_face.py → aapt2 → zipalign → aláírás → out\claude-ora-face.apk
param([switch]$NoGen)   # -NoGen: a repóban lévő, már legenerált res/ használata (nem kell Python)
$ErrorActionPreference = 'Stop'
$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { 'C:\Android\Sdk' }
$bt  = "$sdk\build-tools\34.0.0"
$jar = "$sdk\platforms\android-34\android.jar"
$ks  = "$env:USERPROFILE\.android\debug.keystore"
if (-not $env:JAVA_HOME) { $env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot' }
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
$here = $PSScriptRoot
$tmp  = Join-Path $here 'build'
$out  = Join-Path $here '..\out'
if (-not $NoGen) { python -I (Join-Path $here 'gen_face.py'); if ($LASTEXITCODE) { throw 'gen_face failed' } }
if (Test-Path $tmp) { Remove-Item -Recurse -Force $tmp }
New-Item -ItemType Directory -Force $tmp, $out | Out-Null
& "$bt\aapt2.exe" compile --dir (Join-Path $here 'res') -o "$tmp\res.zip"; if ($LASTEXITCODE) { throw 'compile' }
& "$bt\aapt2.exe" link -o "$tmp\u.apk" -I $jar --manifest (Join-Path $here 'AndroidManifest.xml') "$tmp\res.zip"; if ($LASTEXITCODE) { throw 'link' }
& "$bt\zipalign.exe" -f -p 4 "$tmp\u.apk" "$tmp\a.apk"; if ($LASTEXITCODE) { throw 'zipalign' }
& "$bt\apksigner.bat" sign --ks $ks --ks-pass pass:android --key-pass pass:android --out (Join-Path $out 'claude-ora-face.apk') "$tmp\a.apk"
if ($LASTEXITCODE) { throw 'sign' }
Remove-Item -Recurse -Force $tmp
Write-Output "kesz: $(Resolve-Path (Join-Path $out 'claude-ora-face.apk'))"
