package com.entelgy;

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

@RestController
@Tag(name = "Employee", description = "API de gestión de empleados")
public class EmployeeController {

    private static final Logger log = LoggerFactory.getLogger(EmployeeController.class);

    private final EmployeeMetrics metrics;  // ← Inyecta las métricas

    // Datos hardcodeados para el ejemplo (en realidad sería DB)
    private static final List<Employee> EMPLOYEES = Arrays.asList(
            new Employee("1", "Juan García", "1", "juan@example.com"),
            new Employee("2", "María López", "1", "maria@example.com"),
            new Employee("3", "Carlos Rodríguez", "2", "carlos@example.com"),
            new Employee("4", "Laura Castillo", "3", "laura@example.com"),
            new Employee("5", "Sergio Escalera", "3", "sergio@example.com"),
            new Employee("6", "Lucas Faro", "4", "lucas@example.com")
    );

    public EmployeeController(EmployeeMetrics metrics) {
        this.metrics = metrics;
    }

    @Operation(summary = "Obtener todos los empleados", description = "Devuelve la lista completa de empleados")
    @GetMapping("/employees")
    public List<Employee> getAllEmployees() {
        log.info("📋 Obteniendo todos los empleados");

        try {
            List<Employee> employees = EMPLOYEES;

            // Registrar en métricas
            for (Employee emp : employees) {
                metrics.recordEmployeeFetched();  // ← Cuenta cada empleado
            }

            log.info("✓ Se obtuvieron {} empleados", employees.size());
            return employees;

        } catch (Exception e) {
            metrics.recordError();  // ← Cuenta el error
            log.error("✗ Error obteniendo empleados", e);
            throw e;
        }

    }

    @Operation(summary = "Obtener empleados por departamento", description = "Devuelve los empleados de un departamento específico")
    @GetMapping("/employees/department/{departmentId}")
    public List<Employee> getEmployeesByDepartment(@PathVariable("departmentId") String departmentId) {
        log.info("📊 Obteniendo empleados del departamento: {}", departmentId);

        try {
            metrics.recordDepartmentSearch();  // ← Cuenta búsqueda
            List<Employee> employees = EMPLOYEES.stream()
                    .filter(e -> e.getDepartmentId().equals(departmentId)).collect(Collectors.toList());
            log.info("✓ Se obtuvieron {} empleados", employees.size());
            return employees;

        } catch (Exception e) {
            metrics.recordError();  // ← Cuenta el error
            log.error("✗ Error obteniendo empleados por departamento", e);
            throw e;
        }
    }
}