package com.cortadai.organization.client;

import com.cortadai.organization.model.Employee;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

/**
 * 🔗 Cliente Feign para comunicación directa con Employee Service
 *
 * Este cliente permite a organization-service obtener empleados DIRECTAMENTE
 * del employee-service, sin pasar por department-service.
 *
 * POR QUÉ LLAMAR DIRECTAMENTE:
 * Aunque department-service puede cargar empleados, organization-service
 * prefiere cargarlos directamente porque:
 * 1. Menor latencia (un salto menos)
 * 2. Circuit Breaker separado (si employee falla, department sigue funcionando)
 * 3. Mayor control sobre el fallback específico de empleados
 *
 * FLUJO DE CARGA:
 * 1. OrganizationService obtiene departamentos de department-service
 * 2. Para cada departamento, llama a employee-service directamente
 * 3. Si employee-service falla, solo ese departamento queda sin empleados
 *
 * @see com.cortadai.organization.service.OrganizationService#loadEmployeesForDepartment
 */
@FeignClient(name = "employee")
public interface EmployeeClient {

    /**
     * Obtiene empleados de un departamento específico.
     *
     * ENDPOINT: GET http://employee:8081/employees/department/{departmentId}
     *
     * Esta llamada está protegida por Circuit Breaker "employee-service"
     * en OrganizationService.
     *
     * @param departmentId ID del departamento
     * @return Lista de empleados del departamento
     */
    @GetMapping("/employees/department/{departmentId}")
    List<Employee> getEmployeesByDepartment(@PathVariable("departmentId") String departmentId);
}
