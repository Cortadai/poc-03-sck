# ==========================================
# Dockerfile - Employee Service (Simple)
# ==========================================
FROM eclipse-temurin:21-jre-alpine

WORKDIR /app

# Copiar el JAR compilado
COPY target/employee-service-1.0.0.jar app.jar

# Configurar perfil de Kubernetes por defecto
ENV SPRING_PROFILES_ACTIVE=local-k8s

# Health check
HEALTHCHECK --interval=30s --timeout=3s --start-period=40s --retries=3 \
  CMD wget --no-verbose --tries=1 --spider http://localhost:8081/actuator/health || exit 1

# Exponer puerto
EXPOSE 8081

# Ejecutar la aplicación
ENTRYPOINT ["java", "-jar", "app.jar"]
