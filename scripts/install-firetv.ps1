# Installs MrunuTV on a Fire TV over Wi-Fi (Windows PowerShell).
#
#   .\scripts\install-firetv.ps1 -TvIp 192.168.1.50 [-Apk path\to\MrunuTV.apk] [-Repo owner/repo] [-Fresh]
#
# With no -Apk, it downloads MrunuTV.apk from the latest GitHub Release of -Repo
# (or the MRUNUTV_REPO environment variable). A private repo needs the GitHub CLI (gh), signed in.
# -Fresh uninstalls the old app first, which clears its saved provider, favourites and resume points.
param(
    [Parameter(Mandatory = $true)][string]$TvIp,
    [string]$Apk = "",
    [string]$Repo = $env:MRUNUTV_REPO,
    [switch]$Fresh
)
$ErrorActionPreference = "Stop"
$Device = "${TvIp}:5555"
$Pkg = "com.mrunutv.player"

if (-not (Get-Command adb -ErrorAction SilentlyContinue)) {
    $sdkAdb = Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools\adb.exe"
    if (Test-Path $sdkAdb) { Set-Alias adb $sdkAdb } else { throw "adb not found. Install Android platform-tools first." }
}

if (-not $Apk) {
    if (-not $Repo) { throw "Give -Apk, or -Repo owner/repo to download the latest release." }
    $Apk = Join-Path $env:TEMP "MrunuTV.apk"
    Write-Host "Downloading the latest MrunuTV.apk from $Repo ..."
    if (Get-Command gh -ErrorAction SilentlyContinue) {
        gh release download --repo $Repo --pattern MrunuTV.apk --output $Apk --clobber
    } else {
        Invoke-WebRequest -Uri "https://github.com/$Repo/releases/latest/download/MrunuTV.apk" -OutFile $Apk
    }
}
if (-not (Test-Path $Apk)) { throw "APK not found at: $Apk" }

Write-Host "Connecting to the Fire TV at $Device ..."
adb connect $Device
$connected = (adb devices) -match ("^" + [regex]::Escape($Device) + "\s+device")
if (-not $connected) {
    Write-Host @"
Couldn't connect to the Fire TV at $TvIp.
  - Check the IP on the TV: Settings > My Fire TV > About > Network.
  - Turn on ADB debugging: Settings > My Fire TV > Developer Options.
  - "Connection refused" usually means ADB debugging is off. "Timed out" usually means a wrong IP,
    the TV asleep, or the computer on a different Wi-Fi network.
  - If the TV asks to allow debugging from this computer, choose Always allow, then run this again.
"@ -ForegroundColor Yellow
    exit 1
}

adb -s $Device shell am force-stop $Pkg | Out-Null
if ($Fresh) { adb -s $Device uninstall $Pkg | Out-Null }

$result = (adb -s $Device install -r $Apk 2>&1) | Out-String
Write-Host $result
if ($result -notmatch "Success") {
    if ($result -match "INSTALL_FAILED_UPDATE_INCOMPATIBLE|signatures do not match") {
        Write-Host "The app on the TV was signed with a different key. Run again with -Fresh to replace it (this clears its saved settings)." -ForegroundColor Yellow
    }
    exit 1
}
adb -s $Device shell am start -n "$Pkg/.MainActivity" | Out-Null
Write-Host "MrunuTV is installed and open on the Fire TV."
