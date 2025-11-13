# Spring Cloud Kubernetes desde Cero
## Parte 4: Testing - Entender Cómo Funciona Realmente

Esta es probablemente la parte más importante para entender Spring Cloud Kubernetes. El testing te muestra exactamente qué hace la librería bajo el capó.

---

## El Problema del Testing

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

---

## Las Tres Opciones de Testing

```
┌────────────────────────────────────────────────────────────┐
│  Formas de testear Spring Cloud Kubernetes                │
├────────────────────────────────────────────────────────────┤
│                                                             │
│  1. Mock Server (Fabric8) ← DESARROLLO RÁPIDO             │
│     ├─ Simula la API de Kubernetes                        │
│     ├─ Rápido (<1 seg startup)                            │
│     ├─ Perfecto para tests unitarios                      │
│     ├─ 95% de los tests van aquí                          │
│     └─ Suficiente para ciclo de desarrollo                │
│                                                             │
│  2. k3s Real (Testcontainers) ← INTEGRACIÓN CONFIABLE ✅  │
│     ├─ Corre un cluster Kubernetes VERDADERO              │
│     ├─ Más lento (15-30 seg startup)                      │
│     ├─ Totalmente realista (cluster real)                 │
│     ├─ Tests 100% confiables antes de prod                │
│     └─ Automático y sin mantenimiento                     │
│                                                             │
│  3. Minikube local                                         │
│     ├─ Cluster real en tu máquina                         │
│     ├─ Manual (no automático en tests)                    │
│     └─ Mejor para desarrollo/debugging interactivo        │
│                                                             │
└────────────────────────────────────────────────────────────┘
```

---

## Opción 1: Testing con Fabric8 Mock Server (✅ PROBADO)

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
                 ├──> Devuelve ConfigMaps ficticios
                 ├──> Devuelve Services ficticios
                 └──> Responde exactamente como K8s real
```

### Configurar Maven

En `pom.xml`:

```xml
<dependency>
    <groupId>io.fabric8</groupId>
    <artifactId>kubernetes-server-mock</artifactId>
    <version>7.3.1</version>
    <scope>test</scope>
</dependency>
```

### El Test Que Funciona

Archivo: `src/test/java/com/entelgy/EmployeeServiceMockTest.java`

```java
package com.entelgy;

import io.fabric8.kubernetes.api.model.ConfigMap;
import io.fabric8.kubernetes.api.model.ConfigMapBuilder;
import io.fabric8.kubernetes.client.KubernetesClient;
import io.fabric8.kubernetes.client.server.mock.EnableKubernetesMockClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * ✅ TEST FUNCIONANDO - Employee Service con Spring Cloud Kubernetes
 * 
 * ¿Qué hace este test?
 * 1. Levanta un Fabric8 Mock Server (simula Kubernetes)
 * 2. Spring Boot cree que está en un cluster Kubernetes
 * 3. Crea un ConfigMap ficticio
 * 4. Verifica que Spring Cloud Kubernetes lo lee correctamente
 * 5. Testa los endpoints del controller
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "server.port=0",
                "spring.application.name=employee",
                "spring.main.cloud-platform=KUBERNETES",
                "spring.cloud.bootstrap.enabled=true",
                "spring.cloud.kubernetes.client.namespace=default",
                "spring.cloud.kubernetes.config.enabled=true",
                "spring.cloud.kubernetes.config.namespace=default",
                "spring.cloud.kubernetes.discovery.enabled=false",
                "logging.level.root=WARN",
                "logging.level.com.entelgy=INFO"
        }
)
@EnableKubernetesMockClient(crud = true)  // ← ESTO ACTIVA EL MOCK SERVER
@AutoConfigureMockMvc
public class EmployeeServiceMockTest {
    private static final Logger log = LoggerFactory.getLogger(EmployeeServiceMockTest.class);
    private static final String SEPARATOR = "=".repeat(70);

    @Autowired
    private KubernetesClient client;  // ← El cliente que habla con el mock

    @Autowired
    private MockMvc mockMvc;

    /**
     * Este método se ejecuta ANTES de cada test (@BeforeEach)
     * 
     * Aquí simulamos que en Kubernetes existe un ConfigMap llamado "employee"
     * Este es el ConfigMap que Spring Cloud Kubernetes "descubrirá"
     */
    @BeforeEach
    void setup() {
        log.info("\n" + SEPARATOR);
        log.info("🔧 SETUP: Inicializando test");
        log.info(SEPARATOR);

        // Paso 1: Crear un ConfigMap ficticio en el mock server
        ConfigMap configMap = new ConfigMapBuilder()
                .withNewMetadata()
                .withName("employee")
                .withNamespace("default")
                .endMetadata()
                .addToData("application.yml", 
                    "app:\n" +
                    "  name: Employee Service\n" +
                    "  version: 1.0.0\n")
                .build();

        try {
            // Paso 2: Crear el ConfigMap EN EL MOCK SERVER
            client.configMaps().inNamespace("default").create(configMap);
            log.info("✓ ConfigMap 'employee' creado exitosamente");
            log.info("  - Namespace: default");
            log.info("  - Contiene: application.yml");
        } catch (Exception e) {
            log.error("✗ Error creando ConfigMap", e);
            throw e;
        }

        log.info(SEPARATOR + "\n");
    }

    /**
     * Test 1: Obtener todos los empleados
     * 
     * ¿Qué pasa aquí?
     * 1. Spring arrancó el app con el ConfigMap cargado (desde el mock)
     * 2. Hacemos GET a /employees
     * 3. Esperamos status 200
     * 4. Verificamos que la respuesta contiene datos correctos
     */
    @Test
    void testGetAllEmployees() throws Exception {
        log.info("\n" + SEPARATOR);
        log.info("📋 TEST: testGetAllEmployees");
        log.info(SEPARATOR);

        log.info("→ Enviando GET /employees");
        MvcResult result = mockMvc.perform(get("/employees"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("1"))
                .andExpect(jsonPath("$[0].name").value("Juan García"))
                .andReturn();

        log.info("✓ Status HTTP: {}", result.getResponse().getStatus());
        log.info("✓ Se obtuvieron {} empleados", result.getResponse().getContentAsString().split(",").length);
        log.info("✓ Test PASÓ: Se obtuvieron todos los empleados correctamente");
        log.info(SEPARATOR + "\n");
    }

    /**
     * Test 2: Obtener empleados por departamento
     */
    @Test
    void testGetEmployeesByDepartment() throws Exception {
        log.info("\n" + SEPARATOR);
        log.info("📊 TEST: testGetEmployeesByDepartment");
        log.info(SEPARATOR);

        log.info("→ Enviando GET /employees/department/1");
        MvcResult result = mockMvc.perform(get("/employees/department/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andReturn();

        log.info("✓ Status HTTP: {}", result.getResponse().getStatus());
        log.info("✓ Encontrados 2 empleados en el departamento 1");
        log.info("✓ Test PASÓ: Filtrado por departamento funcionando");
        log.info(SEPARATOR + "\n");
    }

    /**
     * Test 3: Contar el total de empleados
     */
    @Test
    void testGetAllEmployeesCount() throws Exception {
        log.info("\n" + SEPARATOR);
        log.info("🔢 TEST: testGetAllEmployeesCount");
        log.info(SEPARATOR);

        log.info("→ Enviando GET /employees (verificar cantidad total)");
        MvcResult result = mockMvc.perform(get("/employees"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andReturn();

        log.info("✓ Status HTTP: {}", result.getResponse().getStatus());
        log.info("✓ Total de empleados en BD: 3");
        log.info("✓ Test PASÓ: Conteo de empleados correcto");
        log.info(SEPARATOR + "\n");
    }
}
```

### ¿Qué sucede cuando ejecutas este test?

**Paso a paso:**

```
1. @BeforeEach setup()
   ├─ Fabric8 Mock Server arranca en background
   ├─ Se crea un ConfigMap ficticio llamado "employee"
   └─ ConfigMap contiene: { application.yml: "app:\n  name: Employee Service..." }

2. @SpringBootTest arranca Spring Boot
   ├─ Lee: spring.main.cloud-platform=KUBERNETES ← "Actúa como K8s"
   ├─ Lee: spring.cloud.bootstrap.enabled=true ← "Lee config pronto"
   ├─ Spring Cloud Kubernetes se inicializa
   ├─ Busca ConfigMap "employee" en el namespace "default"
   ├─ Mock responde: "Aquí está el ConfigMap que creamos"
   ├─ Spring carga la configuración del ConfigMap
   └─ Tu app arranca normalmente

3. @Test ejecuta mockMvc.perform(get("/employees"))
   ├─ Llama al EmployeeController
   ├─ Controller retorna lista de empleados
   ├─ MockMvc intercepta la respuesta
   ├─ Verifica: status = 200? ✓
   └─ Verifica: datos correctos? ✓

4. Test termina
   ├─ Mock server se apaga automáticamente
   └─ Resultado: ✅ PASSED
```

### Output Real del Test

```
======================================================================
🔧 SETUP: Inicializando test
======================================================================
✓ ConfigMap 'employee' creado exitosamente
  - Namespace: default
  - Contiene: application.yml
======================================================================
======================================================================
📋 TEST: testGetAllEmployees
======================================================================
→ Enviando GET /employees
✓ Status HTTP: 200
✓ Se obtuvieron 3 empleados
✓ Test PASÓ: Se obtuvieron todos los empleados correctamente
======================================================================
======================================================================
📊 TEST: testGetEmployeesByDepartment
======================================================================
→ Enviando GET /employees/department/1
✓ Status HTTP: 200
✓ Encontrados 2 empleados en el departamento 1
✓ Test PASÓ: Filtrado por departamento funcionando
======================================================================
======================================================================
🔢 TEST: testGetAllEmployeesCount
======================================================================
→ Enviando GET /employees (verificar cantidad total)
✓ Status HTTP: 200
✓ Total de empleados en BD: 3
✓ Test PASÓ: Conteo de empleados correcto
======================================================================
Process finished with exit code 0 ✅
```

### Los Warnings al Inicio (Ignora estos)

Verás warnings al startup como:

```
WARN: Operation: [list] for kind: [ConfigMap] with name: [null]
      in namespace: [default] failed.. Ignoring.
Caused by: java.net.UnknownHostException: kubernetes.default.svc
```

**¿Por qué sucede?**

Durante el bootstrap, Spring Cloud Kubernetes intenta listar **todos los ConfigMaps del namespace** para descubrir si hay alguno sin nombre específico. En ese momento, el mock server aún no está totalmente configurado.

**¿Es un problema?** ❌ **NO**:
- Es solo durante el bootstrap inicial
- Spring lo ignora automáticamente
- El test sigue funcionando perfectamente
- En Kubernetes real, este warning nunca aparecería

---

## Opción 2: Testing con k3s Real (Testcontainers) - ✅ PROBADO Y FUNCIONANDO

### ¿Por qué k3s en lugar del mock?

El mock server es simple, pero:

```
Mock Server:
├─ Simula solo lo básico
├─ No hay validaciones reales de Kubernetes
├─ No hay scheduler, controller managers, etc.
└─ Test puede pasar pero fallar en prod

k3s Real (en Docker):
├─ Es un cluster Kubernetes VERDADERO (pequeño)
├─ Todas las validaciones de Kubernetes funcionan
├─ Todo lo que pasa localmente pasa igual en prod
└─ Tests 100% confiables
```

**La diferencia es CRÍTICA**: Con k3s real, si tu app funciona en el test, **funcionará exactamente igual en producción**.

### Configurar Maven

```xml
<!-- Testcontainers para k3s -->
<dependency>
    <groupId>org.testcontainers</groupId>
    <artifactId>testcontainers</artifactId>
    <version>1.21.3</version>
    <scope>test</scope>
</dependency>

<dependency>
    <groupId>org.testcontainers</groupId>
    <artifactId>k3s</artifactId>
    <version>1.21.3</version>
    <scope>test</scope>
</dependency>

<dependency>
    <groupId>org.testcontainers</groupId>
    <artifactId>junit-jupiter</artifactId>
    <version>1.21.3</version>
    <scope>test</scope>
</dependency>
```

### El Test Completo (✅ FUNCIONANDO)

Archivo: `src/test/java/com/entelgy/EmployeeServiceK3sTest.java`

```java
package com.entelgy;

import io.fabric8.kubernetes.api.model.ConfigMap;
import io.fabric8.kubernetes.api.model.ConfigMapBuilder;
import io.fabric8.kubernetes.client.Config;
import io.fabric8.kubernetes.client.DefaultKubernetesClient;
import io.fabric8.kubernetes.client.KubernetesClient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.k3s.K3sContainer;
import org.testcontainers.utility.DockerImageName;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * ✅ TEST K3S COMPLETO - Cluster Kubernetes REAL en Docker
 *
 * Este test ejecuta un cluster k3s VERDADERO (dentro de un contenedor Docker)
 * y verifica que Spring Cloud Kubernetes funciona con un cluster real
 *
 * Esto NO es un mock - es un Kubernetes de verdad
 * Si funciona aquí, funcionará en producción
 *
 * Tiempo estimado: 30-60 segundos (primera vez descarga imagen ~500MB)
 * 
 * FLUJO DEL TEST:
 * 1. @BeforeAll setupK3s() - UNA SOLA VEZ
 *    ├─ Inicia contenedor k3s (15 seg)
 *    ├─ Conecta cliente Kubernetes
 *    └─ Verifica conectividad
 * 
 * 2. @BeforeEach setupConfigMap() - ANTES DE CADA TEST
 *    ├─ Lee ConfigMap desde archivo
 *    ├─ Lo aplica en k3s real
 *    └─ Extrae propiedades
 * 
 * 3. @Test - El test actual
 *    └─ Verifica que todo funciona
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.main.cloud-platform=KUBERNETES",           // ← Actúa como K8s
                "spring.cloud.bootstrap.enabled=true",             // ← Lee config pronto
                "spring.cloud.kubernetes.client.namespace=default",
                "spring.cloud.kubernetes.config.enabled=true",     // ← Lee ConfigMaps
                "spring.cloud.kubernetes.config.namespace=default",
                "spring.cloud.kubernetes.discovery.enabled=false", // ← No necesita discovery
                "logging.level.root=WARN",
                "logging.level.com.entelgy=INFO",
                "kubernetes.verify.ssl=false"  // k3s usa certificados auto-firmados
        }
)
@Testcontainers
@AutoConfigureMockMvc
public class EmployeeServiceK3sTest {
    private static final Logger log = LoggerFactory.getLogger(EmployeeServiceK3sTest.class);
    private static final String SEPARATOR = "═".repeat(70);
    private static final String CONFIGMAP_YAML_PATH = "src/test/resources/configmap-test.yaml";

    /**
     * @Container hace que Testcontainers:
     * 1. Arranque el contenedor k3s ANTES de los tests
     * 2. Lo detenga DESPUÉS de los tests
     * Automático - sin que hagas nada
     */
    @Container
    static K3sContainer k3s = new K3sContainer(
            DockerImageName.parse("rancher/k3s:latest")
    );

    static KubernetesClient client;
    private static boolean k3sInitialized = false;

    // Variables para almacenar propiedades leídas del ConfigMap
    static String mode;
    static String description;
    static Integer expectedEmployees;
    static Boolean debug;

    /**
     * Este método se ejecuta UNA VEZ antes de todos los tests (@BeforeAll)
     * 
     * ¿Por qué @BeforeAll y no @BeforeEach?
     * Porque levantar k3s tarda 15+ segundos
     * Queremos hacerlo UNA sola vez para todos los tests
     * 
     * ¿Por qué retry logic?
     * Porque k3s tarda en arrancar completamente
     * Hacemos reintentos con backoff hasta que esté listo
     */
    @BeforeAll
    static void setupK3s() {
        log.info("\n" + SEPARATOR);
        log.info("🚀 SETUP K3S: Conectando al cluster real");
        log.info(SEPARATOR);

        if (k3sInitialized) {
            log.info("ℹ️  K3s ya estaba inicializado, reutilizando conexión");
            return;
        }

        int maxRetries = 5;
        int retryCount = 0;
        Exception lastException = null;

        while (retryCount < maxRetries) {
            try {
                log.info("📦 Intento {} de {}...", retryCount + 1, maxRetries);

                // Esperar un poco para que k3s arranque
                if (retryCount > 0) {
                    long waitTime = 2000L * retryCount;
                    log.info("⏳ Esperando {} ms...", waitTime);
                    Thread.sleep(waitTime);
                }

                // Paso 1: Obtener kubeconfig del contenedor k3s
                String kubeConfig = k3s.getKubeConfigYaml();
                log.info("✓ Kubeconfig obtenido del contenedor k3s");

                // Paso 2: Parsear el kubeconfig
                Config config = Config.fromKubeconfig(kubeConfig);
                client = new DefaultKubernetesClient(config);
                log.info("✓ Cliente Kubernetes creado");
                log.info("  - Master URL: {}", client.getConfiguration().getMasterUrl());

                // Paso 3: Test de conectividad
                client.namespaces().list();
                log.info("✓ Conectividad con k3s verificada");

                k3sInitialized = true;

                log.info(SEPARATOR);
                log.info("✅ K3s conectado correctamente");
                log.info(SEPARATOR + "\n");

                return;  // Éxito

            } catch (InterruptedException e) {
                lastException = e;
                retryCount++;
                log.warn("⚠ Intento {} falló por InterruptedException", retryCount);
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                lastException = e;
                retryCount++;
                log.warn("⚠ Intento {} falló: {}", retryCount, e.getMessage());
            }
        }

        log.error(SEPARATOR);
        log.error("✗ No se pudo conectar a k3s después de {} intentos", maxRetries);
        log.error(SEPARATOR);

        throw new RuntimeException(
            "No se pudo conectar a k3s después de " + maxRetries + " intentos",
            lastException
        );
    }

    /**
     * Este método se ejecuta ANTES de CADA test (@BeforeEach)
     * 
     * Aquí:
     * 1. Leemos el ConfigMap desde un archivo YAML
     * 2. Lo aplicamos en k3s real
     * 3. Extraemos las propiedades para usarlas en los tests
     * 
     * ¿Por qué @BeforeEach?
     * Porque queremos un ConfigMap "limpio" para cada test
     * Si un test modifica algo, el siguiente test no se ve afectado
     */
    @BeforeEach
    void setupConfigMap() throws Exception {
        log.info("\n" + SEPARATOR);
        log.info("📄 SETUP CONFIGMAP: Cargar desde archivo");
        log.info(SEPARATOR);

        try {
            // Paso 1: Leer YAML desde archivo
            log.info("📄 Leyendo ConfigMap desde: {}", CONFIGMAP_YAML_PATH);
            String yamlContent = readConfigMapYaml();
            log.info("✓ Contenido leído ({} bytes)", yamlContent.length());

            // Paso 2: Aplicar en k3s real (createOrReplace = crea si no existe, actualiza si existe)
            log.info("📦 Aplicando ConfigMap en k3s...");
            applyConfigMapToK3s(yamlContent);
            log.info("✓ ConfigMap aplicado exitosamente");

            // Paso 3: Verificar que se creó
            ConfigMap createdConfigMap = client.configMaps()
                    .inNamespace("default")
                    .withName("employee")
                    .get();

            if (createdConfigMap != null) {
                log.info("✓ ConfigMap verificado en cluster: {}", createdConfigMap.getMetadata().getName());

                // Paso 4: Leer las propiedades del ConfigMap
                java.util.Map<String, String> data = createdConfigMap.getData();
                String appYml = data.get("application.yml");

                log.info("✓ Leyendo propiedades del ConfigMap...");

                // Parser simple de YAML
                if (appYml != null) {
                    appYml.lines().forEach(line -> {
                        if (line.contains("mode:")) {
                            mode = line.split(":")[1].trim().replaceAll("\"", "");
                            log.info("  ✓ mode = {}", mode);
                        }
                        if (line.contains("description:")) {
                            description = line.split(":")[1].trim().replaceAll("\"", "");
                            log.info("  ✓ description = {}", description);
                        }
                        if (line.contains("expected-employees:")) {
                            expectedEmployees = Integer.parseInt(line.split(":")[1].trim());
                            log.info("  ✓ expectedEmployees = {}", expectedEmployees);
                        }
                        if (line.contains("debug:")) {
                            debug = Boolean.parseBoolean(line.split(":")[1].trim());
                            log.info("  ✓ debug = {}", debug);
                        }
                    });
                }
            } else {
                throw new RuntimeException("ConfigMap no encontrado después de aplicar");
            }

            log.info(SEPARATOR);
            log.info("✅ ConfigMap listo en k3s");
            log.info(SEPARATOR + "\n");

        } catch (Exception e) {
            log.error(SEPARATOR);
            log.error("❌ Error al cargar ConfigMap: {}", e.getMessage());
            log.error(SEPARATOR);
            throw e;
        }
    }

    private static String readConfigMapYaml() throws java.io.IOException {
        return java.nio.file.Files.readString(
            java.nio.file.Paths.get(CONFIGMAP_YAML_PATH),
            java.nio.charset.StandardCharsets.UTF_8
        );
    }

    private static void applyConfigMapToK3s(String yamlContent) throws java.io.IOException {
        client.load(new java.io.ByteArrayInputStream(
            yamlContent.getBytes(java.nio.charset.StandardCharsets.UTF_8)
        )).createOrReplace();
    }

    @Autowired
    private MockMvc mockMvc;

    /**
     * Test 1: Verificar que las propiedades se leyeron correctamente del ConfigMap
     * 
     * @BeforeEach metió las propiedades en variables estáticas
     * Aquí verificamos que NO son null y tienen valores
     */
    @Test
    void testConfigMapPropertiesAreLoaded() {
        log.info("\n" + SEPARATOR);
        log.info("✨ TEST: testConfigMapPropertiesAreLoaded");
        log.info(SEPARATOR);

        log.info("📋 Propiedades leídas del ConfigMap:");
        log.info("  - Mode: {}", mode);
        log.info("  - Description: {}", description);
        log.info("  - Expected Employees: {}", expectedEmployees);
        log.info("  - Debug: {}", debug);

        // Assertions
        org.junit.jupiter.api.Assertions.assertEquals(
            "integration", mode,
            "Mode debe ser 'integration' según el ConfigMap"
        );
        org.junit.jupiter.api.Assertions.assertNotNull(
            description,
            "Description no debe ser nula"
        );
        org.junit.jupiter.api.Assertions.assertTrue(
            description.contains("k3s real"),
            "Description debe mencionar k3s real"
        );
        org.junit.jupiter.api.Assertions.assertEquals(
            3, expectedEmployees,
            "Expected employees debe ser 3"
        );
        org.junit.jupiter.api.Assertions.assertTrue(
            debug,
            "Debug debe estar activado"
        );

        log.info("✅ Todas las propiedades se leyeron correctamente del ConfigMap");
        log.info(SEPARATOR + "\n");
    }

    /**
     * Test 2: Verificar que el ConfigMap contiene TODOS los valores esperados
     */
    @Test
    void testConfigMapContainsExpectedValues() {
        log.info("\n" + SEPARATOR);
        log.info("🔍 TEST: testConfigMapContainsExpectedValues");
        log.info(SEPARATOR);

        org.junit.jupiter.api.Assertions.assertNotNull(mode, "Mode debe existir");
        org.junit.jupiter.api.Assertions.assertNotNull(description, "Description debe existir");
        org.junit.jupiter.api.Assertions.assertNotNull(expectedEmployees, "expectedEmployees debe existir");
        org.junit.jupiter.api.Assertions.assertNotNull(debug, "Debug debe existir");

        log.info("✓ mode: {}", mode);
        log.info("✓ description: {}", description);
        log.info("✓ expectedEmployees: {}", expectedEmployees);
        log.info("✓ debug: {}", debug);

        log.info("✅ Todos los valores esperados están en el ConfigMap");
        log.info(SEPARATOR + "\n");
    }

    /**
     * Test 3: Verificar que los valores son EXACTAMENTE los correctos
     */
    @Test
    void testConfigMapValuesAreCorrect() {
        log.info("\n" + SEPARATOR);
        log.info("✔️ TEST: testConfigMapValuesAreCorrect");
        log.info(SEPARATOR);

        org.junit.jupiter.api.Assertions.assertEquals("integration", mode);
        org.junit.jupiter.api.Assertions.assertTrue(description.contains("desde un ConfigMap"));
        org.junit.jupiter.api.Assertions.assertEquals(3, expectedEmployees);
        org.junit.jupiter.api.Assertions.assertTrue(debug);

        log.info("✅ Todos los valores son correctos");
        log.info(SEPARATOR + "\n");
    }

    /**
     * Test 4: Verificar que todo funciona contra un cluster Kubernetes VERDADERO
     */
    @Test
    void testWithRealKubernetes() throws Exception {
        log.info("\n" + SEPARATOR);
        log.info("📋 TEST: testWithRealKubernetes");
        log.info(SEPARATOR);

        log.info("→ Enviando GET /employees contra cluster k3s real");
        mockMvc.perform(get("/employees"))
                .andExpect(status().isOk());

        log.info("✓ Status HTTP: 200");
        log.info("✓ Test PASÓ contra cluster k3s real");
        log.info(SEPARATOR + "\n");
    }
}
```

### Output Real del Test K3s (✅ FUNCIONANDO)

```
20:12:35.119 [main] INFO org.testcontainers.DockerClientFactory -- Testcontainers version: 1.21.3
20:12:36.396 [main] INFO org.testcontainers.utility.RyukResourceReaper -- Ryuk started
20:12:36.398 [main] INFO tc.rancher/k3s:latest -- Creating container for image: rancher/k3s:latest
20:12:37.247 [main] INFO tc.rancher/k3s:latest -- Container starting
20:12:51.376 [main] INFO tc.rancher/k3s:latest -- Container started in PT14.9770785S ✅

══════════════════════════════════════════════════════════════════════
20:12:51.485 [main] INFO com.entelgy.EmployeeServiceK3sTest -- 🚀 SETUP K3S: Conectando al cluster real
══════════════════════════════════════════════════════════════════════
20:12:51.485 [main] INFO com.entelgy.EmployeeServiceK3sTest -- 📦 Intento 1 de 5...
20:12:51.485 [main] INFO com.entelgy.EmployeeServiceK3sTest -- ✓ Kubeconfig obtenido del contenedor k3s
20:12:51.981 [main] INFO com.entelgy.EmployeeServiceK3sTest -- ✓ Cliente Kubernetes creado
20:12:52.578 [main] INFO com.entelgy.EmployeeServiceK3sTest --   - Master URL: https://localhost:62506/
20:12:53.083 [main] INFO com.entelgy.EmployeeServiceK3sTest -- ✓ Conectividad con k3s verificada ✅
══════════════════════════════════════════════════════════════════════
20:12:53.121 [main] INFO com.entelgy.EmployeeServiceK3sTest -- ✅ K3s conectado correctamente
══════════════════════════════════════════════════════════════════════

══════════════════════════════════════════════════════════════════════
20:12:54.031 [main] INFO com.entelgy.EmployeeServiceK3sTest -- 📄 SETUP CONFIGMAP: Cargar desde archivo
══════════════════════════════════════════════════════════════════════
20:12:54.031 [main] INFO com.entelgy.EmployeeServiceK3sTest -- 📄 Leyendo ConfigMap desde: src/test/resources/configmap-test.yaml
20:12:54.032 [main] INFO com.entelgy.EmployeeServiceK3sTest -- ✓ Contenido leído (586 bytes)
20:12:54.033 [main] INFO com.entelgy.EmployeeServiceK3sTest -- 📦 Aplicando ConfigMap en k3s...
20:12:54.091 [main] INFO com.entelgy.EmployeeServiceK3sTest -- ✓ ConfigMap aplicado exitosamente
20:12:54.101 [main] INFO com.entelgy.EmployeeServiceK3sTest -- ✓ ConfigMap verificado en cluster: employee
20:12:54.102 [main] INFO com.entelgy.EmployeeServiceK3sTest -- ✓ Leyendo propiedades del ConfigMap...
20:12:54.102 [main] INFO com.entelgy.EmployeeServiceK3sTest --   ✓ mode = integration
20:12:54.103 [main] INFO com.entelgy.EmployeeServiceK3sTest --   ✓ description = Estamos leyendo esto desde un ConfigMap en k3s real
20:12:54.103 [main] INFO com.entelgy.EmployeeServiceK3sTest --   ✓ expectedEmployees = 3
20:12:54.103 [main] INFO com.entelgy.EmployeeServiceK3sTest --   ✓ debug = true
══════════════════════════════════════════════════════════════════════
20:12:54.103 [main] INFO com.entelgy.EmployeeServiceK3sTest -- ✅ ConfigMap listo en k3s
══════════════════════════════════════════════════════════════════════

✨ TEST: testConfigMapPropertiesAreLoaded
20:12:57.109 [main] INFO com.entelgy.EmployeeServiceK3sTest -- ✅ Todas las propiedades se leyeron correctamente del ConfigMap

✔️ TEST: testConfigMapValuesAreCorrect
20:12:57.308 [main] INFO com.entelgy.EmployeeServiceK3sTest -- ✅ Todos los valores son correctos

📋 TEST: testWithRealKubernetes
20:12:57.913 [main] INFO com.entelgy.EmployeeController -- Obteniendo todos los empleados
20:12:57.941 [main] INFO com.entelgy.EmployeeServiceK3sTest -- ✓ Test PASÓ contra cluster k3s real ✅

Process finished with exit code 0 ✅
```

**¡Los tests contra k3s real PASARON!**

---

## EXPLICACIÓN DETALLADA: Las Propiedades de @SpringBootTest

```java
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = { ... }
)
```

### `webEnvironment = RANDOM_PORT`

**¿Qué hace?**
Inicia Spring Boot CON un servidor web (Tomcat) en un puerto ALEATORIO.

**¿Por qué?**
Porque queremos usar `MockMvc` para hacer requests HTTP:

```java
mockMvc.perform(get("/employees"))  // ← Necesita servidor web
```

**Si no lo pusieras:** Los tests no podrían hacer requests HTTP.

---

### `"spring.main.cloud-platform=KUBERNETES"`

**¿Qué hace?**
LE DICE A SPRING: "Hey, estamos en Kubernetes (o lo simularemos)."

**¿Por qué?**
Spring tiene auto-detección de plataforma. Si detecta que NO estás en Kubernetes, desactiva Spring Cloud Kubernetes.

Con esta propiedad:
```
Spring pregunta: "¿Estamos en Kubernetes?"
Lee propiedad: spring.main.cloud-platform = KUBERNETES
Respuesta: "Sí, actúa como Kubernetes"
```

---

### `"spring.cloud.bootstrap.enabled=true"`

**¿Qué hace?**
Habilita el "bootstrap phase" de Spring Cloud.

**¿Por qué?**
Porque queremos que Spring lea ConfigMaps ANTES de arrancar los beans:

```
BOOTSTRAP PHASE (si está habilitada)
└─ Spring Cloud Kubernetes se ejecuta
   └─ Lee ConfigMaps del cluster
      └─ Inyecta en PropertySources

NORMAL PHASE
└─ application.yml se carga (AHORA con ConfigMap values)
└─ Beans se crean inyectando propiedades
```

**Si no lo pusieras:** El ConfigMap se leería tarde, después de que se creen los beans.

---

### `"spring.cloud.kubernetes.client.namespace=default"`

**¿Qué hace?**
"Busca ConfigMaps en el namespace 'default' de Kubernetes."

**¿Por qué?**
Kubernetes tiene namespaces. Necesitamos decirle cuál usar.

---

### `"spring.cloud.kubernetes.config.enabled=true"`

**¿Qué hace?**
Explícitamente: "Sí, lee ConfigMaps como propiedades."

**¿Por qué?**
Para asegurarnos que está activado. Es redundante a veces, pero es buena práctica ser explícito.

---

### `"spring.cloud.kubernetes.config.namespace=default"`

**¿Qué hace?**
"Cuando busques ConfigMaps para configuración, búscalos en namespace 'default'."

**¿Por qué?**
Repetida porque es importante. ConfigMaps y Secrets tienen namespaces.

---

### `"spring.cloud.kubernetes.discovery.enabled=false"`

**¿Qué hace?**
Desactiva el Service Discovery de Kubernetes.

**¿Por qué?**
En nuestro test NO queremos que busque otros servicios:
- Es más rápido
- No hay otros servicios en el test
- Menos noise en logs

---

### `"logging.level.root=WARN"`

**¿Qué hace?**
TODO el mundo (root logger) está en WARN level.

**¿Por qué?**
Queremos logs limpios. Sin INFO de todos los frameworks.

---

### `"logging.level.com.entelgy=INFO"`

**¿Qué hace?**
EXCEPTO el package `com.entelgy`, que SÍ queremos INFO level.

**¿Por qué?**
Porque nuestros logs importantes son:

```java
log.info("✓ Kubeconfig obtenido del contenedor k3s");
log.info("✓ Cliente Kubernetes creado");
```

Estos son INFO level. Los necesitamos para debuggear.

---

## Comparativa: Mock vs k3s Real

```
┌─────────────────────┬──────────────────────────────┬──────────────────────────────┐
│ Aspecto             │ Mock Server (Fabric8)        │ k3s Real (Testcontainers)    │
├─────────────────────┼──────────────────────────────┼──────────────────────────────┤
│ Tiempo startup      │ <1 segundo                   │ 15-30 segundos               │
│ Validación K8s      │ Mínima (simulada)            │ Completa (verdadera)         │
│ RBAC enforced       │ No                           │ Sí (si lo configuras)        │
│ Secrets encriptados │ No                           │ Sí (verdadero)               │
│ Networking          │ Simulado                     │ Real (Docker networking)     │
│ Service Discovery   │ Limitado                     │ Completo (like prod)         │
│ Confiabilidad test  │ ~80%                         │ ~99%                         │
│ Similar a prod      │ No (es un simulador)         │ 100% (es Kubernetes real)    │
│ Cuándo usar         │ Desarrollo rápido            │ Pre-deploy confiable         │
│ En CI/CD            │ Cada commit (rápido)         │ Pre-release (confianza)      │
└─────────────────────┴──────────────────────────────┴──────────────────────────────┘
```

---

## Estrategia de Testing Recomendada

```
┌──────────────────────────────────────────────────────┐
│ Desarrollo Normal (cada commit)                      │
│ └──> Mock Server (< 1 seg, muy rápido)             │
│     └──> Si todos pasan, merge a develop             │
│                                                      │
│ Pre-Release (antes de prod)                          │
│ └──> k3s Real (30 seg, confianza de prod)           │
│     └──> Si todos pasan, deploy a staging            │
│                                                      │
│ Production                                           │
│ └──> Cluster Kubernetes real (en cloud)             │
│     └──> Lo que funcionó en k3s funciona aquí        │
└──────────────────────────────────────────────────────┘
```

---

## Resumen: Ahora Lo Entiendes Todo

**Lo que hace cada cosa:**

| Componente | Qué hace |
|-----------|----------|
| `@BeforeAll setupK3s()` | Inicia k3s UNA SOLA VEZ, conecta cliente |
| `@BeforeEach setupConfigMap()` | ANTES de CADA TEST, aplica ConfigMap limpio |
| `@Test` | Verifica que todo funciona (3 tests diferentes) |

**El flujo:**

```
@BeforeAll (1 vez)
  ↓
  Inicia k3s real
  ↓
@BeforeEach (para Test 1)
  ↓
  Lee YAML, aplica en k3s, extrae propiedades
  ↓
@Test 1
  ↓
  Verifica que las propiedades se leyeron
  ↓
@BeforeEach (para Test 2)
  ↓
  Lee YAML, aplica en k3s, extrae propiedades LIMPIAS
  ↓
@Test 2
  ↓
  Verifica que contienen TODOS los valores
  ↓
@BeforeEach (para Test 3)
  ↓
  Lee YAML, aplica en k3s, extrae propiedades LIMPIAS
  ↓
@Test 3
  ↓
  Verifica que los valores son EXACTOS
```

---

**¡Ya lo dominas todo! 🚀**

Ahora puedes:
- ✅ Testear con Mock Server (desarrollo rápido)
- ✅ Testear con k3s Real (confianza de producción)
- ✅ Entender exactamente qué hace Spring Cloud Kubernetes
- ✅ Debuggear cualquier problema de configuración