package com.cortadai.department.model;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

/**
 * 🏢 Modelo de datos para representar un Departamento.
 *
 * Esta clase es el modelo principal del department-service y contiene
 * una lista de empleados obtenidos del employee-service.
 *
 * AGREGACIÓN DE DATOS:
 * Department es un ejemplo de "agregación" en microservicios:
 * - Los datos base del departamento están aquí
 * - Los empleados se obtienen de otro servicio (employee-service)
 * - Se combinan antes de devolver la respuesta al cliente
 *
 * CAMPOS ESPECIALES:
 * - employees: Lista poblada por EmployeeClient (llamada Feign a employee-service)
 * - message: Usado para comunicar estados degradados (fallback del circuit breaker)
 *
 * EJEMPLO DE RESPUESTA NORMAL:
 * {
 *   "id": "1",
 *   "name": "Ingeniería",
 *   "organizationId": "1",
 *   "employees": [{"id": "1", "name": "Juan"}, ...],
 *   "message": null
 * }
 *
 * EJEMPLO DE RESPUESTA EN FALLBACK:
 * {
 *   "id": "1",
 *   "name": "Ingeniería",
 *   "organizationId": "1",
 *   "employees": [],
 *   "message": "⚠️ Servicio de empleados temporalmente no disponible"
 * }
 */
@Getter
@Setter
@NoArgsConstructor
public class Department {

    /** Identificador único del departamento */
    public String id;

    /** Nombre del departamento (ej: "Ingeniería", "Ventas") */
    public String name;

    /**
     * ID de la organización padre.
     * Establece la relación jerárquica: Organización → Departamento
     */
    private String organizationId;

    /**
     * Lista de empleados del departamento.
     * Se puebla llamando a employee-service vía Feign.
     * En caso de fallo del servicio, se devuelve lista vacía (fallback).
     */
    public List<Employee> employees;

    /**
     * Mensaje informativo para el cliente.
     * Se usa principalmente en escenarios de fallback para indicar
     * que el servicio está operando en modo degradado.
     */
    public String message;

    /**
     * Constructor básico sin organización.
     * Útil para crear departamentos en modo fallback.
     */
    public Department(String id, String name) {
        this.id = id;
        this.name = name;
    }

    /**
     * Constructor completo con relación a organización.
     * Usado para crear departamentos con su jerarquía completa.
     */
    public Department(String id, String name, String organizationId) {
        this.id = id;
        this.name = name;
        this.organizationId = organizationId;
    }
}
