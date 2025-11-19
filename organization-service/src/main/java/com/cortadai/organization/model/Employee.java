package com.cortadai.organization.model;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 👤 DTO de Employee para organization-service.
 *
 * Representación local del modelo Employee usado para deserializar
 * respuestas del EmployeeClient (Feign) en este servicio.
 *
 * USO EN ORGANIZATION-SERVICE:
 * Este servicio puede obtener empleados de dos formas:
 * 1. Indirectamente: Vía DepartmentClient → department-service → employee-service
 * 2. Directamente: Vía EmployeeClient → employee-service
 *
 * La opción directa se usa cuando necesitas empleados sin pasar por departamentos.
 *
 * @see com.cortadai.organization.client.EmployeeClient
 */
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class Employee {

    /** Identificador único del empleado */
    private String id;

    /** Nombre completo del empleado */
    private String name;

    /** ID del departamento al que pertenece */
    private String departmentId;

    /** Email de contacto */
    private String email;
}
