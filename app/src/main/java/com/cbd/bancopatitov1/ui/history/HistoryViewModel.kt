package com.cbd.bancopatitov1.ui.history

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cbd.bancopatitov1.data.api.RetrofitClient
import com.cbd.bancopatitov1.data.model.Transaccion
import com.cbd.bancopatitov1.data.repository.BankRepository
import com.cbd.bancopatitov1.security.SessionManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException

/**
 * Estado UI para la pantalla de historial.
 *
 *   isLoading       → mostrar spinner mientras llegan las transacciones del servidor
 *   transacciones   → lista de movimientos de la cuenta (depósitos, retiros, transferencias, etc.)
 *   total           → total de registros en BD (útil para paginación futura)
 *   error           → mensaje si la petición falló
 *   navigateToLogin → bandera de un solo disparo para redirigir al Login si hay 401
 */
data class HistoryUiState(
    val isLoading: Boolean = false,
    val transacciones: List<Transaccion> = emptyList(),
    val total: Int = 0,
    val error: String? = null,
    val navigateToLogin: Boolean = false
)

/**
 * HistoryViewModel — Lógica de la pantalla de historial de transacciones.
 *
 * Llama a GET /api/history.php?id_cuenta=X&limit=50&offset=0 para obtener
 * los movimientos de una cuenta específica, paginados de 50 en 50.
 *
 * La pantalla recibe el `idCuenta` como argumento de navegación y lo pasa
 * a este ViewModel a través de loadHistory(idCuenta).
 *
 * OWASP MASWE — Control de sesiones:
 *   Si el servidor devuelve 401 (token expirado), se limpia la sesión local
 *   y se emite navigateToLogin=true para que HistoryScreen redirija al Login.
 *
 * Arquitectura MVVM:
 *   HistoryScreen (View) → observa state → HistoryViewModel → BankRepository → ApiService
 */
class HistoryViewModel(application: Application) : AndroidViewModel(application) {

    // SessionManager provee el token JWT (para el interceptor) y lo limpia si hay 401
    private val sessionManager = SessionManager(application)

    // BankRepository abstrae las llamadas HTTP; el ViewModel no conoce Retrofit ni OkHttp
    private val repository = BankRepository(RetrofitClient.create(sessionManager))

    // Estado mutable interno (privado)
    private val _state = MutableStateFlow(HistoryUiState())

    // Estado de solo lectura expuesto a HistoryScreen
    val state: StateFlow<HistoryUiState> = _state.asStateFlow()

    /**
     * Carga el historial de transacciones de la cuenta indicada.
     * Se llama desde HistoryScreen en LaunchedEffect(idCuenta) al montar el composable,
     * y también al pulsar el botón de actualizar.
     *
     * @param idCuenta ID de la cuenta bancaria cuyo historial se quiere consultar.
     *                 El servidor verifica que esta cuenta pertenezca al usuario del token.
     */
    fun loadHistory(idCuenta: Int) {
        viewModelScope.launch {
            // Activar el spinner y limpiar errores de peticiones anteriores
            _state.update { it.copy(isLoading = true, error = null) }

            // Llamar a GET /api/history.php?id_cuenta=idCuenta&limit=50&offset=0
            // limit=50 trae los 50 movimientos más recientes
            repository.getHistory(idCuenta, limit = 50).fold(
                onSuccess = { response ->
                    if (response.success && response.data != null) {
                        // Petición exitosa: actualizar la lista de transacciones en la UI
                        // response.data.transacciones → List<Transaccion> del servidor
                        // response.data.total → total de registros en BD para la cuenta
                        _state.update {
                            it.copy(
                                isLoading = false,
                                transacciones = response.data.transacciones,
                                total = response.data.total
                            )
                        }
                    } else {
                        // El servidor procesó la petición pero devolvió success=false
                        _state.update { it.copy(isLoading = false, error = response.message) }
                    }
                },
                onFailure = { e ->
                    if (e is HttpException && e.code() == 401) {
                        // ── OWASP MASWE — Token expirado o revocado ───────────────
                        // Limpiar token local y navegar al Login
                        sessionManager.clear()
                        _state.update { it.copy(isLoading = false, navigateToLogin = true) }
                    } else {
                        // Error de red (sin WiFi, XAMPP apagado, timeout, etc.)
                        _state.update {
                            it.copy(isLoading = false, error = "Error de red. Verifica la conexión.")
                        }
                    }
                }
            )
        }
    }

    /**
     * Resetea la bandera navigateToLogin después de que HistoryScreen la haya procesado.
     * Sin este reset, el NavigationEffect se dispararía en cada recomposición.
     */
    fun onNavigationHandled() {
        _state.update { it.copy(navigateToLogin = false) }
    }
}
