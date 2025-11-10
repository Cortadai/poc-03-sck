# Spring Cloud Kubernetes desde Cero

## Parte 3: Service Discovery con OpenFeign

En la Parte 2 viste cómo una app lee configuración desde Kubernetes. Ahora veremos cómo **dos servicios se encuentran y comunican** sin saber la IP una de la otra.

### El Problema: ¿Cómo se Comunican los Servicios?

Imagina que tienes dos microservicios:

```
┌──────────────────┐         ┌──────────────────┐
│  Employee Service│         │ Department Service
│                  │         │                  │
│  Lista empleados │         │ Lista departamentos
└──────────────────┘         │ + Empleados por  │
                             │   departamento   │
                             └──────────────────┘

Problema: Department Service necesita llamar a Employee Service
¿Pero cómo sabe dónde está? La IP puede cambiar, el puerto puede variar...
```

Sin Spring Cloud Kubernetes, tendrías que:

1. **Hardcodear**: `http://192.168.1.100:8080` → Frágil, no funciona en otros entornos
2. **Variables de entorno**: Cada deployment debe configurar la IP del otro → Manual
3. **DNS manual**: Configurar registros DNS → Complejidad extra
4. **Eureka Server**: Mantener un servidor adicional → Overhead

Con Spring Cloud Kubernetes:

```
El servicio "employee" se registra automáticamente en Kubernetes:

apiVersion: v1
kind: Service
metadata:
  name: employee
spec:
  ...

Kubernetes DNS automático:
employee.default.svc.cluster.local → 10.0.0.5:8080

Department Service pregunta: "¿Dónde está 'employee'?"
Kubernetes responde: "10.0.0.5:8080"
Department Service se conecta.

Si el Pod de Employee muere, Kubernetes:
1. Lo termina
2. Crea uno nuevo en otra IP
3. El Service automáticamente apunta al nuevo Pod
4. Department Service sin cambios sigue funcionando
```

### Paso 1: Entender Service Discovery

Kubernetes tiene DNS integrado. Dentro del cluster:

```
Mi Pod en namespace "default" puede acceder a otro servicio así:

Nombre corto:          employee
Nombre completo:       employee.default.svc.cluster.local

Kubernetes traduce "employee" a la IP actual del Service (ClusterIP)
```

El archivo `k8s/service.yaml` que vimos antes es lo que habilita esto:

```yaml
apiVersion: v1
kind: Service
metadata:
  name: employee          # ← Este es el nombre que otros servicios usan
  namespace: default
spec:
  selector:
    app: employee         # Apunta a pods con etiqueta app=employee
  ports:
  - port: 8080           # El puerto del Service
    targetPort: 8080     # El puerto dentro del Pod
```

### Paso 2: Spring Cloud Kubernetes Discovery

Spring Cloud Kubernetes tiene un **DiscoveryClient** que sabe hablar con Kubernetes. Cuando preguntas "¿Dónde está el servicio 'employee'?", Spring:

1. Pregunta a la Kubernetes API
2. Obtiene todos los Pods con etiqueta `app=employee`
3. Te devuelve sus IPs y puertos

Pero en la práctica, usamos **OpenFeign** que es más simple.

### Paso 3: Configurar Dos Servicios

Vamos a crear una arquitectura donde:
- **Employee Service**: REST API que devuelve empleados
- **Department Service**: REST API que llama a Employee Service

#### 3.1 Employee Service

Crea una carpeta `employee-service/`:

**Archivo: `employee-service/pom.xml`**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 
         http://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>

    <parent>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-parent</artifactId>
        <version>3.2.0</version>
        <relativePath/>
    </parent>

    <groupId>com.example</groupId>
    <artifactId>employee-service</artifactId>
    <version>1.0-SNAPSHOT</version>

    <properties>
        <maven.compiler.source>17</maven.compiler.source>
        <maven.compiler.target>17</maven.compiler.target>
        <spring-cloud.version>2023.0.0</spring-cloud.version>
    </properties>

    <dependencies>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-web</artifactId>
        </dependency>

        <dependency>
            <groupId>org.springframework.cloud</groupId>
            <artifactId>spring-cloud-starter-kubernetes-fabric8-all</artifactId>
        </dependency>

        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-actuator</artifactId>
        </dependency>
    </dependencies>

    <dependencyManagement>
        <dependencies>
            <dependency>
                <groupId>org.springframework.cloud</groupId>
                <artifactId>spring-cloud-dependencies</artifactId>
                <version>${spring-cloud.version}</version>
                <type>pom</type>
                <scope>import</scope>
            </dependency>
        </dependencies>
    </dependencyManagement>

    <build>
        <plugins>
            <plugin>
                <groupId>org.springframework.boot</groupId>
                <artifactId>spring-boot-maven-plugin</artifactId>
            </plugin>
        </plugins>
    </build>
</project>
```

**Archivo: `employee-service/src/main/java/com/example/Employee.java`**

```java
package com.example;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class Employee {
    private String id;
    private String name;
    private String departmentId;
    private String email;
}
```

(Necesitas agregar Lombok al pom.xml si quieres usarlo, o crear getters/setters manualmente)

**Archivo: `employee-service/src/main/java/com/example/EmployeeController.java`**

```java
package com.example;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;

@RestController
public class EmployeeController {

    private static final Logger log = LoggerFactory.getLogger(EmployeeController.class);

    // Datos hardcodeados para el ejemplo (en realidad sería DB)
    private static final List<Employee> EMPLOYEES = Arrays.asList(
        new Employee("1", "Juan García", "1", "juan@example.com"),
        new Employee("2", "María López", "1", "maria@example.com"),
        new Employee("3", "Carlos Rodríguez", "2", "carlos@example.com")
    );

    @GetMapping("/employees")
    public List<Employee> getAllEmployees() {
        log.info("Obteniendo todos los empleados");
        return EMPLOYEES;
    }

    @GetMapping("/employees/department/{departmentId}")
    public List<Employee> getEmployeesByDepartment(@PathVariable String departmentId) {
        log.info("Obteniendo empleados del departamento: {}", departmentId);
        return EMPLOYEES.stream()
            .filter(e -> e.getDepartmentId().equals(departmentId))
            .toList();
    }
}
```

**Archivo: `employee-service/src/main/resources/application.yml`**

```yaml
spring:
  application:
    name: employee
  cloud:
    kubernetes:
      discovery:
        enabled: true
      config:
        enabled: true

server:
  port: 8080

logging:
  level:
    root: INFO
    com.example: DEBUG
```

**Archivo: `employee-service/src/main/java/com/example/EmployeeApplication.java`**

```java
package com.example;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

@SpringBootApplication
@EnableDiscoveryClient
public class EmployeeApplication {
    public static void main(String[] args) {
        SpringApplication.run(EmployeeApplication.class, args);
    }
}
```

#### 3.2 Department Service

Crea una carpeta `department-service/`:

**Archivo: `department-service/pom.xml`**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 
         http://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>

    <parent>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-parent</artifactId>
        <version>3.2.0</version>
        <relativePath/>
    </parent>

    <groupId>com.example</groupId>
    <artifactId>department-service</artifactId>
    <version>1.0-SNAPSHOT</version>

    <properties>
        <maven.compiler.source>17</maven.compiler.source>
        <maven.compiler.target>17</maven.compiler.target>
        <spring-cloud.version>2023.0.0</spring-cloud.version>
    </properties>

    <dependencies>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-web</artifactId>
        </dependency>

        <dependency>
            <groupId>org.springframework.cloud</groupId>
            <artifactId>spring-cloud-starter-kubernetes-fabric8-all</artifactId>
        </dependency>

        <!-- OpenFeign para client REST declarativo -->
        <dependency>
            <groupId>org.springframework.cloud</groupId>
            <artifactId>spring-cloud-starter-openfeign</artifactId>
        </dependency>

        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-actuator</artifactId>
        </dependency>
    </dependencies>

    <dependencyManagement>
        <dependencies>
            <dependency>
                <groupId>org.springframework.cloud</groupId>
                <artifactId>spring-cloud-dependencies</artifactId>
                <version>${spring-cloud.version}</version>
                <type>pom</type>
                <scope>import</scope>
            </dependency>
        </dependencies>
    </dependencyManagement>

    <build>
        <plugins>
            <plugin>
                <groupId>org.springframework.boot</groupId>
                <artifactId>spring-boot-maven-plugin</artifactId>
            </plugin>
        </plugins>
    </build>
</project>
```

**¿Qué diferencia hay? OpenFeign:**

```xml
<dependency>
    <groupId>org.springframework.cloud</groupId>
    <artifactId>spring-cloud-starter-openfeign</artifactId>
</dependency>
```

**Archivo: `department-service/src/main/java/com/example/Employee.java`**

```java
package com.example;

public class Employee {
    public String id;
    public String name;
    public String departmentId;
    public String email;

    public Employee() {}

    public Employee(String id, String name, String departmentId, String email) {
        this.id = id;
        this.name = name;
        this.departmentId = departmentId;
        this.email = email;
    }

    // Getters y setters si los necesitas
}
```

**Archivo: `department-service/src/main/java/com/example/Department.java`**

```java
package com.example;

import java.util.List;

public class Department {
    public String id;
    public String name;
    public List<Employee> employees;

    public Department() {}

    public Department(String id, String name) {
        this.id = id;
        this.name = name;
    }

    // Getters y setters
}
```

**Archivo: `department-service/src/main/java/com/example/EmployeeClient.java`**

```java
package com.example;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

/**
 * OpenFeign Client para comunicar con Employee Service
 * 
 * @FeignClient(name = "employee") → Busca el servicio "employee" en Kubernetes
 * Kubernetes traduce "employee" a: employee.default.svc.cluster.local
 */
@FeignClient(name = "employee")
public interface EmployeeClient {

    @GetMapping("/employees")
    List<Employee> getAllEmployees();

    @GetMapping("/employees/department/{departmentId}")
    List<Employee> getEmployeesByDepartment(@PathVariable String departmentId);
}
```

**¿Qué hace `@FeignClient(name = "employee")`?**

1. Le dice a Spring Cloud: "Voy a llamar a un servicio llamado 'employee'"
2. Spring pregunta a Kubernetes Discovery: "¿Dónde está el servicio 'employee'?"
3. Kubernetes responde: "10.0.0.5:8080"
4. Spring crea automáticamente un proxy HTTP que llama a esa URL
5. Tu código puede usarlo como si fuera un objeto local

**Archivo: `department-service/src/main/java/com/example/DepartmentController.java`**

```java
package com.example;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;

@RestController
public class DepartmentController {

    private static final Logger log = LoggerFactory.getLogger(DepartmentController.class);

    private static final List<Department> DEPARTMENTS = Arrays.asList(
        new Department("1", "Ingeniería"),
        new Department("2", "Ventas")
    );

    @Autowired
    private EmployeeClient employeeClient;

    @GetMapping("/departments")
    public List<Department> getAllDepartments() {
        log.info("Obteniendo todos los departamentos");
        return DEPARTMENTS;
    }

    @GetMapping("/departments/{id}")
    public Department getDepartment(@PathVariable String id) {
        log.info("Obteniendo departamento: {}", id);
        
        Department dept = DEPARTMENTS.stream()
            .filter(d -> d.id.equals(id))
            .findFirst()
            .orElse(null);

        if (dept != null) {
            // Aquí es donde se comunica con Employee Service
            log.info("Llamando a Employee Client para obtener empleados");
            List<Employee> employees = employeeClient.getEmployeesByDepartment(id);
            dept.employees = employees;
        }

        return dept;
    }
}
```

**El punto clave en `getDepartment`:**

```java
List<Employee> employees = employeeClient.getEmployeesByDepartment(id);
```

Esta línea:
1. Hace un HTTP GET a `http://employee:8080/employees/department/{id}`
2. ¡Pero `employee` es resuelto por Kubernetes!
3. No necesitas saber la IP real

**Archivo: `department-service/src/main/java/com/example/DepartmentApplication.java`**

```java
package com.example;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;

@SpringBootApplication
@EnableDiscoveryClient
@EnableFeignClients  // ← Esto activa OpenFeign
public class DepartmentApplication {
    public static void main(String[] args) {
        SpringApplication.run(DepartmentApplication.class, args);
    }
}
```

**Archivo: `department-service/src/main/resources/application.yml`**

```yaml
spring:
  application:
    name: department
  cloud:
    kubernetes:
      discovery:
        enabled: true
      config:
        enabled: true

server:
  port: 8080

logging:
  level:
    root: INFO
    com.example: DEBUG
```

### Paso 4: Manifests de Kubernetes para Ambos Servicios

**Archivo: `k8s/employee-service.yaml`**

```yaml
---
apiVersion: v1
kind: ConfigMap
metadata:
  name: employee
  namespace: default
data:
  application.yml: |
    server:
      port: 8080

---
apiVersion: v1
kind: Service
metadata:
  name: employee
  namespace: default
  labels:
    app: employee
spec:
  type: ClusterIP
  selector:
    app: employee
  ports:
  - port: 8080
    targetPort: 8080
    name: http

---
apiVersion: apps/v1
kind: Deployment
metadata:
  name: employee
  namespace: default
spec:
  replicas: 1
  selector:
    matchLabels:
      app: employee
  template:
    metadata:
      labels:
        app: employee
    spec:
      serviceAccountName: spring-cloud-kubernetes
      containers:
      - name: employee
        image: employee-service:latest
        imagePullPolicy: Never
        ports:
        - containerPort: 8080
        env:
        - name: SPRING_CLOUD_KUBERNETES_SECRETS_ENABLEAPI
          value: "true"
        - name: SPRING_CLOUD_BOOTSTRAP_ENABLED
          value: "true"
        livenessProbe:
          httpGet:
            path: /actuator/health
            port: 8080
          initialDelaySeconds: 30
          periodSeconds: 10
```

**Archivo: `k8s/department-service.yaml`**

```yaml
---
apiVersion: v1
kind: ConfigMap
metadata:
  name: department
  namespace: default
data:
  application.yml: |
    server:
      port: 8080

---
apiVersion: v1
kind: Service
metadata:
  name: department
  namespace: default
  labels:
    app: department
spec:
  type: NodePort
  selector:
    app: department
  ports:
  - port: 8080
    targetPort: 8080
    nodePort: 30080
    name: http

---
apiVersion: apps/v1
kind: Deployment
metadata:
  name: department
  namespace: default
spec:
  replicas: 1
  selector:
    matchLabels:
      app: department
  template:
    metadata:
      labels:
        app: department
    spec:
      serviceAccountName: spring-cloud-kubernetes
      containers:
      - name: department
        image: department-service:latest
        imagePullPolicy: Never
        ports:
        - containerPort: 8080
        env:
        - name: SPRING_CLOUD_KUBERNETES_SECRETS_ENABLEAPI
          value: "true"
        - name: SPRING_CLOUD_BOOTSTRAP_ENABLED
          value: "true"
        livenessProbe:
          httpGet:
            path: /actuator/health
            port: 8080
          initialDelaySeconds: 30
          periodSeconds: 10
```

**¿Qué diferencia hay?**

- Department Service es `NodePort` (acceso externo desde el host)
- Employee Service es `ClusterIP` (solo interno, para que Department lo llame)

### Paso 5: Desplegar y Probar

```bash
# 1. Compilar ambos
mvn -f employee-service/pom.xml clean package -DskipTests
mvn -f department-service/pom.xml clean package -DskipTests

# 2. Crear imágenes Docker
docker build -t employee-service:latest ./employee-service -f employee-service/Dockerfile
docker build -t department-service:latest ./department-service -f department-service/Dockerfile

# 3. Cargar en Minikube
minikube image load employee-service:latest
minikube image load department-service:latest

# 4. Desplegar en Kubernetes
kubectl apply -f k8s/rbac.yaml  # Si no lo hiciste antes
kubectl apply -f k8s/employee-service.yaml
kubectl apply -f k8s/department-service.yaml

# 5. Verificar pods
kubectl get pods
```

### Paso 6: Ver el Descubrimiento en Acción

```bash
# Ver logs de department service
kubectl logs -f deployment/department

# Deberías ver algo como:
# 2024-01-15 10:20:15.123 INFO - Obteniendo departamento: 1
# 2024-01-15 10:20:15.234 INFO - Llamando a Employee Client
# 2024-01-15 10:20:15.345 INFO - Resultado: [Employee{id=1, name=Juan...}]
```

### Paso 7: Probar desde tu Máquina

```bash
# Obtener la URL de Minikube
minikube ip  # Ej: 192.168.49.2

# Probar
curl http://192.168.49.2:30080/departments/1

# Respuesta esperada:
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

### ¿Cómo Funcionó todo esto?

```
1. Hiciste curl a department service (NodePort 30080)
   ↓
2. Department service recibió tu petición
   ↓
3. Controller de department pregunta a EmployeeClient
   ↓
4. OpenFeign resuelve el nombre "employee" usando Kubernetes Discovery
   ↓
5. Kubernetes responde: "employee está en 10.0.0.10:8080"
   ↓
6. OpenFeign hace HTTP GET a 10.0.0.10:8080/employees/department/1
   ↓
7. Employee service responde con la lista
   ↓
8. Department retorna la lista completa con departamento + empleados
   ↓
9. Tu curl recibe la respuesta JSON
```

**Lo importante:** Department Service no tiene que saber dónde está Employee Service. Ni siquiera necesita variables de entorno con la IP. Kubernetes se encarga automáticamente.

---

En el próximo documento veremos:
- Cómo testear esto localmente con Testcontainers + k3s
- Cómo agregar resiliencia (Circuit Breaker)
- Cómo hacer rolling updates sin perder conexiones
