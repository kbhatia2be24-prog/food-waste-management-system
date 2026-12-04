<#
.SYNOPSIS
    Starts the MySQL check, the ML service, the backend and the frontend for local development.

.DESCRIPTION
    Each service runs in its own PowerShell window so its logs stay readable and it can be stopped
    individually. The script verifies prerequisites first and stops with a clear message rather than
    leaving half the system running.
#>
[CmdletBinding()]
param(
    [switch]$SkipFrontend,
    [switch]$SkipMl
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot

function Write-Step { param([string]$Message) Write-Host "==> $Message" -ForegroundColor Cyan }
function Write-Fail { param([string]$Message) Write-Host "Error: $Message" -ForegroundColor Red }

Write-Step 'Checking prerequisites'

if (-not (Test-Path (Join-Path $root '.env'))) {
    Write-Fail "No .env file at the repository root. Copy .env.example to .env and fill it in."
    exit 1
}

$mysqlUp = $null -ne (Get-NetTCPConnection -LocalPort 3306 -State Listen -ErrorAction SilentlyContinue)
if (-not $mysqlUp) {
    Write-Fail "Nothing is listening on port 3306. Start MySQL first (Start-Service MySQL80), or run 'docker compose up -d mysql'."
    exit 1
}
Write-Host "MySQL is listening on port 3306."

$seedDir = Join-Path $root 'database\seed'
$seedFile = Join-Path $seedDir 'users.csv'
if (-not (Test-Path $seedFile)) {
    Write-Fail "No seed data found. Run: python scripts\generate_seed_data.py"
    exit 1
}
Write-Host "Seed data is present."

$mlPython = Join-Path $root 'ml-service\.venv\Scripts\python.exe'
if (-not $SkipMl -and -not (Test-Path $mlPython)) {
    Write-Fail "The ML service virtual environment is missing. Run: python -m venv ml-service\.venv; ml-service\.venv\Scripts\python.exe -m pip install -r ml-service\requirements.txt"
    exit 1
}

if (-not $SkipFrontend -and -not (Test-Path (Join-Path $root 'frontend\node_modules'))) {
    Write-Fail "Frontend dependencies are missing. Run: npm --prefix frontend install"
    exit 1
}

if (-not $SkipMl) {
    Write-Step 'Starting the ML service on port 8000'
    Start-Process powershell -ArgumentList @(
        '-NoExit', '-Command',
        "Set-Location '$root\ml-service'; & '.\.venv\Scripts\python.exe' -m uvicorn app.main:app --port 8000"
    )
}

Write-Step 'Starting the backend on port 8080'
Start-Process powershell -ArgumentList @(
    '-NoExit', '-Command',
    "Set-Location '$root\backend'; .\mvnw.cmd spring-boot:run"
)

if (-not $SkipFrontend) {
    Write-Step 'Starting the frontend on port 5173'
    Start-Process powershell -ArgumentList @(
        '-NoExit', '-Command',
        "Set-Location '$root\frontend'; npm run dev"
    )
}

Write-Host ''
Write-Host 'Services are starting in separate windows. The backend takes around 30 seconds on a cold start.'
Write-Host ''
Write-Host '  Frontend    http://localhost:5173'
Write-Host '  Backend     http://localhost:8080'
Write-Host '  Swagger UI  http://localhost:8080/swagger-ui.html'
Write-Host '  ML service  http://localhost:8000/docs'
Write-Host ''
Write-Host 'Close the individual windows to stop each service.'
