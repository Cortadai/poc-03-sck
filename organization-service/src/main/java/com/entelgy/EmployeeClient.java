package com.entelgy;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

@FeignClient(name = "employee")
public interface EmployeeClient {

    @GetMapping("/employees/department/{departmentId}")
    List<Employee> getEmployeesByDepartment(@PathVariable("departmentId") String departmentId);

}