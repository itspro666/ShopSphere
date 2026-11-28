Write-Host "`n========== SHOPSPHERE ADMIN DIAGNOSTICS ==========" -ForegroundColor Cyan

$root = Get-Location
$report = Join-Path $root "shopsphere-admin-diagnostic.txt"

"SHOPSPHERE ADMIN DIAGNOSTIC - $(Get-Date)" | Out-File $report

Write-Host "`n[1] Checking frontend action handlers..."
Get-ChildItem ".\frontend\src" -Recurse -File -Include *.tsx,*.ts -ErrorAction SilentlyContinue |
    Select-String -Pattern "changeStatus|permanentlyDelete|changeProductStatus|permanentlyDeleteProduct|window.confirm|window.prompt" |
    ForEach-Object { "$($_.Path):$($_.LineNumber): $($_.Line.Trim())" | Tee-Object -FilePath $report -Append }

Write-Host "`n[2] Checking product controller..."
Get-ChildItem ".\product-service\src\main\java" -Recurse -File -Filter "*ProductController.java" |
    Select-String -Pattern "PatchMapping|DeleteMapping|PreAuthorize|RequestMapping|changeProductStatus|permanentlyDelete" -Context 1,2 |
    Out-String | Tee-Object -FilePath $report -Append

Write-Host "`n[3] Checking frontend API configuration..."
Get-ChildItem ".\frontend\src" -Recurse -File -Include *.ts,*.tsx |
    Select-String -Pattern "axios.create|interceptors.request|Authorization|baseURL" |
    Select-Object -First 80 |
    ForEach-Object { "$($_.Path):$($_.LineNumber): $($_.Line.Trim())" | Tee-Object -FilePath $report -Append }

Write-Host "`n[4] Checking Docker services..."
docker compose ps | Tee-Object -FilePath $report -Append

Write-Host "`n[5] Checking product service health..."
try {
    Invoke-RestMethod "http://localhost:8082/actuator/health" |
        ConvertTo-Json -Depth 5 |
        Tee-Object -FilePath $report -Append
} catch {
    $_.Exception.Message | Tee-Object -FilePath $report -Append
}

Write-Host "`nDiagnostic completed." -ForegroundColor Green
Write-Host "Report saved at: $report" -ForegroundColor Yellow
