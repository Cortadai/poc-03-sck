package com.entelgy;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
public class Department {
    public String id;
    public String name;
    private String organizationId;
    public List<Employee> employees;
    public String message;

    public Department(String id, String name) {
        this.id = id;
        this.name = name;
    }

    public Department(String id, String name, String organizationId) {
        this.id = id;
        this.name = name;
        this.organizationId = organizationId;
    }

}