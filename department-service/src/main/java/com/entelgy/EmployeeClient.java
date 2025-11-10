package com.entelgy;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

/**
 * OpenFeign Client para comunicar con Employee Service
 *
 * @FeignClient(name = "employee") → Busca el servicio "employee" en Kubernetes
 * Kubernetes traduce "employee" a: employee.default.svc.cluster.local
 */
@Service
@FeignClient(name = "employee")
public interface EmployeeClient {

    @GetMapping("/employees")
    List<Employee> getAllEmployees();

    @GetMapping("/employees/department/{departmentId}")
    List<Employee> getEmployeesByDepartment(@PathVariable("departmentId") String departmentId);

}