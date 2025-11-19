package com.cortadai.organization.client;

import com.cortadai.organization.model.Department;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

/**
 * 🔗 Cliente Feign para comunicación con Department Service
 *
 * Este cliente permite a organization-service obtener información de departamentos
 * sin escribir código HTTP manualmente.
 *
 * RESOLUCIÓN DE URL:
 * - LOCAL: spring.cloud.openfeign.client.config.department.url=http://localhost:8082
 * - K8S: Service Discovery → department.default.svc.cluster.local:8082
 *
 * USO EN ORGANIZATION SERVICE:
 * OrganizationService llama a este cliente para obtener departamentos de una organización.
 * Las llamadas están protegidas por Circuit Breaker (name = "department-service").
 *
 * NOTA SOBRE EMPLEADOS:
 * Los departamentos retornados aquí NO incluyen empleados.
 * OrganizationService debe llamar adicionalmente a EmployeeClient
 * para cargar los empleados de cada departamento.
 *
 * @see com.cortadai.organization.service.OrganizationService#getOrganizationWithDepartments
 */
@Service
@FeignClient(name = "department")
public interface DepartmentClient {

    /**
     * Obtiene todos los departamentos del sistema.
     *
     * ENDPOINT: GET http://department:8082/departments
     *
     * @return Lista de todos los departamentos
     */
    @GetMapping("/departments")
    List<Department> getAllDepartments();

    /**
     * Obtiene departamentos filtrados por organización.
     *
     * ENDPOINT: GET http://department:8082/departments/organization/{organizationId}
     *
     * Este es el método principal usado por OrganizationService para construir
     * la vista completa de una organización con sus departamentos.
     *
     * @param organizationId ID de la organización
     * @return Lista de departamentos de esa organización
     */
    @GetMapping("/departments/organization/{organizationId}")
    List<Department> getDepartmentsByOrganization(@PathVariable("organizationId") String organizationId);
}
