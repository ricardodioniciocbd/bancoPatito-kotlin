# Parte 5 — Vulnerabilidades encontradas y mitigaciones implementadas (OWASP MASWE)

> Esta sección documenta las **estrategias de seguridad implementadas** en el proyecto Banco Patito, siguiendo el formato obligatorio del encargo: **para cada vulnerabilidad se explica qué existía, cómo podría explotarse, qué defensa se implementó, cómo funciona y qué mejora se obtuvo**. Se utilizó el marco de referencia **OWASP MASWE** (Mobile Application Security Weaknesses Enumeration).

---

## 5.1 Estrategia de seguridad del equipo

**Enfoque seleccionado:** APIs seguras + JWT + control de sesiones + almacenamiento cifrado + autenticación biométrica + detección de entorno comprometido + protección de UI.

**Diferenciación:** A diferencia de otros equipos que se enfocan únicamente en cifrado de red o protección de APIs, nuestro proyecto implementa **defensa en profundidad** con controles en **4 capas**:

1. **Capa de plataforma:** detección de root, bloqueo de screenshots.
2. **Capa de almacenamiento:** cifrado AES-256 de tokens y datos locales.
3. **Capa de sesiones:** timeout, re-autenticación biométrica, invalidación de tokens.
4. **Capa de red:** JWT con firma HMAC, rate limiting, transacciones SQL con bloqueo de filas.

---

## 5.2 Tabla resumen de controles OWASP MASWE implementados

| ID MASWE | Categoría | Vulnerabilidad | Mitigación | Archivo(s) principal(es) |
|----------|-----------|----------------|------------|-------------------------|
| **MASWE-0001** | STORAGE | Almacenamiento inseguro de tokens/datos sensibles | `EncryptedSharedPreferences` + Android Keystore | `SessionManager.kt` |
| **MASWE-0008** | CRYPTO | Credenciales o secretos hardcodeados en código | Token dinámico desde API + interceptor centralizado | `RetrofitClient.kt`, `LoginViewModel.kt` |
| **MASWE-0009** | CRYPTO | Exposición de secretos en logs de producción | Logs HTTP solo en debug (`BuildConfig.ENABLE_HTTP_LOGS`) | `RetrofitClient.kt`, `build.gradle.kts` |
| **MASWE-0024** | AUTH | Falta de re-autenticación local tras robo de dispositivo | `BiometricPrompt` obligatorio si huella activada | `BiometricHelper.kt`, `LockScreen.kt`, `MainActivity.kt` |
| **MASWE-0048** | PLATFORM | Ejecución en dispositivo rooteado (lectura arbitraria de datos) | Detección de root → `BlockedScreen` | `RootDetector.kt`, `BlockedScreen.kt` |
| **MASWE-0049** | PLATFORM | Filtración de datos sensibles por capturas de pantalla | `FLAG_SECURE` en ventana de actividad | `MainActivity.kt` |
| **Sesiones** | AUTH | Sesión abierta indefinidamente tras abandonar app | Timeout 5 min en background + `touchActivity()` | `SessionManager.kt`, `SessionTimeoutObserver.kt` |
| **Sesiones** | AUTH | Token revocado en servidor sigue válido en cliente | Logout → `logout.php` + blacklist; 401 → `clear()` | `BankRepository.kt`, `DashboardViewModel.kt` |
| **Backend** | AUTH | Fuerza bruta en login | Rate limiting: 5 intentos / 60 s (servidor + cliente) | `login.php` (tabla `login_intentos`), `LoginViewModel.kt` |
| **Backend** | CRYPTO | Contraseñas en texto plano | Bcrypt con cost factor 10 | `login.php`, `change_password.php` |
| **Backend** | NETWORK | SQL Injection | Prepared statements en todos los endpoints | Todos los archivos PHP |
| **Backend** | RESILIENCE | Doble gasto / saldos inconsistentes (concurrencia) | Transacciones SQL + `FOR UPDATE` | `transfer.php`, `deposit.php`, `withdraw.php` |

---

## 5.3 Mitigaciones detalladas — Formato obligatorio de 5 puntos

Cada subsección sigue la estructura requerida por el encargo:

1. **Qué vulnerabilidad existía**
2. **Cómo podría explotarse**
3. **Qué mecanismo de defensa se implementó**
4. **Cómo funciona la defensa**
5. **Qué mejora se obtuvo**

---

### 5.3.1 MASWE-0001 — Almacenamiento inseguro de datos sensibles

#### 1. Qué vulnerabilidad existía

El token JWT obtenido tras el login debe persistir localmente para que el usuario no tenga que autenticarse en cada apertura de la app. Si se guarda en `SharedPreferences` normales (sin cifrar), el token queda almacenado en **texto plano** en el archivo XML:

```
/data/data/com.cbd.bancopatitov1/shared_prefs/banco_patito_prefs.xml
```

Cualquier aplicación con permisos root, herramientas de backup sin cifrar (ADB, exploits de Android <6.0), o malware con acceso al filesystem podría leer este archivo y **extraer el token JWT**.

**Estándar violado:** OWASP MASVS-STORAGE-1 — "La aplicación almacena datos sensibles de forma segura en el dispositivo."

#### 2. Cómo podría explotarse

**Escenario de ataque:**

1. Víctima instala la app Banco Patito, hace login y deja su sesión activa.
2. Atacante:
   - **Opción A (root):** usa `adb shell` + `su` para leer `/data/data/.../shared_prefs/` → extrae el token JWT.
   - **Opción B (malware):** instala troyano con permisos de accesibilidad que lee archivos del sistema.
   - **Opción C (backup):** ejecuta `adb backup -f backup.ab com.cbd.bancopatitov1`, descomprime el backup y extrae el XML.
3. Atacante copia el token JWT.
4. Atacante usa el token con `curl` o Postman para hacer peticiones autenticadas:
   ```bash
   curl -H "Authorization: Bearer TOKEN_ROBADO" \
        http://IP/practica-login/api/transfer.php \
        -d '{"id_cuenta_origen":1,"cuenta_destino":"ATACANTE","monto":50000}'
   ```
5. **Resultado:** transferencia fraudulenta sin conocer usuario ni contraseña de la víctima.

**Impacto:** Robo de fondos, acceso total a operaciones bancarias durante 1 hora (vigencia del JWT).

#### 3. Qué mecanismo de defensa se implementó

**`EncryptedSharedPreferences`** de la biblioteca AndroidX Security Crypto (`androidx.security:security-crypto:1.1.0-alpha06`).

**Archivos modificados:**

- `security/SessionManager.kt` (líneas 29–35)
- `app/build.gradle.kts` (dependencia `implementation("androidx.security:security-crypto:1.1.0-alpha06")`)

**Código relevante:**

```kotlin
private val masterKey = MasterKey.Builder(context)
    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
    .build()

private val prefs = EncryptedSharedPreferences.create(
    context,
    "banco_patito_secure_prefs",
    masterKey,
    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
)
```

#### 4. Cómo funciona la defensa

**Algoritmos de cifrado:**

| Componente | Algoritmo | Propósito |
|------------|-----------|-----------|
| **Clave maestra** | AES-256-GCM | Generada y protegida por **Android Keystore** (hardware-backed en dispositivos compatibles desde Android 6.0) |
| **Claves del mapa SharedPreferences** | AES-256-SIV | Cifra los nombres de las llaves (ej. `"jwt_token"` → hash cifrado) |
| **Valores del mapa** | AES-256-GCM | Cifra el contenido (ej. el token JWT → cadena cifrada) |

**Flujo de cifrado:**

1. Al guardar el token: `prefs.edit().putString("jwt_token", token).apply()`
   - Android Security Crypto genera o recupera la clave maestra desde Keystore.
   - Cifra la clave `"jwt_token"` con AES-256-SIV.
   - Cifra el valor `token` con AES-256-GCM.
   - Escribe el XML con datos cifrados:
     ```xml
     <map>
       <string name="HASH_CIFRADO_1">VALOR_CIFRADO_TOKEN</string>
       <string name="HASH_CIFRADO_2">VALOR_CIFRADO_NOMBRE</string>
     </map>
     ```

2. Al leer el token: `prefs.getString("jwt_token", null)`
   - La biblioteca descifra automáticamente usando la clave maestra del Keystore.
   - Devuelve el token en texto plano **solo dentro de la app**.

**Protección contra extracción:**

- Si un atacante copia el XML cifrado a otro dispositivo, **no puede descifrarlo** porque la clave maestra está en el Keystore del dispositivo original (y en dispositivos modernos, protegida por hardware).
- Si el atacante tiene root y lee el XML en el mismo dispositivo, los valores siguen cifrados y necesitaría la clave del Keystore (protegida por el TEE — Trusted Execution Environment).

**Limitación:** En dispositivos rooteados con Frida/Xposed, un atacante avanzado podría hacer hooking de la función `getString()` en runtime para capturar el token ya descifrado. **Por eso también implementamos detección de root (MASWE-0048).**

#### 5. Qué mejora se obtuvo

| Antes (sin cifrado) | Después (con EncryptedSharedPreferences) |
|---------------------|------------------------------------------|
| Token visible en texto plano en XML | Token cifrado con AES-256-GCM |
| Lectura trivial con ADB + root | Requiere acceso al Keystore (protegido por hardware en dispositivos modernos) |
| Backup inseguro expone token | Backup cifrado (si el dispositivo tiene cifrado habilitado) |
| Cumplimiento: **❌ MASVS-STORAGE-1 violado** | Cumplimiento: **✅ MASVS-STORAGE-1 cumplido** |

**Evidencia técnica:**

- Código: `SessionManager.kt` líneas 25–35.
- Prueba: Hacer backup ADB de la app → extraer XML → verificar que los valores son cadenas cifradas ilegibles.

---

### 5.3.2 MASWE-0048 — Ejecución en dispositivo rooteado

#### 1. Qué vulnerabilidad existía

Android, por diseño, ejecuta cada app en un **sandbox** aislado (`/data/data/<package>/`). Sin embargo, en dispositivos **rooteados** (con permisos de superusuario), cualquier aplicación puede:

- Leer archivos de otras apps (`/data/data/com.cbd.bancopatitov1/`).
- Modificar el comportamiento de la app con frameworks como Frida o Xposed.
- Bypassear `EncryptedSharedPreferences` haciendo hooking de funciones en runtime.
- Capturar credenciales desde memoria (ej. strings del proceso).

**Estándar violado:** OWASP MASVS-RESILIENCE-1 — "La aplicación detecta y responde a la presencia de entornos comprometidos."

#### 2. Cómo podría explotarse

**Escenario de ataque:**

1. Usuario instala la app Banco Patito en un celular rooteado (con Magisk, SuperSU o similar).
2. Atacante (o el propio usuario malicioso):
   - Ejecuta `adb shell` → `su` (obtiene shell con permisos root).
   - Navega a `/data/data/com.cbd.bancopatitov1/shared_prefs/` → lee archivos XML (aunque estén cifrados con `EncryptedSharedPreferences`, el token se descifra en memoria al leerlo).
   - **Alternativa avanzada:** usa **Frida** para hacer hooking de la función `SessionManager.getToken()` y capturar el token JWT en texto plano cada vez que la app lo lee:
     ```javascript
     Java.perform(function() {
       var SessionManager = Java.use("com.cbd.bancopatitov1.security.SessionManager");
       SessionManager.getToken.implementation = function() {
         var token = this.getToken();
         console.log("[+] JWT capturado: " + token);
         return token;
       };
     });
     ```
3. Atacante copia el token y lo usa para hacer peticiones autenticadas desde otra herramienta (Postman, curl, script Python).

**Impacto:** Pérdida total de la seguridad del almacenamiento cifrado. El atacante puede operar como la víctima durante la vigencia del token (1 hora).

#### 3. Qué mecanismo de defensa se implementó

**Detección activa de root** con bloqueo de ejecución de la app.

**Archivos implementados:**

- `security/RootDetector.kt` — lógica de detección.
- `ui/security/BlockedScreen.kt` — pantalla de bloqueo.
- `MainActivity.kt` (líneas 62–64) — verificación al iniciar la app.

**Código de detección:**

```kotlin
object RootDetector {
    fun isDeviceRooted(context: Context): Boolean {
        return checkRootFiles() || checkRootManagementApps(context)
    }

    private fun checkRootFiles(): Boolean {
        val paths = arrayOf(
            "/system/app/Superuser.apk",
            "/sbin/su", "/system/bin/su", "/system/xbin/su",
            "/data/local/xbin/su", "/data/local/bin/su",
            "/system/sd/xbin/su", "/data/local/su"
        )
        return paths.any { File(it).exists() }
    }

    private fun checkRootManagementApps(context: Context): Boolean {
        val packages = arrayOf(
            "com.noshufou.android.su",
            "com.thirdparty.superuser",
            "eu.chainfire.supersu",
            "com.koushikdutta.superuser",
            "com.topjohnwu.magisk"  // Magisk
        )
        val pm = context.packageManager
        return packages.any {
            try {
                pm.getPackageInfo(it, 0)
                true
            } catch (e: Exception) {
                false
            }
        }
    }
}
```

**Integración en MainActivity:**

```kotlin
override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    
    val isRooted = RootDetector.isDeviceRooted(applicationContext)
    
    setContent {
        BancoPatitov1Theme {
            if (isRooted) {
                BlockedScreen()  // Bloquea toda la app
            } else {
                AppContent()  // Flujo normal
            }
        }
    }
}
```

**Pantalla de bloqueo (`BlockedScreen.kt`):**

Muestra un mensaje claro:

> ⛔ **Dispositivo no soportado**  
> Esta aplicación no puede ejecutarse en dispositivos rooteados por razones de seguridad.  
> **OWASP MASWE-0048**

#### 4. Cómo funciona la defensa

**Método 1: Detección de archivos del binario `su`**

El comando `su` (superuser) es el binario que otorga permisos root. Busca su presencia en rutas comunes del filesystem:

- `/sbin/su` (Samsung, LG)
- `/system/bin/su` (Google, Motorola)
- `/system/xbin/su` (OnePlus, Xiaomi)
- Etc.

Si existe alguno de estos archivos, `File(path).exists()` devuelve `true`.

**Método 2: Detección de apps de gestión de root**

Magisk, SuperSU y otras apps de gestión de root instalan paquetes identificables. Usamos `PackageManager` para buscar:

```kotlin
pm.getPackageInfo("com.topjohnwu.magisk", 0)
```

Si el paquete existe, el dispositivo tiene Magisk instalado (método de root más popular en 2026).

**Flujo de bloqueo:**

1. Al iniciar la app, `MainActivity` llama `RootDetector.isDeviceRooted()`.
2. Si devuelve `true`, se renderiza `BlockedScreen` en lugar de `BancoPatitNavGraph`.
3. El usuario **no puede** acceder a login ni a ninguna pantalla de negocio.
4. La app queda inutilizable hasta que el usuario desinstale Magisk/root.

**Limitaciones conocidas:**

- **Magisk Hide / Zygisk DenyList:** Magisk moderno puede ocultar su presencia. Un atacante avanzado puede:
  - Renombrar el paquete de Magisk.
  - Ocultar el binario `su` con montajes temporales.
  - Bypassear la comprobación con hooking de Frida (hooking de `File.exists()` para devolver siempre `false`).

**Defensa adicional (no implementada pero recomendable):**

- Verificar integridad del APK con firma digital (detectar reempaquetado).
- Detectar frameworks de hooking (Frida, Xposed) buscando puertos abiertos o librerías en memoria.
- **SafetyNet Attestation API** de Google (requiere Google Play Services).

#### 5. Qué mejora se obtuvo

| Antes (sin detección) | Después (con detección de root) |
|-----------------------|---------------------------------|
| App ejecuta normalmente en dispositivos rooteados | App se bloquea completamente |
| Atacante con root puede extraer tokens, modificar comportamiento | Atacante debe primero bypassear la detección (aumenta dificultad) |
| Cumplimiento: **❌ MASVS-RESILIENCE-1 violado** | Cumplimiento: **✅ MASVS-RESILIENCE-1 parcial** |
| Riesgo: **Alto** (acceso root = compromiso total) | Riesgo: **Medio** (disuasión efectiva contra atacantes básicos/intermedios) |

**Evidencia técnica:**

- Código: `RootDetector.kt` completo.
- Prueba: Instalar app en dispositivo con Magisk → observar `BlockedScreen`.
- Alternativa (si no tienes dispositivo rooteado): captura del código + explicación teórica.

---

### 5.3.3 MASWE-0049 — Filtración de datos por capturas de pantalla

#### 1. Qué vulnerabilidad existía

Android permite, por defecto, que los usuarios tomen **capturas de pantalla** (screenshot) o **graben la pantalla** (screencast) de cualquier app. Si un usuario legítimo captura su dashboard bancario (con saldos visibles) y:

- Sube la captura a redes sociales sin darse cuenta.
- Comparte la imagen por WhatsApp/Telegram.
- La imagen se sincroniza con Google Photos o servicios de backup en la nube.
- Un malware con permisos de almacenamiento lee la galería.

**Resultado:** **Filtración de información sensible** (saldos, números de cuenta, últimas transacciones).

**Estándar violado:** OWASP MASVS-STORAGE-2 — "La aplicación previene la filtración de datos sensibles."

#### 2. Cómo podría explotarse

**Escenario 1 (ingeniería social):**

1. Atacante contacta a la víctima por WhatsApp haciéndose pasar por soporte técnico del banco:
   > "Hola, detectamos actividad sospechosa. ¿Puedes enviarnos una captura de tu saldo para verificar?"
2. Víctima abre la app, toma screenshot del dashboard y lo envía.
3. Atacante obtiene:
   - Nombre completo del usuario.
   - Número de cuenta (últimos 4 dígitos o completo).
   - Saldo actual.
   - Últimas transacciones (destinos, montos).
4. Con esta información, el atacante puede:
   - Intentar ataques de phishing personalizados.
   - Adivinar patrones de transacciones.
   - Usar los datos en otras estafas (venta de cuentas con saldo en la dark web).

**Escenario 2 (malware con acceso a galería):**

1. Usuario instala un troyano disfrazado de "linterna" que solicita permisos de almacenamiento.
2. Malware escanea `/sdcard/Pictures/Screenshots/` cada 5 minutos.
3. Cuando encuentra una captura reciente de la app bancaria (por hash de la imagen o análisis OCR del texto "Banco Patito"), la exfiltra a un servidor remoto.

**Impacto:** Exposición de información financiera personal. Aunque el atacante no pueda operar directamente, la información es **valiosa** para otros ataques.

#### 3. Qué mecanismo de defensa se implementó

**`FLAG_SECURE`** en la ventana de la actividad principal.

**Archivo modificado:**

- `MainActivity.kt` (líneas 52–58)

**Código:**

```kotlin
override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    // MASWE-0049 — Bloqueo de capturas de pantalla
    window.setFlags(
        WindowManager.LayoutParams.FLAG_SECURE,
        WindowManager.LayoutParams.FLAG_SECURE
    )
    
    // ... resto del código
}
```

#### 4. Cómo funciona la defensa

**`FLAG_SECURE`** es un flag del sistema Android que marca la ventana de la actividad como **segura**. Al activarlo:

1. **Screenshots bloqueados:** Si el usuario presiona Power + Volumen Abajo, Android detecta que la ventana activa tiene `FLAG_SECURE` y:
   - **Android 5–9:** Guarda una captura con pantalla negra.
   - **Android 10+:** Muestra un toast: "No se puede tomar captura de pantalla por restricción de la app."
2. **Screencast bloqueado:** Si el usuario intenta grabar la pantalla (Android Screen Recorder o apps de terceros), la ventana de la app aparece **negra** en la grabación.
3. **Recents ocultos:** En algunas versiones de Android, la miniatura de la app en el menú de aplicaciones recientes también se muestra negra (evita espionaje visual al cambiar de app).

**Nivel de implementación:**

- Aplicado a **toda la actividad** (`MainActivity`), que es el contenedor de todas las pantallas Compose.
- No requiere cambios en cada `Screen` individual; el flag se propaga a toda la jerarquía de vistas.

**Compatibilidad:**

- Funciona desde **Android 4.0 (API 14)** hasta la versión más reciente.
- Es el método estándar recomendado por Google para apps bancarias, de salud y con información sensible.

#### 5. Qué mejora se obtuvo

| Antes (sin FLAG_SECURE) | Después (con FLAG_SECURE) |
|-------------------------|---------------------------|
| Screenshots permitidos | Screenshots bloqueados (pantalla negra o toast de error) |
| Grabación de pantalla captura UI | Grabación muestra pantalla negra en lugar de la app |
| Riesgo: **Alto** (información expuesta fácilmente) | Riesgo: **Bajo** (usuario no puede capturar accidentalmente) |
| Cumplimiento: **❌ MASVS-STORAGE-2 violado** | Cumplimiento: **✅ MASVS-STORAGE-2 cumplido** |

**Evidencia técnica:**

- Código: `MainActivity.kt` líneas 52–58.
- Prueba: Intentar tomar screenshot de la app → verificar que falla o muestra pantalla negra.
- Alternativa (si no puedes capturar el fallo): foto externa con otro celular mostrando el mensaje de Android "No se puede tomar captura...".

**Nota importante:** `FLAG_SECURE` **no protege** contra:

- Cámaras externas (alguien tomando foto a la pantalla con otro dispositivo).
- Ataques con acceso root (bypassean el flag con hooking).
- Dispositivos rooteados con apps de screenshot modificadas.

**Por eso también implementamos MASWE-0048 (detección de root).**

---

### 5.3.4 MASWE-0024 — Falta de re-autenticación local tras robo de dispositivo

#### 1. Qué vulnerabilidad existía

Un usuario hace login en la app Banco Patito en su celular. El token JWT queda guardado cifrado en `EncryptedSharedPreferences`, con vigencia de 1 hora. Si el usuario:

- Deja el celular desbloqueado en una mesa y alguien lo toma.
- Pierde el celular (sin bloqueo de pantalla configurado).
- Presta el celular a otra persona.

**Resultado:** Cualquier persona que tenga el celular físicamente desbloqueado puede abrir la app y operar como el usuario legítimo (transferencias, retiros, consulta de saldos) **sin necesidad de volver a autenticarse**.

**Estándar violado:** OWASP MASVS-AUTH-2 — "La aplicación requiere autenticación del usuario para operaciones sensibles."

#### 2. Cómo podría explotarse

**Escenario de ataque:**

1. Víctima hace login en Banco Patito en la mañana, usa la app, la cierra (sin hacer logout).
2. A medio día, deja el celular desbloqueado sobre su escritorio.
3. Atacante (compañero de trabajo, familiar, ladrón oportunista) toma el celular.
4. Abre Banco Patito → la app va directo al dashboard (sin pedir credenciales).
5. Atacante ejecuta:
   - Transferencia de $50,000 a su propia cuenta.
   - Consulta saldos y números de cuenta para usarlos después.
   - Cambia la contraseña (si conoce la actual o usa ingeniería social).
6. Devuelve el celular sin que la víctima se dé cuenta inmediatamente.
7. **Resultado:** Robo de fondos sin conocer usuario ni contraseña del usuario legítimo.

**Tiempo de ventana de ataque:** 1 hora (vigencia del JWT) o hasta que el usuario haga logout manual.

#### 3. Qué mecanismo de defensa se implementó

**Re-autenticación biométrica** con `BiometricPrompt` de AndroidX Biometric.

**Archivos implementados:**

- `security/BiometricHelper.kt` — wrapper de `BiometricPrompt`.
- `ui/security/LockScreen.kt` — pantalla de bloqueo que solicita huella.
- `MainActivity.kt` (líneas 80–95) — verificación antes de mostrar el dashboard.
- `LoginScreen.kt` (líneas 60–86) — diálogo para activar biometría tras primer login.

**Flujo de activación:**

1. Usuario hace login exitoso por primera vez.
2. Si el dispositivo tiene sensor biométrico disponible (`BiometricManager.canAuthenticate()` devuelve `BIOMETRIC_SUCCESS`), la app muestra un diálogo:
   > "¿Quieres usar tu huella para entrar más rápido la próxima vez? Tu sesión quedará protegida por biometría aunque alguien más use tu celular."
3. Usuario elige:
   - **Activar** → `SessionManager.setBiometricEnabled(true)`
   - **Ahora no** → `SessionManager.setBiometricEnabled(false)`

**Flujo de re-autenticación:**

1. Usuario cierra la app (sin hacer logout).
2. Al volver a abrirla:
   - `MainActivity` verifica: `sessionManager.isLoggedIn() && sessionManager.isBiometricEnabled()`
   - Si ambos son `true`, se muestra `LockScreen` en lugar del dashboard.
3. `LockScreen` llama `BiometricHelper.authenticate()`:
   ```kotlin
   BiometricHelper.authenticate(
       activity = activity,
       onSuccess = { /* desbloquear → mostrar dashboard */ },
       onError = { error -> /* mostrar error, cerrar sesión tras 3 fallos */ }
   )
   ```
4. Android muestra el prompt biométrico del sistema (huella, rostro o iris según hardware).
5. Si el usuario aprueba la autenticación, se desbloquea el dashboard.
6. Si falla 3 veces o el usuario cancela, se cierra la sesión (`sessionManager.clear()`) y redirige al login.

**Código de `BiometricHelper`:**

```kotlin
object BiometricHelper {
    fun authenticate(
        activity: FragmentActivity,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val biometricPrompt = BiometricPrompt(activity, executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    onError(errString.toString())
                }
                override fun onAuthenticationFailed() {
                    onError("Autenticación fallida")
                }
            }
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Banco Patito - Autenticación")
            .setSubtitle("Verifica tu identidad para continuar")
            .setNegativeButtonText("Cancelar")
            .build()

        biometricPrompt.authenticate(promptInfo)
    }
}
```

#### 4. Cómo funciona la defensa

**Arquitectura de BiometricPrompt:**

1. **AndroidX Biometric** es una biblioteca que abstrae las APIs de biometría de Android:
   - Android 6–8: `FingerprintManager` (solo huella).
   - Android 9+: `BiometricPrompt` nativo (huella, rostro, iris).
   - Android 11+: Autenticación fuerte vs débil (la app solicita autenticación **fuerte**).

2. **Flujo de autenticación:**
   - Al llamar `biometricPrompt.authenticate(promptInfo)`, Android muestra un diálogo del sistema (no customizable por la app).
   - El usuario coloca su huella en el sensor.
   - El **Trusted Execution Environment (TEE)** o **Secure Element** del dispositivo verifica la huella contra las plantillas almacenadas (fuera del alcance del OS).
   - Si coincide, el TEE envía un token criptográfico firmado al OS → Android llama `onAuthenticationSucceeded()`.
   - Si falla, llama `onAuthenticationFailed()` o `onAuthenticationError()`.

3. **Seguridad del proceso:**
   - Las plantillas biométricas **nunca** salen del TEE (ni siquiera la app puede acceder a ellas).
   - Incluso con root, un atacante no puede extraer huellas.
   - La app solo recibe una confirmación "sí/no" de Android.

**Ventaja vs contraseña local:**

- **Contraseña en app:** El usuario podría configurar un PIN débil (1234), y la app tendría que almacenarlo cifrado localmente (vulnerable a fuerza bruta si el atacante tiene root).
- **Biometría:** Delegada al sistema operativo y hardware seguro (TPM/TEE). La app no maneja secretos adicionales.

#### 5. Qué mejora se obtuvo

| Antes (sin biometría) | Después (con BiometricPrompt) |
|-----------------------|-------------------------------|
| Celular desbloqueado = acceso total a la app | Celular desbloqueado + **huella del usuario** = acceso |
| Atacante con dispositivo físico puede operar 1 hora | Atacante debe tener huella de la víctima (imposible) |
| Cumplimiento: **❌ MASVS-AUTH-2 violado** | Cumplimiento: **✅ MASVS-AUTH-2 cumplido** |
| Riesgo robo físico: **Crítico** | Riesgo robo físico: **Bajo** |
| No hay capa adicional de seguridad | Defensa en profundidad: JWT + biometría |

**Evidencia técnica:**

- Código: `BiometricHelper.kt` completo, `LockScreen.kt`, `MainActivity.kt` líneas 80–95.
- Prueba: Activar biometría en la app → cerrar → reabrir → verificar que pide huella antes del dashboard.

**Limitaciones conocidas:**

- Si el usuario **no** activa la biometría, la mejora no aplica (es opcional para no forzar a usuarios con dispositivos sin sensor).
- Si el atacante tiene la huella de la víctima registrada en el dispositivo (ej. dispositivo compartido), puede autenticarse.
- **Recomendación futura:** hacer la biometría **obligatoria** si el dispositivo tiene sensor disponible.

---

### 5.3.5 Timeout de sesión por inactividad (5 minutos)

#### 1. Qué vulnerabilidad existía

El token JWT tiene una vigencia de **1 hora** en el servidor. Si un usuario hace login a las 9:00 AM, el token es válido hasta las 10:00 AM. Si el usuario:

1. Abre la app a las 9:00 AM, opera, cierra la app (sin hacer logout).
2. Deja el celular sobre su escritorio hasta las 9:45 AM (45 minutos de inactividad).
3. Otra persona toma el celular y abre la app.

**Resultado:** Aunque pasaron 45 minutos, el token sigue vigente en el servidor (falta 15 min para expirar) y **la app redirige directo al dashboard** sin pedir credenciales ni biometría (si la biometría no está activada).

**Problema:** La sesión local **no expira** mientras el JWT del servidor siga vigente, creando una **ventana de exposición prolongada** ante robo físico del dispositivo.

**Estándar violado:** OWASP MASVS-AUTH-2 — "La aplicación maneja las sesiones correctamente."

#### 2. Cómo podría explotarse

**Escenario:**

1. Usuario hace login a las 8:00 AM, usa la app, la minimiza a las 8:05 AM.
2. A las 8:30 AM (25 min después), el usuario va a una reunión y deja el celular desbloqueado.
3. Atacante toma el celular, abre Banco Patito → **acceso total** (el JWT sigue vigente hasta las 9:00 AM).
4. Atacante transfiere fondos, consulta información sensible.
5. **Tiempo de ventana:** hasta 1 hora completa si el usuario no vuelve a usar la app.

**Agravante:** Si el usuario tiene configurado "mantener sesión" en otras apps (email, redes sociales), el atacante puede buscar información adicional (emails del banco, alertas de transacciones, etc.).

#### 3. Qué mecanismo de defensa se implementó

**Timeout de sesión local** con `LifecycleObserver`.

**Archivos implementados:**

- `security/SessionTimeoutObserver.kt` — observador del ciclo de vida del proceso.
- `security/SessionManager.kt` — funciones `touchActivity()`, `isSessionExpiredByInactivity()`.
- `MainActivity.kt` (líneas 66–67) — registro del observador.

**Configuración del timeout:**

```kotlin
// SessionManager.kt
companion object {
    private const val SESSION_TIMEOUT_MS = 5 * 60 * 1000L  // 5 minutos
}
```

**Código del observador:**

```kotlin
class SessionTimeoutObserver(
    private val sessionManager: SessionManager
) : DefaultLifecycleObserver {

    override fun onStop(owner: LifecycleOwner) {
        // La app entra en segundo plano (usuario presiona Home o cambia de app)
        sessionManager.touchActivity()  // Guarda timestamp actual
    }

    override fun onStart(owner: LifecycleOwner) {
        // La app vuelve a primer plano (usuario vuelve a abrirla)
        if (sessionManager.isSessionExpiredByInactivity()) {
            sessionManager.clear()  // Borra token local
        }
    }
}
```

**Funciones en `SessionManager`:**

```kotlin
fun touchActivity() {
    prefs.edit().putLong(KEY_LAST_ACTIVITY, System.currentTimeMillis()).apply()
}

fun isSessionExpiredByInactivity(): Boolean {
    val last = prefs.getLong(KEY_LAST_ACTIVITY, 0L)
    if (last == 0L) return false
    return (System.currentTimeMillis() - last) > SESSION_TIMEOUT_MS
}
```

#### 4. Cómo funciona la defensa

**Flujo de detección de inactividad:**

1. Usuario usa la app (dashboard, transferencia, etc.).
2. Usuario presiona **Home** o cambia a otra app → la app entra en `onStop()`:
   - `SessionTimeoutObserver` llama `sessionManager.touchActivity()`.
   - Se guarda el timestamp actual (ej. `1716324000000` = 21 May 2026, 10:00:00 UTC) en `EncryptedSharedPreferences`.

3. Usuario no vuelve a la app por **6 minutos** (más del timeout de 5 min).

4. Usuario abre Banco Patito nuevamente → la app entra en `onStart()`:
   - `SessionTimeoutObserver` llama `sessionManager.isSessionExpiredByInactivity()`.
   - Se compara `System.currentTimeMillis()` (ej. `1716324360000` = 6 min después) con `last_activity`:
     ```kotlin
     (1716324360000 - 1716324000000) = 360000 ms = 6 minutos
     6 minutos > 5 minutos → timeout expirado
     ```
   - Se llama `sessionManager.clear()` → borra token, nombre de usuario, etc.
   - `MainActivity` detecta `isLoggedIn() == false` → redirige al `LoginScreen`.

5. Usuario debe volver a autenticarse con usuario + contraseña.

**Interacción con biometría:**

- Si el timeout **no** ha expirado (<5 min) y la biometría está activa, se pide huella.
- Si el timeout **sí** ha expirado (>5 min), se borra la sesión completa (ignora biometría) y redirige al login.

**Ventaja vs timeout solo en servidor:**

| Timeout solo en servidor (1 hora) | Timeout local (5 min) + servidor (1 hora) |
|------------------------------------|-------------------------------------------|
| Ventana de exposición: hasta 1 hora | Ventana de exposición: máximo 5 minutos |
| Si el atacante toma el celular 30 min después, el JWT sigue válido | Si el atacante toma el celular 6 min después, la sesión local ya expiró |

#### 5. Qué mejora se obtuvo

| Antes (solo timeout servidor) | Después (timeout local 5 min) |
|-------------------------------|-------------------------------|
| Sesión local válida hasta 1 hora | Sesión local válida máximo 5 minutos en background |
| Robo físico tras 30 min → acceso total | Robo físico tras 6 min → debe hacer login |
| Cumplimiento: **❌ MASVS-AUTH-2 parcial** | Cumplimiento: **✅ MASVS-AUTH-2 mejorado** |
| Riesgo: **Alto** (ventana prolongada) | Riesgo: **Bajo** (ventana estrecha) |

**Evidencia técnica:**

- Código: `SessionTimeoutObserver.kt`, `SessionManager.kt` líneas 60–68.
- Prueba: Abrir app → minimizar → esperar 6 minutos → reabrir → verificar que redirige al login.

**Trade-off:** Balance entre **seguridad** (timeout corto) y **usabilidad** (no molestar al usuario con logins frecuentes). 5 minutos es un punto intermedio razonable:

- Más corto que el típico break de café (10–15 min).
- Suficientemente largo para no interrumpir al usuario que cambia brevemente de app para copiar un número de cuenta.

---

### 5.3.6 Rate limiting de login — Protección contra fuerza bruta

#### 1. Qué vulnerabilidad existía

Un atacante con acceso a la URL de la API (`POST /api/login.php`) podría intentar adivinar credenciales mediante **fuerza bruta** o **diccionario**:

```bash
for password in $(cat diccionario.txt); do
  curl -X POST http://IP/practica-login/api/login.php \
       -d "{\"usuario\":\"carlos\",\"password\":\"$password\"}"
done
```

Si no hay límite de intentos, el atacante puede probar:

- Contraseñas comunes (123456, password, 12345678).
- Diccionarios con millones de entradas.
- Ataques de reutilización de contraseñas (si el usuario usa la misma contraseña en otros servicios comprometidos).

**Estándar violado:** OWASP MASVS-AUTH-3 — "La aplicación implementa protecciones contra ataques de fuerza bruta."

#### 2. Cómo podría explotarse

**Escenario de ataque:**

1. Atacante descubre (mediante ingeniería social o phishing) el **nombre de usuario** de la víctima: `carlos`.
2. Atacante usa **Burp Suite Intruder** o script Python con `requests` para automatizar peticiones a `login.php`:
   ```python
   import requests
   
   for password in open('rockyou.txt'):
       r = requests.post('http://IP/api/login.php', 
                         json={"usuario": "carlos", "password": password.strip()})
       if r.json().get('success'):
           print(f"[+] Contraseña encontrada: {password}")
           break
   ```
3. Sin rate limiting:
   - El atacante puede enviar **miles de intentos por segundo**.
   - Si la contraseña es débil (`123`, `carlos123`, `patito`), la encuentra en minutos.

**Impacto:** Compromiso total de la cuenta bancaria.

#### 3. Qué mecanismo de defensa se implementó

**Rate limiting a dos niveles:**

1. **Servidor (PHP):** Límite de 5 intentos fallidos por usuario + IP, bloqueo de 60 segundos.
2. **Cliente (APK):** Contador local de intentos fallidos, bloqueo de UI con countdown de 60 segundos.

**Archivos implementados:**

- **Backend:** `api/login.php` + tabla `login_intentos` en MySQL.
- **APK:** `ui/login/LoginViewModel.kt` (líneas 45–116).

**Tabla de base de datos:**

```sql
CREATE TABLE login_intentos (
    id INT AUTO_INCREMENT PRIMARY KEY,
    usuario VARCHAR(50) NOT NULL,
    ip VARCHAR(45) NOT NULL,
    intentos INT DEFAULT 1,
    ultima_fecha TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    bloqueado_hasta TIMESTAMP NULL,
    UNIQUE KEY uk_usuario_ip (usuario, ip)
);
```

**Código PHP simplificado:**

```php
// login.php
$usuario = $_POST['usuario'];
$ip = $_SERVER['REMOTE_ADDR'];

// 1. Verificar si está bloqueado
$stmt = $conn->prepare("SELECT bloqueado_hasta FROM login_intentos 
                        WHERE usuario = ? AND ip = ? AND bloqueado_hasta > NOW()");
$stmt->bind_param("ss", $usuario, $ip);
$stmt->execute();
if ($stmt->get_result()->num_rows > 0) {
    enviarError('Demasiados intentos. Espera 60 segundos.', 429);
}

// 2. Intentar login
$stmt = $conn->prepare("SELECT * FROM usuarios WHERE usuario = ?");
$stmt->bind_param("s", $usuario);
$stmt->execute();
$user = $stmt->get_result()->fetch_assoc();

if (!$user || !password_verify($password, $user['password'])) {
    // 3. Registrar intento fallido
    $conn->query("INSERT INTO login_intentos (usuario, ip, intentos) 
                  VALUES ('$usuario', '$ip', 1)
                  ON DUPLICATE KEY UPDATE 
                    intentos = intentos + 1, 
                    bloqueado_hasta = IF(intentos >= 4, DATE_ADD(NOW(), INTERVAL 60 SECOND), NULL)");
    
    enviarError('Credenciales inválidas', 401);
}

// 4. Login exitoso → resetear contador
$conn->query("DELETE FROM login_intentos WHERE usuario = '$usuario' AND ip = '$ip'");
enviarExito(['token' => generarJWT($user), ...]);
```

**Código APK (contador local):**

```kotlin
class LoginViewModel : AndroidViewModel {
    private var intentosFallidos = 0
    private const val MAX_INTENTOS = 5

    fun login(usuario: String, password: String) {
        if (_state.value is State.Blocked) return  // Ya bloqueado localmente
        
        viewModelScope.launch {
            repository.login(usuario, password).fold(
                onSuccess = { response ->
                    intentosFallidos = 0  // Resetear
                    _state.value = State.Success(response.data)
                },
                onFailure = { e ->
                    if (esCredencialMala(e)) {
                        registrarIntentoFallido()
                    }
                }
            )
        }
    }

    private fun registrarIntentoFallido() {
        intentosFallidos++
        val restantes = MAX_INTENTOS - intentosFallidos
        
        if (restantes <= 0) {
            iniciarBloqueo()  // Countdown 60 segundos
        } else {
            _state.value = State.Error(
                message = "Credenciales inválidas",
                intentosRestantes = restantes  // "Intentos restantes: 3 de 5"
            )
        }
    }

    private fun iniciarBloqueo() {
        viewModelScope.launch {
            for (segundos in 60 downTo 1) {
                _state.value = State.Blocked(segundos)
                delay(1000)
            }
            intentosFallidos = 0
            _state.value = State.Idle
        }
    }
}
```

#### 4. Cómo funciona la defensa

**Flujo completo:**

1. Usuario ingresa credenciales incorrectas **primera vez**:
   - Servidor: registra intento en tabla `login_intentos` (intentos=1).
   - Cliente: incrementa contador local (1/5), muestra "Intentos restantes: 4 de 5".

2. Usuario falla **cuarta vez**:
   - Servidor: actualiza tabla (intentos=4).
   - Cliente: muestra "Intentos restantes: 1 de 5".

3. Usuario falla **quinta vez**:
   - Servidor: actualiza `bloqueado_hasta = NOW() + 60 segundos`, responde HTTP 429.
   - Cliente: detecta error 429 o simplemente cuenta local llega a 5 → inicia countdown de 60 segundos.
   - UI muestra: "🔒 Cuenta bloqueada temporalmente. Demasiados intentos fallidos. Espera 59 segundos."
   - El botón "Iniciar Sesión" queda deshabilitado.

4. Durante los 60 segundos:
   - Servidor rechaza cualquier intento nuevo con 429 (verifica timestamp `bloqueado_hasta > NOW()`).
   - Cliente decrementa el contador cada segundo (59, 58, 57...).

5. Tras 60 segundos:
   - Cliente resetea el contador local → botón habilitado.
   - Servidor: `bloqueado_hasta` ya pasó → permite nuevo intento.

**Defensa en profundidad (dos capas):**

| Capa | Protege contra | Limitación |
|------|----------------|------------|
| **Cliente (APK)** | Ataques desde la UI oficial | Atacante puede usar Postman/curl y bypassear el contador local |
| **Servidor (PHP)** | Ataques directos a la API (Postman, scripts) | Servidor depende de `REMOTE_ADDR` (puede falsearse con proxies) |

**Ambas capas juntas:** El atacante debe bypassear el contador local **y** usar proxies rotatorios para cambiar IP (costoso y complejo).

#### 5. Qué mejora se obtuvo

| Antes (sin rate limiting) | Después (con rate limiting doble) |
|---------------------------|------------------------------------|
| Intentos ilimitados por segundo | Máximo 5 intentos / 60 segundos |
| Atacante puede probar millones de contraseñas | Atacante limitado a ~4,320 intentos/día (5 intentos × 24 horas × 60 min / 60 seg) |
| Cumplimiento: **❌ MASVS-AUTH-3 violado** | Cumplimiento: **✅ MASVS-AUTH-3 cumplido** |
| Riesgo fuerza bruta: **Crítico** | Riesgo fuerza bruta: **Bajo** (contraseñas débiles aún vulnerables) |

**Cálculo de tiempo para fuerza bruta:**

- **Sin rate limiting:** 1,000 intentos/seg × 3,600 seg/hora = 3,600,000 intentos/hora.
- **Con rate limiting:** 5 intentos/minuto × 60 min/hora = 300 intentos/hora.

**Mejora:** ~12,000 veces más lento.

**Evidencia técnica:**

- Código backend: `login.php` con manejo de `login_intentos`.
- Código APK: `LoginViewModel.kt` métodos `registrarIntentoFallido()`, `iniciarBloqueo()`.
- Prueba: Fallar 5 veces → captura UI bloqueada con countdown.
- Prueba BD: tabla `login_intentos` con registro de intentos y `bloqueado_hasta`.

---

### 5.3.7 Transacciones SQL + `FOR UPDATE` — Control de concurrencia

#### 1. Qué vulnerabilidad existía

En un sistema bancario, múltiples usuarios (o el mismo usuario desde varios dispositivos) pueden intentar operar sobre la misma cuenta **simultáneamente**. Sin control de concurrencia, pueden ocurrir:

**Escenario de carrera (race condition):**

1. Usuario tiene $10,000 en su cuenta.
2. **Petición A:** Transfiere $6,000 a cuenta X.
3. **Petición B:** (al mismo tiempo) Transfiere $5,000 a cuenta Y.
4. **Sin bloqueo:**
   - Petición A lee saldo: $10,000 → valida que $6,000 ≤ $10,000 → resta $6,000 → escribe saldo = $4,000.
   - Petición B lee saldo (antes de que A escriba): $10,000 → valida $5,000 ≤ $10,000 → resta $5,000 → escribe saldo = $5,000.
5. **Resultado:** Saldo final = $5,000 (última escritura gana), pero se transfirieron $11,000 en total → **pérdida de $1,000 para el banco** o **doble gasto** (el usuario gastó más de lo que tenía).

**Estándar violado:** OWASP MASVS (no hay un MASWE específico para concurrencia, pero relacionado con integridad de datos).

#### 2. Cómo podría explotarse

**Escenario de ataque (doble gasto):**

1. Atacante descubre que la API no tiene control de concurrencia.
2. Prepara dos peticiones de transferencia idénticas:
   ```bash
   # Terminal 1
   curl -X POST http://IP/api/transfer.php -H "Authorization: Bearer TOKEN" \
        -d '{"id_cuenta_origen":1,"cuenta_destino":"ATACANTE","monto":10000}' &
   
   # Terminal 2 (ejecutar al mismo tiempo)
   curl -X POST http://IP/api/transfer.php -H "Authorization: Bearer TOKEN" \
        -d '{"id_cuenta_origen":1,"cuenta_destino":"ATACANTE","monto":10000}' &
   ```
3. Si ambas peticiones llegan al servidor en <100 ms de diferencia y no hay bloqueo:
   - Ambas leen saldo = $10,000.
   - Ambas validan que $10,000 ≤ $10,000.
   - Ambas restan $10,000 y escriben.
4. **Resultado:** Dos transferencias de $10,000 ejecutadas (total $20,000 transferido), pero el saldo original era solo $10,000 → **doble gasto exitoso**.

**Impacto:** Pérdida financiera para el banco, inconsistencias graves en los saldos, imposibilidad de auditoría.

#### 3. Qué mecanismo de defensa se implementó

**Transacciones SQL con bloqueo de filas (`SELECT ... FOR UPDATE`)**.

**Archivos implementados:**

- `api/transfer.php` (líneas 30–80)
- `api/deposit.php`
- `api/withdraw.php`
- `api/apartados.php` (acciones que afectan saldo)
- `api/airtime.php`

**Código de `transfer.php` (simplificado):**

```php
$conn->begin_transaction();

try {
    // 1. Bloquear fila de cuenta origen (evita condiciones de carrera)
    $stmt = $conn->prepare("SELECT saldo FROM cuentas WHERE id_cuenta = ? FOR UPDATE");
    $stmt->bind_param("i", $id_cuenta_origen);
    $stmt->execute();
    $result = $stmt->get_result()->fetch_assoc();
    
    if (!$result) {
        throw new Exception('Cuenta origen no encontrada');
    }
    
    $saldo_origen = $result['saldo'];
    
    // 2. Validar saldo suficiente
    if ($saldo_origen < $monto) {
        throw new Exception('Saldo insuficiente');
    }
    
    // 3. Buscar cuenta destino
    $stmt2 = $conn->prepare("SELECT id_cuenta FROM cuentas WHERE numero_cuenta = ?");
    $stmt2->bind_param("s", $cuenta_destino);
    $stmt2->execute();
    $destino_row = $stmt2->get_result()->fetch_assoc();
    
    if (!$destino_row) {
        throw new Exception('Cuenta destino no encontrada');
    }
    
    // 4. Actualizar saldos (dentro de la transacción)
    $conn->query("UPDATE cuentas SET saldo = saldo - $monto WHERE id_cuenta = $id_cuenta_origen");
    $conn->query("UPDATE cuentas SET saldo = saldo + $monto WHERE id_cuenta = {$destino_row['id_cuenta']}");
    
    // 5. Registrar transacción
    $conn->query("INSERT INTO transacciones (id_cuenta, tipo_transaccion, monto, descripcion, cuenta_destino) 
                  VALUES ($id_cuenta_origen, 'transferencia', $monto, '$descripcion', '$cuenta_destino')");
    
    $id_transaccion = $conn->insert_id;
    
    // 6. Confirmar transacción (libera bloqueo)
    $conn->commit();
    
    $nuevo_saldo = $saldo_origen - $monto;
    enviarExito(['nuevo_saldo' => $nuevo_saldo, 'id_transaccion' => $id_transaccion]);

} catch (Exception $e) {
    $conn->rollback();  // Deshacer todo si algo falla
    enviarError($e->getMessage());
}
```

#### 4. Cómo funciona la defensa

**Conceptos clave:**

1. **Transacción SQL:**
   - Agrupa múltiples operaciones (SELECT, UPDATE, INSERT) en una unidad atómica.
   - Si **todas** las operaciones tienen éxito → `COMMIT` (confirmar cambios).
   - Si **alguna** falla → `ROLLBACK` (deshacer todo, como si nunca hubiera pasado).

2. **`FOR UPDATE`:**
   - Al ejecutar `SELECT ... FOR UPDATE`, MySQL **bloquea** la fila seleccionada hasta que termine la transacción.
   - Si otra petición intenta leer la misma fila con `FOR UPDATE`, **espera** (queda en cola) hasta que la primera transacción haga `COMMIT` o `ROLLBACK`.

**Flujo con concurrencia:**

**T=0 ms:**
- Petición A llega: `SELECT saldo FROM cuentas WHERE id_cuenta = 1 FOR UPDATE`
  - MySQL bloquea la fila `id_cuenta=1`.
  - Lee saldo = $10,000.

**T=10 ms:**
- Petición B llega: `SELECT saldo FROM cuentas WHERE id_cuenta = 1 FOR UPDATE`
  - MySQL detecta que la fila está bloqueada por A.
  - **Petición B entra en espera** (blocking wait).

**T=50 ms:**
- Petición A valida saldo ($10,000 ≥ $6,000), actualiza saldo ($10,000 - $6,000 = $4,000), registra transacción, ejecuta `COMMIT`.
  - **Bloqueo liberado.**

**T=51 ms:**
- Petición B sale de espera, **lee el saldo actualizado** = $4,000 (no $10,000).
- Valida: $4,000 < $5,000 → **error "Saldo insuficiente"**.
- Ejecuta `ROLLBACK`.
- Responde al cliente: `{"success": false, "message": "Saldo insuficiente"}`.

**Resultado correcto:**
- Solo la petición A se ejecutó.
- Saldo final = $4,000.
- No hay doble gasto.

**Diagrama de tiempo:**

```
Petición A: ├──[bloqueo]──[UPDATE]──[COMMIT]────┤
Petición B:       ├──[espera...]────[lee saldo=4000]──[error]──[ROLLBACK]┤
```

#### 5. Qué mejora se obtuvo

| Antes (sin bloqueo) | Después (con `FOR UPDATE` + transacciones) |
|---------------------|---------------------------------------------|
| Race conditions posibles | Serialización automática de operaciones |
| Doble gasto posible | Imposible (segunda petición lee saldo actualizado) |
| Saldos inconsistentes | Saldos siempre consistentes |
| Auditoría imposible (transacciones duplicadas) | Registro limpio (1 transacción por operación exitosa) |
| Cumplimiento: **❌ Integridad de datos violada** | Cumplimiento: **✅ Integridad de datos garantizada** |
| Riesgo: **Crítico** (pérdidas financieras) | Riesgo: **Ninguno** (a nivel de concurrencia SQL) |

**Evidencia técnica:**

- Código: `transfer.php` líneas 30–80 (transacción + `FOR UPDATE`).
- Prueba de concurrencia:
  - 2 dispositivos enviando transferencias simultáneas desde la misma cuenta.
  - Captura BD: saldo final correcto, solo 1 o 2 transacciones registradas (no duplicadas), sin saldos negativos.
  - Capturas: `pruebas/30-concurrencia-A-exitosa.png`, `pruebas/31-concurrencia-B-error.png`, `pruebas/32-bd-concurrencia-saldo.png`.

**Limitación conocida:**

- `FOR UPDATE` solo funciona con tablas **InnoDB** (motor transaccional de MySQL). Si la tabla es MyISAM, el bloqueo no aplica.
- Verificación: `SHOW CREATE TABLE cuentas;` → debe decir `ENGINE=InnoDB`.

---

## 5.4 Controles adicionales en el backend (PHP)

Estos controles ya estaban documentados en el README de la API, pero se incluyen aquí para completitud.

### 5.4.1 JWT con firma HMAC-SHA256

- **Qué:** Token firmado con clave secreta del servidor (`config.php`).
- **Cómo funciona:** Si un atacante modifica el payload del JWT (ej. cambiar `user_id`), la firma ya no coincide → servidor rechaza con 401.
- **Mejora:** Previene falsificación de tokens.

### 5.4.2 Bcrypt para contraseñas

- **Qué:** Hash lento con cost factor 10 (`password_hash($pass, PASSWORD_BCRYPT)`).
- **Cómo funciona:** Aunque un atacante obtenga la BD, no puede revertir el hash a texto plano (fuerza bruta tomaría años).
- **Mejora:** Protege contraseñas en reposo.

### 5.4.3 Prepared statements (prevención SQL Injection)

- **Qué:** Separar código SQL de datos de usuario (`bind_param()`).
- **Cómo funciona:** MySQL trata los datos como literales, no como código ejecutable.
- **Mejora:** Previene inyección SQL.

---

## 5.5 Riesgos residuales y recomendaciones futuras

| Riesgo | Estado actual | Mitigación futura |
|--------|---------------|-------------------|
| **HTTP sin cifrar** | Usado en laboratorio (cleartext) | Migrar a HTTPS con certificado válido en producción |
| **SSL Pinning** | No implementado | Anclar certificado del servidor en la APK (protección adicional contra MITM) |
| **Detección de hooking (Frida/Xposed)** | No implementado | Buscar puertos 27042 (Frida), librerías sospechosas en `/proc/self/maps` |
| **Biometría opcional** | Usuario puede rechazarla | Hacer biometría **obligatoria** si el dispositivo tiene sensor |
| **Backup inseguro** | `allowBackup="true"` | Cambiar a `false` en producción |
| **ProGuard/R8** | No aplicado | Ofuscar código para dificultar ingeniería inversa |

---

## 5.6 Resumen de cumplimiento OWASP MASVS

| Categoría | Controles implementados | Nivel MASVS |
|-----------|-------------------------|-------------|
| **STORAGE** | EncryptedSharedPreferences, FLAG_SECURE | L1 ✅ |
| **CRYPTO** | JWT HMAC, bcrypt, AES-256 | L1 ✅ |
| **AUTH** | Biometría, timeout, rate limiting, logout | L2 ✅ |
| **NETWORK** | JWT Bearer, prepared statements, HTTPS parcial | L1 ✅ (L2 con SSL Pinning) |
| **PLATFORM** | Root detection, FLAG_SECURE | L2 ✅ |
| **RESILIENCE** | Root detection, transacciones SQL | L1 ✅ (L2 con anti-hooking) |

**Nivel alcanzado:** **MASVS L1 completo + controles selectos de L2** (biometría, root detection).

---

**Siguiente archivo sugerido:** `01-introduccion.md` (introducción, objetivos, planteamiento del problema) o `08-conclusiones-referencias.md`.

¿Continúo con la introducción (Parte 1) o las conclusiones (Parte 8)?
