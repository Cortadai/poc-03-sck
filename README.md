# Guía del Desarrollador - Microservicios con Spring Cloud Kubernetes

> **Guía completa para nuevos desarrolladores** que aprenden a construir, ejecutar y entender esta arquitectura de microservicios.

## Tabla de Contenidos

- [Introducción](#introducción)
- [Visión General de la Arquitectura](#visión-general-de-la-arquitectura)
- [Entendiendo la Configuración Dual](#entendiendo-la-configuración-dual)
- [Prerrequisitos](#prerrequisitos)
- [Parte 1: Compilando el Proyecto](#parte-1-compilando-el-proyecto)
- [Parte 2: Ejecutando Localmente (Sin Kubernetes)](#parte-2-ejecutando-localmente-sin-kubernetes)
- [Parte 3: Ejecutando en Minikube](#parte-3-ejecutando-en-minikube)
- [Análisis Profundo del Código](#análisis-profundo-del-código)
- [Guía de Testing](#guía-de-testing)
- [Gestión de Secrets con SealedSecrets](#gestión-de-secrets-con-sealedsecrets)
- [Resolución de Problemas](#resolución-de-problemas)

---

## Introducción

Este proyecto demuestra una **arquitectura de microservicios de nivel producción** usando Spring Cloud Kubernetes. Incluye:

- ✅ **Service Discovery** - Los servicios se encuentran automáticamente en Kubernetes
- ✅ **Gestión de Configuración** - Configuración externa mediante ConfigMaps
- ✅ **Patrones de Resiliencia** - Circuit Breakers para tolerancia a fallos
- ✅ **Trazabilidad Distribuida** - Seguimiento de peticiones end-to-end con Zipkin
- ✅ **API Gateway** - Punto de entrada único para todos los servicios
- ✅ **Observabilidad** - Métricas, health checks y monitorización

### Los Cinco Servicios

| Servicio | Puerto | Propósito | Dependencias |
|----------|--------|-----------|--------------|
| **gateway-service** | 8080 | API Gateway - Enruta todas las peticiones | Ninguna (punto de entrada) |
| **admin-service** | 9090 | Spring Boot Admin - Dashboard de monitorización | Ninguna |
| **employee-service** | 8081 | Gestión de empleados (servicio hoja) | Ninguna |
| **department-service** | 8082 | Gestión de departamentos | → employee-service |
| **organization-service** | 8083 | Gestión de organizaciones | → department-service → employee-service |

---

## Visión General de la Arquitectura

### Arquitectura del Sistema

```mermaid
graph TB
    Client[Cliente/Navegador]
    Gateway[Gateway Service :8080]
    Admin[Admin Service :9090]
    Org[Organization Service :8083]
    Dept[Department Service :8082]
    Emp[Employee Service :8081]
    Zipkin[Zipkin :9411]

    Client -->|Peticiones HTTP| Gateway
    Gateway -->|Ruta /employees/**| Emp
    Gateway -->|Ruta /departments/**| Dept
    Gateway -->|Ruta /organizations/**| Org

    Org -->|OpenFeign| Dept
    Org -->|OpenFeign| Emp
    Dept -->|OpenFeign| Emp

    Gateway -.->|Trazas| Zipkin
    Org -.->|Trazas| Zipkin
    Dept -.->|Trazas| Zipkin
    Emp -.->|Trazas| Zipkin

    Admin -.->|Monitoriza| Gateway
    Admin -.->|Monitoriza| Org
    Admin -.->|Monitoriza| Dept
    Admin -.->|Monitoriza| Emp

    style Gateway fill:#4CAF50,color:#fff
    style Emp fill:#2196F3,color:#fff
    style Dept fill:#2196F3,color:#fff
    style Org fill:#2196F3,color:#fff
    style Zipkin fill:#FF9800,color:#fff
    style Admin fill:#9C27B0,color:#fff
```

### Ejemplo de Flujo de Petición

```mermaid
sequenceDiagram
    participant Cliente
    participant Gateway
    participant Organization
    participant Department
    participant Employee
    participant Zipkin

    Cliente->>Gateway: GET /organizations/1
    activate Gateway
    Note over Gateway: Genera TraceId: abc123
    Gateway->>Organization: Reenvía petición
    activate Organization

    Organization->>Department: GET /departments?org=1
    activate Department
    Department->>Employee: GET /employees?dept=1
    activate Employee
    Employee-->>Department: [empleados]
    deactivate Employee
    Department-->>Organization: [departamentos con empleados]
    deactivate Department
    Organization-->>Gateway: [árbol de organización]
    deactivate Organization
    Gateway-->>Cliente: Respuesta JSON
    deactivate Gateway

    Gateway--)Zipkin: Envía span
    Organization--)Zipkin: Envía span
    Department--)Zipkin: Envía span
    Employee--)Zipkin: Envía span

    Note over Zipkin: Todos los spans comparten TraceId: abc123
```

### Flujo del Circuit Breaker

```mermaid
stateDiagram-v2
    [*] --> Cerrado: Estado Inicial
    Cerrado --> Abierto: Fallos exceden umbral<br/>(50% de 10 llamadas)
    Abierto --> SemiAbierto: Después de 5 segundos
    SemiAbierto --> Cerrado: Llamadas exitosas
    SemiAbierto --> Abierto: Fallo detectado
    Abierto --> [*]: Ejecuta método fallback

    note right of Cerrado
        Operación normal
        Las peticiones pasan
    end note

    note right of Abierto
        Modo fallo rápido
        Fallback inmediato
        Sin llamadas downstream
    end note

    note right of SemiAbierto
        Modo prueba
        Peticiones limitadas
        Evaluando recuperación
    end note
```

---

## Entendiendo la Configuración Dual

Este proyecto usa una **filosofía de configuración dual** para soportar dos entornos:

### Filosofía de Configuración

```mermaid
graph LR
    A[application.yml] -->|Config Común| B{¿Perfil Activo?}
    B -->|local| C[application-local.yml]
    B -->|local-k8s| D[application-local-k8s.yml]

    C -->|URLs Hardcodeadas| E[localhost:8081, etc.]
    D -->|Service Discovery| F[employee, department, etc.]

    D -->|Lee de| G[ConfigMap en K8s]

    style A fill:#FFF9C4
    style C fill:#BBDEFB
    style D fill:#C8E6C9
    style G fill:#F8BBD0
```

### Estructura de Archivos por Servicio

Cada servicio tiene **tres archivos de configuración**:

```
employee-service/src/main/resources/
├── application.yml           # Config común (siempre se carga)
├── application-local.yml     # Desarrollo local (sin K8s)
└── application-local-k8s.yml # Modo Kubernetes
```

### Package Structure

Cada servicio sigue una estructura de paquetes organizada siguiendo buenas prácticas de Spring Boot:

```
employee-service/src/main/java/com/cortadai/employee/
├── EmployeeServiceApplication.java    # Clase principal
├── controller/                        # Controladores REST
│   └── EmployeeController.java
├── model/                             # Modelos de dominio
│   └── Employee.java
├── metrics/                           # Métricas personalizadas
│   └── EmployeeMetrics.java
└── health/                            # Indicadores de salud
    └── EmployeeServiceHealthIndicator.java

department-service/src/main/java/com/cortadai/department/
├── DepartmentServiceApplication.java
├── controller/
│   └── DepartmentController.java
├── model/
│   ├── Department.java
│   └── Employee.java                  # DTO para respuestas
├── service/
│   └── DepartmentService.java         # Lógica de negocio + Circuit Breaker
└── client/
    └── EmployeeClient.java            # Cliente Feign

organization-service/src/main/java/com/cortadai/organization/
├── OrganizationServiceApplication.java
├── controller/
│   └── OrganizationController.java
├── model/
│   ├── Organization.java
│   ├── Department.java
│   └── Employee.java
├── service/
│   └── OrganizationService.java       # Orquestación con múltiples CB
└── client/
    ├── DepartmentClient.java
    └── EmployeeClient.java

gateway-service/src/main/java/com/cortadai/gateway/
├── GatewayServiceApplication.java
├── filter/
│   └── LoggingFilter.java             # Filtro de logging HTTP
└── actuator/
    └── GatewayRoutesActuatorEndpoint.java

admin-service/src/main/java/com/cortadai/admin/
└── AdminServiceApplication.java
```

### Tabla Comparativa de Configuración

| Aspecto | `application-local.yml` | `application-local-k8s.yml` |
|---------|------------------------|----------------------------|
| **Kubernetes Discovery** | ❌ `enabled: false` | ✅ `enabled: true` |
| **Carga de ConfigMap** | ❌ `enabled: false` | ✅ `enabled: true` |
| **URLs de Servicios** | URLs explícitas de localhost | Nombres de servicio (resolución DNS) |
| **Rutas del Gateway** | `uri: http://localhost:8081` | `uri: lb://employee` |
| **Clientes Feign** | `url: http://localhost:8081` | Sin URL (service discovery) |
| **Endpoint de Zipkin** | `localhost:9411` | `zipkin:9411` (servicio K8s) |
| **Caso de Uso** | Desarrollo en tu máquina | Despliegue en Minikube/k3s |

### Ejemplo: Rutas del Gateway

**Modo Local** (`application-local.yml`):
```yaml
spring:
  cloud:
    gateway:
      server:
        webmvc:
          routes:
            - id: employee-service
              uri: http://localhost:8081  # ← URL directa
              predicates:
                - Path=/employees/**
```

**Modo Kubernetes** (`application-local-k8s.yml`):
```yaml
spring:
  cloud:
    gateway:
      server:
        webmvc:
          routes:
            - id: employee-service
              uri: lb://employee  # ← Nombre del servicio, con balanceo de carga
              predicates:
                - Path=/employees/**
```

### Ejemplo: Configuración del Cliente Feign

**Modo Local** (`application-local.yml`):
```yaml
spring:
  cloud:
    openfeign:
      client:
        config:
          employee:  # Coincide con @FeignClient(name = "employee")
            url: http://localhost:8081  # ← URL explícita
            connectTimeout: 5000
            readTimeout: 5000
```

**Modo Kubernetes** (`application-local-k8s.yml`):
```yaml
spring:
  cloud:
    kubernetes:
      discovery:
        enabled: true  # ← No necesita URL, usa service discovery
```

El código del cliente Feign permanece **igual** en ambos modos:
```java
@FeignClient(name = "employee")  // Solo nombre del servicio
public interface EmployeeClient {
    @GetMapping("/employees")
    List<Employee> getAllEmployees();
}
```

---

## Prerrequisitos

Antes de comenzar, asegúrate de tener:

### Herramientas Requeridas

| Herramienta | Versión | Comando de Verificación | Propósito |
|-------------|---------|-------------------------|-----------|
| **Java** | 21+ | `java -version` | Runtime |
| **Maven** | 3.9+ | `mvn -version` | Herramienta de build |
| **Docker** | Última | `docker --version` | Runtime de contenedores |
| **kubectl** | Última | `kubectl version --client` | CLI de K8s |
| **Minikube** | Última | `minikube version` | Clúster K8s local |

### Herramientas Opcionales

- **curl** o **Postman** - Pruebas de API
- **jq** - Parseo de JSON en terminal
- **k9s** - UI de CLI para Kubernetes (muy recomendado)

### Enlaces Rápidos de Instalación

```bash
# Instalar Minikube (macOS)
brew install minikube

# Instalar Minikube (Windows - Chocolatey)
choco install minikube

# Instalar kubectl
brew install kubectl  # macOS
choco install kubernetes-cli  # Windows

# Verificar instalaciones
minikube version
kubectl version --client
docker --version
java -version
mvn -version
```

---

## Parte 1: Compilando el Proyecto

### Paso 1: Clonar y Navegar

```bash
cd C:\Proyectos\Formacion\poc-03-sck
```

### Paso 2: Entendiendo la Estructura Maven

Este es un **proyecto Maven multi-módulo** con un POM padre agregador:

```
poc-03-sck/
├── pom.xml                        ← POM padre (agregador)
├── gateway-service/pom.xml
├── admin-service/pom.xml
├── employee-service/pom.xml
├── department-service/pom.xml
└── organization-service/pom.xml
```

El POM padre define:
- **Versiones de dependencias** (Spring Boot 3.5.7, Spring Cloud 2025.0.0, Java 21)
- **Configuraciones de plugins** (compiler, surefire)
- **Lista de módulos** (los 5 servicios)

### Paso 3: Build Limpio de Todos los Módulos

```bash
# Desde el directorio raíz
mvn clean install

# Salida que verás:
# [INFO] Reactor Summary:
# [INFO] poc-03-sck ......................................... SUCCESS
# [INFO] admin-service ...................................... SUCCESS
# [INFO] gateway-service .................................... SUCCESS
# [INFO] employee-service ................................... SUCCESS
# [INFO] department-service ................................. SUCCESS
# [INFO] organization-service ............................... SUCCESS
```

**Qué sucede:**
1. Maven descarga todas las dependencias
2. Compila todas las clases Java
3. Ejecuta todos los tests (unitarios + integración)
4. Empaqueta cada servicio como archivo JAR
5. Instala los JARs en el repositorio local de Maven (`~/.m2/repository`)

### Paso 4: Verificar Artefactos del Build

```bash
# Verificar que los JARs fueron creados
ls -l */target/*.jar

# Deberías ver:
# admin-service/target/admin-service-1.0.0.jar
# gateway-service/target/gateway-service-1.0.0.jar
# employee-service/target/employee-service-1.0.0.jar
# department-service/target/department-service-1.0.0.jar
# organization-service/target/organization-service-1.0.0.jar
```

### Paso 5: Compilar un Servicio Individual (Opcional)

```bash
# Navegar al servicio específico
cd employee-service

# Compilar solo este módulo
mvn clean package

# Saltar tests para build más rápido
mvn clean package -DskipTests
```

### Paso 6: Ejecutar Solo Tests

```bash
# Todos los módulos
mvn test

# Una clase de test específica
cd employee-service
mvn test -Dtest=EmployeeServiceMockTest

# Un método de test específico
mvn test -Dtest=CircuitBreakerTest#shouldOpenCircuitAfterFailures
```

---

## Parte 2: Ejecutando Localmente (Sin Kubernetes)

Este modo usa **profile: local** y ejecuta todos los servicios en tu máquina sin Kubernetes.

### Arquitectura en Modo Local

```mermaid
graph LR
    Client[Cliente] -->|:8080| Gateway[Gateway]
    Gateway -->|localhost:8081| Emp[Employee]
    Gateway -->|localhost:8082| Dept[Department]
    Gateway -->|localhost:8083| Org[Organization]

    Org -->|Feign: localhost:8082| Dept
    Org -->|Feign: localhost:8081| Emp
    Dept -->|Feign: localhost:8081| Emp

    Gateway -.->|localhost:9411| Zipkin[Zipkin]

    style Gateway fill:#4CAF50,color:#fff
    style Emp fill:#2196F3,color:#fff
    style Dept fill:#2196F3,color:#fff
    style Org fill:#2196F3,color:#fff
```

### Paso 1: Iniciar Zipkin (Opcional pero Recomendado)

```bash
# Usando Docker
docker run -d -p 9411:9411 --name zipkin openzipkin/zipkin:latest

# Verificar que está corriendo
curl http://localhost:9411/health
# Respuesta: {"status":"UP"}

# Acceder a la UI
open http://localhost:9411
```

### Paso 2: Iniciar Servicios en Orden

**Importante:** Inicia los servicios en orden inverso de dependencia (servicios hoja primero).

#### Terminal 1: Employee Service (Hoja - Sin Dependencias)

```bash
cd employee-service
mvn spring-boot:run -Dspring-boot.run.profiles=local

# Espera el mensaje de log:
# Started EmployeeServiceApplication in X seconds
# Tomcat started on port(s): 8081 (http)
```

#### Terminal 2: Department Service (Depende de Employee)

```bash
cd department-service
mvn spring-boot:run -Dspring-boot.run.profiles=local

# Espera:
# Started DepartmentServiceApplication in X seconds
# Tomcat started on port(s): 8082 (http)
```

#### Terminal 3: Organization Service (Depende de Department y Employee)

```bash
cd organization-service
mvn spring-boot:run -Dspring-boot.run.profiles=local

# Espera:
# Started OrganizationServiceApplication in X seconds
# Tomcat started on port(s): 8083 (http)
```

#### Terminal 4: Gateway Service (Enruta a Todos)

```bash
cd gateway-service
mvn spring-boot:run -Dspring-boot.run.profiles=local

# Espera:
# Started GatewayServiceApplication in X seconds
# Tomcat started on port(s): 8080 (http)
```

#### Terminal 5: Admin Service (Opcional - Monitorización)

```bash
cd admin-service
mvn spring-boot:run -Dspring-boot.run.profiles=local

# Espera:
# Started AdminServiceApplication in X seconds
# Tomcat started on port(s): 9090 (http)
```

### Paso 3: Verificar que Todos los Servicios Están Corriendo

```bash
# Verificar employee service
curl http://localhost:8081/actuator/health
# {"status":"UP"}

# Verificar department service
curl http://localhost:8082/actuator/health
# {"status":"UP"}

# Verificar organization service
curl http://localhost:8083/actuator/health
# {"status":"UP"}

# Verificar gateway
curl http://localhost:8080/actuator/health
# {"status":"UP"}
```

### Paso 4: Probar Endpoints de la API

#### Vía Gateway (Recomendado)

```bash
# Obtener todos los empleados (vía gateway)
curl http://localhost:8080/employees | jq

# Obtener empleados por departamento
curl http://localhost:8080/employees/department/1 | jq

# Obtener todos los departamentos
curl http://localhost:8080/departments | jq

# Obtener departamento con empleados (prueba el circuit breaker)
curl http://localhost:8080/departments/1 | jq

# Obtener organizaciones
curl http://localhost:8080/organizations | jq
```

#### Acceso Directo a Servicios

```bash
# Directo a employee service
curl http://localhost:8081/employees | jq

# Directo a department service
curl http://localhost:8082/departments | jq

# Directo a organization service
curl http://localhost:8083/organizations | jq
```

### Paso 5: Acceder a la Documentación de la API

Cada servicio expone Swagger UI:

```bash
# Employee Service
open http://localhost:8081/swagger-ui.html

# Department Service
open http://localhost:8082/swagger-ui.html

# Organization Service
open http://localhost:8083/swagger-ui.html
```

### Paso 6: Ver Trazas Distribuidas

1. Haz algunas peticiones vía gateway
2. Abre la UI de Zipkin: http://localhost:9411
3. Haz clic en "Run Query" para ver las trazas
4. Haz clic en una traza para ver el flujo completo de la petición

### Paso 7: Monitorizar con Spring Boot Admin

```bash
# Abrir la UI de Admin
open http://localhost:9090

# Verás todos los servicios registrados con:
# - Estado de salud
# - Uso de memoria
# - Conteo de threads
# - Logs
```

### Paso 8: Probar el Circuit Breaker

```bash
# 1. Detener employee service (Ctrl+C en Terminal 1)

# 2. Solicitar departamento con empleados
curl http://localhost:8080/departments/1 | jq

# Respuesta esperada (modo degradado):
# {
#   "id": "1",
#   "name": "Ingeniería",
#   "employees": [],
#   "message": "⚠️ Servicio de empleados temporalmente no disponible"
# }

# 3. Reiniciar employee service
cd employee-service
mvn spring-boot:run -Dspring-boot.run.profiles=local

# 4. Solicitar de nuevo - debería funcionar normalmente
curl http://localhost:8080/departments/1 | jq
```

### Paso 9: Detener Servicios

```bash
# En cada terminal, presiona Ctrl+C

# Detener contenedor de Zipkin
docker stop zipkin
docker rm zipkin
```

---

## Parte 3: Ejecutando en Minikube

Este modo usa **profile: local-k8s** y despliega los servicios en un clúster local de Kubernetes.

### Arquitectura de Despliegue

```mermaid
graph TB
    subgraph "Tu Máquina"
        Browser[Navegador]
        Docker[Docker]
    end

    subgraph "Clúster Minikube"
        subgraph "Namespace: default"
            Gateway[Pod Gateway<br/>:8080]
            Emp[Pod Employee<br/>:8081]
            Dept[Pod Department<br/>:8082]
            Org[Pod Organization<br/>:8083]
            Zipkin[Pod Zipkin<br/>:9411]

            GwSvc[Service Gateway<br/>NodePort 30080]
            EmpSvc[Service Employee<br/>ClusterIP]
            DeptSvc[Service Department<br/>ClusterIP]
            OrgSvc[Service Organization<br/>ClusterIP]
            ZipSvc[Service Zipkin<br/>ClusterIP]

            EmpCM[ConfigMap Employee]
            DeptCM[ConfigMap Department]
            OrgCM[ConfigMap Organization]
            GwCM[ConfigMap Gateway]

            SA[ServiceAccount:<br/>spring-cloud-kubernetes]
            Role[Role: spring-cloud-kubernetes]
            RB[RoleBinding]
        end
    end

    Browser -->|localhost:30080| GwSvc
    GwSvc --> Gateway
    Gateway -->|Service Discovery| EmpSvc
    Gateway -->|Service Discovery| DeptSvc
    Gateway -->|Service Discovery| OrgSvc

    EmpSvc --> Emp
    DeptSvc --> Dept
    OrgSvc --> Org

    Emp -.->|Lee| EmpCM
    Dept -.->|Lee| DeptCM
    Org -.->|Lee| OrgCM
    Gateway -.->|Lee| GwCM

    Emp -.->|Usa| SA
    Dept -.->|Usa| SA
    Org -.->|Usa| SA
    Gateway -.->|Usa| SA

    SA -.->|Vinculado a| RB
    RB -.->|Otorga| Role

    Emp -->|Envía trazas| Zipkin
    Dept -->|Envía trazas| Zipkin
    Org -->|Envía trazas| Zipkin
    Gateway -->|Envía trazas| Zipkin

    style Gateway fill:#4CAF50,color:#fff
    style Emp fill:#2196F3,color:#fff
    style Dept fill:#2196F3,color:#fff
    style Org fill:#2196F3,color:#fff
    style Zipkin fill:#FF9800,color:#fff
```

### Paso 1: Iniciar Minikube

```bash
# Iniciar Minikube con recursos suficientes
minikube start --cpus=4 --memory=8192 --driver=docker

# Verificar que está corriendo
minikube status
# Salida:
# minikube
# type: Control Plane
# host: Running
# kubelet: Running
# apiserver: Running
# kubeconfig: Configured

# Verificar que kubectl está conectado
kubectl cluster-info
# Kubernetes control plane is running at https://...
```

### Paso 2: Configurar Docker para Usar el Daemon Docker de Minikube

**Paso Crítico:** Esto hace que las imágenes Docker estén disponibles dentro de Minikube sin necesidad de pushear a un registry.

```bash
# Configurar el shell para usar el Docker de Minikube
eval $(minikube -p minikube docker-env)

# Verificar que estás usando el Docker de Minikube
docker ps
# Deberías ver los contenedores de Kubernetes de Minikube
```

**Nota:** Ejecuta este comando en **cada nueva terminal** donde vayas a construir imágenes Docker.

### Paso 3: Construir Imágenes Docker

```bash
# Desde el directorio raíz, construir primero todos los JARs
mvn clean package -DskipTests

# Construir imagen Docker para cada servicio
cd employee-service
docker build -t employee-service:latest .

cd ../department-service
docker build -t department-service:latest .

cd ../organization-service
docker build -t organization-service:latest .

cd ../gateway-service
docker build -t gateway-service:latest .

cd ../admin-service
docker build -t admin-service:latest .

cd ..
```

### Paso 4: Verificar Imágenes en Minikube

```bash
# Listar imágenes en el Docker de Minikube
docker images | grep service

# Salida esperada:
# employee-service        latest    ...    ...    ...
# department-service      latest    ...    ...    ...
# organization-service    latest    ...    ...    ...
# gateway-service         latest    ...    ...    ...
# admin-service           latest    ...    ...    ...
```

### Paso 5: Desplegar RBAC (Requerido para Spring Cloud Kubernetes)

```bash
# Aplicar ServiceAccount, Role y RoleBinding
kubectl apply -f k8s/rbac.yaml

# Verificar recursos RBAC
kubectl get serviceaccount spring-cloud-kubernetes
kubectl get role spring-cloud-kubernetes
kubectl get rolebinding spring-cloud-kubernetes
```

**Qué hace esto:**
- Crea un ServiceAccount llamado `spring-cloud-kubernetes`
- Otorga permisos para leer ConfigMaps, Secrets, Services, Endpoints, Pods
- Requerido para que Spring Cloud Kubernetes acceda a la API de Kubernetes

### Paso 6: Desplegar Zipkin

```bash
# Desplegar Zipkin para trazabilidad distribuida
kubectl apply -f k8s/zipkin/deployment.yaml
kubectl apply -f k8s/zipkin/service.yaml

# Esperar a que Zipkin esté listo
kubectl wait --for=condition=ready pod -l app=zipkin --timeout=120s

# Verificar
kubectl get pod -l app=zipkin
# NAME                     READY   STATUS    RESTARTS   AGE
# zipkin-xxxxxxxxxx-xxxxx  1/1     Running   0          30s
```

### Paso 7: Desplegar Servicios

Despliega en orden (servicios hoja primero):

#### Desplegar Employee Service

```bash
cd employee-service

# Aplicar ConfigMap
kubectl apply -f k8s/configmap.yaml

# Aplicar Service (ClusterIP)
kubectl apply -f k8s/service.yaml

# Aplicar Deployment
kubectl apply -f k8s/deployment.yaml

# Esperar a que los pods estén listos
kubectl wait --for=condition=ready pod -l app=employee --timeout=120s

# Verificar
kubectl get pod -l app=employee
# NAME                        READY   STATUS    RESTARTS   AGE
# employee-xxxxxxxxxx-xxxxx   1/1     Running   0          45s
# employee-xxxxxxxxxx-xxxxx   1/1     Running   0          45s
```

#### Desplegar Department Service

```bash
cd ../department-service

kubectl apply -f k8s/configmap.yaml
kubectl apply -f k8s/service.yaml
kubectl apply -f k8s/deployment.yaml

kubectl wait --for=condition=ready pod -l app=department --timeout=120s
kubectl get pod -l app=department
```

#### Desplegar Organization Service

```bash
cd ../organization-service

kubectl apply -f k8s/configmap.yaml
kubectl apply -f k8s/service.yaml
kubectl apply -f k8s/deployment.yaml

kubectl wait --for=condition=ready pod -l app=organization --timeout=120s
kubectl get pod -l app=organization
```

#### Desplegar Gateway Service

```bash
cd ../gateway-service

kubectl apply -f k8s/configmap.yaml
kubectl apply -f k8s/service.yaml  # NodePort 30080
kubectl apply -f k8s/deployment.yaml

kubectl wait --for=condition=ready pod -l app=gateway --timeout=120s
kubectl get pod -l app=gateway
```

#### Desplegar Admin Service (Opcional)

```bash
cd ../admin-service

kubectl apply -f k8s/configmap.yaml
kubectl apply -f k8s/service.yaml
kubectl apply -f k8s/deployment.yaml

kubectl wait --for=condition=ready pod -l app=admin --timeout=120s
kubectl get pod -l app=admin
```

### Paso 8: Verificar Todos los Despliegues

```bash
# Verificar todos los pods
kubectl get pods

# Salida esperada:
# NAME                            READY   STATUS    RESTARTS   AGE
# employee-xxxxx-xxxxx            1/1     Running   0          2m
# employee-xxxxx-xxxxx            1/1     Running   0          2m
# department-xxxxx-xxxxx          1/1     Running   0          2m
# department-xxxxx-xxxxx          1/1     Running   0          2m
# organization-xxxxx-xxxxx        1/1     Running   0          2m
# organization-xxxxx-xxxxx        1/1     Running   0          2m
# gateway-xxxxx-xxxxx             1/1     Running   0          1m
# gateway-xxxxx-xxxxx             1/1     Running   0          1m
# zipkin-xxxxx-xxxxx              1/1     Running   0          3m

# Verificar todos los services
kubectl get svc

# Salida esperada:
# NAME           TYPE        CLUSTER-IP       EXTERNAL-IP   PORT(S)          AGE
# employee       ClusterIP   10.x.x.x         <none>        8081/TCP         2m
# department     ClusterIP   10.x.x.x         <none>        8082/TCP         2m
# organization   ClusterIP   10.x.x.x         <none>        8083/TCP         2m
# gateway        NodePort    10.x.x.x         <none>        8080:30080/TCP   1m
# zipkin         ClusterIP   10.x.x.x         <none>        9411/TCP         3m
```

### Paso 9: Acceder al Gateway Service

```bash
# Obtener IP de Minikube
minikube ip
# Ejemplo: 192.168.49.2

# Acceder al gateway vía NodePort
curl http://$(minikube ip):30080/employees | jq

# O usar el comando minikube service (abre navegador)
minikube service gateway --url
# http://192.168.49.2:30080
```

### Paso 10: Probar Service Discovery

```bash
# Obtener nombre de un pod
EMPLOYEE_POD=$(kubectl get pod -l app=employee -o jsonpath='{.items[0].metadata.name}')

# Probar resolución DNS dentro del pod
kubectl exec -it $EMPLOYEE_POD -- nslookup department.default.svc.cluster.local

# Salida esperada:
# Server:    10.96.0.10
# Address 1: 10.96.0.10 kube-dns.kube-system.svc.cluster.local
#
# Name:      department.default.svc.cluster.local
# Address 1: 10.x.x.x department.default.svc.cluster.local
```

### Paso 11: Ver Logs

```bash
# Seguir logs de un pod específico
kubectl logs -f deployment/employee

# Ver logs con trace IDs
kubectl logs deployment/department | grep traceId

# Ver todos los logs de un servicio
kubectl logs -l app=gateway --tail=50
```

### Paso 12: Acceder a la UI de Zipkin

```bash
# Port-forward de Zipkin
kubectl port-forward svc/zipkin 9411:9411 &

# Abrir navegador
open http://localhost:9411

# Primero hacer algunas peticiones
curl http://$(minikube ip):30080/organizations | jq

# Luego buscar en la UI de Zipkin
```

### Paso 13: Probar Actualización de Configuración

```bash
# Editar ConfigMap de employee
kubectl edit configmap employee-config

# Cambiar un valor, guardar y salir
# La aplicación recargará la configuración automáticamente (si reload está habilitado)

# Verificar que el cambio tuvo efecto
kubectl logs deployment/employee | grep "Refreshing"
```

### Paso 14: Probar Circuit Breaker en Kubernetes

```bash
# Escalar employee service a 0 réplicas (simular fallo)
kubectl scale deployment employee --replicas=0

# Esperar a que los pods terminen
kubectl get pods -l app=employee --watch

# Probar endpoint de department (debería usar fallback)
curl http://$(minikube ip):30080/departments/1 | jq

# Respuesta esperada:
# {
#   "id": "1",
#   "name": "Ingeniería",
#   "employees": [],
#   "message": "⚠️ Servicio de empleados temporalmente no disponible"
# }

# Escalar de nuevo
kubectl scale deployment employee --replicas=2

# Esperar y probar de nuevo - debería funcionar normalmente
kubectl wait --for=condition=ready pod -l app=employee
curl http://$(minikube ip):30080/departments/1 | jq
```

### Paso 15: Limpieza

```bash
# Eliminar todos los recursos
kubectl delete -f employee-service/k8s/
kubectl delete -f department-service/k8s/
kubectl delete -f organization-service/k8s/
kubectl delete -f gateway-service/k8s/
kubectl delete -f admin-service/k8s/
kubectl delete -f k8s/zipkin/
kubectl delete -f k8s/rbac.yaml

# O eliminar todo en el namespace
kubectl delete all --all -n default

# Detener Minikube
minikube stop

# Eliminar clúster de Minikube (opcional)
minikube delete
```

---

## Análisis Profundo del Código

### 1. Cliente OpenFeign

**Archivo:** `department-service/src/main/java/com/cortadai/department/client/EmployeeClient.java`

```java
/**
 * 📡 Cliente Feign para comunicación con Employee Service
 *
 * OpenFeign es un cliente HTTP declarativo que simplifica las llamadas REST
 * entre microservicios. Solo defines una interfaz con anotaciones y Spring
 * genera la implementación automáticamente.
 */
@FeignClient(name = "employee")  // ← Nombre del servicio (sin URL)
public interface EmployeeClient {

    @GetMapping("/employees")
    List<Employee> getAllEmployees();

    @GetMapping("/employees/department/{departmentId}")
    List<Employee> getEmployeesByDepartment(@PathVariable("departmentId") String departmentId);
}
```

**Cómo funciona:**

| Perfil | Resolución |
|--------|------------|
| `local` | `spring.cloud.openfeign.client.config.employee.url=http://localhost:8081` |
| `local-k8s` | Service Discovery de Kubernetes resuelve `employee` → `employee.default.svc.cluster.local:8081` |

### 2. Circuit Breaker con Fallback

**Archivo:** `department-service/src/main/java/com/cortadai/department/service/DepartmentService.java`

```java
/**
 * 🏢 Servicio de lógica de negocio para Departamentos
 *
 * Este servicio implementa Circuit Breaker para proteger las llamadas
 * al Employee Service. Si el servicio de empleados falla, el circuito
 * se abre y las peticiones subsiguientes reciben una respuesta degradada
 * inmediatamente sin intentar la llamada.
 */
@Service
public class DepartmentService {

    @Autowired
    private EmployeeClient employeeClient;

    /**
     * Obtiene un departamento con sus empleados.
     * Protegido por Circuit Breaker - si employee-service falla repetidamente,
     * el circuito se abre y las llamadas subsiguientes van directo al fallback.
     */
    @CircuitBreaker(name = "employee-service", fallbackMethod = "getDepartmentFallback")
    public Department getDepartmentWithEmployees(String id) {
        log.info("📞 Llamando a Employee Service para departamento {}", id);

        Department dept = findDepartmentById(id);

        // ⚡ Esta llamada está protegida por Circuit Breaker
        List<Employee> employees = employeeClient.getEmployeesByDepartment(id);

        dept.setEmployees(employees);
        return dept;
    }

    /**
     * Método fallback - DEBE tener los mismos parámetros + Throwable
     * Se ejecuta cuando el Circuit Breaker está abierto o hay error.
     */
    private Department getDepartmentFallback(String id, Throwable t) {
        log.warn("⚠️ FALLBACK activado para departamento {}: {}", id, t.getMessage());

        Department dept = findDepartmentById(id);
        dept.setEmployees(Collections.emptyList());
        dept.setMessage("⚠️ Servicio de empleados temporalmente no disponible");

        return dept;
    }
}
```

**Configuración del Circuit Breaker** (`application.yml`):

```yaml
resilience4j:
  circuitbreaker:
    configs:
      default:
        slidingWindowSize: 10              # Rastrea las últimas 10 llamadas
        minimumNumberOfCalls: 5            # Necesita 5 llamadas antes de evaluar
        failureRateThreshold: 50           # 50% de fallos → Abre el circuito
        waitDurationInOpenState: 5s        # Espera 5s antes de probar half-open
        permittedNumberOfCallsInHalfOpenState: 3
```

**Estados del Circuit Breaker:**

```mermaid
stateDiagram-v2
    [*] --> CERRADO
    CERRADO --> ABIERTO: 50% de 10 llamadas fallan
    ABIERTO --> SEMI_ABIERTO: Después de 5 segundos
    SEMI_ABIERTO --> CERRADO: 3 llamadas exitosas
    SEMI_ABIERTO --> ABIERTO: Cualquier fallo

    note right of CERRADO
        Operación normal
        Monitoreando fallos
    end note

    note right of ABIERTO
        Modo fallo rápido
        Todas las peticiones → fallback
        Sin llamadas de red
    end note

    note right of SEMI_ABIERTO
        Probando recuperación
        Peticiones limitadas (3)
    end note
```

### 3. API Gateway con Logging de Peticiones

**Archivo:** `gateway-service/src/main/java/com/cortadai/gateway/filter/LoggingFilter.java`

```java
/**
 * 🔍 Filtro de logging para todas las peticiones del Gateway
 *
 * Este filtro intercepta TODAS las peticiones HTTP que pasan por el Gateway,
 * registrando información útil para debugging y monitoreo.
 *
 * INFORMACIÓN REGISTRADA:
 * - Entrada: Método HTTP y path de la petición
 * - Salida: Código de estado y tiempo de respuesta en ms
 */
@Component
@Order(1)
public class LoggingFilter implements Filter {

    private static final Logger log = LoggerFactory.getLogger(LoggingFilter.class);

    /**
     * Método principal del filtro que intercepta cada petición.
     */
    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {

        HttpServletRequest httpRequest = (HttpServletRequest) request;
        HttpServletResponse httpResponse = (HttpServletResponse) response;

        String method = httpRequest.getMethod();
        String path = httpRequest.getRequestURI();

        // LOG DE ENTRADA: Registrar petición recibida
        log.info("🌐 Gateway recibe: {} {}", method, path);

        // Marcar tiempo de inicio para calcular duración
        long startTime = System.currentTimeMillis();

        try {
            // Continuar con la cadena de filtros
            chain.doFilter(request, response);
        } finally {
            // LOG DE SALIDA: Siempre se ejecuta, incluso con excepciones
            long duration = System.currentTimeMillis() - startTime;
            int statusCode = httpResponse.getStatus();

            log.info("✅ Gateway responde: {} {} → {} ({}ms)",
                    method, path, statusCode, duration);
        }
    }
}
```

### 4. Métricas Personalizadas

**Archivo:** `employee-service/src/main/java/com/cortadai/employee/metrics/EmployeeMetrics.java`

```java
/**
 * 📊 Métricas personalizadas para Employee Service
 *
 * Esta clase define métricas de negocio específicas usando Micrometer.
 * Estas métricas complementan las métricas técnicas automáticas de Spring Boot.
 *
 * MÉTRICAS DEFINIDAS:
 * - employees.fetched.total: Contador de empleados consultados
 * - employees.search.department: Búsquedas por departamento
 * - employees.errors.total: Total de errores
 * - employees.operation.duration: Tiempo de operaciones con percentiles
 */
@Component
public class EmployeeMetrics {

    private final Counter employeesFetched;
    private final Counter departmentSearches;
    private final Counter errors;
    private final Timer operationTimer;

    public EmployeeMetrics(MeterRegistry registry) {
        // Contador: Total de empleados consultados
        this.employeesFetched = Counter.builder("employees.fetched.total")
            .description("Total de empleados consultados")
            .register(registry);

        // Contador: Búsquedas por departamento
        this.departmentSearches = Counter.builder("employees.search.department")
            .description("Número de búsquedas por departamento")
            .register(registry);

        // Contador: Errores
        this.errors = Counter.builder("employees.errors.total")
            .description("Total de errores en employee service")
            .register(registry);

        // Timer: Duración de operaciones con percentiles
        this.operationTimer = Timer.builder("employees.operation.duration")
            .description("Duración de operaciones de empleados")
            .publishPercentiles(0.5, 0.95, 0.99)
            .register(registry);
    }

    public void recordEmployeeFetched() {
        employeesFetched.increment();
    }

    public void recordDepartmentSearch() {
        departmentSearches.increment();
    }

    public void recordError() {
        errors.increment();
    }

    public <T> T timeOperation(Supplier<T> operation) {
        return operationTimer.record(operation);
    }
}
```

**Uso en Controller:**

```java
@RestController
public class EmployeeController {

    private final EmployeeMetrics metrics;

    @GetMapping("/employees")
    public List<Employee> getAllEmployees() {
        return metrics.timeOperation(() -> {
            try {
                List<Employee> employees = fetchEmployees();
                employees.forEach(e -> metrics.recordEmployeeFetched());
                return employees;
            } catch (Exception e) {
                metrics.recordError();
                throw e;
            }
        });
    }
}
```

**Ver Métricas:**

```bash
# Listar todas las métricas
curl http://localhost:8081/actuator/metrics | jq

# Ver métrica específica
curl http://localhost:8081/actuator/metrics/employees.fetched.total | jq

# Respuesta:
# {
#   "name": "employees.fetched.total",
#   "measurements": [{ "value": 12.0 }],
#   "availableTags": []
# }
```

### 5. Indicador de Salud Personalizado

**Archivo:** `employee-service/src/main/java/com/cortadai/employee/health/EmployeeServiceHealthIndicator.java`

```java
/**
 * 💚 Indicador de salud personalizado para Employee Service
 *
 * Este componente extiende el health check estándar de Spring Boot Actuator
 * con verificaciones específicas del servicio.
 *
 * ESTADOS POSIBLES:
 * - UP: Todo funcionando correctamente
 * - DEGRADED: Funcionando con capacidad reducida
 * - DOWN: Servicio no disponible
 */
@Component
public class EmployeeServiceHealthIndicator implements HealthIndicator {

    @Override
    public Health health() {
        try {
            // Verificar conectividad a base de datos
            boolean dbUp = checkDatabase();

            // Verificar disponibilidad de caché
            boolean cacheUp = checkCache();

            if (dbUp && cacheUp) {
                return Health.up()
                    .withDetail("database", "UP")
                    .withDetail("cache", "UP")
                    .build();
            } else if (dbUp) {
                return Health.status("DEGRADED")
                    .withDetail("database", "UP")
                    .withDetail("cache", "DOWN")
                    .withDetail("message", "Caché no disponible, usando solo base de datos")
                    .build();
            } else {
                return Health.down()
                    .withDetail("database", "DOWN")
                    .withDetail("cache", cacheUp ? "UP" : "DOWN")
                    .build();
            }
        } catch (Exception e) {
            return Health.down()
                .withException(e)
                .build();
        }
    }

    private boolean checkDatabase() {
        // Implementación
        return true;
    }

    private boolean checkCache() {
        // Implementación
        return true;
    }
}
```

### 6. Configuración de Trazabilidad Distribuida

**Dependencias** (`pom.xml`):

```xml
<!-- Micrometer Tracing -->
<dependency>
    <groupId>io.micrometer</groupId>
    <artifactId>micrometer-tracing</artifactId>
</dependency>

<!-- Brave Bridge (conecta con Zipkin) -->
<dependency>
    <groupId>io.micrometer</groupId>
    <artifactId>micrometer-tracing-bridge-brave</artifactId>
</dependency>

<!-- Zipkin Reporter -->
<dependency>
    <groupId>io.zipkin.reporter2</groupId>
    <artifactId>zipkin-reporter-brave</artifactId>
</dependency>
```

**Configuración** (`application-local.yml`):

```yaml
management:
  tracing:
    sampling:
      probability: 1.0  # 100% de muestreo en desarrollo
  zipkin:
    tracing:
      endpoint: http://localhost:9411/api/v2/spans
```

**Patrón de Logging** (muestra contexto de traza):

```yaml
logging:
  pattern:
    level: "%d{HH:mm:ss.SSS} %-5p [${spring.application.name:},%X{traceId:-},%X{spanId:-}] [%thread]"
```

**Ejemplo de Salida de Log:**

```
10:23:45.123 INFO  [department,abc123def456,789ghi012jkl] [http-nio-8082-exec-1] ...
                     └─────┬─────┘ └─────┬─────┘ └───┬───┘
                    Nombre Servicio  TraceId      SpanId
```

### 7. Service Discovery de Kubernetes

**Cómo Spring Cloud Kubernetes descubre servicios:**

```mermaid
sequenceDiagram
    participant App as Department Service
    participant SCK as Spring Cloud<br/>Kubernetes
    participant K8s as API de Kubernetes
    participant DNS as CoreDNS

    App->>SCK: @FeignClient(name="employee")
    SCK->>K8s: GET /api/v1/namespaces/default/services/employee
    K8s-->>SCK: Service: employee<br/>ClusterIP: 10.x.x.x<br/>Port: 8081
    SCK->>DNS: Resolver employee.default.svc.cluster.local
    DNS-->>SCK: IP: 10.x.x.x
    SCK-->>App: URL: http://10.x.x.x:8081
    App->>K8s: HTTP GET http://10.x.x.x:8081/employees
```

**RBAC Requerido** (`k8s/rbac.yaml`):

```yaml
apiVersion: v1
kind: ServiceAccount
metadata:
  name: spring-cloud-kubernetes
  namespace: default
---
apiVersion: rbac.authorization.k8s.io/v1
kind: Role
metadata:
  name: spring-cloud-kubernetes
  namespace: default
rules:
  # Leer ConfigMaps para configuración
  - apiGroups: [""]
    resources: ["configmaps"]
    verbs: ["get", "list", "watch"]

  # Leer Services y Endpoints para discovery
  - apiGroups: [""]
    resources: ["services", "endpoints"]
    verbs: ["get", "list", "watch"]

  # Leer Pods para metadata
  - apiGroups: [""]
    resources: ["pods"]
    verbs: ["get", "list", "watch"]
---
apiVersion: rbac.authorization.k8s.io/v1
kind: RoleBinding
metadata:
  name: spring-cloud-kubernetes
  namespace: default
roleRef:
  apiGroup: rbac.authorization.k8s.io
  kind: Role
  name: spring-cloud-kubernetes
subjects:
  - kind: ServiceAccount
    name: spring-cloud-kubernetes
    namespace: default
```

---

## Guía de Testing

### 1. Tests con Mock de Kubernetes (Fabric8)

**Propósito:** Tests unitarios rápidos sin clúster real

**Archivo:** `employee-service/src/test/java/.../EmployeeServiceMockTest.java`

```java
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@EnableKubernetesMockClient(crud = true)  // ← Mock de la API de K8s
class EmployeeServiceMockTest {

    @Autowired
    private MockWebServer mockWebServer;

    @Autowired
    private KubernetesClient kubernetesClient;

    @BeforeEach
    void setUp() {
        // Crear ConfigMap mock
        ConfigMap configMap = new ConfigMapBuilder()
            .withNewMetadata()
                .withName("employee-config")
                .withNamespace("default")
            .endMetadata()
            .withData(Map.of(
                "application.yml", "server:\n  port: 8081\n"
            ))
            .build();

        kubernetesClient.configMaps()
            .inNamespace("default")
            .create(configMap);
    }

    @Test
    void shouldReadConfigFromMockConfigMap() {
        // Verificar que la app lee del ConfigMap mock
        ConfigMap cm = kubernetesClient.configMaps()
            .inNamespace("default")
            .withName("employee-config")
            .get();

        assertNotNull(cm);
        assertTrue(cm.getData().containsKey("application.yml"));
    }
}
```

**Ejecutar:**

```bash
cd employee-service
mvn test -Dtest=EmployeeServiceMockTest
```

### 2. Tests con Kubernetes Real (Testcontainers K3s)

**Propósito:** Tests de integración con clúster K8s real

**Archivo:** `employee-service/src/test/java/.../EmployeeServiceK3sTest.java`

```java
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT)
@Testcontainers
class EmployeeServiceK3sTest {

    @Container
    static K3sContainer k3s = new K3sContainer(
        DockerImageName.parse("rancher/k3s:v1.27.9-k3s1")
    );

    private static KubernetesClient kubernetesClient;

    @BeforeAll
    static void setUp() throws Exception {
        // Obtener kubeconfig del contenedor k3s
        String kubeconfig = k3s.getKubeConfigYaml();

        // Crear cliente de Kubernetes
        Config config = Config.fromKubeconfig(kubeconfig);
        kubernetesClient = new KubernetesClientBuilder()
            .withConfig(config)
            .build();

        // Crear RBAC
        createServiceAccount();
        createRole();
        createRoleBinding();

        // Crear ConfigMap
        createConfigMap();
    }

    @Test
    void shouldConnectToRealK3sCluster() {
        // Verificar que el clúster es accesible
        String version = kubernetesClient.getKubernetesVersion()
            .getGitVersion();

        assertTrue(version.contains("v1.27"));
    }

    @Test
    void shouldReadConfigMapFromRealCluster() {
        ConfigMap cm = kubernetesClient.configMaps()
            .inNamespace("default")
            .withName("employee-config")
            .get();

        assertNotNull(cm);
    }
}
```

**Ejecutar:**

```bash
cd employee-service
mvn test -Dtest=EmployeeServiceK3sTest

# Esto hará:
# 1. Iniciar contenedor k3s (toma ~30 segundos la primera vez)
# 2. Desplegar RBAC y ConfigMap
# 3. Ejecutar tests contra clúster real
# 4. Limpiar contenedor
```

### 3. Tests de Circuit Breaker

**Archivo:** `department-service/src/test/java/com/cortadai/department/CircuitBreakerTest.java`

```java
import com.cortadai.department.DepartmentServiceApplication;
import com.cortadai.department.client.EmployeeClient;
import com.cortadai.department.model.Department;
import com.cortadai.department.service.DepartmentService;

@SpringBootTest(classes = DepartmentServiceApplication.class)
class CircuitBreakerTest {

    @Autowired
    private DepartmentService departmentService;

    @MockBean
    private EmployeeClient employeeClient;

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    @Test
    void shouldOpenCircuitAfterFailures() {
        // Mock del cliente para lanzar excepciones
        when(employeeClient.getEmployeesByDepartment(anyString()))
            .thenThrow(new RuntimeException("Service down"));

        CircuitBreaker cb = circuitBreakerRegistry
            .circuitBreaker("employee-service");

        // Estado inicial: CERRADO
        assertEquals(CircuitBreaker.State.CLOSED, cb.getState());

        // Provocar fallos
        for (int i = 0; i < 10; i++) {
            try {
                departmentService.getDepartmentWithEmployees("1");
            } catch (Exception e) {
                // Esperado
            }
        }

        // El circuito debería abrirse
        assertEquals(CircuitBreaker.State.OPEN, cb.getState());

        // La siguiente llamada debería usar el fallback inmediatamente
        Department dept = departmentService.getDepartmentWithEmployees("1");
        assertNotNull(dept);
        assertTrue(dept.getEmployees().isEmpty());
        assertNotNull(dept.getMessage());
        assertTrue(dept.getMessage().contains("temporalmente no disponible"));
    }
}
```

**Ejecutar:**

```bash
cd department-service
mvn test -Dtest=CircuitBreakerTest
```

---

## Gestión de Secrets con SealedSecrets

Este proyecto implementa **SealedSecrets** para gestionar secrets de forma segura en Kubernetes. SealedSecrets permite cifrar secrets que pueden ser commiteados de forma segura en Git.

### ¿Qué es SealedSecrets?

SealedSecrets es una herramienta de Bitnami que resuelve el problema de cómo almacenar Kubernetes Secrets de forma segura en control de versiones:

```mermaid
graph LR
    A[Secret texto plano] -->|kubeseal| B[SealedSecret cifrado]
    B -->|git push| C[Repositorio Git]
    C -->|kubectl apply| D[Cluster K8s]
    D -->|Controller descifra| E[Secret normal]
    E -->|Usa| F[Pod]

    style A fill:#FFCDD2
    style B fill:#C8E6C9
    style C fill:#C8E6C9
    style E fill:#BBDEFB
```

### Estructura en Este Proyecto

```
k8s/
├── tmp/                              # ⚠️ Solo para desarrollo (en .gitignore)
│   ├── secrets/
│   │   ├── database-secret.yaml     # Credenciales de BD
│   │   └── app-secret.yaml          # JWT, API keys, etc.
│   └── key/
│       └── sealed-secrets-master-key.yaml  # Backup de clave
│
├── sealed-database-secret.yaml      # ✅ Cifrado - seguro en Git
└── sealed-app-secret.yaml           # ✅ Cifrado - seguro en Git
```

### Uso Rápido

```bash
# 1. Instalar controller en el cluster
kubectl apply -f https://github.com/bitnami-labs/sealed-secrets/releases/download/v0.27.2/controller.yaml

# 2. Crear secret sin cifrar (localmente)
cat > k8s/tmp/secrets/my-secret.yaml << 'EOF'
apiVersion: v1
kind: Secret
metadata:
  name: my-secret
  namespace: default
type: Opaque
stringData:
  PASSWORD: "mi-password-secreto"
EOF

# 3. Cifrar con kubeseal
kubeseal -f k8s/tmp/secrets/my-secret.yaml \
  -w k8s/sealed-my-secret.yaml \
  --format yaml

# 4. Aplicar en Kubernetes
kubectl apply -f k8s/sealed-my-secret.yaml

# 5. El controller crea el Secret automáticamente
kubectl get secret my-secret
```

### Documentación Completa

Para instrucciones detalladas sobre instalación, backup de claves, recuperación ante desastres y mejores prácticas, consulta:

📖 **[SEALEDSECRETS.md](SEALEDSECRETS.md)** - Manual completo de SealedSecrets

---

## Resolución de Problemas

### Problemas Comunes y Soluciones

#### 1. **Puerto Ya en Uso**

**Problema:**
```
Web server failed to start. Port 8081 was already in use.
```

**Solución:**
```bash
# Encontrar proceso usando el puerto
lsof -i :8081  # macOS/Linux
netstat -ano | findstr :8081  # Windows

# Matar proceso
kill -9 <PID>  # macOS/Linux
taskkill /PID <PID> /F  # Windows

# O usar puerto diferente
mvn spring-boot:run -Dspring-boot.run.jvmArguments="-Dserver.port=8091"
```

#### 2. **Cliente Feign Conexión Rechazada (Modo Local)**

**Problema:**
```
feign.RetryableException: Connection refused executing GET http://localhost:8081/employees
```

**Solución:**
- Asegúrate de que employee-service está corriendo en el puerto 8081
- Verifica que el perfil está configurado como `local`: `-Dspring-boot.run.profiles=local`
- Verifica que la URL en `application-local.yml` coincide con el servicio en ejecución

#### 3. **Service Discovery No Funciona (Kubernetes)**

**Problema:**
```
java.net.UnknownHostException: employee.default.svc.cluster.local
```

**Solución:**
```bash
# Verificar que el service existe
kubectl get svc employee

# Verificar resolución DNS dentro del pod
kubectl exec -it <pod-name> -- nslookup employee.default.svc.cluster.local

# Verificar que RBAC está aplicado
kubectl get serviceaccount spring-cloud-kubernetes
kubectl get role spring-cloud-kubernetes

# Verificar que el pod usa el service account correcto
kubectl get pod <pod-name> -o yaml | grep serviceAccountName
```

#### 4. **ConfigMap No Se Carga (Kubernetes)**

**Problema:**
El servicio arranca pero no lee la configuración del ConfigMap

**Solución:**
```bash
# Verificar que el ConfigMap existe
kubectl get configmap <service-name>-config

# Verificar contenido del ConfigMap
kubectl describe configmap <service-name>-config

# Verificar que el perfil es local-k8s
kubectl logs deployment/<service> | grep "The following profiles are active"
# Debería mostrar: local-k8s

# Verificar montaje de volumen
kubectl describe pod <pod-name> | grep -A 5 "Mounts:"
# Debería mostrar: /config from config-volume
```

#### 5. **Circuit Breaker No Se Abre**

**Problema:**
El circuit breaker no se abre a pesar de los fallos

**Solución:**
- Verifica que se alcanzó `minimumNumberOfCalls` (por defecto 5)
- Verifica que la tasa de fallos supera el umbral (por defecto 50%)
- Habilita logging de debug:
  ```yaml
  logging:
    level:
      io.github.resilience4j: DEBUG
  ```
- Verifica las métricas:
  ```bash
  curl http://localhost:8082/actuator/metrics/resilience4j.circuitbreaker.state | jq
  ```

#### 6. **Imagen de Minikube No Encontrada**

**Problema:**
```
Failed to pull image "employee-service:latest": rpc error: code = Unknown
```

**Solución:**
```bash
# Verificar que estás usando el daemon Docker de Minikube
eval $(minikube -p minikube docker-env)

# Reconstruir imagen
docker build -t employee-service:latest .

# Verificar que la imagen existe
docker images | grep employee-service

# Asegurar que el deployment usa imagePullPolicy: Never
kubectl get deployment employee -o yaml | grep imagePullPolicy
# Debería ser: imagePullPolicy: Never
```

#### 7. **Zipkin No Recibe Trazas**

**Problema:**
No aparecen trazas en la UI de Zipkin

**Solución:**
```bash
# Verificar que Zipkin es accesible
curl http://localhost:9411/health

# Verificar probabilidad de muestreo
# Debería ser 1.0 (100%) en desarrollo
kubectl logs deployment/employee | grep "probability"

# Probar propagación de trazas
curl -v http://localhost:8080/employees
# Buscar headers de traza en la respuesta

# Verificar configuración del endpoint de Zipkin
kubectl logs deployment/employee | grep "zipkin"
```

#### 8. **Build de Maven Falla**

**Problema:**
```
[ERROR] Failed to execute goal ... compiler ... Source option 21 is no longer supported
```

**Solución:**
```bash
# Verificar versión de Java
java -version
# Debería ser: openjdk version "21"

# Configurar JAVA_HOME
export JAVA_HOME=$(/usr/libexec/java_home -v 21)  # macOS
# o
export JAVA_HOME=/path/to/java-21  # Linux

# Limpiar y reconstruir
mvn clean install -DskipTests
```

#### 9. **Testcontainers Falla al Iniciar**

**Problema:**
```
Could not start Testcontainer: org.testcontainers.containers.ContainerLaunchException
```

**Solución:**
```bash
# Verificar que Docker está corriendo
docker ps

# Verificar que el daemon de Docker es accesible
docker info

# Aumentar recursos de Docker
# Docker Desktop → Settings → Resources
# - CPUs: 4+
# - Memory: 8 GB+
# - Disk: 20 GB+

# Descargar imagen k3s manualmente
docker pull rancher/k3s:v1.27.9-k3s1
```

#### 10. **Spring Boot Admin No Descubre Servicios**

**Problema:**
El dashboard de Admin no muestra aplicaciones registradas

**Solución:**
```bash
# Verificar que los servicios exponen endpoints de actuator
curl http://localhost:8081/actuator | jq

# Verificar que existe la dependencia del cliente de Spring Boot Admin
# Cada servicio debería tener:
<dependency>
    <groupId>de.codecentric</groupId>
    <artifactId>spring-boot-admin-starter-client</artifactId>
</dependency>

# Verificar que la URL del admin está configurada
# application.yml debería tener:
spring:
  boot:
    admin:
      client:
        url: http://localhost:9090
```

---

## Recursos Adicionales

### Hoja de Referencia de Comandos Útiles

```bash
# Maven
mvn clean install                    # Compilar todo
mvn clean package -DskipTests        # Compilar sin tests
mvn spring-boot:run -Dspring-boot.run.profiles=local  # Ejecutar con perfil
mvn test -Dtest=ClassName            # Ejecutar test específico

# Docker
eval $(minikube docker-env)          # Usar Docker de Minikube
docker build -t service:latest .     # Construir imagen
docker images | grep service         # Listar imágenes
docker ps                            # Contenedores en ejecución

# Kubectl
kubectl get pods                     # Listar pods
kubectl get svc                      # Listar services
kubectl logs -f deployment/employee  # Seguir logs
kubectl describe pod <pod-name>      # Detalles del pod
kubectl exec -it <pod> -- sh         # Shell dentro del pod
kubectl port-forward svc/gateway 8080:8080  # Port forward
kubectl delete pod <pod-name>        # Eliminar pod (se recrea)
kubectl scale deployment employee --replicas=3  # Escalar

# Minikube
minikube start                       # Iniciar clúster
minikube stop                        # Detener clúster
minikube ip                          # Obtener IP del clúster
minikube service gateway --url       # Obtener URL del service
minikube dashboard                   # Abrir dashboard

# Testing
curl http://localhost:8080/employees | jq  # Probar endpoint
curl http://localhost:8081/actuator/health  # Health check
curl http://localhost:9411/health    # Health de Zipkin
```

### Registros de Decisiones de Arquitectura

**¿Por qué Spring Cloud Kubernetes en lugar de Consul/Eureka?**
- Integración nativa con Kubernetes
- No necesita service registry externo
- Usa Kubernetes Services (ya existentes)
- Despliegue más simple (sin pods de Consul/Eureka)

**¿Por qué Resilience4j en lugar de Hystrix?**
- Hystrix está deprecated
- Resilience4j es ligero (sin dependencia de RxJava)
- Mejor soporte para programación funcional de Java 8+
- Mantenimiento activo y comunidad

**¿Por qué Micrometer + Zipkin en lugar de Jaeger?**
- Micrometer es el framework estándar de observabilidad de Spring
- Fácil integración con Spring Boot Actuator
- Zipkin es más simple de desplegar localmente
- Se puede cambiar a Jaeger después (misma API)

**¿Por qué Gateway MVC en lugar de Gateway Reactive?**
- Modelo de programación más simple (blocking)
- Debugging más fácil
- Suficiente para la mayoría de casos de uso
- Se puede actualizar a reactive después si es necesario

---

## Resumen

Ahora tienes un entendimiento completo de:

✅ **Arquitectura** - Cómo se comunican los 5 microservicios
✅ **Configuración Dual** - Modos Local vs Kubernetes
✅ **Compilación** - Proyecto Maven multi-módulo
✅ **Ejecución Local** - Sin Kubernetes
✅ **Ejecución en Minikube** - Despliegue completo en Kubernetes
✅ **Patrones de Código** - Feign, Circuit Breakers, Trazabilidad
✅ **Testing** - Mock, K3s, tests de Circuit Breaker
✅ **Resolución de Problemas** - Problemas comunes y soluciones

### Próximos Pasos

1. **Experimenta** - Modifica configuraciones, rompe cosas, arreglalas
2. **Lee la Documentación del Tutorial** - Ver desde `01-conceptos-fundamentales.md` hasta `06-secrets-seguridad.md`
3. **Extiende** - Añade tu propio servicio, implementa nuevas funcionalidades
4. **Producción** - Aprende sobre Istio, ArgoCD, monitorización

**¡Feliz Codificación!** 🚀
