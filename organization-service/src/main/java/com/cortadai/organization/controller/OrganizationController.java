package com.cortadai.organization.controller;

import com.cortadai.organization.model.Organization;
import com.cortadai.organization.service.OrganizationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 🎮 Controlador REST para operaciones de Organizaciones
 *
 * Este es el controlador de más alto nivel de la jerarquía, que demuestra
 * la agregación de datos de múltiples servicios y Circuit Breakers en cascada.
 *
 * ENDPOINTS DISPONIBLES:
 * - GET /organizations      → Todas las organizaciones (datos básicos)
 * - GET /organizations/{id} → Organización completa con departamentos y empleados
 *
 * COMPORTAMIENTO CON MÚLTIPLES CIRCUIT BREAKERS:
 * El endpoint GET /organizations/{id} tiene dos niveles de protección:
 *
 * 1. CB department-service: Si falla → Organización sin departamentos
 * 2. CB employee-service: Si falla → Departamentos sin empleados
 *
 * ESCENARIOS POSIBLES:
 * - Todo OK: Organización completa con departamentos y empleados
 * - Dept DOWN: {"departments":[], "message":"Servicio de departamentos no disponible"}
 * - Emp DOWN: Departamentos con {"employees":[], "message":"Servicio de empleados no disponible"}
 *
 * SWAGGER UI:
 * Accede a http://localhost:8083/swagger-ui.html para documentación interactiva.
 *
 * @see OrganizationService - Contiene lógica de agregación y Circuit Breakers
 */
@RestController
@Tag(name = "Organization", description = "API de gestión de organizaciones")
public class OrganizationController {

    private static final Logger log = LoggerFactory.getLogger(OrganizationController.class);

    /** Servicio con lógica de agregación y múltiples Circuit Breakers */
    @Autowired
    private OrganizationService organizationService;

    /**
     * Obtiene todas las organizaciones sin cargar departamentos.
     *
     * Operación simple sin dependencias externas (no usa Circuit Breaker).
     * Útil para listar organizaciones rápidamente.
     *
     * @return Lista de organizaciones básicas (sin departamentos ni empleados)
     */
    @Operation(summary = "Obtener todas las organizaciones", description = "Devuelve la lista completa de organizaciones sin departamentos")
    @GetMapping("/organizations")
    public List<Organization> getAllOrganizations() {
        log.info("🌐 GET /organizations");
        return organizationService.getAllOrganizations();
    }

    /**
     * Obtiene una organización completa con departamentos y empleados.
     *
     * ESTE ES EL ENDPOINT MÁS COMPLEJO DEL SISTEMA:
     * - Llama a department-service para obtener departamentos
     * - Para cada departamento, llama a employee-service para empleados
     * - Usa Circuit Breakers en cascada para cada dependencia
     *
     * PROBAR RESILIENCIA:
     * 1. Todo arriba: Respuesta completa con todos los datos
     * 2. Detener employee-service: Departamentos sin empleados + mensaje
     * 3. Detener department-service: Solo organización básica + mensaje
     * 4. Detener ambos: Solo organización básica + mensaje de dept
     *
     * TRAZABILIDAD:
     * Todas las llamadas comparten el mismo traceId.
     * Puedes seguir el flujo completo en Zipkin.
     *
     * @param id ID de la organización
     * @return Organización con datos disponibles según estado de servicios
     */
    @Operation(summary = "Obtener organización con departamentos y empleados", description = "Devuelve una organización completa con sus departamentos y empleados")
    @GetMapping("/organizations/{id}")
    public Organization getOrganization(@PathVariable("id") String id) {
        log.info("🌐 GET /organizations/{}", id);
        return organizationService.getOrganizationWithDepartments(id);
    }
}
