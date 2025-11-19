package com.cortadai.organization;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;

/**
 * 🏛️ ORGANIZATION SERVICE - Servicio de Gestión de Organizaciones
 *
 * Microservicio de nivel superior que orquesta y agrega datos de múltiples servicios.
 * Este servicio es el más complejo de la arquitectura, ya que coordina llamadas a
 * department-service y employee-service para construir una vista completa de la organización.
 *
 * CARACTERÍSTICAS:
 * - Gestión de organizaciones con sus departamentos y empleados
 * - Integración con Department Service y Employee Service vía OpenFeign
 * - Circuit Breakers en cascada para cada servicio dependiente
 * - Degradación elegante: retorna datos parciales si algún servicio falla
 * - Documentación completa con Swagger/OpenAPI
 *
 * ARQUITECTURA:
 * - Puerto: 8083
 * - DEPENDE DE: department-service, employee-service (ambos vía Feign)
 * - ES LLAMADO POR: gateway
 *
 * ESTRUCTURA DE PAQUETES:
 * - com.cortadai.organization.controller → Controladores REST
 * - com.cortadai.organization.service → Servicios de negocio
 * - com.cortadai.organization.model → Modelos de dominio
 * - com.cortadai.organization.client → Clientes Feign
 *
 * FLUJO DE DATOS (Cascada):
 * Gateway → Organization Service → Department Service → Employee Service
 *                                ↘ Employee Service (directo)
 *
 * CIRCUIT BREAKERS:
 * - CB para department-service: Protege llamadas al servicio de departamentos
 * - CB para employee-service: Protege llamadas directas a empleados
 * - Si un servicio falla → Respuesta degradada con mensaje informativo
 *
 * @author POC-03-SCK Team
 * @version 1.0.0
 */
@SpringBootApplication
/**
 * @EnableDiscoveryClient permite que este servicio participe en service discovery.
 * Al ser el servicio de más alto nivel, principalmente necesita descubrir otros servicios,
 * aunque también se registra para ser accesible vía gateway.
 */
@EnableDiscoveryClient
/**
 * @EnableFeignClients habilita múltiples clientes Feign en este servicio.
 *
 * CLIENTES CONFIGURADOS:
 * - DepartmentClient: Para llamadas a department-service
 * - EmployeeClient: Para llamadas directas a employee-service
 *
 * Ambos clientes se benefician de:
 * - Service Discovery automático en Kubernetes
 * - Load balancing a nivel de K8s Service
 * - Propagación automática de trazas (traceId/spanId)
 * - Timeouts configurables
 */
@EnableFeignClients
public class OrganizationServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(OrganizationServiceApplication.class, args);
    }

}
