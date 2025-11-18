Write-Host ""
Write-Host "========================================" -ForegroundColor Cyan
Write-Host "   LIMPIEZA COMPLETA DE MINIKUBE" -ForegroundColor Cyan
Write-Host "========================================" -ForegroundColor Cyan

# ==========================================
# PASO 1: Eliminar DEPLOYMENTS
# ==========================================
Write-Host ""
Write-Host "=== ELIMINANDO DEPLOYMENTS ===" -ForegroundColor Yellow
kubectl delete deployment gateway employee department organization admin 2>$null
if ($?) {
    Write-Host "OK Deployments eliminados" -ForegroundColor Green
} else {
    Write-Host "INFO No se encontraron deployments (o ya estaban eliminados)" -ForegroundColor DarkYellow
}

# ==========================================
# PASO 2: Eliminar SERVICES
# ==========================================
Write-Host ""
Write-Host "=== ELIMINANDO SERVICES ===" -ForegroundColor Yellow
kubectl delete service gateway employee department organization admin 2>$null
if ($?) {
    Write-Host "OK Services eliminados" -ForegroundColor Green
} else {
    Write-Host "INFO No se encontraron services (o ya estaban eliminados)" -ForegroundColor DarkYellow
}

# ==========================================
# PASO 3: Eliminar CONFIGMAPS
# ==========================================
Write-Host ""
Write-Host "=== ELIMINANDO CONFIGMAPS ===" -ForegroundColor Yellow
kubectl delete configmap gateway-config employee-config department-config organization-config admin-config 2>$null
if ($?) {
    Write-Host "OK ConfigMaps eliminados" -ForegroundColor Green
} else {
    Write-Host "INFO No se encontraron configmaps (o ya estaban eliminados)" -ForegroundColor DarkYellow
}

# ==========================================
# PASO 4: Esperar a que los PODS se terminen
# ==========================================
Write-Host ""
Write-Host "=== ESPERANDO A QUE LOS PODS SE ELIMINEN ===" -ForegroundColor Yellow
Start-Sleep -Seconds 10

# Verificar si quedan pods
$remainingPods = kubectl get pods -l 'app in (gateway,employee,department,organization,admin)' --no-headers 2>$null
if ($remainingPods) {
    Write-Host "INFO Algunos pods aun se estan eliminando..." -ForegroundColor DarkYellow
    Write-Host "   Esperando 10 segundos mas..." -ForegroundColor Gray
    Start-Sleep -Seconds 10
}

# ==========================================
# PASO 5: Eliminar IMAGENES en Minikube
# ==========================================
Write-Host ""
Write-Host "=== ELIMINANDO IMAGENES ===" -ForegroundColor Yellow

# Lista de imagenes a eliminar
$images = @(
    "gateway-service:latest",
    "employee-service:latest",
    "department-service:latest",
    "organization-service:latest",
    "admin-service:latest"
)

foreach ($image in $images) {
    Write-Host "  Eliminando $image..." -ForegroundColor Cyan
    minikube ssh "docker rmi $image 2>/dev/null" 2>$null
}

Write-Host "OK Imagenes eliminadas" -ForegroundColor Green

# Limpiar imagenes huerfanas
Write-Host ""
Write-Host "=== LIMPIANDO IMAGENES NO UTILIZADAS ===" -ForegroundColor Yellow
minikube ssh "docker image prune -f" 2>$null | Out-Null
Write-Host "OK Imagenes huerfanas eliminadas" -ForegroundColor Green

# ==========================================
# PASO 6: Verificacion final
# ==========================================
Write-Host ""
Write-Host "========================================" -ForegroundColor Cyan
Write-Host "       VERIFICACION FINAL" -ForegroundColor Cyan
Write-Host "========================================" -ForegroundColor Cyan

Write-Host ""
Write-Host "Deployments restantes:" -ForegroundColor Yellow
$deployments = kubectl get deployments --no-headers 2>$null
if ($deployments) {
    kubectl get deployments
} else {
    Write-Host "  (ninguno - solo Zipkin si lo tienes)" -ForegroundColor Gray
}

Write-Host ""
Write-Host "Services restantes:" -ForegroundColor Yellow
Write-Host "  (Deberias ver solo kubernetes y zipkin si lo tienes)" -ForegroundColor Gray
kubectl get services

Write-Host ""
Write-Host "ConfigMaps restantes:" -ForegroundColor Yellow
$configmaps = kubectl get configmaps --no-headers 2>$null | Where-Object { $_ -notmatch "kube-root-ca" }
if ($configmaps) {
    kubectl get configmaps
} else {
    Write-Host "  (ninguno - solo kube-root-ca.crt del sistema)" -ForegroundColor Gray
}

Write-Host ""
Write-Host "Pods restantes:" -ForegroundColor Yellow
$appPods = kubectl get pods -l 'app in (gateway,employee,department,organization,admin)' --no-headers 2>$null
if ($appPods) {
    Write-Host "ATENCION AUN HAY PODS DE LA APLICACION:" -ForegroundColor Red
    kubectl get pods -l 'app in (gateway,employee,department,organization,admin)'
} else {
    Write-Host "  OK No hay pods de la aplicacion" -ForegroundColor Green
    Write-Host "  (Solo Zipkin si lo tienes corriendo)" -ForegroundColor Gray
}

Write-Host ""
Write-Host "Imagenes en Minikube:" -ForegroundColor Yellow
$appImages = minikube ssh "docker images" 2>$null | Select-String -Pattern "gateway|employee|department|organization|admin"
if ($appImages) {
    Write-Host "ATENCION AUN HAY IMAGENES:" -ForegroundColor Red
    Write-Host $appImages -ForegroundColor Gray
} else {
    Write-Host "  OK No hay imagenes de los servicios" -ForegroundColor Green
}

Write-Host ""
Write-Host "========================================" -ForegroundColor Green
Write-Host "     OK LIMPIEZA COMPLETADA" -ForegroundColor Green
Write-Host "========================================" -ForegroundColor Green
Write-Host ""
Write-Host "NOTA: Zipkin NO se elimino (si lo tienes)" -ForegroundColor Cyan
Write-Host "   Para eliminarlo tambien:" -ForegroundColor Gray
Write-Host "   kubectl delete deployment zipkin" -ForegroundColor DarkGray
Write-Host "   kubectl delete service zipkin" -ForegroundColor DarkGray
Write-Host ""