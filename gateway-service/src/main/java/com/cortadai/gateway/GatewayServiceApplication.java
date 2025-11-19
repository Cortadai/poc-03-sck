package com.cortadai.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * 🌐 API GATEWAY - Punto de Entrada Único para Todos los Microservicios
 *
 * Gateway centralizado que actúa como única puerta de entrada para todos los clientes externos.
 * Implementa Spring Cloud Gateway en modo MVC (blocking) para simplicidad y compatibilidad.
 *
 * RESPONSABILIDADES:
 * - ✅ Enrutamiento: Dirige peticiones a los microservicios correspondientes
 * - ✅ Filtrado: Aplica filtros globales (logging, seguridad, trazabilidad)
 * - ✅ Load Balancing: Distribuye carga entre réplicas de servicios en K8s
 * - ✅ Punto único de acceso: Simplifica la configuración de clientes
 * - ✅ Observabilidad: Centraliza logging y métricas de entrada
 *
 * ARQUITECTURA:
 * - Puerto: 8080 (ClusterIP) y 30080 (NodePort en K8s para acceso externo)
 * - Es el ÚNICO servicio expuesto externamente
 * - Enruta a: employee-service, department-service, organization-service
 *
 * ESTRUCTURA DE PAQUETES:
 * - com.cortadai.gateway.filter → Filtros HTTP
 * - com.cortadai.gateway.actuator → Endpoints de actuator personalizados
 *
 * RUTAS CONFIGURADAS:
 * - /employees/**     → employee-service:8081
 * - /departments/**   → department-service:8082
 * - /organizations/** → organization-service:8083
 *
 * MODOS DE OPERACIÓN:
 * - LOCAL: Enruta a http://localhost:808X (URLs explícitas)
 * - K8S: Enruta a lb://service-name (Service Discovery + Load Balancing)
 *
 * FILTROS APLICADOS:
 * - LoggingFilter: Registra todas las peticiones y respuestas con detalles
 * - Trace Propagation: Propaga traceId/spanId a servicios downstream
 *
 * @author POC-03-SCK Team
 * @version 1.0.0
 */
@SpringBootApplication
/**
 * @EnableDiscoveryClient activa el cliente de descubrimiento para el gateway.
 *
 * FUNCIONALIDAD EN GATEWAY:
 * - Descubre servicios backend dinámicamente (en modo K8s)
 * - Habilita load balancing con prefijo "lb://" en rutas
 * - Ejemplo: uri: lb://employee → Resuelve múltiples IPs de pods employee
 *
 * BENEFICIOS:
 * - Escalado horizontal transparente: Si hay 3 réplicas de employee, el gateway
 *   distribuirá automáticamente las peticiones entre ellas
 * - Actualización sin downtime: K8s puede rotar pods sin afectar el gateway
 */
@EnableDiscoveryClient
public class GatewayServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(GatewayServiceApplication.class, args);
    }

}
