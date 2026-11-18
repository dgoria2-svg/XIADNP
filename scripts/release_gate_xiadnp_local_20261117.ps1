# Precal DNP / XIADNP -- local Windows testers gate.
# Builds and verifies the .uitest QA binary; NEVER signs or publishes a Play release.
# No app code, patient data or production credentials are modified.
$ErrorActionPreference = "Stop"
Set-StrictMode -Version Latest
$root = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
Push-Location $root
$failed = $false
$notes = New-Object System.Collections.Generic.List[string]
$reportDirectory = Join-Path $root "app\build\reports\release-gate"
$reportPath = Join-Path $reportDirectory "XIADNP_TESTERS_GATE.txt"

function Note([string] $line) {
    Write-Host $line
    $script:notes.Add($line)
}

function GradleStep([string] $title, [string[]] $tasks) {
    Note "STEP: $title"
    & (Join-Path $root "gradlew.bat") @tasks "--no-daemon" "--stacktrace" "--console=plain"
    if ($LASTEXITCODE -ne 0) {
        throw "FAILED: $title (Gradle exit $LASTEXITCODE)"
    }
    Note "PASS: $title"
}

try {
    if (-not (Test-Path (Join-Path $root "gradlew.bat"))) {
        throw "Missing gradlew.bat. Run from a complete XIADNP checkout."
    }
    $branchName = (& git branch --show-current)
    if ($LASTEXITCODE -ne 0) { throw "Could not read git branch." }
    $commit = (& git rev-parse HEAD)
    if ($LASTEXITCODE -ne 0) { throw "Could not read git commit." }
    $dirty = @(& git status --porcelain --untracked-files=no)
    if ($LASTEXITCODE -ne 0) { throw "Could not check git worktree." }
    if ($dirty.Count -gt 0 -and -not [string]::IsNullOrWhiteSpace(($dirty -join ""))) {
        throw "Tracked local changes exist. Preserve them before validating a frozen candidate."
    }
    Note "PRECAL DNP / XIADNP - LOCAL TESTERS RELEASE GATE"
    Note ("Date: " + (Get-Date).ToString("yyyy-MM-dd HH:mm:ss zzz"))
    Note "Branch: $branchName"
    Note "Commit: $commit"
    Note "Target: DEBUG + R8 QA (signed with local DEBUG key; NOT Play production)"
    GradleStep "Debug compilation + all unit tests" @(":app:assembleDebug", ":app:testDebugUnitTest")
    GradleStep "R8 minified QA APK" @(":app:assembleR8Qa")
    GradleStep "R8 QA Android Lint" @(":app:lintR8Qa")

    $apkDir = Join-Path $root "app\build\outputs\apk\r8Qa"
    $apks = @(Get-ChildItem -Path $apkDir -Filter "*.apk" -File -ErrorAction Stop)
    if ($apks.Count -ne 1) { throw "Expected one R8 QA APK; found $($apks.Count)." }
    $apk = $apks[0]
    $hash = (Get-FileHash -Algorithm SHA256 -Path $apk.FullName).Hash
    Note "APK: $($apk.FullName)"
    Note "APK bytes: $($apk.Length)"
    Note "APK SHA256: $hash"

    $mapPath = Join-Path $root "app\build\outputs\mapping\r8Qa\mapping.txt"
    if (-not (Test-Path $mapPath)) { throw "R8 mapping missing: $mapPath" }
    $mapping = Get-Item $mapPath
    Note "R8 mapping: $($mapping.FullName)"
    Note "R8 mapping bytes: $($mapping.Length)"
    Note ("R8 mapping SHA256: " + (Get-FileHash -Algorithm SHA256 -Path $mapPath).Hash)
    Note "RESULT: PASS (local build and static/tests only; device and Play not verified)"
} catch {
    $failed = $true
    Note ("RESULT: FAIL - " + $_.Exception.Message)
} finally {
    New-Item -ItemType Directory -Path $reportDirectory -Force | Out-Null
    $notes | Set-Content -Path $reportPath -Encoding UTF8
    Write-Host "Gate report: $reportPath"
    Pop-Location
}
if ($failed) { exit 1 } else { exit 0 }
