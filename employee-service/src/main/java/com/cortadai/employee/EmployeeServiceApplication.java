package com.cortadai.employee;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * 🚀 EMPLOYEE SERVICE - Servicio de Gestión de Empleados
 *
 * Este es un microservicio "hoja" (leaf service) que no depende de ningún otro servicio.
 * Proporciona operaciones CRUD básicas para empleados y es consumido por otros servicios.
 *
 * CARACTERÍSTICAS:
 * - Servicio RESTful para gestión de empleados
 * - Descubrimiento de servicios mediante Spring Cloud Kubernetes
 * - Métricas personalizadas con Micrometer
 * - Health checks personalizados
 * - Documentación automática con OpenAPI/Swagger
 * - Trazabilidad distribuida con Zipkin
 *
 * ARQUITECTURA:
 * - Puerto: 8081
 * - NO llama a otros servicios (leaf service)
 * - ES llamado por: department-service, organization-service
 *
 * ESTRUCTURA DE PAQUETES:
 * - com.cortadai.employee.controller → Controladores REST
 * - com.cortadai.employee.model → Modelos de dominio
 * - com.cortadai.employee.metrics → Métricas personalizadas
 * - com.cortadai.employee.health → Health indicators
 *
 * @author POC-03-SCK Team
 * @version 1.0.0
 */
@SpringBootApplication
/**
 * @EnableDiscoveryClient activa el cliente de descubrimiento de servicios.
 *
 * FUNCIONAMIENTO:
 * - En modo LOCAL: Deshabilitado (spring.cloud.kubernetes.discovery.enabled=false)
 * - En modo K8S: Habilitado, permite que otros servicios nos descubran vía Kubernetes DNS
 *
 * Este servicio se registra con el nombre definido en spring.application.name=employee
 * y puede ser descubierto en: employee.default.svc.cluster.local:8081
 */
@EnableDiscoveryClient
public class EmployeeServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(EmployeeServiceApplication.class, args);
    }

}
