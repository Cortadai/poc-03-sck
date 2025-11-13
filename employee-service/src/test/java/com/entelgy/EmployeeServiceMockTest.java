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
 * NO REQUIERE application-test.yml
 * Completa configuracion con las propiedades del @SpringBootTest
 */
@SpringBootTest(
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
                "logging.level.com.entelgy=INFO"
        }
)
@EnableKubernetesMockClient(crud = true)
@AutoConfigureMockMvc
public class EmployeeServiceMockTest {

    private static final Logger log = LoggerFactory.getLogger(EmployeeServiceMockTest.class);
    private static final String SEPARATOR = "=".repeat(70);

    @Autowired
    private KubernetesClient client;

    @Autowired
    private MockMvc mockMvc;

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