# Focused unit-test audit of defects discovered in the local XIADNP snapshot.
# Does not modify optics, Gradle, repository, signing files or cached patient data.
$ErrorActionPreference = "Stop"
Set-StrictMode -Version Latest
$root = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$reportDir = Join-Path $root "app\build\reports\release-gate"
$report = Join-Path $reportDir "XIADNP_SELECTED_CONTRACTS_20261118.txt"
$messages = New-Object System.Collections.Generic.List[string]
$failed = $false

function Note([string]$message) {
    Write-Host $message
    $script:messages.Add($message)
}
$classes = @(
    "com.dg.precaldnp.monetization.PrecalTrialUsage3250Test",
    "com.dg.precaldnp.vision.FilPdfGeometry3250Test",
    "com.dg.precaldnp.ui.RawBridgeShare3250Test",
    "com.dg.precaldnp.ui.PrecalRigidRadialAuditTest3250",
    "com.dg.precaldnp.ui.PrecalNasalThickness3250Test",
    "com.dg.precaldnp.ui.PrecalNormalizedRegistration3250Test"
)
Push-Location $root
try {
    Note "XIADNP - SELECTED TEST CONTRACT AUDIT - 20261118"
    Note ("Date: " + (Get-Date).ToString("yyyy-MM-dd HH:mm:ss zzz"))
    Note ("Branch: " + (& git branch --show-current))
    Note ("Commit: " + (& git rev-parse HEAD))
    Note "Scope: 6 classes - monetization, FIL/PDF, OMA, audit image, nasal, normalized registration"
    $gradleArgs = @(":app:testDebugUnitTest", "--rerun", "--no-daemon",
        "--no-configuration-cache", "--console=plain")
    foreach ($testClass in $classes) { $gradleArgs += @("--tests", $testClass) }
    & (Join-Path $root "gradlew.bat") @gradleArgs
    $gradleExit = $LASTEXITCODE
    Note "Gradle exit: $gradleExit"

    $dir = Join-Path $root "app\build\test-results\testDebugUnitTest"
    $total = 0; $failures = 0; $errors = 0; $skipped = 0
    foreach ($testClass in $classes) {
        $xmlPath = Join-Path $dir ("TEST-" + $testClass + ".xml")
        if (-not (Test-Path -LiteralPath $xmlPath -PathType Leaf)) {
            $failed = $true
            Note "MISSING JUNIT SUITE: $testClass"
            continue
        }
        [xml]$doc = Get-Content -LiteralPath $xmlPath -Raw
        $suite = $doc.SelectSingleNode("/testsuite")
        if ($null -eq $suite) { throw ("Invalid JUnit XML for " + $testClass) }
        $count = [int]$suite.GetAttribute("tests")
        $bad = [int]$suite.GetAttribute("failures")
        $err = [int]$suite.GetAttribute("errors")
        $skip = [int]$suite.GetAttribute("skipped")
        $total += $count; $failures += $bad; $errors += $err; $skipped += $skip
        Note ("SUITE " + $testClass + ": " + $count +
            " tests, " + $bad + " failures, " + $err + " errors, " + $skip + " skipped")
        foreach ($case in $suite.SelectNodes("testcase")) {
            $failure = $case.SelectSingleNode("failure")
            $errorNode = $case.SelectSingleNode("error")
            $badNode = if ($null -ne $failure) { $failure } else { $errorNode }
            if ($null -ne $badNode) {
                Note ("  FAIL: " + $case.GetAttribute("name"))
                Note ("  MESSAGE: " + $badNode.GetAttribute("message"))
                $stack = @([string]$badNode.InnerText -split "\r?\n" | Select-Object -First 8)
                foreach ($line in $stack) {
                    if (-not [string]::IsNullOrWhiteSpace($line)) { Note ("  " + $line.TrimEnd()) }
                }
            }
        }
    }
    Note "TOTAL: $total tests / $failures failures / $errors errors / $skipped skipped"
    if ($gradleExit -ne 0 -or $failures -ne 0 -or $errors -ne 0 -or $skipped -ne 0 -or $failed) {
        $failed = $true
        Note "RESULT: FAIL - selected gate blocked. Unmodified failures require investigation."
    } else {
        Note "RESULT: PASS - selected contracts verified on this Windows machine."
    }
} catch {
    $failed = $true
    Note ("RESULT: FAIL - diagnostics interrupted: " + $_.Exception.Message)
} finally {
    New-Item -ItemType Directory -Path $reportDir -Force | Out-Null
    $messages | Set-Content -LiteralPath $report -Encoding UTF8
    Write-Host "Report: $report"
    Pop-Location
}
if ($failed) { exit 1 } else { exit 0 }
