# 📚 Manual Completo: SealedSecrets en Kubernetes

---

> **⚠️ NOTA IMPORTANTE PARA ESTE PROYECTO POC**
>
> Este proyecto incluye archivos de ejemplo en `k8s/tmp/` para fines didácticos.
> En un proyecto real, estos archivos **NUNCA** deberían estar en el repositorio.
>
> **Archivos incluidos solo para demostración:**
> - `k8s/tmp/secrets/` - Secrets sin cifrar (texto plano)
> - `k8s/tmp/key/` - Clave privada del cluster de ejemplo
>
> **En producción:** Estos archivos deben estar en `.gitignore` y almacenados de forma segura fuera del repositorio.

---

## 📑 Tabla de Contenidos

1. [Instalación](#1-instalación)
2. [Estructura de Directorios](#2-estructura-de-directorios)
3. [Crear y Cifrar Secrets](#3-crear-y-cifrar-secrets)
4. [Aplicar en Kubernetes](#4-aplicar-en-kubernetes)
5. [Verificar y Debugging](#5-verificar-y-debugging)
6. [Backup y Recuperación](#6-backup-y-recuperación)
7. [Gestión en Producción](#7-gestión-en-producción)

---

## 1. Instalación

### 1.1 - Instalar SealedSecrets Controller en Kubernetes

```bash
# Verificar que Minikube está corriendo
minikube status

# Instalar la última versión del controller
SEALED_SECRETS_VERSION="v0.27.2"  # Actualizar a la última
kubectl apply -f https://github.com/bitnami-labs/sealed-secrets/releases/download/${SEALED_SECRETS_VERSION}/controller.yaml

# Esperar a que esté ready
kubectl wait --for=condition=ready pod \
  -l name=sealed-secrets-controller \
  -n kube-system \
  --timeout=180s

# Verificar instalación
kubectl get pods -n kube-system | grep sealed-secrets
```

**Output esperado:**
```
sealed-secrets-controller-xxxxx   1/1     Running   0          30s
```

---

### 1.2 - Instalar kubeseal CLI

#### 🐧 **Linux (WSL / Ubuntu)**

```bash
# Descargar la última versión
KUBESEAL_VERSION="0.27.2"  # Actualizar a la última
wget https://github.com/bitnami-labs/sealed-secrets/releases/download/v${KUBESEAL_VERSION}/kubeseal-${KUBESEAL_VERSION}-linux-amd64.tar.gz

# Extraer
tar -xzf kubeseal-${KUBESEAL_VERSION}-linux-amd64.tar.gz

# Instalar
sudo install -m 755 kubeseal /usr/local/bin/kubeseal

# Limpiar
rm kubeseal kubeseal-${KUBESEAL_VERSION}-linux-amd64.tar.gz

# Verificar
kubeseal --version
```
---

### 1.3 - Verificar Instalación Completa

```bash
# Verificar controller
kubectl get pods -n kube-system -l name=sealed-secrets-controller

# Verificar kubeseal CLI
kubeseal --version

# Obtener certificado público (si funciona, todo está OK)
kubeseal --fetch-cert
```

---

## 2. Estructura de Directorios

### 2.1 - Crear Estructura en el Proyecto

```bash
# Ir a la raíz del proyecto
cd /ruta/a/tu/proyecto

# Crear estructura
mkdir -p k8s/tmp/secrets     # Secrets sin cifrar (temporal)
mkdir -p k8s                 # SealedSecrets cifrados (para Git)
```

---

### 2.2 - Estructura Final

```
proyecto/
├── k8s/
│   ├── tmp/                              ❌ TODO este directorio en .gitignore
│   │   ├── secrets/
│   │   │   ├── database-secret.yaml     ❌ NO en Git (texto plano)
│   │   │   └── app-secret.yaml          ❌ NO en Git (texto plano)
│   │   └── key/
│   │       └── sealed-secrets-master-key.yaml  ❌ CRÍTICO - Nunca en Git
│   │
│   ├── sealed-database-secret.yaml      ✅ SÍ en Git (cifrado)
│   ├── sealed-app-secret.yaml           ✅ SÍ en Git (cifrado)
│   └── rbac.yaml                        ✅ SÍ en Git (permisos)
│
├── .gitignore                           ✅ Debe incluir exclusiones de k8s/tmp/
└── SEALEDSECRETS.md                     ✅ Esta documentación
```

### 2.3 - Configurar .gitignore

**CRÍTICO:** Asegúrate de que tu `.gitignore` incluye estas exclusiones:

```gitignore
### SealedSecrets - Archivos Sensibles ###
# NUNCA commitear secrets sin cifrar
k8s/tmp/
*-secret.yaml
!k8s/sealed-*-secret.yaml

# Clave privada del cluster (CRÍTICO)
sealed-secrets-master-key.yaml
**/sealed-secrets-master-key.yaml

# Variables de entorno con secrets
.env
.env.local
```

**Verificar exclusiones:**
```bash
# Ver qué archivos de secrets están en git
git ls-files | grep secret

# Debe mostrar SOLO:
# k8s/sealed-database-secret.yaml
# k8s/sealed-app-secret.yaml
# SEALEDSECRETS.md

# NO debe mostrar:
# k8s/tmp/secrets/*.yaml
# sealed-secrets-master-key.yaml
```

---

## 3. Crear y Cifrar Secrets

### 3.1 - Crear Secret sin Cifrar (Temporal)

```bash
# Crear secret de base de datos
cat > k8s/tmp/secrets/database-secret.yaml << 'EOF'
apiVersion: v1
kind: Secret
metadata:
  name: database-credentials
  namespace: default
type: Opaque
stringData:
  DB_USERNAME: myuser
  DB_PASSWORD: "MySecurePassword123!"
  DB_HOST: "postgresql.default.svc.cluster.local"
  DB_PORT: "5432"
  DB_NAME: "myapp"
  JDBC_URL: "jdbc:postgresql://postgresql.default.svc.cluster.local:5432/myapp"
EOF
```

```bash
# Crear secret de aplicación
cat > k8s/tmp/secrets/app-secret.yaml << 'EOF'
apiVersion: v1
kind: Secret
metadata:
  name: app-secrets
  namespace: default
type: Opaque
stringData:
  JWT_SECRET: "my-jwt-secret-key-2024"
  ENCRYPTION_KEY: "my-aes-256-encryption-key"
  API_KEY: "my-api-key-12345"
  ADMIN_PASSWORD: "AdminPassword2024!"
EOF
```

---

### 3.2 - Cifrar con kubeseal

```bash
# Cifrar secret de database
kubeseal -f k8s/tmp/secrets/database-secret.yaml \
  -w k8s/sealed-database-secret.yaml \
  --format yaml

# Cifrar secret de aplicación
kubeseal -f k8s/tmp/secrets/app-secret.yaml \
  -w k8s/sealed-app-secret.yaml \
  --format yaml
```

**Output esperado:**
```
✅ k8s/sealed-database-secret.yaml creado (AES-256 cifrado)
✅ k8s/sealed-app-secret.yaml creado (AES-256 cifrado)
```

---

### 3.3 - Verificar Cifrado

```bash
# Ver el secret cifrado
cat k8s/sealed-database-secret.yaml
```

**Deberías ver:**
```yaml
apiVersion: bitnami.com/v1alpha1
kind: SealedSecret
metadata:
  name: database-credentials
  namespace: default
spec:
  encryptedData:
    DB_USERNAME: AgAaBfU1Z4K2f8J9k1L2m3N4o5P6q7R8s9T0u1V2w3X4...
    DB_PASSWORD: AgBbCdE2f3G4h5I6j7K8l9M0n1O2p3Q4r5S6t7U8v9W0...
    # ... todo cifrado con AES-256
```

---

## 4. Aplicar en Kubernetes

### 4.1 - Aplicar SealedSecrets

```bash
# Aplicar sealed secret de database
kubectl apply -f k8s/sealed-database-secret.yaml

# Aplicar sealed secret de aplicación
kubectl apply -f k8s/sealed-app-secret.yaml

# Esperar unos segundos
sleep 3

# Verificar que se crearon los Secrets normales
kubectl get secrets
```

**Output esperado:**
```
NAME                     TYPE     DATA   AGE
database-credentials     Opaque   6      5s
app-secrets              Opaque   4      5s
```

---

### 4.2 - Cómo Funciona (Internamente)

```
1. kubectl apply → SealedSecret llega al cluster (cifrado)
2. Controller detecta → "¡Nuevo SealedSecret!"
3. Controller descifra → Usa clave privada (solo él la tiene)
4. Controller crea → Secret normal (base64)
5. Pods pueden usar → Secret como variable de entorno
```

---

## 5. Verificar y Debugging

### 5.1 - Ver SealedSecrets

```bash
# Ver todos los SealedSecrets
kubectl get sealedsecrets

# Ver detalles de uno específico
kubectl get sealedsecret database-credentials -o yaml

# Ver en qué namespace están
kubectl get sealedsecrets --all-namespaces
```

---

### 5.2 - Ver Secrets (Creados Automáticamente)

```bash
# Ver todos los Secrets
kubectl get secrets

# Ver un Secret en formato YAML (valores en base64)
kubectl get secret database-credentials -o yaml

# Ver todos los valores decodificados
kubectl get secret database-credentials -o json | \
  jq -r '.data | map_values(@base64d)'
```

**Output esperado:**
```json
{
  "DB_USERNAME": "myuser",
  "DB_PASSWORD": "MySecurePassword123!",
  "DB_HOST": "postgresql.default.svc.cluster.local",
  "DB_PORT": "5432",
  "DB_NAME": "myapp",
  "JDBC_URL": "jdbc:postgresql://postgresql.default.svc.cluster.local:5432/myapp"
}
```

---

### 5.3 - Decodificar un Valor Específico

```bash
# Ver un campo específico (en base64)
kubectl get secret database-credentials -o jsonpath='{.data.DB_PASSWORD}'

# Decodificar directamente
kubectl get secret database-credentials \
  -o jsonpath='{.data.DB_PASSWORD}' | base64 -d
echo ""
```

**Output:**
```
MySecurePassword123!
```

---

## 6. Backup y Recuperación

### 6.1 - ⚠️ Hacer Backup de la Clave Privada

**CRÍTICO: Sin este backup, si pierdes el cluster, pierdes acceso a todos tus secrets.**

```bash
# Exportar la clave privada del cluster
kubectl get secret -n kube-system \
  -l sealedsecrets.bitnami.com/sealed-secrets-key=active \
  -o yaml > sealed-secrets-master-key.yaml

# Verificar que se guardó
ls -lh sealed-secrets-master-key.yaml
```

---

### 6.2 - 🔐 Dónde Guardar el Backup

#### ❌ **NO Guardar Aquí:**
- Git (público o privado)
- Slack / Teams / Email
- Google Drive sin cifrar
- Carpetas compartidas

#### ✅ **SÍ Guardar Aquí:**

**Para POC/Desarrollo:**
```bash
# Carpeta privada fuera del repo
mkdir -p ../proyecto-PRIVATE/
cp sealed-secrets-master-key.yaml ../proyecto-PRIVATE/
```

**Para Producción:**
- 1Password / Bitwarden / LastPass
- HashiCorp Vault
- AWS Secrets Manager
- Azure KeyVault
- USB cifrado en caja fuerte física

---

### 6.3 - 🔄 Restaurar Clave después de Desastre

```bash
# Escenario: Borraste Minikube / Nueva laptop / Cluster nuevo

# PASO 1: Aplicar la clave ANTES de instalar el controller
kubectl apply -f sealed-secrets-master-key.yaml

# PASO 2: Instalar el controller (detectará la clave existente)
kubectl apply -f https://github.com/bitnami-labs/sealed-secrets/releases/download/v0.27.2/controller.yaml

# PASO 3: Esperar a que esté ready
kubectl wait --for=condition=ready pod \
  -l name=sealed-secrets-controller \
  -n kube-system \
  --timeout=180s

# PASO 4: Aplicar tus SealedSecrets de Git (ahora funcionarán)
kubectl apply -f k8s/sealed-database-secret.yaml
kubectl apply -f k8s/sealed-app-secret.yaml

# PASO 5: Verificar
kubectl get secrets
```

---

### 6.4 - 🧪 Probar la Recuperación (Simulación)

```bash
# Borrar el cluster
minikube delete

# Crear nuevo cluster
minikube start

# Restaurar (pasos 1-5 de arriba)
kubectl apply -f sealed-secrets-master-key.yaml
kubectl apply -f controller.yaml
# ... etc

# Si funciona: ✅ Tu backup es válido
# Si falla: ❌ Revisar que la clave es correcta
```

---

## 7. Gestión en Producción

### 7.1 - ❌ Qué NO Debe Ir a Git

```bash
# NUNCA commitear estos archivos:
k8s/tmp/secrets/*.yaml              # Secrets sin cifrar
sealed-secrets-master-key.yaml      # Clave privada del cluster
*-secret.yaml                       # Cualquier secret sin cifrar
.env                                # Variables de entorno con secrets
config/local-secrets.yml            # Configuraciones locales
```

---

### 7.2 - ✅ Qué SÍ Debe Ir a Git

```bash
# Estos archivos son seguros para Git:
k8s/sealed-database-secret.yaml     # SealedSecret (cifrado con AES-256)
k8s/sealed-app-secret.yaml          # SealedSecret (cifrado con AES-256)
.gitignore                          # Configuración de exclusiones
```

---

### 7.3 - 🔄 Flujo de Trabajo en Equipo

```bash
# ===================================
# DEVELOPER 1: Crea el secret
# ===================================

# 1. Crear secret sin cifrar (localmente, no commitear)
cat > k8s/tmp/secrets/new-secret.yaml << 'EOF'
apiVersion: v1
kind: Secret
metadata:
  name: new-api-key
stringData:
  API_KEY: "real-secret-value-here"
EOF

# 2. Cifrar con kubeseal
kubeseal -f k8s/tmp/secrets/new-secret.yaml \
  -w k8s/sealed-new-secret.yaml \
  --format yaml

# 3. Commitear SOLO el sealed secret
git add k8s/sealed-new-secret.yaml
git commit -m "Add new API key secret"
git push

# ===================================
# DEVELOPER 2: Usa el secret
# ===================================

# 1. Pull del repo
git pull

# 2. Aplicar el sealed secret
kubectl apply -f k8s/sealed-new-secret.yaml

# 3. El controller lo descifra automáticamente
kubectl get secret new-api-key

# 4. Developer 2 NUNCA ve el valor real
# (a menos que tenga acceso al cluster de K8s)
```

---

### 7.4 - 🔐 Rotación de Secrets

```bash
# 1. Editar el secret sin cifrar
vi k8s/tmp/secrets/database-secret.yaml
# Cambiar: DB_PASSWORD: "NewPassword456!"

# 2. Re-cifrar
kubeseal -f k8s/tmp/secrets/database-secret.yaml \
  -w k8s/sealed-database-secret.yaml \
  --format yaml

# 3. Commitear
git add k8s/sealed-database-secret.yaml
git commit -m "Rotate database password"
git push

# 4. Aplicar
kubectl apply -f k8s/sealed-database-secret.yaml

# 5. El Secret se actualiza automáticamente
kubectl get secret database-credentials -o jsonpath='{.data.DB_PASSWORD}' | base64 -d
# NewPassword456!

# 6. Reiniciar pods que usan el secret
kubectl rollout restart deployment my-app
```

---

### 7.5 - 📋 Checklist de Seguridad

```bash
# Antes de commitear, verificar:

# ✅ Solo SealedSecrets en Git
git ls-files | grep secret

# Debe mostrar SOLO:
# k8s/sealed-database-secret.yaml
# k8s/sealed-app-secret.yaml

# ❌ NO debe mostrar:
# k8s/tmp/secrets/database-secret.yaml  (sin cifrar)

# ✅ Backup de clave guardado de forma segura
ls ~/safe-place/sealed-secrets-master-key.yaml

# ✅ .gitignore configurado correctamente
cat .gitignore | grep "k8s/tmp"
```

---

## 📊 Diagrama de Flujo Completo

```
┌─────────────────────────────────────────────────────────────┐
│ FLUJO COMPLETO DE SEALEDSECRETS                             │
├─────────────────────────────────────────────────────────────┤
│                                                             │
│ 1. CREAR (Developer - Local)                                │
│    ├─ k8s/tmp/secrets/db-secret.yaml (texto plano)          │
│    └─ ❌ NO commitear                                       │
│                                                             │
│ 2. CIFRAR (kubeseal - Local)                                │
│    ├─ kubeseal -f ... -w k8s/sealed-db-secret.yaml          │
│    └─ ✅ Cifrado con AES-256                                │
│                                                             │
│ 3. COMMITEAR (Git)                                          │
│    ├─ git add k8s/sealed-db-secret.yaml                     │
│    └─ ✅ Seguro en repositorio                              │
│                                                             │
│ 4. APLICAR (kubectl)                                        │
│    ├─ kubectl apply -f k8s/sealed-db-secret.yaml            │
│    └─ SealedSecret llega al cluster                         │
│                                                             │
│ 5. DESCIFRAR (Controller - Automático)                      │
│    ├─ Controller detecta SealedSecret                       │
│    ├─ Descifra con clave privada                            │
│    └─ Crea Secret normal                                    │
│                                                             │
│ 6. USAR (Pods)                                              │
│    ├─ Pod lee Secret como variable de entorno               │
│    └─ Aplicación usa el valor                               │
│                                                             │
└─────────────────────────────────────────────────────────────┘
```

---
