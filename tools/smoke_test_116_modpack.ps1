$ErrorActionPreference = "Stop"

$mcRoot = "D:\Program Files\MineCraft\game-files"
$srcProfileDir = "D:\Program Files\MineCraft\profiles\default\neoforge-21.1.268"
$projDir = "D:\AI\Claude\MineMod\Silicon Age NeoForge 1.21.1"
$smokeGameDir = "$projDir\run\modpack-smoke"
$smokeModsDir = "$smokeGameDir\mods"
$libDir = "$mcRoot\libraries"
$saJar = "$projDir\build\libs\SiliconAge-1.21.1-0.3.0-alpha.jar"

if (!(Test-Path $saJar)) {
    throw "Missing built SiliconAge JAR: $saJar"
}

New-Item -ItemType Directory -Force -Path $smokeModsDir | Out-Null

# Ensure NTFS hardlinks to all 116 modpack jars (0 bytes extra disk, untouched launcher profile)
$linkedCount = 0
Get-ChildItem "$srcProfileDir\mods" -Filter "*.jar" -File | ForEach-Object {
    $dst = Join-Path $smokeModsDir $_.Name
    if (!(Test-Path $dst)) {
        New-Item -ItemType HardLink -Path $dst -Target $_.FullName | Out-Null
    }
    $linkedCount++
}

# Overwrite single fixed filename in-place (zero deletions needed across phases)
Copy-Item -Force -Path $saJar -Destination (Join-Path $smokeModsDir "SiliconAge-1.21.1-dev.jar")
Write-Host "Prepared modpack-smoke/mods: $linkedCount modpack jars + SiliconAge-1.21.1-dev.jar"

$java = "$mcRoot\runtime\mojang\java-runtime-delta\windows-x64\java-runtime-delta\bin\java.exe"
if (!(Test-Path $java)) {
    $java = "C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot\bin\java.exe"
}

$nfJson = Get-Content "$mcRoot\versions\neoforge-21.1.268\neoforge-21.1.268.json" -Raw | ConvertFrom-Json
$mcJson = Get-Content "$mcRoot\versions\1.21.1\1.21.1.json" -Raw | ConvertFrom-Json
$nativesDir = "$srcProfileDir\.launcher\natives-smoketest"
New-Item -ItemType Directory -Force -Path $nativesDir | Out-Null

$seen = @{}
$cpList = New-Object System.Collections.Generic.List[string]
foreach ($manifest in @($nfJson, $mcJson)) {
    foreach ($lib in $manifest.libraries) {
        if ($lib.rules) {
            $allow = $false
            foreach ($r in $lib.rules) {
                $match = (!$r.os) -or ($r.os.name -eq "windows")
                if ($match) { $allow = ($r.action -eq "allow") }
            }
            if (!$allow) { continue }
        }
        $parts = ($lib.name -split '@')[0] -split ':'
        $key = if ($parts.Count -ge 4) { "$($parts[0]):$($parts[1]):$($parts[3])" } else { "$($parts[0]):$($parts[1])" }
        if ($seen.ContainsKey($key)) { continue }
        $seen[$key] = $true
        if ($lib.downloads -and $lib.downloads.artifact -and $lib.downloads.artifact.path) {
            $p = Join-Path $libDir ($lib.downloads.artifact.path -replace '/', '\')
            if (Test-Path $p) { $cpList.Add($p) }
        }
    }
}
$cpList.Add("$mcRoot\versions\1.21.1\1.21.1.jar")
$cpStr = $cpList -join ";"

$modulePath = @(
    "$libDir\cpw\mods\bootstraplauncher\2.0.2\bootstraplauncher-2.0.2.jar",
    "$libDir\cpw\mods\securejarhandler\3.0.8\securejarhandler-3.0.8.jar",
    "$libDir\org\ow2\asm\asm-commons\9.10.1\asm-commons-9.10.1.jar",
    "$libDir\org\ow2\asm\asm-util\9.10.1\asm-util-9.10.1.jar",
    "$libDir\org\ow2\asm\asm-analysis\9.10.1\asm-analysis-9.10.1.jar",
    "$libDir\org\ow2\asm\asm-tree\9.10.1\asm-tree-9.10.1.jar",
    "$libDir\org\ow2\asm\asm\9.10.1\asm-9.10.1.jar",
    "$libDir\net\neoforged\JarJarFileSystems\0.4.1\JarJarFileSystems-0.4.1.jar"
) -join ";"

function Quote-Arg([string]$a) {
    if ($a.Length -eq 0) { return '""' }
    if ($a -match '[\s"]') { return '"' + ($a -replace '"', '\"') + '"' }
    return $a
}

$argsList = @(
    "-Xmx6G",
    "-XX:+UseG1GC",
    "-Djava.library.path=$nativesDir",
    "-Djava.net.preferIPv6Addresses=system",
    "-DignoreList=client-extra,neoforge-21.1.268.jar,1.21.1.jar",
    "-DlibraryDirectory=$libDir",
    "-p", $modulePath,
    "--add-modules", "ALL-MODULE-PATH",
    "--add-opens", "java.base/java.util.jar=cpw.mods.securejarhandler",
    "--add-opens", "java.base/java.lang.invoke=cpw.mods.securejarhandler",
    "--add-exports", "java.base/sun.security.util=cpw.mods.securejarhandler",
    "--add-exports", "jdk.naming.dns/com.sun.jndi.dns=java.naming",
    "-cp", $cpStr,
    "cpw.mods.bootstraplauncher.BootstrapLauncher",
    "--username", "SiliconSmoke",
    "--version", "neoforge-21.1.268",
    "--gameDir", $smokeGameDir,
    "--assetsDir", "$mcRoot\assets",
    "--assetIndex", "17",
    "--uuid", "00000000-0000-0000-0000-000000000001",
    "--accessToken", "0",
    "--userType", "legacy",
    "--versionType", "release",
    "--fml.neoForgeVersion", "21.1.268",
    "--fml.fmlVersion", "4.0.45",
    "--fml.mcVersion", "1.21.1",
    "--fml.neoFormVersion", "20240808.144430",
    "--launchTarget", "forgeclient"
)

$argLine = ($argsList | ForEach-Object { Quote-Arg $_ }) -join " "
$crashDir = "$smokeGameDir\crash-reports"
$beforeCrashes = if (Test-Path $crashDir) { @(Get-ChildItem $crashDir -File).Count } else { 0 }
$logFile = "$smokeGameDir\logs\latest.log"
$startMark = Get-Date

$psi = New-Object System.Diagnostics.ProcessStartInfo
$psi.FileName = $java
$psi.Arguments = $argLine
$psi.WorkingDirectory = $smokeGameDir
$psi.UseShellExecute = $false
$psi.RedirectStandardOutput = $false
$psi.RedirectStandardError = $false

$proc = [System.Diagnostics.Process]::Start($psi)
Write-Host "Started NeoForge 21.1.268 client PID=$($proc.Id) with 117 mods..."

$reachedMenu = $false
$sawSiliconAge = $false
$deadline = (Get-Date).AddSeconds(160)

while ((Get-Date) -lt $deadline) {
    Start-Sleep -Seconds 3
    if ((Test-Path $logFile) -and ((Get-Item $logFile).LastWriteTime -ge $startMark.AddSeconds(-2))) {
        $logText = Get-Content $logFile -Raw -ErrorAction SilentlyContinue
        if ($logText -match '\[Silicon Age\] Bootstrapping NeoForge 1\.21\.1 core') {
            $sawSiliconAge = $true
        }
        if ($logText -match 'Sound engine started' -and $logText -match 'Created: .*gui\.png-atlas') {
            $reachedMenu = $true
            break
        }
    }
    if ($proc.HasExited) {
        break
    }
}

if (!$proc.HasExited) {
    Stop-Process -Id $proc.Id -Force -ErrorAction SilentlyContinue
}

$afterCrashes = if (Test-Path $crashDir) { @(Get-ChildItem $crashDir -File).Count } else { 0 }
$newCrashes = $afterCrashes - $beforeCrashes

Write-Host "=== SMOKE TEST SUMMARY ==="
Write-Host "SiliconAgeLoaded=$sawSiliconAge"
Write-Host "ReachedMenu=$reachedMenu"
Write-Host "NewCrashReports=$newCrashes"
Write-Host "SiliconAgeTextureWarnings=$((Select-String -Path $logFile -Pattern 'Missing textures in model siliconage:' -ErrorAction SilentlyContinue | Measure-Object).Count)"

if (Test-Path $logFile) {
    Select-String -Path $logFile -Pattern "Silicon Age|siliconage" | Select-Object -First 20 | ForEach-Object { $_.Line }
}

if (!$sawSiliconAge -or !$reachedMenu -or $newCrashes -gt 0) {
    exit 1
}
