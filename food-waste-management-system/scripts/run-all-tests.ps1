<#
.SYNOPSIS
    Runs every test suite in order and exits non-zero if any of them fails.

.DESCRIPTION
    Backend (JUnit) first, then the ML service (PyTest), then the Selenium end-to-end suite.
    The end-to-end suite needs all three services running and is skipped unless -IncludeE2E is passed.
#>
[CmdletBinding()]
param(
    [switch]$IncludeE2E
)

$root = Split-Path -Parent $PSScriptRoot
$failures = @()

function Write-Step { param([string]$Message) Write-Host "`n==> $Message" -ForegroundColor Cyan }

Write-Step 'Backend tests (JUnit, Spring Boot Test, MockMvc)'
Push-Location (Join-Path $root 'backend')
& .\mvnw.cmd -B test
if ($LASTEXITCODE -ne 0) { $failures += 'backend' }
Pop-Location

Write-Step 'ML service tests (PyTest)'
$mlPython = Join-Path $root 'ml-service\.venv\Scripts\python.exe'
if (-not (Test-Path $mlPython)) {
    Write-Host "The ML service virtual environment is missing. Run: python -m venv ml-service\.venv" -ForegroundColor Red
    $failures += 'ml-service (no virtual environment)'
} else {
    Push-Location (Join-Path $root 'ml-service')
    & $mlPython -m pytest -q
    if ($LASTEXITCODE -ne 0) { $failures += 'ml-service' }
    Pop-Location
}

if ($IncludeE2E) {
    Write-Step 'End-to-end tests (Selenium)'
    Push-Location (Join-Path $root 'tests\e2e')
    & python -m pytest -q
    if ($LASTEXITCODE -ne 0) { $failures += 'e2e' }
    Pop-Location
} else {
    Write-Step 'End-to-end tests skipped'
    Write-Host 'Pass -IncludeE2E to run them. They need all three services running.'
}

Write-Host ''
if ($failures.Count -gt 0) {
    Write-Host ("Failed suites: " + ($failures -join ', ')) -ForegroundColor Red
    exit 1
}
Write-Host 'All test suites passed.' -ForegroundColor Green
exit 0
