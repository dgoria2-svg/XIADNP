# Execute precisely the three Parcel / Intent / Bundle contract tests.
# Does not change source code or skip failures. Does not publish to Play.
$ErrorActionPreference = "Stop"
Set-StrictMode -Version Latest
$root = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
Push-Location $root
$reportDir = Join-Path $root "app\build\reports\parcelable-gate"
$report = Join-Path $reportDir "XIADNP_PARCELABLE_TESTS.txt"
$failed = $false
$notes = New-Object System.Collections.Generic.List[string]
function WriteGate([string] $s) {
    Write-Host $s
    $script:notes.Add($s)
}
try {
    WriteGate "PRECAL DNP - PARCELABLE CONTRACT GATE"
    WriteGate ("Date: " + (Get-Date).ToString("yyyy-MM-dd HH:mm:ss zzz"))
    $ref = & git branch --show-current
    $sha = & git rev-parse HEAD
    WriteGate "Branch: $ref"
    WriteGate "Commit: $sha"
    WriteGate "Target: SDK 33 Robolectric; actual Parcel, Intent and Bundle roundtrips"
    WriteGate "Test class: com.dg.precaldnp.ui.share.ParcelableCircuit3250Test"

    & (Join-Path $root "gradlew.bat") ":app:testDebugUnitTest" "--tests" "com.dg.precaldnp.ui.share.ParcelableCircuit3250Test" "--rerun-tasks" "--no-daemon" "--stacktrace" "--console=plain"
    $exitCode = $LASTEXITCODE
    WriteGate "Gradle exit: $exitCode"

    $xmlPath = Join-Path $root "app\build\test-results\testDebugUnitTest\TEST-com.dg.precaldnp.ui.share.ParcelableCircuit3250Test.xml"
    if (-not (Test-Path $xmlPath)) {
        throw "Missing test result XML: $xmlPath"
    }
    [xml]$testReport = Get-Content -LiteralPath $xmlPath -Raw
    $testSuite = $testReport.testsuite
    if ($null -eq $testSuite) {
        throw "Invalid JUnit XML report."
    }
    $tests = [int]$testSuite.GetAttribute("tests")
    $failures = [int]$testSuite.GetAttribute("failures")
    $errors = [int]$testSuite.GetAttribute("errors")
    $skipped = [int]$testSuite.GetAttribute("skipped")
    WriteGate "Tests: $tests"
    WriteGate "Failures: $failures"
    WriteGate "Errors: $errors"
    WriteGate "Skipped: $skipped"
    foreach ($case in $testSuite.testcase) {
        $name = [string]$case.name
        $status = if ($null -ne $case.failure) { "FAIL" }
            elseif ($null -ne $case.error) { "ERROR" }
            elseif ($null -ne $case.skipped) { "SKIPPED" }
            else { "PASS" }
        WriteGate "  $status - $name"
        if ($status -eq "FAIL" -or $status -eq "ERROR") {
            $detail = if ($status -eq "FAIL") { [string]$case.failure.message }
                else { [string]$case.error.message }
            WriteGate ("    " + $detail)
        }
    }
    if ($exitCode -ne 0 -or $tests -ne 3 -or $failures -ne 0 -or $errors -ne 0 -or $skipped -ne 0) {
        throw "Parcelable test gate failed: expected exactly 3 passed tests."
    }
    WriteGate "RESULT: PASS - 3/3 Parcelable tests, Android 33 JVM."
    WriteGate "NOTE: This does not validate minified R8 on a physical device."
} catch {
    $failed = $true
    WriteGate ("RESULT: FAIL - " + $_.Exception.Message)
} finally {
    New-Item -ItemType Directory -Path $reportDir -Force | Out-Null
    $notes | Set-Content -Path $report -Encoding UTF8
    Write-Host "Report: $report"
    Pop-Location
}
if ($failed) { exit 1 } else { exit 0 }
