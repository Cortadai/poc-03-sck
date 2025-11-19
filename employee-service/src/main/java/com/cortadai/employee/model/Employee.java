package com.cortadai.employee.model;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 👤 Modelo de datos para representar un Empleado.
 *
 * Esta clase es el modelo principal del employee-service y representa la entidad
 * de empleado que será serializada/deserializada en las comunicaciones REST.
 *
 * PATRÓN DE USO:
 * - Se usa internamente en employee-service para operaciones CRUD
 * - Se serializa a JSON para respuestas REST
 * - Es deserializada por otros servicios (department-service, organization-service)
 *
 * NOTA SOBRE DUPLICACIÓN:
 * Esta clase se duplica en otros servicios (department-service, organization-service)
 * porque cada microservicio debe ser independiente y no compartir código.
 * En una arquitectura real, podrías usar un módulo "commons" o contratos OpenAPI,
 * pero aquí se duplica intencionalmente para demostrar la independencia de servicios.
 *
 * LOMBOK:
 * Las anotaciones de Lombok generan automáticamente:
 * - @Getter: Métodos getId(), getName(), etc.
 * - @Setter: Métodos setId(), setName(), etc.
 * - @AllArgsConstructor: Constructor con todos los parámetros
 * - @NoArgsConstructor: Constructor vacío (requerido por Jackson para deserialización)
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

    /**
     * ID del departamento al que pertenece.
     * Este campo establece la relación empleado → departamento.
     * Es usado por el endpoint /employees/department/{departmentId}
     */
    private String departmentId;

    /** Email de contacto del empleado */
    private String email;
}
