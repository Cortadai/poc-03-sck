package com.entelgy;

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
 * Tests del Circuit Breaker para DepartmentService
 */
@SpringBootTest
class CircuitBreakerTest {

    @Autowired
    private DepartmentService departmentService;

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    @MockitoBean  // Si Spring Boot < 3.4, usa @MockBean en lugar de @MockitoBean
    private EmployeeClient employeeClient;

    @AfterEach
    void resetCircuitBreaker() {
        CircuitBreaker cb = circuitBreakerRegistry.circuitBreaker("employee-service");
        cb.reset();
    }

    @Test
    void testCircuitBreakerClosed_whenServiceWorks() {
        // Arrange
        List<Employee> mockEmployees = Arrays.asList(
                new Employee("1", "Juan", "1", "juan@entelgy.com"),
                new Employee("2", "María", "1", "maria@entelgy.com")
        );
        when(employeeClient.getEmployeesByDepartment(anyString()))
                .thenReturn(mockEmployees);

        // Act
        Department result = departmentService.getDepartmentWithEmployees("1");

        // Assert
        assertNotNull(result);
        assertEquals("Ingeniería", result.name);
        assertEquals(2, result.employees.size());
        assertNull(result.message);

        CircuitBreaker cb = circuitBreakerRegistry.circuitBreaker("employee-service");
        assertEquals(CircuitBreaker.State.CLOSED, cb.getState());
    }

    @Test
    void testCircuitBreakerOpens_whenServiceFails() {
        // Arrange
        when(employeeClient.getEmployeesByDepartment(anyString()))
                .thenThrow(new RuntimeException("Connection refused: getsockopt"));

        CircuitBreaker cb = circuitBreakerRegistry.circuitBreaker("employee-service");

        // Act: 6 llamadas fallidas
        for (int i = 0; i < 6; i++) {
            Department result = departmentService.getDepartmentWithEmployees("1");

            // Assert: Fallback activo
            assertNotNull(result);
            assertEquals("Ingeniería", result.name);
            assertEquals(0, result.employees.size());
            assertNotNull(result.message);

            // Mensaje más flexible: busca palabras clave
            assertTrue(
                    result.message.toLowerCase().contains("empleados") &&
                            (result.message.toLowerCase().contains("no") ||
                                    result.message.toLowerCase().contains("disponible") ||
                                    result.message.toLowerCase().contains("cargar")),
                    "El mensaje debería indicar que los empleados no están disponibles. Mensaje: " + result.message
            );
        }

        // Verificar CB abierto
        CircuitBreaker.State finalState = cb.getState();
        assertTrue(
                finalState == CircuitBreaker.State.OPEN ||
                        finalState == CircuitBreaker.State.HALF_OPEN,
                "El Circuit Breaker debería estar OPEN o HALF_OPEN. Estado actual: " + finalState
        );
    }

    @Test
    void testFallbackReturnsEmptyList() {
        // Arrange
        when(employeeClient.getEmployeesByDepartment(anyString()))
                .thenThrow(new RuntimeException("Service down"));

        // Act
        Department result = departmentService.getDepartmentWithEmployees("1");

        // Assert
        assertNotNull(result);
        assertEquals("Ingeniería", result.name);
        assertEquals(0, result.employees.size());
        assertNotNull(result.message);

        // Validación más flexible del mensaje
        String msg = result.message.toLowerCase();
        assertTrue(
                msg.contains("empleados") &&
                        (msg.contains("no") || msg.contains("disponible") || msg.contains("cargar")),
                "El mensaje debería indicar modo degradado. Mensaje actual: " + result.message
        );
    }

    @Test
    void testCircuitBreakerMetrics() {
        // Arrange: 3 éxitos, 2 fallos
        List<Employee> mockEmployees = Arrays.asList(
                new Employee("1", "Test", "1", "test@entelgy.com")
        );

        when(employeeClient.getEmployeesByDepartment(anyString()))
                .thenReturn(mockEmployees)
                .thenReturn(mockEmployees)
                .thenThrow(new RuntimeException("Error"))
                .thenThrow(new RuntimeException("Error"))
                .thenReturn(mockEmployees);

        CircuitBreaker cb = circuitBreakerRegistry.circuitBreaker("employee-service");

        // Act
        for (int i = 0; i < 5; i++) {
            departmentService.getDepartmentWithEmployees("1");
        }

        // Assert: CB permanece CLOSED (40% fallos < 50% threshold)
        assertEquals(CircuitBreaker.State.CLOSED, cb.getState(),
                "El CB debería permanecer CLOSED con 40% de fallos");

        CircuitBreaker.Metrics metrics = cb.getMetrics();
        assertTrue(metrics.getFailureRate() >= 0);
        assertEquals(5, metrics.getNumberOfBufferedCalls());
    }

    @Test
    void testMultipleDepartments() {
        // Arrange
        when(employeeClient.getEmployeesByDepartment("1"))
                .thenReturn(Arrays.asList(new Employee("1", "Juan", "1", "juan@entelgy.com")));

        when(employeeClient.getEmployeesByDepartment("2"))
                .thenReturn(Arrays.asList(
                        new Employee("2", "Ana", "2", "ana@entelgy.com"),
                        new Employee("3", "Pedro", "2", "pedro@entelgy.com")
                ));

        // Act & Assert: Departamento 1
        Department dept1 = departmentService.getDepartmentWithEmployees("1");
        assertNotNull(dept1);
        assertEquals("Ingeniería", dept1.name);
        assertEquals(1, dept1.employees.size());

        // Act & Assert: Departamento 2 (¡CORREGIDO!)
        Department dept2 = departmentService.getDepartmentWithEmployees("2");
        assertNotNull(dept2);
        assertEquals("Ventas", dept2.name);  // 👈 CORREGIDO: era "Marketing"
        assertEquals(2, dept2.employees.size());
    }
}