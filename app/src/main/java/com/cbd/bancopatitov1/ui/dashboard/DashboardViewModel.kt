package com.cbd.bancopatitov1.ui.dashboard

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cbd.bancopatitov1.data.api.RetrofitClient
import com.cbd.bancopatitov1.data.model.SyncData
import com.cbd.bancopatitov1.data.repository.BankRepository
import com.cbd.bancopatitov1.security.SessionManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException

/**
 * Estado UI del dashboard.
 * Es una data class inmutable; para modificarla se usa .update { it.copy(...) }.
 *
 *   isLoading       → mostrar CircularProgressIndicator mientras carga sync
 *   syncData        → datos del servidor: cuentas, saldos, transacciones recientes
 *   error           → mensaje de error para mostrar al usuario
 *   navigateToLogin → bandera de un solo disparo para que la Screen navegue al Login
 */
data class DashboardUiState(
    val isLoading: Boolean = true,      // true al inicio para mostrar skeleton mientras carga
    val syncData: SyncData? = null,     // null hasta que llega la primera respuesta del servidor
    val error: String? = null,
    val navigateToLogin: Boolean = false
)

/**
 * DashboardViewModel — Lógica del dashboard principal.
 *
 * Al crearse (bloque init), dispara automáticamente sync() para cargar los datos
 * del usuario. Esto implementa el requisito de "sincronización app-web": la misma
 * base de datos MySQL que usa la web es leída por la app aquí.
 *
 * Flujo completo:
 *   DashboardScreen observa `state` → ViewModel llama sync() → Repository llama
 *   ApiService.sync() → OkHttp agrega el Bearer token → GET /api/sync.php →
 *   PHP lee MySQL → JSON → Gson → SyncData → UI se actualiza
 *
 * OWASP MASWE — Control de sesiones:
 *   Si sync() recibe HTTP 401, significa que el token expiró (1 hora) o fue
 *   invalidado (logout desde otro dispositivo / blacklist). El ViewModel limpia
 *   el token local y emite navigateToLogin=true para redirigir al login.
 */
class DashboardViewModel(application: Application) : AndroidViewModel(application) {

    // SessionManager provee el token JWT para el interceptor y los datos del usuario para la UI
    private val sessionManager = SessionManager(application)

    // BankRepository centraliza todas las llamadas a la API REST
    private val repository = BankRepository(RetrofitClient.create(sessionManager))

    // _state es mutable (privado) — solo este ViewModel puede modificarlo
    private val _state = MutableStateFlow(DashboardUiState())

    // state es de solo lectura para DashboardScreen (expuesto como StateFlow inmutable)
    val state: StateFlow<DashboardUiState> = _state.asStateFlow()

    /**
     * Nombre completo del usuario logueado para mostrar en el saludo del dashboard.
     * Se lee directamente de EncryptedSharedPreferences sin llamada al servidor.
     */
    val nombreCompleto: String
        get() = sessionManager.getNombreCompleto() ?: "Usuario"

    init {
        // Disparar la sincronización al instanciar el ViewModel.
        // En Compose, el ViewModel se crea cuando la Screen entra en composición,
        // por lo que sync() se ejecuta automáticamente al navegar al Dashboard.
        sync()
    }

    /**
     * Sincroniza el estado completo del usuario con el servidor.
     * Llama a GET /api/sync.php que devuelve en una sola petición:
     *   • Lista de cuentas con tipo y saldo actual
     *   • Últimas 5 transacciones por cuenta (para el resumen del dashboard)
     *   • Apartados activos con montos y metas
     *   • Últimas recargas de tiempo aire
     *
     * Se llama en:
     *   - init: al abrir el dashboard por primera vez
     *   - Al regresar de una operación (transferencia, depósito, retiro, etc.)
     *   - Al pulsar el botón de actualizar manualmente
     */
    fun sync() {
        viewModelScope.launch {
            // Mostrar spinner y limpiar errores previos antes de la petición
            _state.update { it.copy(isLoading = true, error = null) }

            repository.sync().fold(
                onSuccess = { response ->
                    if (response.success && response.data != null) {
                        // Actualizar el estado con los datos frescos del servidor
                        // La UI se re-compondrá automáticamente gracias a StateFlow
                        _state.update { it.copy(isLoading = false, syncData = response.data) }
                    } else {
                        // El servidor respondió success=false (ej. token inválido procesado en PHP)
                        _state.update { it.copy(isLoading = false, error = response.message) }
                    }
                },
                onFailure = { e ->
                    if (e is HttpException && e.code() == 401) {
                        // ── OWASP MASWE — Sesión expirada ────────────────────────
                        // El token JWT expiró (tiempo de vida de 1 hora en el servidor)
                        // o fue invalidado en la blacklist (logout desde otro dispositivo).
                        // 1. Limpiar el token local para que la app no lo reutilice
                        sessionManager.clear()
                        // 2. Señalizar a DashboardScreen para que navegue a Login
                        _state.update { it.copy(isLoading = false, navigateToLogin = true) }
                    } else {
                        // Error de red: XAMPP no está corriendo, timeout, sin WiFi, etc.
                        _state.update {
                            it.copy(
                                isLoading = false,
                                error = "Sin conexión. Verifica que XAMPP esté activo."
                            )
                        }
                    }
                }
            )
        }
    }

    /**
     * Cierra la sesión del usuario.
     *
     * Pasos:
     *   1. Llama a POST /api/logout.php para invalidar el token en el servidor
     *      (se inserta en la tabla tokens_blacklist con su fecha de expiración).
     *   2. Limpia el token y datos locales en SessionManager.
     *   3. Emite navigateToLogin=true para que DashboardScreen navegue al Login.
     *
     * IMPORTANTE: sessionManager.clear() se llama SIEMPRE, incluso si la petición
     * al servidor falla, para garantizar que el usuario quede deslogueado localmente.
     */
    fun logout() {
        viewModelScope.launch {
            // Intentar invalidar el token en el servidor (añadirlo a la blacklist)
            repository.logout()
            // Limpiar sesión local independientemente del resultado del servidor
            sessionManager.clear()
            // Navegar al Login
            _state.update { it.copy(navigateToLogin = true) }
        }
    }

    /**
     * Resetea la bandera navigateToLogin después de que la Screen haya procesado la navegación.
     * Evita que la Screen navegue dos veces al mismo destino.
     */
    fun onNavigationHandled() {
        _state.update { it.copy(navigateToLogin = false) }
    }
}
