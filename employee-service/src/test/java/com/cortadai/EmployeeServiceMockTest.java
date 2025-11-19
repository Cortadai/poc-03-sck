package com.cortadai;

import com.cortadai.employee.EmployeeServiceApplication;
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
 * 🧪 TEST CON KUBERNETES MOCK - Sin cluster real necesario
 *
 * Este test utiliza @EnableKubernetesMockClient de Fabric8 para simular
 * un servidor API de Kubernetes en memoria. Es la forma más rápida de
 * testear código que interactúa con Kubernetes.
 *
 * VENTAJAS DE MOCK VS CLUSTER REAL:
 * - ⚡ Velocidad: Tests en segundos, no minutos
 * - 🔒 Aislamiento: No afecta otros tests ni ambientes
 * - 🎯 Control total: Puedes simular cualquier escenario
 * - 💻 Sin dependencias: No necesita Docker ni k3s
 *
 * CUÁNDO USAR ESTE ENFOQUE:
 * - Tests unitarios de integración con K8s
 * - CI/CD donde Docker no está disponible
 * - Desarrollo local rápido
 *
 * CUÁNDO USAR K3S REAL (ver EmployeeServiceK3sTest):
 * - Validar comportamiento real del cluster
 * - Tests de aceptación antes de producción
 * - Probar networking y DNS de Kubernetes
 *
 * ANOTACIONES CLAVE:
 *
 * @EnableKubernetesMockClient(crud = true):
 * - Levanta un servidor mock del API de Kubernetes
 * - crud=true permite operaciones Create/Read/Update/Delete
 * - Inyecta automáticamente KubernetesClient apuntando al mock
 *
 * @SpringBootTest con propiedades inline:
 * - spring.main.cloud-platform=KUBERNETES → Activa modo K8s
 * - spring.config.import=kubernetes: → Lee ConfigMaps como properties
 * - spring.cloud.kubernetes.discovery.enabled=false → No busca servicios
 *
 * FLUJO DEL TEST:
 * 1. Fabric8 levanta servidor mock en memoria
 * 2. @BeforeEach crea ConfigMap en el mock
 * 3. Spring Boot lee el ConfigMap como configuración
 * 4. MockMvc envía requests al controlador
 * 5. Se validan respuestas JSON
 *
 * NO REQUIERE application-test.yml porque toda la configuración
 * está en las propiedades del @SpringBootTest.
 */
@SpringBootTest(
        classes = EmployeeServiceApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "server.port=0",
                "spring.application.name=employee",
                "spring.main.cloud-platform=KUBERNETES",
                "spring.config.import=kubernetes:",
                "spring.cloud.kubernetes.client.namespace=default",
                "spring.cloud.kubernetes.config.enabled=true",
                "spring.cloud.kubernetes.config.namespace=default",
                "spring.cloud.kubernetes.discovery.enabled=false",
                "logging.level.root=WARN",
                "logging.level.com.cortadai=INFO"
        }
)
@EnableKubernetesMockClient(crud = true)
@AutoConfigureMockMvc
public class EmployeeServiceMockTest {

    private static final Logger log = LoggerFactory.getLogger(EmployeeServiceMockTest.class);
    private static final String SEPARATOR = "=".repeat(70);

    /**
     * Cliente Kubernetes inyectado por @EnableKubernetesMockClient.
     * Apunta al servidor mock en memoria, no a un cluster real.
     * Permite crear ConfigMaps, Services, Pods, etc. para el test.
     */
    @Autowired
    private KubernetesClient client;

    /**
     * MockMvc para enviar requests HTTP al controlador sin levantar servidor.
     * Más rápido que TestRestTemplate porque no usa red real.
     */
    @Autowired
    private MockMvc mockMvc;

    /**
     * Configuración que se ejecuta ANTES de cada test.
     *
     * ¿Por qué @BeforeEach y no @BeforeAll?
     * - Cada test debe empezar con estado limpio
     * - El mock se reinicia entre tests
     * - Garantiza aislamiento entre tests
     *
     * CONFIGMAP CREADO:
     * El ConfigMap 'employee' simula el que existiría en producción.
     * Spring Cloud Kubernetes lo lee como si fuera application.yml externo.
     */
    @BeforeEach
    void setup() {
        log.info("\n" + SEPARATOR);
        log.info("🔧 SETUP: Inicializando test");
        log.info(SEPARATOR);

        ConfigMap configMap = new ConfigMapBuilder()
                .withNewMetadata()
                .withName("employee")
                .withNamespace("default")
                .endMetadata()
                .addToData("application.yml", "app:\n  name: Employee Service\n  version: 1.0.0\n")
                .build();

        try {
            client.configMaps().inNamespace("default").create(configMap);
            log.info("✓ ConfigMap 'employee' creado exitosamente en namespace: default");
        } catch (Exception e) {
            log.error("✗ Error creando ConfigMap", e);
            throw e;
        }

        log.info(SEPARATOR + "\n");
    }

    /**
     * TEST: Obtener todos los empleados
     *
     * Valida que el endpoint GET /employees:
     * - Responde con HTTP 200 OK
     * - Retorna una lista con el empleado esperado
     * - El primer empleado tiene id="1" y name="Juan García"
     *
     * ASSERTIONS USADAS:
     * - status().isOk() → HTTP 200
     * - jsonPath("$[0].id") → Accede al primer elemento del array JSON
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
        log.info("✓ Response contiene {} empleados", result.getResponse().getContentAsString().split(",").length);
        log.info("✓ Test PASÓ: Se obtuvieron todos los empleados correctamente");
        log.info(SEPARATOR + "\n");
    }

    /**
     * TEST: Filtrar empleados por departamento
     *
     * Valida el endpoint GET /employees/department/{id}:
     * - Responde con HTTP 200 OK
     * - Retorna exactamente 2 empleados del departamento 1
     *
     * Este endpoint es usado por DepartmentService vía Feign.
     * Es importante que funcione correctamente para la agregación de datos.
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
        log.info("✓ Encontrados 2 empleados en el departamento");
        log.info("✓ Test PASÓ: Filtrado por departamento funcionando correctamente");
        log.info(SEPARATOR + "\n");
    }

    /**
     * TEST: Verificar cantidad total de empleados
     *
     * Valida que la base de datos (hardcodeada) contiene exactamente 3 empleados.
     * Este es un test de sanidad para asegurar consistencia de datos.
     *
     * jsonPath("$.length()").value(3) verifica el tamaño del array JSON.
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