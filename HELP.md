# 📚 Guía Completa: Despliegue y Testing del Circuit Breaker en Minikube

---

## 🎯 Estructura de directorios

```
poc-03-sck/
├── employee-service/
│   ├── src/
│   ├── k8s/
│   │   ├── configmap.yaml
│   │   ├── deployment.yaml
│   │   └── service.yaml
│   ├── Dockerfile
│   └── pom.xml
├── department-service/
│   ├── src/
│   ├── k8s/
│   │   ├── configmap.yaml
│   │   ├── deployment.yaml
│   │   └── service.yaml
│   ├── Dockerfile
│   └── pom.xml
└── k8s/
    └── rbac.yaml
```

---

## 🚀 FASE 1: Construcción y Carga de Imágenes

### **1.1 - Compilar y construir Employee Service**

```bash
# Ir al directorio de Employee Service
cd C:\Proyectos\Formacion\poc-03-sck\employee-service

# Compilar (opcional - solo si hay cambios)
mvn clean package -DskipTests

# Configurar Docker de Minikube
eval $(minikube docker-env)

# Construir imagen Docker
docker build -t employee-service:latest .

# Cargar imagen en Minikube (solo si no usaste docker-env)
# minikube image load employee-service:latest
```

---

### **1.2 - Compilar y construir Department Service**

```bash
# Ir al directorio de Department Service
cd C:\Proyectos\Formacion\poc-03-sck\department-service

# Compilar (opcional - solo si hay cambios)
mvn clean package -DskipTests

# Construir imagen Docker (docker-env ya configurado)
docker build -t department-service:latest .

# Cargar imagen en Minikube (solo si no usaste docker-env)
# minikube image load department-service:latest
```

---

### **1.3 - Verificar imágenes**

```bash
# Ver imágenes disponibles en Minikube
docker images | grep service
```

**Salida esperada:**
```
department-service    latest    ...    ...    ...
employee-service      latest    ...    ...    ...
```

---

## 🔐 FASE 2: Configurar RBAC (una sola vez)

```bash
# Ir al directorio k8s global
cd C:\Proyectos\Formacion\poc-03-sck\k8s

# Aplicar permisos RBAC para Service Discovery
kubectl apply -f rbac.yaml
```

**Salida esperada:**
```
serviceaccount/spring-cloud-kubernetes created
clusterrole.rbac.authorization.k8s.io/spring-cloud-kubernetes created
clusterrolebinding.rbac.authorization.k8s.io/spring-cloud-kubernetes created
```

---

## 📦 FASE 3: Desplegar Employee Service

```bash
# Ir al directorio k8s de Employee
cd C:\Proyectos\Formacion\poc-03-sck\employee-service\k8s

# Aplicar manifiestos en orden
kubectl apply -f configmap.yaml
kubectl apply -f deployment.yaml
kubectl apply -f service.yaml

# Esperar a que estén ready
kubectl wait --for=condition=ready pod -l app=employee --timeout=60s
```

**Salida esperada:**
```
configmap/employee-config created
deployment.apps/employee created
service/employee created
pod/employee-xxxxxxxxx-xxxxx condition met
```

---

## 📦 FASE 4: Desplegar Department Service

```bash
# Ir al directorio k8s de Department
cd C:\Proyectos\Formacion\poc-03-sck\department-service\k8s

# Aplicar manifiestos en orden
kubectl apply -f configmap.yaml
kubectl apply -f deployment.yaml
kubectl apply -f service.yaml

# Esperar a que estén ready
kubectl wait --for=condition=ready pod -l app=department --timeout=60s
```

**Salida esperada:**
```
configmap/department-config created
deployment.apps/department created
service/department created
pod/department-xxxxxxxxx-xxxxx condition met
```

---

## ✅ FASE 5: Verificar Despliegue

```bash
# Ver todos los pods
kubectl get pods

# Ver servicios
kubectl get svc

# Ver endpoints (debe tener IPs asignadas)
kubectl get endpoints
```

**Salida esperada:**
```
NAME                          READY   STATUS    RESTARTS   AGE
employee-xxxxxxxxx-xxxxx      1/1     Running   0          2m
employee-xxxxxxxxx-yyyyy      1/1     Running   0          2m
department-xxxxxxxxx-xxxxx    1/1     Running   0          1m
department-xxxxxxxxx-yyyyy    1/1     Running   0          1m
```

---

## 🔍 FASE 6: Ver Logs (en terminales separadas)

### **Terminal 1: Logs de Employee**
```bash
kubectl logs -f deployment/employee
```

### **Terminal 2: Logs de Department**
```bash
kubectl logs -f deployment/department
```

**Mantener estas terminales abiertas para monitorear en tiempo real**

---

## 🧪 FASE 7: Probar Funcionamiento Normal

### **7.1 - Crear túnel al servicio**

```bash
# Terminal 3 (mantener abierto)
kubectl port-forward svc/department 8082:8082
```

**Salida esperada:**
```
Forwarding from 127.0.0.1:8082 -> 8082
Forwarding from [::1]:8082 -> 8082
```

---

### **7.2 - Probar endpoints**

Abrir en navegador o usar curl:

```bash
# Health check
curl http://localhost:8082/actuator/health

# Listar todos los departamentos
curl http://localhost:8082/departments

# Obtener departamento con empleados
curl http://localhost:8082/departments/1
```

**Respuestas esperadas:**

**Health:**
```json
{
  "status": "UP"
}
```

**Departamentos:**
```json
[
  {"id": "1", "name": "Ingeniería"},
  {"id": "2", "name": "Ventas"}
]
```

**Departamento con empleados:**
```json
{
  "id": "1",
  "name": "Ingeniería",
  "employees": [
    {
      "id": "1",
      "name": "Juan García",
      "departmentId": "1",
      "email": "juan@example.com"
    },
    {
      "id": "2",
      "name": "María López",
      "departmentId": "1",
      "email": "maria@example.com"
    }
  ]
}
```

---

## 🔥 FASE 8: Probar Circuit Breaker

### **8.1 - Simular fallo del servicio Employee**

```bash
# Terminal 4
kubectl scale deployment employee --replicas=0

# Verificar que se apagaron
kubectl get pods
```

**Salida esperada:**
```
NAME                          READY   STATUS        RESTARTS   AGE
employee-xxxxxxxxx-xxxxx      0/1     Terminating   0          5m
department-xxxxxxxxx-xxxxx    1/1     Running       0          4m
```

---

### **8.2 - Esperar 10 segundos**

```bash
# Esperar a que los pods terminen
Start-Sleep -Seconds 10
```

---

### **8.3 - Generar fallos (abrir el Circuit Breaker)**

```bash
# Probar 4 veces (necesitas al menos 4 fallos)
curl http://localhost:8082/departments/1
curl http://localhost:8082/departments/1
curl http://localhost:8082/departments/1
curl http://localhost:8082/departments/1
```

**En Terminal 2 (logs) deberías ver:**
```
⚠️ FALLBACK activado para departamento 1
⚠️ Razón: Connection refused...
FAILURE_RATE_EXCEEDED: 100.0%
STATE_TRANSITION: CLOSED → OPEN
```

---

### **8.4 - Verificar respuesta degradada**

```bash
curl http://localhost:8082/departments/2
```

**Respuesta esperada:**
```json
{
  "id": "2",
  "name": "Ventas",
  "employees": [],
  "message": "⚠️ Servicio de empleados temporalmente no disponible (Circuit Breaker OPEN)"
}
```

---

### **8.5 - Ver estado del Circuit Breaker**

```bash
curl http://localhost:8082/actuator/circuitbreakers
```

**Respuesta esperada:**
```json
{
  "circuitBreakers": {
    "employee-service": {
      "failureRate": "100.0%",
      "bufferedCalls": 4,
      "failedCalls": 4,
      "state": "OPEN"
    }
  }
}
```

---

## ✅ FASE 9: Recuperar Servicio

### **9.1 - Levantar Employee Service de nuevo**

```bash
kubectl scale deployment employee --replicas=2

# Esperar a que estén ready
kubectl wait --for=condition=ready pod -l app=employee --timeout=60s
```

---

### **9.2 - Esperar período de apertura (5 segundos)**

```bash
# Esperar a que CB pase a HALF_OPEN
Start-Sleep -Seconds 5
```

---

### **9.3 - Probar recuperación (3 llamadas exitosas)**

```bash
# Llamada 1 (HALF_OPEN probando)
curl http://localhost:8082/departments/1
Start-Sleep -Seconds 1

# Llamada 2
curl http://localhost:8082/departments/1
Start-Sleep -Seconds 1

# Llamada 3 (debería cerrar el CB)
curl http://localhost:8082/departments/1
```

**En Terminal 2 (logs) deberías ver:**
```
STATE_TRANSITION: OPEN → HALF_OPEN
SUCCESS: recorded a successful call
SUCCESS: recorded a successful call
SUCCESS: recorded a successful call
STATE_TRANSITION: HALF_OPEN → CLOSED
```

---

### **9.4 - Verificar respuesta completa**

```bash
curl http://localhost:8082/departments/1
```

**Respuesta esperada (SIN mensaje de error):**
```json
{
  "id": "1",
  "name": "Ingeniería",
  "employees": [
    {
      "id": "1",
      "name": "Juan García",
      "departmentId": "1",
      "email": "juan@example.com"
    },
    {
      "id": "2",
      "name": "María López",
      "departmentId": "1",
      "email": "maria@example.com"
    }
  ]
}
```

---

### **9.5 - Verificar CB está CLOSED**

```bash
curl http://localhost:8082/actuator/circuitbreakers
```

**Respuesta esperada:**
```json
{
  "circuitBreakers": {
    "employee-service": {
      "failureRate": "0.0%",
      "bufferedCalls": 3,
      "failedCalls": 0,
      "state": "CLOSED"
    }
  }
}
```

---

## 🔄 FASE 10: Re-desplegar después de cambios

```bash
# 1. Hacer cambios en el código
# 2. Ir al directorio del servicio modificado
cd C:\Proyectos\Formacion\poc-03-sck\department-service

# 3. Recompilar
mvn clean package -DskipTests

# 4. Configurar Docker de Minikube
eval $(minikube docker-env)

# 5. Reconstruir imagen
docker build -t department-service:latest .

# 6. Reiniciar deployment (forzar pull de imagen nueva)
kubectl rollout restart deployment department

# 7. Esperar a que esté ready
kubectl wait --for=condition=ready pod -l app=department --timeout=60s

# 8. Verificar logs
kubectl logs -f deployment/department
```

---

## 🧹 FASE 11: Limpieza

### **Eliminar todos los recursos:**
```bash
# Ir a cada directorio k8s y eliminar
cd C:\Proyectos\Formacion\poc-03-sck\employee-service\k8s
kubectl delete -f .

cd C:\Proyectos\Formacion\poc-03-sck\department-service\k8s
kubectl delete -f .

cd C:\Proyectos\Formacion\poc-03-sck\k8s
kubectl delete -f rbac.yaml
```

### **O eliminar todo de una vez:**
```bash
kubectl delete deployment employee department
kubectl delete svc employee department
kubectl delete configmap employee-config department-config
```

---

## 📋 Script PowerShell Completo

```powershell
# deploy-and-test.ps1
# Script completo de despliegue y testing

Write-Host "🚀 Iniciando despliegue..." -ForegroundColor Cyan

# FASE 1: Construir imágenes
Write-Host "`n📦 Construyendo Employee Service..." -ForegroundColor Yellow
Set-Location "C:\Proyectos\Formacion\poc-03-sck\employee-service"
& minikube -p minikube docker-env --shell powershell | Invoke-Expression
docker build -t employee-service:latest .

Write-Host "`n📦 Construyendo Department Service..." -ForegroundColor Yellow
Set-Location "C:\Proyectos\Formacion\poc-03-sck\department-service"
docker build -t department-service:latest .

# FASE 2: RBAC
Write-Host "`n🔐 Configurando RBAC..." -ForegroundColor Yellow
Set-Location "C:\Proyectos\Formacion\poc-03-sck\k8s"
kubectl apply -f rbac.yaml

# FASE 3: Desplegar Employee
Write-Host "`n📦 Desplegando Employee Service..." -ForegroundColor Yellow
Set-Location "C:\Proyectos\Formacion\poc-03-sck\employee-service\k8s"
kubectl apply -f configmap.yaml
kubectl apply -f deployment.yaml
kubectl apply -f service.yaml
kubectl wait --for=condition=ready pod -l app=employee --timeout=60s

# FASE 4: Desplegar Department
Write-Host "`n📦 Desplegando Department Service..." -ForegroundColor Yellow
Set-Location "C:\Proyectos\Formacion\poc-03-sck\department-service\k8s"
kubectl apply -f configmap.yaml
kubectl apply -f deployment.yaml
kubectl apply -f service.yaml
kubectl wait --for=condition=ready pod -l app=department --timeout=60s

# FASE 5: Verificar
Write-Host "`n✅ Estado de los pods:" -ForegroundColor Green
kubectl get pods
kubectl get svc

Write-Host "`n✅ Despliegue completado!" -ForegroundColor Green
Write-Host "`n📝 Para probar:" -ForegroundColor Cyan
Write-Host "kubectl port-forward svc/department 8082:8082" -ForegroundColor White
Write-Host "curl http://localhost:8082/departments/1" -ForegroundColor White
```

---

## 🎯 Checklist de Validación

- [ ] Ambos servicios tienen 2 réplicas corriendo
- [ ] Logs muestran perfil `kubernetes` activo
- [ ] Feign llama a `http://employee` (no localhost)
- [ ] `/departments/1` devuelve empleados
- [ ] Al bajar employee → fallback activa
- [ ] `/actuator/circuitbreakers` muestra CB OPEN
- [ ] Al restaurar employee → CB vuelve a CLOSED
- [ ] Respuesta final NO tiene mensaje de error

---

**¡Guía completa lista para usar!** 🚀