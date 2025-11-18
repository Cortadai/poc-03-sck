package com.entelgy;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

/**
 * Cliente Feign para comunicarse con department-service
 */
@Service
@FeignClient(name = "department")
public interface DepartmentClient {

    /**
     * Obtener todos los departamentos
     */
    @GetMapping("/departments")
    List<Department> getAllDepartments();

    /**
     * Obtener departamentos de una organización específica
     */
    @GetMapping("/departments/organization/{organizationId}")
    List<Department> getDepartmentsByOrganization(@PathVariable("organizationId") String organizationId);
}