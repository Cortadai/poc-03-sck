package com.cortadai.k3s;

import com.cortadai.employee.EmployeeServiceApplication;
import io.fabric8.kubernetes.api.model.ConfigMap;
import io.fabric8.kubernetes.client.Config;
import io.fabric8.kubernetes.client.DefaultKubernetesClient;
import io.fabric8.kubernetes.client.KubernetesClient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.k3s.K3sContainer;
import org.testcontainers.utility.DockerImageName;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * ✅ TEST K3S CON CONFIGMAP DESDE ARCHIVO - Patrón realista
 *
 * Este test demuestra cómo cargar un ConfigMap desde un archivo YAML,
 * igual que harías en producción con kubectl apply -f configmap.yaml.
 *
 * DIFERENCIAS CON OTROS TESTS:
 *
 * 1. EmployeeServiceMockTest: ConfigMap en memoria (mock)
 * 2. EmployeeServiceK3sTest: ConfigMap creado programáticamente
 * 3. ESTE TEST: ConfigMap leído desde archivo YAML
 *
 * ¿POR QUÉ CARGAR DESDE ARCHIVO?
 * - Es el mismo archivo que usas en producción
 * - Evita duplicar configuración en código Java
 * - Valida que el YAML es correcto sintácticamente
 * - Representa mejor el flujo real de deployment
 *
 * ARCHIVO DE CONFIGMAP:
 * src/test/resources/configmap-test.yaml contiene la configuración
 * de prueba con propiedades específicas para testing.
 *
 * FLUJO DEL TEST:
 * 1. @BeforeAll: Conectar al cluster K3s
 * 2. @BeforeEach: Cargar ConfigMap desde archivo YAML
 * 3. Leer propiedades directamente del ConfigMap creado
 * 4. Validar que las propiedades tienen los valores esperados
 *
 * LIMITACIÓN:
 * Este test NO valida que Spring Boot lea las propiedades automáticamente.
 * Para eso necesitarías config reload o un test que arranque después
 * del ConfigMap (ver EmployeeServiceK3sTest que sí hace esto).
 *
 * PROPIEDADES DE PRUEBA:
 * - mode: "integration"
 * - description: Descripción del test
 * - expected-employees: 3
 * - debug: true
 */
@SpringBootTest(
        classes = EmployeeServiceApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        // Inicia servidor web en puerto aleatorio (necesario para MockMvc)

        properties = {
                "spring.main.cloud-platform=KUBERNETES",
                // Le dice a Spring que actuemos como Kubernetes (simulamos cluster)

                "spring.config.import=kubernetes:",
                // Lee ConfigMaps ANTES de crear beans (critical timing!)

                "spring.cloud.kubernetes.client.namespace=default",
                // Namespace donde buscar recursos K8s

                "spring.cloud.kubernetes.config.enabled=true",
                // Sí, lee ConfigMaps como propiedades de la app

                "spring.cloud.kubernetes.config.namespace=default",
                // ConfigMaps están en namespace 'default'

                "spring.cloud.kubernetes.discovery.enabled=false",
                // No busques otros servicios (no hay + es más rápido)

                "logging.level.root=WARN",
                // Sin ruido de frameworks, solo warnings/errors

                "logging.level.com.cortadai=INFO"
                // Pero SÍ mostramos nuestros logs de test (com.cortadai.*)
        }
)
@Testcontainers
@AutoConfigureMockMvc
public class EmployeeServiceK3sWithConfigMapTest {

    private static final Logger log = LoggerFactory.getLogger(EmployeeServiceK3sWithConfigMapTest.class);
    private static final String SEPARATOR = "═".repeat(70);

    /** Ruta al archivo YAML del ConfigMap de prueba */
    private static final String CONFIGMAP_YAML_PATH = "src/test/resources/configmap-test.yaml";

    /** Contenedor K3s gestionado por Testcontainers */
    @Container
    static K3sContainer k3s = new K3sContainer(DockerImageName.parse("rancher/k3s:latest"));

    /** Cliente Kubernetes para interactuar con el cluster */
    static KubernetesClient client;

    /** Flag para evitar reinicializar K3s entre tests */
    private static boolean k3sInitialized = false;

    // ========================================================================
    // VARIABLES PARA PROPIEDADES DEL CONFIGMAP
    // ========================================================================
    // Estas variables se llenan leyendo directamente del ConfigMap
    // para demostrar que los valores están correctamente almacenados en K8s

    /** Modo de ejecución: "integration" para tests */
    static String mode;

    /** Descripción del ambiente de test */
    static String description;

    /** Número esperado de empleados en el test */
    static Integer expectedEmployees;

    /** Flag de debug activado para tests */
    static Boolean debug;

    /**
     * Conexión inicial al cluster K3s.
     *
     * Se ejecuta UNA vez antes de todos los tests.
     * Establece la conexión pero NO crea el ConfigMap todavía.
     *
     * k3sInitialized evita reinicializar si ya está conectado.
     * Esto puede pasar si JUnit reutiliza la clase entre ejecuciones.
     */
    @BeforeAll
    static void setupK3s() {
        log.info("\n" + SEPARATOR);
        log.info("🚀 SETUP K3S - CONECTAR AL CLUSTER");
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

                if (retryCount > 0) {
                    long waitTime = 2000L * retryCount;
                    log.info("⏳ Esperando {} ms...", waitTime);
                    Thread.sleep(waitTime);
                }

                String kubeConfig = k3s.getKubeConfigYaml();
                log.info("✓ Kubeconfig obtenido del contenedor k3s");

                Config config = Config.fromKubeconfig(kubeConfig);
                client = new DefaultKubernetesClient(config);
                log.info("✓ Cliente Kubernetes creado");
                log.info("  - Master URL: {}", client.getConfiguration().getMasterUrl());

                client.namespaces().list();
                log.info("✓ Conectividad con k3s verificada");

                k3sInitialized = true;

                log.info(SEPARATOR);
                log.info("✅ K3s conectado correctamente");
                log.info(SEPARATOR + "\n");

                return;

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
     * Carga el ConfigMap desde archivo YAML antes de cada test.
     *
     * FLUJO:
     * 1. Leer el archivo YAML del disco
     * 2. Aplicar el YAML en el cluster K3s (kubectl apply -f)
     * 3. Verificar que el ConfigMap se creó
     * 4. Parsear las propiedades del ConfigMap
     * 5. Almacenar valores en variables estáticas para los tests
     *
     * ¿POR QUÉ @BeforeEach?
     * Asegura que cada test tenga el ConfigMap fresco.
     * client.load().createOrReplace() es idempotente (crea o actualiza).
     *
     * PARSING MANUAL:
     * Usamos un parser simple de YAML (split por ":") porque
     * este test no necesita la complejidad de SnakeYAML.
     * En producción usarías una librería de YAML real.
     */
    @BeforeEach
    void setupConfigMap() throws IOException {
        log.info("\n" + SEPARATOR);
        log.info("📄 SETUP CONFIGMAP - CARGAR DESDE ARCHIVO");
        log.info(SEPARATOR);

        try {
            log.info("📄 Leyendo ConfigMap desde archivo: {}", CONFIGMAP_YAML_PATH);
            String yamlContent = readConfigMapYaml();
            log.info("✓ Contenido leído ({} bytes)", yamlContent.length());

            log.info("📦 Aplicando ConfigMap en k3s...");
            applyConfigMapToK3s(yamlContent);
            log.info("✓ ConfigMap aplicado exitosamente");

            ConfigMap createdConfigMap = client.configMaps()
                    .inNamespace("default")
                    .withName("employee")
                    .get();

            if (createdConfigMap != null) {
                log.info("✓ ConfigMap verificado en cluster: {}", createdConfigMap.getMetadata().getName());

                // 🔑 AQUÍ: Leemos las propiedades DIRECTAMENTE del ConfigMap
                Map<String, String> data = createdConfigMap.getData();
                String appYml = data.get("application.yml");

                log.info("✓ Leyendo propiedades del ConfigMap...");

                // Parser simple de YAML (para testing)
                // En producción usarías SnakeYAML o similar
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

    /**
     * Lee el contenido del archivo YAML del ConfigMap.
     *
     * @return Contenido completo del archivo YAML como String
     * @throws IOException Si el archivo no existe o no se puede leer
     */
    private static String readConfigMapYaml() throws IOException {
        return Files.readString(Paths.get(CONFIGMAP_YAML_PATH), StandardCharsets.UTF_8);
    }

    /**
     * Aplica el YAML en el cluster K3s.
     *
     * Equivalente a: kubectl apply -f configmap.yaml
     *
     * client.load() parsea el YAML y lo convierte en objetos K8s.
     * createOrReplace() crea el recurso o lo actualiza si ya existe.
     *
     * @param yamlContent Contenido YAML a aplicar
     * @throws IOException Si hay error al parsear o aplicar
     */
    private static void applyConfigMapToK3s(String yamlContent) throws IOException {
        client.load(new ByteArrayInputStream(yamlContent.getBytes(StandardCharsets.UTF_8)))
                .createOrReplace();
    }

    // ========================================================================
    // TESTS
    // ========================================================================
    // Estos tests validan que el ConfigMap se creó correctamente en K3s
    // y que las propiedades tienen los valores esperados.

    private MockMvc mockMvc;

    /**
     * TEST: Propiedades del ConfigMap se leyeron correctamente
     *
     * Valida que las 4 propiedades principales del ConfigMap:
     * - mode = "integration"
     * - description contiene "k3s real"
     * - expectedEmployees = 3
     * - debug = true
     *
     * Si alguna de estas falla, el archivo YAML tiene un problema
     * o el parsing no funcionó correctamente.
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
        assertEquals("integration", mode, "Mode debe ser 'integration' según el ConfigMap");
        assertNotNull(description, "Description no debe ser nula");
        assertTrue(description.contains("k3s real"), "Description debe mencionar k3s real");
        assertEquals(3, expectedEmployees, "Expected employees debe ser 3");
        assertTrue(debug, "Debug debe estar activado");

        log.info("✅ Todas las propiedades se leyeron correctamente del ConfigMap");
        log.info(SEPARATOR + "\n");
    }

    /**
     * TEST: ConfigMap contiene todos los campos esperados
     *
     * Valida que ninguna propiedad sea null.
     * Si una propiedad es null, significa que:
     * - No existe en el archivo YAML
     * - El nombre de la clave está mal escrito
     * - El parsing falló para esa línea
     */
    @Test
    void testConfigMapContainsExpectedValues() {
        log.info("\n" + SEPARATOR);
        log.info("🔍 TEST: testConfigMapContainsExpectedValues");
        log.info(SEPARATOR);

        assertNotNull(mode, "Mode debe existir en el ConfigMap");
        assertNotNull(description, "Description debe existir en el ConfigMap");
        assertNotNull(expectedEmployees, "Expected employees debe existir en el ConfigMap");
        assertNotNull(debug, "Debug debe existir en el ConfigMap");

        log.info("✓ mode: {}", mode);
        log.info("✓ description: {}", description);
        log.info("✓ expectedEmployees: {}", expectedEmployees);
        log.info("✓ debug: {}", debug);

        log.info("✅ Todos los valores esperados están en el ConfigMap");
        log.info(SEPARATOR + "\n");
    }

    /**
     * TEST: Valores específicos son correctos
     *
     * Test más estricto que valida valores exactos.
     * Útil para detectar cambios accidentales en el archivo YAML.
     *
     * Si este test falla después de un cambio intencional,
     * actualiza los valores esperados aquí.
     */
    @Test
    void testConfigMapValuesAreCorrect() {
        log.info("\n" + SEPARATOR);
        log.info("✔️ TEST: testConfigMapValuesAreCorrect");
        log.info(SEPARATOR);

        assertEquals("integration", mode);
        assertTrue(description.contains("desde un ConfigMap"));
        assertEquals(3, expectedEmployees);
        assertTrue(debug);

        log.info("✅ Todos los valores son correctos");
        log.info(SEPARATOR + "\n");
    }
}