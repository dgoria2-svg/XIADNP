# Precal DNP: first real package candidate for Google Play INTERNAL TESTING.
# This tool never signs, uploads, edits credentials, edits versionCode or deletes files.
# PowerShell 5.1+; use -InspectOnly AFTER Android Studio produces a SIGNED release AAB.
param([switch]$InspectOnly)

$ErrorActionPreference = "Stop"
Set-StrictMode -Version Latest
$root = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$reportDir = Join-Path $root "app\build\reports\production-candidate"
$reportPath = Join-Path $reportDir $(if ($InspectOnly) { "XIADNP_PLAY_AAB_SIGNATURE_INSPECTION.txt" } else { "XIADNP_PLAY_INTERNAL_GATE.txt" })
$notes = New-Object System.Collections.Generic.List[string]
$blockers = New-Object System.Collections.Generic.List[string]
function Note([string]$line) {
    Write-Host $line
    $script:notes.Add($line)
}
function Block([string]$code) {
    $script:blockers.Add($code)
    Note "BLOCKER: $code"
}
function Check([bool]$ok,[string]$name) {
    if ($ok) { Note "PASS: $name" }
    else { Block $name }
}
function GetUtf8([string]$path) {
    if (-not (Test-Path -LiteralPath $path -PathType Leaf)) {
        throw "Missing required file: $path"
    }
    return [IO.File]::ReadAllText($path,[Text.Encoding]::UTF8)
}
function Gradle([string]$label,[string[]]$tasks) {
    Note "STEP: $label"
    & (Join-Path $root "gradlew.bat") @tasks "--no-daemon" "--no-configuration-cache" "--console=plain"
    if ($LASTEXITCODE -eq 0) { Note "PASS: $label" }
    else { Block ("Gradle failed: " + $label + " (exit " + $LASTEXITCODE + ")") }
}
Push-Location $root
try {
    Note "XIADNP - GOOGLE PLAY INTERNAL PRODUCTION CANDIDATE GATE"
    Note ("Date: " + (Get-Date -Format "yyyy-MM-dd HH:mm:ss zzz"))
    $branch = (& git branch --show-current).Trim()
    $commit = (& git rev-parse HEAD).Trim()
    Note "Branch: $branch"
    Note "Commit: $commit"
    $trackedChanges = @(& git status --porcelain --untracked-files=no)
    Check (-not $trackedChanges) "No uncommitted tracked files"
    if ($trackedChanges) { Note "STOP: Preserve local tracked changes before a reproducible production build." }

    $gradle = GetUtf8 (Join-Path $root "app\build.gradle.kts")
    $manifest = GetUtf8 (Join-Path $root "app\src\main\AndroidManifest.xml")
    $releaseFirebase = GetUtf8 (Join-Path $root "app\src\release\res\values\firebase_services_3250.xml")
    $debugFirebase = GetUtf8 (Join-Path $root "app\src\debug\res\values\firebase_services_3250.xml")
    $analytics = GetUtf8 (Join-Path $root "app\src\main\java\com\dg\precaldnp\analytics\PrecalAnalytics3250.kt")
    $plans = GetUtf8 (Join-Path $root "app\src\main\java\com\dg\precaldnp\ui\PlansActivity3250.kt")
    $catalog = GetUtf8 (Join-Path $root "app\src\main\java\com\dg\precaldnp\monetization\PlansCatalog3250.kt")
    $workmatch = GetUtf8 (Join-Path $root "app\src\main\java\com\dg\precaldnp\ui\WorkMaskPrecalMatch3250.kt")

    Check ($gradle -match 'applicationId\s*=\s*"com\.dg\.precaldnp"') "Real Play package com.dg.precaldnp"
    Check ($gradle -match 'targetSdk\s*=\s*36\b') "Android target API 36"
    Check ($gradle -match 'versionCode\s*=\s*(\d+)') "versionCode declared"
    $versionCode = if ($gradle -match 'versionCode\s*=\s*(\d+)') { $Matches[1] } else { "UNKNOWN" }
    $versionName = if ($gradle -match 'versionName\s*=\s*"([^"]+)"') { $Matches[1] } else { "UNKNOWN" }
    Note "AAB versionCode=$versionCode versionName=$versionName; verify available and > previously uploaded codes in Play Console."
    Check ($gradle -match '(?s)release\s*\{[^}]*isMinifyEnabled\s*=\s*true[^}]*isShrinkResources\s*=\s*true') "Release R8 and resource shrink enabled"
    Check ($manifest -match 'com\.dg\.precaldnp\.ui\.WelcomeActivity') "Production launcher declared"

    $appIdPattern = '<string\s+name="google_app_id"[^>]*>([^<]+)</string>'
    $releaseId = [regex]::Match($releaseFirebase,$appIdPattern)
    $debugId = [regex]::Match($debugFirebase,$appIdPattern)
    Check ($releaseId.Success -and -not [string]::IsNullOrWhiteSpace($releaseId.Groups[1].Value)) "Firebase RELEASE app id present"
    Check ($debugId.Success -and $releaseId.Success -and
        $debugId.Groups[1].Value -ne $releaseId.Groups[1].Value) "Firebase RELEASE separated from debug"
    Check ($analytics.Contains('FirebaseAnalytics.getInstance') -and
        $analytics.Contains('setChannel3250') -and
        $analytics.Contains('logEvent')) "Firebase Analytics event instrumentation present"
    Note "EXTERNAL VERIFICATION REQUIRED: Firebase DebugView must receive real PLAY package events and user property canal_app=play."
    Note "EXTERNAL VERIFICATION REQUIRED: Google Play Console Android Vitals / crash and ANR after tester installation."

    Check ($catalog.Contains('"precaldnp_precal"') -and
        $catalog.Contains('"precaldnp_completo"') -and
        $catalog.Contains('"monthly"') -and $catalog.Contains('"annual"')) "Google Play product and base-plan IDs defined"
    Check ($plans.Contains('queryProductDetailsAsync') -and
        $plans.Contains('formattedPrice') -and
        -not $plans.Contains('plans_price_note')) "Plans retrieve Play pricing without USD placeholders"
    Check (-not $workmatch.Contains('saveJson(ctx')) "Active WorkMatch no longer writes audit JSON"
    Note "COMMERCIAL: No purchase checkout or verified entitlement is enabled; INTERNAL measurement testing only."
    Note "PRODUCTION BLOCKER (business): Play purchaseToken verification, ACK, restore, renewal, revocation, quotas and RTDN are not integrated."
    Note "EXTERNAL VERIFICATION REQUIRED: check all four plan prices and currency when installed via Play internal track."

    if (-not $InspectOnly -and -not $trackedChanges) {
        Gradle "Full unit test suite" @(":app:testDebugUnitTest")
        Gradle "R8 production lint" @(":app:lintRelease")
        Gradle "Release AAB assembly (MAY BE UNSIGNED)" @(":app:bundleRelease")
    } else {
        Note "STEP: No builds executed (InspectOnly or tracked changes)."
    }

    $aabPath = Join-Path $root "app\build\outputs\bundle\release\app-release.aab"
    if (Test-Path -LiteralPath $aabPath -PathType Leaf) {
        $aab = Get-Item -LiteralPath $aabPath
        Note ("AAB: " + $aab.FullName)
        Note ("AAB bytes: " + $aab.Length)
        Note ("AAB SHA256: " + (Get-FileHash -LiteralPath $aabPath -Algorithm SHA256).Hash)
        $jarsigner = Get-Command "jarsigner.exe" -ErrorAction SilentlyContinue
        if ($null -eq $jarsigner) { $jarsigner = Get-Command "jarsigner" -ErrorAction SilentlyContinue }
        if ($null -eq $jarsigner) {
            Block "jarsigner not found; cannot verify AAB upload signature"
        } else {
            # Upload certificates are normally self-signed: jarsigner -strict can
            # reject an otherwise correctly signed bundle on certificate-chain
            # warnings alone. Verify the archive's signed entry integrity here;
            # Play Console separately validates the registered upload identity.
            $verifyText = (& $jarsigner.Source -verify $aabPath 2>&1 | Out-String)
            $verifyExit = $LASTEXITCODE
            # Caution: jarsigner exits 0 for an UNSIGNED archive too!
            # Require the positive "jar verified." message and exit 0.
            if ($verifyExit -eq 0 -and $verifyText -match 'jar verified\.') {
                Note "PASS: AAB JAR signature integrity verified (Play upload certificate not independently confirmed)"
            } else {
                Block "AAB unsigned or verification failed; generate a SIGNED Android App Bundle with the registered Play upload key"
            }
        }
    } else {
        Block "Release AAB not found"
    }
    Note "EXTERNAL VERIFICATION REQUIRED: upload key certificate and versionCode accepted by Play Console."
    Note "EXTERNAL VERIFICATION REQUIRED: testers install from Play; end-to-end Precal -> Face -> BOX -> Results -> PDF+OMA."
    Note "EXTERNAL VERIFICATION REQUIRED: compare PDF geometry and OMA BRGSIZ/DBL against measured frame."
    if ($blockers.Count -eq 0 -and $InspectOnly) {
        Note "RESULT: SIGNED AAB INSPECTION PASS ONLY; no unit tests or lint were run in this invocation."
        Note "Do NOT infer full production readiness from InspectOnly."
    } elseif ($blockers.Count -eq 0) {
        Note "RESULT: LOCAL PASS. This DOES NOT constitute Google Play, Firebase delivery or real-device approval."
    } else {
        Note ("RESULT: BLOCKED - " + $blockers.Count + " local gate item(s). Do NOT upload as approved.")
    }
} catch {
    Block ("Gate exception: " + $_.Exception.Message)
    Note "RESULT: BLOCKED - gate did not complete"
} finally {
    New-Item -Path $reportDir -ItemType Directory -Force | Out-Null
    $notes | Set-Content -LiteralPath $reportPath -Encoding UTF8
    Write-Host "Report: $reportPath"
    Pop-Location
}
if ($blockers.Count -ne 0) { exit 1 } else { exit 0 }
