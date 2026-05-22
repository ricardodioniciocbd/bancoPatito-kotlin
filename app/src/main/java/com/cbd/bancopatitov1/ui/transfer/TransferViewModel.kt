package com.cbd.bancopatitov1.ui.transfer

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cbd.bancopatitov1.data.api.RetrofitClient
import com.cbd.bancopatitov1.data.model.OperationData
import com.cbd.bancopatitov1.data.model.TransferRequest
import com.cbd.bancopatitov1.data.repository.BankRepository
import com.cbd.bancopatitov1.security.SessionManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException

/**
 * Estado UI para la pantalla de transferencia.
 *
 *   isLoading       → deshabilitar el botón y mostrar spinner mientras se procesa
 *   result          → datos de la transferencia exitosa (nuevo saldo, folio de transacción)
 *   error           → mensaje de error para mostrar bajo el formulario
 *   navigateToLogin → bandera para redirigir al Login si el servidor devuelve 401
 */
data class TransferUiState(
    val isLoading: Boolean = false,
    val result: OperationData? = null, // null hasta que la transferencia se complete
    val error: String? = null,
    val navigateToLogin: Boolean = false
)

/**
 * TransferViewModel — Lógica de la pantalla de transferencia entre cuentas.
 *
 * Llama a POST /api/transfer.php con los datos de la transferencia.
 * El servidor ejecuta la operación dentro de una transacción SQL con bloqueo
 * de filas (SELECT ... FOR UPDATE) para prevenir condiciones de carrera
 * (doble gasto si dos peticiones llegan al mismo tiempo).
 *
 * Validaciones en el cliente (antes de enviar al servidor):
 *   1. Cuenta destino no puede estar vacía
 *   2. Monto debe ser mayor a $0
 *
 * Validaciones adicionales en el servidor (transfer.php):
 *   3. Cuenta destino debe existir en la BD
 *   4. Cuenta destino no puede ser la misma que la cuenta origen
 *   5. Saldo de la cuenta origen debe ser suficiente
 *   6. Transacción SQL: si cualquier paso falla → ROLLBACK
 *
 * OWASP MASWE — Control de sesiones:
 *   Si el servidor devuelve 401, se limpia la sesión y se redirige al Login.
 */
class TransferViewModel(application: Application) : AndroidViewModel(application) {

    private val sessionManager = SessionManager(application)
    private val repository = BankRepository(RetrofitClient.create(sessionManager))

    private val _state = MutableStateFlow(TransferUiState())
    val state: StateFlow<TransferUiState> = _state.asStateFlow()

    /**
     * Ejecuta la transferencia de fondos.
     *
     * @param idCuentaOrigen  ID de la cuenta desde la que sale el dinero (del usuario logueado)
     * @param cuentaDestino   Número de cuenta del beneficiario (ej. "1002345678")
     * @param monto           Cantidad a transferir en pesos mexicanos
     * @param descripcion     Concepto de la transferencia (puede estar vacío)
     */
    fun transfer(
        idCuentaOrigen: Int,
        cuentaDestino: String,
        monto: Double,
        descripcion: String
    ) {
        // ── Validaciones del cliente ──────────────────────────────────────────
        // Estas evitan peticiones innecesarias al servidor con datos claramente inválidos
        if (cuentaDestino.isBlank()) {
            _state.update { it.copy(error = "Ingresa la cuenta destino") }
            return
        }
        if (monto <= 0) {
            _state.update { it.copy(error = "El monto debe ser mayor a $0") }
            return
        }

        viewModelScope.launch {
            // Activar spinner y limpiar estado anterior antes de la petición
            _state.update { it.copy(isLoading = true, error = null, result = null) }

            // Construir el objeto de la petición que Gson serializará a JSON
            // Ejemplo JSON: { "id_cuenta_origen": 1, "cuenta_destino": "1002345678", "monto": 500.0, "descripcion": "..." }
            val request = TransferRequest(
                id_cuenta_origen = idCuentaOrigen,
                cuenta_destino = cuentaDestino.trim(), // .trim() evita espacios accidentales
                monto = monto,
                descripcion = descripcion
            )

            // Llamar a POST /api/transfer.php a través del repositorio
            repository.transfer(request).fold(
                onSuccess = { response ->
                    if (response.success && response.data != null) {
                        // Transferencia exitosa: mostrar tarjeta de confirmación con el folio
                        // response.data.nuevo_saldo → saldo actualizado de la cuenta origen
                        // response.data.id_transaccion → folio único de la transacción en BD
                        _state.update { it.copy(isLoading = false, result = response.data) }
                    } else {
                        // El servidor rechazó la transferencia → mostrar mensaje amigable
                        // Los mensajes crudos del servidor se transforman en texto claro
                        val msg = when {
                            response.message.contains("saldo", ignoreCase = true) ||
                            response.message.contains("insufficient", ignoreCase = true) ->
                                "Saldo insuficiente. Ingresa una cantidad menor o igual a tu saldo disponible."
                            response.message.contains("cuenta", ignoreCase = true) &&
                            response.message.contains("no", ignoreCase = true) ->
                                "Cuenta destino no encontrada. Verifica el número."
                            response.message.contains("mismo", ignoreCase = true) ->
                                "No puedes transferir a tu propia cuenta."
                            response.message.isNotBlank() -> response.message
                            else -> "No se pudo procesar la transferencia."
                        }
                        _state.update { it.copy(isLoading = false, error = msg) }
                    }
                },
                onFailure = { e ->
                    if (e is HttpException && e.code() == 401) {
                        // ── OWASP MASWE — Token expirado durante la operación ─────
                        // Raro pero posible: el token expiró justo mientras el usuario
                        // estaba llenando el formulario (sesión de 1 hora en el servidor)
                        sessionManager.clear() // Limpiar token local
                        _state.update { it.copy(isLoading = false, navigateToLogin = true) }
                    } else {
                        // Sin conexión, XAMPP apagado o timeout de 15s
                        _state.update {
                            it.copy(isLoading = false, error = "Error de conexión. Verifica que XAMPP esté activo.")
                        }
                    }
                }
            )
        }
    }

    /**
     * Limpia el resultado de la transferencia para permitir hacer una nueva.
     * Se llama cuando el usuario presiona "Nueva transferencia" en la tarjeta de éxito.
     */
    fun resetResult() {
        _state.update { it.copy(result = null, error = null) }
    }

    /**
     * Resetea la bandera navigateToLogin después de que TransferScreen la haya procesado.
     */
    fun onNavigationHandled() {
        _state.update { it.copy(navigateToLogin = false) }
    }
}
