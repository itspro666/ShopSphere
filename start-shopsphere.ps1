#requires -Version 5.1
<#
ShopSphere Public Startup Manager
- Starts the existing backend stack without deleting volumes or databases.
- Builds and serves the React storefront as a production Nginx container.
- Exposes ONLY the storefront through a Cloudflare Quick Tunnel.
- Does not open, read, print, or modify any .env file.
Run from the ShopSphere project root or double-click this script.
#>

$ErrorActionPreference = "Stop"

$ProjectPath = $PSScriptRoot
if ([string]::IsNullOrWhiteSpace($ProjectPath)) {
    $ProjectPath = Split-Path -Parent $MyInvocation.MyCommand.Path
}

$ComposeFile = Join-Path $ProjectPath "docker-compose.yml"
$PublicComposeFile = Join-Path $ProjectPath "docker-compose.public.yml"
$LogDirectory = Join-Path $ProjectPath "logs\public-startup"
$Timestamp = Get-Date -Format "yyyyMMdd-HHmmss"
$StdoutLog = Join-Path $LogDirectory "cloudflared-$Timestamp.out.log"
$StderrLog = Join-Path $LogDirectory "cloudflared-$Timestamp.err.log"
$TranscriptLog = Join-Path $LogDirectory "startup-$Timestamp.log"
$TunnelProcess = $null
$TranscriptStarted = $false
$PublicUrl = $null

$EnvironmentNames = @(
    "OAUTH2_REDIRECT_BASE_URL",
    "OAUTH2_FRONTEND_SUCCESS_URL",
    "OAUTH2_FRONTEND_FAILURE_URL",
    "SESSION_COOKIE_SECURE"
)
$OriginalEnvironment = @{}
foreach ($name in $EnvironmentNames) {
    $OriginalEnvironment[$name] = [Environment]::GetEnvironmentVariable($name, "Process")
}

function Test-DockerHttpEndpoint {
    param(
        [Parameter(Mandatory = $true)][string]$ContainerId,
        [Parameter(Mandatory = $true)][string]$Url,
        [string]$ExpectedText = $null,
        [int]$TimeoutSeconds = 8
    )

    # A service can briefly refuse connections while Docker is restarting it.
    # In Windows PowerShell 5.1, native stderr can become a PowerShell error
    # record and terminate the script when ErrorActionPreference is Stop.
    # Merge stderr into captured output and treat a non-zero docker exit code
    # as a normal failed probe so the caller's retry loop can continue.
    $previousErrorActionPreference = $ErrorActionPreference
    try {
        $ErrorActionPreference = 'Continue'
        $response = & docker exec $ContainerId wget -q -O- -T $TimeoutSeconds $Url 2>&1
        $dockerExitCode = $LASTEXITCODE
    }
    catch {
        return $false
    }
    finally {
        $ErrorActionPreference = $previousErrorActionPreference
    }

    if ($dockerExitCode -ne 0) { return $false }

    if ($ExpectedText) {
        $body = ($response -join "`n")
        if ($body -notmatch $ExpectedText) { return $false }
    }

    return $true
}

function Get-ComposeContainerId {
    param(
        [Parameter(Mandatory = $true)][string[]]$ComposeArgs,
        [Parameter(Mandatory = $true)][string]$ServiceName
    )

    $idOutput = & docker @ComposeArgs ps -q $ServiceName 2>$null
    if ($LASTEXITCODE -ne 0) { return $null }
    $id = ($idOutput | Select-Object -First 1)
    if ([string]::IsNullOrWhiteSpace($id)) { return $null }
    return $id.Trim()
}

New-Item -ItemType Directory -Path $LogDirectory -Force | Out-Null

try {
    Start-Transcript -Path $TranscriptLog -Force | Out-Null
    $TranscriptStarted = $true

    Write-Host "`n==================================================" -ForegroundColor Cyan
    Write-Host "       ShopSphere Public Startup Manager" -ForegroundColor Cyan
    Write-Host "       Production Frontend + Cloudflare Quick Tunnel" -ForegroundColor Cyan
    Write-Host "==================================================`n" -ForegroundColor Cyan

    if (!(Test-Path -LiteralPath $ComposeFile -PathType Leaf)) {
        throw "Missing docker-compose.yml in: $ProjectPath"
    }
    if (!(Test-Path -LiteralPath $PublicComposeFile -PathType Leaf)) {
        throw "Missing docker-compose.public.yml. Copy the Cloudflare patch files first."
    }

    $DockerCommand = Get-Command docker -ErrorAction SilentlyContinue
    if (!$DockerCommand) {
        throw "Docker CLI was not found. Install Docker Desktop first."
    }

    $CloudflaredCommand = Get-Command cloudflared -ErrorAction SilentlyContinue
    if (!$CloudflaredCommand) {
        throw "cloudflared was not found in PATH. Install cloudflared, reopen PowerShell, and retry."
    }

    Write-Host "[1/6] Checking Docker Desktop..." -ForegroundColor Yellow
    & docker info *> $null
    if ($LASTEXITCODE -ne 0) {
        throw "Docker Desktop is not running. Start Docker Desktop and retry."
    }
    Write-Host "Docker is ready." -ForegroundColor Green

    $ComposeArgs = @(
        "compose",
        "-f", $ComposeFile,
        "-f", $PublicComposeFile
    )

    Write-Host "`n[2/6] Validating the existing Compose configuration..." -ForegroundColor Yellow
    & docker @ComposeArgs config --quiet
    if ($LASTEXITCODE -ne 0) {
        throw "Compose validation failed. Review the error above; no volumes were removed."
    }
    Write-Host "Compose configuration is valid." -ForegroundColor Green

    Write-Host "`n[3/6] Building the production frontend and starting ShopSphere..." -ForegroundColor Yellow
    Write-Host "Only the frontend image is explicitly rebuilt; Java service images are reused."
    & docker @ComposeArgs build frontend
    if ($LASTEXITCODE -ne 0) {
        throw "Frontend image build failed. Existing backend containers and persistent volumes were not deleted."
    }

    & docker @ComposeArgs up -d
    if ($LASTEXITCODE -ne 0) {
        throw "Docker Compose startup failed. Existing persistent volumes were not deleted."
    }

    Write-Host "`nWaiting for frontend Nginx health..." -ForegroundColor Yellow
    $FrontendReady = $false
    for ($i = 0; $i -lt 90; $i++) {
        try {
            $r = Invoke-WebRequest -Uri "http://127.0.0.1:5174/healthz" -UseBasicParsing -TimeoutSec 4
            if ($r.StatusCode -eq 200 -and $r.Content -match "ok") {
                $FrontendReady = $true
                break
            }
        } catch {
            Start-Sleep -Seconds 3
        }
    }
    if (!$FrontendReady) {
        & docker @ComposeArgs ps
        throw "Production frontend did not become healthy on port 5174."
    }
    Write-Host "Production frontend is healthy on the local tunnel origin." -ForegroundColor Green

    # Backend health checks run from inside Docker. The Windows-published
    # backend ports have shown host-side connection closures even though the
    # same containers and routes respond correctly over the Compose network.
    $GatewayContainerId = Get-ComposeContainerId -ComposeArgs $ComposeArgs -ServiceName "gateway"
    $FrontendContainerId = Get-ComposeContainerId -ComposeArgs $ComposeArgs -ServiceName "frontend"
    if (!$GatewayContainerId -or !$FrontendContainerId) {
        throw "Could not resolve the running gateway/frontend container IDs from Docker Compose."
    }

    Write-Host "`nChecking backend services over Docker's internal network..." -ForegroundColor Yellow
    $HealthTargets = @(
        @{ Name = "User Service"; Url = "http://user-service:8081/actuator/health" },
        @{ Name = "Product Service"; Url = "http://product-service:8082/actuator/health" },
        @{ Name = "Order Service"; Url = "http://order-service:8083/actuator/health" },
        @{ Name = "Payment Service"; Url = "http://payment-service:8084/actuator/health" }
    )

    foreach ($target in $HealthTargets) {
        $Healthy = $false
        for ($attempt = 0; $attempt -lt 45; $attempt++) {
            if (Test-DockerHttpEndpoint -ContainerId $GatewayContainerId -Url $target.Url -ExpectedText '"status"\s*:\s*"UP"') {
                $Healthy = $true
                break
            }
            Start-Sleep -Seconds 2
        }

        if (!$Healthy) {
            throw "$($target.Name) did not report UP through Docker's internal network. Tunnel was not started."
        }
        Write-Host "$($target.Name): UP" -ForegroundColor Green
    }

    Write-Host "`nChecking the complete frontend-to-gateway product route..." -ForegroundColor Yellow
    $FrontendApiReady = $false
    for ($attempt = 0; $attempt -lt 30; $attempt++) {
        if (Test-DockerHttpEndpoint -ContainerId $FrontendContainerId -Url "http://127.0.0.1/api/products") {
            $FrontendApiReady = $true
            break
        }
        Start-Sleep -Seconds 2
    }
    if (!$FrontendApiReady) {
        throw "The frontend Nginx /api/products proxy did not respond successfully through the internal Docker network. Tunnel was not started."
    }
    Write-Host "Frontend Nginx -> API Gateway -> Product Service: OK" -ForegroundColor Green

    Write-Host "`n[4/6] Checking for an existing ShopSphere Quick Tunnel..." -ForegroundColor Yellow
    $ExistingTunnels = @(Get-CimInstance Win32_Process -Filter "Name='cloudflared.exe'" -ErrorAction SilentlyContinue |
        Where-Object {
            $_.CommandLine -match 'tunnel' -and
            $_.CommandLine -match 'localhost:5174|127\.0\.0\.1:5174'
        })

    if ($ExistingTunnels.Count -gt 0) {
        Write-Host "Stopping $($ExistingTunnels.Count) existing ShopSphere tunnel process(es) so this run can issue and display a fresh URL..." -ForegroundColor Yellow
        foreach ($ExistingTunnel in $ExistingTunnels) {
            Stop-Process -Id $ExistingTunnel.ProcessId -Force -ErrorAction SilentlyContinue
        }
        Start-Sleep -Seconds 2
    }

    Write-Host "Starting Cloudflare Quick Tunnel..." -ForegroundColor Yellow
    $TunnelProcess = Start-Process `
        -FilePath $CloudflaredCommand.Source `
        -ArgumentList @("tunnel", "--url", "http://127.0.0.1:5174") `
        -PassThru `
        -WindowStyle Hidden `
        -RedirectStandardOutput $StdoutLog `
        -RedirectStandardError $StderrLog

        Write-Host "Waiting for the temporary public URL..." -ForegroundColor Yellow
        for ($attempt = 0; $attempt -lt 60; $attempt++) {
            Start-Sleep -Seconds 2

            $CombinedLog = ""
            if (Test-Path -LiteralPath $StdoutLog) {
                $CombinedLog += Get-Content -LiteralPath $StdoutLog -Raw -ErrorAction SilentlyContinue
            }
            if (Test-Path -LiteralPath $StderrLog) {
                $CombinedLog += "`n" + (Get-Content -LiteralPath $StderrLog -Raw -ErrorAction SilentlyContinue)
            }

            $Match = [regex]::Match($CombinedLog, 'https://[a-z0-9-]+\.trycloudflare\.com')
            if ($Match.Success) {
                $PublicUrl = $Match.Value.TrimEnd(".")
                break
            }

            if ($TunnelProcess.HasExited) {
                throw "cloudflared exited before issuing a URL. Review: $StderrLog"
            }
        }

        if (!$PublicUrl) {
            throw "Cloudflare Quick Tunnel URL was not detected within 120 seconds. Review the cloudflared logs in $LogDirectory"
        }

    if ($PublicUrl) {
        Write-Host "`nCloudflare URL detected: $PublicUrl" -ForegroundColor Green

        Write-Host "`n[5/6] Applying this temporary HTTPS origin to the user-service runtime..." -ForegroundColor Yellow
        # These process-scoped variables override Compose interpolation only for
        # this startup invocation. No .env file is read or edited by this script.
        $env:OAUTH2_REDIRECT_BASE_URL = $PublicUrl
        $env:OAUTH2_FRONTEND_SUCCESS_URL = "$PublicUrl/oauth/callback"
        $env:OAUTH2_FRONTEND_FAILURE_URL = "$PublicUrl/login"
        $env:SESSION_COOKIE_SECURE = "true"

        & docker @ComposeArgs up -d --no-deps user-service
        if ($LASTEXITCODE -ne 0) {
            throw "Could not refresh user-service with the current public HTTPS callback base."
        }

        $UserHealthy = $false
        $GatewayContainerId = Get-ComposeContainerId -ComposeArgs $ComposeArgs -ServiceName "gateway"
        for ($attempt = 0; $attempt -lt 45; $attempt++) {
            if ($GatewayContainerId -and (Test-DockerHttpEndpoint -ContainerId $GatewayContainerId -Url "http://user-service:8081/actuator/health" -ExpectedText '"status"\s*:\s*"UP"')) {
                $UserHealthy = $true
                break
            }
            Start-Sleep -Seconds 2
        }

        if (!$UserHealthy) {
            Write-Host "Warning: user-service health was not reconfirmed after HTTPS callback refresh." -ForegroundColor Yellow
        } else {
            Write-Host "User service is healthy with secure-session setting enabled." -ForegroundColor Green
        }

        Write-Host "`nVerifying the public HTTPS storefront..." -ForegroundColor Yellow
        $PublicSiteReady = $false
        for ($attempt = 0; $attempt -lt 30; $attempt++) {
            try {
                $publicResponse = Invoke-WebRequest -Uri "$PublicUrl/healthz" -UseBasicParsing -TimeoutSec 10
                if ($publicResponse.StatusCode -eq 200 -and $publicResponse.Content -match "ok") {
                    $PublicSiteReady = $true
                    break
                }
            } catch {
                Start-Sleep -Seconds 3
            }
        }
        if (!$PublicSiteReady) {
            throw "The Cloudflare tunnel started, but the public HTTPS health check did not succeed. Review the cloudflared logs: $StderrLog"
        }
        Write-Host "Public HTTPS storefront: reachable." -ForegroundColor Green
    }

    Write-Host "`n[6/6] Final status" -ForegroundColor Yellow
    & docker @ComposeArgs ps

    Write-Host "`n==================================================" -ForegroundColor Green
    Write-Host "       ShopSphere startup sequence completed" -ForegroundColor Green
    Write-Host "==================================================" -ForegroundColor Green
    Write-Host "Local storefront : http://localhost:5174" -ForegroundColor Cyan
    Write-Host "Local API Gateway: http://localhost:8080" -ForegroundColor Cyan

    if ($PublicUrl) {
        Write-Host "`nPUBLIC WEBSITE: $PublicUrl" -ForegroundColor Green
        Write-Host "Share this URL with visitors." -ForegroundColor Green
    }

    Write-Host "`nImportant:"
    Write-Host "- Keep Docker Desktop and this computer running while visitors use the site."
    Write-Host "- Quick Tunnel URLs are temporary and change when a new tunnel is created."
    Write-Host "- Backend health and API routing were checked inside Docker; Windows backend port forwarding is not used for readiness."
    Write-Host "- Only the frontend is exposed; database/cache/broker/service ports remain loopback-bound."
    Write-Host "- Google/Facebook OAuth provider consoles must allow the current callback URL:"
    Write-Host "  $PublicUrl/login/oauth2/code/google"
    Write-Host "  $PublicUrl/login/oauth2/code/facebook"
    Write-Host "- Console OTP mode does not deliver codes to public visitors; real email delivery needs SMTP configured."
    Write-Host "- ShopSphere README documents that browser checkout is not yet enabled end-to-end."
    Write-Host "`nStartup log: $TranscriptLog"
    if ($TunnelProcess) {
        Write-Host "Cloudflare stdout: $StdoutLog"
        Write-Host "Cloudflare stderr: $StderrLog"
    }
}
catch {
    Write-Host "`nSTARTUP FAILED: $($_.Exception.Message)" -ForegroundColor Red
    Write-Host "No Docker volumes or databases were intentionally deleted." -ForegroundColor Yellow
    Write-Host "Review Docker and startup logs under: $LogDirectory" -ForegroundColor Yellow
    throw
}
finally {
    # Restore process-scoped values for any later commands in this PowerShell session.
    foreach ($name in $EnvironmentNames) {
        $oldValue = $OriginalEnvironment[$name]
        if ($null -eq $oldValue) {
            Remove-Item -Path "Env:$name" -ErrorAction SilentlyContinue
        } else {
            Set-Item -Path "Env:$name" -Value $oldValue
        }
    }

    if ($TranscriptStarted) {
        Stop-Transcript | Out-Null
    }
}
