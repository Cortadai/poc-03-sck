package com.cortadai.admin;

import de.codecentric.boot.admin.server.config.EnableAdminServer;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * 📊 ADMIN SERVICE - Dashboard de Monitorización Centralizada
 *
 * Servicio de administración basado en Spring Boot Admin que proporciona una interfaz web
 * para monitorizar y gestionar todos los microservicios de la arquitectura en tiempo real.
 *
 * CAPACIDADES:
 * - 👀 Vista consolidada del estado de todos los servicios
 * - 💚 Health checks en tiempo real (UP, DOWN, DEGRADED)
 * - 📈 Métricas JVM: memoria, threads, garbage collection
 * - 📋 Logs en vivo de cualquier servicio
 * - 🔍 Detalles de configuración y propiedades
 * - ⚙️ Gestión de endpoints actuator
 * - 🎯 Historial de cambios de estado
 *
 * ARQUITECTURA:
 * - Puerto: 9090
 * - UI Web: http://localhost:9090 o http://admin:9090 (en K8s)
 * - Descubre servicios automáticamente vía Service Discovery
 * - Los servicios se registran automáticamente si tienen spring-boot-admin-starter-client
 *
 * DESCUBRIMIENTO DE SERVICIOS:
 * En modo K8s con @EnableDiscoveryClient:
 * 1. Admin Service descubre todos los servicios registrados en Kubernetes
 * 2. Lee sus endpoints /actuator/health, /actuator/info, etc.
 * 3. Recopila métricas y logs periódicamente
 * 4. Muestra todo en un dashboard unificado
 *
 * NOTA: Este servicio es opcional y se usa principalmente para desarrollo y debugging.
 * En producción se prefieren herramientas como Grafana/Prometheus.
 *
 * @author POC-03-SCK Team
 * @version 1.0.0
 */
@SpringBootApplication
/**
 * @EnableAdminServer activa el servidor de Spring Boot Admin.
 *
 * Esta anotación configura:
 * - UI web para visualización
 * - Endpoints para recibir registros de clientes
 * - Polling automático de health y métricas
 * - Notificaciones cuando servicios cambian de estado
 */
@EnableAdminServer
/**
 * @EnableDiscoveryClient permite que Admin Server descubra automáticamente
 * todos los servicios registrados en Kubernetes sin configuración manual.
 *
 * VENTAJA: No necesitas configurar manualmente cada servicio, el admin server
 * los encuentra automáticamente si están en el mismo namespace de Kubernetes.
 */
@EnableDiscoveryClient
public class AdminServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(AdminServiceApplication.class, args);
    }

}
