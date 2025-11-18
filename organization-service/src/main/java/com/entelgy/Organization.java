package com.entelgy;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Organization {
    private String id;
    private String name;
    private String address;
    private List<Department> departments = new ArrayList<>();
    private String message; // Para fallbacks

    public Organization(String id, String name, String address) {
        this.id = id;
        this.name = name;
        this.address = address;
    }
}