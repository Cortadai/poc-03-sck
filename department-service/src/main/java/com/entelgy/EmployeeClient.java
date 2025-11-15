package com.entelgy;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

/**
 * OpenFeign Client para comunicar con Employee Service
 *
 * Comportamiento según perfil activo:
 *
 * PERFIL LOCAL (application-local.yml):
 *   - La URL se configura en application-local.yml:
 *     spring.cloud.openfeign.client.config.employee.url=http://localhost:8081
 *   - Apunta a Employee Service corriendo en tu máquina
 *
 * PERFIL LOCAL-K8S (application-local-k8s.yml):
 *   - NO hay URL configurada
 *   - Kubernetes Service Discovery resuelve "employee" automáticamente
 *   - Se traduce a: employee.default.svc.cluster.local:8081
 *   - Load balancing automático entre pods
 */
@Service
@FeignClient(name = "employee")  // ✅ Sin URL - se resuelve por configuración
public interface EmployeeClient {

    /**
     * Obtener todos los empleados
     */
    @GetMapping("/employees")
    List<Employee> getAllEmployees();

    /**
     * Obtener empleados de un departamento específico
     *
     * @param departmentId ID del departamento
     * @return Lista de empleados del departamento
     */
    @GetMapping("/employees/department/{departmentId}")
    List<Employee> getEmployeesByDepartment(@PathVariable("departmentId") String departmentId);
}