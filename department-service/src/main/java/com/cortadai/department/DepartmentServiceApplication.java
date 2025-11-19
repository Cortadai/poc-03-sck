package com.cortadai.department;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;

/**
 * 🏢 DEPARTMENT SERVICE - Servicio de Gestión de Departamentos
 *
 * Microservicio intermedio que gestiona departamentos y coordina con el servicio de empleados.
 * Implementa patrones de resiliencia (Circuit Breaker) para manejar fallos de servicios dependientes.
 *
 * CARACTERÍSTICAS:
 * - Gestión de departamentos por organización
 * - Integración con Employee Service vía OpenFeign
 * - Circuit Breaker con Resilience4j para tolerancia a fallos
 * - Fallback automático cuando employee-service no está disponible
 * - Documentación API con Swagger/OpenAPI
 *
 * ARQUITECTURA:
 * - Puerto: 8082
 * - DEPENDE DE: employee-service (vía Feign)
 * - ES LLAMADO POR: organization-service, gateway
 *
 * ESTRUCTURA DE PAQUETES:
 * - com.cortadai.department.controller → Controladores REST
 * - com.cortadai.department.service → Servicios de negocio
 * - com.cortadai.department.model → Modelos de dominio
 * - com.cortadai.department.client → Clientes Feign
 *
 * FLUJO DE DATOS:
 * Gateway → Department Service → Employee Service
 *
 * @author POC-03-SCK Team
 * @version 1.0.0
 */
@SpringBootApplication
/**
 * @EnableDiscoveryClient habilita el cliente de descubrimiento de servicios.
 * Permite que este servicio:
 * 1. Se registre en Kubernetes para ser descubierto por otros
 * 2. Pueda descubrir otros servicios (como employee-service)
 */
@EnableDiscoveryClient
/**
 * @EnableFeignClients activa OpenFeign para comunicación declarativa entre microservicios.
 *
 * FUNCIONAMIENTO:
 * - Escanea el paquete actual buscando interfaces anotadas con @FeignClient
 * - Crea implementaciones automáticas de esos clientes REST
 * - En este servicio: EmployeeClient para llamar a employee-service
 *
 * RESOLUCIÓN DE SERVICIOS:
 * - Modo LOCAL: URL explícita en application-local.yml (http://localhost:8081)
 * - Modo K8S: Service Discovery resuelve "employee" → employee.default.svc.cluster.local:8081
 */
@EnableFeignClients
public class DepartmentServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(DepartmentServiceApplication.class, args);
    }

}
