# Production localization gate: all current missing keys across 20 languages.
# PowerShell 5.1; no external translations, internet or Python.
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
$root=(Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$res=Join-Path $root 'app\src\main\res'
$langs=@('es','en','pt','de','fr','ru','tr','vi','zh-rCN','ja','ar','hi','sw','mr','bn','ta','te','ha','in','ur')
$sources=@('lab_strings.xml','print_template_strings_3250.xml','v6_strings.xml')
$plans=@('plans_play_loading','plans_play_unavailable','plans_play_partial','plans_play_error')
$errors=New-Object System.Collections.Generic.List[string]

function ReadStrings([string]$file) {
    [xml]$doc=[IO.File]::ReadAllText($file,[Text.Encoding]::UTF8)
    $all=@{}
    foreach($n in $doc.SelectNodes('/resources/string')) {
        $key=[string]$n.GetAttribute('name')
        if (-not $key) { continue }
        if ($all.ContainsKey($key)) { $script:errors.Add("DUPLICATE INSIDE FILE: $file $key") }
        $all[$key]=[pscustomobject]@{
            Text=[string]$n.InnerText
            Formatted=[string]$n.GetAttribute('formatted')
        }
    }
    return ,$all
}
function FormatArgs([string]$s) {
    $matches=[regex]::Matches($s,'%(?:\d+\$)?[-+# 0,(]*\d*(?:\.\d+)?[a-zA-Z]')
    return [string]::Join(';', @($matches | ForEach-Object {$_.Value} | Sort-Object))
}

$base=@{}
foreach($file in $sources) {
    $items=ReadStrings (Join-Path (Join-Path $res 'values') $file)
    foreach($key in $items.Keys) {
        if($base.ContainsKey($key)) { $errors.Add("DUPLICATE DEFAULT: $key") }
        $base[$key]=$items[$key]
    }
}
$rootStrings=ReadStrings (Join-Path $res 'values\strings.xml')
foreach($key in $plans) {
    if(-not $rootStrings.ContainsKey($key)) { $errors.Add("MISSING DEFAULT: $key") }
    else { $base[$key]=$rootStrings[$key] }
}
if($base.Count -ne 107) { $errors.Add("Expected 107 release UI keys; found $($base.Count)") }
if(Test-Path -LiteralPath (Join-Path $res 'values-id')) {
    $errors.Add('Obsolete values-id directory: Android requires values-in for Indonesian')
}
$lint=Join-Path $root 'app\lint.xml'
if((Test-Path -LiteralPath $lint) -and
    ([IO.File]::ReadAllText($lint) -match 'MissingTranslation')) {
    $errors.Add('MissingTranslation cannot be suppressed or lowered in production')
}
foreach($locale in $langs) {
    $folder=Join-Path $res ("values-"+$locale)
    if(-not (Test-Path -LiteralPath $folder -PathType Container)) {
        $errors.Add("MISSING LOCALE DIRECTORY: $locale")
        continue
    }
    $available=@{}
    foreach($file in (Get-ChildItem -LiteralPath $folder -Filter '*.xml' -File)) {
        $entries=ReadStrings $file.FullName
        foreach($key in $entries.Keys) {
            if($available.ContainsKey($key)) { $errors.Add("DUPLICATE LOCALE $($locale): $key") }
            $available[$key]=$entries[$key]
        }
    }
    $missing=@()
    foreach($key in $base.Keys) {
        if(-not $available.ContainsKey($key)) {
            $missing+=$key
            continue
        }
        $src=$base[$key]
        $dst=$available[$key]
        if($src.Formatted -ne 'false') {
            $a=FormatArgs $src.Text
            $b=FormatArgs $dst.Text
            if($a -ne $b) { $errors.Add("FORMAT $($locale): $key expected=$a actual=$b") }
        }
        if($key.StartsWith('print_first_') -and $dst.Formatted -ne 'false') {
            $errors.Add("PRINT FORMAT FLAG $($locale): $key")
        }
        if($key -eq 'v6_bridge_hint' -and $dst.Text -ne '16.1') {
            $errors.Add("BRIDGE HINT $($locale): v6_bridge_hint must stay 16.1")
        }
    }
    if($missing.Count -ne 0) {
        $errors.Add("MISSING $($locale): "+[string]::Join(',',$missing))
    }
    Write-Host ("LANG {0}: {1}/107 source strings localized" -f $locale,(107-$missing.Count))
}
if($errors.Count -gt 0) {
    Write-Host "PRODUCTION LOCALIZATION: FAILED ($($errors.Count) errors)"
    foreach($e in $errors) { Write-Host "ERROR: $e" }
    exit 1
}
Write-Host 'PRODUCTION LOCALIZATION: PASS (20 languages, 107 strings, no duplicates or wrong placeholders)'
exit 0
