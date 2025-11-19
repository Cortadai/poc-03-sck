package com.cortadai.employee.metrics;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 📊 Sistema de métricas personalizadas para Employee Service
 *
 * Esta clase define métricas de negocio usando Micrometer, la biblioteca estándar
 * de métricas de Spring Boot. Las métricas son fundamentales para:
 * - Monitoreo en tiempo real (dashboards de Grafana)
 * - Alertas automatizadas (Prometheus Alertmanager)
 * - Análisis de rendimiento y tendencias
 * - Detección de anomalías
 *
 * TIPOS DE MÉTRICAS USADAS:
 *
 * 1. Counter: Valor que solo puede incrementar (total de operaciones)
 *    → employees.fetched.total: ¿Cuántos empleados hemos devuelto en total?
 *    → employees.search.department: ¿Cuántas búsquedas por departamento?
 *    → employees.errors.total: ¿Cuántos errores han ocurrido?
 *
 * 2. Timer: Mide duración de operaciones con estadísticas
 *    → employees.operation.duration: ¿Cuánto tiempo tarda cada operación?
 *    → Incluye percentiles (p50, p95, p99) para SLOs
 *
 * ACCESO A MÉTRICAS:
 *
 * curl http://localhost:8081/actuator/metrics/employees.fetched.total
 * curl http://localhost:8081/actuator/metrics/employees.operation.duration
 *
 * EJEMPLO DE RESPUESTA:
 * {
 *   "name": "employees.fetched.total",
 *   "measurements": [{"value": 1500.0}],
 *   "availableTags": [{"tag": "service", "values": ["employee"]}]
 * }
 *
 * INTEGRACIÓN CON PROMETHEUS:
 * Estas métricas se exportan automáticamente en formato Prometheus
 * vía /actuator/prometheus (si está habilitado).
 *
 * @see com.cortadai.employee.controller.EmployeeController - Usa esta clase para registrar métricas
 */
@Component
public class EmployeeMetrics {

    private static final Logger log = LoggerFactory.getLogger(EmployeeMetrics.class);

    /** Contador de empleados devueltos (solo incrementa) */
    private final Counter employeesFetched;

    /** Contador de búsquedas por departamento */
    private final Counter employeesSearched;

    /** Contador de errores del servicio */
    private final Counter employeesErrors;

    /** Timer para medir duración de operaciones con percentiles */
    private final Timer operationTimer;

    /**
     * Constructor con inyección del MeterRegistry.
     *
     * MeterRegistry es el registro central de Micrometer donde se guardan todas las métricas.
     * Spring Boot Actuator lo proporciona automáticamente.
     *
     * CONVENCIÓN DE NOMBRES:
     * - Usar punto como separador: employees.fetched.total
     * - Empezar con el dominio: employees.*
     * - Terminar con la unidad/tipo: *.total, *.duration
     *
     * TAGS:
     * Los tags permiten filtrar métricas en queries de Prometheus/Grafana.
     * Ejemplo: employees_fetched_total{service="employee"}
     *
     * @param registry Registro de métricas inyectado por Spring
     */
    public EmployeeMetrics(MeterRegistry registry) {
        log.info("📊 Inicializando métricas de Employee Service");

        // COUNTER: Total de empleados devueltos
        // Útil para: calcular tasa de transferencia, volumen de datos
        this.employeesFetched = Counter.builder("employees.fetched.total")
                .description("Total de empleados obtenidos")
                .tag("service", "employee")
                .register(registry);

        // COUNTER: Total de búsquedas por departamento
        // Útil para: identificar departamentos más consultados
        this.employeesSearched = Counter.builder("employees.search.department")
                .description("Total de búsquedas por departamento")
                .tag("service", "employee")
                .register(registry);

        // COUNTER: Total de errores
        // Útil para: alertas cuando errors/minute > umbral
        this.employeesErrors = Counter.builder("employees.errors.total")
                .description("Total de errores en Employee Service")
                .tag("service", "employee")
                .register(registry);

        // TIMER: Duración de operaciones con percentiles
        // publishPercentiles genera histogramas para p50, p95, p99
        // Útil para: SLOs como "95% de requests < 200ms"
        this.operationTimer = Timer.builder("employees.operation.duration")
                .description("Duración de operaciones")
                .tag("service", "employee")
                .publishPercentiles(0.5, 0.95, 0.99)
                .register(registry);
    }

    /**
     * Registra que un empleado fue devuelto al cliente.
     *
     * Llamar una vez por cada empleado en la respuesta.
     * EmployeeController lo llama en un loop para cada empleado.
     *
     * QUERY PROMETHEUS:
     * rate(employees_fetched_total[5m]) → Empleados/segundo últimos 5 minutos
     */
    public void recordEmployeeFetched() {
        log.debug("📈 Registrando: empleado obtenido");
        employeesFetched.increment();
    }

    /**
     * Registra una búsqueda por departamento.
     *
     * Llamar una vez por cada request GET /employees/department/{id}
     *
     * QUERY PROMETHEUS:
     * sum(increase(employees_search_department_total[1h])) → Búsquedas última hora
     */
    public void recordDepartmentSearch() {
        log.debug("📈 Registrando: búsqueda por departamento");
        employeesSearched.increment();
    }

    /**
     * Registra un error en el servicio.
     *
     * Llamar en bloques catch cuando ocurra una excepción.
     *
     * ALERTA SUGERIDA (Prometheus Alertmanager):
     * alert: EmployeeServiceHighErrors
     * expr: rate(employees_errors_total[5m]) > 0.1
     * for: 2m
     * annotations:
     *   summary: "Alto número de errores en Employee Service"
     */
    public void recordError() {
        log.debug("❌ Registrando: error");
        employeesErrors.increment();
    }

    /**
     * Devuelve el timer para medir duración de operaciones.
     *
     * USO CON CALLABLE (mide automáticamente):
     * List<Employee> result = metrics.getOperationTimer().recordCallable(() -> {
     *     return employeeRepository.findAll();
     * });
     *
     * USO CON SAMPLE (control manual):
     * Timer.Sample sample = Timer.start(registry);
     * // ... operación ...
     * sample.stop(metrics.getOperationTimer());
     *
     * PERCENTILES DISPONIBLES:
     * - p50 (mediana): 50% de requests más rápidas
     * - p95: 95% de requests más rápidas (útil para SLOs)
     * - p99: Solo 1% de requests son más lentas
     *
     * @return Timer configurado con percentiles
     */
    public Timer getOperationTimer() {
        return operationTimer;
    }
}
