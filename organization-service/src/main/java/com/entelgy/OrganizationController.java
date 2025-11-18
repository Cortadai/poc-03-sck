package com.entelgy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class OrganizationController {

    private static final Logger log = LoggerFactory.getLogger(OrganizationController.class);

    @Autowired
    private OrganizationService organizationService;

    /**
     * Obtener todas las organizaciones (sin departamentos)
     */
    @GetMapping("/organizations")
    public List<Organization> getAllOrganizations() {
        log.info("🌐 GET /organizations");
        return organizationService.getAllOrganizations();
    }

    /**
     * Obtener organización por ID CON sus departamentos
     * (y cada departamento tiene sus empleados)
     */
    @GetMapping("/organizations/{id}")
    public Organization getOrganization(@PathVariable("id") String id) {
        log.info("🌐 GET /organizations/{}", id);
        return organizationService.getOrganizationWithDepartments(id);
    }
}