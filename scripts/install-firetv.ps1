# Installs MrunuTV on a Fire TV over Wi-Fi (Windows PowerShell).
#
#   .\scripts\install-firetv.ps1 -TvIp 192.168.1.50 [-Apk path\to\MrunuTV.apk] [-Repo owner/repo] [-Fresh]
#       [-ProviderHost <server-url> -ProviderUser <username> [-ProviderPassword <password>]]
#
# -ProviderHost and -ProviderUser set your IPTV provider on the TV, so you don't have to type it with
# the remote. Leave out -ProviderPassword to be asked for it, which keeps it out of your history.
# The values can also come from MRUNUTV_HOST, MRUNUTV_USER and MRUNUTV_PASSWORD.
#
# With no -Apk, it downloads MrunuTV.apk from the latest GitHub Release of -Repo
# (or the MRUNUTV_REPO environment variable). A private repo needs the GitHub CLI (gh), signed in.
# -Fresh uninstalls the old app first, which clears its saved provider, favourites and resume points.
param(
    [Parameter(Mandatory = $true)][string]$TvIp,
    [string]$Apk = "",
    [string]$Repo = $env:MRUNUTV_REPO,
    [switch]$Fresh,
    [string]$ProviderHost = $env:MRUNUTV_HOST,
    [string]$ProviderUser = $env:MRUNUTV_USER,
    [string]$ProviderPassword = $env:MRUNUTV_PASSWORD
)
$ErrorActionPreference = "Stop"

$SetProvider = [bool]($ProviderHost -or $ProviderUser -or $ProviderPassword)
if ($SetProvider) {
    if (-not ($ProviderHost -and $ProviderUser)) { throw "To set the provider, give both -ProviderHost and -ProviderUser." }
    if (-not $ProviderPassword) {
        $secure = Read-Host "IPTV password" -AsSecureString
        $ProviderPassword = (New-Object System.Net.NetworkCredential("", $secure)).Password
    }
    if (-not $ProviderPassword) { throw "No password given. Use -ProviderPassword or MRUNUTV_PASSWORD." }
}
# Base64 keeps any character in a password safe on its way through the shells.
function ConvertTo-B64([string]$Text) { [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($Text)) }

$Device = "${TvIp}:5555"
$Pkg = "com.mrunutv.player"

# Use adb from PATH, the Android SDK, or a private copy in the project's .tools folder.
# The private copy is Google's platform-tools, downloaded once; nothing is installed system-wide.
$ToolsDir = Join-Path (Split-Path -Parent $PSScriptRoot) ".tools"
$cmd = Get-Command adb -ErrorAction SilentlyContinue
$sdkAdb = Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools\adb.exe"
$localAdb = Join-Path $ToolsDir "platform-tools\adb.exe"
if ($cmd) { $AdbExe = $cmd.Source }
elseif (Test-Path $sdkAdb) { $AdbExe = $sdkAdb }
elseif (Test-Path $localAdb) { $AdbExe = $localAdb }
else {
    Write-Host "adb not found. Downloading Google's platform-tools into $ToolsDir (about 15 MB, once) ..."
    New-Item -ItemType Directory -Force -Path $ToolsDir | Out-Null
    $zip = Join-Path $ToolsDir "platform-tools.zip"
    Invoke-WebRequest -Uri "https://dl.google.com/android/repository/platform-tools-latest-windows.zip" -OutFile $zip
    Expand-Archive -Path $zip -DestinationPath $ToolsDir -Force
    Remove-Item $zip
    $AdbExe = $localAdb
}
function adb { & $AdbExe @args }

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
if ($SetProvider) {
    Write-Host "Setting your provider and launching MrunuTV ..."
    $extras = "--es host_b64 $(ConvertTo-B64 $ProviderHost) --es user_b64 $(ConvertTo-B64 $ProviderUser) --es pass_b64 $(ConvertTo-B64 $ProviderPassword)"
    # The device's own shell merges the error output, which Windows PowerShell would treat as fatal.
    $out = (adb -s $Device shell "am start -n $Pkg/.ProviderSetupActivity $extras 2>&1") | Out-String
    if ($LASTEXITCODE -ne 0 -or $out -match "Error|Exception") {
        adb -s $Device shell am start -n "$Pkg/.MainActivity" | Out-Null
        Write-Host "MrunuTV is installed, but the provider couldn't be set. This needs a MrunuTV version that supports -ProviderHost; otherwise enter the provider on the TV in Settings > Source." -ForegroundColor Yellow
        exit 1
    }
} else {
    adb -s $Device shell am start -n "$Pkg/.MainActivity" | Out-Null
}
Write-Host "MrunuTV is installed and open on the Fire TV."
