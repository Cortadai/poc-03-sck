package com.cortadai;

import com.cortadai.department.DepartmentServiceApplication;
import com.cortadai.department.client.EmployeeClient;
import com.cortadai.department.model.Department;
import com.cortadai.department.model.Employee;
import com.cortadai.department.service.DepartmentService;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * 🔒 TEST DEL CIRCUIT BREAKER - Validación del patrón de resiliencia
 *
 * Este test valida el comportamiento del Circuit Breaker en DepartmentService
 * cuando el servicio de empleados falla. Es fundamental entender los estados
 * del Circuit Breaker para diseñar sistemas resilientes.
 *
 * ESTADOS DEL CIRCUIT BREAKER:
 *
 * 1. CLOSED (Normal):
 *    - Las llamadas pasan al servicio remoto
 *    - Se registran éxitos y fallos
 *    - Es el estado inicial y deseado
 *
 * 2. OPEN (Circuito abierto):
 *    - Las llamadas van directo al fallback
 *    - NO se intenta llamar al servicio remoto
 *    - Protege al sistema de llamadas que fallarán
 *    - Se activa cuando failureRate > threshold (50%)
 *
 * 3. HALF_OPEN (Probando recuperación):
 *    - Permite algunas llamadas de prueba al servicio
 *    - Si tienen éxito → vuelve a CLOSED
 *    - Si fallan → vuelve a OPEN
 *    - Se entra automáticamente tras waitDurationInOpenState (5s)
 *
 * CONFIGURACIÓN TESTEADA (de application.yml):
 *   resilience4j.circuitbreaker.instances.employee-service:
 *     slidingWindowSize: 10          → Ventana de 10 llamadas
 *     failureRateThreshold: 50       → Abre si >50% fallan
 *     waitDurationInOpenState: 5s    → Espera 5s antes de HALF_OPEN
 *     permittedNumberOfCallsInHalfOpenState: 3  → 3 llamadas de prueba
 *
 * PATRÓN DE TESTING CON MOCKITO:
 *
 * @MockitoBean reemplaza el EmployeeClient real por un mock.
 * Esto permite simular:
 * - Respuestas exitosas (when...thenReturn)
 * - Excepciones (when...thenThrow)
 * - Comportamiento secuencial (múltiples thenReturn/thenThrow)
 *
 * IMPORTANTE: @AfterEach resetea el CB entre tests para evitar
 * contaminación de estado entre tests.
 *
 * @see DepartmentService - Implementa el Circuit Breaker
 * @see io.github.resilience4j.circuitbreaker.CircuitBreaker
 */
@SpringBootTest(classes = DepartmentServiceApplication.class)
class CircuitBreakerTest {

    /** Servicio bajo test que contiene la lógica del Circuit Breaker */
    @Autowired
    private DepartmentService departmentService;

    /**
     * Registro central de todos los Circuit Breakers de la aplicación.
     * Permite acceder al CB por nombre y consultar su estado/métricas.
     */
    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    /**
     * Mock del cliente Feign que llama a employee-service.
     *
     * @MockitoBean (Spring Boot 3.4+) reemplaza el bean real en el contexto.
     * Para versiones anteriores usar @MockBean.
     *
     * Con esto podemos simular respuestas y errores del servicio de empleados
     * sin necesidad de que esté corriendo realmente.
     */
    @MockitoBean
    private EmployeeClient employeeClient;

    /**
     * Resetea el Circuit Breaker después de cada test.
     *
     * IMPORTANTE: Sin esto, los tests se contaminarían entre sí.
     * El CB mantiene estado (contadores, estado actual) que afectaría
     * los tests siguientes.
     *
     * reset() pone el CB en estado CLOSED con contadores en 0.
     */
    @AfterEach
    void resetCircuitBreaker() {
        CircuitBreaker cb = circuitBreakerRegistry.circuitBreaker("employee-service");
        cb.reset();
    }

    /**
     * TEST: CB permanece CLOSED cuando el servicio funciona correctamente
     *
     * ESCENARIO: Caso feliz donde todo funciona.
     * El CB debe permanecer en CLOSED y los empleados deben llegar.
     *
     * PATRÓN AAA (Arrange-Act-Assert):
     * - Arrange: Configurar el mock para retornar empleados
     * - Act: Llamar al servicio
     * - Assert: Verificar resultado y estado del CB
     *
     * VALIDACIONES:
     * - El departamento tiene sus empleados
     * - No hay mensaje de error (message es null)
     * - El CB sigue en CLOSED
     */
    @Test
    void testCircuitBreakerClosed_whenServiceWorks() {
        // Arrange: Configurar respuesta exitosa del mock
        List<Employee> mockEmployees = Arrays.asList(
                new Employee("1", "Juan", "1", "juan@cortadai.com"),
                new Employee("2", "María", "1", "maria@cortadai.com")
        );
        when(employeeClient.getEmployeesByDepartment(anyString()))
                .thenReturn(mockEmployees);

        // Act: Llamar al servicio
        Department result = departmentService.getDepartmentWithEmployees("1");

        // Assert: Verificar respuesta completa
        assertNotNull(result);
        assertEquals("Ingeniería", result.name);
        assertEquals(2, result.employees.size());
        assertNull(result.message);  // Sin mensaje = sin degradación

        // Verificar que el CB permanece cerrado
        CircuitBreaker cb = circuitBreakerRegistry.circuitBreaker("employee-service");
        assertEquals(CircuitBreaker.State.CLOSED, cb.getState());
    }

    /**
     * TEST: CB se ABRE cuando el servicio falla repetidamente
     *
     * ESCENARIO: El servicio de empleados está caído.
     * Después de varios fallos, el CB debe abrirse para proteger el sistema.
     *
     * CONFIGURACIÓN EN JUEGO:
     * - slidingWindowSize: 10 → Necesita 10 llamadas para calcular %
     * - failureRateThreshold: 50 → Abre si >50% fallan
     *
     * ¿POR QUÉ 6 LLAMADAS?
     * Con 6 fallos de 6 intentos = 100% de fallos > 50% threshold
     * El CB debería abrirse para proteger el sistema.
     *
     * COMPORTAMIENTO ESPERADO:
     * - Cada llamada usa el fallback (lista vacía de empleados)
     * - El mensaje indica que el servicio no está disponible
     * - Al final, el CB está OPEN o HALF_OPEN
     */
    @Test
    void testCircuitBreakerOpens_whenServiceFails() {
        // Arrange: Configurar el mock para que siempre falle
        when(employeeClient.getEmployeesByDepartment(anyString()))
                .thenThrow(new RuntimeException("Connection refused: getsockopt"));

        CircuitBreaker cb = circuitBreakerRegistry.circuitBreaker("employee-service");

        // Act: 6 llamadas que fallarán
        for (int i = 0; i < 6; i++) {
            Department result = departmentService.getDepartmentWithEmployees("1");

            // Assert: Verificar que el fallback se activó
            assertNotNull(result);
            assertEquals("Ingeniería", result.name);
            assertEquals(0, result.employees.size());  // Sin empleados (fallback)
            assertNotNull(result.message);  // Hay mensaje de degradación

            // Validación flexible del mensaje de error
            assertTrue(
                    result.message.toLowerCase().contains("empleados") &&
                            (result.message.toLowerCase().contains("no") ||
                                    result.message.toLowerCase().contains("disponible") ||
                                    result.message.toLowerCase().contains("cargar")),
                    "El mensaje debería indicar que los empleados no están disponibles. Mensaje: " + result.message
            );
        }

        // Assert: Verificar que el CB se abrió
        CircuitBreaker.State finalState = cb.getState();
        assertTrue(
                finalState == CircuitBreaker.State.OPEN ||
                        finalState == CircuitBreaker.State.HALF_OPEN,
                "El Circuit Breaker debería estar OPEN o HALF_OPEN. Estado actual: " + finalState
        );
    }

    /**
     * TEST: El fallback retorna una lista vacía de empleados
     *
     * ESCENARIO: Una sola llamada que falla.
     * Verifica que el fallback se ejecuta correctamente.
     *
     * FALLBACK EN DepartmentService:
     * Cuando employee-service falla, el método fallback retorna:
     * - Lista vacía de empleados
     * - Mensaje explicativo para el cliente
     *
     * DEGRADACIÓN ELEGANTE:
     * El usuario recibe el departamento (que es local) pero sin empleados.
     * Esto es mejor que un error 500 que rompe toda la respuesta.
     */
    @Test
    void testFallbackReturnsEmptyList() {
        // Arrange: Configurar error en el mock
        when(employeeClient.getEmployeesByDepartment(anyString()))
                .thenThrow(new RuntimeException("Service down"));

        // Act: Llamar al servicio
        Department result = departmentService.getDepartmentWithEmployees("1");

        // Assert: Verificar degradación elegante
        assertNotNull(result);
        assertEquals("Ingeniería", result.name);  // Datos locales OK
        assertEquals(0, result.employees.size()); // Sin empleados (fallback)
        assertNotNull(result.message);  // Mensaje explicativo

        // Validación flexible del mensaje
        String msg = result.message.toLowerCase();
        assertTrue(
                msg.contains("empleados") &&
                        (msg.contains("no") || msg.contains("disponible") || msg.contains("cargar")),
                "El mensaje debería indicar modo degradado. Mensaje actual: " + result.message
        );
    }

    /**
     * TEST: Las métricas del CB se calculan correctamente
     *
     * ESCENARIO: 3 éxitos + 2 fallos = 40% de fallos
     * Como 40% < 50% (threshold), el CB permanece CLOSED.
     *
     * MÉTRICAS DEL CIRCUIT BREAKER:
     * - failureRate: Porcentaje de llamadas fallidas
     * - numberOfBufferedCalls: Llamadas en la ventana deslizante
     * - numberOfSuccessfulCalls: Llamadas exitosas
     * - numberOfFailedCalls: Llamadas fallidas
     *
     * COMPORTAMIENTO SECUENCIAL DE MOCKITO:
     * when().thenReturn().thenReturn().thenThrow()...
     * Define respuestas diferentes para llamadas sucesivas.
     * Llamada 1 → primer thenReturn
     * Llamada 2 → segundo thenReturn
     * Llamada 3 → primer thenThrow
     * etc.
     *
     * IMPORTANCIA DE ESTE TEST:
     * Valida que el CB no se abre prematuramente.
     * Un CB que se abre muy fácil degradaría el servicio innecesariamente.
     */
    @Test
    void testCircuitBreakerMetrics() {
        // Arrange: Secuencia de 3 éxitos y 2 fallos
        List<Employee> mockEmployees = Arrays.asList(
                new Employee("1", "Test", "1", "test@cortadai.com")
        );

        when(employeeClient.getEmployeesByDepartment(anyString()))
                .thenReturn(mockEmployees)   // Llamada 1: éxito
                .thenReturn(mockEmployees)   // Llamada 2: éxito
                .thenThrow(new RuntimeException("Error"))  // Llamada 3: fallo
                .thenThrow(new RuntimeException("Error"))  // Llamada 4: fallo
                .thenReturn(mockEmployees);  // Llamada 5: éxito

        CircuitBreaker cb = circuitBreakerRegistry.circuitBreaker("employee-service");

        // Act: Ejecutar las 5 llamadas
        for (int i = 0; i < 5; i++) {
            departmentService.getDepartmentWithEmployees("1");
        }

        // Assert: CB permanece CLOSED (40% fallos < 50% threshold)
        assertEquals(CircuitBreaker.State.CLOSED, cb.getState(),
                "El CB debería permanecer CLOSED con 40% de fallos");

        // Verificar métricas
        CircuitBreaker.Metrics metrics = cb.getMetrics();
        assertTrue(metrics.getFailureRate() >= 0);
        assertEquals(5, metrics.getNumberOfBufferedCalls());
    }

    /**
     * TEST: Múltiples departamentos con diferentes empleados
     *
     * ESCENARIO: Dos departamentos distintos, cada uno con sus empleados.
     * Verifica que el mock puede distinguir entre llamadas con parámetros diferentes.
     *
     * MOCKITO CON PARÁMETROS ESPECÍFICOS:
     * when(client.method("1")).thenReturn(resultado1)
     * when(client.method("2")).thenReturn(resultado2)
     *
     * A diferencia de anyString(), esto configura respuestas
     * específicas para cada valor del parámetro.
     *
     * DATOS DE PRUEBA:
     * - Departamento 1 (Ingeniería): 1 empleado (Juan)
     * - Departamento 2 (Ventas): 2 empleados (Ana, Pedro)
     */
    @Test
    void testMultipleDepartments() {
        // Arrange: Configurar respuestas específicas por departamento
        when(employeeClient.getEmployeesByDepartment("1"))
                .thenReturn(Arrays.asList(new Employee("1", "Juan", "1", "juan@cortadai.com")));

        when(employeeClient.getEmployeesByDepartment("2"))
                .thenReturn(Arrays.asList(
                        new Employee("2", "Ana", "2", "ana@cortadai.com"),
                        new Employee("3", "Pedro", "2", "pedro@cortadai.com")
                ));

        // Act & Assert: Departamento 1 (Ingeniería)
        Department dept1 = departmentService.getDepartmentWithEmployees("1");
        assertNotNull(dept1);
        assertEquals("Ingeniería", dept1.name);
        assertEquals(1, dept1.employees.size());

        // Act & Assert: Departamento 2 (Ventas)
        Department dept2 = departmentService.getDepartmentWithEmployees("2");
        assertNotNull(dept2);
        assertEquals("Ventas", dept2.name);
        assertEquals(2, dept2.employees.size());
    }
}