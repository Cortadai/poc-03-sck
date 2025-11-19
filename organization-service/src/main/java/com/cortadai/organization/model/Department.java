package com.cortadai.organization.model;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/**
 * 🏢 DTO de Department para organization-service.
 *
 * Representación local del modelo Department que viene del department-service.
 * Incluye la lista de empleados anidada.
 *
 * AGREGACIÓN EN CASCADA:
 * Organization → [Department] → [Employee]
 *
 * El organization-service construye esta jerarquía completa:
 * 1. Obtiene departamentos de department-service
 * 2. Cada departamento ya incluye sus empleados (agregados por department-service)
 * 3. Se ensambla todo en la respuesta de Organization
 *
 * INICIALIZACIÓN DE LISTAS:
 * employees se inicializa como ArrayList vacío para evitar NullPointerException
 * cuando el circuit breaker devuelve un fallback sin empleados.
 *
 * @see com.cortadai.organization.client.DepartmentClient
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Department {

    /** Identificador único del departamento */
    private String id;

    /** Nombre del departamento */
    private String name;

    /** ID de la organización padre */
    private String organizationId;

    /**
     * Lista de empleados del departamento.
     * Inicializada vacía para evitar NPE en escenarios de fallback.
     */
    private List<Employee> employees = new ArrayList<>();

    /**
     * Mensaje informativo para indicar estados especiales.
     * Heredado del department-service en caso de que ese servicio
     * haya operado en modo fallback.
     */
    private String message;

    /**
     * Constructor para crear departamentos con su organización.
     * La lista de empleados se inicializa vacía por defecto.
     */
    public Department(String id, String name, String organizationId) {
        this.id = id;
        this.name = name;
        this.organizationId = organizationId;
    }
}
