package com.cortadai.gateway.filter;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 🔍 Filtro de logging para todas las peticiones del Gateway
 *
 * Este filtro intercepta TODAS las peticiones HTTP que pasan por el Gateway,
 * registrando información útil para debugging y monitoreo.
 *
 * INFORMACIÓN REGISTRADA:
 * - Entrada: Método HTTP y path de la petición
 * - Salida: Código de estado y tiempo de respuesta en ms
 *
 * EJEMPLO DE LOGS:
 * 10:23:45 INFO  🌐 Gateway recibe: GET /employees
 * 10:23:45 INFO  ✅ Gateway responde: GET /employees → 200 (45ms)
 *
 * ORDEN DE EJECUCIÓN:
 * @Order(1) significa que este filtro se ejecuta muy temprano en la cadena.
 * Valores más bajos = más prioridad.
 *
 * USO DEL PATRÓN FILTER CHAIN:
 * 1. LoggingFilter intercepta la petición entrante (log entrada)
 * 2. Llama a chain.doFilter() para continuar al siguiente filtro/servlet
 * 3. Cuando la respuesta vuelve, registra el resultado (log salida)
 *
 * BENEFICIOS:
 * - Centraliza el logging en el punto de entrada
 * - No necesitas log en cada controlador de cada servicio
 * - Incluye tiempo de respuesta automáticamente
 * - Los logs incluyen traceId/spanId para correlación
 *
 * BLOQUE FINALLY:
 * El log de respuesta está en finally para asegurarse de que se ejecuta
 * incluso si hay excepciones durante el procesamiento.
 */
@Component
@Order(1)
public class LoggingFilter implements Filter {

    private static final Logger log = LoggerFactory.getLogger(LoggingFilter.class);

    /**
     * Método principal del filtro que intercepta cada petición.
     *
     * FLUJO:
     * Request → doFilter → Controller → Service → ... → Response
     *           ↓                                        ↑
     *      (log entrada)                            (log salida)
     *
     * @param request Petición HTTP entrante
     * @param response Respuesta HTTP a enviar
     * @param chain Cadena de filtros restantes
     */
    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {

        // Castear a HttpServlet para acceder a métodos HTTP específicos
        HttpServletRequest httpRequest = (HttpServletRequest) request;
        HttpServletResponse httpResponse = (HttpServletResponse) response;

        // Extraer información de la petición
        String method = httpRequest.getMethod();
        String path = httpRequest.getRequestURI();

        // LOG DE ENTRADA: Registrar petición recibida
        log.info("🌐 Gateway recibe: {} {}", method, path);

        // Marcar tiempo de inicio para calcular duración
        long startTime = System.currentTimeMillis();

        try {
            // Continuar con la cadena de filtros (y eventualmente el controlador)
            // Todo el procesamiento del request ocurre aquí
            chain.doFilter(request, response);
        } finally {
            // LOG DE SALIDA: Siempre se ejecuta, incluso con excepciones
            long duration = System.currentTimeMillis() - startTime;
            int statusCode = httpResponse.getStatus();

            log.info("✅ Gateway responde: {} {} → {} ({}ms)",
                    method, path, statusCode, duration);
        }
    }
}
