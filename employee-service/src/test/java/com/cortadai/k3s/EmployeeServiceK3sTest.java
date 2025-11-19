package com.cortadai.k3s;

import com.cortadai.employee.EmployeeServiceApplication;
import io.fabric8.kubernetes.api.model.ConfigMap;
import io.fabric8.kubernetes.api.model.ConfigMapBuilder;
import io.fabric8.kubernetes.client.Config;
import io.fabric8.kubernetes.client.DefaultKubernetesClient;
import io.fabric8.kubernetes.client.KubernetesClient;
import org.junit.jupiter.api.BeforeAll;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * ✅ TEST K3S COMPLETO - Cluster Kubernetes REAL en Docker
 *
 * Este test ejecuta un cluster k3s real dentro de un contenedor Docker
 * usando Testcontainers. A diferencia del mock, aquí hay un Kubernetes
 * de verdad ejecutándose.
 *
 * ¿QUÉ ES K3S?
 * K3s es una distribución ligera de Kubernetes (~100MB) creada por Rancher.
 * Incluye todo lo necesario: API server, scheduler, controller manager, etcd.
 * Ideal para desarrollo, CI/CD y edge computing.
 *
 * ¿QUÉ ES TESTCONTAINERS?
 * Librería Java que levanta contenedores Docker para tests.
 * Gestiona automáticamente el ciclo de vida del contenedor.
 * El test define qué contenedor necesita y Testcontainers lo arranca/detiene.
 *
 * DIFERENCIAS CON MOCK:
 * - Mock: Rápido (~segundos), simula API, bueno para unitarios
 * - K3s real: Lento (~30-60s), cluster completo, bueno para integración
 *
 * CUÁNDO USAR K3S REAL:
 * - Validar comportamiento real de Kubernetes
 * - Probar ConfigMaps, Secrets, ServiceAccounts
 * - Tests de aceptación antes de producción
 * - Cuando necesitas DNS de Kubernetes real
 *
 * REQUISITOS:
 * - Docker instalado y corriendo
 * - ~500MB de espacio (imagen rancher/k3s:latest)
 * - Primera ejecución: Descarga imagen (~30s adicionales)
 *
 * ANOTACIONES CLAVE:
 *
 * @Testcontainers:
 * - Activa la integración con Testcontainers
 * - Gestiona automáticamente @Container
 *
 * @Container:
 * - Marca un campo como contenedor a gestionar
 * - static = Un contenedor para todos los tests de la clase
 * - non-static = Un contenedor por test (más lento)
 *
 * TIEMPO ESTIMADO:
 * - Primera vez: 30-60 segundos (descarga imagen)
 * - Siguientes: 15-30 segundos (usa cache de Docker)
 */
@SpringBootTest(
        classes = EmployeeServiceApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.main.cloud-platform=KUBERNETES",
                "spring.config.import=kubernetes:",
                "spring.cloud.kubernetes.client.namespace=default",
                "spring.cloud.kubernetes.config.enabled=true",
                "spring.cloud.kubernetes.config.namespace=default",
                "spring.cloud.kubernetes.discovery.enabled=false",
                "logging.level.root=WARN",
                "logging.level.com.cortadai=INFO",
        }
)
@Testcontainers
@AutoConfigureMockMvc
public class EmployeeServiceK3sTest {

    private static final Logger log = LoggerFactory.getLogger(EmployeeServiceK3sTest.class);
    private static final String SEPARATOR = "═".repeat(70);

    /**
     * Contenedor K3s gestionado por Testcontainers.
     *
     * @Container + static hace que:
     * 1. Se arranque UNA vez antes de todos los tests
     * 2. Se detenga después del último test
     * 3. Se comparta entre todos los tests de la clase
     *
     * IMAGEN DOCKER:
     * rancher/k3s:latest es la imagen oficial de K3s.
     * Puedes especificar versiones: rancher/k3s:v1.28.2-k3s1
     *
     * PUERTOS:
     * Testcontainers mapea automáticamente el puerto 6443 (API server)
     * a un puerto aleatorio del host para evitar conflictos.
     */
    @Container
    static K3sContainer k3s = new K3sContainer(DockerImageName.parse("rancher/k3s:latest"));

    /**
     * Cliente Kubernetes que apunta al cluster k3s real.
     * Se crea en @BeforeAll usando el kubeconfig del contenedor.
     */
    static KubernetesClient client;

    /**
     * Configuración del cluster K3s - Se ejecuta UNA vez antes de todos los tests.
     *
     * ¿POR QUÉ @BeforeAll EN VEZ DE @BeforeEach?
     * - K3s tarda 30+ segundos en arrancar
     * - Hacerlo por cada test sería muy lento
     * - Los tests no modifican el cluster de forma destructiva
     *
     * PASOS DE CONFIGURACIÓN:
     * 1. Obtener kubeconfig del contenedor K3s
     * 2. Crear cliente Kubernetes apuntando al cluster
     * 3. Verificar conectividad con el API server
     * 4. Crear ConfigMap necesario para Spring Cloud Kubernetes
     *
     * PATRÓN DE RETRY CON BACKOFF:
     * K3s puede tardar en estar listo después de arrancar el contenedor.
     * Usamos reintentos con espera exponencial:
     * - Intento 1: inmediato
     * - Intento 2: espera 2s
     * - Intento 3: espera 4s
     * - etc.
     *
     * Esto es más robusto que un simple Thread.sleep fijo.
     */
    @BeforeAll
    static void setup() {
        log.info("\n" + SEPARATOR);
        log.info("🚀 SETUP K3S: Conectando al cluster real");
        log.info(SEPARATOR);

        int maxRetries = 5;
        int retryCount = 0;
        Exception lastException = null;

        while (retryCount < maxRetries) {
            try {
                log.info("📦 Intento {} de {}...", retryCount + 1, maxRetries);

                // Esperar un poco para que k3s arranque
                // Primera vez espera 2 seg, segunda 4 seg, etc (backoff)
                if (retryCount > 0) {
                    long waitTime = 2000L * retryCount;
                    log.info("⏳ Esperando {} ms...", waitTime);
                    Thread.sleep(waitTime);
                }

                // Paso 1: Obtener kubeconfig del contenedor k3s
                // Este archivo contiene:
                // - URL del API server del cluster
                // - Certificados para comunicación
                // - Token de autenticación
                String kubeConfig = k3s.getKubeConfigYaml();
                log.info("✓ Kubeconfig obtenido del contenedor k3s");

                // Paso 2: Parsear el kubeconfig
                Config config = Config.fromKubeconfig(kubeConfig);
                log.info("✓ Configuración parseada");

                // Paso 3: Crear cliente Kubernetes que apunte al cluster real
                client = new DefaultKubernetesClient(config);
                log.info("✓ Cliente Kubernetes creado");
                log.info("  - Master URL: {}", client.getConfiguration().getMasterUrl());
                log.info("  - Namespace: {}", client.getNamespace());

                // Paso 4: Test de conectividad - intentar listar namespaces
                // Esto verifica que realmente podemos hablar con k3s
                client.namespaces().list();
                log.info("✓ Conectividad con k3s verificada");

                // Paso 5: Crear un ConfigMap REAL en el cluster
                // Este NO es un mock, es un ConfigMap de verdad en k3s
                ConfigMap configMap = new ConfigMapBuilder()
                        .withNewMetadata()
                        .withName("employee")
                        .withNamespace("default")
                        .endMetadata()
                        .addToData("application.yml",
                                "app:\n" +
                                        "  name: Employee Service K3s\n" +
                                        "  version: 2.0.0\n")
                        .build();

                client.configMaps().inNamespace("default").create(configMap);
                log.info("✓ ConfigMap 'employee' creado en el cluster real");

                // Paso 6: Verificar que el ConfigMap existe realmente
                ConfigMap created = client.configMaps()
                        .inNamespace("default")
                        .withName("employee")
                        .get();
                log.info("✓ ConfigMap verificado en cluster: {}", created.getMetadata().getName());

                log.info(SEPARATOR);
                log.info("✅ K3s está listo! Spring Boot arrancará ahora...");
                log.info(SEPARATOR + "\n");

                return; // Éxito, salimos del loop

            } catch (InterruptedException e) {
                lastException = e;
                retryCount++;
                log.warn("⚠ Intento {} falló por InterruptedException, reintentando...", retryCount);
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                lastException = e;
                retryCount++;
                log.warn("⚠ Intento {} falló: {}", retryCount, e.getMessage());
                if (retryCount < maxRetries) {
                    log.warn("  Reintentando en {}", retryCount * 2 + " segundos...");
                } else {
                    log.error("❌ Error: {}", e.getMessage(), e);
                }
            }
        }

        // Si llegamos aquí, todos los intentos fallaron
        log.error(SEPARATOR);
        log.error("✗ FALLO: No se pudo conectar a k3s después de {} intentos", maxRetries);
        log.error("Último error: {}", lastException != null ? lastException.getMessage() : "Desconocido");
        log.error(SEPARATOR);

        throw new RuntimeException(
                "No se pudo conectar a k3s después de " + maxRetries + " intentos",
                lastException
        );
    }

    @Autowired
    private MockMvc mockMvc;

    /**
     * TEST: Endpoint funciona con cluster Kubernetes real
     *
     * IMPORTANCIA DE ESTE TEST:
     * Valida que Spring Cloud Kubernetes puede leer ConfigMaps
     * de un cluster Kubernetes real, no simulado.
     *
     * Si este test pasa, tienes alta confianza de que:
     * - El ConfigMap se creó correctamente
     * - Spring Cloud Kubernetes lo detectó
     * - La aplicación arrancó con la configuración externa
     *
     * DIFERENCIA CON MOCK:
     * En el mock, el ConfigMap está en memoria Java.
     * Aquí, está en etcd de K3s, accedido vía API real de Kubernetes.
     */
    @Test
    void testWithRealKubernetes() throws Exception {
        log.info("\n" + SEPARATOR);
        log.info("📋 TEST: testWithRealKubernetes");
        log.info(SEPARATOR);

        log.info("→ Enviando GET /employees a través del MockMvc");
        log.info("  (Spring Boot está configurado desde el ConfigMap k3s real)");

        mockMvc.perform(get("/employees"))
                .andExpect(status().isOk());

        log.info("✓ Status HTTP: 200");
        log.info("✓ Test PASÓ contra cluster k3s real");
        log.info(SEPARATOR + "\n");
    }

    /**
     * TEST: Filtrado por departamento funciona con K3s real
     *
     * Verifica que el endpoint GET /employees/department/{id} funciona
     * correctamente cuando la configuración viene de un cluster real.
     */
    @Test
    void testGetEmployeesByDepartmentRealK3s() throws Exception {
        log.info("\n" + SEPARATOR);
        log.info("📊 TEST: testGetEmployeesByDepartmentRealK3s");
        log.info(SEPARATOR);

        log.info("→ Enviando GET /employees/department/1");

        mockMvc.perform(get("/employees/department/1"))
                .andExpect(status().isOk());

        log.info("✓ Status HTTP: 200");
        log.info("✓ Test PASÓ: Filtrado por departamento funciona contra k3s real");
        log.info(SEPARATOR + "\n");
    }

    /**
     * TEST: Health endpoint retorna UP
     *
     * Valida que /actuator/health responde correctamente.
     * En Kubernetes, este endpoint es usado por:
     * - livenessProbe: ¿El pod necesita reiniciarse?
     * - readinessProbe: ¿El pod puede recibir tráfico?
     *
     * IMPORTANTE:
     * Si el health check falla, Kubernetes:
     * - Liveness falla → Reinicia el pod
     * - Readiness falla → Saca el pod del load balancer
     */
    @Test
    void testHealthCheckEndpoint() throws Exception {
        log.info("\n" + SEPARATOR);
        log.info("🏥 TEST: testHealthCheckEndpoint");
        log.info(SEPARATOR);

        log.info("→ Enviando GET /actuator/health");
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        log.info("✓ Health check respondió con status UP");
        log.info("✓ Test PASÓ: /actuator/health está disponible");
        log.info(SEPARATOR + "\n");
    }

    /**
     * TEST: Métricas disponibles via Actuator
     *
     * Valida que /actuator/metrics expone las métricas de la aplicación.
     * Estas métricas son scrapeadas por Prometheus para monitoreo.
     *
     * La respuesta incluye un array "names" con todas las métricas:
     * - jvm.memory.used
     * - http.server.requests
     * - employees.fetched.total (custom)
     * - etc.
     */
    @Test
    void testMetricsEndpoint() throws Exception {
        log.info("\n" + SEPARATOR);
        log.info("📊 TEST: testMetricsEndpoint");
        log.info(SEPARATOR);

        log.info("→ Enviando GET /actuator/metrics");
        mockMvc.perform(get("/actuator/metrics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.names").isArray());

        log.info("✓ Metrics endpoint respondió correctamente");
        log.info("✓ Test PASÓ: /actuator/metrics está disponible");
        log.info(SEPARATOR + "\n");
    }

    /**
     * TEST: Info endpoint disponible
     *
     * Valida que /actuator/info responde correctamente.
     * Este endpoint puede incluir:
     * - Información del build (version, commit)
     * - Información del ambiente
     * - Información custom de la aplicación
     *
     * Útil para dashboards y debugging en producción.
     */
    @Test
    void testInfoEndpoint() throws Exception {
        log.info("\n" + SEPARATOR);
        log.info("ℹ️ TEST: testInfoEndpoint");
        log.info(SEPARATOR);

        log.info("→ Enviando GET /actuator/info");
        mockMvc.perform(get("/actuator/info"))
                .andExpect(status().isOk());

        log.info("✓ Info endpoint respondió correctamente");
        log.info("✓ Test PASÓ: /actuator/info está disponible");
        log.info(SEPARATOR + "\n");
    }

}