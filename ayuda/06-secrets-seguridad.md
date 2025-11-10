# Gestión Segura de Secrets en Kubernetes

## El Problema: ¿Por Qué No Hardcodear Secrets en YAML?

### Situación Actual (INSEGURA)

```yaml
# secret.yaml - Guardado en Git ❌
apiVersion: v1
kind: Secret
metadata:
  name: database
type: Opaque
data:
  password: UGFzc3dvcmQxMjM=  # base64 de Password123
```

**Problemas:**

1. **Git es para siempre** - El secret queda en el historio de Git eternamente
2. **Acceso abierto** - Cualquiera que clonee el repo ve los secrets
3. **base64 NO es encriptación** - Es solo codificación (cualquiera la decodifica)
4. **Compliance** - Viola estándares de seguridad (SOC2, ISO 27001, etc.)
5. **ArgoCD lo rechaza** - Como te dicen tus DevOps

### El Flujo ArgoCD Rechaza Secrets Hardcodeados

```
Tu repo Git (con secrets hardcodeados)
       ↓
ArgoCD intenta sincronizar
       ↓
"Error: Secret en YAML detectado - Violación de política"
       ↓
Falla la sincronización ❌
```

---

## Solución 1: SealedSecrets (Kubernetes-Nativo, GRATIS)

Esta es la **mejor opción para local y production**, totalmente gratis y muy práctica.

### ¿Cómo Funciona?

```
┌─────────────────────────────────────────────────────────────────┐
│ FLUJO DE SEALEDSECRETS                                          │
├─────────────────────────────────────────────────────────────────┤
│                                                                 │
│ 1. Tu Secret en YAML (sin cifrar)                              │
│    ↓                                                             │
│ 2. Herramienta `kubeseal` lo cifra con clave pública del       │
│    cluster (que está en Kubernetes)                             │
│    ↓                                                             │
│ 3. Resultado: SealedSecret (ilegible, seguro)                 │
│    ↓                                                             │
│ 4. Guardas el SealedSecret en Git ✓ (ya está cifrado)         │
│    ↓                                                             │
│ 5. ArgoCD sincroniza el SealedSecret                           │
│    ↓                                                             │
│ 6. Kubernetes controller desencripta automáticamente            │
│    (solo puede hacerlo el cluster que lo cifró)                 │
│    ↓                                                             │
│ 7. Se convierte en Secret normal que tu app puede usar         │
│                                                                 │
│ RESULTADO: En Git está cifrado, en el cluster está disponible  │
│                                                                 │
└─────────────────────────────────────────────────────────────────┘
```

### Paso 1: Instalar SealedSecrets en tu Cluster

```bash
# Instalar el controller de SealedSecrets
kubectl apply -f https://github.com/bitnami-labs/sealed-secrets/releases/download/v0.24.0/controller.yaml

# Esperar a que esté listo
kubectl wait --for=condition=ready pod -l app.kubernetes.io/name=sealed-secrets-controller -n kube-system --timeout=300s
```

### Paso 2: Instalar la herramienta kubeseal en tu máquina

```bash
# En macOS
brew install kubeseal

# En Linux
wget https://github.com/bitnami-labs/sealed-secrets/releases/download/v0.24.0/kubeseal-0.24.0-linux-amd64.tar.gz
tar xfz kubeseal-0.24.0-linux-amd64.tar.gz
sudo install -m 755 kubeseal /usr/local/bin/kubeseal

# Verificar
kubeseal --version
```

### Paso 3: Crear un Secret Normal

Creas un Secret **temporal** (sin lo cifrar aún):

```bash
# Crear un Secret normal
cat > /tmp/mysecret.yaml << 'EOF'
apiVersion: v1
kind: Secret
metadata:
  name: database-secret
  namespace: default
type: Opaque
stringData:
  username: postgres
  password: MySecurePassword123!
  connection-string: "postgresql://user:pass@db.example.com:5432/mydb"
EOF
```

**Nota:** Usamos `stringData` (no base64) porque es más legible. Luego kubeseal lo maneja.

### Paso 4: Cifrar el Secret con kubeseal

```bash
# Leer el Secret y cifrarlo
kubeseal -f /tmp/mysecret.yaml -w /tmp/mysealedsecret.yaml

# Ver el resultado
cat /tmp/mysealedsecret.yaml
```

**Output (parcial, está cifrado):**

```yaml
apiVersion: bitnami.com/v1alpha1
kind: SealedSecret
metadata:
  name: database-secret
  namespace: default
spec:
  encryptedData:
    username: AgAaBfU1Z4K2f8J9k1L2m3N4o5P6q7R8s9T0u1V2w3X4...  # Cifrado
    password: AgBbCdE2f3G4h5I6j7K8l9M0n1O2p3Q4r5S6t7U8v9W0...  # Cifrado
    connection-string: AgCcDeF3g4H5i6J7k8L9m0N1o2P3q4R5s6T7u8V9w...  # Cifrado
  template:
    metadata:
      name: database-secret
      namespace: default
    type: Opaque
```

### Paso 5: Guardar en Git

```bash
# Guardar el SealedSecret en Git (SEGURO)
cp /tmp/mysealedsecret.yaml k8s/secrets/database-sealedsecret.yaml
git add k8s/secrets/database-sealedsecret.yaml
git commit -m "Add encrypted database credentials"
git push
```

### Paso 6: Deploy en Kubernetes

```bash
# Aplicar el SealedSecret
kubectl apply -f k8s/secrets/database-sealedsecret.yaml

# Esperar un momento
sleep 2

# Verificar: ¡Ahora hay un Secret normal!
kubectl get secrets
# database-secret        Opaque   3      5s

# Ver el Secret desencriptado (solo en el cluster)
kubectl get secret database-secret -o yaml
# username: cG9zdGdyZXM=  (base64 de "postgres")
# password: TXlTZWN1cmVQYXNzd29yZDEyMyE=  (base64 de "MySecurePassword123!")
```

### ¿Cómo accede tu app?

Exactamente igual que con Secrets normales:

```yaml
# deployment.yaml
apiVersion: apps/v1
kind: Deployment
metadata:
  name: my-app
spec:
  template:
    spec:
      containers:
      - name: app
        env:
        - name: DB_USERNAME
          valueFrom:
            secretKeyRef:
              name: database-secret  # ← SealedSecret se convierte en Secret
              key: username
        - name: DB_PASSWORD
          valueFrom:
            secretKeyRef:
              name: database-secret
              key: password
```

O en Spring Boot:

```java
@Value("${DB_USERNAME}")  // Viene del Secret
private String username;

@Value("${DB_PASSWORD}")  // Viene del Secret
private String password;
```

### El Flujo Completo Visual

```
┌──────────────────┐
│ Secret.yaml      │ (en tu laptop, nunca en Git)
│ (sin cifrar)     │
└────────┬─────────┘
         │
         │ kubeseal
         ↓
┌──────────────────┐
│ SealedSecret.yaml│ (completamente cifrado)
│ (listo para Git) │ ✓ Puedo guardarlo en Github
└────────┬─────────┘
         │
         │ git commit
         ↓
┌──────────────────────────────────┐
│ GitHub / GitLab                  │
│ (SealedSecret está aquí, cifrado)│
└────────┬─────────────────────────┘
         │
         │ ArgoCD sincroniza
         ↓
┌──────────────────────────────────┐
│ Kubernetes Cluster               │
│ ├─ SealedSecret                  │
│ │  (controlador lo desencripta)   │
│ └─ Secret (desencriptado)        │
│    (tu app lo puede usar)        │
└──────────────────────────────────┘
```

---

## Solución 2: External Secrets Operator (ESO)

Para cuando quieras guardar secrets en un lugar "externo" pero sin pagar.

### ¿Qué es?

Un operador que **sincroniza secrets desde fuentes externas** a Kubernetes.

```
┌──────────────────────────┐
│ Secretaría Externa       │  ← Dónde guardas los secrets
│ (Vault, 1Password, etc)  │
└────────────┬─────────────┘
             │
             │ ESO sincroniza periódicamente
             ↓
┌──────────────────────────┐
│ Kubernetes Secret        │
│ (actualizado automático) │
└──────────────────────────┘
```

### Opción para Local: Vault (GRATIS)

HashiCorp Vault tiene una versión **gratuita Community Edition**. Puedes correrla con Docker.

```bash
# Iniciar Vault en Docker
docker run --rm \
  -p 8200:8200 \
  -e VAULT_DEV_ROOT_TOKEN_ID=mytoken \
  vault:latest server -dev

# En otra terminal
export VAULT_ADDR='http://localhost:8200'
export VAULT_TOKEN=mytoken

# Crear un secret
vault kv put secret/database \
  username=postgres \
  password="MySecurePassword123!"

# Verificar
vault kv get secret/database
```

Luego ESO sincroniza ese secret a tu cluster Kubernetes.

---

## Solución 3: Variables de Entorno (NO tan seguro)

Lo que propones no es "mejor" que Secrets de Kubernetes, de hecho es PEOR. Aquí por qué:

### ¿Por qué No Solo Variables de Entorno?

```bash
# En tu Deployment
apiVersion: apps/v1
kind: Deployment
spec:
  template:
    spec:
      containers:
      - name: app
        env:
        - name: DB_PASSWORD
          value: "Password123"  # ❌ En texto plano en el YAML
```

**Problemas:**

1. **Sigue siendo texto plano en Git** - Si guardas el YAML en Git
2. **Visible en `kubectl describe pod`** - Cualquiera con acceso al cluster lo ve
3. **Sin Encriptación** - Kubernetes no la encripta
4. **No es escalable** - ¿Qué pasa con 100 variables?

```bash
# Alguien puede verlo fácilmente
kubectl describe pod my-app-xxxxx
# ...
# Environment:
#   DB_PASSWORD:  Password123  ← ¡Ahí está!
```

Vs con Secrets:

```bash
kubectl describe pod my-app-xxxxx
# ...
# Environment:
#   DB_PASSWORD:  <set to the key 'password' in secret 'database-secret'>
# ← No se muestra el valor real
```

### ¿Cuándo Usar Variables de Entorno?

Solo para valores **NO sensibles**:

```yaml
env:
- name: LOG_LEVEL
  value: "DEBUG"
- name: APP_VERSION
  value: "1.0.0"
- name: CACHE_TTL
  value: "3600"
```

Para secretos, **siempre Secrets de Kubernetes** (preferiblemente SealedSecrets).

---

## Solución 4: 1Password Connect / Bitwarden (Local)

Alternativa gratuita a Vault:

### 1Password Connect (Gratuito + Premium)

```bash
# Docker Compose para 1Password Connect
version: '3'
services:
  connect:
    image: 1password/connect:latest
    ports:
      - "8080:8080"
    volumes:
      - ./1password-credentials.json:/home/opuser/.op/config
```

Luego ESO se conecta a 1Password Connect y sincroniza.

### Bitwarden (Completamente Gratuito)

Similar a 1Password pero open-source. Puedes correr el servidor en tu máquina.

---

## Comparativa: Todos los Enfoques

```
┌──────────────────┬───────────┬──────────┬────────────┬─────────────┐
│ Solución         │ Costo     │ Local?   │ ArgoCD OK? │ Complexidad │
├──────────────────┼───────────┼──────────┼────────────┼─────────────┤
│ Secrets en YAML  │ $0        │ Sí       │ ❌ NO      │ Bajo        │
│                  │           │          │ (rechaza)  │             │
├──────────────────┼───────────┼──────────┼────────────┼─────────────┤
│ SealedSecrets    │ $0        │ Sí       │ ✅ SÍ      │ Bajo        │
│ (RECOMENDADO)    │           │          │ (cifrado)  │             │
├──────────────────┼───────────┼──────────┼────────────┼─────────────┤
│ Vault Community  │ $0        │ Sí       │ ✅ SÍ      │ Medio       │
│ (con ESO)        │           │          │ (externo)  │             │
├──────────────────┼───────────┼──────────┼────────────┼─────────────┤
│ Vault Enterprise │ $$$$      │ Sí       │ ✅ SÍ      │ Medio       │
├──────────────────┼───────────┼──────────┼────────────┼─────────────┤
│ AWS Secrets Mgr  │ $$$       │ No       │ ✅ SÍ      │ Medio       │
│ (solo en AWS)    │           │          │ (externo)  │             │
├──────────────────┼───────────┼──────────┼────────────┼─────────────┤
│ Azure KeyVault   │ $$$       │ No       │ ✅ SÍ      │ Medio       │
│ (solo en Azure)  │           │          │ (externo)  │             │
├──────────────────┼───────────┼──────────┼────────────┼─────────────┤
│ Variables Env    │ $0        │ Sí       │ ❌ NO      │ Bajo        │
│ (NO RECOMENDADO) │           │          │ (inseguro) │ PERO INSEGURO
└──────────────────┴───────────┴──────────┴────────────┴─────────────┘
```

---

## Recomendación Para Ti (Basada en Tu Contexto)

Tus DevOps usan ArgoCD y quieren secrets externos. Esto es lo ideal:

### Para Desarrollo Local (Aprender)

**Opción A: SealedSecrets** (COMIENZA AQUÍ)

```bash
# 1. Instala SealedSecrets en tu Minikube
# 2. Creas un Secret normal
# 3. Lo cifras con kubeseal
# 4. Lo guardas en Git (ya cifrado)
# 5. Practicas
# ← Más simple, todo en Kubernetes, fácil de entender
```

**Opción B: Vault** (Siguiente nivel)

```bash
# 1. Corres Vault en Docker
# 2. Guardas secrets en Vault
# 3. Instalas ESO en Kubernetes
# 4. ESO sincroniza desde Vault a K8s
# ← Más real, separación de concerns
```

### Para Producción (Lo que harán tus DevOps)

```
┌─────────────────────────────────────────────────────────┐
│ ARQUITECTURA RECOMENDADA PARA PRODUCCIÓN               │
├─────────────────────────────────────────────────────────┤
│                                                         │
│ Option 1: On-Prem                                       │
│ ├─ Vault On-Prem (o similar)                           │
│ ├─ ESO en cada cluster K8s                             │
│ └─ Secrets guardados en Vault, sincronizados a K8s    │
│                                                         │
│ Option 2: AWS                                           │
│ ├─ AWS Secrets Manager                                 │
│ ├─ ESO en cada cluster K8s                             │
│ └─ Secrets guardados en AWS, sincronizados a K8s      │
│                                                         │
│ Option 3: Azure                                        │
│ ├─ Azure KeyVault                                      │
│ ├─ ESO en cada cluster K8s                             │
│ └─ Secrets guardados en Azure, sincronizados a K8s    │
│                                                         │
│ EN TODOS LOS CASOS:                                     │
│ ├─ SealedSecrets COMO ALTERNATIVA para Git             │
│ ├─ ArgoCD sincroniza, no ve los secrets sin cifrar    │
│ └─ Secrets nunca en texto plano en Git                │
│                                                         │
└─────────────────────────────────────────────────────────┘
```

---

## Ejercicio Práctico: SealedSecrets Paso a Paso

### Setup Completo (30 minutos)

```bash
# 1. Instalar SealedSecrets en Minikube
minikube start
kubectl apply -f https://github.com/bitnami-labs/sealed-secrets/releases/download/v0.24.0/controller.yaml
kubectl -n kube-system wait --for=condition=ready pod -l app.kubernetes.io/name=sealed-secrets-controller --timeout=300s

# 2. Instalar kubeseal
brew install kubeseal  # o el equivalente para tu OS

# 3. Crear un Secret TEMPORAL (no guardas en Git)
cat > /tmp/db-secret.yaml << 'EOF'
apiVersion: v1
kind: Secret
metadata:
  name: my-database
  namespace: default
type: Opaque
stringData:
  username: postgres
  password: "SuperSecretPassword123!@#"
  host: "db.example.com"
  port: "5432"
EOF

# 4. Cifrarlo
kubeseal -f /tmp/db-secret.yaml -w k8s/sealed-database-secret.yaml

# 5. Verificar que está cifrado
cat k8s/sealed-database-secret.yaml
# ← Verás solo encriptación, nada legible

# 6. Aplicar a Kubernetes
kubectl apply -f k8s/sealed-database-secret.yaml

# 7. ¡Magia! Verificar que se convirtió a Secret normal
kubectl get secrets
# my-database        Opaque   4      5s

# 8. Usarlo en tu Deployment
cat > k8s/deployment.yaml << 'EOF'
apiVersion: apps/v1
kind: Deployment
metadata:
  name: my-app
spec:
  template:
    spec:
      containers:
      - name: app
        image: my-app:latest
        env:
        - name: DB_USER
          valueFrom:
            secretKeyRef:
              name: my-database
              key: username
        - name: DB_PASS
          valueFrom:
            secretKeyRef:
              name: my-database
              key: password
        - name: DB_HOST
          valueFrom:
            secretKeyRef:
              name: my-database
              key: host
EOF

kubectl apply -f k8s/deployment.yaml

# 9. Verificar en Spring Boot
# Tu app lee:
#   DB_USER = "postgres"
#   DB_PASS = "SuperSecretPassword123!@#"
#   DB_HOST = "db.example.com"
```

### Flujo Git

```bash
# Crear .gitignore
cat >> .gitignore << 'EOF'
/tmp/
*-secret.yaml  # Los Secrets sin cifrar
!*-sealedsecret.yaml  # Los SealedSecrets SÍ se guardan
EOF

# Guardar solo el SealedSecret
git add k8s/sealed-database-secret.yaml
git commit -m "Add sealed database credentials"
git push

# El Secret sin cifrar NUNCA entra a Git
```

---

## ArgoCD + SealedSecrets: Cómo Funciona

Cuando tus DevOps usen esto:

```yaml
# ArgoCD Application
apiVersion: argoproj.io/v1alpha1
kind: Application
metadata:
  name: my-app
spec:
  source:
    repoURL: https://github.com/your-org/your-repo
    path: k8s/
  destination:
    server: https://kubernetes.default.svc
    namespace: default
  syncPolicy:
    automated:
      prune: true
      selfHeal: true
```

**Flujo:**

```
1. Cambio código en GitHub
   ↓
2. Commito k8s/sealed-database-secret.yaml (cifrado)
   ↓
3. ArgoCD detecta el cambio
   ↓
4. ArgoCD aplica el SealedSecret a Kubernetes
   ↓
5. Controlador de SealedSecrets desencripta automáticamente
   ↓
6. Secret normal disponible para pods
   ↓
7. Tu app accede a los valores
   ↓
8. ArgoCD NUNCA vio el secret sin cifrar ✓
```

---

## Conclusión: ¿Cuál Usar?

| Escenario | Solución |
|-----------|----------|
| **Aprendiendo localmente** | SealedSecrets (30 min setup) |
| **Producción on-prem** | Vault + ESO |
| **Producción AWS** | AWS Secrets Manager + ESO |
| **Producción Azure** | Azure KeyVault + ESO |
| **Para ArgoCD (lo que pide tu DevOps)** | SealedSecrets O Vault |
| **Nunca** | Secrets en YAML sin cifrar, variables de entorno para sensibles |

**Lo que dirías a tus DevOps:**

> "Vamos a usar SealedSecrets. Los secrets se cifran con la clave pública del cluster. Solo se pueden desencriptar en ese cluster específico. Guardamos el SealedSecret en Git (cifrado), ArgoCD lo sincroniza, y el controlador lo desencripta automáticamente. Es gratis, funciona bien con ArgoCD, y podemos migrar a Vault después si lo necesitamos."

---

## Próximos pasos

1. **Prueba SealedSecrets en local** - 30 minutos, sin riesgo
2. **Entiende cómo funciona** - Conocer qué es la clave pública/privada
3. **Luego aprende Vault** - Para un nivel más avanzado

¿Quieres que te ayude a configurar SealedSecrets en tu Minikube ahora?
