package com.cortadai.employee.health;

import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 🏥 Health Indicator personalizado para Employee Service
 *
 * Un HealthIndicator es un componente que Spring Boot Actuator usa para determinar
 * si el servicio está "saludable" y puede recibir tráfico.
 *
 * PROPÓSITO:
 * - Kubernetes usa /actuator/health para liveness y readiness probes
 * - Spring Boot Admin muestra el estado en su dashboard
 * - Load balancers pueden sacar nodos no saludables del pool
 *
 * ESTADOS POSIBLES:
 * - UP: El servicio funciona correctamente
 * - DOWN: El servicio no puede procesar requests
 * - DEGRADED: Funciona pero con capacidad reducida (estado personalizado)
 * - OUT_OF_SERVICE: Fuera de servicio intencionalmente
 *
 * USO EN KUBERNETES:
 *
 * Liveness Probe (¿Debo reiniciar el pod?):
 *   livenessProbe:
 *     httpGet:
 *       path: /actuator/health/liveness
 *       port: 8081
 *
 * Readiness Probe (¿Debo enviar tráfico al pod?):
 *   readinessProbe:
 *     httpGet:
 *       path: /actuator/health/readiness
 *       port: 8081
 *
 * EJEMPLO DE RESPUESTA /actuator/health:
 * {
 *   "status": "UP",
 *   "components": {
 *     "employeeServiceHealth": {
 *       "status": "UP",
 *       "details": {
 *         "database": "accessible",
 *         "cache": "working",
 *         "totalEmployees": 150
 *       }
 *     }
 *   }
 * }
 *
 * NOMENCLATURA:
 * El nombre del componente en el JSON ("employeeServiceHealth") se deriva
 * del nombre de la clase quitando "HealthIndicator".
 */
@Component
public class EmployeeServiceHealthIndicator implements HealthIndicator {

    private static final Logger log = LoggerFactory.getLogger(EmployeeServiceHealthIndicator.class);

    @Override
    public Health health() {
        try {
            log.debug("🏥 Chequeando health de Employee Service...");

            // Paso 1: Simular chequeo de BD
            // (Más adelante aquí llamaremos a la BD real)
            boolean databaseAccessible = checkDatabaseHealth();

            // Paso 2: Simular chequeo de cache
            boolean cacheWorking = checkCacheHealth();

            // Paso 3: Si todo está OK, retornar UP
            if (databaseAccessible && cacheWorking) {
                log.info("✅ Health check PASSED - Service UP");
                return Health.up()
                        .withDetail("database", "accessible")
                        .withDetail("cache", "working")
                        .withDetail("totalEmployees", 150)  // En el futuro, esto será real
                        .build();
            } else {
                log.warn("⚠️ Health check WARNING - Service DEGRADED");
                return Health.status("DEGRADED")
                        .withDetail("database", databaseAccessible ? "accessible" : "DOWN")
                        .withDetail("cache", cacheWorking ? "working" : "DOWN")
                        .build();
            }

        } catch (Exception e) {
            log.error("❌ Health check FAILED - Exception occurred", e);
            return Health.down()
                    .withDetail("error", e.getMessage())
                    .withException(e)
                    .build();
        }
    }

    /**
     * Simula un chequeo de BD
     * (Más adelante, esto será un ping real a MongoDB)
     */
    private boolean checkDatabaseHealth() {
        try {
            // TODO: Aquí irá la lógica real de conexión a BD
            // Por ahora, asumimos que está OK
            log.debug("  → Chequeando BD...");
            return true;
        } catch (Exception e) {
            log.error("  ✗ Error chequeando BD", e);
            return false;
        }
    }

    /**
     * Simula un chequeo de cache
     * (Más adelante, esto será un ping real a Redis)
     */
    private boolean checkCacheHealth() {
        try {
            // TODO: Aquí irá la lógica real de cache
            // Por ahora, asumimos que está OK
            log.debug("  → Chequeando cache...");
            return true;
        } catch (Exception e) {
            log.error("  ✗ Error chequeando cache", e);
            return false;
        }
    }
}
