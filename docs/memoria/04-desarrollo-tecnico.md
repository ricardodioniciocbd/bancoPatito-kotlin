# Parte 4 — Desarrollo técnico

> Esta sección documenta **cómo se construyó** el sistema Banco Patito, desde la estructura del proyecto Android hasta las decisiones de arquitectura, pantallas, comunicación con la API y sincronización con el backend PHP.

---

## 4.1 Visión general y stack tecnológico

**Proyecto:** APK nativa Android conectada a API REST PHP (XAMPP) + MySQL.

| Capa | Tecnología |
|------|------------|
| **Frontend móvil** | Kotlin + Jetpack Compose |
| **Arquitectura** | MVVM simplificado (ViewModel + Repository) |
| **Navegación** | Jetpack Navigation Compose |
| **HTTP** | Retrofit 2 + OkHttp 4 + Gson |
| **Almacenamiento local** | EncryptedSharedPreferences (AndroidX Security Crypto) |
| **Seguridad móvil** | BiometricPrompt, FLAG_SECURE, detección de root |
| **Backend** | PHP 8.x (XAMPP), JWT (Firebase PHP-JWT), bcrypt |
| **Base de datos** | MySQL 8.0 (`validar`) |
| **Servidor web** | Apache 2.4 (XAMPP) |
| **Herramientas dev** | Android Studio Ladybug, Gradle 8.x, Postman, Wireshark |

**Requisitos mínimos APK:** Android 8.0 (API 26+), biometría opcional (AndroidX Biometric).

---

## 4.2 Estructura del proyecto Android

### 4.2.1 Organización de paquetes

```
app/src/main/java/com/cbd/bancopatitov1/
├── MainActivity.kt                      ← Punto de entrada, orquestador de seguridad
├── navigation/
│   └── NavGraph.kt                      ← Rutas y navegación entre pantallas
├── ui/
│   ├── theme/                           ← Colores, tipografía, tema Material 3
│   ├── login/
│   │   ├── LoginScreen.kt               ← Pantalla de inicio de sesión
│   │   └── LoginViewModel.kt            ← Lógica: validar, llamar API, guardar token
│   ├── dashboard/
│   │   ├── DashboardScreen.kt           ← Pantalla principal con cuentas y saldos
│   │   └── DashboardViewModel.kt        ← Sync API, logout
│   ├── transfer/
│   │   ├── TransferScreen.kt            ← Formulario de transferencia
│   │   └── TransferViewModel.kt         ← Validar cuenta destino, POST transfer
│   ├── deposit/
│   │   ├── DepositScreen.kt             ← Depósito a otra cuenta
│   │   └── DepositViewModel.kt
│   ├── withdraw/
│   │   ├── WithdrawScreen.kt            ← Retiro de efectivo virtual
│   │   └── WithdrawViewModel.kt
│   ├── history/
│   │   ├── HistoryScreen.kt             ← Historial paginado
│   │   └── HistoryViewModel.kt
│   ├── apartados/
│   │   ├── ApartadosScreen.kt           ← Gestión de apartados (crear, abonar, retirar)
│   │   └── ApartadosViewModel.kt
│   ├── airtime/
│   │   ├── AirtimeScreen.kt             ← Compra de tiempo aire
│   │   └── AirtimeViewModel.kt
│   ├── profile/
│   │   ├── ChangePasswordScreen.kt      ← Cambio de contraseña
│   │   └── ChangePasswordViewModel.kt
│   ├── cards/
│   │   ├── CardsScreen.kt               ← Info de tarjetas / seguridad
│   │   └── CardsViewModel.kt
│   └── security/
│       ├── LockScreen.kt                ← Pantalla de bloqueo biométrico
│       └── BlockedScreen.kt             ← Dispositivo rooteado
├── data/
│   ├── api/
│   │   ├── ApiService.kt                ← Contratos Retrofit (12 endpoints)
│   │   └── RetrofitClient.kt            ← Configuración HTTP + JWT interceptor
│   ├── model/
│   │   └── Models.kt                    ← DTOs JSON (ApiResponse, LoginData, SyncData...)
│   └── repository/
│       └── BankRepository.kt            ← Capa intermedia: llama ApiService, maneja errores
├── security/
│   ├── SessionManager.kt                ← EncryptedSharedPreferences, timeout, biometría
│   ├── BiometricHelper.kt               ← Wrapper de BiometricPrompt
│   ├── RootDetector.kt                  ← Detección de root
│   └── SessionTimeoutObserver.kt        ← LifecycleObserver para inactividad
└── util/
    ├── Constants.kt                     ← BASE_URL de la API
    └── TransaccionUtil.kt               ← Helpers de formato

app/src/main/res/
├── drawable/
│   └── patito_feo.png                   ← Logo de la app
├── values/
│   ├── strings.xml
│   ├── colors.xml
│   └── themes.xml
└── xml/
    ├── backup_rules.xml
    └── data_extraction_rules.xml

app/build.gradle.kts                      ← Dependencias (Compose, Retrofit, Security Crypto...)
```

---

### 📸 **CAPTURA 1 — Estructura del proyecto**

**Qué capturar:** Panel izquierdo de Android Studio (Project view) expandido mostrando:
- `com.cbd.bancopatitov1/` con las carpetas `ui/`, `data/`, `security/`, `navigation/`, `util/`
- Algunos archivos visibles dentro de cada carpeta

**Nombre sugerido:** `evidencias/codigo/01-estructura-proyecto.png`

**Para qué:** Mostrar en el PDF que el código está organizado profesionalmente por capas.

---

## 4.3 Arquitectura MVVM aplicada

El proyecto sigue el patrón **Model-View-ViewModel** simplificado:

```
┌─────────────┐
│   Screen    │  ← UI declarativa en Compose
│ (Composable)│     Observa estados del ViewModel
└──────┬──────┘
       │
       ↓
┌──────────────┐
│  ViewModel   │  ← Lógica de presentación
│              │     Expone StateFlow/State
└──────┬───────┘     Llama al Repository
       │
       ↓
┌───────────────┐
│  Repository   │  ← Capa de datos
│ BankRepository│     Llama a ApiService
└──────┬────────┘     Maneja errores/401
       │
       ↓
┌───────────────┐
│  ApiService   │  ← Contratos Retrofit
│  (Retrofit)   │     HTTP + JSON
└───────────────┘
```

**Ventajas en este proyecto:**

- **Separación de responsabilidades:** la UI no hace llamadas HTTP directas.
- **Reusabilidad:** `BankRepository` centraliza el manejo de 401 (token expirado).
- **Testabilidad:** los ViewModels pueden probarse sin Android Framework.
- **Estado reactivo:** cambios en el ViewModel actualizan la UI automáticamente (Compose).

**Ejemplo concreto:** `TransferScreen` → `TransferViewModel` → `BankRepository.transfer()` → `ApiService.transfer()` → `transfer.php`.

---

### 📸 **CAPTURA 2 — Diagrama MVVM (opcional, si usas Mermaid Live)**

O puedes capturar el texto del diagrama anterior renderizado en VS Code con la extensión Mermaid, o simplemente referenciarlo en el PDF.

---

## 4.4 Punto de entrada: `MainActivity.kt`

**Ubicación:** `com.cbd.bancopatitov1.MainActivity`

### Responsabilidades

1. **FLAG_SECURE** (MASWE-0049): bloquea screenshots/grabación.
2. **Detección de root** (MASWE-0048): muestra `BlockedScreen` si el dispositivo está comprometido.
3. **LockScreen biométrico** (MASWE-0024): si el usuario activó biometría y tiene sesión, pide huella antes del dashboard.
4. **Timeout observer:** registra `SessionTimeoutObserver` para cerrar sesión tras 5 min en background.

### Fragmento clave del código

```kotlin
class MainActivity : FragmentActivity() {
    
    private lateinit var sessionManager: SessionManager
    private lateinit var timeoutObserver: SessionTimeoutObserver

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // ── 1. MASWE-0049 — Bloqueo de capturas de pantalla ──────────
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )

        sessionManager = SessionManager(applicationContext)

        // ── 2. MASWE-0048 — Detección de root ────────────────────────
        val isRooted = RootDetector.isDeviceRooted(applicationContext)

        // ── 4. Registrar observador del ciclo de vida del proceso ────
        timeoutObserver = SessionTimeoutObserver(sessionManager)
        ProcessLifecycleOwner.get().lifecycle.addObserver(timeoutObserver)

        setContent {
            BancoPatitov1Theme {
                if (isRooted) {
                    BlockedScreen()
                } else {
                    AppContent()  // Navega según sesión
                }
            }
        }
    }

    @Composable
    private fun AppContent() {
        val needsBiometric = sessionManager.isLoggedIn() 
                          && sessionManager.isBiometricEnabled()
        var biometricUnlocked by remember { mutableStateOf(!needsBiometric) }

        if (needsBiometric && !biometricUnlocked) {
            LockScreen(onAuthenticated = { biometricUnlocked = true })
        } else {
            BancoPatitNavGraph(sessionManager)
        }
    }
}
```

**Decisión de diseño:** toda la seguridad preventiva (root, screenshots, biometría) se valida **antes** de entrar a las pantallas de negocio.

---

### 📸 **CAPTURA 3 — `MainActivity.kt` completo**

**Qué capturar:** Archivo `MainActivity.kt` abierto en el editor, mostrando las líneas clave (FLAG_SECURE, root, biometric).

**Nombre sugerido:** `evidencias/codigo/02-MainActivity.png`

---

## 4.5 Capa de seguridad

### 4.5.1 `SessionManager.kt` — Almacenamiento cifrado del token

**Ubicación:** `security/SessionManager.kt`

**Propósito:** guardar el JWT, datos del usuario y preferencias de sesión de forma **cifrada** en el dispositivo.

**Tecnología:** `EncryptedSharedPreferences` de AndroidX Security Crypto.

#### Cómo funciona `EncryptedSharedPreferences`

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

**Cifrado aplicado:**

- **Claves** del mapa: AES-256-SIV
- **Valores** (token JWT, nombre, etc.): AES-256-GCM
- **Clave maestra:** protegida por **Android Keystore** (hardware-backed en dispositivos compatibles).

**MASWE-0001 mitigada:** sin esto, el token quedaría en `/data/data/com.cbd.bancopatitov1/shared_prefs/` en texto plano, legible con root o backup no cifrado.

#### Funciones principales

| Función | Uso |
|---------|-----|
| `saveToken(token)` | Guardar JWT tras login exitoso |
| `getToken()` | Leer JWT para el interceptor HTTP |
| `saveUserInfo(nombre, usuario, correo)` | Guardar perfil tras login |
| `isLoggedIn()` | `true` si existe token |
| `touchActivity()` | Actualizar timestamp de última actividad |
| `isSessionExpiredByInactivity()` | `true` si pasaron >5 min en background |
| `setBiometricEnabled(enabled)` | Activar/desactivar re-auth biométrica |
| `clear()` | Borrar toda la sesión (logout, 401) |

**Timeout de sesión:** `SESSION_TIMEOUT_MS = 5 * 60 * 1000L` (5 minutos).

---

### 📸 **CAPTURA 4 — `SessionManager.kt`**

**Qué capturar:** Archivo completo (105 líneas), enfocándote en:
- La creación de `EncryptedSharedPreferences`
- Funciones `saveToken()`, `getToken()`, `isSessionExpiredByInactivity()`, `clear()`

**Nombre sugerido:** `evidencias/codigo/03-SessionManager.png`

---

### 4.5.2 `BiometricHelper.kt` — Re-autenticación biométrica

**Ubicación:** `security/BiometricHelper.kt`

**MASWE-0024:** aunque un atacante tenga el celular desbloqueado y el JWT vigente en `EncryptedSharedPreferences`, si el usuario activó la biometría, se le pide huella/rostro antes de entrar al dashboard.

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

**Uso:** `LockScreen` llama `BiometricHelper.authenticate()` al cargar; si el usuario aprueba, desbloquea `AppContent()`.

---

### 📸 **CAPTURA 5 — `BiometricHelper.kt`**

**Nombre sugerido:** `evidencias/codigo/04-BiometricHelper.png`

---

### 4.5.3 `RootDetector.kt` — Detección de dispositivo rooteado

**Ubicación:** `security/RootDetector.kt`

**MASWE-0048:** dispositivos con root pueden leer `/data/data/` de otras apps, exponer tokens, bypassear FLAG_SECURE, etc.

```kotlin
object RootDetector {
    fun isDeviceRooted(context: Context): Boolean {
        return checkRootFiles() || checkRootManagementApps(context)
    }

    private fun checkRootFiles(): Boolean {
        val paths = arrayOf(
            "/system/app/Superuser.apk",
            "/sbin/su",
            "/system/bin/su",
            "/system/xbin/su",
            "/data/local/xbin/su",
            "/data/local/bin/su",
            "/system/sd/xbin/su",
            "/data/local/su"
        )
        return paths.any { File(it).exists() }
    }

    private fun checkRootManagementApps(context: Context): Boolean {
        val packages = arrayOf(
            "com.noshufou.android.su",
            "com.thirdparty.superuser",
            "eu.chainfire.supersu",
            "com.koushikdutta.superuser",
            "com.topjohnwu.magisk"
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

**Limitación:** un atacante avanzado puede bypassear estas comprobaciones con Frida/Xposed; la detección es **disuasoria**, no infalible.

---

### 📸 **CAPTURA 6 — `RootDetector.kt`**

**Nombre sugerido:** `evidencias/codigo/05-RootDetector.png`

---

### 4.5.4 `SessionTimeoutObserver.kt` — Timeout por inactividad

**Ubicación:** `security/SessionTimeoutObserver.kt`

Implementa `LifecycleObserver` para detectar cuando la app entra en **segundo plano** (pausa) y **vuelve** (resume).

```kotlin
class SessionTimeoutObserver(private val sessionManager: SessionManager) : DefaultLifecycleObserver {

    override fun onStop(owner: LifecycleOwner) {
        sessionManager.touchActivity()  // Guardar timestamp al pausar
    }

    override fun onStart(owner: LifecycleOwner) {
        if (sessionManager.isSessionExpiredByInactivity()) {
            sessionManager.clear()  // Sesión expirada → borrar token
        }
    }
}
```

**Comportamiento:** si cierras la app y vuelves después de 5 minutos, al entrar `MainActivity` detecta que no hay token y redirige al login.

---

### 📸 **CAPTURA 7 — `SessionTimeoutObserver.kt`**

**Nombre sugerido:** `evidencias/codigo/06-SessionTimeoutObserver.png`

---

## 4.6 Capa de datos

### 4.6.1 `Constants.kt` — Configuración de la URL base

**Ubicación:** `util/Constants.kt`

```kotlin
object Constants {
    const val BASE_URL = "http://172.20.10.3/practica-login/api/"
}
```

**Decisión:** URL configurable para emulador vs celular físico. En producción iría con dominio real + HTTPS.

---

### 📸 **CAPTURA 8 — `Constants.kt`**

**Nombre sugerido:** `evidencias/codigo/07-Constants.png`

---

### 4.6.2 `Models.kt` — DTOs JSON

**Ubicación:** `data/model/Models.kt`

Define las **clases de datos** que mapean las respuestas JSON del servidor.

#### Respuesta estándar

Todos los endpoints devuelven:

```json
{
  "success": true,
  "message": "Operación exitosa",
  "data": { ... }
}
```

Modelo Kotlin:

```kotlin
data class ApiResponse<T>(
    val success: Boolean,
    val message: String,
    val data: T?
)
```

#### Modelos principales

| Modelo | Uso |
|--------|-----|
| `LoginRequest` | Body del POST `/login.php` |
| `LoginData` | Respuesta: token, usuario, cuentas |
| `SyncData` | Respuesta de `/sync.php`: cuentas, transacciones, apartados |
| `Cuenta` | Cuenta bancaria básica |
| `CuentaSync` | Cuenta + transacciones recientes |
| `Transaccion` | Movimiento bancario |
| `Apartado` | Fondo de ahorro virtual |
| `TransferRequest`, `DepositRequest`, `WithdrawRequest` | Bodies de operaciones |
| `OperationData` | Respuesta tras operación: nuevo_saldo, id_transaccion |

**Anotaciones especiales:**

```kotlin
data class Apartado(
    val id_apartado: Int,
    val nombre: String,
    @SerializedName(value = "monto_actual", alternate = ["saldo", "monto"])
    val monto_actual: Double = 0.0,
    // ...
)
```

Esto permite que Gson acepte distintos nombres de campo del backend (compatibilidad con cambios en el API).

---

### 📸 **CAPTURA 9 — `Models.kt` (parcial)**

**Qué capturar:** Primeras 80–100 líneas mostrando `ApiResponse`, `LoginData`, `SyncData`, `Apartado` con `@SerializedName`.

**Nombre sugerido:** `evidencias/codigo/08-Models.png`

---

### 4.6.3 `ApiService.kt` — Contratos Retrofit

**Ubicación:** `data/api/ApiService.kt`

Define los **12 endpoints** como funciones `suspend` (coroutines).

```kotlin
interface ApiService {

    @POST("login.php")
    suspend fun login(@Body request: LoginRequest): ApiResponse<LoginData>

    @POST("logout.php")
    suspend fun logout(): ApiResponse<EmptyData>

    @GET("sync.php")
    suspend fun sync(): ApiResponse<SyncData>

    @POST("transfer.php")
    suspend fun transfer(@Body request: TransferRequest): ApiResponse<OperationData>

    @POST("deposit.php")
    suspend fun deposit(@Body request: DepositRequest): ApiResponse<OperationData>

    @POST("withdraw.php")
    suspend fun withdraw(@Body request: WithdrawRequest): ApiResponse<OperationData>

    @GET("history.php")
    suspend fun getHistory(
        @Query("id_cuenta") idCuenta: Int,
        @Query("limit") limit: Int = 50,
        @Query("offset") offset: Int = 0
    ): ApiResponse<HistoryData>

    @GET("apartados.php")
    suspend fun getApartados(@Query("id_cuenta") idCuenta: Int): ApiResponse<ApartadosData>

    @POST("apartados.php")
    suspend fun postApartado(@Body request: ApartadoActionRequest): ApiResponse<ApartadoData>

    @GET("airtime.php")
    suspend fun getAirtimeCatalogRaw(): JsonObject

    @POST("airtime.php")
    suspend fun buyAirtime(@Body request: AirtimeRequest): ApiResponse<AirtimeData>

    @POST("change_password.php")
    suspend fun changePassword(@Body request: ChangePasswordRequest): ApiResponse<EmptyData>
}
```

**Clave:** todas son `suspend` → se llaman desde coroutines (scope del ViewModel).

---

### 📸 **CAPTURA 10 — `ApiService.kt` completo**

**Nombre sugerido:** `evidencias/codigo/09-ApiService.png`

---

### 4.6.4 `RetrofitClient.kt` — Configuración HTTP + JWT Interceptor

**Ubicación:** `data/api/RetrofitClient.kt`

**MASWE-0008/0009:** el JWT **no** se hardcodea; se inyecta dinámicamente desde `SessionManager` vía interceptor.

```kotlin
object RetrofitClient {

    fun create(sessionManager: SessionManager): ApiService {
        val jwtInterceptor = okhttp3.Interceptor { chain ->
            val token = sessionManager.getToken()
            val request = chain.request().newBuilder().apply {
                if (token != null) {
                    addHeader("Authorization", "Bearer $token")
                }
                addHeader("Accept", "application/json")
            }.build()
            chain.proceed(request)
        }

        // MASWE-0009 — Logs solo en debug
        val loggingInterceptor = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.ENABLE_HTTP_LOGS) {
                HttpLoggingInterceptor.Level.BODY
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }

        val okHttpClient = OkHttpClient.Builder()
            .addInterceptor(jwtInterceptor)
            .addInterceptor(loggingInterceptor)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()

        return Retrofit.Builder()
            .baseUrl(Constants.BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ApiService::class.java)
    }
}
```

**Decisión:** `ENABLE_HTTP_LOGS` es una constante de `build.gradle.kts`:

```kotlin
buildTypes {
    debug {
        buildConfigField("boolean", "ENABLE_HTTP_LOGS", "true")
    }
    release {
        buildConfigField("boolean", "ENABLE_HTTP_LOGS", "false")
    }
}
```

En **release**, los tokens JWT nunca aparecen en Logcat.

---

### 📸 **CAPTURA 11 — `RetrofitClient.kt`**

**Nombre sugerido:** `evidencias/codigo/10-RetrofitClient.png`

---

### 📸 **CAPTURA 12 — `app/build.gradle.kts` (buildTypes)**

**Qué capturar:** Bloque `buildTypes` donde se define `ENABLE_HTTP_LOGS`.

**Nombre sugerido:** `evidencias/codigo/11-BuildConfig.png`

---

### 4.6.5 `BankRepository.kt` — Capa intermedia

**Ubicación:** `data/repository/BankRepository.kt`

Centraliza llamadas a `ApiService` y maneja:

- Respuestas `success: false` → devolver error al ViewModel.
- Respuesta **401 Unauthorized** → limpiar sesión y redirigir al login.

```kotlin
class BankRepository(
    private val apiService: ApiService,
    private val sessionManager: SessionManager
) {

    suspend fun sync(): Result<SyncData> {
        return try {
            val response = apiService.sync()
            if (response.success && response.data != null) {
                Result.success(response.data)
            } else {
                Result.failure(Exception(response.message))
            }
        } catch (e: HttpException) {
            if (e.code() == 401) {
                sessionManager.clear()  // Token expirado
            }
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun transfer(request: TransferRequest): Result<OperationData> {
        return try {
            val response = apiService.transfer(request)
            if (response.success && response.data != null) {
                Result.success(response.data)
            } else {
                Result.failure(Exception(response.message))
            }
        } catch (e: HttpException) {
            if (e.code() == 401) sessionManager.clear()
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ... métodos similares para deposit, withdraw, history, etc.
}
```

**Patrón:** todos los métodos devuelven `Result<T>` para que el ViewModel maneje éxito/error de forma segura.

---

### 📸 **CAPTURA 13 — `BankRepository.kt` (métodos principales)**

**Nombre sugerido:** `evidencias/codigo/12-BankRepository.png`

---

## 4.7 Navegación

### `NavGraph.kt` — Rutas y flujo de pantallas

**Ubicación:** `navigation/NavGraph.kt`

Define las **rutas** con Jetpack Navigation Compose.

```kotlin
object Routes {
    const val LOGIN = "login"
    const val DASHBOARD = "dashboard"
    const val TRANSFER = "transfer/{idCuenta}"
    const val DEPOSIT = "deposit/{idCuenta}"
    const val WITHDRAW = "withdraw/{idCuenta}"
    const val HISTORY = "history/{idCuenta}"
    const val APARTADOS = "apartados/{idCuenta}"
    const val AIRTIME = "airtime/{idCuenta}"
    const val CHANGE_PASSWORD = "change_password"
    const val CARDS = "cards"

    fun transfer(id: Int) = "transfer/$id"
    fun deposit(id: Int) = "deposit/$id"
    // ...
}
```

**NavGraph:**

```kotlin
@Composable
fun BancoPatitNavGraph(sessionManager: SessionManager) {
    val navController = rememberNavController()
    val start = if (sessionManager.isLoggedIn()) Routes.DASHBOARD else Routes.LOGIN

    fun goLogin() = navController.navigate(Routes.LOGIN) {
        popUpTo(0) { inclusive = true }
    }

    NavHost(navController = navController, startDestination = start) {

        composable(Routes.LOGIN) {
            LoginScreen(onLoginSuccess = {
                navController.navigate(Routes.DASHBOARD) {
                    popUpTo(Routes.LOGIN) { inclusive = true }
                }
            })
        }

        composable(Routes.DASHBOARD) {
            DashboardScreen(
                onNavigateToTransfer = { navController.navigate(Routes.transfer(it)) },
                onNavigateToDeposit = { navController.navigate(Routes.deposit(it)) },
                // ...
                onLogout = { goLogin() }
            )
        }

        composable(Routes.TRANSFER, arguments = listOf(navArgument("idCuenta") { type = NavType.IntType })) {
            TransferScreen(
                idCuenta = it.arguments?.getInt("idCuenta") ?: 0,
                onBack = { navController.popBackStack() },
                onUnauthorized = { goLogin() }
            )
        }

        // ... resto de pantallas
    }
}
```

**Decisión:** pantalla inicial (`startDestination`) depende de si existe token en `SessionManager`.

---

### 📸 **CAPTURA 14 — `NavGraph.kt` (Routes + composables principales)**

**Nombre sugerido:** `evidencias/codigo/13-NavGraph.png`

---

---

## 4.8 Pantallas UI — Descripción detallada

Cada pantalla se construye con **Jetpack Compose** (UI declarativa) + un **ViewModel** que gestiona estado y lógica.

### 4.8.1 `LoginScreen` — Inicio de sesión

**Ubicación:** `ui/login/LoginScreen.kt` + `LoginViewModel.kt`

#### Responsabilidades

1. Capturar usuario y contraseña.
2. Llamar a `POST /api/login.php` vía `LoginViewModel`.
3. **Rate limiting local:** tras 5 intentos fallidos, bloquear UI 60 segundos (defensa en profundidad; el servidor ya tiene rate limiting).
4. Mostrar intentos restantes.
5. Si login exitoso: ofrecer activar biometría (solo la primera vez).
6. Guardar token JWT + datos del usuario en `SessionManager`.
7. Navegar a `DashboardScreen`.

#### Fragmento clave del código (LoginViewModel)

```kotlin
class LoginViewModel(application: Application) : AndroidViewModel(application) {

    sealed class State {
        object Idle : State()
        object Loading : State()
        data class Success(val data: LoginData) : State()
        data class Error(val message: String, val intentosRestantes: Int? = null) : State()
        data class Blocked(val segundosRestantes: Int) : State()
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    private var intentosFallidos = 0
    private const val MAX_INTENTOS = 5

    fun login(usuario: String, password: String) {
        if (_state.value is State.Blocked) return
        if (usuario.isBlank() || password.isBlank()) {
            _state.value = State.Error("Ingresa tu usuario y contraseña")
            return
        }

        viewModelScope.launch {
            _state.value = State.Loading
            repository.login(usuario.trim(), password).fold(
                onSuccess = { response ->
                    if (response.success && response.data != null) {
                        intentosFallidos = 0  // Resetear contador
                        sessionManager.saveToken(response.data.token)
                        sessionManager.saveUserInfo(
                            response.data.user.nombre_completo,
                            response.data.user.usuario,
                            response.data.user.correo
                        )
                        _state.value = State.Success(response.data)
                    } else {
                        registrarIntentoFallido(response.message)
                    }
                },
                onFailure = { e ->
                    if (esCredencialMala(e)) registrarIntentoFallido(mensaje)
                    else _state.value = State.Error(mensaje)
                }
            )
        }
    }

    private fun registrarIntentoFallido(mensajeServidor: String) {
        intentosFallidos++
        val restantes = MAX_INTENTOS - intentosFallidos
        if (restantes <= 0) {
            iniciarBloqueo()  // Countdown 60s
        } else {
            _state.value = State.Error(
                message = mensajeServidor,
                intentosRestantes = restantes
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

**Decisión:** el bloqueo local evita spam de peticiones incluso antes de que el servidor responda 429 (rate limiting del backend).

#### Fragmento del Screen (UI)

```kotlin
@Composable
fun LoginScreen(onLoginSuccess: () -> Unit, vm: LoginViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    var usuario by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showBiometricPrompt by remember { mutableStateOf(false) }

    // Tras login exitoso, ofrecer activar biometría
    LaunchedEffect(state) {
        if (state is LoginViewModel.State.Success) {
            val sm = SessionManager(context)
            if (BiometricHelper.checkAvailability(context) == Status.Available
                && !sm.isBiometricEnabled()) {
                showBiometricPrompt = true
            } else {
                onLoginSuccess()
            }
        }
    }

    // UI: tarjeta de login con usuario, contraseña, botón
    // Mensaje de error con intentos restantes (ej. "Intentos restantes: 3 de 5")
    // Bloqueo temporal con countdown si state is Blocked
}
```

---

### 📸 **CAPTURAS LOGIN**

| # | Qué capturar | Nombre sugerido |
|---|--------------|-----------------|
| 15 | `LoginScreen.kt` (líneas 30–90 y 170–260) | `codigo/14-LoginScreen.png` |
| 16 | `LoginViewModel.kt` (métodos `login`, `registrarIntentoFallido`, `iniciarBloqueo`) | `codigo/15-LoginViewModel.png` |
| 17 | **UI:** Pantalla de login vacía (antes de ingresar datos) | `evidencias/apk/01-login-inicio.png` |
| 18 | **UI:** Login con error ("Credenciales inválidas" + intentos restantes 3/5) | `evidencias/apk/02-login-error.png` |
| 19 | **UI:** Login bloqueado tras 5 intentos (countdown 60s) | `evidencias/apk/03-login-bloqueado.png` |
| 20 | **UI:** Dialog de activación de biometría tras login exitoso | `evidencias/apk/04-login-biometric-prompt.png` |

---

### 4.8.2 `DashboardScreen` — Pantalla principal

**Ubicación:** `ui/dashboard/DashboardScreen.kt` + `DashboardViewModel.kt`

#### Responsabilidades

1. Llamar a `GET /api/sync.php` al cargar y **al volver** de otras pantallas (auto-refresh con `LifecycleObserver`).
2. Mostrar:
   - Saldo total (suma de todas las cuentas)
   - Tarjeta por cada cuenta con 4 botones: Transferir, Depositar, Retirar, Historial
   - Grid de servicios: Apartados, Tiempo Aire, Tarjetas
   - Últimas 5 transacciones de la primera cuenta
3. TopBar con:
   - Nombre del usuario
   - Botón refresh manual
   - Menú: Cambiar contraseña, Cerrar sesión
4. Logout: llama `POST /api/logout.php` + limpia `SessionManager` → redirige al login.
5. Si el servidor responde **401** (token expirado): limpiar sesión y redirigir automáticamente.

#### Fragmento del ViewModel

```kotlin
data class DashboardUiState(
    val isLoading: Boolean = true,
    val syncData: SyncData? = null,
    val error: String? = null,
    val navigateToLogin: Boolean = false
)

class DashboardViewModel(application: Application) : AndroidViewModel(application) {

    private val sessionManager = SessionManager(application)
    private val repository = BankRepository(RetrofitClient.create(sessionManager))

    private val _state = MutableStateFlow(DashboardUiState())
    val state: StateFlow<DashboardUiState> = _state.asStateFlow()

    val nombreCompleto: String
        get() = sessionManager.getNombreCompleto() ?: "Usuario"

    init {
        sync()
    }

    fun sync() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            repository.sync().fold(
                onSuccess = { response ->
                    if (response.success && response.data != null) {
                        _state.update { it.copy(isLoading = false, syncData = response.data) }
                    } else {
                        _state.update { it.copy(isLoading = false, error = response.message) }
                    }
                },
                onFailure = { e ->
                    // OWASP MASWE — Control de sesiones:
                    // Si 401 → token expirado → limpiar sesión local
                    if (e is HttpException && e.code() == 401) {
                        sessionManager.clear()
                        _state.update { it.copy(isLoading = false, navigateToLogin = true) }
                    } else {
                        _state.update {
                            it.copy(isLoading = false, error = "Sin conexión. Verifica XAMPP.")
                        }
                    }
                }
            )
        }
    }

    fun logout() {
        viewModelScope.launch {
            repository.logout()  // Invalidar JWT en blacklist
            sessionManager.clear()
            _state.update { it.copy(navigateToLogin = true) }
        }
    }
}
```

**Decisión:** el `DisposableEffect` con `LifecycleObserver` relanza `sync()` al **volver** al dashboard (evento `ON_RESUME`), garantizando saldos actualizados tras operaciones en otras pantallas.

#### Fragmento del Screen (UI)

```kotlin
@Composable
fun DashboardScreen(
    onNavigateToTransfer: (Int) -> Unit,
    onNavigateToHistory: (Int) -> Unit,
    // ... resto de callbacks
    onLogout: () -> Unit,
    vm: DashboardViewModel = viewModel()
) {
    val state by vm.state.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    // Auto-refresh al volver de otras pantallas
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.sync()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(topBar = { DashboardTopBar(vm.nombreCompleto, ...) }) { padding ->
        when {
            state.isLoading -> CircularProgressIndicator(...)
            state.error != null -> ErrorBox(...)
            state.syncData != null -> {
                LazyColumn {
                    item { SaldoTotalCard(state.syncData!!.saldo_total) }
                    items(state.syncData!!.cuentas) { cuenta ->
                        CuentaCard(cuenta, onTransferir, onDepositar, ...)
                    }
                    item { ServiciosGrid(...) }
                    items(transacciones) { TransaccionItem(it) }
                }
            }
        }
    }
}
```

**Elementos visuales:**

- **SaldoTotalCard:** gradiente azul, saldo en grande.
- **CuentaCard:** muestra `numero_cuenta` (últimos 4 dígitos), saldo, saldo disponible si hay apartados, 4 botones en 2 filas.
- **ServiciosGrid:** 3 tarjetas (Apartados, Tiempo Aire, Tarjetas) con emoji, título y subtítulo.
- **TransaccionItem:** tipo (icono), descripción, monto con signo +/- y color verde/rojo.

---

### 📸 **CAPTURAS DASHBOARD**

| # | Qué capturar | Nombre sugerido |
|---|--------------|-----------------|
| 21 | `DashboardScreen.kt` (líneas 35–143 con Scaffold, sync, LazyColumn) | `codigo/16-DashboardScreen.png` |
| 22 | `DashboardViewModel.kt` completo (init, sync, logout, 401) | `codigo/17-DashboardViewModel.png` |
| 23 | **UI:** Dashboard cargando (CircularProgressIndicator) | `evidencias/apk/05-dashboard-loading.png` |
| 24 | **UI:** Dashboard con datos (saldo total, 1–2 cuentas, servicios, transacciones) | `evidencias/apk/06-dashboard-datos.png` |
| 25 | **UI:** TopBar con menú desplegado (Cambiar contraseña, Cerrar sesión) | `evidencias/apk/07-dashboard-menu.png` |

---

### 4.8.3 `TransferScreen` — Transferencia entre cuentas

**Ubicación:** `ui/transfer/TransferScreen.kt` + `TransferViewModel.kt`

#### Responsabilidades

1. Recibir `idCuenta` de origen (parámetro de navegación).
2. Capturar: cuenta destino (número de 10 dígitos), monto, descripción opcional.
3. Validar:
   - Cuenta destino ≠ cuenta origen
   - Monto > 0
   - Formato de cuenta válido (10 dígitos numéricos)
4. Llamar a `POST /api/transfer.php`.
5. Mostrar resultado: nuevo saldo, id de transacción, fecha.
6. Botón "Volver al dashboard" tras éxito.

#### Fragmento del ViewModel

```kotlin
class TransferViewModel(application: Application) : AndroidViewModel(application) {

    sealed class State {
        object Idle : State()
        object Loading : State()
        data class Success(val data: OperationData) : State()
        data class Error(val message: String) : State()
        object Unauthorized : State()
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    fun transfer(idCuentaOrigen: Int, cuentaDestino: String, monto: Double, descripcion: String) {
        if (!validarEntradas(cuentaDestino, monto)) return

        viewModelScope.launch {
            _state.value = State.Loading
            val request = TransferRequest(idCuentaOrigen, cuentaDestino, monto, descripcion)
            repository.transfer(request).fold(
                onSuccess = { response ->
                    if (response.success && response.data != null) {
                        _state.value = State.Success(response.data)
                    } else {
                        _state.value = State.Error(response.message)
                    }
                },
                onFailure = { e ->
                    if (e is HttpException && e.code() == 401) {
                        _state.value = State.Unauthorized
                    } else {
                        _state.value = State.Error(mensajeError(e))
                    }
                }
            )
        }
    }

    private fun validarEntradas(cuentaDestino: String, monto: Double): Boolean {
        when {
            cuentaDestino.length != 10 || !cuentaDestino.all { it.isDigit() } -> {
                _state.value = State.Error("Número de cuenta debe tener 10 dígitos")
                return false
            }
            monto <= 0 -> {
                _state.value = State.Error("El monto debe ser mayor a $0")
                return false
            }
        }
        return true
    }
}
```

**Decisión:** validación en cliente (UX rápida) + validación en servidor (seguridad).

#### Fragmento del Screen

```kotlin
@Composable
fun TransferScreen(idCuenta: Int, onBack: () -> Unit, onUnauthorized: () -> Unit, ...) {
    val state by vm.state.collectAsState()
    var cuentaDestino by remember { mutableStateOf("") }
    var monto by remember { mutableStateOf("") }
    var descripcion by remember { mutableStateOf("") }

    LaunchedEffect(state) {
        if (state is TransferViewModel.State.Unauthorized) onUnauthorized()
    }

    Scaffold(topBar = { TopAppBar("Transferir", onBack) }) {
        when {
            state is State.Success -> {
                // Pantalla de éxito: ícono check, nuevo saldo, botón volver
            }
            else -> {
                // Formulario: cuenta destino, monto, descripción, botón transferir
                // Mostrar loading o error según state
            }
        }
    }
}
```

---

### 📸 **CAPTURAS TRANSFER**

| # | Qué capturar | Nombre sugerido |
|---|--------------|-----------------|
| 26 | `TransferScreen.kt` (formulario completo) | `codigo/18-TransferScreen.png` |
| 27 | `TransferViewModel.kt` (métodos `transfer`, validación) | `codigo/19-TransferViewModel.png` |
| 28 | **UI:** Formulario de transferencia vacío | `evidencias/apk/08-transfer-form.png` |
| 29 | **UI:** Transferencia con error de validación ("cuenta debe tener 10 dígitos") | `evidencias/apk/09-transfer-error-validacion.png` |
| 30 | **UI:** Transferencia exitosa (pantalla de éxito con nuevo saldo) | `evidencias/apk/10-transfer-exitosa.png` |

---

### 4.8.4 `DepositScreen` — Depósito a otra cuenta

**Similar a Transfer**, pero el endpoint es `POST /api/deposit.php`. El formulario es idéntico (cuenta destino, monto, descripción).

### 📸 **CAPTURAS DEPOSIT**

| # | Qué capturar | Nombre sugerido |
|---|--------------|-----------------|
| 31 | `DepositScreen.kt` + `DepositViewModel.kt` (captura única de ambos) | `codigo/20-Deposit.png` |
| 32 | **UI:** Depósito exitoso | `evidencias/apk/11-deposito-exitoso.png` |

---

### 4.8.5 `WithdrawScreen` — Retiro de efectivo virtual

**Ubicación:** `ui/withdraw/WithdrawScreen.kt` + `WithdrawViewModel.kt`

Formulario más simple: solo **monto** y **descripción** opcional. Endpoint: `POST /api/withdraw.php`.

### 📸 **CAPTURAS WITHDRAW**

| # | Qué capturar | Nombre sugerido |
|---|--------------|-----------------|
| 33 | `WithdrawScreen.kt` + `WithdrawViewModel.kt` | `codigo/21-Withdraw.png` |
| 34 | **UI:** Retiro exitoso | `evidencias/apk/12-retiro-exitoso.png` |

---

### 4.8.6 `HistoryScreen` — Historial de movimientos

**Ubicación:** `ui/history/HistoryScreen.kt` + `HistoryViewModel.kt`

#### Responsabilidades

1. Llamar a `GET /api/history.php?id_cuenta={idCuenta}&limit=50`.
2. Mostrar lista paginada de transacciones.
3. Filtro por tipo opcional (deposito, retiro, transferencia, tiempo_aire, apartado).
4. Cada ítem muestra: tipo, descripción, fecha, monto (+/-), saldo después.

### 📸 **CAPTURAS HISTORY**

| # | Qué capturar | Nombre sugerido |
|---|--------------|-----------------|
| 35 | `HistoryScreen.kt` + `HistoryViewModel.kt` | `codigo/22-History.png` |
| 36 | **UI:** Historial con lista de transacciones | `evidencias/apk/13-historial.png` |

---

### 4.8.7 `ApartadosScreen` — Gestión de apartados

**Ubicación:** `ui/apartados/ApartadosScreen.kt` + `ApartadosViewModel.kt`

#### Responsabilidades

1. Llamar a `GET /api/apartados.php?id_cuenta={id}` → lista de apartados activos.
2. Mostrar cada apartado:
   - Nombre, monto actual, monto meta, barra de progreso, fecha meta.
3. **4 acciones** sobre cada apartado:
   - **Abonar:** agregar dinero desde saldo disponible.
   - **Retirar:** devolver dinero al saldo disponible.
   - **Cerrar:** eliminar apartado y devolver fondos.
   - **Ver detalles** (opcional).
4. **Crear apartado nuevo:** botón flotante o modal.
5. Endpoint: `POST /api/apartados.php` con `action` (crear, abonar, retirar, cerrar).

#### Fragmento del ViewModel

```kotlin
fun abonarApartado(idApartado: Int, monto: Double) {
    val request = ApartadoActionRequest("abonar", idApartado = idApartado, monto = monto)
    postAction(request)
}

fun crearApartado(idCuenta: Int, nombre: String, montoInicial: Double, montoMeta: Double, fechaMeta: String?) {
    val request = ApartadoActionRequest("crear", idCuenta = idCuenta, nombre = nombre, monto = montoInicial, monto_meta = montoMeta, fecha_meta = fechaMeta)
    postAction(request)
}
```

### 📸 **CAPTURAS APARTADOS**

| # | Qué capturar | Nombre sugerido |
|---|--------------|-----------------|
| 37 | `ApartadosScreen.kt` + `ApartadosViewModel.kt` | `codigo/23-Apartados.png` |
| 38 | **UI:** Lista de apartados (mínimo 2 apartados visibles) | `evidencias/apk/14-apartados-lista.png` |
| 39 | **UI:** Dialog de crear apartado nuevo | `evidencias/apk/15-apartados-crear.png` |
| 40 | **UI:** Abonar a apartado exitoso | `evidencias/apk/16-apartados-abonar.png` |

---

### 4.8.8 `AirtimeScreen` — Compra de tiempo aire

**Ubicación:** `ui/airtime/AirtimeScreen.kt` + `AirtimeViewModel.kt`

#### Responsabilidades

1. Llamar a `GET /api/airtime.php` → catálogo de operadores y montos disponibles.
2. Formulario:
   - Seleccionar operador (Telcel, AT&T, Movistar, etc.)
   - Ingresar número telefónico (10 dígitos)
   - Seleccionar monto (chips: $20, $30, $50, $100, $150, $200, $300, $500)
3. Llamar a `POST /api/airtime.php`.
4. Mostrar referencia de compra tras éxito.

### 📸 **CAPTURAS AIRTIME**

| # | Qué capturar | Nombre sugerido |
|---|--------------|-----------------|
| 41 | `AirtimeScreen.kt` + `AirtimeViewModel.kt` | `codigo/24-Airtime.png` |
| 42 | **UI:** Formulario de tiempo aire (operadores, teléfono, montos) | `evidencias/apk/17-airtime-form.png` |
| 43 | **UI:** Compra exitosa con referencia | `evidencias/apk/18-airtime-exitoso.png` |

---

### 4.8.9 `ChangePasswordScreen` — Cambio de contraseña

**Ubicación:** `ui/profile/ChangePasswordScreen.kt` + `ChangePasswordViewModel.kt`

#### Responsabilidades

1. Capturar: contraseña actual, nueva, confirmar nueva.
2. Validar:
   - Contraseña actual no vacía.
   - Nueva contraseña ≠ actual.
   - Nueva == confirmar.
   - (Opcional) requisitos de complejidad.
3. Llamar a `POST /api/change_password.php`.
4. Al éxito: mostrar mensaje y volver al dashboard.

### 📸 **CAPTURAS CHANGE PASSWORD**

| # | Qué capturar | Nombre sugerido |
|---|--------------|-----------------|
| 44 | `ChangePasswordScreen.kt` + `ChangePasswordViewModel.kt` | `codigo/25-ChangePassword.png` |
| 45 | **UI:** Formulario de cambio de contraseña | `evidencias/apk/19-change-password.png` |
| 46 | **UI:** Cambio exitoso | `evidencias/apk/20-change-password-exitoso.png` |

---

### 4.8.10 `CardsScreen` — Información de tarjetas / seguridad

**Ubicación:** `ui/cards/CardsScreen.kt` + `CardsViewModel.kt`

Pantalla **informativa** (no operativa). Muestra consejos de seguridad, lista de tarjetas asociadas (mock o real según backend).

### 📸 **CAPTURAS CARDS**

| # | Qué capturar | Nombre sugerido |
|---|--------------|-----------------|
| 47 | `CardsScreen.kt` | `codigo/26-Cards.png` |
| 48 | **UI:** Pantalla de tarjetas | `evidencias/apk/21-cards.png` |

---

### 4.8.11 `LockScreen` — Bloqueo biométrico

**Ubicación:** `ui/security/LockScreen.kt`

Pantalla que se muestra cuando `sessionManager.isBiometricEnabled() == true` y el usuario tiene sesión vigente. Llama a `BiometricHelper.authenticate()`.

### 📸 **CAPTURAS LOCK**

| # | Qué capturar | Nombre sugerido |
|---|--------------|-----------------|
| 49 | `LockScreen.kt` | `codigo/27-LockScreen.png` |
| 50 | **UI:** Pantalla de bloqueo biométrico (con prompt del sistema Android) | `evidencias/apk/22-lock-biometric.png` |

---

### 4.8.12 `BlockedScreen` — Dispositivo rooteado

**Ubicación:** `ui/security/BlockedScreen.kt`

Pantalla estática que se muestra si `RootDetector.isDeviceRooted() == true`. Bloquea el uso de la app.

### 📸 **CAPTURAS BLOCKED**

| # | Qué capturar | Nombre sugerido |
|---|--------------|-----------------|
| 51 | `BlockedScreen.kt` | `codigo/28-BlockedScreen.png` |
| 52 | **UI:** Pantalla de dispositivo bloqueado | `evidencias/apk/23-blocked-root.png` |

---

## 4.9 Backend PHP — Breve

**Ubicación:** `C:\xampp\htdocs\practica-login\`

### Estructura de carpetas

```
practica-login/
├── api/
│   ├── login.php              ← POST: autenticación + JWT
│   ├── logout.php             ← POST: invalidar JWT (blacklist)
│   ├── sync.php               ← GET: dashboard completo
│   ├── transfer.php           ← POST: transferencia con transacción SQL
│   ├── deposit.php            ← POST: depósito
│   ├── withdraw.php           ← POST: retiro
│   ├── history.php            ← GET: historial paginado
│   ├── apartados.php          ← GET/POST: gestión apartados
│   ├── airtime.php            ← GET/POST: tiempo aire
│   ├── change_password.php    ← POST: cambio de contraseña
│   ├── accounts.php           ← GET: lista de cuentas
│   ├── balance.php            ← GET: saldo de cuenta específica
│   └── config.php             ← JWT secret, conexión MySQL, validación token
├── database/
│   ├── banco_patito.sql       ← Esquema inicial
│   └── migracion_v2.sql       ← Apartados, tiempo aire, blacklist, rate limiting
├── index.php                  ← Página web (login fase 1 y fase 2)
├── dashboard.php              ← Panel web: cuentas, movimientos
├── apartados.php              ← Gestión web de apartados
├── tiempo_aire.php            ← Recargas web
├── generar_hashes.php         ← Migración de contraseñas a bcrypt
└── README.md                  ← Documentación de endpoints
```

### Seguridad implementada en PHP

| Mecanismo | Dónde | Qué hace |
|-----------|-------|----------|
| **JWT** | `config.php`, todos los endpoints | Firma HMAC-SHA256, expiración 1 hora |
| **Blacklist** | `tokens_blacklist` tabla, `logout.php` | Invalidar tokens tras cerrar sesión |
| **Rate limiting** | `login_intentos` tabla, `login.php` | 5 intentos / 60 s por usuario + IP |
| **Bcrypt** | `login.php`, `change_password.php` | Hash seguro de contraseñas |
| **Prepared statements** | Todos los endpoints | Prevenir SQL injection |
| **Transacciones SQL** | `transfer.php`, `deposit.php`, etc. | Garantizar atomicidad |
| **`FOR UPDATE`** | Operaciones financieras | Bloqueo de fila durante transacción (control de concurrencia) |
| **CORS headers** | `config.php` | Permitir peticiones desde Android |

### Ejemplo: `transfer.php` con transacción y bloqueo

```php
<?php
require_once 'config.php';

$data = validarToken();  // Devuelve user_id o aborta con 401
$input = json_decode(file_get_contents('php://input'), true);

$id_cuenta_origen = $input['id_cuenta_origen'];
$cuenta_destino = $input['cuenta_destino'];
$monto = $input['monto'];
$descripcion = $input['descripcion'] ?? 'Transferencia';

// Validaciones
if ($monto <= 0) enviarError('Monto inválido');

// Transacción SQL con FOR UPDATE
$conn->begin_transaction();

try {
    // 1. Bloquear fila de cuenta origen (evita condiciones de carrera)
    $stmt = $conn->prepare("SELECT saldo FROM cuentas WHERE id_cuenta = ? FOR UPDATE");
    $stmt->bind_param("i", $id_cuenta_origen);
    $stmt->execute();
    $result = $stmt->get_result()->fetch_assoc();
    
    if (!$result) throw new Exception('Cuenta origen no encontrada');
    if ($result['saldo'] < $monto) throw new Exception('Saldo insuficiente');

    // 2. Buscar cuenta destino
    $stmt2 = $conn->prepare("SELECT id_cuenta FROM cuentas WHERE numero_cuenta = ?");
    $stmt2->bind_param("s", $cuenta_destino);
    $stmt2->execute();
    $destino_row = $stmt2->get_result()->fetch_assoc();
    if (!$destino_row) throw new Exception('Cuenta destino no encontrada');

    // 3. Restar de origen
    $conn->query("UPDATE cuentas SET saldo = saldo - $monto WHERE id_cuenta = $id_cuenta_origen");

    // 4. Sumar a destino
    $conn->query("UPDATE cuentas SET saldo = saldo + $monto WHERE id_cuenta = {$destino_row['id_cuenta']}");

    // 5. Registrar transacciones
    $conn->query("INSERT INTO transacciones (id_cuenta, tipo_transaccion, monto, descripcion, cuenta_destino) 
                  VALUES ($id_cuenta_origen, 'transferencia', $monto, '$descripcion', '$cuenta_destino')");
    
    $id_transaccion = $conn->insert_id;

    // 6. Confirmar transacción
    $conn->commit();

    // 7. Devolver nuevo saldo
    $nuevo_saldo = $result['saldo'] - $monto;
    enviarExito([
        'nuevo_saldo' => $nuevo_saldo,
        'id_transaccion' => $id_transaccion,
        'fecha' => date('Y-m-d H:i:s')
    ]);

} catch (Exception $e) {
    $conn->rollback();
    enviarError($e->getMessage());
}
?>
```

**Decisión:** `FOR UPDATE` bloquea la fila de `cuentas` hasta que termine la transacción; si otra petición intenta leer la misma fila, **espera**. Esto evita el problema del doble gasto.

---

### 📸 **CAPTURAS BACKEND**

| # | Qué capturar | Nombre sugerido |
|---|--------------|-----------------|
| 53 | `api/config.php` (validación JWT, conexión MySQL) | `codigo/29-config-php.png` |
| 54 | `api/transfer.php` (transacción SQL + FOR UPDATE) | `codigo/30-transfer-php.png` |
| 55 | `api/login.php` (rate limiting + bcrypt) | `codigo/31-login-php.png` |

---

## 4.10 Sincronización app ↔ web (misma BD)

**Arquitectura de sincronización:**

```
┌─────────────────┐          ┌──────────────┐
│   APK Android   │──HTTP──▶ │   API PHP    │
└─────────────────┘          └──────┬───────┘
                                    │ SQL
                             ┌──────▼───────┐
                             │ MySQL validar│
                             └──────┬───────┘
                                    │ PHP
┌─────────────────┐                │
│  Página web PHP │────────────────┘
└─────────────────┘
```

**No hay comunicación directa** entre app y web; ambas leen/escriben la **misma base de datos** como fuente de verdad.

**Flujo típico:**

1. Usuario hace transferencia en la APK → `transfer.php` actualiza tablas `cuentas` y `transacciones`.
2. Administrador abre `dashboard.php` en el navegador → consulta directa a MySQL → ve el movimiento recién hecho desde la app.
3. Usuario vuelve al dashboard de la APK → `sync.php` lee la BD actualizada → ve el saldo nuevo.

**Ventaja:** no requiere WebSockets ni polling; la BD es el contrato compartido.

---

### 📸 **CAPTURAS SINCRONIZACIÓN**

| # | Qué capturar | Nombre sugerido |
|---|--------------|-----------------|
| 56 | **Web:** Dashboard PHP mostrando una cuenta con saldo X | `evidencias/web/01-web-dashboard-antes.png` |
| 57 | **APK:** Transferencia desde la app (monto Y) | `evidencias/apk/24-transfer-para-web.png` |
| 58 | **Web:** Misma página recargada, saldo = X - Y | `evidencias/web/02-web-dashboard-despues.png` |
| 59 | **BD:** phpMyAdmin con tabla `transacciones` mostrando la nueva fila | `evidencias/base-datos/01-transaccion-nueva.png` |

---

## 4.11 Tabla resumen: Pantalla → Endpoint → Archivos

| Pantalla | Endpoint(s) | Screen | ViewModel | Repository |
|----------|-------------|--------|-----------|------------|
| Login | `POST login.php` | `LoginScreen.kt` | `LoginViewModel.kt` | `BankRepository.login()` |
| Dashboard | `GET sync.php`, `POST logout.php` | `DashboardScreen.kt` | `DashboardViewModel.kt` | `sync()`, `logout()` |
| Transfer | `POST transfer.php` | `TransferScreen.kt` | `TransferViewModel.kt` | `transfer()` |
| Deposit | `POST deposit.php` | `DepositScreen.kt` | `DepositViewModel.kt` | `deposit()` |
| Withdraw | `POST withdraw.php` | `WithdrawScreen.kt` | `WithdrawViewModel.kt` | `withdraw()` |
| History | `GET history.php` | `HistoryScreen.kt` | `HistoryViewModel.kt` | `getHistory()` |
| Apartados | `GET/POST apartados.php` | `ApartadosScreen.kt` | `ApartadosViewModel.kt` | `getApartados()`, `postApartado()` |
| Airtime | `GET/POST airtime.php` | `AirtimeScreen.kt` | `AirtimeViewModel.kt` | `getAirtimeCatalog()`, `buyAirtime()` |
| ChangePassword | `POST change_password.php` | `ChangePasswordScreen.kt` | `ChangePasswordViewModel.kt` | `changePassword()` |
| Cards | — | `CardsScreen.kt` | `CardsViewModel.kt` | — |
| LockScreen | — (biometría local) | `LockScreen.kt` | — | — |
| BlockedScreen | — (detección root local) | `BlockedScreen.kt` | — | — |

---

## 4.12 Resumen de capturas totales

**Código:** 31 capturas (estructura, Main, seguridad, datos, navegación, 12 pantallas, backend)  
**UI APK:** 24+ capturas (cada pantalla: vacía, error, éxito, biometric, root, etc.)  
**Web:** 2 capturas (antes/después de operación desde app)  
**BD:** 1+ captura (phpMyAdmin con transacciones)

**Total estimado:** ~60 capturas para documentar completamente el desarrollo técnico.

---

**Siguiente archivo sugerido:** `05-seguridad-owasp-maswe.md` (formato de 5 puntos por cada mitigación).

¿Quieres que continúe con la Parte 5 (OWASP) o prefieres primero tomar las capturas del código y UI?