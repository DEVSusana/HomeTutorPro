# CI/CD Pipeline y Despliegue a Google Play - HomeTutorPro

> Documentación completa de los 3 workflows activos en `.github/workflows/`:
> * **CI:** [`.github/workflows/android-ci.yml`](../.github/workflows/android-ci.yml)
> * **Agent Review:** [`.github/workflows/agent-review.yml`](../.github/workflows/agent-review.yml)
> * **CD (Google Play):** [`.github/workflows/android-cd.yml`](../.github/workflows/android-cd.yml)

---

## 1. Resumen de Workflows Activos

### A. Android CI (`android-ci.yml`)
* **Cuándo se dispara:** En cada `pull_request` hacia `main` o `develop`.
* **Qué hace:**
  1. Configura **JDK 21 (Temurin)** con caché de Gradle.
  2. Crea un `app/google-services.json` *dummy* para que compilen los tests y el APK debug sin exponer credenciales reales.
  3. Ejecuta `./gradlew testDebugUnitTest jacocoTestReport --stacktrace --no-daemon --info`.
  4. Sube artifacts (`test-results`, `coverage-report`) y publica cobertura en Codecov (opcional con `CODECOV_TOKEN`).
  5. Compila el APK debug (`./gradlew assembleDebug`) y sube `app-debug.apk`.
  6. Publica un comentario automático en la PR con los resultados de los tests unitarios.

### B. Agent Code Review (`agent-review.yml`)
* **Cuándo se dispara:** En cada `pull_request` (`opened`, `synchronize`, `reopened`).
* **Qué hace:** Ejecuta `agents_dev/ci/pr_review.py` con Python 3.12 para auditar hasta 15 archivos modificados usando `GITHUB_TOKEN` y `GEMINI_API_KEY`.

### C. Android CD - Google Play (`android-cd.yml`)
* **Cuándo se dispara:**
  * Automáticamente al hacer `push` a cualquier rama `release/**` (por ejemplo `release/1.1.6`), usando por defecto el track `internal`.
  * Manualmente desde la pestaña **Actions → Android CD - Google Play → Run workflow** (`workflow_dispatch`), eligiendo:
    * `track`: `internal` | `alpha` | `beta`
    * `version_name`: opcional (si quieres sobreescribir el `versionName`).
* **Qué hace paso a paso:**
  1. Configura **JDK 21 (Temurin)** y caché de Gradle.
  2. Decodifica `RELEASE_KEYSTORE_BASE64` → `app/keystore/release.jks` y `GOOGLE_SERVICES_JSON_BASE64` → `app/google-services.json`.
  3. Calcula `VERSION_CODE=$((135 + GITHUB_RUN_NUMBER))`.
  4. Compila el App Bundle firmado: `./gradlew :app:bundleRelease --stacktrace --no-daemon --parallel --max-workers=2`.
  5. Sube como artifact `release-bundle` el `.aab` y el fichero de ofuscación `app/build/outputs/mapping/release/mapping.txt` (retención 30 días).
  6. Sube el `.aab` + `mapping.txt` a **Google Play** con `r0adkll/upload-google-play@v1` para el paquete `com.devsusana.hometutorpro`.
  7. Limpia `app/keystore` y `app/google-services.json` siempre al terminar (`if: always()`).

---

## 2. Tabla de GitHub Secrets necesarios

Configúralos en GitHub en: **Settings → Secrets and variables → Actions → Repository secrets**.

| Secret | Workflow | Qué contiene |
| :--- | :--- | :--- |
| `RELEASE_KEYSTORE_BASE64` | `android-cd.yml` | Tu fichero `.jks` de firma de release codificado en Base64 (una sola línea). |
| `RELEASE_STORE_PASSWORD` | `android-cd.yml` | Contraseña del keystore `.jks`. |
| `RELEASE_KEY_ALIAS` | `android-cd.yml` | Alias de la clave dentro del keystore. |
| `RELEASE_KEY_PASSWORD` | `android-cd.yml` | Contraseña de la clave (alias) dentro del keystore. |
| `GOOGLE_SERVICES_JSON_BASE64` | `android-cd.yml` | Tu `app/google-services.json` real de Firebase codificado en Base64. |
| `PLAY_STORE_JSON_KEY` | `android-cd.yml` | Contenido JSON **en texto plano** (sin Base64) de la Cuenta de Servicio de Google Cloud con permisos en Play Console. |
| `GEMINI_API_KEY` | `agent-review.yml` | API Key de Google AI Studio para la revisión automática de PRs. |
| `CODECOV_TOKEN` *(opcional)* | `android-ci.yml` | Token de Codecov para subir el reporte JaCoCo. |

---

## 3. Guía paso a paso: Cómo generar y obtener cada credencial

### Paso 1: Generar el Keystore de Release (si no lo tienes ya)
En Android Studio (**Build → Generate Signed Bundle / APK → Create new...**) o por terminal con `keytool`:
```bash
keytool -genkey -v -keystore release.jks \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -alias hometutorpro
```
> [!CAUTION]
> **Guarda una copia segura del `.jks` y sus contraseñas fuera del repositorio.** Si pierdes el keystore de producción (o la upload key sin tener Play App Signing configurado), no podrás actualizar la app en Google Play. Nunca lo subas a Git.

### Paso 2: Sacar el Base64 en macOS (para `RELEASE_KEYSTORE_BASE64` y `GOOGLE_SERVICES_JSON_BASE64`)
En macOS, `base64` puede meter saltos de línea según el formato; usa `tr -d '\n'` y `pbcopy` para copiarlo limpio al portapapeles:

```bash
# 1. Keystore (.jks) a Base64 -> pégalo en RELEASE_KEYSTORE_BASE64
base64 -i ruta/a/tu/release.jks | tr -d '\n' | pbcopy

# 2. google-services.json a Base64 -> pégalo en GOOGLE_SERVICES_JSON_BASE64
base64 -i app/google-services.json | tr -d '\n' | pbcopy
```
*Donde sacar `google-services.json`:* En **Firebase Console → Configuración del proyecto → Tus apps (Android) → Descargar `google-services.json`**.

### Paso 3: Crear la Cuenta de Servicio y `PLAY_STORE_JSON_KEY` (para subir a Google Play)
El workflow usa `serviceAccountJsonPlainText`, así que aquí se pega el **contenido del JSON tal cual** (no en Base64):

1. Ve a **Google Cloud Console** (con el proyecto vinculado a tu Play Console o creando uno nuevo).
2. En el buscador superior, busca **"Google Play Android Developer API"** y pulsa **Habilitar (Enable)**.
3. Ve a **IAM y administración → Cuentas de servicio (Service Accounts) → Crear cuenta de servicio**:
   * Nombre: por ejemplo `github-actions-play-deploy`.
   * No hace falta asignarle roles de GCP si solo se usará para Play Console.
4. Entra en la cuenta de servicio creada → pestaña **Claves (Keys) → Agregar clave → Crear clave nueva → JSON**.
   * Se descargará un archivo `.json`. Abre ese archivo, copia todo su contenido (`{ "type": "service_account", ... }`) y pégalo en el secret **`PLAY_STORE_JSON_KEY`** en GitHub.

### Paso 4: Dar de alta la cuenta de servicio en Google Play Console
Este es el paso que suele olvidarse y sin él la subida devuelve `403 Forbidden`:

1. Entra en **Google Play Console** con tu cuenta de propietaria.
2. Ve al menú izquierdo **Usuarios y permisos (Users and permissions)** → **Invitar nuevos usuarios**.
3. Pega el **email de la cuenta de servicio** (lo ves en el campo `"client_email"` del JSON, algo como `github-actions-play-deploy@tu-proyecto.iam.gserviceaccount.com`).
4. En **Permisos de la aplicación**, añade **HomeTutorPro** y marca los permisos de lanzamiento:
   * **Ver información de la app y descargar informes globales** (solo lectura).
   * **Publicar en pistas de prueba** (*Release to testing tracks*) y **Administrar pistas de producción** (si algún día promocionas desde CI).
5. Pulsa **Invitar usuario** / **Guardar cambios**.
6. *(Requisito de Google Play)*: la **primera** subida de un `.aab` a una app nueva en Play Console suele tener que hacerse **una vez manualmente** desde la web para inicializar el paquete `com.devsusana.hometutorpro` y aceptar la firma de Play App Signing; a partir de ahí, `android-cd.yml` ya puede subir versiones automáticamente.

---

## 4. Cómo lanzar una Release paso a paso

1. **Opción recomendada (Automática por rama):**
   ```bash
   git checkout -b release/1.1.7 develop
   git push -u origin release/1.1.7
   ```
   Esto dispara `Android CD - Google Play` y publica el `.aab` en el track `internal`.

2. **Opción manual (elegir track o `versionName`):**
   * En GitHub → **Actions → Android CD - Google Play → Run workflow**.
   * Selecciona la rama `release/...` (o `main`), elige el `track` (`internal`, `alpha` o `beta`) y opcionalmente `version_name`.

---

## 5. Verificación local y Troubleshooting

```bash
# Tests unitarios y cobertura localmente
./gradlew testDebugUnitTest jacocoTestReport

# Verificar generación de Bundle Release en local (requiere keystore configurado)
./gradlew :app:bundleRelease
```

* **Error `Missing RELEASE_KEYSTORE_BASE64 or GOOGLE_SERVICES_JSON_BASE64 secret`:** Falta alguno de los 2 secrets en GitHub o está vacío.
* **Error `403 Caller does not have permission` al subir a Google Play:** La cuenta de servicio no está invitada en **Play Console → Usuarios y permisos**, no tiene asignada la app `HomeTutorPro`, o falta habilitar la **Google Play Android Developer API** en Google Cloud.
* **Error `Package not found` en Play Store:** La app aún no ha tenido su primera subida manual de `.aab` en Play Console.
* **Error `Keystore was tampered with, or password was incorrect`:** Revisa `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS` y `RELEASE_KEY_PASSWORD`, o vuelve a generar `RELEASE_KEYSTORE_BASE64` sin saltos de línea (`tr -d '\n'`).
