package com.cortadai.department.controller;

import com.cortadai.department.model.Department;
import com.cortadai.department.service.DepartmentService;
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

/**
 * 🎮 Controlador REST para operaciones de Departamentos
 *
 * Expone endpoints HTTP para gestionar departamentos y demuestra
 * el uso de Circuit Breaker en operaciones que dependen de otros servicios.
 *
 * ENDPOINTS DISPONIBLES:
 * - GET /departments                              → Todos los departamentos
 * - GET /departments/{id}                         → Departamento con empleados (usa CB)
 * - GET /departments/organization/{organizationId} → Departamentos por organización
 * - GET /secrets/check                            → Verificar configuración de secrets
 *
 * COMPORTAMIENTO CON CIRCUIT BREAKER:
 * El endpoint GET /departments/{id} llama a employee-service.
 * Si ese servicio falla:
 * - Las primeras llamadas intentarán conectar y fallarán
 * - Después de varios fallos, el CB se abre
 * - Las siguientes llamadas van directo al fallback (fast-fail)
 * - El cliente recibe departamento sin empleados + mensaje de error
 *
 * SWAGGER UI:
 * Accede a http://localhost:8082/swagger-ui.html para documentación interactiva.
 *
 * @see DepartmentService - Contiene lógica de negocio y Circuit Breaker
 */
@RestController
@Tag(name = "Department", description = "API de gestión de departamentos")
public class DepartmentController {

    private static final Logger log = LoggerFactory.getLogger(DepartmentController.class);

    /** Servicio con lógica de negocio y Circuit Breaker */
    @Autowired
    private DepartmentService departmentService;

    /**
     * Environment de Spring para acceder a perfiles activos.
     * Usado en /secrets/check para determinar si mostrar secrets completos.
     */
    @Autowired
    private Environment environment;

    /**
     * Obtiene todos los departamentos sin cargar empleados.
     *
     * Operación simple sin dependencias externas (no usa Circuit Breaker).
     * Útil para listar departamentos rápidamente.
     *
     * @return Lista de departamentos básicos
     */
    @Operation(summary = "Obtener todos los departamentos", description = "Devuelve la lista completa de departamentos sin empleados")
    @GetMapping("/departments")
    public List<Department> getAllDepartments() {
        log.info("🌐 GET /departments");
        return departmentService.getAllDepartments();
    }

    /**
     * Obtiene un departamento específico con sus empleados.
     *
     * CIRCUIT BREAKER ACTIVO:
     * Este endpoint llama a employee-service para cargar empleados.
     * Si employee-service falla:
     * - Respuesta normal: {"id":"1", "name":"Ingeniería", "employees":[...], "message":null}
     * - Respuesta fallback: {"id":"1", "name":"Ingeniería", "employees":[], "message":"⚠️..."}
     *
     * PROBAR CIRCUIT BREAKER:
     * 1. Detener employee-service
     * 2. Llamar GET /departments/1 varias veces
     * 3. Observar cómo el mensaje cambia cuando el CB se abre
     *
     * @param id ID del departamento
     * @return Departamento con empleados (o vacío si hay error)
     */
    @Operation(summary = "Obtener departamento con empleados", description = "Devuelve un departamento específico con sus empleados")
    @GetMapping("/departments/{id}")
    public Department getDepartment(@PathVariable("id") String id) {
        log.info("🌐 GET /departments/{}", id);
        return departmentService.getDepartmentWithEmployees(id);
    }

    /**
     * Obtiene departamentos filtrados por organización.
     *
     * Este endpoint es llamado por organization-service vía DepartmentClient
     * para obtener los departamentos de una organización específica.
     *
     * NOTA: Los departamentos devueltos NO incluyen empleados.
     * El llamador debe cargarlos por separado si los necesita.
     *
     * @param organizationId ID de la organización
     * @return Lista de departamentos de esa organización
     */
    @Operation(summary = "Obtener departamentos por organización", description = "Devuelve los departamentos de una organización específica")
    @GetMapping("/departments/organization/{organizationId}")
    public List<Department> getDepartmentsByOrganization(@PathVariable("organizationId") String organizationId) {
        log.info("🌐 GET /departments/organization/{}", organizationId);
        return departmentService.getDepartmentsByOrganization(organizationId);
    }

    /**
     * Endpoint de diagnóstico para verificar configuración de secrets.
     *
     * PROPÓSITO:
     * Permite verificar que los secrets (JWT, API Key) están correctamente
     * configurados sin exponer sus valores completos en producción.
     *
     * COMPORTAMIENTO:
     * - En perfil LOCAL: Muestra valores completos (para debugging)
     * - En perfil K8S: Muestra solo preview (primeros 3 caracteres)
     *
     * EJEMPLO DE RESPUESTA:
     * {
     *   "activeProfiles": "local",
     *   "environment": "local-development",
     *   "jwtSecretConfigured": true,
     *   "jwtSecret": "mi-secret-completo",  // Solo en local
     *   "apiKeyConfigured": true,
     *   "apiKey": "mi-api-key"              // Solo en local
     * }
     *
     * @param jwtSecret Secret JWT inyectado desde configuración
     * @param apiKey API Key inyectada desde configuración
     * @return Mapa con estado de configuración de secrets
     */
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

        // Añadir secrets según el perfil (completos en local, preview en k8s)
        addSecretToResponse(response, "jwtSecret", jwtSecret, isLocalProfile);
        addSecretToResponse(response, "apiKey", apiKey, isLocalProfile);

        return response;
    }

    /**
     * Determina si estamos en desarrollo local (sin Kubernetes).
     *
     * LÓGICA:
     * - Perfil "local" activo Y no "k8s" → Es desarrollo local
     * - Cualquier otra combinación → Es Kubernetes
     *
     * @param activeProfiles Perfiles activos de Spring
     * @return true si es desarrollo local
     */
    private boolean isLocalDevelopment(String[] activeProfiles) {
        List<String> profiles = Arrays.asList(activeProfiles);
        return profiles.contains("local") && !profiles.contains("k8s");
    }

    /**
     * Añade un secret a la respuesta con protección según entorno.
     *
     * SEGURIDAD:
     * - En local: Muestra valor completo para facilitar debugging
     * - En Kubernetes: Muestra solo preview (ej: "myS...") para verificar
     *   que está configurado sin exponer el valor real
     *
     * @param response Mapa de respuesta a modificar
     * @param key Nombre del secret
     * @param value Valor del secret
     * @param showFull true para mostrar completo, false para preview
     */
    private void addSecretToResponse(Map<String, Object> response,
                                     String key,
                                     String value,
                                     boolean showFull) {
        if (!value.equals("NOT_SET")) {
            if (showFull) {
                response.put(key, value);
            } else {
                // Mostrar solo primeros 3 caracteres + "..."
                response.put(key + "Preview", value.substring(0, Math.min(3, value.length())) + "...");
            }
        }
    }
}
