# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

Spring Cloud Kubernetes microservices architecture demonstrating native Kubernetes integration patterns with service discovery, configuration management, resilience, and distributed tracing.

**Multi-module Maven project** with 5 Spring Boot services:
- `gateway-service` (8080): API Gateway with request/response logging
- `admin-service` (9090): Spring Boot Admin server for centralized monitoring
- `employee-service` (8081): Leaf service, no downstream calls
- `department-service` (8082): Calls employee-service via OpenFeign
- `organization-service` (8083): Calls department-service and employee-service

**Tech Stack**: Spring Boot 3.5.7, Spring Cloud 2025.0.0, Java 21, Fabric8 Kubernetes Client 7.1.0

## Build & Run Commands

### Build All Modules
```bash
mvn clean install
```

### Build Single Service
```bash
cd employee-service
mvn clean package
```

### Run Tests
```bash
# All modules
mvn test

# Single module
cd employee-service
mvn test

# Single test class
mvn test -Dtest=EmployeeServiceMockTest

# Specific test method
mvn test -Dtest=CircuitBreakerTest#shouldOpenCircuitAfterFailures
```

### Run Locally (Without Kubernetes)
```bash
# Each service in separate terminal
cd employee-service && mvn spring-boot:run -Dspring-boot.run.profiles=local
cd department-service && mvn spring-boot:run -Dspring-boot.run.profiles=local
cd organization-service && mvn spring-boot:run -Dspring-boot.run.profiles=local
cd gateway-service && mvn spring-boot:run -Dspring-boot.run.profiles=local
```

### Build Docker Images
```bash
# From each service directory
mvn clean package
docker build -t employee-service:latest .
docker build -t department-service:latest .
docker build -t organization-service:latest .
docker build -t gateway-service:latest .
docker build -t admin-service:latest .
```

### Deploy to Kubernetes
```bash
# Apply RBAC (required for Spring Cloud Kubernetes)
kubectl apply -f k8s/rbac.yaml

# Deploy services
kubectl apply -f employee-service/k8s/
kubectl apply -f department-service/k8s/
kubectl apply -f organization-service/k8s/
kubectl apply -f gateway-service/k8s/
kubectl apply -f admin-service/k8s/

# Deploy Zipkin (for distributed tracing)
kubectl apply -f k8s/zipkin/

# Verify
kubectl get pods
kubectl get svc
```

### Access Services
```bash
# Port forward gateway (main entry point)
kubectl port-forward svc/gateway 8080:8080

# Port forward Zipkin UI
kubectl port-forward svc/zipkin 9411:9411

# Port forward individual services for direct access
kubectl port-forward svc/employee 8081:8081
kubectl port-forward svc/department 8082:8082
kubectl port-forward svc/organization 8083:8083
```

## Architecture Patterns

### Service Discovery
**Dual-mode configuration** for local and Kubernetes environments:

**Local Mode** (`application-local.yml`): Hardcoded URLs
- Gateway routes: `http://localhost:8081`, `8082`, `8083`
- Feign clients: Explicit URLs configured per service

**Kubernetes Mode** (`application-local-k8s.yml`): Dynamic discovery
- Gateway routes: `lb://employee`, `lb://department`, `lb://organization`
- Feign clients: `@FeignClient(name = "employee")` resolves via Kubernetes DNS
- Services use `spring-cloud-starter-kubernetes-fabric8-all` for API access
- Requires ServiceAccount with RBAC permissions (see `k8s/rbac.yaml`)

### Inter-Service Communication
- **OpenFeign** for declarative REST clients with automatic service discovery
- **Resilience4j Circuit Breakers** protect downstream calls
  - Configuration: `slidingWindowSize: 10`, `failureRateThreshold: 50%`
  - Fallback methods return partial data with warning messages
- **Request Flow**: Client → Gateway → Organization → Department → Employee

### Configuration Management
Each service reads configuration from:
1. Classpath: `application.yml`, `application-{profile}.yml`
2. Kubernetes ConfigMap: Mounted at `/config/application.yml`
3. Spring Cloud Kubernetes auto-discovery: ConfigMap named after `spring.application.name`

**ConfigMap structure**: Each service has `{service-name}-config` ConfigMap in `k8s/configmap.yaml`

### Observability

**Distributed Tracing**:
- Micrometer Tracing + Brave bridge
- Zipkin reporter sends spans to `zipkin:9411`
- TraceId/SpanId automatically propagated across service calls
- Logging pattern includes trace context: `[${spring.application.name},%X{traceId:-},%X{spanId:-}]`

**Metrics**:
- Custom metrics via Micrometer (see `EmployeeMetrics` class)
- Actuator endpoints exposed: `/actuator/metrics`, `/actuator/health`, `/actuator/info`
- Gateway custom actuator: `/actuator/gateway/routes`

**Health Checks**:
- Liveness probe: `/actuator/health/liveness`
- Readiness probe: `/actuator/health/readiness`
- Custom health indicators (e.g., `EmployeeServiceHealthIndicator`)

**API Documentation**:
- SpringDoc OpenAPI on all business services (employee, department, organization)
- Access Swagger UI: `http://localhost:808X/swagger-ui.html`

## Testing Strategy

### Mock Kubernetes Tests
Use Fabric8 Mock Server for fast unit tests without real cluster:
```java
@EnableKubernetesMockClient(crud = true)
class EmployeeServiceMockTest {
  // Creates mock ConfigMaps, Services
}
```

### Real Kubernetes Tests
Use Testcontainers K3s for integration testing with real cluster:
```java
@Testcontainers
class EmployeeServiceK3sTest {
  @Container
  static K3sContainer k3s = new K3sContainer(...)
  // Spins up k3s, deploys ConfigMaps, tests real discovery
}
```

### Circuit Breaker Tests
Mock Feign clients to simulate failures:
```java
@MockitoBean
private EmployeeClient employeeClient;
// Verify circuit opens after threshold failures
```

## Kubernetes Deployment Details

### RBAC Requirements
All services use `serviceAccountName: spring-cloud-kubernetes` which requires:
- ServiceAccount creation
- Role with permissions: configmaps, secrets, services, endpoints, pods (get, list, watch)
- RoleBinding to link ServiceAccount to Role

See `k8s/rbac.yaml` for complete RBAC setup.

### Resource Configuration
Each deployment specifies:
- **Requests**: `memory: 512Mi`, `cpu: 500m`
- **Limits**: `memory: 1Gi`, `cpu: 1000m`
- **Replicas**: 2 for high availability
- **Image Pull Policy**: `Never` (uses local images from Minikube/k3s Docker daemon)

### Environment Variables
- `SPRING_PROFILES_ACTIVE=local-k8s`
- `SPRING_CONFIG_LOCATION=classpath:/application.yml,file:/config/application.yml`
- `JAVA_OPTS=-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0`

### Probes Configuration
**Liveness**: 60s initial delay, 10s period, 3s timeout
**Readiness**: 30s initial delay, 5s period, 3s timeout

## Common Development Workflows

### Adding a New Service
1. Create module in parent `pom.xml`: `<module>new-service</module>`
2. Generate Spring Boot project with dependencies: web, actuator, kubernetes-fabric8-all
3. Configure `application.yml` and `application-local-k8s.yml` with service name
4. Create Dockerfile with `eclipse-temurin:21-jre-alpine` base image
5. Create k8s manifests: `deployment.yaml`, `service.yaml`, `configmap.yaml`
6. Add OpenFeign client if calling other services: `@FeignClient(name = "target-service")`
7. Add circuit breaker protection: `@CircuitBreaker(name = "...", fallbackMethod = "...")`
8. Update gateway routes in `gateway-service/application*.yml`

### Debugging Service Communication
1. Check logs with trace context: `kubectl logs -f pod/employee-xxx | grep traceId`
2. Verify service discovery: `kubectl exec -it employee-xxx -- nslookup department.default.svc.cluster.local`
3. Check circuit breaker state: `/actuator/health` shows CB status
4. View Zipkin traces: Open `http://localhost:9411`, search by traceId
5. Test endpoints via Gateway: `curl http://localhost:8080/employees`

### Updating Configuration
**Local development**: Edit `application-local.yml`, restart service

**Kubernetes**:
1. Edit ConfigMap: `kubectl edit configmap employee-config`
2. Option A: Restart pod: `kubectl rollout restart deployment employee`
3. Option B: Wait for Spring Cloud Config refresh (if enabled)

### Troubleshooting Circuit Breakers
- Check fallback method signature matches original (same params + Throwable)
- Verify `@CircuitBreaker` name matches `resilience4j.circuitbreaker.instances.{name}`
- Monitor CB metrics: `/actuator/metrics/resilience4j.circuitbreaker.state`
- Test manually: Stop downstream service, trigger requests, verify fallback response

## Project Structure

```
poc-03-sck/
├── pom.xml                          # Parent aggregator POM
├── k8s/
│   ├── rbac.yaml                    # ServiceAccount + Role + RoleBinding
│   ├── sealed-*.yaml                # SealedSecrets (encrypted secrets for GitOps)
│   └── zipkin/                      # Zipkin deployment for tracing
│
├── gateway-service/
│   ├── src/main/java/.../
│   │   ├── GatewayServiceApplication.java
│   │   ├── filter/LoggingFilter.java           # Request/response logging
│   │   └── actuator/GatewayRoutesActuatorEndpoint.java
│   └── k8s/
│       ├── deployment.yaml
│       ├── service.yaml (NodePort 30080 for external access)
│       └── configmap.yaml
│
├── employee-service/
│   ├── src/main/java/.../
│   │   ├── controller/EmployeeController.java
│   │   ├── metrics/EmployeeMetrics.java        # Custom Micrometer metrics
│   │   └── health/EmployeeServiceHealthIndicator.java
│   ├── src/test/java/.../
│   │   ├── EmployeeServiceMockTest.java        # Fabric8 mock tests
│   │   ├── EmployeeServiceK3sTest.java         # Testcontainers k3s tests
│   │   └── EmployeeServiceK3sWithConfigMapTest.java
│   └── k8s/
│
├── department-service/
│   ├── src/main/java/.../
│   │   ├── client/EmployeeClient.java          # Feign client
│   │   ├── service/DepartmentService.java      # @CircuitBreaker
│   │   └── controller/DepartmentController.java
│   ├── src/test/java/.../
│   │   └── CircuitBreakerTest.java             # CB state testing
│   └── k8s/
│
└── organization-service/
    ├── src/main/java/.../
    │   ├── client/{DepartmentClient, EmployeeClient}.java
    │   ├── service/OrganizationService.java    # Cascading circuit breakers
    │   └── controller/OrganizationController.java
    └── k8s/
```

## Key Configuration Patterns

### Feign Client with Circuit Breaker
```java
@FeignClient(name = "employee")  // Service name (K8s DNS resolves)
public interface EmployeeClient {
    @GetMapping("/employees/department/{departmentId}")
    List<Employee> getEmployeesByDepartment(@PathVariable Long departmentId);
}

@Service
public class DepartmentService {
    @CircuitBreaker(name = "employee-service", fallbackMethod = "getDepartmentFallback")
    public Department getDepartmentWithEmployees(Long id) {
        return employeeClient.getEmployeesByDepartment(id);
    }

    private Department getDepartmentFallback(Long id, Throwable t) {
        // Return partial data with warning message
    }
}
```

### Gateway Route Configuration
```yaml
# application-local-k8s.yml
spring:
  cloud:
    gateway:
      routes:
        - id: employee-service
          uri: lb://employee              # Load-balanced via K8s Service
          predicates:
            - Path=/employees/**
```

### Kubernetes ConfigMap Mounting
```yaml
# deployment.yaml
volumeMounts:
  - name: config-volume
    mountPath: /config
    readOnly: true
volumes:
  - name: config-volume
    configMap:
      name: employee-config
```

## Learning Resources

This repository accompanies a comprehensive tutorial series (see markdown files in root):
- `01-conceptos-fundamentales.md`: Core Spring Cloud Kubernetes concepts
- `02-primer-proyecto.md`: First project walkthrough
- `03-service-discovery.md`: Service discovery deep dive
- `04-testing.md`: Testing strategies (Mock, k3s, integration)
- `05-hoja-de-ruta.md`: Development roadmap
- `06-secrets-seguridad.md`: SealedSecrets, Vault, security best practices
