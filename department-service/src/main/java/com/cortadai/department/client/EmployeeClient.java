package com.cortadai.department.client;

import com.cortadai.department.model.Employee;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

/**
 * 🔗 Cliente Feign para comunicación con Employee Service
 *
 * OpenFeign es una biblioteca declarativa de clientes HTTP que simplifica las llamadas REST
 * entre microservicios. En lugar de escribir código HTTP manualmente, defines una interfaz
 * y Feign genera la implementación automáticamente.
 *
 * CÓMO FUNCIONA:
 * 1. Spring escanea interfaces anotadas con @FeignClient (gracias a @EnableFeignClients)
 * 2. Genera una implementación que hace llamadas HTTP reales
 * 3. Las anotaciones @GetMapping definen qué endpoints llamar
 * 4. Los parámetros se mapean automáticamente a la URL
 *
 * RESOLUCIÓN DE LA URL:
 *
 * Perfil LOCAL (application-local.yml):
 *   spring.cloud.openfeign.client.config.employee.url=http://localhost:8081
 *   → Feign llama directamente a localhost:8081
 *
 * Perfil LOCAL-K8S (application-local-k8s.yml):
 *   No hay URL configurada + Service Discovery habilitado
 *   → "employee" se resuelve vía DNS de Kubernetes
 *   → employee.default.svc.cluster.local:8081
 *   → Si hay múltiples pods, K8s balancea automáticamente
 *
 * TRAZABILIDAD:
 * Feign propaga automáticamente los headers de trazas (traceId, spanId)
 * gracias a la integración con Micrometer. Esto permite seguir una petición
 * a través de múltiples servicios en Zipkin.
 *
 * MANEJO DE ERRORES:
 * Las excepciones de Feign (FeignException) son capturadas por el Circuit Breaker
 * en DepartmentService, que ejecuta el método fallback correspondiente.
 *
 * @see com.cortadai.department.service.DepartmentService#getDepartmentWithEmployees - Usa este cliente con Circuit Breaker
 */
@Service
@FeignClient(name = "employee")
public interface EmployeeClient {

    /**
     * Obtiene todos los empleados del sistema.
     *
     * ENDPOINT LLAMADO: GET http://employee:8081/employees
     *
     * @return Lista completa de empleados
     */
    @GetMapping("/employees")
    List<Employee> getAllEmployees();

    /**
     * Obtiene empleados filtrados por departamento.
     *
     * ENDPOINT LLAMADO: GET http://employee:8081/employees/department/{departmentId}
     *
     * Este es el método principal usado por DepartmentService para cargar
     * los empleados de cada departamento.
     *
     * @param departmentId ID del departamento a consultar
     * @return Lista de empleados del departamento (puede estar vacía)
     */
    @GetMapping("/employees/department/{departmentId}")
    List<Employee> getEmployeesByDepartment(@PathVariable("departmentId") String departmentId);
}
