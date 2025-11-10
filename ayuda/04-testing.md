# Spring Cloud Kubernetes desde Cero

## Parte 4: Testing - Entender Cómo Funciona Realmente

Esta es probablemente la parte más importante para entender Spring Cloud Kubernetes. El testing te muestra exactamente qué hace la librería bajo el capó.

### El Problema del Testing

Cuando haces Spring Boot testing normalmente:

```java
@SpringBootTest
class MyServiceTest {
    @Autowired
    private MyService myService;
    
    @Test
    void testSomething() {
        // Funciona porque todo está en tu máquina
    }
}
```

Pero con Spring Cloud Kubernetes:

```java
@SpringBootTest
class MyServiceTest {
    @Autowired
    private MyService myService;
    
    @Test
    void testSomething() {
        // ¡PROBLEMA!
        // MyService intenta conectar a la API de Kubernetes
        // Pero estás en tu laptop, no en un cluster
        // Connection refused!
    }
}
```

Necesitas **simular** que estás en Kubernetes, aunque estés en tu máquina local.

### Soluciones para Testing

```
┌────────────────────────────────────────────────────┐
│  Formas de testear Spring Cloud Kubernetes       │
├────────────────────────────────────────────────────┤
│                                                    │
│  1. Mock Server (Fabric8)                        │
│     ├─ Simula la API de Kubernetes               │
│     ├─ Rápido                                    │
│     └─ No es un cluster real (simplificado)     │
│                                                    │
│  2. k3s + Testcontainers                         │
│     ├─ Corre un cluster real en Docker           │
│     ├─ Más lento                                 │
│     └─ Más realista (verdadero Kubernetes)      │
│                                                    │
│  3. Minikube local                               │
│     ├─ Cluster real en tu máquina               │
│     ├─ Manual (no automático en tests)           │
│     └─ Mejor para desarrollo/debugging          │
│                                                    │
└────────────────────────────────────────────────────┘
```

Vamos a explorar ambas.

---

## Opción 1: Testing con Fabric8 Mock Server

### ¿Qué es Fabric8 Mock Server?

Es un **servidor web que simula la Kubernetes API**. Cuando tu app intenta conectar a Kubernetes, le habla al mock en lugar del API real.

```
┌─────────────────┐
│  Tu Test        │
├─────────────────┤
│ Spring Boot App │
│ + Spring Cloud  │ ────> Intenta conectar a Kubernetes
│   Kubernetes    │
└─────────────────┘
        │
        └──────> Fabric8 Mock Server (simula la API)
                 └──> Devuelve ConfigMaps ficticios
                 └──> Devuelve Services ficticios
                 └──> etc.
```

### Configurar Maven

En `pom.xml` de tu app:

```xml
<dependency>
    <groupId>io.fabric8</groupId>
    <artifactId>kubernetes-server-mock</artifactId>
    <version>6.7.1</version>
    <scope>test</scope>
</dependency>

<!-- Testcontainers para Mongo (si usas DB) -->
<dependency>
    <groupId>org.testcontainers</groupId>
    <artifactId>mongodb</artifactId>
    <version>1.19.0</version>
    <scope>test</scope>
</dependency>

<dependency>
    <groupId>org.testcontainers</groupId>
    <artifactId>junit-jupiter</artifactId>
    <version>1.19.0</version>
    <scope>test</scope>
</dependency>
```

### Test Básico con Mock Server

Archivo: `src/test/java/com/example/EmployeeServiceMockTest.java`

```java
package com.example;

import io.fabric8.kubernetes.api.model.ConfigMap;
import io.fabric8.kubernetes.api.model.ConfigMapBuilder;
import io.fabric8.kubernetes.client.Config;
import io.fabric8.kubernetes.client.DefaultKubernetesClient;
import io.fabric8.kubernetes.client.KubernetesClient;
import io.fabric8.kubernetes.server.mock.EnableKubernetesMockClient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Test usando Fabric8 Mock Server
 * 
 * ¿Qué hace?
 * 1. Crea un mock de la API de Kubernetes
 * 2. Spring Boot cree que está en un cluster real
 * 3. Podemos crear ConfigMaps ficticios
 * 4. La app los lee sin problemas
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
        "spring.main.cloud-platform=KUBERNETES",  // ← Decir a Spring que actúe como si estuviera en K8s
        "spring.cloud.bootstrap.enabled=true"      // ← Habilitar lectura de ConfigMaps al startup
    }
)
@EnableKubernetesMockClient(crud = true)  // ← Activar el mock server
@AutoConfigureMockMvc
public class EmployeeServiceMockTest {

    // El cliente que habla con el mock server
    // Spring lo inyecta automáticamente
    static KubernetesClient client;

    @BeforeAll
    static void setup() {
        // Crear un ConfigMap ficticio
        // Este será lo que Spring Cloud Kubernetes "descubre"
        ConfigMap configMap = new ConfigMapBuilder()
            .withNewMetadata()
                .withName("employee")           // ← Nombre importante
                .withNamespace("default")
            .endMetadata()
            .addToData("application.yml", 
                """
                app:
                  name: "Employee Service Test"
                  version: "1.0.0"
                """)
            .build();

        // Crear el ConfigMap en el mock server
        client.configMaps().inNamespace("default").create(configMap);

        // Configurar el cliente de Spring Cloud Kubernetes
        // para que apunte al mock server en lugar del API real
        System.setProperty(
            Config.KUBERNETES_MASTER_SYSTEM_PROPERTY,
            client.getConfiguration().getMasterUrl()
        );
        System.setProperty(
            Config.KUBERNETES_TRUST_CERT_SYSTEM_PROPERTY,
            "true"
        );
        System.setProperty(
            Config.KUBERNETES_NAMESPACE_SYSTEM_PROPERTY,
            "default"
        );
    }

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testGetEmployees() throws Exception {
        // Hacer request a nuestro controller
        mockMvc.perform(get("/employees"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value("1"))
            .andExpect(jsonPath("$[0].name").value("Juan García"));
    }

    @Test
    void testGetEmployeesByDepartment() throws Exception {
        mockMvc.perform(get("/employees/department/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(2));
    }
}
```

**¿Qué sucede cuando ejecutas este test?**

```
1. JUnit inicia el test
   ↓
2. @BeforeAll setup()
   ├─ Fabric8 Mock Server arranca (escuchando en puerto local)
   ├─ Se crea un ConfigMap ficticio
   ├─ Se configura System properties para apuntar al mock
   ↓
3. @SpringBootTest arranca Spring Boot
   ├─ Spring Cloud Kubernetes se inicializa
   ├─ Ve que spring.main.cloud-platform=KUBERNETES
   ├─ Trata de conectarse a la API
   ├─ Pero la URL apunta al mock local
   ├─ Spring pregunta: "¿Existe un ConfigMap llamado 'employee'?"
   ├─ Mock responde: "Sí, aquí está"
   ├─ Spring carga la configuración
   ↓
4. Test ejecuta mockMvc.perform(...)
   ├─ Llama a nuestro controller
   ├─ Controller retorna datos
   ├─ Test verifica la respuesta
   ↓
5. Test termina
```

### ¿Cómo ver qué está pasando?

Agrega logging:

```java
@BeforeAll
static void setup() {
    log.info("Master URL del mock: {}", client.getConfiguration().getMasterUrl());
    
    ConfigMap configMap = ...;
    client.configMaps().inNamespace("default").create(configMap);
    
    log.info("ConfigMap creado. Verificando:");
    ConfigMap created = client.configMaps().inNamespace("default").withName("employee").get();
    log.info("ConfigMap recuperado: {}", created);
    
    System.setProperty(...);
}
```

**Output esperado:**

```
Master URL del mock: https://localhost:58234
ConfigMap creado. Verificando:
ConfigMap recuperado: ConfigMap(metadata=ObjectMeta(name=employee, namespace=default), data={application.yml=...})
```

---

## Opción 2: Testing con k3s Real (Testcontainers)

### ¿Por qué k3s en lugar de Mock?

El mock server es simple, pero:

```
Mock Server:
├─ Simula solo lo básico
├─ No hay validaciones reales de Kubernetes
├─ No hay scheduler, controller managers, etc.
└─ Test puede pasar pero fallar en prod

k3s Real:
├─ Es un cluster Kubernetes real (pequeño)
├─ Todas las validaciones de Kubernetes
├─ Todo lo que pasa localmente pasa igual en prod
└─ Más confianza en los tests
```

### Configurar Maven

```xml
<dependency>
    <groupId>org.testcontainers</groupId>
    <artifactId>k3s</artifactId>
    <version>1.19.0</version>
    <scope>test</scope>
</dependency>

<!-- También necesitas estos para conectarte -->
<dependency>
    <groupId>io.fabric8</groupId>
    <artifactId>kubernetes-client</artifactId>
    <version>6.7.1</version>
    <scope>test</scope>
</dependency>
```

### Test con k3s

Archivo: `src/test/java/com/example/EmployeeServiceK3sTest.java`

```java
package com.example;

import io.fabric8.kubernetes.api.model.ConfigMap;
import io.fabric8.kubernetes.api.model.ConfigMapBuilder;
import io.fabric8.kubernetes.client.Config;
import io.fabric8.kubernetes.client.DefaultKubernetesClient;
import io.fabric8.kubernetes.client.KubernetesClient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.k3s.K3sContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Test usando k3s real dentro de Docker (Testcontainers)
 * 
 * ¿Qué hace?
 * 1. Descarga la imagen k3s
 * 2. Arranca un cluster Kubernetes real en Docker
 * 3. Spring Boot se conecta al cluster real
 * 4. No es un mock, es un Kubernetes de verdad
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
        "spring.main.cloud-platform=KUBERNETES",
        "spring.cloud.bootstrap.enabled=true"
    }
)
@Testcontainers  // ← Testcontainers maneja el ciclo de vida de los contenedores
@AutoConfigureMockMvc
public class EmployeeServiceK3sTest {

    // Contenedor k3s que se ejecuta en Docker
    @Container
    static K3sContainer k3s = new K3sContainer(
        DockerImageName.parse("rancher/k3s:v1.27.0-k3s1")
    );

    static KubernetesClient client;

    @BeforeAll
    static void setup() {
        // k3s genera un kubeconfig que contiene:
        // - URL del API server (dentro del contenedor Docker)
        // - Certificados de cliente
        // - Token de autenticación
        String kubeConfig = k3s.getKubeConfigYaml();

        // Crear cliente desde el kubeconfig
        Config config = Config.fromKubeconfig(kubeConfig);
        client = new DefaultKubernetesClient(config);

        // Verificar que el cluster está accesible
        System.out.println("Master URL: " + client.getMasterUrl());
        System.out.println("Namespace: " + client.getNamespace());

        // Crear ConfigMap
        ConfigMap configMap = new ConfigMapBuilder()
            .withNewMetadata()
                .withName("employee")
                .withNamespace("default")
            .endMetadata()
            .addToData("application.yml",
                """
                app:
                  name: "Employee Service K3s Test"
                  version: "2.0.0"
                """)
            .build();

        client.configMaps().inNamespace("default").create(configMap);

        // Configurar el cliente de Spring Cloud Kubernetes
        System.setProperty(
            Config.KUBERNETES_MASTER_SYSTEM_PROPERTY,
            client.getConfiguration().getMasterUrl()
        );

        // k3s usa certificados auto-firmados, así que confiamos
        System.setProperty(
            Config.KUBERNETES_TRUST_CERT_SYSTEM_PROPERTY,
            "true"
        );

        // Certificados de cliente para comunicación segura
        System.setProperty(
            Config.KUBERNETES_CLIENT_CERTIFICATE_DATA_SYSTEM_PROPERTY,
            client.getConfiguration().getClientCertData()
        );
        System.setProperty(
            Config.KUBERNETES_CA_CERTIFICATE_DATA_SYSTEM_PROPERTY,
            client.getConfiguration().getCaCertData()
        );
        System.setProperty(
            Config.KUBERNETES_CLIENT_KEY_DATA_SYSTEM_PROPERTY,
            client.getConfiguration().getClientKeyData()
        );

        System.setProperty(
            Config.KUBERNETES_NAMESPACE_SYSTEM_PROPERTY,
            "default"
        );
    }

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testGetEmployees() throws Exception {
        mockMvc.perform(get("/employees"))
            .andExpect(status().isOk());
    }
}
```

**¿Qué sucede cuando ejecutas este test?**

```
1. Testcontainers ve @Container K3sContainer
   ↓
2. Testcontainers descarga la imagen de Docker rancher/k3s:v1.27.0-k3s1
   ↓
3. Testcontainers arranca el contenedor (esto tarda 10-30 segundos)
   ├─ k3s inicia systemd
   ├─ k3s inicia kubelet
   ├─ k3s inicia API server
   ├─ k3s inicia controller-manager
   └─ Cluster listo
   ↓
4. setup() obtiene kubeconfig del contenedor
   ├─ Es un archivo YAML con:
   │  ├─ URL del API server (ej: https://127.0.0.1:6443)
   │  ├─ Cliente certificado
   │  └─ CA certificado
   ├─ Crea un cliente Kubernetes que conecta al cluster
   ├─ Crea un ConfigMap real en el cluster
   ↓
5. SpringBootTest arranca tu app
   ├─ Spring Cloud Kubernetes se inicializa
   ├─ Se conecta al k3s cluster (no es un mock)
   ├─ Lee el ConfigMap que creamos en setup()
   ↓
6. Test ejecuta
   ├─ Controller funciona exactamente como en producción
   ↓
7. Test termina
   ↓
8. Testcontainers automáticamente:
   ├─ Detiene el contenedor k3s
   ├─ Lo elimina
   └─ Limpia
```

### Diferencias Clave: Mock vs k3s Real

```
┌─────────────────────┬──────────────────┬──────────────────┐
│ Aspecto             │ Mock Server      │ k3s Real         │
├─────────────────────┼──────────────────┼──────────────────┤
│ Tiempo startup      │ <1 segundo       │ 10-30 segundos   │
│ Validación K8s      │ Mínima           │ Completa         │
│ RBAC enforced       │ No               │ Sí               │
│ Secrets encriptados │ No               │ Sí (opcionalmente)
│ Networking          │ Simulado         │ Real (docker)    │
│ Confiabilidad test  │ ~80%             │ ~99%             │
│ Similar a prod      │ No               │ Casi perfectamente
└─────────────────────┴──────────────────┴──────────────────┘
```

**Conclusión:**
- Mock Server: Desarrollo rápido, debugging
- k3s Real: Tests que puedes confiar

---

## Test Completo de Integración (Ambos Servicios)

Ahora algo más realista: **testear que department-service puede descubrir y llamar a employee-service**

Archivo: `department-service/src/test/java/com/example/IntegrationTest.java`

```java
package com.example;

import io.fabric8.kubernetes.api.model.ConfigMap;
import io.fabric8.kubernetes.api.model.ConfigMapBuilder;
import io.fabric8.kubernetes.api.model.Service;
import io.fabric8.kubernetes.api.model.ServiceBuilder;
import io.fabric8.kubernetes.api.model.Endpoints;
import io.fabric8.kubernetes.api.model.EndpointsBuilder;
import io.fabric8.kubernetes.api.model.ObjectMetaBuilder;
import io.fabric8.kubernetes.client.Config;
import io.fabric8.kubernetes.client.DefaultKubernetesClient;
import io.fabric8.kubernetes.client.KubernetesClient;
import io.fabric8.kubernetes.server.mock.EnableKubernetesMockClient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Test de integración: Department Service llama a Employee Service
 * 
 * Este test verificar que:
 * 1. Department service puede leer su ConfigMap
 * 2. Department service puede descubrir employee service
 * 3. OpenFeign puede hacer la llamada
 * 4. La respuesta es correcta
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
        "spring.main.cloud-platform=KUBERNETES",
        "spring.cloud.bootstrap.enabled=true"
    }
)
@EnableKubernetesMockClient(crud = true)
@AutoConfigureMockMvc
public class IntegrationTest {

    static KubernetesClient client;

    @BeforeAll
    static void setup() {
        // ConfigMap para department-service
        ConfigMap departmentConfigMap = new ConfigMapBuilder()
            .withNewMetadata()
                .withName("department")
                .withNamespace("default")
            .endMetadata()
            .addToData("application.yml", "server:\n  port: 8080\n")
            .build();

        client.configMaps().inNamespace("default").create(departmentConfigMap);

        // ConfigMap para employee-service
        ConfigMap employeeConfigMap = new ConfigMapBuilder()
            .withNewMetadata()
                .withName("employee")
                .withNamespace("default")
            .endMetadata()
            .addToData("application.yml", "server:\n  port: 8080\n")
            .build();

        client.configMaps().inNamespace("default").create(employeeConfigMap);

        // IMPORTANTE: Crear un Service para employee
        // Esto es lo que permite que OpenFeign lo descubra
        Service employeeService = new ServiceBuilder()
            .withMetadata(new ObjectMetaBuilder()
                .withName("employee")
                .withNamespace("default")
                .build())
            .withNewSpec()
                .addNewPort()
                    .withPort(8080)
                    .withName("http")
                .endPort()
            .endSpec()
            .build();

        client.services().inNamespace("default").create(employeeService);

        // También necesitamos un Endpoint (lo que hace que el Service apunte a un Pod)
        // En el mock, fingimos que hay un Pod en 127.0.0.1:8080
        Endpoints endpoints = new EndpointsBuilder()
            .withMetadata(new ObjectMetaBuilder()
                .withName("employee")
                .withNamespace("default")
                .build())
            .addNewSubset()
                .addNewAddress()
                    .withIp("127.0.0.1")
                .endAddress()
                .addNewPort()
                    .withPort(8080)
                .endPort()
            .endSubset()
            .build();

        client.endpoints().inNamespace("default").create(endpoints);

        System.setProperty(
            Config.KUBERNETES_MASTER_SYSTEM_PROPERTY,
            client.getConfiguration().getMasterUrl()
        );
        System.setProperty(
            Config.KUBERNETES_TRUST_CERT_SYSTEM_PROPERTY,
            "true"
        );
        System.setProperty(
            Config.KUBERNETES_NAMESPACE_SYSTEM_PROPERTY,
            "default"
        );
    }

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testDepartmentServiceCanDiscoverEmployeeService() throws Exception {
        // Este test verifica que department-service pudo descubrir employee-service
        mockMvc.perform(get("/departments/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value("1"))
            .andExpect(jsonPath("$.name").value("Ingeniería"));
        // En un test real, también tendrías que mockear la respuesta de
        // employee-service o tener una instancia corriendo
    }
}
```

---

## Debugging: Ver exactamente qué hace Spring Cloud Kubernetes

Agrega esto al `application.yml` de test:

```yaml
logging:
  level:
    org.springframework.cloud.kubernetes: DEBUG
    io.fabric8: DEBUG

spring:
  cloud:
    kubernetes:
      discovery:
        enabled: true
      config:
        enabled: true
      # Logging de debug
      client:
        namespace: default
```

**Output esperado cuando habilitas DEBUG:**

```
[Discovery] Looking for services...
[Discovery] Found service: employee
[Discovery] Service mapped to: 10.0.0.5:8080
[Config] Looking for ConfigMap: department
[Config] ConfigMap found with 1 keys: [application.yml]
[Config] Loading properties from ConfigMap...
```

---

## Resumen: ¿Cuándo usar cada opción?

**Mock Server:**
- Desarrollo local rápido
- Unit tests que necesitan Spring Cloud Kubernetes
- Debugging de lógica de negocio
- CI/CD con recursos limitados

**k3s Real:**
- Integration tests
- Verificar descubrimiento real
- Testing de RBAC
- Pre-prod antes de deploy real

**Minikube Local:**
- Debugging interactivo
- Entender qué pasa realmente
- Desarrollo de manifests YAML
- Testing manual de deployment

---

## Ejercicio Práctico

Crea un test que:

1. Cree dos ConfigMaps (para employee y department)
2. Cree un Service llamado "employee"
3. Mockee que el Service apunta a localhost:8080
4. Arranca department-service
5. Llama a `/departments/1`
6. Verifica que recibe el departamento + lista de empleados

Este test te mostrará **exactamente cómo funciona todo en Kubernetes**: ConfigMaps cargándose, Service discovery funcionando, OpenFeign conectándose.

Inténtalo y cuéntame qué ves en los logs.
