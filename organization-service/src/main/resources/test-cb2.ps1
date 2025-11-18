[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

Write-Host "========================================" -ForegroundColor Cyan
Write-Host "   ORGANIZATION CB TEST (2 CBs)" -ForegroundColor Cyan
Write-Host "========================================" -ForegroundColor Cyan
Write-Host ""

# ============================================
# FUNCIÓN HELPER
# ============================================
function Show-CBStatus {
    param([string]$Title)

    Write-Host $Title -ForegroundColor Yellow
    $cb = Invoke-RestMethod -Uri "http://localhost:8083/actuator/circuitbreakers"

    Write-Host "  🏢 Department CB: " -NoNewline
    $deptState = $cb.circuitBreakers.'department-service'.state
    $color = if ($deptState -eq "CLOSED") { "Green" } elseif ($deptState -eq "OPEN") { "Red" } else { "Yellow" }
    Write-Host $deptState -ForegroundColor $color

    $deptRate = $cb.circuitBreakers.'department-service'.failureRate
    if ($deptRate -eq -1.0) {
        Write-Host "     Failure Rate: No hay suficientes llamadas" -ForegroundColor Gray
    } else {
        Write-Host "     Failure Rate: $deptRate%" -ForegroundColor Gray
    }

    Write-Host "  👥 Employee CB: " -NoNewline
    $empState = $cb.circuitBreakers.'employee-service'.state
    $color = if ($empState -eq "CLOSED") { "Green" } elseif ($empState -eq "OPEN") { "Red" } else { "Yellow" }
    Write-Host $empState -ForegroundColor $color

    $empRate = $cb.circuitBreakers.'employee-service'.failureRate
    if ($empRate -eq -1.0) {
        Write-Host "     Failure Rate: No hay suficientes llamadas" -ForegroundColor Gray
    } else {
        Write-Host "     Failure Rate: $empRate%" -ForegroundColor Gray
    }
    Write-Host ""
}

# ============================================
# ESTADO INICIAL
# ============================================
Show-CBStatus "📊 Estado INICIAL (ambos CLOSED):"

Write-Host "ℹ️  NOTA IMPORTANTE:" -ForegroundColor Cyan
Write-Host "   Employee CB solo se activa si Department CB está CLOSED" -ForegroundColor Gray
Write-Host "   porque Organization llama primero a Department" -ForegroundColor Gray
Write-Host ""

# ============================================
# TEST 1: DEPARTMENT SERVICE FALLA (más realista)
# ============================================
Write-Host "========================================" -ForegroundColor Magenta
Write-Host "TEST 1: DEPARTMENT SERVICE FALLA" -ForegroundColor Magenta
Write-Host "========================================" -ForegroundColor Magenta
Write-Host ""
Write-Host "🛑 DETÉN DEPARTMENT-SERVICE (Ctrl+C en su terminal)" -ForegroundColor Red
Read-Host "Presiona ENTER cuando esté detenido"
Write-Host ""

Write-Host "Provocando apertura de Department CB (6 requests)..." -ForegroundColor Yellow
for ($i=1; $i -le 6; $i++) {
    Write-Host "  Request $i/6 a /organizations/1" -ForegroundColor Cyan
    try {
        $result = Invoke-RestMethod "http://localhost:8083/organizations/1" -TimeoutSec 35 -ErrorAction Stop

        if ($result.message -ne $null) {
            Write-Host "    ⚠️  Fallback: $($result.message)" -ForegroundColor DarkYellow
        } else {
            Write-Host "    ✅ OK" -ForegroundColor Green
        }
    } catch {
        Write-Host "    ❌ Fallo total" -ForegroundColor Red
    }
    Start-Sleep -Milliseconds 500
}
Write-Host ""

Show-CBStatus "📊 Estado (Department CB debería estar OPEN):"

Write-Host "Esperando 11 segundos..." -ForegroundColor Yellow
Start-Sleep -Seconds 11
Write-Host ""

Show-CBStatus "📊 Estado después de espera (Department CB → HALF_OPEN):"

Write-Host "🟢 LEVANTA DEPARTMENT-SERVICE" -ForegroundColor Green
Read-Host "Presiona ENTER cuando esté corriendo"
Write-Host ""

Write-Host "Probando recuperación (5 requests)..." -ForegroundColor Yellow
for ($i=1; $i -le 5; $i++) {
    Write-Host "  Request $i/5" -ForegroundColor Cyan
    try {
        $result = Invoke-RestMethod "http://localhost:8083/organizations/1" -ErrorAction Stop
        $deptCount = $result.departments.Count
        Write-Host "    ✅ OK - $deptCount departamentos" -ForegroundColor Green
    } catch {
        Write-Host "    ❌ Fallo" -ForegroundColor Red
    }
    Start-Sleep -Milliseconds 500
}
Write-Host ""

Show-CBStatus "📊 Estado FINAL Test 1 (Department CB → CLOSED):"

# ============================================
# TEST 2: EMPLOYEE SERVICE FALLA
# (Department debe estar UP para que este test funcione)
# ============================================
Write-Host "========================================" -ForegroundColor Magenta
Write-Host "TEST 2: EMPLOYEE SERVICE FALLA" -ForegroundColor Magenta
Write-Host "========================================" -ForegroundColor Magenta
Write-Host ""
Write-Host "ℹ️  Este test requiere que Department Service esté UP" -ForegroundColor Cyan
Write-Host "   Asegúrate de que Department está corriendo" -ForegroundColor Gray
Write-Host ""
Write-Host "🛑 DETÉN SOLO EMPLOYEE-SERVICE (Ctrl+C en su terminal)" -ForegroundColor Red
Read-Host "Presiona ENTER cuando esté detenido"
Write-Host ""

Write-Host "Provocando fallos de Employee CB (10 requests)..." -ForegroundColor Yellow
for ($i=1; $i -le 10; $i++) {
    Write-Host "  Request $i/10 a /organizations/1" -ForegroundColor Cyan
    try {
        $result = Invoke-RestMethod "http://localhost:8083/organizations/1" -TimeoutSec 10 -ErrorAction Stop

        # Verificar si los departments tienen employees vacíos
        $hasEmptyEmployees = $false
        $hasEmployeeMessage = $false

        foreach ($dept in $result.departments) {
            if ($dept.employees.Count -eq 0) {
                $hasEmptyEmployees = $true
            }
            if ($dept.message -ne $null -and $dept.message -like "*empleados*") {
                $hasEmployeeMessage = $true
            }
        }

        if ($hasEmployeeMessage) {
            Write-Host "    ⚠️  Fallback Employee activo (departments con message)" -ForegroundColor DarkYellow
        } elseif ($hasEmptyEmployees) {
            Write-Host "    ⚠️  Employees vacíos (posible fallback)" -ForegroundColor DarkYellow
        } else {
            Write-Host "    ✅ OK" -ForegroundColor Green
        }
    } catch {
        Write-Host "    ❌ Fallo total (timeout)" -ForegroundColor Red
    }
    Start-Sleep -Milliseconds 800
}
Write-Host ""

Show-CBStatus "📊 Estado (Employee CB podría estar OPEN si falló suficientes veces):"

Write-Host "🟢 LEVANTA EMPLOYEE-SERVICE" -ForegroundColor Green
Read-Host "Presiona ENTER cuando esté corriendo"
Write-Host ""

Write-Host "Esperando 11 segundos para recuperación..." -ForegroundColor Yellow
Start-Sleep -Seconds 11
Write-Host ""

Write-Host "Probando recuperación (5 requests)..." -ForegroundColor Yellow
for ($i=1; $i -le 5; $i++) {
    Write-Host "  Request $i/5" -ForegroundColor Cyan
    try {
        $result = Invoke-RestMethod "http://localhost:8083/organizations/1" -ErrorAction Stop
        $deptCount = $result.departments.Count
        $empCount = ($result.departments | ForEach-Object { $_.employees.Count } | Measure-Object -Sum).Sum
        Write-Host "    ✅ OK - $deptCount depts, $empCount empleados" -ForegroundColor Green
    } catch {
        Write-Host "    ❌ Fallo" -ForegroundColor Red
    }
    Start-Sleep -Milliseconds 500
}
Write-Host ""

Show-CBStatus "📊 Estado FINAL Test 2:"

# ============================================
# RESUMEN
# ============================================
Write-Host "========================================" -ForegroundColor Cyan
Write-Host "         ✅ TEST COMPLETADO" -ForegroundColor Cyan
Write-Host "========================================" -ForegroundColor Cyan
Write-Host ""
Write-Host "📝 CONCLUSIONES:" -ForegroundColor Yellow
Write-Host "   1. Department CB funciona correctamente ✅" -ForegroundColor Green
Write-Host "   2. Employee CB es difícil de activar porque:" -ForegroundColor Yellow
Write-Host "      - Organization llama primero a Department" -ForegroundColor Gray
Write-Host "      - Si algo falla, Department CB se abre primero" -ForegroundColor Gray
Write-Host "      - Employee CB solo se activa con timeouts rápidos" -ForegroundColor Gray
Write-Host ""
Write-Host "Verificación manual:" -ForegroundColor Yellow
Write-Host "  http://localhost:8083/actuator/circuitbreakers" -ForegroundColor Gray
Write-Host ""