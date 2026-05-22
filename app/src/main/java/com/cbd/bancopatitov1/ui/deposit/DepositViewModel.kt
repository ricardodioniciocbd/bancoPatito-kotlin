package com.cbd.bancopatitov1.ui.deposit

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cbd.bancopatitov1.data.api.RetrofitClient
import com.cbd.bancopatitov1.data.model.DepositRequest
import com.cbd.bancopatitov1.data.model.OperationData
import com.cbd.bancopatitov1.data.repository.BankRepository
import com.cbd.bancopatitov1.security.SessionManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException

data class DepositUiState(
    val isLoading: Boolean = false,
    val result: OperationData? = null,
    val error: String? = null,
    val navigateToLogin: Boolean = false
)

class DepositViewModel(application: Application) : AndroidViewModel(application) {

    private val sessionManager = SessionManager(application)
    private val repository = BankRepository(RetrofitClient.create(sessionManager))

    private val _state = MutableStateFlow(DepositUiState())
    val state: StateFlow<DepositUiState> = _state.asStateFlow()

    fun deposit(idCuentaOrigen: Int, cuentaDestino: String, monto: Double, descripcion: String) {
        if (cuentaDestino.isBlank()) {
            _state.update { it.copy(error = "Ingresa el número de cuenta destino") }
            return
        }
        if (monto <= 0) {
            _state.update { it.copy(error = "El monto debe ser mayor a $0") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null, result = null) }
            repository.deposit(
                DepositRequest(idCuentaOrigen, cuentaDestino.trim(), monto, descripcion)
            ).fold(
                onSuccess = { response ->
                    if (response.success && response.data != null)
                        _state.update { it.copy(isLoading = false, result = response.data) }
                    else {
                        val msg = when {
                            response.message.contains("saldo", ignoreCase = true) ->
                                "Saldo insuficiente para realizar el depósito."
                            response.message.contains("cuenta", ignoreCase = true) ->
                                "Cuenta destino no encontrada. Verifica el número."
                            response.message.isNotBlank() -> response.message
                            else -> "No se pudo procesar el depósito."
                        }
                        _state.update { it.copy(isLoading = false, error = msg) }
                    }
                },
                onFailure = { e ->
                    if (e is HttpException && e.code() == 401) {
                        sessionManager.clear()
                        _state.update { it.copy(isLoading = false, navigateToLogin = true) }
                    } else {
                        _state.update { it.copy(isLoading = false, error = "Error de conexión. Verifica que XAMPP esté activo.") }
                    }
                }
            )
        }
    }

    fun reset() = _state.update { it.copy(result = null, error = null) }
    fun onNavigationHandled() = _state.update { it.copy(navigateToLogin = false) }
}
