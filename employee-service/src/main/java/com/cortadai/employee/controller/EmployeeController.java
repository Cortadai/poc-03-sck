package com.cortadai.employee.controller;

import com.cortadai.employee.metrics.EmployeeMetrics;
import com.cortadai.employee.model.Employee;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 🎮 Controlador REST para operaciones de Empleados
 *
 * Este controlador expone los endpoints HTTP para gestionar empleados.
 * Es el punto de entrada para las peticiones REST del employee-service.
 *
 * ENDPOINTS DISPONIBLES:
 * - GET /employees                          → Todos los empleados
 * - GET /employees/department/{departmentId} → Empleados por departamento
 *
 * CARACTERÍSTICAS:
 * - Métricas Micrometer: Cada operación registra contadores y timers
 * - Documentación OpenAPI: Anotaciones @Operation para Swagger UI
 * - Logging estructurado: Logs con traceId/spanId para trazabilidad
 *
 * CONSUMIDORES:
 * Este controlador es llamado por:
 * - Gateway: Enruta peticiones externas /employees/**
 * - DepartmentService: Obtiene empleados por departamento vía Feign
 * - OrganizationService: Obtiene empleados directamente vía Feign
 *
 * NOTA SOBRE DATOS:
 * Los empleados están hardcodeados como ejemplo.
 * En producción, usarías un Repository conectado a base de datos.
 *
 * @see EmployeeMetrics - Sistema de métricas personalizadas
 */
@RestController
@Tag(name = "Employee", description = "API de gestión de empleados")
public class EmployeeController {

    private static final Logger log = LoggerFactory.getLogger(EmployeeController.class);

    /**
     * Sistema de métricas personalizadas.
     * Se inyecta por constructor (mejor práctica que @Autowired en campos).
     */
    private final EmployeeMetrics metrics;

    /**
     * Datos de ejemplo de empleados.
     * El campo departmentId establece la relación con departamentos.
     * Ejemplo: "1" y "2" pertenecen al departamento "1" (Ingeniería)
     */
    private static final List<Employee> EMPLOYEES = Arrays.asList(
            new Employee("1", "Juan García", "1", "juan@example.com"),
            new Employee("2", "María López", "1", "maria@example.com"),
            new Employee("3", "Carlos Rodríguez", "2", "carlos@example.com"),
            new Employee("4", "Laura Castillo", "3", "laura@example.com"),
            new Employee("5", "Sergio Escalera", "3", "sergio@example.com"),
            new Employee("6", "Lucas Faro", "4", "lucas@example.com")
    );

    /**
     * Constructor con inyección de dependencias.
     * Es preferible a @Autowired porque:
     * - Facilita testing (puedes pasar mocks)
     * - Hace explícitas las dependencias
     * - Permite campos finales (inmutabilidad)
     */
    public EmployeeController(EmployeeMetrics metrics) {
        this.metrics = metrics;
    }

    /**
     * Obtiene todos los empleados del sistema.
     *
     * MÉTRICAS REGISTRADAS:
     * - employees.fetched.total: Incrementa por cada empleado devuelto
     * - employees.errors.total: Incrementa si hay error
     *
     * ACCESO:
     * - Directo: GET http://localhost:8081/employees
     * - Vía Gateway: GET http://localhost:8080/employees
     *
     * SWAGGER: Accede a http://localhost:8081/swagger-ui.html para probar
     *
     * @return Lista completa de empleados
     */
    @Operation(summary = "Obtener todos los empleados", description = "Devuelve la lista completa de empleados")
    @GetMapping("/employees")
    public List<Employee> getAllEmployees() {
        log.info("📋 Obteniendo todos los empleados");

        try {
            List<Employee> employees = EMPLOYEES;

            // Registrar métrica por cada empleado devuelto
            // Útil para monitorear volumen de datos transferidos
            for (Employee emp : employees) {
                metrics.recordEmployeeFetched();
            }

            log.info("✓ Se obtuvieron {} empleados", employees.size());
            return employees;

        } catch (Exception e) {
            // Registrar error en métricas para alertas/dashboards
            metrics.recordError();
            log.error("✗ Error obteniendo empleados", e);
            throw e;
        }
    }

    /**
     * Obtiene empleados filtrados por departamento.
     *
     * ENDPOINT MÁS USADO: Este método es el principal consumido por otros servicios:
     * - DepartmentService lo usa para cargar empleados de un departamento
     * - OrganizationService lo usa directamente para poblar departamentos
     *
     * MÉTRICAS REGISTRADAS:
     * - employees.search.department: Contador de búsquedas por departamento
     * - employees.errors.total: Incrementa si hay error
     *
     * NOTA: Puede devolver lista vacía si el departamento no tiene empleados
     * o si el departmentId no existe. Esto NO es un error.
     *
     * @param departmentId ID del departamento a filtrar
     * @return Lista de empleados del departamento (puede estar vacía)
     */
    @Operation(summary = "Obtener empleados por departamento", description = "Devuelve los empleados de un departamento específico")
    @GetMapping("/employees/department/{departmentId}")
    public List<Employee> getEmployeesByDepartment(@PathVariable("departmentId") String departmentId) {
        log.info("📊 Obteniendo empleados del departamento: {}", departmentId);

        try {
            // Registrar métrica de búsqueda por departamento
            metrics.recordDepartmentSearch();

            // Filtrar empleados por departmentId
            List<Employee> employees = EMPLOYEES.stream()
                    .filter(e -> e.getDepartmentId().equals(departmentId))
                    .collect(Collectors.toList());

            log.info("✓ Se obtuvieron {} empleados", employees.size());
            return employees;

        } catch (Exception e) {
            metrics.recordError();
            log.error("✗ Error obteniendo empleados por departamento", e);
            throw e;
        }
    }
}
