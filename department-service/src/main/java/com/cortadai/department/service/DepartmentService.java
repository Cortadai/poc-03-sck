package com.cortadai.department.service;

import com.cortadai.department.client.EmployeeClient;
import com.cortadai.department.model.Department;
import com.cortadai.department.model.Employee;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 🏢 Servicio de lógica de negocio para Departamentos
 *
 * Este servicio implementa el patrón de agregación de datos, combinando
 * información local (departamentos) con datos remotos (empleados de employee-service).
 *
 * PATRONES IMPLEMENTADOS:
 *
 * 1. CIRCUIT BREAKER (Resilience4j):
 *    Protege las llamadas a employee-service. Si el servicio falla repetidamente,
 *    el circuit breaker se "abre" y las llamadas van directamente al fallback.
 *
 *    Estados del Circuit Breaker:
 *    - CLOSED: Normal, las peticiones pasan al servicio
 *    - OPEN: Fallo detectado, peticiones van al fallback (fast-fail)
 *    - HALF-OPEN: Prueba si el servicio se recuperó
 *
 * 2. FALLBACK (Degradación elegante):
 *    Cuando employee-service no está disponible, devolvemos el departamento
 *    sin empleados pero con un mensaje informativo. El cliente recibe una
 *    respuesta parcial en lugar de un error.
 *
 * CONFIGURACIÓN DEL CIRCUIT BREAKER (application.yml):
 *   resilience4j.circuitbreaker.instances.employee-service:
 *     slidingWindowSize: 10        # Evalúa últimas 10 llamadas
 *     failureRateThreshold: 50     # Si 50% fallan → abrir circuito
 *     waitDurationInOpenState: 5s  # Esperar 5s antes de probar recovery
 *
 * DATOS DE EJEMPLO:
 * Los departamentos están hardcodeados para simplificar el ejemplo.
 * En producción vendrían de una base de datos.
 *
 * @see EmployeeClient - Cliente Feign usado para obtener empleados
 */
@Service
public class DepartmentService {

    private static final Logger log = LoggerFactory.getLogger(DepartmentService.class);

    /**
     * Datos de ejemplo de departamentos.
     * En producción esto vendría de una base de datos.
     * Cada departamento tiene: id, nombre, organizationId
     */
    private static final List<Department> DEPARTMENTS = Arrays.asList(
            new Department("1", "Ingeniería", "1"),
            new Department("2", "Ventas", "1"),
            new Department("3", "Marketing", "2"),
            new Department("4", "I+D", "2")
    );

    /**
     * Cliente Feign para comunicación con employee-service.
     * Inyectado automáticamente por Spring gracias a @EnableFeignClients.
     */
    @Autowired
    private EmployeeClient employeeClient;

    /**
     * Obtiene todos los departamentos sin cargar empleados.
     *
     * Esta operación es local y no requiere Circuit Breaker porque no
     * hace llamadas a otros servicios.
     *
     * @return Lista de todos los departamentos (sin empleados cargados)
     */
    public List<Department> getAllDepartments() {
        log.info("📋 Obteniendo todos los departamentos");
        return DEPARTMENTS;
    }

    /**
     * Obtiene un departamento por ID con sus empleados cargados.
     *
     * CIRCUIT BREAKER:
     * Esta operación está protegida por Circuit Breaker porque llama a employee-service.
     *
     * - name: "employee-service" - Identificador del CB (debe coincidir con config YAML)
     * - fallbackMethod: "getDepartmentFallback" - Método ejecutado si hay error o CB abierto
     *
     * FLUJO DE EJECUCIÓN:
     * 1. Buscar departamento en datos locales
     * 2. Si existe → Llamar a employee-service vía Feign
     * 3. Si Feign falla → Circuit Breaker cuenta el fallo
     * 4. Si hay muchos fallos → Circuit se abre → Próximas llamadas van al fallback
     *
     * @param id ID del departamento a buscar
     * @return Departamento con empleados, o null si no existe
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

            // Esta llamada HTTP puede fallar si employee-service está caído.
            // El Circuit Breaker monitorea estos fallos.
            List<Employee> employees = employeeClient.getEmployeesByDepartment(id);

            // IMPORTANTE: Crear nueva instancia para no mutar la lista estática DEPARTMENTS.
            // Si modificáramos 'original' directamente, afectaría a futuras peticiones.
            Department dept = new Department(original.id, original.name);
            dept.employees = employees;

            log.info("✅ Se obtuvieron {} empleados", employees.size());
            return dept;
        }

        return null;
    }

    /**
     * Método FALLBACK ejecutado cuando el Circuit Breaker está OPEN o hay error.
     *
     * REGLAS DE FIRMA DEL FALLBACK:
     * 1. Mismo nombre que el indicado en @CircuitBreaker(fallbackMethod = "...")
     * 2. Mismos parámetros que el método original (en este caso: String id)
     * 3. Throwable o Exception como ÚLTIMO parámetro adicional
     * 4. Mismo tipo de retorno (Department)
     *
     * TIPOS DE ERRORES CAPTURADOS:
     * - FeignException: Cuando employee-service no responde o da error HTTP
     * - CallNotPermittedException: Cuando el Circuit Breaker está OPEN
     * - TimeoutException: Cuando la llamada excede el tiempo límite
     *
     * DEGRADACIÓN ELEGANTE:
     * En lugar de fallar completamente, devolvemos:
     * - Datos parciales (departamento sin empleados)
     * - Mensaje informativo para que el cliente sepa que hay un problema
     *
     * @param id ID del departamento que se intentó buscar
     * @param e Excepción que causó el fallback
     * @return Departamento en modo degradado (sin empleados, con mensaje)
     */
    private Department getDepartmentFallback(String id, Exception e) {
        log.warn("⚠️ FALLBACK activado para departamento {}", id);
        log.warn("⚠️ Razón: {}", e.getMessage());

        Department original = DEPARTMENTS.stream()
                .filter(d -> d.id.equals(id))
                .findFirst()
                .orElse(null);

        if (original != null) {
            // Crear nueva instancia para no afectar los datos estáticos
            Department dept = new Department(original.id, original.name);
            dept.employees = Collections.emptyList();

            // Personalizar mensaje según el tipo de error
            if (e.getMessage() != null && e.getMessage().contains("CircuitBreaker")) {
                // El circuito está abierto - muchos fallos recientes
                dept.message = "⚠️ Servicio de empleados temporalmente no disponible (Circuit Breaker OPEN)";
            } else {
                // Fallo puntual (timeout, connection refused, etc.)
                dept.message = "⚠️ No se pudieron cargar los empleados en este momento";
            }

            log.info("📦 Devolviendo departamento {} en modo degradado", id);
            return dept;
        }

        return null;
    }

    /**
     * Obtiene departamentos filtrados por organización.
     *
     * Esta operación es local y no requiere Circuit Breaker.
     * Es llamada por organization-service vía DepartmentClient.
     *
     * NOTA: Los departamentos devueltos NO incluyen empleados cargados.
     * Si organization-service necesita empleados, debe llamar
     * adicionalmente a employee-service.
     *
     * @param organizationId ID de la organización
     * @return Lista de departamentos de esa organización (puede estar vacía)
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
