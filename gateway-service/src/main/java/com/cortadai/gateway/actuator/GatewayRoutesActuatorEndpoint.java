package com.cortadai.gateway.actuator;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.*;

/**
 * 📋 Endpoint Actuator personalizado para información de rutas del Gateway
 *
 * Este controlador expone información sobre las rutas configuradas en el Gateway
 * como endpoints de actuator. Esto es útil para:
 * - Debugging: Ver qué rutas están configuradas
 * - Documentación: Endpoint autodescriptivo
 * - Monitoreo: Verificar que las rutas están correctas
 *
 * ENDPOINTS DISPONIBLES:
 * - GET /actuator/gateway/routes         → Lista detallada de todas las rutas
 * - GET /actuator/gateway/routes/summary → Resumen con conteo de rutas
 * - GET /actuator/gateway/info           → Información general del gateway
 *
 * POR QUÉ ACTUATOR PERSONALIZADO:
 * Spring Cloud Gateway Reactive tiene un endpoint /actuator/gateway/routes
 * incorporado, pero Spring Cloud Gateway MVC (que usamos aquí) no lo tiene.
 * Por eso lo implementamos manualmente.
 *
 * NOTA: Los datos están hardcodeados aquí para simplicidad.
 * En producción, podrías leer la configuración real desde Environment
 * o RouteDefinitionLocator.
 *
 * EJEMPLO DE USO:
 * curl http://localhost:8080/actuator/gateway/routes | jq
 * curl http://localhost:8080/actuator/gateway/routes/summary | jq
 */
@RestController
@RequestMapping("/actuator/gateway")
public class GatewayRoutesActuatorEndpoint {

    /**
     * Lista todas las rutas configuradas con detalles completos.
     *
     * Información por ruta:
     * - route_id: Identificador único de la ruta
     * - uri: Destino (lb://service para load balancing)
     * - predicate: Condición de match (Path, Header, etc.)
     * - filters: Filtros aplicados a la ruta
     * - order: Prioridad de la ruta
     * - metadata: Información adicional para documentación
     *
     * @return Lista de mapas con información de cada ruta
     */
    @GetMapping("/routes")
    public List<Map<String, Object>> getRoutes() {
        List<Map<String, Object>> routes = new ArrayList<>();

        // Employee Service Route
        Map<String, Object> employeeRoute = new HashMap<>();
        employeeRoute.put("route_id", "employee-service");
        employeeRoute.put("uri", "lb://employee");
        employeeRoute.put("predicate", "Path: /employees/**");
        employeeRoute.put("filters", Collections.emptyList());
        employeeRoute.put("order", 0);
        employeeRoute.put("metadata", Map.of(
                "service", "employee",
                "namespace", "default",
                "discovery", "kubernetes"
        ));
        routes.add(employeeRoute);

        // Department Service Route
        Map<String, Object> departmentRoute = new HashMap<>();
        departmentRoute.put("route_id", "department-service");
        departmentRoute.put("uri", "lb://department");
        departmentRoute.put("predicate", "Path: /departments/**");
        departmentRoute.put("filters", Collections.emptyList());
        departmentRoute.put("order", 1);
        departmentRoute.put("metadata", Map.of(
                "service", "department",
                "namespace", "default",
                "discovery", "kubernetes"
        ));
        routes.add(departmentRoute);

        // Organization Service Route ← AÑADIR ESTO
        Map<String, Object> organizationRoute = new HashMap<>();
        organizationRoute.put("route_id", "organization-service");
        organizationRoute.put("uri", "lb://organization");
        organizationRoute.put("predicate", "Path: /organizations/**");
        organizationRoute.put("filters", Collections.emptyList());
        organizationRoute.put("order", 2);
        organizationRoute.put("metadata", Map.of(
                "service", "organization",
                "namespace", "default",
                "discovery", "kubernetes"
        ));
        routes.add(organizationRoute);

        return routes;
    }

    /**
     * Resumen compacto de las rutas del gateway.
     *
     * Útil para health checks y dashboards que solo necesitan
     * un vistazo rápido sin todos los detalles.
     *
     * RESPUESTA:
     * {
     *   "total_routes": 3,
     *   "routes": ["employee-service", "department-service", "organization-service"],
     *   "status": "UP",
     *   "gateway_type": "spring-cloud-gateway-mvc",
     *   "service_discovery": "kubernetes"
     * }
     *
     * @return Mapa con resumen de rutas
     */
    @GetMapping("/routes/summary")
    public Map<String, Object> getRoutesSummary() {
        List<Map<String, Object>> routes = getRoutes();

        Map<String, Object> summary = new HashMap<>();
        summary.put("total_routes", routes.size());
        summary.put("routes", routes.stream().map(r -> r.get("route_id")).toList());
        summary.put("status", "UP");
        summary.put("gateway_type", "spring-cloud-gateway-mvc");
        summary.put("service_discovery", "kubernetes");

        return summary;
    }

    /**
     * Información general del gateway.
     *
     * Proporciona metadatos sobre la configuración y versión del gateway.
     * Útil para inventario de servicios y documentación automática.
     *
     * @return Mapa con información del gateway
     */
    @GetMapping("/info")
    public Map<String, Object> getGatewayInfo() {
        Map<String, Object> info = new HashMap<>();
        info.put("gateway_version", "spring-cloud-gateway-mvc");
        info.put("total_routes", getRoutes().size());
        info.put("service_discovery", "kubernetes");
        info.put("actuator_custom", true);
        info.put("created_by", "POC-03-SCK");

        return info;
    }
}
