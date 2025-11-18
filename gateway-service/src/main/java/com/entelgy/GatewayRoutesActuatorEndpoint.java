package com.entelgy;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.*;

@RestController
@RequestMapping("/actuator/gateway")
public class GatewayRoutesActuatorEndpoint {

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