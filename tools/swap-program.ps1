# Used by install-host.ps1 and deploy-host.ps1: replaces parts of an installed program so that a working one is always left.
# The new parts are copied and checked while the old program still runs. If the new one doesn't answer, the old one comes back.
function Swap-Program([string]$From, [string]$Target, [string[]]$Parts, [scriptblock]$Stop, [scriptblock]$Start) {
    # tools/daily.py puts it the same way: quick to build, slower to run
    if (Select-String -Path "$From\sunshine.exe" -Pattern "LIGHTSPEED DAY-TO-DAY BUILD" -SimpleMatch -Quiet) {
        throw "$From\sunshine.exe is a day-to-day build, which is slower. Build the real one: python tools/build.py host --release"
    }
    foreach ($part in $Parts) {
        foreach ($left in "new", "bad") { Remove-Item "$Target\$part.$left" -Recurse -Force -ErrorAction SilentlyContinue }
        # Left by a run that was cut off: the only part that is known to work
        if (Test-Path "$Target\$part.old") {
            if (Test-Path "$Target\$part") { Rename-Item "$Target\$part" "$part.bad" }
            Rename-Item "$Target\$part.old" $part
        }
        Copy-Item "$From\$part" "$Target\$part.new" -Recurse -Force
        $want = @(Get-Files "$From\$part"); $have = @(Get-Files "$Target\$part.new")
        if (-not $want -or $want.Count -ne $have.Count -or ($want | Measure-Object Length -Sum).Sum -ne ($have | Measure-Object Length -Sum).Sum) { throw "$part wasn't copied whole" }
    }
    $first = -not ($Parts | Where-Object { Test-Path "$Target\$_" })
    try {
        & $Stop
        foreach ($part in $Parts) {
            if (Test-Path "$Target\$part") { Rename-Item "$Target\$part" "$part.old" }
            Rename-Item "$Target\$part.new" $part
        }
        & $Start
        if (-not (Wait-Answer $Target)) { throw "the new program doesn't answer" }
        # Not needed now. Under this name nothing that can't be deleted is taken for the good one next time
        foreach ($part in $Parts) { if (Test-Path "$Target\$part.old") { Rename-Item "$Target\$part.old" "$part.bad" -ErrorAction SilentlyContinue } }
    } catch {
        $why = $_.Exception.Message
        try { & $Stop } catch {}
        if ($first) {   # nothing to go back to. The next try is a first install again
            foreach ($part in $Parts) { if (Test-Path "$Target\$part") { Rename-Item "$Target\$part" "$part.bad" -ErrorAction SilentlyContinue } }
            throw $why
        }
        foreach ($part in $Parts) {
            if (-not (Test-Path "$Target\$part.old")) { continue }
            try {   # renamed, not deleted: that works even for a file still in use
                if (Test-Path "$Target\$part") { Rename-Item "$Target\$part" "$part.bad" }
                Rename-Item "$Target\$part.old" $part
            } catch { $why += "; the old $part isn't back: $($_.Exception.Message)" }
        }
        try { & $Start } catch { $why += "; $($_.Exception.Message)" }
        throw "$why. The old program $(if (Wait-Answer $Target) { 'is running again' } else { 'does not answer either' })"
    } finally {
        foreach ($part in $Parts) { foreach ($left in "new", "bad") { Remove-Item "$Target\$part.$left" -Recurse -Force -ErrorAction SilentlyContinue } }
    }
}

# All files in $Path, also those behind a folder that is only a link: a build links to the shaders in the source code
function Get-Files([string]$Path) {
    Get-ChildItem $Path -Recurse -File
    Get-ChildItem $Path -Recurse -Directory | Where-Object LinkType | ForEach-Object { Get-ChildItem "$($_.FullName)\" -Recurse -File }
}

# Whether the program installed in $Target, and not another one, answers a phone's first question at the address its settings give it
function Wait-Answer([string]$Target) {
    $port = 47989; $address = "127.0.0.1"
    foreach ($line in Get-Content "$Target\config\sunshine.conf" -ErrorAction SilentlyContinue) {
        if ($line -match '^\s*port\s*=\s*(\d+)\s*(#|$)') { $port = $Matches[1] }
        if ($line -match '^\s*bind_address\s*=\s*([0-9a-fA-F.:]+)') { $address = if ($Matches[1] -like "*:*") { "[$($Matches[1])]" } else { $Matches[1] } }
    }
    $until = (Get-Date).AddMinutes(2)   # a PC that is busy with other things has needed 70 seconds
    while ((Get-Date) -lt $until) {
        try {
            $answers = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction Stop | ForEach-Object { (Get-Process -Id $_.OwningProcess).Path }
            if ($answers -contains "$Target\sunshine.exe" -and
                (Invoke-WebRequest "http://${address}:$port/serverinfo" -UseBasicParsing -TimeoutSec 2).StatusCode -eq 200) { return $true }
        } catch {}
        Start-Sleep -Milliseconds 500
    }
    $false
}
