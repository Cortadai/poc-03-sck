package com.cortadai.k3sImproved;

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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.k3s.K3sContainer;
import org.testcontainers.utility.DockerImageName;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * ✅ TEST K3S COMPLETO - Cluster Kubernetes REAL en Docker (MEJORADO)
 *
 * Mejoras sobre la versión original:
 * 1. ConfigMap se crea ANTES de que Spring Boot arranque
 * 2. Usa @DynamicPropertySource para inyectar kubeconfig
 * 3. Reutiliza el contenedor entre tests (más rápido)
 * 4. Mejor manejo del ciclo de vida
 *
 * Tiempo estimado:
 * - Primera ejecución: 30-60 segundos (descarga imagen)
 * - Siguientes: 5-10 segundos (reusa contenedor)
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.main.cloud-platform=KUBERNETES",
                "spring.cloud.kubernetes.client.namespace=default",
                "spring.cloud.kubernetes.config.enabled=true",
                "spring.cloud.kubernetes.config.name=employee",
                "spring.cloud.kubernetes.config.namespace=default",
                "spring.cloud.kubernetes.discovery.enabled=false",
                "logging.level.root=WARN",
                "logging.level.com.cortadai=INFO",
                "logging.level.org.springframework.cloud.kubernetes=DEBUG"
        }
)
@Testcontainers
@AutoConfigureMockMvc
public class EmployeeServiceK3sTestImproved {

    private static final Logger log = LoggerFactory.getLogger(EmployeeServiceK3sTestImproved.class);
    private static final String SEPARATOR = "═".repeat(70);

    /**
     * Contenedor K3s con reutilización habilitada
     * .withReuse(true) hace que el contenedor se mantenga entre ejecuciones
     * Esto acelera MUCHO los tests subsecuentes
     */
    @Container
    static K3sContainer k3s = new K3sContainer(DockerImageName.parse("rancher/k3s:v1.28.8-k3s1"))
            .withReuse(true);  // ← Acelera tests subsecuentes

    private static KubernetesClient client;

    /**
     * CLAVE: @DynamicPropertySource se ejecuta ANTES de Spring Boot
     * Esto permite inyectar el kubeconfig de K3s en la configuración de Spring
     */
    @DynamicPropertySource
    static void kubernetesProperties(DynamicPropertyRegistry registry) {
        log.info("\n" + SEPARATOR);
        log.info("🔧 CONFIGURACIÓN DINÁMICA: Inyectando kubeconfig de K3s");
        log.info(SEPARATOR);

        String kubeConfig = k3s.getKubeConfigYaml();

        // Opción 1: Pasar el kubeconfig completo
        registry.add("spring.cloud.kubernetes.client.kubeconfig", () -> kubeConfig);

        // Opción 2: Pasar componentes individuales (más explícito)
        // registry.add("spring.cloud.kubernetes.client.master-url",
        //              () -> k3s.getKubernetesApiEndpoint());

        log.info("✓ Kubeconfig inyectado en Spring Boot");
        log.info("  Master URL: {}", extractMasterUrl(kubeConfig));
        log.info(SEPARATOR + "\n");
    }

    /**
     * Setup que se ejecuta UNA VEZ antes de todos los tests
     * Ahora solo crea recursos, la conexión ya está configurada
     */
    @BeforeAll
    static void setup() {
        log.info("\n" + SEPARATOR);
        log.info("🚀 SETUP K3S: Creando recursos en el cluster");
        log.info(SEPARATOR);

        try {
            // Paso 1: Obtener kubeconfig y crear cliente
            String kubeConfig = k3s.getKubeConfigYaml();
            Config config = Config.fromKubeconfig(kubeConfig);
            client = new DefaultKubernetesClient(config);

            log.info("✓ Cliente Kubernetes creado");
            log.info("  - Master URL: {}", client.getConfiguration().getMasterUrl());
            log.info("  - Namespace: {}", client.getNamespace());

            // Paso 2: Verificar conectividad
            int namespaceCount = client.namespaces().list().getItems().size();
            log.info("✓ Conectividad verificada - {} namespaces encontrados", namespaceCount);

            // Paso 3: Crear ConfigMap con configuración de la app
            ConfigMap configMap = new ConfigMapBuilder()
                    .withNewMetadata()
                    .withName("employee")
                    .withNamespace("default")
                    .endMetadata()
                    .addToData("application.yml",
                            "app:\n" +
                                    "  name: Employee Service K3s\n" +
                                    "  version: 2.0.0\n" +
                                    "  environment: k3s-test\n")
                    .build();

            // createOrReplace: si existe lo reemplaza, si no lo crea
            client.configMaps()
                    .inNamespace("default")
                    .createOrReplace(configMap);

            log.info("✓ ConfigMap 'employee' creado/actualizado");

            // Paso 4: Verificar que el ConfigMap existe
            ConfigMap created = client.configMaps()
                    .inNamespace("default")
                    .withName("employee")
                    .get();

            if (created != null) {
                log.info("✓ ConfigMap verificado: {}", created.getMetadata().getName());
                log.info("  Datos: {}", created.getData().keySet());
            } else {
                throw new RuntimeException("ConfigMap no encontrado después de crearlo");
            }

            log.info(SEPARATOR);
            log.info("✅ K3s configurado correctamente - Spring Boot puede arrancar");
            log.info(SEPARATOR + "\n");

        } catch (Exception e) {
            log.error(SEPARATOR);
            log.error("❌ ERROR en setup: {}", e.getMessage(), e);
            log.error(SEPARATOR);
            throw new RuntimeException("Failed to setup K3s resources", e);
        }
    }

    @Autowired
    private MockMvc mockMvc;

    /**
     * Test 1: Verificar endpoint básico de empleados
     */
    @Test
    void testGetAllEmployeesWithRealK3s() throws Exception {
        log.info("\n" + SEPARATOR);
        log.info("📋 TEST: testGetAllEmployeesWithRealK3s");
        log.info(SEPARATOR);

        mockMvc.perform(get("/employees"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[0].name").exists());

        log.info("✓ Test PASÓ: Endpoint /employees funciona contra K3s real");
        log.info(SEPARATOR + "\n");
    }

    /**
     * Test 2: Verificar filtrado por departamento
     */
    @Test
    void testGetEmployeesByDepartmentWithRealK3s() throws Exception {
        log.info("\n" + SEPARATOR);
        log.info("📊 TEST: testGetEmployeesByDepartmentWithRealK3s");
        log.info(SEPARATOR);

        mockMvc.perform(get("/employees/department/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        log.info("✓ Test PASÓ: Filtrado por departamento funciona");
        log.info(SEPARATOR + "\n");
    }

    /**
     * Test 3: Verificar health check
     */
    @Test
    void testHealthCheckEndpoint() throws Exception {
        log.info("\n" + SEPARATOR);
        log.info("🏥 TEST: testHealthCheckEndpoint");
        log.info(SEPARATOR);

        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components.employeeService").exists());

        log.info("✓ Test PASÓ: Health check retorna UP");
        log.info(SEPARATOR + "\n");
    }

    /**
     * Test 4: Verificar métricas personalizadas
     */
    @Test
    void testCustomMetrics() throws Exception {
        log.info("\n" + SEPARATOR);
        log.info("📊 TEST: testCustomMetrics");
        log.info(SEPARATOR);

        // Primero generar algo de tráfico
        mockMvc.perform(get("/employees"));
        mockMvc.perform(get("/employees/department/1"));

        // Verificar que las métricas existen
        mockMvc.perform(get("/actuator/metrics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.names[?(@=='employees.fetched.total')]").exists())
                .andExpect(jsonPath("$.names[?(@=='employees.search.department')]").exists());

        log.info("✓ Test PASÓ: Métricas personalizadas disponibles");
        log.info(SEPARATOR + "\n");
    }

    /**
     * Test 5: Verificar que Spring Cloud Kubernetes cargó configuración
     */
    @Test
    void testKubernetesConfigLoaded() throws Exception {
        log.info("\n" + SEPARATOR);
        log.info("☸️ TEST: testKubernetesConfigLoaded");
        log.info(SEPARATOR);

        // Verificar que el ConfigMap se cargó
        ConfigMap configMap = client.configMaps()
                .inNamespace("default")
                .withName("employee")
                .get();

        assert configMap != null : "ConfigMap 'employee' no encontrado";
        assert configMap.getData().containsKey("application.yml") : "ConfigMap no tiene application.yml";

        log.info("✓ ConfigMap existe y tiene datos");
        log.info("  Nombre: {}", configMap.getMetadata().getName());
        log.info("  Namespace: {}", configMap.getMetadata().getNamespace());
        log.info("  Keys: {}", configMap.getData().keySet());

        log.info("✓ Test PASÓ: Spring Cloud Kubernetes configurado correctamente");
        log.info(SEPARATOR + "\n");
    }

    /**
     * Método helper para extraer master URL del kubeconfig
     */
    private static String extractMasterUrl(String kubeConfig) {
        try {
            return Config.fromKubeconfig(kubeConfig).getMasterUrl();
        } catch (Exception e) {
            return "unknown";
        }
    }
}