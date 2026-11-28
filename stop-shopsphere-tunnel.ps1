# Stops only ShopSphere cloudflared Quick Tunnel processes targeting port 5174.
# Docker containers and persistent data are left running and untouched.

$ErrorActionPreference = "Stop"

$Targets = Get-CimInstance Win32_Process -Filter "Name='cloudflared.exe'" -ErrorAction SilentlyContinue |
    Where-Object {
        $_.CommandLine -match 'tunnel' -and
        $_.CommandLine -match 'localhost:5174|127\.0\.0\.1:5174'
    }

if (!$Targets) {
    Write-Host "No ShopSphere Quick Tunnel targeting port 5174 was found." -ForegroundColor Yellow
    return
}

foreach ($Target in $Targets) {
    Stop-Process -Id $Target.ProcessId -Force
    Write-Host "Stopped ShopSphere Cloudflare Tunnel (PID $($Target.ProcessId))." -ForegroundColor Green
}

Write-Host "Docker services and databases were not stopped or modified." -ForegroundColor Cyan
