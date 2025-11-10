# Spring Cloud Kubernetes desde Cero

## Parte 2: Tu Primer Proyecto (Hands-on)

Vamos a crear un proyecto mínimo pero funcional. La idea es que veas exactamente cómo Spring lee configuración desde Kubernetes.

### Paso 1: Crear el Proyecto Maven

```bash
mvn archetype:generate \
  -DgroupId=com.example \
  -DartifactId=my-k8s-app \
  -DarchetypeArtifactId=maven-archetype-quickstart \
  -DinteractiveMode=false

cd my-k8s-app
```

### Paso 2: Configurar el pom.xml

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
    <artifactId>my-k8s-app</artifactId>
    <version>1.0-SNAPSHOT</version>

    <properties>
        <maven.compiler.source>17</maven.compiler.source>
        <maven.compiler.target>17</maven.compiler.target>
        <spring-cloud.version>2023.0.0</spring-cloud.version>
    </properties>

    <dependencies>
        <!-- Spring Boot Web -->
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-web</artifactId>
        </dependency>

        <!-- Spring Cloud Kubernetes - Aquí está lo importante -->
        <dependency>
            <groupId>org.springframework.cloud</groupId>
            <artifactId>spring-cloud-starter-kubernetes-fabric8-all</artifactId>
        </dependency>

        <!-- Actuator para health checks -->
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-actuator</artifactId>
        </dependency>

        <!-- Logging -->
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-logging</artifactId>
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

**¿Qué acabas de añadir?**

- `spring-cloud-starter-kubernetes-fabric8-all`: La magia. Incluye:
  - Acceso a ConfigMaps
  - Acceso a Secrets
  - Service Discovery
  - El cliente Fabric8 (la librería que habla con Kubernetes API)

### Paso 3: Crear la Aplicación Spring Boot

Archivo: `src/main/java/com/example/MyK8sApplication.java`

```java
package com.example;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

@SpringBootApplication
@EnableDiscoveryClient
public class MyK8sApplication {

    public static void main(String[] args) {
        SpringApplication.run(MyK8sApplication.class, args);
    }
}
```

**¿Qué hace `@EnableDiscoveryClient`?**

Le dice a Spring que active el discovery del cliente Kubernetes. Sin esto, Spring Cloud Kubernetes no inicializa sus componentes.

### Paso 4: Crear un Controller para Ver la Configuración

Archivo: `src/main/java/com/example/ConfigController.java`

```java
package com.example;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@RestController
public class ConfigController {

    private static final Logger log = LoggerFactory.getLogger(ConfigController.class);

    // Estas propiedades vendrán del ConfigMap de Kubernetes
    @Value("${app.name:default-app}")
    private String appName;

    @Value("${app.version:1.0.0}")
    private String appVersion;

    @Value("${database.host:localhost}")
    private String databaseHost;

    @Value("${database.port:27017}")
    private String databasePort;

    // Esto viene del Secret
    @Value("${database.username:admin}")
    private String databaseUsername;

    public ConfigController() {
        log.info("ConfigController creado");
    }

    @GetMapping("/config")
    public Map<String, String> getConfig() {
        log.info("Solicitando configuración");
        
        Map<String, String> config = new HashMap<>();
        config.put("appName", appName);
        config.put("appVersion", appVersion);
        config.put("databaseHost", databaseHost);
        config.put("databasePort", databasePort);
        config.put("databaseUsername", databaseUsername);
        
        return config;
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "UP", "app", appName);
    }
}
```

**¿Cómo funciona esto?**

1. `@Value("${app.name:default-app}")` busca la propiedad `app.name`
2. Spring mira en:
   - Variables de entorno
   - `application.properties`
   - **ConfigMaps de Kubernetes** ← Spring Cloud Kubernetes las injekta aquí
   - **Secrets de Kubernetes** ← También aquí
3. Si no la encuentra, usa el valor por defecto (después del `:`)

### Paso 5: Configuración de Spring Boot

Archivo: `src/main/resources/application.yml`

```yaml
spring:
  application:
    name: my-k8s-app  # ← IMPORTANTE: Debe coincidir con el nombre del ConfigMap
  cloud:
    kubernetes:
      discovery:
        enabled: true
        all-namespaces: false  # Solo busca en el namespace actual
      config:
        enabled: true
        sources:
          - name: configmap
            namespace: default

server:
  port: 8080

logging:
  level:
    root: INFO
    com.example: DEBUG
```

**Propiedades importantes:**

- `spring.application.name: my-k8s-app` → Spring buscará un ConfigMap y Secret con este nombre
- `spring.cloud.kubernetes.config.enabled: true` → Activa la lectura de ConfigMaps
- `spring.cloud.kubernetes.discovery.enabled: true` → Activa el service discovery

### Paso 6: Crear los Manifests de Kubernetes

Crea un directorio `k8s/` en la raíz de tu proyecto:

#### Archivo: `k8s/configmap.yaml`

```yaml
apiVersion: v1
kind: ConfigMap
metadata:
  name: my-k8s-app  # ← DEBE coincidir con spring.application.name
  namespace: default
data:
  application.yml: |
    app:
      name: "Mi Aplicación en Kubernetes"
      version: "1.0.0"
    database:
      host: "mongodb.default.svc.cluster.local"
      port: "27017"
```

**¿Qué es `application.yml`?**

Es la llave en el ConfigMap. Spring Cloud Kubernetes buscará esta clave y la cargará como propiedades. Puedes tener múltiples claves si quieres dividir la configuración.

#### Archivo: `k8s/secret.yaml`

```yaml
apiVersion: v1
kind: Secret
metadata:
  name: my-k8s-app  # ← DEBE coincidir con spring.application.name
  namespace: default
type: Opaque
data:
  # Para crear estos valores:
  # echo -n "admin" | base64  → YWRtaW4=
  # echo -n "password123" | base64  → cGFzc3dvcmQxMjM=
  database.username: YWRtaW4=
  database.password: cGFzc3dvcmQxMjM=
```

#### Archivo: `k8s/deployment.yaml`

```yaml
apiVersion: apps/v1
kind: Deployment
metadata:
  name: my-k8s-app
  namespace: default
spec:
  replicas: 1
  selector:
    matchLabels:
      app: my-k8s-app
  template:
    metadata:
      labels:
        app: my-k8s-app
    spec:
      # Esto es importante: le decimos qué ServiceAccount usar
      # Este SA debe tener permisos para leer ConfigMaps y Secrets
      serviceAccountName: spring-cloud-kubernetes

      containers:
      - name: my-k8s-app
        image: my-k8s-app:latest
        imagePullPolicy: Never  # Para desarrollo local con Minikube
        ports:
        - containerPort: 8080
        
        # Habilitar las lecturas de Secrets
        env:
        - name: SPRING_CLOUD_KUBERNETES_SECRETS_ENABLEAPI
          value: "true"
        - name: SPRING_CLOUD_BOOTSTRAP_ENABLED
          value: "true"
        
        # Health check de Kubernetes
        livenessProbe:
          httpGet:
            path: /actuator/health
            port: 8080
          initialDelaySeconds: 30
          periodSeconds: 10
          
        readinessProbe:
          httpGet:
            path: /actuator/health
            port: 8080
          initialDelaySeconds: 20
          periodSeconds: 5
```

**Puntos clave:**

- `serviceAccountName: spring-cloud-kubernetes` → El pod usará este SA para comunicarse con la API
- `SPRING_CLOUD_KUBERNETES_SECRETS_ENABLEAPI: "true"` → Habilita lectura de Secrets desde la API
- `imagePullPolicy: Never` → Para desarrollo con Minikube/k3s local

#### Archivo: `k8s/service.yaml`

```yaml
apiVersion: v1
kind: Service
metadata:
  name: my-k8s-app
  namespace: default
spec:
  type: ClusterIP
  selector:
    app: my-k8s-app
  ports:
  - port: 8080
    targetPort: 8080
    protocol: TCP
```

### Paso 7: Crear RBAC (Permisos)

Archivo: `k8s/rbac.yaml`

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
# ConfigMaps
- apiGroups: [""]
  resources: ["configmaps"]
  verbs: ["get", "list", "watch"]
# Secrets
- apiGroups: [""]
  resources: ["secrets"]
  verbs: ["get", "list", "watch"]
# Services (para discovery)
- apiGroups: [""]
  resources: ["services", "endpoints"]
  verbs: ["get", "list", "watch"]
# Pods (para actuales)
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

**¿Qué hace esto?**

Le dice a Kubernetes: "El ServiceAccount `spring-cloud-kubernetes` puede leer ConfigMaps, Secrets, Services, endpoints y Pods en el namespace `default`".

### Paso 8: Construir y Desplegar

#### 8.1 Compilar el JAR

```bash
mvn clean package -DskipTests
```

#### 8.2 Crear la imagen Docker (para Minikube)

Crea un `Dockerfile`:

```dockerfile
FROM eclipse-temurin:17-jre-alpine
COPY target/my-k8s-app-1.0-SNAPSHOT.jar app.jar
ENTRYPOINT ["java", "-jar", "app.jar"]
```

Construye:

```bash
docker build -t my-k8s-app:latest .
```

#### 8.3 Cargar en Minikube

```bash
# Si usas Minikube
minikube image load my-k8s-app:latest

# O si usas otro cluster, hacer push a registry
docker push myregistry.com/my-k8s-app:latest
# Y actualizar k8s/deployment.yaml con la imagen completa
```

#### 8.4 Desplegar en Kubernetes

```bash
# Aplicar RBAC primero
kubectl apply -f k8s/rbac.yaml

# Luego ConfigMap y Secret
kubectl apply -f k8s/configmap.yaml
kubectl apply -f k8s/secret.yaml

# Finalmente el Deployment y Service
kubectl apply -f k8s/deployment.yaml
kubectl apply -f k8s/service.yaml
```

### Paso 9: Verificar que Funciona

```bash
# Ver los pods
kubectl get pods

# Ver los logs
kubectl logs -f deployment/my-k8s-app

# Port-forward para acceder desde tu máquina
kubectl port-forward svc/my-k8s-app 8080:8080

# En otra terminal:
curl http://localhost:8080/config
```

**Salida esperada:**

```json
{
  "appName": "Mi Aplicación en Kubernetes",
  "appVersion": "1.0.0",
  "databaseHost": "mongodb.default.svc.cluster.local",
  "databasePort": "27017",
  "databaseUsername": "admin"
}
```

¡Eso es! ¿Ves cómo Spring leyó la configuración desde el ConfigMap y el Secret?

### Paso 10: ¿Qué Pasa en Realidad?

Cuando hiciste `kubectl apply -f k8s/configmap.yaml`, creaste un objeto en Kubernetes:

```bash
kubectl get configmaps
# Salida:
# NAME         DATA   AGE
# my-k8s-app   1      2m
```

Cuando la app se inició en Kubernetes:

1. **Kubernetes montó** automáticamente en el pod:
   - `/var/run/secrets/kubernetes.io/serviceaccount/token` (JWT token)
   - `/var/run/secrets/kubernetes.io/serviceaccount/ca.crt` (certificado)
   - `/var/run/secrets/kubernetes.io/serviceaccount/namespace` (tu namespace)

2. **Spring Cloud Kubernetes** en la app:
   - Leyó esos archivos montados
   - Se conectó a la Kubernetes API usando el token
   - Preguntó: "¿Hay un ConfigMap llamado 'my-k8s-app' en el namespace 'default'?"
   - Kubernetes respondió: "Sí, aquí están sus datos"
   - Spring cargó esos datos como propiedades

3. **Cuando accediste a `/config`**, tu controller tuvo acceso a esas propiedades via `@Value`.

---

## El Ciclo Completo Visual

```
TU MÁQUINA
┌────────────────────────────────────────┐
│ 1. mvn clean package                   │
│ 2. docker build -t my-k8s-app .        │
│ 3. minikube image load my-k8s-app      │
│ 4. kubectl apply -f k8s/               │
└─────────────┬──────────────────────────┘
              │
              ↓
    MINIKUBE / CLUSTER KUBERNETES
┌────────────────────────────────────────┐
│ Kubernetes crea recursos:               │
│ ├─ ServiceAccount                      │
│ ├─ Role + RoleBinding (RBAC)          │
│ ├─ ConfigMap (tu configuración)        │
│ ├─ Secret (credenciales)               │
│ ├─ Deployment (tu pod)                │
│ └─ Service                             │
│                                        │
│ El Pod arranca:                       │
│ ├─ Spring Boot inicia                 │
│ ├─ Spring Cloud Kubernetes inicializa │
│ ├─ Se conecta a Kubernetes API        │
│ ├─ Lee ConfigMap                      │
│ ├─ Lee Secret                         │
│ └─ Ahora está listo                   │
│                                        │
│ curl http://localhost:8080/config      │
│ ↓                                       │
│ Recibe: {appName: "Mi App..."}        │
└────────────────────────────────────────┘
```

En el siguiente documento veremos cómo integrar Service Discovery para que dos microservicios se comuniquen usando OpenFeign.
