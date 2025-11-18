package com.entelgy;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class DepartmentService {

    private static final Logger log = LoggerFactory.getLogger(DepartmentService.class);

    private static final List<Department> DEPARTMENTS = Arrays.asList(
            new Department("1", "Ingeniería", "1"),
            new Department("2", "Ventas", "1"),
            new Department("3", "Marketing", "2"),
            new Department("4", "I+D", "2")
    );

    @Autowired
    private EmployeeClient employeeClient;

    /**
     * Obtener todos los departamentos (sin circuit breaker)
     */
    public List<Department> getAllDepartments() {
        log.info("📋 Obteniendo todos los departamentos");
        return DEPARTMENTS;
    }

    /**
     * Obtener departamento por ID (CON circuit breaker)
     *
     * @CircuitBreaker:
     * - name: Identificador del circuit breaker
     * - fallbackMethod: Método que se ejecuta si el CB está OPEN o hay error
     */
    @CircuitBreaker(name = "employee-service", fallbackMethod = "getDepartmentFallback")
    public Department getDepartmentWithEmployees(String id) {
        log.info("🔍 Buscando departamento: {}", id);

        Department original = DEPARTMENTS.stream()
                .filter(d -> d.id.equals(id))
                .findFirst()
                .orElse(null);

        if (original != null) {
            log.info("📞 Llamando a Employee Service para obtener empleados del departamento {}", id);

            // ⚡ AQUÍ puede fallar si employee-service está caído
            List<Employee> employees = employeeClient.getEmployeesByDepartment(id);

            // ✅ Crear nueva instancia para evitar mutar la compartida
            Department dept = new Department(original.id, original.name);
            dept.employees = employees;

            log.info("✅ Se obtuvieron {} empleados", employees.size());
            return dept;
        }

        return null;
    }

    /**
     * FALLBACK: Se ejecuta cuando el Circuit Breaker está OPEN o hay error
     *
     * IMPORTANTE: La firma debe ser igual + Exception como último parámetro
     */
    private Department getDepartmentFallback(String id, Exception e) {
        log.warn("⚠️ FALLBACK activado para departamento {}", id);
        log.warn("⚠️ Razón: {}", e.getMessage());

        Department original = DEPARTMENTS.stream()
                .filter(d -> d.id.equals(id))
                .findFirst()
                .orElse(null);

        if (original != null) {
            // ✅ Crear nueva instancia en fallback también
            Department dept = new Department(original.id, original.name);
            dept.employees = Collections.emptyList();

            // ✨ Mensaje informativo según el tipo de error
            if (e.getMessage().contains("CircuitBreaker")) {
                dept.message = "⚠️ Servicio de empleados temporalmente no disponible (Circuit Breaker OPEN)";
            } else {
                dept.message = "⚠️ No se pudieron cargar los empleados en este momento";
            }

            log.info("📦 Devolviendo departamento {} en modo degradado", id);
            return dept;
        }

        return null;
    }

    /**
     * Obtener departamentos de una organización específica
     */
    public List<Department> getDepartmentsByOrganization(String organizationId) {
        log.info("📊 Obteniendo departamentos de la organización: {}", organizationId);

        List<Department> depts = DEPARTMENTS.stream()
                .filter(d -> organizationId.equals(d.getOrganizationId()))
                .collect(Collectors.toList());

        log.info("✅ Se obtuvieron {} departamentos", depts.size());
        return depts;
    }

}