# Readable strict full-suite JUnit diagnostics after the isolated Parcelable gate.
# Does not change app source, Gradle config, signing, OMA or Play Console.
$ErrorActionPreference = "Stop"
Set-StrictMode -Version Latest

$root = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$reportDir = Join-Path $root "app\build\reports\release-gate"
$report = Join-Path $reportDir "XIADNP_FULL_UNIT_TEST_DIAGNOSTICS.txt"
$messages = New-Object System.Collections.Generic.List[string]
$hasFailures = $false
function Note([string] $message) {
    Write-Host $message
    $script:messages.Add($message)
}

Push-Location $root
try {
    Note "XIADNP - FULL JUNIT TEST DIAGNOSTICS - 20261118"
    Note ("Date: " + (Get-Date).ToString("yyyy-MM-dd HH:mm:ss zzz"))
    Note ("Branch: " + (& git branch --show-current))
    Note ("Commit: " + (& git rev-parse HEAD))
    Note "Run: testDebugUnitTest, no test omissions; Gradle SDK prefetch remains active"
    & (Join-Path $root "gradlew.bat") ":app:testDebugUnitTest" "--rerun" "--no-daemon" "--no-configuration-cache" "--console=plain"
    $gradleExit = $LASTEXITCODE
    Note "Gradle exit: $gradleExit"

    $resultDir = Join-Path $root "app\build\test-results\testDebugUnitTest"
    $xmlFiles = @(Get-ChildItem -LiteralPath $resultDir -Filter "TEST-*.xml" -File -ErrorAction Stop)
    if ($xmlFiles.Count -eq 0) { throw "No JUnit XML files available." }
    $total = 0
    $failures = 0
    $errors = 0
    $skipped = 0
    $failDetails = New-Object System.Collections.Generic.List[string]
    foreach ($item in $xmlFiles) {
        [xml]$doc = Get-Content -LiteralPath $item.FullName -Raw
        $suite = $doc.SelectSingleNode("/testsuite")
        if ($null -eq $suite) { throw ("Invalid JUnit XML: " + $item.Name) }
        $total += [int]$suite.GetAttribute("tests")
        $failures += [int]$suite.GetAttribute("failures")
        $errors += [int]$suite.GetAttribute("errors")
        $skipped += [int]$suite.GetAttribute("skipped")
        foreach ($testCase in $suite.SelectNodes("testcase")) {
            $failure = $testCase.SelectSingleNode("failure")
            $errorNode = $testCase.SelectSingleNode("error")
            $badNode = if ($null -ne $failure) { $failure } else { $errorNode }
            if ($null -eq $badNode) { continue }
            $caseLabel = $suite.GetAttribute("name") + "." + $testCase.GetAttribute("name")
            $failDetails.Add("FAIL: " + $caseLabel)
            $failDetails.Add("  Type: " + $badNode.GetAttribute("type"))
            $failDetails.Add("  Message: " + $badNode.GetAttribute("message"))
            $stackLines = @([string]$badNode.InnerText -split "\r?\n" | Select-Object -First 14)
            foreach ($line in $stackLines) {
                if (-not [string]::IsNullOrWhiteSpace($line)) { $failDetails.Add("  " + $line.TrimEnd()) }
            }
        }
    }
    Note "JUnit suites: $($xmlFiles.Count)"
    Note "JUnit tests: $total"
    Note "JUnit failures: $failures"
    Note "JUnit errors: $errors"
    Note "JUnit skipped: $skipped"
    foreach ($line in $failDetails) { Note $line }

    if ($gradleExit -ne 0 -or $failures -ne 0 -or $errors -ne 0 -or $skipped -ne 0) {
        $hasFailures = $true
        Note "RESULT: FAIL - full test gate remains blocked; inspect the listed cases."
    } elseif ($total -eq 0) {
        $hasFailures = $true
        Note "RESULT: FAIL - no unit tests executed."
    } else {
        Note "RESULT: PASS - complete unit-test suite."
    }
} catch {
    $hasFailures = $true
    Note ("RESULT: FAIL - diagnostic script could not complete: " + $_.Exception.Message)
} finally {
    New-Item -ItemType Directory -Path $reportDir -Force | Out-Null
    $messages | Set-Content -LiteralPath $report -Encoding UTF8
    Write-Host "Diagnostic report: $report"
    Pop-Location
}
if ($hasFailures) { exit 1 } else { exit 0 }
