package com.cbd.bancopatitov1.ui.withdraw

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cbd.bancopatitov1.data.api.RetrofitClient
import com.cbd.bancopatitov1.data.model.OperationData
import com.cbd.bancopatitov1.data.model.WithdrawRequest
import com.cbd.bancopatitov1.data.repository.BankRepository
import com.cbd.bancopatitov1.security.SessionManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException
import kotlin.random.Random

data class WithdrawResult(
    val operationData: OperationData,
    val codigoRetiro: String
)

data class WithdrawUiState(
    val isLoading: Boolean = false,
    val result: WithdrawResult? = null,
    val error: String? = null,
    val navigateToLogin: Boolean = false
)

class WithdrawViewModel(application: Application) : AndroidViewModel(application) {

    private val sessionManager = SessionManager(application)
    private val repository = BankRepository(RetrofitClient.create(sessionManager))

    private val _state = MutableStateFlow(WithdrawUiState())
    val state: StateFlow<WithdrawUiState> = _state.asStateFlow()

    fun withdraw(idCuenta: Int, monto: Double, descripcion: String) {
        if (monto <= 0) {
            _state.update { it.copy(error = "Ingresa un monto mayor a $0") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null, result = null) }
            repository.withdraw(
                WithdrawRequest(idCuenta, monto, descripcion.ifBlank { "Retiro virtual" })
            ).fold(
                onSuccess = { response ->
                    if (response.success && response.data != null) {
                        _state.update {
                            it.copy(
                                isLoading = false,
                                result = WithdrawResult(
                                    operationData = response.data,
                                    codigoRetiro = generarCodigoRetiro()
                                )
                            )
                        }
                    } else {
                        // Mensaje descriptivo según la respuesta del servidor
                        val msg = when {
                            response.message.contains("saldo", ignoreCase = true) ||
                            response.message.contains("insufficient", ignoreCase = true) ->
                                "Saldo insuficiente. Ingresa una cantidad menor o igual a tu saldo disponible."
                            response.message.isNotBlank() -> response.message
                            else -> "No se pudo procesar el retiro. Verifica tu saldo."
                        }
                        _state.update { it.copy(isLoading = false, error = msg) }
                    }
                },
                onFailure = { e ->
                    if (e is HttpException && e.code() == 401) {
                        sessionManager.clear()
                        _state.update { it.copy(isLoading = false, navigateToLogin = true) }
                    } else {
                        _state.update {
                            it.copy(isLoading = false, error = "Error de conexión. Verifica que XAMPP esté activo.")
                        }
                    }
                }
            )
        }
    }

    /**
     * Genera un código alfanumérico de 8 caracteres simulando una referencia
     * de cajero automático para fines académicos.
     * Formato: 2 letras + 6 dígitos  (ej. BP-482931)
     */
    private fun generarCodigoRetiro(): String {
        val letras = "ABCDEFGHJKLMNPQRSTUVWXYZ"
        val digitos = (100000..999999).random()
        val pref = "${letras.random()}${letras.random()}"
        return "BP-$pref$digitos"
    }

    fun reset() = _state.update { it.copy(result = null, error = null) }
    fun onNavigationHandled() = _state.update { it.copy(navigateToLogin = false) }
}
