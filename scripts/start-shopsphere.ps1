param(
    [switch]$Build
)

$ErrorActionPreference = "Stop"
$ProjectRoot = Split-Path -Parent $PSScriptRoot
$FrontendPath = Join-Path $ProjectRoot "frontend"

function Write-Step([string]$Message) {
    Write-Host "`n==> $Message" -ForegroundColor Cyan
}

function Stop-WithHelp([string]$Message) {
    Write-Host "`nERROR: $Message" -ForegroundColor Red
    exit 1
}

Write-Step "Checking ShopSphere prerequisites"

if (-not (Test-Path (Join-Path $ProjectRoot "docker-compose.yml"))) {
    Stop-WithHelp "docker-compose.yml was not found. Run this script from the ShopSphere repository."
}

if (-not (Test-Path (Join-Path $ProjectRoot ".env"))) {
    Stop-WithHelp "The project .env file is missing. Create/configure it privately using the repository setup instructions. This script will not create or modify it."
}

if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
    Stop-WithHelp "Docker CLI was not found. Install/start Docker Desktop, then run this script again."
}

if (-not (Get-Command npm -ErrorAction SilentlyContinue)) {
    Stop-WithHelp "npm was not found. Install Node.js, then run this script again."
}

if (-not (Test-Path (Join-Path $FrontendPath "node_modules"))) {
    Stop-WithHelp "Frontend dependencies are missing. Run 'npm ci' inside the frontend folder once, then run this script again."
}

Write-Step "Checking Docker Desktop"
docker info *> $null
if ($LASTEXITCODE -ne 0) {
    Stop-WithHelp "Docker Engine is not available. Start Docker Desktop and wait until it is ready."
}

if ($Build) {
    Write-Step "Building Java services with Maven"
    Push-Location $ProjectRoot
    try {
        mvn clean verify
        if ($LASTEXITCODE -ne 0) {
            Stop-WithHelp "Maven build failed. Fix the build before starting the containers."
        }
    }
    finally {
        Pop-Location
    }

    Write-Step "Building Docker images"
    docker compose build
    if ($LASTEXITCODE -ne 0) {
        Stop-WithHelp "Docker image build failed."
    }
}

Write-Step "Starting ShopSphere backend and infrastructure"
Push-Location $ProjectRoot
try {
    docker compose up -d
    if ($LASTEXITCODE -ne 0) {
        Stop-WithHelp "Docker Compose could not start the project. Check the error above."
    }
}
finally {
    Pop-Location
}

Write-Step "Checking local Ollama"
try {
    $ollama = Invoke-RestMethod -Uri "http://localhost:11434/api/tags" -TimeoutSec 3
    $models = @($ollama.models | ForEach-Object { $_.name })
    if ($models -contains "qwen3:4b-instruct" -and $models -contains "nomic-embed-text") {
        Write-Host "Ollama is running and both ShopSphere AI models are available." -ForegroundColor Green
    }
    else {
        Write-Host "Ollama is running, but one or both expected models are missing." -ForegroundColor Yellow
        Write-Host "Required: qwen3:4b-instruct and nomic-embed-text"
        Write-Host "No models will be downloaded automatically."
    }
}
catch {
    Write-Host "Ollama was not detected at localhost:11434. The storefront/backend can start, but local AI replies may not work until Ollama is running." -ForegroundColor Yellow
}

Write-Step "Waiting for the API gateway"
$gatewayReady = $false
for ($attempt = 1; $attempt -le 30; $attempt++) {
    try {
        $null = Invoke-RestMethod -Uri "http://localhost:8080/api/ai/capabilities" -TimeoutSec 3
        $gatewayReady = $true
        break
    }
    catch {
        Start-Sleep -Seconds 2
    }
}

if ($gatewayReady) {
    Write-Host "API gateway and AI capabilities endpoint are responding." -ForegroundColor Green
}
else {
    Write-Host "Gateway did not respond within 60 seconds. Containers may still be starting; inspect with 'docker compose ps' and 'docker compose logs gateway ai-service'." -ForegroundColor Yellow
}

Write-Step "Starting React/Vite frontend in a separate PowerShell window"
$frontendCommand = "Set-Location '$FrontendPath'; npm run dev"
Start-Process -FilePath "powershell.exe" -ArgumentList @("-NoExit", "-Command", $frontendCommand)

Write-Host "`nShopSphere startup requested." -ForegroundColor Green
Write-Host "Frontend: http://localhost:5173"
Write-Host "API Gateway: http://localhost:8080"
Write-Host "AI capabilities: http://localhost:8080/api/ai/capabilities"
Write-Host "`nUseful commands:"
Write-Host "  docker compose ps"
Write-Host "  docker compose logs -f ai-service"
Write-Host "  docker compose stop"
Write-Host "`nThis script does not delete containers, volumes, product data, or edit .env files."
