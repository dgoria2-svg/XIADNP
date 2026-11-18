# Precal DNP: first real package candidate for Google Play INTERNAL TESTING.
# This tool never signs, uploads, edits credentials, edits versionCode or deletes files.
# PowerShell 5.1+; use -InspectOnly AFTER Android Studio produces a SIGNED release AAB.
param([switch]$InspectOnly, [switch]$RequireCompleteLocalization)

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

    # STOP ON FIRST FAILED BUILD STEP. An older app-release.aab may still be on
    # disk, but must NEVER be reported as a product of a failed compilation.
    $builtThisRun = $false
    $candidateMarker = Join-Path $reportDir "XIADNP_LAST_SUCCESSFUL_BUILD_COMMIT.txt"
    if (-not $InspectOnly) {
        if ($blockers.Count -eq 0) {
            Gradle "Full unit test suite" @(":app:testDebugUnitTest")
        }
        if ($blockers.Count -eq 0) {
            Gradle "R8 production lint" @(":app:lintRelease")
        }
        if ($blockers.Count -eq 0) {
            $lintReport = Join-Path $root "app\\build\\intermediates\\lint_intermediate_text_report\\release\\lintReportRelease\\lint-results-release.txt"
            if (Test-Path -LiteralPath $lintReport -PathType Leaf) {
                $localeIssues = @(Select-String -LiteralPath $lintReport -Pattern '\\[MissingTranslation\\]' -AllMatches)
                if ($localeIssues.Count -gt 0) {
                    Note ("LOCALIZATION INCOMPLETE: " + $localeIssues.Count + " untranslated UI keys remain as visible Lint warnings.")
                    Note "INTERNAL PLAY TEST ONLY: native-language coverage must be finished before the 20-language public release."
                    if ($RequireCompleteLocalization) {
                        Block ("Localization release gate requires zero missing translations, found " + $localeIssues.Count)
                    }
                } else {
                    Note "PASS: No missing translation issues in lintRelease report."
                }
            } else {
                Block "Cannot inspect localized Lint findings: lint-results-release.txt missing"
            }
        }
        if ($blockers.Count -eq 0) {
            Gradle "Release AAB assembly (MAY BE UNSIGNED)" @(":app:bundleRelease")
            $builtThisRun = $blockers.Count -eq 0
        }
    } else {
        Note "STEP: Inspect an Android Studio signed AAB; no Gradle tests or build executed."
    }

    if ($blockers.Count -eq 0) {
        $buildAab = Join-Path $root "app\build\outputs\bundle\release\app-release.aab"
        $studioSignedAab = Join-Path $root "app\release\app-release.aab"
        # The normal Gradle build writes into build/outputs; Android Studio
        # commonly exports an explicitly signed bundle under app/release.
        # Never inspect any other file inside app/release (it may contain keys).
        $aabPath = if ($InspectOnly -and (Test-Path -LiteralPath $studioSignedAab -PathType Leaf)) {
            $studioSignedAab
        } else {
            $buildAab
        }
        if (-not (Test-Path -LiteralPath $aabPath -PathType Leaf)) {
            Block "Release AAB missing from the expected output path"
        } else {
            if ($InspectOnly) {
                # Do not claim an old AAB has been validated just because a
                # prior build produced it. The full gate MUST have completed
                # successfully on this same commit before signing inspection.
                $validatedCommit = if (Test-Path -LiteralPath $candidateMarker -PathType Leaf) {
                    (Get-Content -LiteralPath $candidateMarker -Raw).Trim()
                } else { "" }
                if ($validatedCommit -ne $commit) {
                    Block "Signed AAB inspection requires prior PASS of full local gate on exact current commit"
                }
            }
            $aab = Get-Item -LiteralPath $aabPath
            if ($builtThisRun -and $blockers.Count -eq 0) {
                # A successful but UNSIGNED Gradle build is still valid evidence
                # for compilation, unit tests, lint and R8. Store that separately
                # so Android Studio can sign the same release candidate later.
                New-Item -Path $reportDir -ItemType Directory -Force | Out-Null
                $commit | Set-Content -LiteralPath $candidateMarker -Encoding UTF8
                Note "PASS: Tests + lint + R8 AAB compiled for this commit; signing still required"
            }
            if ($InspectOnly -and (Test-Path -LiteralPath $candidateMarker -PathType Leaf) -and
                $aab.LastWriteTimeUtc -le (Get-Item -LiteralPath $candidateMarker).LastWriteTimeUtc) {
                Block "Selected AAB predates successful build gate; sign a NEW release bundle after the validated build"
            }
            Note ("AAB: " + $aab.FullName)
            Note ("AAB bytes: " + $aab.Length)
            Note ("AAB SHA256: " + (Get-FileHash -LiteralPath $aabPath -Algorithm SHA256).Hash)

            $jarsigner = Get-Command "jarsigner.exe" -ErrorAction SilentlyContinue
            if ($null -eq $jarsigner) { $jarsigner = Get-Command "jarsigner" -ErrorAction SilentlyContinue }
            if ($null -eq $jarsigner) {
                $jdkCandidates = @()
                if ($env:JAVA_HOME) {
                    $jdkCandidates += (Join-Path $env:JAVA_HOME "bin\jarsigner.exe")
                }
                $jdkCandidates += "C:\Program Files\Android\Android Studio\jbr\bin\jarsigner.exe"
                $java = Get-Command "java.exe" -ErrorAction SilentlyContinue
                if ($null -ne $java -and $java.Source) {
                    $jdkCandidates += (Join-Path (Split-Path -Parent $java.Source) "jarsigner.exe")
                }
                foreach ($candidate in $jdkCandidates) {
                    if (Test-Path -LiteralPath $candidate -PathType Leaf) {
                        $jarsigner = Get-Item -LiteralPath $candidate
                        break
                    }
                }
            }
            if ($null -eq $jarsigner) {
                Block "jarsigner not located in PATH, JAVA_HOME or Android Studio JBR; signature cannot be verified"
            } else {
                # Jarsigner may return exit 0 for UNSIGNED jars. Require
                # affirmative 'jar verified.' and exit 0. The upload key
                # identity must also be checked independently in Play Console.
                $jarsignerPath = if ($jarsigner -is [System.IO.FileInfo]) {
                    $jarsigner.FullName
                } else {
                    $jarsigner.Source
                }
                $verifyText = (& $jarsignerPath -verify $aabPath 2>&1 | Out-String)
                $verifyExit = $LASTEXITCODE
                if ($verifyExit -eq 0 -and $verifyText -match 'jar verified\.') {
                    Note "PASS: AAB signed-archive integrity (upload key identity still requires Play Console)"
                } else {
                    Block "AAB not verified as signed (not suitable for Play upload); use registered upload keystore in Android Studio"
                }
            }

        }
    } else {
        Note "SKIP: AAB inspection; prior Gradle/configuration blockers. Never trust a stale release bundle."
    }
    Note "EXTERNAL VERIFICATION REQUIRED: upload key certificate and versionCode accepted by Play Console."
    Note "EXTERNAL VERIFICATION REQUIRED: testers install from Play; end-to-end Precal -> Face -> BOX -> Results -> PDF+OMA."
    Note "EXTERNAL VERIFICATION REQUIRED: compare PDF geometry and OMA BRGSIZ/DBL against measured frame."
    if ($blockers.Count -eq 0 -and $InspectOnly) {
        Note "RESULT: SIGNED AAB INSPECTION PASS ONLY; no unit tests or lint were run in this invocation."
        Note "Do NOT infer full production readiness from InspectOnly."
    } elseif ($blockers.Count -eq 0) {
        Note "RESULT: LOCAL PASS on candidate commit. This DOES NOT constitute Google Play, Firebase delivery or real-device approval."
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
