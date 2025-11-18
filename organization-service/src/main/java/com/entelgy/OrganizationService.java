package com.entelgy;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

@Service
public class OrganizationService {

    private static final Logger log = LoggerFactory.getLogger(OrganizationService.class);

    // Datos de ejemplo (en producción vendría de BD)
    private static final List<Organization> ORGANIZATIONS = Arrays.asList(
            new Organization("1", "Acme Corporation", "123 Main St, New York"),
            new Organization("2", "SupraTech Industries", "456 Tech Ave, San Francisco")
    );

    @Autowired
    private DepartmentClient departmentClient;

    @Autowired
    private EmployeeClient employeeClient;

    /**
     * Obtener todas las organizaciones (sin departments)
     */
    public List<Organization> getAllOrganizations() {
        log.info("📋 Obteniendo todas las organizaciones");
        return ORGANIZATIONS;
    }

    /**
     * Obtener organización por ID CON sus departamentos
     * Usa Circuit Breaker por si department-service falla
     */
    @CircuitBreaker(name = "department-service", fallbackMethod = "getOrganizationFallback")
    public Organization getOrganizationWithDepartments(String id) {
        log.info("🔍 Buscando organización: {}", id);

        Organization original = ORGANIZATIONS.stream()
                .filter(o -> o.getId().equals(id))
                .findFirst()
                .orElse(null);

        if (original != null) {
            log.info("📞 Llamando a Department Service");

            // ⚡ Protegido por CB #1
            List<Department> departments = departmentClient.getDepartmentsByOrganization(id);

            // Cargar empleados para cada departamento
            for (Department dept : departments) {
                // ⚡ Protegido por CB #2
                loadEmployeesForDepartment(dept);
            }

            Organization org = new Organization(original.getId(), original.getName(), original.getAddress());
            org.setDepartments(departments);

            log.info("✅ Se obtuvieron {} departamentos", departments.size());
            return org;
        }

        return null;
    }


    @CircuitBreaker(name = "employee-service", fallbackMethod = "loadEmployeesFallback")
    private void loadEmployeesForDepartment(Department dept) {
        log.info("📞 Llamando a Employee Service para departamento {}", dept.getId());
        List<Employee> employees = employeeClient.getEmployeesByDepartment(dept.getId());
        dept.setEmployees(employees);
        log.info("✅ Se cargaron {} empleados", employees.size());
    }


    // Fallback para Employee Service
    private void loadEmployeesFallback(Department dept, Exception e) {
        log.warn("⚠️ FALLBACK: No se pudieron cargar empleados para dept {}: {}",
                dept.getId(), e.getMessage());
        dept.setEmployees(Collections.emptyList());

        // ✨ AÑADIR MENSAJE
        if (e.getMessage().contains("CircuitBreaker")) {
            dept.setMessage("⚠️ Servicio de empleados temporalmente no disponible (Circuit Breaker OPEN)");
        } else {
            dept.setMessage("⚠️ No se pudieron cargar los empleados en este momento");
        }
    }

    // Fallback para Department Service
    private Organization getOrganizationFallback(String id, Exception e) {
        log.warn("⚠️ FALLBACK activado para organización {}", id);
        log.warn("⚠️ Razón: {}", e.getMessage());

        Organization original = ORGANIZATIONS.stream()
                .filter(o -> o.getId().equals(id))
                .findFirst()
                .orElse(null);

        if (original != null) {
            Organization org = new Organization(original.getId(), original.getName(), original.getAddress());
            org.setDepartments(Collections.emptyList());
            org.setMessage("⚠️ Servicio de departamentos temporalmente no disponible");

            log.info("📦 Devolviendo organización {} en modo degradado", id);
            return org;
        }

        return null;
    }
}