$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = New-Object System.Text.UTF8Encoding($false)
$taskRoot = $PSScriptRoot
$script:report = Join-Path $taskRoot 'connection-report.txt'
Set-Content -LiteralPath $script:report -Value 'RideKit 0.2.0-test connection / install report' -Encoding UTF8
function Say([string] $Text) {
    Write-Host $Text
    Add-Content -LiteralPath $script:report -Value $Text -Encoding UTF8
}
$adb = Join-Path $taskRoot 'platform-tools\adb.exe'
function Run-Adb([string[]] $Arguments) {
    $oldPreference = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    $lines = & $adb @Arguments 2>&1
    $nativeExit = $LASTEXITCODE
    $ErrorActionPreference = $oldPreference
    $text = ($lines | ForEach-Object { $_.ToString() }) -join "`n"
    if ($nativeExit -ne 0) { throw "ADB failed ($nativeExit): $text" }
    return $text
}
try {
    Say 'Preparing RideKit. Keep the phone unlocked and connected by USB.'
    Say 'Allow the USB debugging prompt on your phone if it appears.'
    if (!(Test-Path -LiteralPath $adb)) { throw 'adb.exe is missing. Extract the entire ZIP first.' }
    $hashes = Get-Content -LiteralPath (Join-Path $taskRoot 'checksums.json') -Raw | ConvertFrom-Json
    foreach ($property in $hashes.PSObject.Properties) {
        $path = Join-Path $taskRoot $property.Name
        if (!(Test-Path -LiteralPath $path)) { throw "Missing file: $($property.Name). Extract the whole ZIP." }
        $actual = (Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash.ToLowerInvariant()
        if ($actual -ne $property.Value) { throw "Checksum mismatch: $($property.Name). Download and extract again." }
    }
    $null = Run-Adb -Arguments @('start-server')
    $serial = $null
    for ($attempt = 0; $attempt -lt 30; $attempt++) {
        $deviceList = Run-Adb -Arguments @('devices')
        $ready = @($deviceList -split "`r?`n" | Where-Object { $_ -match '^\S+\s+device\s*$' })
        if ($ready.Count -gt 1) { throw 'More than one Android device is connected. Disconnect the other devices / emulators and run again.' }
        if ($ready.Count -eq 1) { $serial = ($ready[0] -split '\s+')[0]; break }
        if ($attempt -eq 0) {
            Say 'Waiting for USB debugging authorization (up to 60 seconds)...'
            if ($deviceList -match 'unauthorized') { Say 'Phone detected, but not authorized. Tap Allow on the phone.' }
        }
        Start-Sleep -Seconds 2
    }
    if (!$serial) {
        throw 'No authorized device. Check USB debugging, unlock the phone, accept the prompt, try a data-capable USB cable / File Transfer mode, and check the Windows Android USB driver.'
    }
    $model = Run-Adb -Arguments @('-s', $serial, 'shell', 'getprop', 'ro.product.model')
    $android = Run-Adb -Arguments @('-s', $serial, 'shell', 'getprop', 'ro.build.version.release')
    $api = Run-Adb -Arguments @('-s', $serial, 'shell', 'getprop', 'ro.build.version.sdk')
    Say "Connected model: $($model.Trim()); Android: $($android.Trim()); API: $($api.Trim())"
    if ([int]$api.Trim() -lt 30) { throw 'This build requires Android 11 or later.' }
    $fitness = Run-Adb -Arguments @('-s', $serial, 'shell', 'pm', 'list', 'packages', 'com.xiaomi.wearable')
    $gadget = Run-Adb -Arguments @('-s', $serial, 'shell', 'pm', 'list', 'packages', 'nodomain.freeyourgadget.gadgetbridge')
    Say "Mi Fitness installed: $($fitness -match 'package:com.xiaomi.wearable')"
    Say "Gadgetbridge installed: $($gadget -match 'package:nodomain.freeyourgadget.gadgetbridge')"
    Say 'Installing the phone app. Confirm installation on the phone if requested.'
    $result = Run-Adb -Arguments @('-s', $serial, 'install', '-r', (Join-Path $taskRoot 'RideKit-0.2.0-test.apk'))
    Say $result
    if ($result -notmatch '(?m)^Success\s*$') { throw 'ADB did not confirm installation success.' }
    $null = Run-Adb -Arguments @('-s', $serial, 'shell', 'mkdir', '-p', '/sdcard/Download/RideKit')
    $null = Run-Adb -Arguments @('-s', $serial, 'push', (Join-Path $taskRoot 'RideKit-Band7-0.2.0-test.bin'), '/sdcard/Download/RideKit/RideKit-Band7-0.2.0-test.bin')
    $result = Run-Adb -Arguments @('-s', $serial, 'shell', 'am', 'start', '-n', 'cn.william.ridekit/.MainActivity')
    Say $result
    Say 'DONE: phone app installed; band BIN copied to Download/RideKit.'
    Say 'The band app is NOT installed yet. No pairing or vendor app settings were changed.'
    Say 'On phone: allow precise location and notifications, then tap the test notification button.'
    Say 'In Gadgetbridge: configure BLE Intent API and target package cn.william.ridekit as explained in INSTALL.txt.'
    Say 'If update fails with a signature mismatch, export old tracks first. This script never uninstalls apps.'
} catch {
    Say "ERROR: $($_.Exception.Message)"
    Say 'If Xiaomi reports INSTALL_FAILED_USER_RESTRICTED, confirm the phone installation dialog and check Developer options > Install via USB. This option may require Xiaomi account verification.'
    Say 'No bootloader unlock, root, factory reset, or firmware flash is needed.'
    Say 'Send connection-report.txt back in the chat for troubleshooting.'
    exit 1
}
