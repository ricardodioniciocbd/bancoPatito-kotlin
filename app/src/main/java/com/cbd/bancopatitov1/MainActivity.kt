package com.cbd.bancopatitov1

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ProcessLifecycleOwner
import com.cbd.bancopatitov1.navigation.BancoPatitNavGraph
import com.cbd.bancopatitov1.security.BiometricHelper
import com.cbd.bancopatitov1.security.RootDetector
import com.cbd.bancopatitov1.security.SessionManager
import com.cbd.bancopatitov1.security.SessionTimeoutObserver
import com.cbd.bancopatitov1.ui.security.BlockedScreen
import com.cbd.bancopatitov1.ui.security.LockScreen
import com.cbd.bancopatitov1.ui.theme.BancoPatitov1Theme

/**
 * MainActivity — Punto de entrada y orquestador de seguridad de la app.
 *
 * Es la única Activity del proyecto (arquitectura single-activity con Compose).
 * Antes de mostrar cualquier pantalla de negocio, aplica CUATRO controles de
 * seguridad OWASP MASWE en orden:
 *
 *   1. MASWE-0049 — FLAG_SECURE: impide screenshots y grabación de pantalla.
 *   2. MASWE-0048 — Detección de root: bloquea la app si el dispositivo está
 *      comprometido (Magisk, binarios su, etc.).
 *   3. Timeout de sesión: si el usuario estuvo más de 5 min en background,
 *      se borra el token local y se redirige al login.
 *   4. MASWE-0024 — Re-autenticación biométrica: si el usuario activó la huella,
 *      se exige BiometricPrompt antes de mostrar el dashboard.
 *
 * Hereda de FragmentActivity (no de AppCompatActivity) porque BiometricPrompt
 * necesita el FragmentManager para adjuntar su diálogo del sistema.
 */
class MainActivity : FragmentActivity() {

    // sessionManager maneja el token JWT y datos de sesión guardados cifrados
    private lateinit var sessionManager: SessionManager

    // timeoutObserver escucha el ciclo de vida del PROCESO completo (no solo la Activity)
    // para detectar cuando la app entra en background y guardar el timestamp
    private lateinit var timeoutObserver: SessionTimeoutObserver

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // enableEdgeToEdge extiende la UI bajo la barra de estado y navegación del sistema
        enableEdgeToEdge()

        // ── 1. MASWE-0049 — Bloqueo de capturas de pantalla ──────────────────
        // FLAG_SECURE marca la ventana como "segura":
        //   • Android 5–9: la captura se guarda como pantalla negra.
        //   • Android 10+: el sistema muestra un toast de error al usuario.
        //   • Grabación de pantalla: la app aparece negra en el video.
        // Se aplica ANTES de setContent para que ningún frame quede expuesto.
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )

        // Instanciar el SessionManager con el contexto de la aplicación (no de la Activity)
        // para que no se destruya al rotar la pantalla
        sessionManager = SessionManager(applicationContext)

        // ── 2. MASWE-0048 — Detección de root ────────────────────────────────
        // RootDetector comprueba:
        //   a) Existencia del binario "su" en rutas conocidas (/sbin/su, /system/bin/su, etc.)
        //   b) Presencia de paquetes de gestión de root (Magisk, SuperSU, etc.)
        // Si devuelve true, se renderiza BlockedScreen y NUNCA se llega a AppContent.
        val isRooted = RootDetector.isDeviceRooted(applicationContext)

        // ── 3 y 4. Timeout + Biometría — se aplican dentro de AppContent ─────
        // Registrar el observador del ciclo de vida del proceso completo.
        // ProcessLifecycleOwner.get() observa cuándo TODA la app va a background (onStop)
        // o vuelve a primer plano (onStart), sin importar cuántas actividades tenga.
        timeoutObserver = SessionTimeoutObserver(sessionManager)
        ProcessLifecycleOwner.get().lifecycle.addObserver(timeoutObserver)

        // Establecer el árbol de UI de Compose como contenido de la Activity
        setContent {
            BancoPatitov1Theme {
                // Decisión de seguridad: si el dispositivo está rooteado, bloquear TODO
                if (isRooted) {
                    // Pantalla de bloqueo con mensaje OWASP MASWE-0048
                    // El usuario no puede acceder a ninguna funcionalidad bancaria
                    BlockedScreen()
                } else {
                    // Dispositivo limpio: proceder con flujo normal de seguridad
                    AppContent()
                }
            }
        }
    }

    /**
     * Composable principal que decide qué mostrar:
     *   a) LockScreen (pide huella) si el usuario tiene biometría activada y hay sesión vigente.
     *   b) BancoPatitNavGraph (navegación normal) en cualquier otro caso.
     *
     * El estado `unlocked` controla esta bifurcación y solo cambia a true cuando:
     *   - No hay sesión (NavGraph arrancará en Login)
     *   - Hay sesión pero la biometría no está activada
     *   - El usuario pasa la prueba biométrica exitosamente
     *   - El usuario elige "usar contraseña" (se limpia la sesión → va a Login)
     */
    @androidx.compose.runtime.Composable
    private fun AppContent() {
        // determineInitialUnlockState() decide el estado inicial:
        //   true  → mostrar NavGraph directamente
        //   false → mostrar LockScreen primero
        var unlocked by remember {
            mutableStateOf(determineInitialUnlockState())
        }

        // Mensaje de error de biometría para mostrar en LockScreen (ej. "Autenticación fallida")
        var lockError by remember { mutableStateOf<String?>(null) }

        if (unlocked) {
            // Flujo normal: el NavGraph determinará si va a Login o a Dashboard
            // según si sessionManager.isLoggedIn() es true o false
            BancoPatitNavGraph(sessionManager = sessionManager)
        } else {
            // Flujo bloqueado: el usuario debe autenticarse con huella antes de continuar
            LockScreen(
                // Mostrar el primer nombre del usuario para personalizar el prompt
                nombreUsuario = sessionManager.getNombreCompleto()?.split(" ")?.firstOrNull() ?: "Usuario",
                errorMessage = lockError,
                onRequestBiometric = {
                    // Llamar al sistema de biometría de Android (BiometricPrompt)
                    BiometricHelper.authenticate(
                        activity = this@MainActivity,
                        title = "Banco Patito",
                        subtitle = "Acceso seguro",
                        description = "Confirma tu identidad para continuar",
                        onSuccess = {
                            // Actualizar timestamp de actividad para reiniciar el timeout
                            sessionManager.touchActivity()
                            lockError = null
                            // Desbloquear: Compose re-compone y muestra NavGraph
                            unlocked = true
                        },
                        onFailure = { msg ->
                            // Mostrar mensaje de error en la LockScreen sin cerrar la sesión
                            lockError = msg
                        }
                    )
                },
                onUsePassword = {
                    // El usuario prefiere entrar con usuario/contraseña:
                    // limpiar la sesión local para que NavGraph arranque en LoginScreen
                    sessionManager.clear()
                    unlocked = true
                }
            )
        }
    }

    /**
     * Determina si la app debe arrancar desbloqueada (true) o con LockScreen (false).
     *
     * Orden de comprobaciones:
     *   1. Sin sesión → desbloqueado (irá a Login)
     *   2. Sesión expirada por inactividad → limpiar y desbloqueado (irá a Login)
     *   3. Biometría activada y disponible → bloqueado (irá a LockScreen)
     *   4. Cualquier otro caso → desbloqueado (irá a Dashboard)
     */
    private fun determineInitialUnlockState(): Boolean {
        // Sin sesión guardada: no hay qué bloquear, NavGraph irá a LoginScreen
        if (!sessionManager.isLoggedIn()) return true

        // Sesión expirada por inactividad (más de SESSION_TIMEOUT_MS en background)
        // Se limpia el token para que el NavGraph arranque en LoginScreen
        if (sessionManager.isSessionExpiredByInactivity()) {
            sessionManager.clear()
            return true
        }

        // Hay sesión vigente. Verificar si el hardware biométrico está disponible
        // BiometricHelper.checkAvailability() comprueba:
        //   - El dispositivo tiene sensor biométrico (huella/rostro)
        //   - El usuario tiene huellas registradas en el sistema
        //   - Android tiene los permisos necesarios
        val biometricUsable = BiometricHelper.checkAvailability(applicationContext) ==
                BiometricHelper.Status.Available

        // Si biometría está activada EN LA APP Y el hardware la soporta → bloquear (false)
        // En cualquier otro caso → desbloqueado (true)
        return !(sessionManager.isBiometricEnabled() && biometricUsable)
    }

    override fun onResume() {
        super.onResume()
        // Actualizar el timestamp de última actividad cada vez que la Activity vuelve al frente.
        // Esto evita que el timeout se dispare si el usuario simplemente está usando la app.
        sessionManager.touchActivity()
    }
}
