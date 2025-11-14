package com.entelgy;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Métricas personalizadas para Employee Service
 *
 * Qué mide:
 * - Cuántos empleados se obtuvieron
 * - Cuántas búsquedas por departamento
 * - Tiempo que tarda cada operación
 * - Cuántos errores ocurren
 *
 * Verás en /actuator/metrics:
 * - employees.fetched.total = 1500
 * - employees.search.department = 300
 * - employees.operation.duration = 45ms
 * - employees.errors.total = 5
 */
@Component
public class EmployeeMetrics {

    private static final Logger log = LoggerFactory.getLogger(EmployeeMetrics.class);

    private final Counter employeesFetched;
    private final Counter employeesSearched;
    private final Counter employeesErrors;
    private final Timer operationTimer;

    /**
     * Constructor
     *
     * MeterRegistry es inyectado por Spring
     * Usamos para crear contadores y timers
     */
    public EmployeeMetrics(MeterRegistry registry) {
        log.info("📊 Inicializando métricas de Employee Service");

        // Contador: Cuántos empleados se obtuvieron
        this.employeesFetched = Counter.builder("employees.fetched.total")
                .description("Total de empleados obtenidos")
                .tag("service", "employee")
                .register(registry);

        // Contador: Cuántas búsquedas por departamento
        this.employeesSearched = Counter.builder("employees.search.department")
                .description("Total de búsquedas por departamento")
                .tag("service", "employee")
                .register(registry);

        // Contador: Cuántos errores
        this.employeesErrors = Counter.builder("employees.errors.total")
                .description("Total de errores en Employee Service")
                .tag("service", "employee")
                .register(registry);

        // Timer: Cuánto tarda cada operación
        this.operationTimer = Timer.builder("employees.operation.duration")
                .description("Duración de operaciones")
                .tag("service", "employee")
                .publishPercentiles(0.5, 0.95, 0.99)  // Percentiles 50%, 95%, 99%
                .register(registry);
    }

    /**
     * Llama esto cuando obtengas un empleado
     */
    public void recordEmployeeFetched() {
        log.debug("📈 Registrando: empleado obtenido");
        employeesFetched.increment();
    }

    /**
     * Llama esto cuando busques por departamento
     */
    public void recordDepartmentSearch() {
        log.debug("📈 Registrando: búsqueda por departamento");
        employeesSearched.increment();
    }

    /**
     * Llama esto cuando ocurra un error
     */
    public void recordError() {
        log.debug("❌ Registrando: error");
        employeesErrors.increment();
    }

    /**
     * Usa esto para medir tiempo de operaciones
     *
     * Ejemplo:
     * operationTimer.recordCallable(() -> {
     *     return employeeRepository.findAll();
     * });
     */
    public Timer getOperationTimer() {
        return operationTimer;
    }
}