# Spring Cloud Kubernetes desde Cero

## Parte 1: Conceptos Fundamentales

### ¿Qué es Spring Cloud Kubernetes?

Spring Cloud Kubernetes es un proyecto que integra Kubernetes nativamente en Spring Boot. En lugar de usar herramientas como Eureka (para service discovery) o Spring Cloud Config Server (para configuración centralizada), **utilizas los recursos nativos de Kubernetes**: Services, ConfigMaps y Secrets.

### El Problema que Resuelve

Imagina que tienes una aplicación Spring Boot tradicional en Kubernetes:

```
Sin Spring Cloud Kubernetes:
┌─────────────────────────────────────────┐
│  Mi App Spring Boot                     │
├─────────────────────────────────────────┤
│  • Necesito descubrir dónde está        │
│    el servicio de empleados             │
│  • Necesito leer mi configuración       │
│  • Necesito acceder a mis secrets       │
│  • ¿Dónde obtengo todo esto?            │
└─────────────────────────────────────────┘

Opción 1: Hardcodear IPs y valores → Frágil
Opción 2: Usar Eureka + Config Server → Complejidad extra
Opción 3: Usar variables de entorno → Limitado
```

Con Spring Cloud Kubernetes:

```
Con Spring Cloud Kubernetes:
┌──────────────────────────────────────────────────────┐
│  Mi App Spring Boot + Spring Cloud Kubernetes        │
├──────────────────────────────────────────────────────┤
│                                                      │
│  Spring Cloud Kubernetes                            │
│  ├─ Habla con la API de Kubernetes                 │
│  ├─ Lee ConfigMaps automáticamente                 │
│  ├─ Lee Secrets automáticamente                    │
│  └─ Descubre servicios en el cluster               │
│                                                      │
└──────────────────────────────────────────────────────┘
           ↓ (comunica con)
┌──────────────────────────────────────────┐
│  API de Kubernetes                       │
├──────────────────────────────────────────┤
│  • ConfigMaps (configuración)            │
│  • Secrets (datos sensibles)             │
│  • Services (descubrimiento)             │
│  • Pods (información de ejecución)       │
└──────────────────────────────────────────┘
```

### Los Tres Pilares

#### 1. ConfigMap - Configuración
Un ConfigMap es un objeto de Kubernetes que almacena datos **no sensibles** como pares clave-valor.

```yaml
apiVersion: v1
kind: ConfigMap
metadata:
  name: department  # ← IMPORTANTE: Debe coincidir con spring.application.name
  namespace: default
data:
  application.properties: |-
    spring.data.mongodb.host: mongodb
    spring.data.mongodb.port: 27017
    spring.data.mongodb.database: admin
    logging.level.com.example: DEBUG
```

**¿Por qué el nombre coincide con spring.application.name?**

Cuando Spring Cloud Kubernetes inicia, busca un ConfigMap con el nombre de tu aplicación. Es el "contrato" entre Kubernetes y tu app.

#### 2. Secret - Datos Sensibles
Un Secret es similar a un ConfigMap pero para datos sensibles (contraseñas, tokens, credenciales).

```yaml
apiVersion: v1
kind: Secret
metadata:
  name: department  # ← También debe coincidir
  namespace: default
type: Opaque
data:
  spring.data.mongodb.username: cGlvdHI=  # base64: piotr
  spring.data.mongodb.password: UGlvdF8xMjM=  # base64: Piotr_123
```

**¿Por qué base64?**
No es encriptación, es solo codificación. Los Secrets en Kubernetes pueden estar encriptados en la base de datos etcd (si lo configuras), pero eso es otro nivel de seguridad.

#### 3. Service Discovery - Ubicación de Servicios
Una Service de Kubernetes es como un "registro" de dónde están tus pods ejecutándose.

```yaml
apiVersion: v1
kind: Service
metadata:
  name: employee  # ← OpenFeign busca por este nombre
  namespace: default
spec:
  selector:
    app: employee
  ports:
  - port: 8080
    protocol: TCP
  type: ClusterIP
```

Cuando defines un `@FeignClient(name = "employee")`, Spring Cloud Kubernetes:
1. Pregunta a la API de Kubernetes: "¿Dónde está el servicio llamado 'employee'?"
2. Kubernetes responde: "10.0.0.5:8080" (o la IP del Cluster)
3. Tu app conecta ahí automáticamente

### ¿Cómo Accede Spring a la API de Kubernetes?

Cuando tu pod se ejecuta en Kubernetes, el cluster **automáticamente** monta certificados y tokens en cada contenedor:

```
Dentro del contenedor (automático):
/var/run/secrets/kubernetes.io/serviceaccount/
├── ca.crt        ← Certificado CA
├── namespace     ← Tu namespace
└── token         ← JWT token para autenticación
```

Spring Cloud Kubernetes usa estos archivos para comunicarse con la API de Kubernetes. Es seguro porque:

1. Cada pod solo puede ver su propio token
2. El RBAC (Role-Based Access Control) restringe qué puede hacer cada token
3. La comunicación es HTTPS

### La Cadena de Eventos al Iniciar una App

```
1. Pod se crea en Kubernetes
   ↓
2. Kubernetes monta automáticamente:
   - Certificados
   - Token de autenticación
   - Nombre del namespace
   ↓
3. Spring Boot inicia
   ↓
4. Spring Cloud Kubernetes se inicializa
   ↓
5. Se conecta a la API de Kubernetes usando los certificados montados
   ↓
6. Busca un ConfigMap con nombre = spring.application.name
   ↓
7. Si lo encuentra, carga esas propiedades
   ↓
8. Busca un Secret con el mismo nombre
   ↓
9. Si lo encuentra, carga esas propiedades (sobreescribe las del ConfigMap)
   ↓
10. Ahora tu app tiene acceso a:
    - Configuración desde Kubernetes
    - Métodos para descubrir otros servicios
    - Métodos para leer Secrets
```

### Ventajas de este Enfoque

1. **Declarativo**: Tu configuración vive en Kubernetes, no en archivos JAR
2. **Dinámico**: Puedes cambiar ConfigMaps sin recompilar ni redeploy (con reload habilitado)
3. **Seguro**: Secrets se manejan de forma nativa (con encriptación en Kubernetes)
4. **Simple**: No necesitas servers adicionales (Eureka, Config Server)
5. **Integrado**: Kubernetes ya tiene service discovery nativo

### Desventajas y Limitaciones

1. **Acoplamiento a Kubernetes**: No puedes ejecutar la app fácilmente fuera de Kubernetes sin mocks
2. **No es agnóstico**: Si usas microservicios en Go, Node.js, etc., cada lenguaje necesita su propia integración
3. **RBAC necesario**: Tu ServiceAccount necesita permisos explícitos
4. **Testing es más complejo**: Necesitas Testcontainers o mocks

### Cuando No Usarlo

- Tienes aplicaciones en múltiples lenguajes (mejor usar un service mesh como Istio)
- Tu cluster es pequeño y simple
- Necesitas máxima portabilidad entre entornos

### Cuando Sí Usarlo

- Todo es Spring Boot/Java
- Usas Kubernetes en todos tus entornos
- Quieres máxima simplificidad
- No quieres mantener sistemas adicionales
- Tu equipo ya conoce Kubernetes bien

---

## Resumen Visual de la Arquitectura

```
┌─────────────────────────────────────────────────────────────┐
│                    Kubernetes Cluster                       │
├─────────────────────────────────────────────────────────────┤
│                                                             │
│  ┌─────────────────┐         ┌──────────────────┐          │
│  │  ConfigMap      │         │   Secret         │          │
│  │  "department"   │         │  "department"    │          │
│  └────────┬────────┘         └────────┬─────────┘          │
│           │                           │                    │
│           └───────────────┬───────────┘                    │
│                           ↓                                │
│           ┌───────────────────────────────┐               │
│           │   API de Kubernetes           │               │
│           │   (escucha puerto 443)         │               │
│           └───────────────┬───────────────┘               │
│                           │                                │
│           ┌───────────────↑───────────────┐               │
│           ↓                               ↓               │
│  ┌──────────────────┐           ┌──────────────────┐      │
│  │  Pod             │           │  Pod             │      │
│  │  department-app  │           │  employee-app    │      │
│  │                  │           │                  │      │
│  │ Spring Cloud     │           │ Spring Cloud     │      │
│  │ Kubernetes       │◄─ descubre ─►Kubernetes       │      │
│  │                  │   servicios                   │      │
│  │ Lee config       │           │                  │      │
│  │ Lee secrets      │           │                  │      │
│  └──────────────────┘           └──────────────────┘      │
│                                                             │
└─────────────────────────────────────────────────────────────┘

¿Cómo department-app encuentra a employee-app?
1. Department-app pregunta a Kubernetes: ¿Dónde está "employee"?
2. Kubernetes responde: Hay un Service llamado "employee" en 10.0.0.10:8080
3. Department-app se conecta directamente
```

En el próximo documento veremos cómo implementar esto paso a paso.
