package com.cbd.bancopatitov1.ui.airtime

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cbd.bancopatitov1.data.api.RetrofitClient
import com.cbd.bancopatitov1.data.model.AirtimeData
import com.cbd.bancopatitov1.data.model.AirtimeRequest
import com.cbd.bancopatitov1.data.model.Cuenta
import com.cbd.bancopatitov1.data.repository.BankRepository
import com.cbd.bancopatitov1.security.SessionManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException

data class AirtimeUiState(
    val isLoadingCatalog: Boolean = true,
    val isLoading: Boolean = false,
    val cuentas: List<Cuenta> = emptyList(),
    val cuentaSeleccionada: Cuenta? = null,
    val operadores: List<String> = emptyList(),
    val montos: List<Double> = emptyList(),
    val result: AirtimeData? = null,
    val error: String? = null,
    val navigateToLogin: Boolean = false
)

class AirtimeViewModel(application: Application) : AndroidViewModel(application) {

    private val sessionManager = SessionManager(application)
    private val repository = BankRepository(RetrofitClient.create(sessionManager))

    private val _state = MutableStateFlow(AirtimeUiState())
    val state: StateFlow<AirtimeUiState> = _state.asStateFlow()

    init { loadCatalog() }

    /**
     * Punto de entrada. Carga las cuentas del usuario y deja seleccionada
     * la que llegó como argumento (default: la primera del dashboard).
     */
    fun initCuentas(idCuentaInicial: Int) {
        if (_state.value.cuentas.isNotEmpty()) return
        viewModelScope.launch {
            repository.getAccounts().fold(
                onSuccess = { response ->
                    if (response.success && response.data != null) {
                        val cuentas = response.data.cuentas
                        val seleccionada = cuentas.firstOrNull { it.id_cuenta == idCuentaInicial }
                            ?: cuentas.firstOrNull()
                        _state.update {
                            it.copy(
                                cuentas = cuentas,
                                cuentaSeleccionada = seleccionada
                            )
                        }
                    }
                },
                onFailure = { e ->
                    if (e is HttpException && e.code() == 401) {
                        sessionManager.clear()
                        _state.update { it.copy(navigateToLogin = true) }
                    }
                }
            )
        }
    }

    fun seleccionarCuenta(cuenta: Cuenta) {
        _state.update { it.copy(cuentaSeleccionada = cuenta) }
    }

    private fun loadCatalog() {
        viewModelScope.launch {
            _state.update { it.copy(isLoadingCatalog = true, error = null) }
            repository.getAirtimeCatalog().fold(
                onSuccess = { catalog ->
                    // Si los operadores llegaron vacíos, aun así mostramos el catálogo de respaldo
                    val ops = catalog.operadores.ifEmpty {
                        listOf("Telcel", "AT&T", "Movistar", "Unefon", "Virgin Mobile", "Bait")
                    }
                    val montos = catalog.montos.ifEmpty {
                        listOf(20.0, 30.0, 50.0, 100.0, 150.0, 200.0, 300.0, 500.0)
                    }
                    _state.update {
                        it.copy(
                            isLoadingCatalog = false,
                            operadores = ops,
                            montos = montos
                        )
                    }
                },
                onFailure = { e ->
                    // Si la red falla, cargamos catálogo local (los valores del README son fijos)
                    if (e is HttpException && e.code() == 401) {
                        sessionManager.clear()
                        _state.update { it.copy(isLoadingCatalog = false, navigateToLogin = true) }
                    } else {
                        // Catálogo de respaldo cargado silenciosamente (sin mostrar error)
                        _state.update {
                            it.copy(
                                isLoadingCatalog = false,
                                operadores = listOf("Telcel", "AT&T", "Movistar", "Unefon", "Virgin Mobile", "Bait"),
                                montos = listOf(20.0, 30.0, 50.0, 100.0, 150.0, 200.0, 300.0, 500.0)
                            )
                        }
                    }
                }
            )
        }
    }

    fun buy(operador: String, telefono: String, monto: Int) {
        val cuenta = _state.value.cuentaSeleccionada
        if (cuenta == null) { _state.update { it.copy(error = "Selecciona la cuenta de pago") }; return }
        if (operador.isBlank()) { _state.update { it.copy(error = "Selecciona un operador de la lista") }; return }
        if (telefono.length < 10) { _state.update { it.copy(error = "El número de teléfono debe tener 10 dígitos") }; return }
        if (monto == 0) { _state.update { it.copy(error = "Selecciona un monto de recarga") }; return }
        if (cuenta.saldo < monto) {
            _state.update { it.copy(error = "Saldo insuficiente en la cuenta ${cuenta.tipo_cuenta} (•••• ${cuenta.numero_cuenta.takeLast(4)})") }
            return
        }

        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null, result = null) }
            repository.buyAirtime(AirtimeRequest(cuenta.id_cuenta, operador, telefono, monto)).fold(
                onSuccess = { response ->
                    if (response.success && response.data != null) {
                        _state.update { it.copy(isLoading = false, result = response.data) }
                        // Refrescar saldo de las cuentas tras la recarga
                        refreshCuentas()
                    } else {
                        _state.update { it.copy(isLoading = false, error = response.message.ifBlank { "No se pudo completar la recarga." }) }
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

    private fun refreshCuentas() {
        viewModelScope.launch {
            repository.getAccounts().fold(
                onSuccess = { response ->
                    if (response.success && response.data != null) {
                        val cuentas = response.data.cuentas
                        val seleccionadaId = _state.value.cuentaSeleccionada?.id_cuenta
                        val nueva = cuentas.firstOrNull { it.id_cuenta == seleccionadaId }
                            ?: _state.value.cuentaSeleccionada
                        _state.update { it.copy(cuentas = cuentas, cuentaSeleccionada = nueva) }
                    }
                },
                onFailure = { /* refresco silencioso */ }
            )
        }
    }

    fun reset() = _state.update { it.copy(result = null, error = null) }
    fun onNavigationHandled() = _state.update { it.copy(navigateToLogin = false) }
}
