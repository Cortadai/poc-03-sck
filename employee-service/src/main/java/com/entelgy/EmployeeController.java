package com.entelgy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

@RestController
public class EmployeeController {

    private static final Logger log = LoggerFactory.getLogger(EmployeeController.class);

    // Datos hardcodeados para el ejemplo (en realidad sería DB)
    private static final List<Employee> EMPLOYEES = Arrays.asList(
            new Employee("1", "Juan García", "1", "juan@example.com"),
            new Employee("2", "María López", "1", "maria@example.com"),
            new Employee("3", "Carlos Rodríguez", "2", "carlos@example.com")
    );

    @GetMapping("/employees")
    public List<Employee> getAllEmployees() {
        log.info("Obteniendo todos los empleados");
        return EMPLOYEES;
    }

    @GetMapping("/employees/department/{departmentId}")
    public List<Employee> getEmployeesByDepartment(@PathVariable("departmentId") String departmentId) {
        log.info("Obteniendo empleados del departamento: {}", departmentId);
        return EMPLOYEES.stream()
                .filter(e -> e.getDepartmentId().equals(departmentId)).collect(Collectors.toList());
    }
}