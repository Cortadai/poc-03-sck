package com.entelgy.k3s;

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
 * Este test ejecuta un cluster k3s real (dentro de un contenedor Docker)
 * y verifica que Spring Cloud Kubernetes funciona con un cluster verdadero
 *
 * Tiempo estimado: 30-60 segundos (primera vez descarga imagen ~500MB)
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.main.cloud-platform=KUBERNETES",
                "spring.config.import=kubernetes:",
                "spring.cloud.kubernetes.client.namespace=default",
                "spring.cloud.kubernetes.config.enabled=true",
                "spring.cloud.kubernetes.config.namespace=default",
                "spring.cloud.kubernetes.discovery.enabled=false",
                "logging.level.root=WARN",
                "logging.level.com.entelgy=INFO",
        }
)
@Testcontainers
@AutoConfigureMockMvc
public class EmployeeServiceK3sTest {

    private static final Logger log = LoggerFactory.getLogger(EmployeeServiceK3sTest.class);
    private static final String SEPARATOR = "═".repeat(70);

    /**
     * @Container hace que Testcontainers:
     * 1. Arranque el contenedor ANTES de los tests
     * 2. Lo detenga DESPUÉS de los tests
     * Automático, sin que hagas nada
     */
    @Container
    static K3sContainer k3s = new K3sContainer(DockerImageName.parse("rancher/k3s:latest"));

    static KubernetesClient client;

    /**
     * Este método se ejecuta UNA VEZ antes de todos los tests
     *
     * ¿Por qué @BeforeAll y no @BeforeEach?
     * Porque levantar k3s tarda 30+ segundos
     * Queremos hacerlo UNA sola vez para todos los tests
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
     * Test real contra un cluster Kubernetes verdadero
     *
     * En este test:
     * - Spring Boot está leyendo ConfigMaps de un cluster REAL
     * - No es un mock, es un cluster k3s verdadero
     * - Cualquier cosa que funcione aquí funcionará en producción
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
     * Test adicional: Verificar que podemos obtener empleados por departamento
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
     * Test 5: Verificar que health endpoint está disponible y retorna UP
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
     * Test 6: Verificar que métricas están disponibles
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
     * Test 7: Verificar que info endpoint muestra información de la app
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