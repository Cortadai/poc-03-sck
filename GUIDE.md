# Developer Guide - Spring Cloud Kubernetes Microservices

> **Comprehensive guide for new developers** learning to build, run, and understand this microservices architecture.

## Table of Contents

- [Introduction](#introduction)
- [Architecture Overview](#architecture-overview)
- [Understanding Dual Configuration](#understanding-dual-configuration)
- [Prerequisites](#prerequisites)
- [Part 1: Compiling the Project](#part-1-compiling-the-project)
- [Part 2: Running Locally (No Kubernetes)](#part-2-running-locally-no-kubernetes)
- [Part 3: Running on Minikube](#part-3-running-on-minikube)
- [Code Deep Dive](#code-deep-dive)
- [Testing Guide](#testing-guide)
- [Troubleshooting](#troubleshooting)

---

## Introduction

This project demonstrates a **production-grade microservices architecture** using Spring Cloud Kubernetes. It showcases:

✅ **Service Discovery** - Services find each other automatically in Kubernetes
✅ **Configuration Management** - External configuration via ConfigMaps
✅ **Resilience Patterns** - Circuit Breakers for fault tolerance
✅ **Distributed Tracing** - End-to-end request tracking with Zipkin
✅ **API Gateway** - Single entry point for all services
✅ **Observability** - Metrics, health checks, and monitoring

### The Five Services

| Service | Port | Purpose | Dependencies |
|---------|------|---------|--------------|
| **gateway-service** | 8080 | API Gateway - Routes all requests | None (entry point) |
| **admin-service** | 9090 | Spring Boot Admin - Monitoring dashboard | None |
| **employee-service** | 8081 | Employee management (leaf service) | None |
| **department-service** | 8082 | Department management | → employee-service |
| **organization-service** | 8083 | Organization management | → department-service → employee-service |

---

## Architecture Overview

### System Architecture

```mermaid
graph TB
    Client[Client/Browser]
    Gateway[Gateway Service :8080]
    Admin[Admin Service :9090]
    Org[Organization Service :8083]
    Dept[Department Service :8082]
    Emp[Employee Service :8081]
    Zipkin[Zipkin :9411]

    Client -->|HTTP Requests| Gateway
    Gateway -->|Route /employees/**| Emp
    Gateway -->|Route /departments/**| Dept
    Gateway -->|Route /organizations/**| Org

    Org -->|OpenFeign| Dept
    Org -->|OpenFeign| Emp
    Dept -->|OpenFeign| Emp

    Gateway -.->|Traces| Zipkin
    Org -.->|Traces| Zipkin
    Dept -.->|Traces| Zipkin
    Emp -.->|Traces| Zipkin

    Admin -.->|Monitors| Gateway
    Admin -.->|Monitors| Org
    Admin -.->|Monitors| Dept
    Admin -.->|Monitors| Emp

    style Gateway fill:#4CAF50,color:#fff
    style Emp fill:#2196F3,color:#fff
    style Dept fill:#2196F3,color:#fff
    style Org fill:#2196F3,color:#fff
    style Zipkin fill:#FF9800,color:#fff
    style Admin fill:#9C27B0,color:#fff
```

### Request Flow Example

```mermaid
sequenceDiagram
    participant Client
    participant Gateway
    participant Organization
    participant Department
    participant Employee
    participant Zipkin

    Client->>Gateway: GET /organizations/1
    activate Gateway
    Note over Gateway: Generate TraceId: abc123
    Gateway->>Organization: Forward request
    activate Organization

    Organization->>Department: GET /departments?org=1
    activate Department
    Department->>Employee: GET /employees?dept=1
    activate Employee
    Employee-->>Department: [employees]
    deactivate Employee
    Department-->>Organization: [departments with employees]
    deactivate Department
    Organization-->>Gateway: [organization tree]
    deactivate Organization
    Gateway-->>Client: JSON Response
    deactivate Gateway

    Gateway--)Zipkin: Send span
    Organization--)Zipkin: Send span
    Department--)Zipkin: Send span
    Employee--)Zipkin: Send span

    Note over Zipkin: All spans share TraceId: abc123
```

### Circuit Breaker Flow

```mermaid
stateDiagram-v2
    [*] --> Closed: Initial State
    Closed --> Open: Failures exceed threshold<br/>(50% of 10 calls)
    Open --> HalfOpen: After 5 seconds
    HalfOpen --> Closed: Success calls
    HalfOpen --> Open: Failure detected
    Open --> [*]: Fallback method executes

    note right of Closed
        Normal operation
        Requests pass through
    end note

    note right of Open
        Fast-fail mode
        Immediate fallback
        No downstream calls
    end note

    note right of HalfOpen
        Testing mode
        Limited requests
        Evaluating recovery
    end note
```

---

## Understanding Dual Configuration

This project uses a **dual-configuration philosophy** to support two environments:

### Configuration Philosophy

```mermaid
graph LR
    A[application.yml] -->|Common Config| B{Profile Active?}
    B -->|local| C[application-local.yml]
    B -->|local-k8s| D[application-local-k8s.yml]

    C -->|Hardcoded URLs| E[localhost:8081, etc.]
    D -->|Service Discovery| F[employee, department, etc.]

    D -->|Reads from| G[ConfigMap in K8s]

    style A fill:#FFF9C4
    style C fill:#BBDEFB
    style D fill:#C8E6C9
    style G fill:#F8BBD0
```

### File Structure per Service

Each service has **three configuration files**:

```
employee-service/src/main/resources/
├── application.yml           # Common config (always loaded)
├── application-local.yml     # Local development (no K8s)
└── application-local-k8s.yml # Kubernetes mode
```

### Configuration Comparison Table

| Aspect | `application-local.yml` | `application-local-k8s.yml` |
|--------|------------------------|----------------------------|
| **Kubernetes Discovery** | ❌ `enabled: false` | ✅ `enabled: true` |
| **ConfigMap Loading** | ❌ `enabled: false` | ✅ `enabled: true` |
| **Service URLs** | Explicit localhost URLs | Service names (DNS resolution) |
| **Gateway Routes** | `uri: http://localhost:8081` | `uri: lb://employee` |
| **Feign Clients** | `url: http://localhost:8081` | No URL (service discovery) |
| **Zipkin Endpoint** | `localhost:9411` | `zipkin:9411` (K8s service) |
| **Use Case** | Development on your machine | Minikube/k3s deployment |

### Example: Gateway Routes

**Local Mode** (`application-local.yml`):
```yaml
spring:
  cloud:
    gateway:
      server:
        webmvc:
          routes:
            - id: employee-service
              uri: http://localhost:8081  # ← Direct URL
              predicates:
                - Path=/employees/**
```

**Kubernetes Mode** (`application-local-k8s.yml`):
```yaml
spring:
  cloud:
    gateway:
      server:
        webmvc:
          routes:
            - id: employee-service
              uri: lb://employee  # ← Service name, load-balanced
              predicates:
                - Path=/employees/**
```

### Example: Feign Client Configuration

**Local Mode** (`application-local.yml`):
```yaml
spring:
  cloud:
    openfeign:
      client:
        config:
          employee:  # Matches @FeignClient(name = "employee")
            url: http://localhost:8081  # ← Explicit URL
            connectTimeout: 5000
            readTimeout: 5000
```

**Kubernetes Mode** (`application-local-k8s.yml`):
```yaml
spring:
  cloud:
    kubernetes:
      discovery:
        enabled: true  # ← No URL needed, uses service discovery
```

The Feign client code remains **the same** in both modes:
```java
@FeignClient(name = "employee")  // Service name only
public interface EmployeeClient {
    @GetMapping("/employees")
    List<Employee> getAllEmployees();
}
```

---

## Prerequisites

Before starting, ensure you have:

### Required Tools

| Tool | Version | Check Command | Purpose |
|------|---------|---------------|---------|
| **Java** | 21+ | `java -version` | Runtime |
| **Maven** | 3.9+ | `mvn -version` | Build tool |
| **Docker** | Latest | `docker --version` | Container runtime |
| **kubectl** | Latest | `kubectl version --client` | K8s CLI |
| **Minikube** | Latest | `minikube version` | Local K8s cluster |

### Optional Tools

- **curl** or **Postman** - API testing
- **jq** - JSON parsing in terminal
- **k9s** - Kubernetes CLI UI (highly recommended)

### Installation Quick Links

```bash
# Install Minikube (macOS)
brew install minikube

# Install Minikube (Windows - Chocolatey)
choco install minikube

# Install kubectl
brew install kubectl  # macOS
choco install kubernetes-cli  # Windows

# Verify installations
minikube version
kubectl version --client
docker --version
java -version
mvn -version
```

---

## Part 1: Compiling the Project

### Step 1: Clone and Navigate

```bash
cd C:\Proyectos\Formacion\poc-03-sck
```

### Step 2: Understanding the Maven Structure

This is a **multi-module Maven project** with a parent aggregator POM:

```
poc-03-sck/
├── pom.xml                        ← Parent POM (aggregator)
├── gateway-service/pom.xml
├── admin-service/pom.xml
├── employee-service/pom.xml
├── department-service/pom.xml
└── organization-service/pom.xml
```

The parent POM defines:
- **Dependency versions** (Spring Boot 3.5.7, Spring Cloud 2025.0.0, Java 21)
- **Plugin configurations** (compiler, surefire)
- **Module list** (all 5 services)

### Step 3: Clean Build All Modules

```bash
# From root directory
mvn clean install

# Output you'll see:
# [INFO] Reactor Summary:
# [INFO] poc-03-sck ......................................... SUCCESS
# [INFO] admin-service ...................................... SUCCESS
# [INFO] gateway-service .................................... SUCCESS
# [INFO] employee-service ................................... SUCCESS
# [INFO] department-service ................................. SUCCESS
# [INFO] organization-service ............................... SUCCESS
```

**What happens:**
1. Maven downloads all dependencies
2. Compiles all Java classes
3. Runs all tests (unit + integration)
4. Packages each service as a JAR file
5. Installs JARs to local Maven repository (`~/.m2/repository`)

### Step 4: Verify Build Artifacts

```bash
# Check that JARs were created
ls -l */target/*.jar

# You should see:
# admin-service/target/admin-service-1.0.0.jar
# gateway-service/target/gateway-service-1.0.0.jar
# employee-service/target/employee-service-1.0.0.jar
# department-service/target/department-service-1.0.0.jar
# organization-service/target/organization-service-1.0.0.jar
```

### Step 5: Build Individual Service (Optional)

```bash
# Navigate to specific service
cd employee-service

# Build only this module
mvn clean package

# Skip tests for faster build
mvn clean package -DskipTests
```

### Step 6: Run Tests Only

```bash
# All modules
mvn test

# Single test class
cd employee-service
mvn test -Dtest=EmployeeServiceMockTest

# Specific test method
mvn test -Dtest=CircuitBreakerTest#shouldOpenCircuitAfterFailures
```

---

## Part 2: Running Locally (No Kubernetes)

This mode uses **profile: local** and runs all services on your machine without Kubernetes.

### Architecture in Local Mode

```mermaid
graph LR
    Client[Client] -->|:8080| Gateway[Gateway]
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

### Step 1: Start Zipkin (Optional but Recommended)

```bash
# Using Docker
docker run -d -p 9411:9411 --name zipkin openzipkin/zipkin:latest

# Verify it's running
curl http://localhost:9411/health
# Response: {"status":"UP"}

# Access UI
open http://localhost:9411
```

### Step 2: Start Services in Order

**Important:** Start services in reverse-dependency order (leaf services first).

#### Terminal 1: Employee Service (Leaf - No Dependencies)

```bash
cd employee-service
mvn spring-boot:run -Dspring-boot.run.profiles=local

# Wait for log message:
# Started EmployeeServiceApplication in X seconds
# Tomcat started on port(s): 8081 (http)
```

#### Terminal 2: Department Service (Depends on Employee)

```bash
cd department-service
mvn spring-boot:run -Dspring-boot.run.profiles=local

# Wait for:
# Started DepartmentServiceApplication in X seconds
# Tomcat started on port(s): 8082 (http)
```

#### Terminal 3: Organization Service (Depends on Department & Employee)

```bash
cd organization-service
mvn spring-boot:run -Dspring-boot.run.profiles=local

# Wait for:
# Started OrganizationServiceApplication in X seconds
# Tomcat started on port(s): 8083 (http)
```

#### Terminal 4: Gateway Service (Routes to All)

```bash
cd gateway-service
mvn spring-boot:run -Dspring-boot.run.profiles=local

# Wait for:
# Started GatewayServiceApplication in X seconds
# Tomcat started on port(s): 8080 (http)
```

#### Terminal 5: Admin Service (Optional - Monitoring)

```bash
cd admin-service
mvn spring-boot:run -Dspring-boot.run.profiles=local

# Wait for:
# Started AdminServiceApplication in X seconds
# Tomcat started on port(s): 9090 (http)
```

### Step 3: Verify All Services Are Running

```bash
# Check employee service
curl http://localhost:8081/actuator/health
# {"status":"UP"}

# Check department service
curl http://localhost:8082/actuator/health
# {"status":"UP"}

# Check organization service
curl http://localhost:8083/actuator/health
# {"status":"UP"}

# Check gateway
curl http://localhost:8080/actuator/health
# {"status":"UP"}
```

### Step 4: Test API Endpoints

#### Via Gateway (Recommended)

```bash
# Get all employees (via gateway)
curl http://localhost:8080/employees | jq

# Get employees by department
curl http://localhost:8080/employees/department/1 | jq

# Get all departments
curl http://localhost:8080/departments | jq

# Get department with employees (tests circuit breaker)
curl http://localhost:8080/departments/1 | jq

# Get organizations
curl http://localhost:8080/organizations | jq
```

#### Direct Service Access

```bash
# Direct to employee service
curl http://localhost:8081/employees | jq

# Direct to department service
curl http://localhost:8082/departments | jq

# Direct to organization service
curl http://localhost:8083/organizations | jq
```

### Step 5: Access API Documentation

Each service exposes Swagger UI:

```bash
# Employee Service
open http://localhost:8081/swagger-ui.html

# Department Service
open http://localhost:8082/swagger-ui.html

# Organization Service
open http://localhost:8083/swagger-ui.html
```

### Step 6: View Distributed Traces

1. Make some requests via gateway
2. Open Zipkin UI: http://localhost:9411
3. Click "Run Query" to see traces
4. Click on a trace to see the full request flow

### Step 7: Monitor with Spring Boot Admin

```bash
# Open Admin UI
open http://localhost:9090

# You'll see all registered services with:
# - Health status
# - Memory usage
# - Thread count
# - Logs
```

### Step 8: Test Circuit Breaker

```bash
# 1. Stop employee service (Ctrl+C in Terminal 1)

# 2. Request department with employees
curl http://localhost:8080/departments/1 | jq

# Expected response (degraded mode):
# {
#   "id": "1",
#   "name": "Ingeniería",
#   "employees": [],
#   "message": "⚠️ Servicio de empleados temporalmente no disponible"
# }

# 3. Restart employee service
cd employee-service
mvn spring-boot:run -Dspring-boot.run.profiles=local

# 4. Request again - should work normally
curl http://localhost:8080/departments/1 | jq
```

### Step 9: Stopping Services

```bash
# In each terminal, press Ctrl+C

# Stop Zipkin container
docker stop zipkin
docker rm zipkin
```

---

## Part 3: Running on Minikube

This mode uses **profile: local-k8s** and deploys services to a local Kubernetes cluster.

### Deployment Architecture

```mermaid
graph TB
    subgraph "Your Machine"
        Browser[Browser]
        Docker[Docker]
    end

    subgraph "Minikube Cluster"
        subgraph "Namespace: default"
            Gateway[Gateway Pod<br/>:8080]
            Emp[Employee Pod<br/>:8081]
            Dept[Department Pod<br/>:8082]
            Org[Organization Pod<br/>:8083]
            Zipkin[Zipkin Pod<br/>:9411]

            GwSvc[Gateway Service<br/>NodePort 30080]
            EmpSvc[Employee Service<br/>ClusterIP]
            DeptSvc[Department Service<br/>ClusterIP]
            OrgSvc[Organization Service<br/>ClusterIP]
            ZipSvc[Zipkin Service<br/>ClusterIP]

            EmpCM[Employee ConfigMap]
            DeptCM[Department ConfigMap]
            OrgCM[Organization ConfigMap]
            GwCM[Gateway ConfigMap]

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

    Emp -.->|Reads| EmpCM
    Dept -.->|Reads| DeptCM
    Org -.->|Reads| OrgCM
    Gateway -.->|Reads| GwCM

    Emp -.->|Uses| SA
    Dept -.->|Uses| SA
    Org -.->|Uses| SA
    Gateway -.->|Uses| SA

    SA -.->|Bound to| RB
    RB -.->|Grants| Role

    Emp -->|Sends traces| Zipkin
    Dept -->|Sends traces| Zipkin
    Org -->|Sends traces| Zipkin
    Gateway -->|Sends traces| Zipkin

    style Gateway fill:#4CAF50,color:#fff
    style Emp fill:#2196F3,color:#fff
    style Dept fill:#2196F3,color:#fff
    style Org fill:#2196F3,color:#fff
    style Zipkin fill:#FF9800,color:#fff
```

### Step 1: Start Minikube

```bash
# Start Minikube with sufficient resources
minikube start --cpus=4 --memory=8192 --driver=docker

# Verify it's running
minikube status
# Output:
# minikube
# type: Control Plane
# host: Running
# kubelet: Running
# apiserver: Running
# kubeconfig: Configured

# Verify kubectl is connected
kubectl cluster-info
# Kubernetes control plane is running at https://...
```

### Step 2: Configure Docker to Use Minikube's Docker Daemon

**Critical Step:** This makes Docker images available inside Minikube without pushing to a registry.

```bash
# Configure shell to use Minikube's Docker
eval $(minikube -p minikube docker-env)

# Verify you're using Minikube's Docker
docker ps
# You should see Minikube's Kubernetes containers
```

**Note:** Run this command in **every new terminal** where you'll build Docker images.

### Step 3: Build Docker Images

```bash
# From root directory, build all JARs first
mvn clean package -DskipTests

# Build Docker image for each service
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

### Step 4: Verify Images in Minikube

```bash
# List images in Minikube's Docker
docker images | grep service

# Expected output:
# employee-service        latest    ...    ...    ...
# department-service      latest    ...    ...    ...
# organization-service    latest    ...    ...    ...
# gateway-service         latest    ...    ...    ...
# admin-service           latest    ...    ...    ...
```

### Step 5: Deploy RBAC (Required for Spring Cloud Kubernetes)

```bash
# Apply ServiceAccount, Role, and RoleBinding
kubectl apply -f k8s/rbac.yaml

# Verify RBAC resources
kubectl get serviceaccount spring-cloud-kubernetes
kubectl get role spring-cloud-kubernetes
kubectl get rolebinding spring-cloud-kubernetes
```

**What this does:**
- Creates a ServiceAccount named `spring-cloud-kubernetes`
- Grants permissions to read ConfigMaps, Secrets, Services, Endpoints, Pods
- Required for Spring Cloud Kubernetes to access the Kubernetes API

### Step 6: Deploy Zipkin

```bash
# Deploy Zipkin for distributed tracing
kubectl apply -f k8s/zipkin/deployment.yaml
kubectl apply -f k8s/zipkin/service.yaml

# Wait for Zipkin to be ready
kubectl wait --for=condition=ready pod -l app=zipkin --timeout=120s

# Verify
kubectl get pod -l app=zipkin
# NAME                     READY   STATUS    RESTARTS   AGE
# zipkin-xxxxxxxxxx-xxxxx  1/1     Running   0          30s
```

### Step 7: Deploy Services

Deploy in order (leaf services first):

#### Deploy Employee Service

```bash
cd employee-service

# Apply ConfigMap
kubectl apply -f k8s/configmap.yaml

# Apply Service (ClusterIP)
kubectl apply -f k8s/service.yaml

# Apply Deployment
kubectl apply -f k8s/deployment.yaml

# Wait for pods to be ready
kubectl wait --for=condition=ready pod -l app=employee --timeout=120s

# Verify
kubectl get pod -l app=employee
# NAME                        READY   STATUS    RESTARTS   AGE
# employee-xxxxxxxxxx-xxxxx   1/1     Running   0          45s
# employee-xxxxxxxxxx-xxxxx   1/1     Running   0          45s
```

#### Deploy Department Service

```bash
cd ../department-service

kubectl apply -f k8s/configmap.yaml
kubectl apply -f k8s/service.yaml
kubectl apply -f k8s/deployment.yaml

kubectl wait --for=condition=ready pod -l app=department --timeout=120s
kubectl get pod -l app=department
```

#### Deploy Organization Service

```bash
cd ../organization-service

kubectl apply -f k8s/configmap.yaml
kubectl apply -f k8s/service.yaml
kubectl apply -f k8s/deployment.yaml

kubectl wait --for=condition=ready pod -l app=organization --timeout=120s
kubectl get pod -l app=organization
```

#### Deploy Gateway Service

```bash
cd ../gateway-service

kubectl apply -f k8s/configmap.yaml
kubectl apply -f k8s/service.yaml  # NodePort 30080
kubectl apply -f k8s/deployment.yaml

kubectl wait --for=condition=ready pod -l app=gateway --timeout=120s
kubectl get pod -l app=gateway
```

#### Deploy Admin Service (Optional)

```bash
cd ../admin-service

kubectl apply -f k8s/configmap.yaml
kubectl apply -f k8s/service.yaml
kubectl apply -f k8s/deployment.yaml

kubectl wait --for=condition=ready pod -l app=admin --timeout=120s
kubectl get pod -l app=admin
```

### Step 8: Verify All Deployments

```bash
# Check all pods
kubectl get pods

# Expected output:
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

# Check all services
kubectl get svc

# Expected output:
# NAME           TYPE        CLUSTER-IP       EXTERNAL-IP   PORT(S)          AGE
# employee       ClusterIP   10.x.x.x         <none>        8081/TCP         2m
# department     ClusterIP   10.x.x.x         <none>        8082/TCP         2m
# organization   ClusterIP   10.x.x.x         <none>        8083/TCP         2m
# gateway        NodePort    10.x.x.x         <none>        8080:30080/TCP   1m
# zipkin         ClusterIP   10.x.x.x         <none>        9411/TCP         3m
```

### Step 9: Access Gateway Service

```bash
# Get Minikube IP
minikube ip
# Example: 192.168.49.2

# Access gateway via NodePort
curl http://$(minikube ip):30080/employees | jq

# Or use minikube service command (opens browser)
minikube service gateway --url
# http://192.168.49.2:30080
```

### Step 10: Test Service Discovery

```bash
# Get a pod name
EMPLOYEE_POD=$(kubectl get pod -l app=employee -o jsonpath='{.items[0].metadata.name}')

# Test DNS resolution inside pod
kubectl exec -it $EMPLOYEE_POD -- nslookup department.default.svc.cluster.local

# Expected output:
# Server:    10.96.0.10
# Address 1: 10.96.0.10 kube-dns.kube-system.svc.cluster.local
#
# Name:      department.default.svc.cluster.local
# Address 1: 10.x.x.x department.default.svc.cluster.local
```

### Step 11: View Logs

```bash
# Follow logs of a specific pod
kubectl logs -f deployment/employee

# View logs with trace IDs
kubectl logs deployment/department | grep traceId

# View all logs from a service
kubectl logs -l app=gateway --tail=50
```

### Step 12: Access Zipkin UI

```bash
# Port-forward Zipkin
kubectl port-forward svc/zipkin 9411:9411 &

# Open browser
open http://localhost:9411

# Make some requests first
curl http://$(minikube ip):30080/organizations | jq

# Then search in Zipkin UI
```

### Step 13: Test Configuration Update

```bash
# Edit employee ConfigMap
kubectl edit configmap employee-config

# Change a value, save and exit
# The application will reload configuration automatically (if reload is enabled)

# Verify change took effect
kubectl logs deployment/employee | grep "Refreshing"
```

### Step 14: Test Circuit Breaker in Kubernetes

```bash
# Scale employee service to 0 replicas (simulate failure)
kubectl scale deployment employee --replicas=0

# Wait for pods to terminate
kubectl get pods -l app=employee --watch

# Test department endpoint (should use fallback)
curl http://$(minikube ip):30080/departments/1 | jq

# Expected response:
# {
#   "id": "1",
#   "name": "Ingeniería",
#   "employees": [],
#   "message": "⚠️ Servicio de empleados temporalmente no disponible"
# }

# Scale back up
kubectl scale deployment employee --replicas=2

# Wait and test again - should work normally
kubectl wait --for=condition=ready pod -l app=employee
curl http://$(minikube ip):30080/departments/1 | jq
```

### Step 15: Cleanup

```bash
# Delete all resources
kubectl delete -f employee-service/k8s/
kubectl delete -f department-service/k8s/
kubectl delete -f organization-service/k8s/
kubectl delete -f gateway-service/k8s/
kubectl delete -f admin-service/k8s/
kubectl delete -f k8s/zipkin/
kubectl delete -f k8s/rbac.yaml

# Or delete everything in namespace
kubectl delete all --all -n default

# Stop Minikube
minikube stop

# Delete Minikube cluster (optional)
minikube delete
```

---

## Code Deep Dive

### 1. OpenFeign Client

**File:** `department-service/src/main/java/com/entelgy/EmployeeClient.java`

```java
@Service
@FeignClient(name = "employee")  // ← Service name (no URL)
public interface EmployeeClient {

    @GetMapping("/employees")
    List<Employee> getAllEmployees();

    @GetMapping("/employees/department/{departmentId}")
    List<Employee> getEmployeesByDepartment(@PathVariable("departmentId") String departmentId);
}
```

**How it works:**

| Profile | Resolution |
|---------|------------|
| `local` | `spring.cloud.openfeign.client.config.employee.url=http://localhost:8081` |
| `local-k8s` | Kubernetes Service Discovery resolves `employee` → `employee.default.svc.cluster.local:8081` |

### 2. Circuit Breaker with Fallback

**File:** `department-service/src/main/java/com/entelgy/DepartmentService.java`

```java
@Service
public class DepartmentService {

    @Autowired
    private EmployeeClient employeeClient;

    /**
     * Protected by Circuit Breaker
     * - If employee-service fails repeatedly → Circuit opens
     * - Subsequent requests → Immediate fallback (no network call)
     */
    @CircuitBreaker(name = "employee-service", fallbackMethod = "getDepartmentFallback")
    public Department getDepartmentWithEmployees(String id) {
        log.info("📞 Calling Employee Service for department {}", id);

        Department dept = findDepartmentById(id);

        // ⚡ This call is protected by Circuit Breaker
        List<Employee> employees = employeeClient.getEmployeesByDepartment(id);

        dept.setEmployees(employees);
        return dept;
    }

    /**
     * Fallback method - MUST have same parameters + Throwable
     */
    private Department getDepartmentFallback(String id, Throwable t) {
        log.warn("⚠️ FALLBACK activated for department {}: {}", id, t.getMessage());

        Department dept = findDepartmentById(id);
        dept.setEmployees(Collections.emptyList());
        dept.setMessage("⚠️ Employee service temporarily unavailable");

        return dept;
    }
}
```

**Circuit Breaker Configuration** (`application.yml`):

```yaml
resilience4j:
  circuitbreaker:
    configs:
      default:
        slidingWindowSize: 10              # Track last 10 calls
        minimumNumberOfCalls: 5            # Need 5 calls before evaluating
        failureRateThreshold: 50           # 50% failures → Open circuit
        waitDurationInOpenState: 5s        # Wait 5s before trying half-open
        permittedNumberOfCallsInHalfOpenState: 3
```

**Circuit Breaker States:**

```mermaid
stateDiagram-v2
    [*] --> CLOSED
    CLOSED --> OPEN: 50% of 10 calls fail
    OPEN --> HALF_OPEN: After 5 seconds
    HALF_OPEN --> CLOSED: 3 successful calls
    HALF_OPEN --> OPEN: Any failure

    note right of CLOSED
        Normal operation
        Monitoring failures
    end note

    note right of OPEN
        Fast-fail mode
        All requests → fallback
        No network calls
    end note

    note right of HALF_OPEN
        Testing recovery
        Limited requests (3)
    end note
```

### 3. API Gateway with Request Logging

**File:** `gateway-service/src/main/java/com/entelgy/filter/LoggingFilter.java`

```java
@Component
public class LoggingFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(LoggingFilter.class);

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();

        // Log incoming request
        log.info("📥 Incoming Request: {} {} from {}",
            request.getMethod(),
            request.getURI(),
            request.getRemoteAddress()
        );

        // Continue filter chain and log response
        return chain.filter(exchange)
            .doFinally(signalType -> {
                ServerHttpResponse response = exchange.getResponse();
                log.info("📤 Response Status: {} for {}",
                    response.getStatusCode(),
                    request.getURI()
                );
            });
    }

    @Override
    public int getOrder() {
        return -1;  // Execute first
    }
}
```

### 4. Custom Metrics

**File:** `employee-service/src/main/java/com/entelgy/EmployeeMetrics.java`

```java
@Component
public class EmployeeMetrics {

    private final Counter employeesFetched;
    private final Counter departmentSearches;
    private final Counter errors;
    private final Timer operationTimer;

    public EmployeeMetrics(MeterRegistry registry) {
        // Counter: Total employees fetched
        this.employeesFetched = Counter.builder("employees.fetched.total")
            .description("Total number of employees fetched")
            .register(registry);

        // Counter: Department searches
        this.departmentSearches = Counter.builder("employees.search.department")
            .description("Number of searches by department")
            .register(registry);

        // Counter: Errors
        this.errors = Counter.builder("employees.errors.total")
            .description("Total errors in employee service")
            .register(registry);

        // Timer: Operation duration with percentiles
        this.operationTimer = Timer.builder("employees.operation.duration")
            .description("Duration of employee operations")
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

**Usage in Controller:**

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

**View Metrics:**

```bash
# List all metrics
curl http://localhost:8081/actuator/metrics | jq

# View specific metric
curl http://localhost:8081/actuator/metrics/employees.fetched.total | jq

# Response:
# {
#   "name": "employees.fetched.total",
#   "measurements": [{ "value": 12.0 }],
#   "availableTags": []
# }
```

### 5. Custom Health Indicator

**File:** `employee-service/src/main/java/com/entelgy/health/EmployeeServiceHealthIndicator.java`

```java
@Component
public class EmployeeServiceHealthIndicator implements HealthIndicator {

    @Override
    public Health health() {
        try {
            // Check database connectivity
            boolean dbUp = checkDatabase();

            // Check cache availability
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
                    .withDetail("message", "Cache unavailable, using database only")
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
        // Implementation
        return true;
    }

    private boolean checkCache() {
        // Implementation
        return true;
    }
}
```

### 6. Distributed Tracing Setup

**Dependencies** (`pom.xml`):

```xml
<!-- Micrometer Tracing -->
<dependency>
    <groupId>io.micrometer</groupId>
    <artifactId>micrometer-tracing</artifactId>
</dependency>

<!-- Brave Bridge (connects to Zipkin) -->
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

**Configuration** (`application-local.yml`):

```yaml
management:
  tracing:
    sampling:
      probability: 1.0  # 100% sampling in development
  zipkin:
    tracing:
      endpoint: http://localhost:9411/api/v2/spans
```

**Logging Pattern** (shows trace context):

```yaml
logging:
  pattern:
    level: "%d{HH:mm:ss.SSS} %-5p [${spring.application.name:},%X{traceId:-},%X{spanId:-}] [%thread]"
```

**Example Log Output:**

```
10:23:45.123 INFO  [department,abc123def456,789ghi012jkl] [http-nio-8082-exec-1] ...
                     └─────┬─────┘ └─────┬─────┘ └───┬───┘
                    Service Name   TraceId      SpanId
```

### 7. Kubernetes Service Discovery

**How Spring Cloud Kubernetes discovers services:**

```mermaid
sequenceDiagram
    participant App as Department Service
    participant SCK as Spring Cloud<br/>Kubernetes
    participant K8s as Kubernetes API
    participant DNS as CoreDNS

    App->>SCK: @FeignClient(name="employee")
    SCK->>K8s: GET /api/v1/namespaces/default/services/employee
    K8s-->>SCK: Service: employee<br/>ClusterIP: 10.x.x.x<br/>Port: 8081
    SCK->>DNS: Resolve employee.default.svc.cluster.local
    DNS-->>SCK: IP: 10.x.x.x
    SCK-->>App: URL: http://10.x.x.x:8081
    App->>K8s: HTTP GET http://10.x.x.x:8081/employees
```

**Required RBAC** (`k8s/rbac.yaml`):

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
  # Read ConfigMaps for configuration
  - apiGroups: [""]
    resources: ["configmaps"]
    verbs: ["get", "list", "watch"]

  # Read Services and Endpoints for discovery
  - apiGroups: [""]
    resources: ["services", "endpoints"]
    verbs: ["get", "list", "watch"]

  # Read Pods for metadata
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

## Testing Guide

### 1. Mock Kubernetes Tests (Fabric8)

**Purpose:** Fast unit tests without real cluster

**File:** `employee-service/src/test/java/.../EmployeeServiceMockTest.java`

```java
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@EnableKubernetesMockClient(crud = true)  // ← Mock K8s API
class EmployeeServiceMockTest {

    @Autowired
    private MockWebServer mockWebServer;

    @Autowired
    private KubernetesClient kubernetesClient;

    @BeforeEach
    void setUp() {
        // Create mock ConfigMap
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
        // Test that app reads from mock ConfigMap
        ConfigMap cm = kubernetesClient.configMaps()
            .inNamespace("default")
            .withName("employee-config")
            .get();

        assertNotNull(cm);
        assertTrue(cm.getData().containsKey("application.yml"));
    }
}
```

**Run:**

```bash
cd employee-service
mvn test -Dtest=EmployeeServiceMockTest
```

### 2. Real Kubernetes Tests (Testcontainers K3s)

**Purpose:** Integration tests with real K8s cluster

**File:** `employee-service/src/test/java/.../EmployeeServiceK3sTest.java`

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
        // Get kubeconfig from k3s container
        String kubeconfig = k3s.getKubeConfigYaml();

        // Create Kubernetes client
        Config config = Config.fromKubeconfig(kubeconfig);
        kubernetesClient = new KubernetesClientBuilder()
            .withConfig(config)
            .build();

        // Create RBAC
        createServiceAccount();
        createRole();
        createRoleBinding();

        // Create ConfigMap
        createConfigMap();
    }

    @Test
    void shouldConnectToRealK3sCluster() {
        // Verify cluster is accessible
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

**Run:**

```bash
cd employee-service
mvn test -Dtest=EmployeeServiceK3sTest

# This will:
# 1. Start k3s container (takes ~30 seconds first time)
# 2. Deploy RBAC and ConfigMap
# 3. Run tests against real cluster
# 4. Cleanup container
```

### 3. Circuit Breaker Tests

**File:** `department-service/src/test/java/.../CircuitBreakerTest.java`

```java
@SpringBootTest
class CircuitBreakerTest {

    @Autowired
    private DepartmentService departmentService;

    @MockBean
    private EmployeeClient employeeClient;

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    @Test
    void shouldOpenCircuitAfterFailures() {
        // Mock client to throw exceptions
        when(employeeClient.getEmployeesByDepartment(anyString()))
            .thenThrow(new RuntimeException("Service down"));

        CircuitBreaker cb = circuitBreakerRegistry
            .circuitBreaker("employee-service");

        // Initial state: CLOSED
        assertEquals(CircuitBreaker.State.CLOSED, cb.getState());

        // Trigger failures
        for (int i = 0; i < 10; i++) {
            try {
                departmentService.getDepartmentWithEmployees("1");
            } catch (Exception e) {
                // Expected
            }
        }

        // Circuit should open
        assertEquals(CircuitBreaker.State.OPEN, cb.getState());

        // Next call should use fallback immediately
        Department dept = departmentService.getDepartmentWithEmployees("1");
        assertNotNull(dept);
        assertTrue(dept.getEmployees().isEmpty());
        assertNotNull(dept.getMessage());
        assertTrue(dept.getMessage().contains("temporalmente no disponible"));
    }
}
```

**Run:**

```bash
cd department-service
mvn test -Dtest=CircuitBreakerTest
```

---

## Troubleshooting

### Common Issues and Solutions

#### 1. **Port Already in Use**

**Problem:**
```
Web server failed to start. Port 8081 was already in use.
```

**Solution:**
```bash
# Find process using port
lsof -i :8081  # macOS/Linux
netstat -ano | findstr :8081  # Windows

# Kill process
kill -9 <PID>  # macOS/Linux
taskkill /PID <PID> /F  # Windows

# Or use different port
mvn spring-boot:run -Dspring-boot.run.jvmArguments="-Dserver.port=8091"
```

#### 2. **Feign Client Connection Refused (Local Mode)**

**Problem:**
```
feign.RetryableException: Connection refused executing GET http://localhost:8081/employees
```

**Solution:**
- Ensure employee-service is running on port 8081
- Check profile is set to `local`: `-Dspring-boot.run.profiles=local`
- Verify URL in `application-local.yml` matches running service

#### 3. **Service Discovery Not Working (Kubernetes)**

**Problem:**
```
java.net.UnknownHostException: employee.default.svc.cluster.local
```

**Solution:**
```bash
# Check service exists
kubectl get svc employee

# Check DNS resolution inside pod
kubectl exec -it <pod-name> -- nslookup employee.default.svc.cluster.local

# Verify RBAC is applied
kubectl get serviceaccount spring-cloud-kubernetes
kubectl get role spring-cloud-kubernetes

# Check pod is using correct service account
kubectl get pod <pod-name> -o yaml | grep serviceAccountName
```

#### 4. **ConfigMap Not Loading (Kubernetes)**

**Problem:**
Service starts but doesn't read ConfigMap configuration

**Solution:**
```bash
# Verify ConfigMap exists
kubectl get configmap <service-name>-config

# Check ConfigMap content
kubectl describe configmap <service-name>-config

# Verify profile is local-k8s
kubectl logs deployment/<service> | grep "The following profiles are active"
# Should show: local-k8s

# Check volume mount
kubectl describe pod <pod-name> | grep -A 5 "Mounts:"
# Should show: /config from config-volume
```

#### 5. **Circuit Breaker Not Opening**

**Problem:**
Circuit breaker doesn't open despite failures

**Solution:**
- Check `minimumNumberOfCalls` is reached (default 5)
- Verify failure rate exceeds threshold (default 50%)
- Enable debug logging:
  ```yaml
  logging:
    level:
      io.github.resilience4j: DEBUG
  ```
- Check metrics:
  ```bash
  curl http://localhost:8082/actuator/metrics/resilience4j.circuitbreaker.state | jq
  ```

#### 6. **Minikube Image Not Found**

**Problem:**
```
Failed to pull image "employee-service:latest": rpc error: code = Unknown
```

**Solution:**
```bash
# Verify you're using Minikube's Docker daemon
eval $(minikube -p minikube docker-env)

# Rebuild image
docker build -t employee-service:latest .

# Verify image exists
docker images | grep employee-service

# Ensure deployment uses imagePullPolicy: Never
kubectl get deployment employee -o yaml | grep imagePullPolicy
# Should be: imagePullPolicy: Never
```

#### 7. **Zipkin Not Receiving Traces**

**Problem:**
No traces appear in Zipkin UI

**Solution:**
```bash
# Verify Zipkin is accessible
curl http://localhost:9411/health

# Check sampling probability
# Should be 1.0 (100%) in development
kubectl logs deployment/employee | grep "probability"

# Test trace propagation
curl -v http://localhost:8080/employees
# Look for trace headers in response

# Check Zipkin endpoint configuration
kubectl logs deployment/employee | grep "zipkin"
```

#### 8. **Maven Build Fails**

**Problem:**
```
[ERROR] Failed to execute goal ... compiler ... Source option 21 is no longer supported
```

**Solution:**
```bash
# Verify Java version
java -version
# Should be: openjdk version "21"

# Set JAVA_HOME
export JAVA_HOME=$(/usr/libexec/java_home -v 21)  # macOS
# or
export JAVA_HOME=/path/to/java-21  # Linux

# Clean and rebuild
mvn clean install -DskipTests
```

#### 9. **Testcontainers Fails to Start**

**Problem:**
```
Could not start Testcontainer: org.testcontainers.containers.ContainerLaunchException
```

**Solution:**
```bash
# Verify Docker is running
docker ps

# Check Docker daemon is accessible
docker info

# Increase Docker resources
# Docker Desktop → Settings → Resources
# - CPUs: 4+
# - Memory: 8 GB+
# - Disk: 20 GB+

# Pull k3s image manually
docker pull rancher/k3s:v1.27.9-k3s1
```

#### 10. **Spring Boot Admin Not Discovering Services**

**Problem:**
Admin dashboard shows no registered applications

**Solution:**
```bash
# Verify services are exposing actuator endpoints
curl http://localhost:8081/actuator | jq

# Check Spring Boot Admin client dependency exists
# Each service should have:
<dependency>
    <groupId>de.codecentric</groupId>
    <artifactId>spring-boot-admin-starter-client</artifactId>
</dependency>

# Verify admin URL is configured
# application.yml should have:
spring:
  boot:
    admin:
      client:
        url: http://localhost:9090
```

---

## Additional Resources

### Useful Commands Cheat Sheet

```bash
# Maven
mvn clean install                    # Build all
mvn clean package -DskipTests        # Build without tests
mvn spring-boot:run -Dspring-boot.run.profiles=local  # Run with profile
mvn test -Dtest=ClassName            # Run specific test

# Docker
eval $(minikube docker-env)          # Use Minikube's Docker
docker build -t service:latest .     # Build image
docker images | grep service         # List images
docker ps                            # Running containers

# Kubectl
kubectl get pods                     # List pods
kubectl get svc                      # List services
kubectl logs -f deployment/employee  # Follow logs
kubectl describe pod <pod-name>      # Pod details
kubectl exec -it <pod> -- sh         # Shell into pod
kubectl port-forward svc/gateway 8080:8080  # Port forward
kubectl delete pod <pod-name>        # Delete pod (recreates)
kubectl scale deployment employee --replicas=3  # Scale

# Minikube
minikube start                       # Start cluster
minikube stop                        # Stop cluster
minikube ip                          # Get cluster IP
minikube service gateway --url       # Get service URL
minikube dashboard                   # Open dashboard

# Testing
curl http://localhost:8080/employees | jq  # Test endpoint
curl http://localhost:8081/actuator/health  # Health check
curl http://localhost:9411/health    # Zipkin health
```

### Architecture Decision Records

**Why Spring Cloud Kubernetes instead of Consul/Eureka?**
- Native Kubernetes integration
- No external service registry needed
- Uses Kubernetes Services (already there)
- Simpler deployment (no Consul/Eureka pods)

**Why Resilience4j instead of Hystrix?**
- Hystrix is deprecated
- Resilience4j is lightweight (no RxJava dependency)
- Better Java 8+ functional programming support
- Active maintenance and community

**Why Micrometer + Zipkin instead of Jaeger?**
- Micrometer is Spring's standard observability framework
- Easy integration with Spring Boot Actuator
- Zipkin is simpler to deploy locally
- Can switch to Jaeger later (same API)

**Why Gateway MVC instead of Gateway Reactive?**
- Simpler programming model (blocking)
- Easier debugging
- Sufficient for most use cases
- Can upgrade to reactive later if needed

---

## Summary

You now have a complete understanding of:

✅ **Architecture** - How 5 microservices communicate
✅ **Dual Configuration** - Local vs Kubernetes modes
✅ **Building** - Maven multi-module project
✅ **Running Locally** - Without Kubernetes
✅ **Running on Minikube** - Full Kubernetes deployment
✅ **Code Patterns** - Feign, Circuit Breakers, Tracing
✅ **Testing** - Mock, K3s, Circuit Breaker tests
✅ **Troubleshooting** - Common issues and solutions

### Next Steps

1. **Experiment** - Modify configurations, break things, fix them
2. **Read Tutorial Docs** - See `01-conceptos-fundamentales.md` through `06-secrets-seguridad.md`
3. **Extend** - Add your own service, implement new features
4. **Production** - Learn about Istio, ArgoCD, monitoring

**Happy Coding!** 🚀
