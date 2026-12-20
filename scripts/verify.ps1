[CmdletBinding()]
param(
    [switch]$Full,
    [switch]$SkipBuild
)

$ErrorActionPreference = "Continue"
$repoRoot = Split-Path -Parent $PSScriptRoot
Push-Location $repoRoot

try {
    $mapOutput = & python scripts/gen_codebase_map.py --check 2>&1
    if ($LASTEXITCODE -ne 0) {
        $mapOutput | ForEach-Object { Write-Output $_ }
        exit 1
    }

    $trackedJunk = & git ls-files | Where-Object {
        ($_ -match '(\.log$|\.log\.gz$|\.zip$|^plugin/logs/)') -or
        ($_ -match '\.jar$' -and $_ -ne 'gradle/wrapper/gradle-wrapper.jar')
    } | Select-Object -First 15
    if ($trackedJunk -and $trackedJunk.Count -gt 0) {
        Write-Output "ERROR: Forbidden tracked files detected (Git hygiene check):"
        $trackedJunk | ForEach-Object { Write-Output "  $_" }
        exit 1
    }

    if ($SkipBuild) {
        Write-Output "OK"
        exit 0
    }

    $gradlew = Join-Path $repoRoot "gradlew.bat"
    if (-not (Test-Path $gradlew)) {
        Write-Output "ERROR: gradlew.bat not found at repository root."
        exit 1
    }

    $gradleTasks = if ($Full) { @("detekt", "build") } else { @("detekt", "test") }
    $gradleOutput = & $gradlew @gradleTasks --console=plain 2>&1
    $exitCode = $LASTEXITCODE

    if ($exitCode -eq 0) {
        Write-Output "OK"
        exit 0
    }

    $pattern = '^(e:\s|FAILURE:|>\s(?!Task\s)|.*FAILED$|.*Execution failed|.*Exception|.*Error:|.*\[error\]|Caused by:|.*\.kt:\d+:\d+:)'
    $filtered = $gradleOutput | ForEach-Object { $_.ToString() } | Where-Object { $_ -match $pattern } | Select-Object -First 40

    if ($filtered -and $filtered.Count -gt 0) {
        $filtered | ForEach-Object { Write-Output $_ }
    } else {
        $gradleOutput | Select-Object -Last 25 | ForEach-Object { Write-Output $_.ToString() }
    }

    exit $exitCode
}
finally {
    Pop-Location
}
