package com.cortadai.organization.model;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/**
 * 🏛️ Modelo de datos para representar una Organización.
 *
 * Este es el modelo de nivel más alto en la jerarquía de datos:
 * Organización → Departamentos → Empleados
 *
 * AGREGACIÓN COMPLETA:
 * Una Organization contiene toda la información agregada de múltiples servicios:
 * - Datos propios: id, name, address
 * - Departamentos: Obtenidos de department-service
 * - Empleados: Anidados en departamentos (viene de employee-service)
 *
 * EJEMPLO DE RESPUESTA COMPLETA:
 * {
 *   "id": "1",
 *   "name": "Acme Corp",
 *   "address": "Calle Principal 123",
 *   "departments": [
 *     {
 *       "id": "1",
 *       "name": "Ingeniería",
 *       "employees": [
 *         {"id": "1", "name": "Juan García", ...},
 *         {"id": "2", "name": "María López", ...}
 *       ]
 *     }
 *   ],
 *   "message": null
 * }
 *
 * RESILIENCIA:
 * El campo 'message' permite comunicar al cliente cuando algún servicio
 * dependiente no está disponible y se está devolviendo datos parciales.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Organization {

    /** Identificador único de la organización */
    private String id;

    /** Nombre de la organización (ej: "Acme Corp") */
    private String name;

    /** Dirección física de la organización */
    private String address;

    /**
     * Lista de departamentos de la organización.
     * Cada departamento incluye su lista de empleados (datos anidados).
     * Inicializada vacía para manejo seguro de fallbacks.
     */
    private List<Department> departments = new ArrayList<>();

    /**
     * Mensaje informativo para el cliente.
     * Se usa en escenarios de degradación para indicar que:
     * - department-service no está disponible
     * - employee-service no está disponible
     * - Ambos servicios tienen problemas
     *
     * Ejemplo: "⚠️ Información parcial: servicio de departamentos no disponible"
     */
    private String message;

    /**
     * Constructor para datos básicos de la organización.
     * Los departamentos se agregan posteriormente mediante setters.
     */
    public Organization(String id, String name, String address) {
        this.id = id;
        this.name = name;
        this.address = address;
    }
}
