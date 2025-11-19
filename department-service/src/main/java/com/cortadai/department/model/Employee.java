package com.cortadai.department.model;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 👤 DTO de Employee para department-service.
 *
 * Esta clase es una representación local del modelo Employee que viene del employee-service.
 * Se usa para deserializar las respuestas del cliente Feign (EmployeeClient).
 *
 * POR QUÉ ESTÁ DUPLICADA:
 * En arquitectura de microservicios, cada servicio debe ser autónomo y desplegable
 * independientemente. Por eso no se comparten clases entre servicios.
 *
 * Alternativas en proyectos reales:
 * 1. Módulo común (anti-patrón en microservicios puros)
 * 2. Generación desde OpenAPI/Swagger specs
 * 3. Contract-first con schemas compartidos
 *
 * NOTA: Los campos son públicos para simplificar, pero en producción deberían ser privados.
 */
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class Employee {

    /** Identificador único del empleado (viene de employee-service) */
    public String id;

    /** Nombre completo del empleado */
    public String name;

    /** ID del departamento al que pertenece */
    public String departmentId;

    /** Email de contacto */
    public String email;
}
