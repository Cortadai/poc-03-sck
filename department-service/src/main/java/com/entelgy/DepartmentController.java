package com.entelgy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;

@RestController
public class DepartmentController {

    private static final Logger log = LoggerFactory.getLogger(DepartmentController.class);

    private static final List<Department> DEPARTMENTS = Arrays.asList(
            new Department("1", "Ingeniería"),
            new Department("2", "Ventas")
    );

    @Autowired
    private EmployeeClient employeeClient;

    @GetMapping("/departments")
    public List<Department> getAllDepartments() {
        log.info("Obteniendo todos los departamentos");
        return DEPARTMENTS;
    }

    @GetMapping("/departments/{id}")
    public Department getDepartment(@PathVariable("id") String id) {
        log.info("Obteniendo departamento: {}", id);

        Department dept = DEPARTMENTS.stream()
                .filter(d -> d.id.equals(id))
                .findFirst()
                .orElse(null);

        if (dept != null) {
            // Aquí es donde se comunica con Employee Service
            log.info("Llamando a Employee Client para obtener empleados");
            List<Employee> employees = employeeClient.getEmployeesByDepartment(id);
            dept.employees = employees;
        }

        return dept;
    }
}
