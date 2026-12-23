# Installs LightSpeed on this PC as a Windows service, which is what lets it show admin prompts and the lock screen.
# Run it again to update: settings and paired phones stay. Windows asks for permission once per run.
# It belongs in the setup folder of the package that tools/package.py makes; "Install LightSpeed.cmd" there starts it.
#   powershell -ExecutionPolicy Bypass -File install-host.ps1 [-From <folder with sunshine.exe>]
#   powershell -ExecutionPolicy Bypass -File install-host.ps1 -Uninstall      # removes all of it, settings too
# Not for a PC that already has Vibepollo.
param([switch]$Uninstall, [string]$From = (Split-Path $PSScriptRoot),
      [string]$Log = "$env:TEMP\lightspeed-install.log", [switch]$Elevated)
$ErrorActionPreference = "Stop"
$target = "$env:ProgramFiles\LightSpeed"
$service = "ApolloService"   # the name is built into the service program
$menu = "$env:ProgramData\Microsoft\Windows\Start Menu\Programs\LightSpeed.lnk"
$entry = "HKLM:\SOFTWARE\Microsoft\Windows\CurrentVersion\Uninstall\LightSpeed"   # its line in Windows' list of apps
if (-not $Elevated) {
    Remove-Item $Log -ErrorAction SilentlyContinue
    $pass = "-NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File `"$PSCommandPath`" -From `"$From`" -Log `"$Log`" -Elevated"
    if ($Uninstall) { $pass += " -Uninstall" }
    try { Start-Process powershell -Verb RunAs -Wait -ArgumentList $pass } catch { "Not done: the Windows permission prompt was declined."; exit 1 }
    if (-not (Test-Path $Log)) { "Not done: the installer left no report."; exit 1 }
    $report = @(Get-Content $Log); $report | Where-Object { $_ -notin "OK", "no password yet" }
    if ($report[-1] -ne "OK") { exit 1 }
    if ($report -contains "no password yet") { & "$target\sunshine.exe" --shortcut }   # its page in the browser: choose a password, pair a phone
    exit 0
}
if (-not ([Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
    throw "Still no administrator rights after asking; stopping instead of asking again."
}
. "$PSScriptRoot\swap-program.ps1"
function Note($text) { Add-Content -Path $Log -Value $text -Encoding utf8 }
function Run($exe) { $ErrorActionPreference = "Continue"; & $exe @args 2>&1 | Out-Null; if ($LASTEXITCODE) { throw "$exe $($args[0]) failed ($LASTEXITCODE)" } }
function Remove-FromWindows {   # all but the program and its settings
    if (Get-Service $service -ErrorAction SilentlyContinue) { Run sc.exe delete $service }
    Get-NetFirewallRule -Group "LightSpeed" -ErrorAction SilentlyContinue | Remove-NetFirewallRule
    foreach ($left in $menu, $entry) { if (Test-Path $left) { Remove-Item $left -Recurse -Force } }
}
function Stop-LightSpeed {
    if (Get-Service $service -ErrorAction SilentlyContinue) { Stop-Service $service -Force }
    for ($i = 0; $i -lt 60; $i++) {
        $left = @(Get-Process sunshine, sunshinesvc, sunshine_display_helper -ErrorAction SilentlyContinue | Where-Object { $_.Path -like "$target\*" })
        if (-not $left) { return }
        if ($i -eq 40) { $left | Stop-Process -Force }
        Start-Sleep -Milliseconds 250
    }
    throw "LightSpeed is still running"
}
try {
    $existing = Get-CimInstance Win32_Service -Filter "Name='$service'"
    if ($existing -and $existing.PathName -notlike "*$target\*") { throw "Vibepollo or Apollo is installed here ($($existing.PathName)). Uninstall it first, the two can't be installed together." }
    if (-not $Uninstall -and -not $existing) {
        $other = Get-NetTCPConnection -LocalPort 47989 -State Listen -ErrorAction SilentlyContinue | ForEach-Object { (Get-Process -Id $_.OwningProcess).Name } | Select-Object -First 1
        if ($other) { throw "$other is running and uses the same connection as LightSpeed. Close or uninstall it first." }
    }
    if ($Uninstall) {
        Stop-LightSpeed
        Remove-FromWindows
        if (Test-Path $target) { Remove-Item $target -Recurse -Force }
        Note "uninstalled"; Note "OK"; exit
    }
    foreach ($file in "sunshine.exe", "tools\sunshinesvc.exe", "assets\web\index.html") {
        if (-not (Test-Path "$From\$file")) { throw "$From\$file is missing. Unpack the whole zip first." }
    }
    New-Item -ItemType Directory -Force "$target\config\credentials" | Out-Null
    # The key phones recognise this PC by: only Windows itself and administrators
    Run icacls.exe "$target\config\credentials" /inheritance:r /grant "*S-1-5-18:(OI)(CI)F" "*S-1-5-32-544:(OI)(CI)F"
    $conf = "$target\config\sunshine.conf"
    if (-not (Test-Path $conf)) {
        [IO.File]::WriteAllLines($conf, @(
            "sunshine_name = $env:COMPUTERNAME", "capture = ddx", "upnp = disabled",
            "lan_encryption_mode = 2", "wan_encryption_mode = 2", "origin_web_ui_allowed = pc",
            "virtual_display_mode = disabled", "dd_configuration_option = disabled",
            "dd_use_sunshine_virtual_display_driver = disabled", "update_check_interval = 0", "system_tray = disabled"))
    }
    if (-not $existing) {
        New-Service -Name $service -BinaryPathName "`"$target\tools\sunshinesvc.exe`"" -DisplayName "LightSpeed" -StartupType Automatic `
            -Description "Lets your own paired phones and tablets see and control this PC." | Out-Null
        $created = $true
    }
    Get-NetFirewallRule -Group "LightSpeed" -ErrorAction SilentlyContinue | Remove-NetFirewallRule
    foreach ($protocol in "TCP", "UDP") {   # home network and the owner's own Tailscale devices only
        New-NetFirewallRule -DisplayName "LightSpeed ($protocol)" -Group "LightSpeed" -Direction Inbound -Action Allow -Protocol $protocol `
            -Program "$target\sunshine.exe" -RemoteAddress LocalSubnet, "100.64.0.0/10", "fd7a:115c:a1e0::/48" | Out-Null
    }
    Swap-Program $From $target "sunshine.exe", "tools", "assets" { Stop-LightSpeed } { Start-Service $service }
    New-Item -ItemType Directory -Force "$target\setup" | Out-Null   # for uninstalling
    Copy-Item "$PSScriptRoot\install-host.ps1", "$PSScriptRoot\swap-program.ps1" "$target\setup"
    Get-ChildItem $target -Recurse -File -Include *.exe, *.dll, *.ps1 | Unblock-File   # they came from a download the owner chose to run
    $link = (New-Object -ComObject WScript.Shell).CreateShortcut($menu)
    $link.TargetPath = "$target\sunshine.exe"; $link.Arguments = "--shortcut"; $link.Description = "Pair a phone and change settings"; $link.Save()
    New-Item $entry -Force | Out-Null
    $about = @{ DisplayName = "LightSpeed"; DisplayIcon = "$target\sunshine.exe"; InstallLocation = $target; Publisher = "LightSpeed"
        UninstallString = "powershell.exe -NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File `"$target\setup\install-host.ps1`" -Uninstall" }
    foreach ($name in $about.Keys) { Set-ItemProperty $entry $name $about[$name] }
    foreach ($name in "NoModify", "NoRepair") { Set-ItemProperty $entry $name 1 -Type DWord }
    $state = "$target\config\sunshine_state.json"
    if (-not ((Test-Path $state) -and (Get-Content $state -Raw | ConvertFrom-Json).username)) { Note "no password yet" }
    Note "installed in $target"; Note "OK"
} catch {
    $why = $_.Exception.Message
    if ($created) { try { Stop-LightSpeed; Remove-FromWindows } catch { $why += "; $($_.Exception.Message)" } }   # nothing half-installed that starts with Windows
    Note "FAILED: $why"
}
