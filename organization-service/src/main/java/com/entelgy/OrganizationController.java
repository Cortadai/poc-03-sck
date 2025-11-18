package com.entelgy;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@Tag(name = "Organization", description = "API de gestión de organizaciones")
public class OrganizationController {

    private static final Logger log = LoggerFactory.getLogger(OrganizationController.class);

    @Autowired
    private OrganizationService organizationService;

    /**
     * Obtener todas las organizaciones (sin departamentos)
     */
    @Operation(summary = "Obtener todas las organizaciones", description = "Devuelve la lista completa de organizaciones sin departamentos")
    @GetMapping("/organizations")
    public List<Organization> getAllOrganizations() {
        log.info("🌐 GET /organizations");
        return organizationService.getAllOrganizations();
    }

    /**
     * Obtener organización por ID CON sus departamentos
     * (y cada departamento tiene sus empleados)
     */
    @Operation(summary = "Obtener organización con departamentos y empleados", description = "Devuelve una organización completa con sus departamentos y empleados")
    @GetMapping("/organizations/{id}")
    public Organization getOrganization(@PathVariable("id") String id) {
        log.info("🌐 GET /organizations/{}", id);
        return organizationService.getOrganizationWithDepartments(id);
    }
}