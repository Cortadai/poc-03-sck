[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

Write-Host "=== CIRCUIT BREAKER TEST ===" -ForegroundColor Cyan
Write-Host ""

Write-Host "Estado inicial:" -ForegroundColor Yellow
$cb = Invoke-RestMethod -Uri "http://localhost:8082/actuator/circuitbreakers"
Write-Host "State: " -NoNewline
Write-Host $cb.circuitBreakers.'employee-service'.state -ForegroundColor Green
Write-Host ""

Write-Host "DETÉN EMPLOYEE-SERVICE (Ctrl+C)" -ForegroundColor Red
Read-Host "Presiona ENTER cuando esté detenido"
Write-Host ""

Write-Host "Provocando apertura (6 requests)..." -ForegroundColor Yellow
for ($i=1; $i -le 6; $i++) {
    Write-Host "Request $i/6" -ForegroundColor Cyan
    try {
        Invoke-RestMethod "http://localhost:8082/departments/1" -TimeoutSec 35 -ErrorAction Stop | Out-Null
        Write-Host "OK" -ForegroundColor Green
    } catch {
        Write-Host "Fallo (esperado)" -ForegroundColor DarkYellow
    }
}
Write-Host ""

Write-Host "Estado del CB (deberia estar OPEN):" -ForegroundColor Yellow
$cb = Invoke-RestMethod -Uri "http://localhost:8082/actuator/circuitbreakers"
Write-Host "State: " -NoNewline
Write-Host $cb.circuitBreakers.'employee-service'.state -ForegroundColor Red
Write-Host "Failure Rate: " -NoNewline
Write-Host $cb.circuitBreakers.'employee-service'.failureRate -ForegroundColor Red
Write-Host ""

Write-Host "Esperando 5 segundos..." -ForegroundColor Yellow
Start-Sleep -Seconds 5
Write-Host ""

Write-Host "Estado del CB (deberia estar HALF_OPEN):" -ForegroundColor Yellow
$cb = Invoke-RestMethod -Uri "http://localhost:8082/actuator/circuitbreakers"
Write-Host "State: " -NoNewline
Write-Host $cb.circuitBreakers.'employee-service'.state -ForegroundColor Yellow
Write-Host ""

Write-Host "LEVANTA EMPLOYEE-SERVICE" -ForegroundColor Green
Read-Host "Presiona ENTER cuando esté corriendo"
Write-Host ""

Write-Host "Probando recuperacion (3 requests)..." -ForegroundColor Yellow
for ($i=1; $i -le 3; $i++) {
    Write-Host "Request $i/3" -ForegroundColor Cyan
    try {
        Invoke-RestMethod "http://localhost:8082/departments/1" -ErrorAction Stop | Out-Null
        Write-Host "OK" -ForegroundColor Green
    } catch {
        Write-Host "Fallo" -ForegroundColor Red
    }
}
Write-Host ""

Write-Host "Estado FINAL (deberia estar CLOSED):" -ForegroundColor Yellow
$cb = Invoke-RestMethod -Uri "http://localhost:8082/actuator/circuitbreakers"
Write-Host "State: " -NoNewline
Write-Host $cb.circuitBreakers.'employee-service'.state -ForegroundColor Green
Write-Host "Failure Rate: " -NoNewline
Write-Host $cb.circuitBreakers.'employee-service'.failureRate -ForegroundColor Green
Write-Host ""

Write-Host "TEST COMPLETADO" -ForegroundColor Cyan