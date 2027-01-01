<#
.SYNOPSIS
    Build BaritoneGUI for a specific Minecraft version.

.DESCRIPTION
    Wraps the Gradle wrapper. Legacy targets (1.20.x - 1.21.11) are built by the
    root Yarn project with automatic source-tree selection (src / src-v2).
    Modern targets (26.x) are built by the `modern` subproject from src-v3.
    Sources are mirrored to an ASCII temp directory for legacy builds so Gradle
    never has to scan a non-ASCII project path.

.PARAMETER ProjRoot
    Project root (defaults to the directory this script lives in).

.PARAMETER Target
    Minecraft version to build, e.g. 1.21.1, 1.21.11, 26.1, 26.3. Default: 1.21.1.

.PARAMETER MirrorRoot
    Where to mirror the legacy sources. Defaults to "$env:TEMP\baritonegui-mirror".
    Set to '' to read straight from the project tree (only safe when the project
    path is ASCII).

.PARAMETER Jdk
    Optional JDK home. When set, JAVA_HOME is pointed at it before building.
    Use JDK 25 for every target (Loom 1.20.2 runs on Java 25; legacy targets
    are still compiled with --release 21).
#>
param(
    [string]$ProjRoot = $PSScriptRoot,
    [string]$Target   = "1.21.1",
    [string]$MirrorRoot = "",
    [string]$Jdk      = ""
)

$enc = New-Object System.Text.UTF8Encoding($false)

if ($ProjRoot -eq "") { $ProjRoot = $PSScriptRoot }
$ProjRoot = Resolve-Path $ProjRoot

# ---- Mod version (single source of truth) --------------------------------
$modVersion = "1.0.0"
$propsFile = Join-Path $ProjRoot "gradle.properties"
if (Test-Path $propsFile) {
    foreach ($line in Get-Content $propsFile) {
        if ($line -match '^\s*mod_version\s*=\s*(.+?)\s*$') { $modVersion = $Matches[1] }
    }
}
Write-Host "MOD_VERSION=$modVersion"

$isModern = $Target.StartsWith('26.')

# ---- Pick the Java source tree (legacy only) ------------------------------
$useV2 = $false
if ($Target -match '^1\.21\.(\d+)$') {
    if ([int]$Matches[1] -ge 9) { $useV2 = $true }
}
$srcTree = if ($isModern) { 'src-v3' } else { if ($useV2) { 'src-v2' } else { 'src' } }
Write-Host "SOURCE_TREE=$srcTree for $Target"

# ---- Optional JDK --------------------------------------------------------
if ($Jdk -ne "") {
    $env:JAVA_HOME = $Jdk
    $env:PATH = "$Jdk\bin;" + $env:PATH
}

# ---- Best-effort: clear stale Loom cache locks ---------------------------
Remove-Item "$env:USERPROFILE\.gradle\caches\fabric-loom\*.lock" -Force -ErrorAction SilentlyContinue

$env:JAVA_TOOL_OPTIONS = "-Dfile.encoding=UTF-8 -Dsun.jnu.encoding=UTF-8"
$env:ORG_GRADLE_PROJECT_target = $Target
$gradlew = Join-Path $ProjRoot "gradlew.bat"
$buildDir = ""

if ($isModern) {
    # Minecraft 26.x uses the unobfuscated, no-remap `modern` project.
    & $gradlew -p "$ProjRoot\modern" clean build --no-daemon --console=plain --stacktrace *>&1 | Tee-Object -FilePath "$ProjRoot\build_$Target.log"
    $ec = $LASTEXITCODE
    $buildDir = Join-Path $ProjRoot "modern\build\libs"
} else {
    if ($MirrorRoot -eq "") { $MirrorRoot = Join-Path $env:TEMP "baritonegui-mirror" }
    $mirrorJava = Join-Path $MirrorRoot "main\java"
    $mirrorRes  = Join-Path $MirrorRoot "main\resources"
    $mirrorCommon = Join-Path $MirrorRoot "common\java"
    if (Test-Path $MirrorRoot) { Remove-Item $MirrorRoot -Recurse -Force }
    New-Item -ItemType Directory -Path $mirrorJava -Force | Out-Null
    New-Item -ItemType Directory -Path $mirrorRes  -Force | Out-Null
    New-Item -ItemType Directory -Path $mirrorCommon -Force | Out-Null
    Copy-Item "$ProjRoot\$srcTree\main\java\*" $mirrorJava -Recurse -Force
    Copy-Item "$ProjRoot\src\main\resources\*" $mirrorRes  -Recurse -Force
    Copy-Item "$ProjRoot\src-common\main\java\*" $mirrorCommon -Recurse -Force
    $env:ORG_GRADLE_PROJECT_srcTree = $srcTree
    $env:ORG_GRADLE_PROJECT_mirrorRoot = $MirrorRoot
    & $gradlew -p $ProjRoot clean build --no-daemon --console=plain --stacktrace *>&1 | Tee-Object -FilePath "$ProjRoot\build_$Target.log"
    $ec = $LASTEXITCODE
    $buildDir = Join-Path $ProjRoot "build\libs"
}
Write-Host "BUILD_$Target`_EXIT=$ec"

# ---- Publish the artifact on success -------------------------------------
if ($ec -eq 0) {
    $jarName = "baritonegui-$Target-$modVersion.jar"
    $jar = Join-Path $buildDir $jarName
    if (Test-Path $jar) {
        if (-not (Test-Path "$ProjRoot\release")) { New-Item -ItemType Directory -Path "$ProjRoot\release" -Force | Out-Null }
        Copy-Item $jar "$ProjRoot\release\" -Force
        Write-Host "COPIED $jarName -> release/"
    } else {
        Write-Host "WARN: build reported success but jar not found: $jar"
    }
}
