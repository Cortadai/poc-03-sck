# Spring Cloud Kubernetes desde Cero

## Parte 5: Hoja de Ruta Práctica + Resumen

Ahora que entiendes los conceptos, aquí hay una ruta estructurada para dominar realmente Spring Cloud Kubernetes.

---

## Resumen Visual: Todo Junto

```
┌────────────────────────────────────────────────────────────────────────┐
│                     SPRING CLOUD KUBERNETES                            │
├────────────────────────────────────────────────────────────────────────┤
│                                                                        │
│  ┌─────────────────────────────────────────────────────────────┐    │
│  │ 1. CONFIG MANAGEMENT (Parte 2)                              │    │
│  ├─────────────────────────────────────────────────────────────┤    │
│  │                                                             │    │
│  │  ConfigMap ────┐                                           │    │
│  │                ├──> Spring Cloud Kubernetes Config ──> @Value   │
│  │  Secret ───────┘                                           │    │
│  │                                                             │    │
│  │  Cómo funciona:                                            │    │
│  │  spring.application.name = "employee"                     │    │
│  │           ↓                                                 │    │
│  │  Busca ConfigMap/Secret con nombre "employee"            │    │
│  │           ↓                                                 │    │
│  │  Spring carga esas propiedades automáticamente            │    │
│  │                                                             │    │
│  └─────────────────────────────────────────────────────────────┘    │
│                                                                        │
│  ┌─────────────────────────────────────────────────────────────┐    │
│  │ 2. SERVICE DISCOVERY (Parte 3)                              │    │
│  ├─────────────────────────────────────────────────────────────┤    │
│  │                                                             │    │
│  │  Service kubernetes ──┐                                    │    │
│  │  (DNS: employee)      ├──> Spring Cloud Kubernetes    │    │
│  │                       │    Discovery + OpenFeign      │    │
│  │                       └──> @FeignClient(name="employee") │    │
│  │                                                             │    │
│  │  Cómo funciona:                                            │    │
│  │  @FeignClient(name = "employee")                          │    │
│  │           ↓                                                 │    │
│  │  Spring pregunta: ¿Dónde está el servicio "employee"? │    │
│  │           ↓                                                 │    │
│  │  Kubernetes: "Está en 10.0.0.5:8080"                     │    │
│  │           ↓                                                 │    │
│  │  OpenFeign conecta automáticamente                        │    │
│  │                                                             │    │
│  └─────────────────────────────────────────────────────────────┘    │
│                                                                        │
│  ┌─────────────────────────────────────────────────────────────┐    │
│  │ 3. TESTING (Parte 4)                                        │    │
│  ├─────────────────────────────────────────────────────────────┤    │
│  │                                                             │    │
│  │  ┌─ Mock Server (Rápido)                                  │    │
│  │  │  └─ Simula API Kubernetes localmente                 │    │
│  │  │                                                         │    │
│  │  └─ k3s Real (Realista)                                  │    │
│  │     └─ Corre un cluster real en Docker                  │    │
│  │                                                             │    │
│  └─────────────────────────────────────────────────────────────┘    │
│                                                                        │
└────────────────────────────────────────────────────────────────────────┘
```

---

## La Clave: El Contrato entre Spring y Kubernetes

Todo funciona porque existe un **contrato simple**:

```
┌──────────────────────────────────────────────────────────────┐
│ CONTRATO DE NAMING                                          │
├──────────────────────────────────────────────────────────────┤
│                                                              │
│ En tu application.yml:                                      │
│ spring.application.name = "mi-app"                         │
│                                                              │
│ En Kubernetes DEBE existir:                                 │
│ - ConfigMap con name: "mi-app"                             │
│ - Secret con name: "mi-app" (opcional)                     │
│ - Service con name: "mi-app" (para OpenFeign)             │
│                                                              │
│ Si el nombre NO coincide → Spring no encontrará nada       │
│ Es el único contrato. Todo lo demás es detalles.           │
│                                                              │
└──────────────────────────────────────────────────────────────┘
```

---

## Ruta de Aprendizaje Recomendada

### Semana 1: Fundamentos

#### Día 1-2: Conceptos
- [ ] Leer la Parte 1 (Conceptos Fundamentales)
- [ ] Entender:
  - Qué es un ConfigMap vs Secret
  - Por qué el nombre debe coincidir
  - Cómo Kubernetes monta certificados en pods
  - Qué es RBAC y por qué es importante

#### Día 3-4: Primer Proyecto
- [ ] Seguir la Parte 2 (Primer Proyecto)
- [ ] Crear un proyecto Spring Boot mínimo
- [ ] Crear manifests Kubernetes (ConfigMap, Secret, Deployment)
- [ ] Desplegar en Minikube
- [ ] Verificar que Spring lee la configuración
- [ ] Cambiar el ConfigMap y recargar (sin recompiler JAR)

**Objetivo:** Entender el ciclo: cambio → kubectl apply → app recarga

#### Día 5: Service Discovery
- [ ] Leer la Parte 3 (Service Discovery)
- [ ] Crear dos servicios (Employee, Department)
- [ ] Hacer que uno llame al otro
- [ ] Verificar que OpenFeign descubre el servicio

### Semana 2: Profundizar

#### Día 6-7: Testing
- [ ] Leer la Parte 4 (Testing)
- [ ] Configurar pruebas con Mock Server
- [ ] Configurar pruebas con k3s
- [ ] Entender qué hace cada uno
- [ ] Escribir tests de integración

#### Día 8-10: Casos Reales
- [ ] Agregar base de datos (MongoDB en ConfigMap)
- [ ] Agregar resilencia (Circuit Breaker)
- [ ] Agregar health checks
- [ ] Agregar métricas (Actuator)

---

## Checklist: ¿Dominas Spring Cloud Kubernetes?

### Nivel 1: Básico ✓
- [ ] Entiendo qué es un ConfigMap y cómo Spring lo carga
- [ ] Entiendo qué es un Secret y cómo Spring lo usa
- [ ] He deployado una app con ConfigMap en Kubernetes
- [ ] He visto la app leer configuración desde ConfigMap
- [ ] Entiendo por qué el nombre de ConfigMap debe coincidir con spring.application.name

### Nivel 2: Intermedio ✓
- [ ] He usado OpenFeign para llamar entre servicios
- [ ] He visto cómo Kubernetes resuelve nombres de servicios
- [ ] He creado manifests YAML para múltiples servicios
- [ ] He deployado con Skaffold o similar
- [ ] Entiendo RBAC y qué permisos necesita mi app

### Nivel 3: Avanzado ✓
- [ ] He escrito tests con Mock Server
- [ ] He escrito tests con k3s real
- [ ] He debuggeado qué hace Spring Cloud Kubernetes
- [ ] He implementado hot reload de ConfigMaps
- [ ] He integrado con service mesh (o entiendo por qué no usarlo)

---

## Ejercicios Progresivos

### Ejercicio 1: ConfigMap Básico
**Objetivo:** Leer configuración desde Kubernetes

```
1. Crear app Spring Boot simple
2. Agregar spring-cloud-starter-kubernetes-fabric8-all
3. Crear ConfigMap en Kubernetes
4. Verificar que Spring lee las propiedades
5. Cambiar ConfigMap, recargar, verificar cambios
```

**Tiempo:** 30 minutos
**Resultado:** Entiende config management

---

### Ejercicio 2: Dos Servicios Comunicándose
**Objetivo:** Service Discovery + OpenFeign

```
1. Crear dos Spring Boot apps (employee, department)
2. Agregar OpenFeign a department
3. Crear Services en Kubernetes
4. Department llama a Employee
5. Verificar que funciona
```

**Tiempo:** 1 hora
**Resultado:** Entiende service discovery

---

### Ejercicio 3: Test Completo
**Objetivo:** Testing automático

```
1. Escribir test con Mock Server
2. Verificar que ConfigMap se carga
3. Verificar que Service se descubre
4. Cambiar test a usar k3s real
5. Comparar tiempos y precisión
```

**Tiempo:** 1.5 horas
**Resultado:** Puedes confiar en tus tests

---

### Ejercicio 4: Caso Real
**Objetivo:** Todo junto

```
1. Crear 3 servicios (employee, department, organization)
2. Organización → Departamento → Empleado (llamadas anidadas)
3. MongoDB en un ConfigMap
4. Health checks para Kubernetes
5. Tests completos
6. Deploy con Skaffold
```

**Tiempo:** 3 horas
**Resultado:** Listo para producción

---

## Problemas Comunes y Soluciones

### Problema 1: "Connection refused" al test
```
Causa: Spring intenta conectarse a Kubernetes real (no está corriendo)
Solución: 
  1. Agregar @SpringBootTest(properties = {...})
  2. Agregar @EnableKubernetesMockClient
  3. O usar Testcontainers k3s
```

### Problema 2: ConfigMap no se carga
```
Causa: Nombre de ConfigMap NO coincide con spring.application.name
Solución:
  application.yml:
    spring.application.name: "my-app"
  
  ConfigMap:
    metadata.name: "my-app"  ← EXACTAMENTE igual
```

### Problema 3: OpenFeign no descubre servicio
```
Causa: No hay Service en Kubernetes con ese nombre
       O el name en @FeignClient es incorrecto
       O no está en el mismo namespace

Solución:
  1. Verificar: kubectl get svc
  2. Nombre en @FeignClient debe coincidir
  3. Verificar namespace en properties
  4. Activar all-namespaces si está en otro namespace:
     spring.cloud.kubernetes.discovery.all-namespaces: true
```

### Problema 4: Permisos insuficientes (RBAC)
```
Síntomas: "Forbidden" cuando intenta leer ConfigMap
Causa: ServiceAccount sin permisos

Solución:
  kubectl apply -f rbac.yaml con ClusterRole que tenga:
  - resources: ["configmaps", "secrets", "services"]
    verbs: ["get", "list", "watch"]
```

### Problema 5: Secret no se carga
```
Causa: SPRING_CLOUD_KUBERNETES_SECRETS_ENABLEAPI != true

Solución: En tu Deployment env:
  - name: SPRING_CLOUD_KUBERNETES_SECRETS_ENABLEAPI
    value: "true"
```

---

## Hoja de Trucos: Comandos Útiles

```bash
# Crear ConfigMap desde línea de comandos
kubectl create configmap my-config --from-literal=key1=value1

# Ver ConfigMap
kubectl get configmap
kubectl describe configmap my-config

# Cambiar ConfigMap (edit)
kubectl edit configmap my-config

# Ver logs de un pod
kubectl logs -f pod/my-app-xxxxx

# Port-forward para debugging
kubectl port-forward svc/my-app 8080:8080

# Entrar en el contenedor (debug)
kubectl exec -it pod/my-app-xxxxx -- /bin/sh

# Ver todos los recursos
kubectl get all

# Limpiar todo
kubectl delete all --all  # ¡CUIDADO! Elimina todo en el namespace
```

---

## Lo Más Importante (TL;DR)

1. **Naming es TODO**: spring.application.name debe coincidir con ConfigMap/Secret
2. **RBAC es necesario**: Tu app necesita permisos para leer de la API
3. **DNS automático**: Kubernetes resuelve nombres de servicios automáticamente
4. **Testing**: Mock Server para rápido, k3s para confiabilidad
5. **Simplicidad**: No necesitas Eureka, Config Server, ni Consul

---

## Próximos Pasos Después de Dominar Esto

Una vez que domines Spring Cloud Kubernetes, puedes explorar:

1. **Service Mesh (Istio/Linkerd)**
   - Control del tráfico más avanzado
   - Retry policies automáticas
   - Tracing distribuido

2. **GitOps (ArgoCD/Flux)**
   - Cambios de config → GitHub → automático deploy
   - Versionado de todos los cambios

3. **Security**
   - Secrets encriptados en etcd
   - Network Policies
   - Pod Security Standards

4. **Observabilidad**
   - Prometheus (métricas)
   - ELK/Loki (logs)
   - Jaeger (tracing)

5. **Ingress + Gateway**
   - Exponer múltiples servicios públicamente
   - API Gateway avanzado

---

## Recursos Recomendados

**Documentación oficial:**
- https://spring.io/projects/spring-cloud-kubernetes
- https://kubernetes.io/docs/ (Kubernetes en sí)

**Artículos de referencia:**
- Piotr Minkowski (que leíste): Excelente para casos prácticos
- Spring Blog: Posts oficiales de Spring Cloud Kubernetes

**Comunidad:**
- Spring Community Slack
- Stack Overflow tag: spring-cloud-kubernetes

**Para experimentar:**
- Minikube (desarrollo local)
- k3s (desarrollo local más ligero)
- KinD (Kubernetes in Docker)
- Docker Desktop con Kubernetes

---

## Conclusión

Spring Cloud Kubernetes no es complicado. Es:

1. **ConfigMaps** → Tu configuración en Kubernetes (no en JAR)
2. **Secrets** → Lo sensible protegido
3. **Service Discovery** → DNS automático (Kubernetes lo hace)
4. **OpenFeign** → Llamadas HTTP declarativas entre servicios

Eso es. Todo lo demás son detalles de YAML, RBAC, y testing.

Una vez que lo entiendas, verás que:
- Es más simple que Eureka + Config Server
- Aprovecha Kubernetes nativo
- Scales automáticamente con tu cluster

**Tu próximo paso:** Elige el Ejercicio 1, hazlo, y cuéntame qué ves. Estaré aquí para cualquier pregunta sobre qué pasa internamente.

¡Adelante! 🚀
