package com.entelgy;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@Tag(name = "Department", description = "API de gestión de departamentos")
public class DepartmentController {

    private static final Logger log = LoggerFactory.getLogger(DepartmentController.class);

    @Autowired
    private DepartmentService departmentService;

    @Autowired
    private Environment environment;

    @Operation(summary = "Obtener todos los departamentos", description = "Devuelve la lista completa de departamentos sin empleados")
    @GetMapping("/departments")
    public List<Department> getAllDepartments() {
        log.info("🌐 GET /departments");
        return departmentService.getAllDepartments();
    }

    @Operation(summary = "Obtener departamento con empleados", description = "Devuelve un departamento específico con sus empleados")
    @GetMapping("/departments/{id}")
    public Department getDepartment(@PathVariable("id") String id) {
        log.info("🌐 GET /departments/{}", id);
        return departmentService.getDepartmentWithEmployees(id);
    }

    @Operation(summary = "Obtener departamentos por organización", description = "Devuelve los departamentos de una organización específica")
    @GetMapping("/departments/organization/{organizationId}")
    public List<Department> getDepartmentsByOrganization(@PathVariable("organizationId") String organizationId) {
        log.info("🌐 GET /departments/organization/{}", organizationId);
        return departmentService.getDepartmentsByOrganization(organizationId);
    }

    @GetMapping("/secrets/check")
    public Map<String, Object> checkSecrets(
            @Value("${jwt.secret:NOT_SET}") String jwtSecret,
            @Value("${api.key:NOT_SET}") String apiKey
    ) {
        Map<String, Object> response = new HashMap<>();

        String[] activeProfiles = environment.getActiveProfiles();
        String profilesString = String.join(",", activeProfiles);
        boolean isLocalProfile = isLocalDevelopment(activeProfiles);

        response.put("activeProfiles", profilesString);
        response.put("environment", isLocalProfile ? "local-development" : "kubernetes");
        response.put("jwtSecretConfigured", !jwtSecret.equals("NOT_SET"));
        response.put("apiKeyConfigured", !apiKey.equals("NOT_SET"));

        // Añadir secrets según el perfil
        addSecretToResponse(response, "jwtSecret", jwtSecret, isLocalProfile);
        addSecretToResponse(response, "apiKey", apiKey, isLocalProfile);

        return response;
    }

    /**
     * Detecta si estamos en desarrollo local (sin Kubernetes)
     */
    private boolean isLocalDevelopment(String[] activeProfiles) {
        List<String> profiles = Arrays.asList(activeProfiles);
        return profiles.contains("local") && !profiles.contains("k8s");
    }

    /**
     * Añade el secret a la respuesta:
     * - En local: valor completo
     * - En kubernetes: solo preview
     */
    private void addSecretToResponse(Map<String, Object> response,
                                     String key,
                                     String value,
                                     boolean showFull) {
        if (!value.equals("NOT_SET")) {
            if (showFull) {
                response.put(key, value);
            } else {
                response.put(key + "Preview", value.substring(0, Math.min(3, value.length())) + "...");
            }
        }
    }
}