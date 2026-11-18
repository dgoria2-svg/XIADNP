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
    if ($sha -eq "26f86cabecb1f32e5a8538e57e0fe4982b3721ab") {
        throw "Old commit with a single Gradle SDK resolution. Run git pull before testing."
    }
    WriteGate "Gate revision: 20261118-B - isolated SDK preflight and test-only rerun"
    WriteGate "Target: SDK 33 Robolectric; actual Parcel, Intent and Bundle roundtrips"
    WriteGate "Test class: com.dg.precaldnp.ui.share.ParcelableCircuit3250Test"

    # Prefetch the three distinct Android frameworks FIRST. Fail immediately
    # if Gradle selected only one version or any SDK jar is missing.
    WriteGate "STEP: Fetch Robolectric SDK 29, 33 and 34 into isolated local directory"
    & (Join-Path $root "gradlew.bat") ":app:prefetchRobolectricSdkJars3250" "--no-daemon" "--no-configuration-cache" "--stacktrace" "--console=plain"
    if ($LASTEXITCODE -ne 0) {
        throw "Could not resolve Robolectric SDK jars through Gradle."
    }
    $sdkDir = Join-Path $root "app\build\robolectric-sdk-jars-3250"
    $expectedJars = @(
        "android-all-instrumented-10-robolectric-5803371-i6.jar",
        "android-all-instrumented-13-robolectric-9030017-i6.jar",
        "android-all-instrumented-14-robolectric-10818077-i6.jar"
    )
    foreach ($name in $expectedJars) {
        $jar = Join-Path $sdkDir $name
        if (-not (Test-Path -LiteralPath $jar -PathType Leaf)) {
            $actual = @(Get-ChildItem -LiteralPath $sdkDir -File -ErrorAction SilentlyContinue |
                Select-Object -ExpandProperty Name)
            WriteGate ("SDK files present: " + ($actual -join ", "))
            throw "Robolectric SDK JAR missing: $jar"
        }
        WriteGate "SDK OK: $name"
    }

    # --rerun only re-executes the selected Test task. --rerun-tasks also
    # re-executes its Sync/download dependencies, which obscures the source
    # of a missing Robolectric JAR and rebuilds the whole Android project.
    WriteGate "STEP: Run three Parcelable tests without forcing SDK prefetch to rerun"
    & (Join-Path $root "gradlew.bat") ":app:testDebugUnitTest" "--rerun" "--tests" "com.dg.precaldnp.ui.share.ParcelableCircuit3250Test" "--no-daemon" "--no-configuration-cache" "--stacktrace" "--console=plain"
    $exitCode = $LASTEXITCODE
    WriteGate "Gradle exit: $exitCode"
    # Evidence of whether jars were removed/replaced between the preflight
    # and the actual Robolectric JVM run.
    foreach ($name in $expectedJars) {
        $jar = Join-Path $sdkDir $name
        WriteGate ("Post-test SDK " + $(if (Test-Path -LiteralPath $jar -PathType Leaf) { "PRESENT: " } else { "MISSING: " }) + $name)
    }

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
    # StrictMode: accessing absent XML attributes as .failure/.error/.skipped
    # throws on successful testcases. Query optional child nodes explicitly.
    foreach ($case in $testSuite.SelectNodes("testcase")) {
        $name = $case.GetAttribute("name")
        $failureNode = $case.SelectSingleNode("failure")
        $errorNode = $case.SelectSingleNode("error")
        $skippedNode = $case.SelectSingleNode("skipped")
        $status = if ($null -ne $failureNode) { "FAIL" }
            elseif ($null -ne $errorNode) { "ERROR" }
            elseif ($null -ne $skippedNode) { "SKIPPED" }
            else { "PASS" }
        WriteGate "  $status - $name"
        if ($status -eq "FAIL" -or $status -eq "ERROR") {
            $node = if ($status -eq "FAIL") { $failureNode } else { $errorNode }
            $detail = $node.GetAttribute("message")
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
