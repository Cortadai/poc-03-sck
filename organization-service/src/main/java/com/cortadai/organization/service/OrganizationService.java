package com.cortadai.organization.service;

import com.cortadai.organization.client.DepartmentClient;
import com.cortadai.organization.client.EmployeeClient;
import com.cortadai.organization.model.Department;
import com.cortadai.organization.model.Employee;
import com.cortadai.organization.model.Organization;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 🏛️ Servicio de lógica de negocio para Organizaciones
 *
 * Este es el servicio más complejo de la arquitectura porque:
 * 1. Agrega datos de MÚLTIPLES servicios externos (department + employee)
 * 2. Implementa Circuit Breakers EN CASCADA (uno por cada servicio)
 * 3. Maneja degradación elegante a múltiples niveles
 *
 * ARQUITECTURA DE LLAMADAS:
 *
 *   OrganizationService
 *         │
 *         ├─► DepartmentClient ──► department-service
 *         │   (CB: department-service)
 *         │
 *         └─► EmployeeClient ──► employee-service
 *             (CB: employee-service)
 *
 * ESCENARIOS DE FALLBACK:
 *
 * 1. department-service DOWN:
 *    → getOrganizationFallback() devuelve organización sin departamentos
 *    → Mensaje: "Servicio de departamentos no disponible"
 *
 * 2. employee-service DOWN:
 *    → loadEmployeesFallback() devuelve departamento sin empleados
 *    → Mensaje: "Servicio de empleados no disponible"
 *    → Los departamentos sí se muestran
 *
 * 3. Ambos DOWN:
 *    → El CB de department se activa primero
 *    → Solo se muestra la organización básica
 *
 * DATOS DE EJEMPLO:
 * Las organizaciones están hardcodeadas para el ejemplo.
 * En producción vendrían de una base de datos.
 *
 * @see DepartmentClient
 * @see EmployeeClient
 */
@Service
public class OrganizationService {

    private static final Logger log = LoggerFactory.getLogger(OrganizationService.class);

    /**
     * Datos de ejemplo de organizaciones.
     * En producción esto vendría de una base de datos.
     */
    private static final List<Organization> ORGANIZATIONS = Arrays.asList(
            new Organization("1", "Acme Corporation", "123 Main St, New York"),
            new Organization("2", "SupraTech Industries", "456 Tech Ave, San Francisco")
    );

    /** Cliente Feign para obtener departamentos */
    @Autowired
    private DepartmentClient departmentClient;

    /** Cliente Feign para obtener empleados directamente */
    @Autowired
    private EmployeeClient employeeClient;

    /**
     * Obtiene todas las organizaciones sin cargar departamentos.
     *
     * Operación local que no requiere Circuit Breaker.
     *
     * @return Lista de organizaciones básicas (sin departamentos ni empleados)
     */
    public List<Organization> getAllOrganizations() {
        log.info("📋 Obteniendo todas las organizaciones");
        return ORGANIZATIONS;
    }

    /**
     * Obtiene una organización completa con departamentos y empleados.
     *
     * CIRCUIT BREAKER #1: Protege la llamada a department-service
     * Si falla → getOrganizationFallback() devuelve org sin departamentos
     *
     * FLUJO DE EJECUCIÓN:
     * 1. Buscar organización en datos locales
     * 2. Llamar a department-service para obtener departamentos (protegido por CB #1)
     * 3. Para cada departamento, cargar empleados (protegido por CB #2)
     * 4. Ensamblar y devolver organización completa
     *
     * ESCENARIOS:
     * - Todo OK: Organización completa con departamentos y empleados
     * - Department DOWN: Organización sin departamentos (mensaje de error)
     * - Employee DOWN: Organización con departamentos vacíos de empleados
     *
     * @param id ID de la organización
     * @return Organización completa o degradada según disponibilidad de servicios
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

            // CIRCUIT BREAKER #1: Protege esta llamada
            List<Department> departments = departmentClient.getDepartmentsByOrganization(id);

            // Para cada departamento, cargar sus empleados
            for (Department dept : departments) {
                // CIRCUIT BREAKER #2: Protege cada carga de empleados individualmente
                loadEmployeesForDepartment(dept);
            }

            // Crear nueva instancia para no mutar los datos estáticos
            Organization org = new Organization(original.getId(), original.getName(), original.getAddress());
            org.setDepartments(departments);

            log.info("✅ Se obtuvieron {} departamentos", departments.size());
            return org;
        }

        return null;
    }


    /**
     * Carga empleados para un departamento específico.
     *
     * CIRCUIT BREAKER #2: Protege la llamada a employee-service
     * Si falla → loadEmployeesFallback() deja el departamento sin empleados
     *
     * NOTA: Este método se llama una vez por cada departamento.
     * Si employee-service falla, el CB se abrirá después de varios fallos,
     * y los departamentos restantes usarán fallback inmediatamente.
     *
     * @param dept Departamento al que cargar empleados (se modifica in-place)
     */
    @CircuitBreaker(name = "employee-service", fallbackMethod = "loadEmployeesFallback")
    private void loadEmployeesForDepartment(Department dept) {
        log.info("📞 Llamando a Employee Service para departamento {}", dept.getId());
        List<Employee> employees = employeeClient.getEmployeesByDepartment(dept.getId());
        dept.setEmployees(employees);
        log.info("✅ Se cargaron {} empleados", employees.size());
    }

    /**
     * Fallback para carga de empleados cuando employee-service no está disponible.
     *
     * Se ejecuta cuando:
     * - employee-service no responde
     * - El Circuit Breaker employee-service está OPEN
     * - Timeout en la llamada
     *
     * RESULTADO:
     * El departamento queda con lista vacía de empleados pero con mensaje informativo.
     * Esto permite que el cliente vea los departamentos aunque no tenga empleados.
     *
     * @param dept Departamento que no pudo cargar empleados
     * @param e Excepción que causó el fallback
     */
    private void loadEmployeesFallback(Department dept, Exception e) {
        log.warn("⚠️ FALLBACK: No se pudieron cargar empleados para dept {}: {}",
                dept.getId(), e.getMessage());
        dept.setEmployees(Collections.emptyList());

        // Personalizar mensaje según tipo de error
        if (e.getMessage() != null && e.getMessage().contains("CircuitBreaker")) {
            dept.setMessage("⚠️ Servicio de empleados temporalmente no disponible (Circuit Breaker OPEN)");
        } else {
            dept.setMessage("⚠️ No se pudieron cargar los empleados en este momento");
        }
    }

    /**
     * Fallback para carga de organización cuando department-service no está disponible.
     *
     * Este es el fallback de nivel más alto. Se ejecuta cuando:
     * - department-service no responde
     * - El Circuit Breaker department-service está OPEN
     *
     * RESULTADO:
     * La organización se devuelve sin departamentos ni empleados,
     * solo con sus datos básicos (nombre, dirección) y un mensaje de error.
     *
     * @param id ID de la organización que se intentó buscar
     * @param e Excepción que causó el fallback
     * @return Organización en modo degradado máximo
     */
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
