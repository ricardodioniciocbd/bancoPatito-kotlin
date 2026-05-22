package com.cbd.bancopatitov1.ui.apartados

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cbd.bancopatitov1.data.api.RetrofitClient
import com.cbd.bancopatitov1.data.model.Apartado
import com.cbd.bancopatitov1.data.model.ApartadoActionRequest
import com.cbd.bancopatitov1.data.model.Cuenta
import com.cbd.bancopatitov1.data.repository.BankRepository
import com.cbd.bancopatitov1.security.SessionManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException

data class ApartadosUiState(
    val isLoading: Boolean = false,
    val cuentas: List<Cuenta> = emptyList(),
    val cuentaSeleccionada: Cuenta? = null,
    val apartados: List<Apartado> = emptyList(),
    val saldoDisponible: Double = 0.0,
    val error: String? = null,
    val successMessage: String? = null,
    val navigateToLogin: Boolean = false
)

class ApartadosViewModel(application: Application) : AndroidViewModel(application) {

    private val sessionManager = SessionManager(application)
    private val repository = BankRepository(RetrofitClient.create(sessionManager))

    private val _state = MutableStateFlow(ApartadosUiState())
    val state: StateFlow<ApartadosUiState> = _state.asStateFlow()

    private var currentIdCuenta = 0
    private var cuentasCargadas = false

    /**
     * Punto de entrada de la pantalla. Carga la lista de cuentas (solo una vez)
     * y luego los apartados de la cuenta inicial.
     */
    fun init(idCuentaInicial: Int) {
        currentIdCuenta = idCuentaInicial
        if (!cuentasCargadas) loadCuentas(idCuentaInicial)
        else load(idCuentaInicial)
    }

    private fun loadCuentas(idCuentaInicial: Int) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            repository.getAccounts().fold(
                onSuccess = { response ->
                    if (response.success && response.data != null) {
                        val cuentas = response.data.cuentas
                        val seleccionada = cuentas.firstOrNull { it.id_cuenta == idCuentaInicial }
                            ?: cuentas.firstOrNull()
                        cuentasCargadas = true
                        _state.update {
                            it.copy(
                                cuentas = cuentas,
                                cuentaSeleccionada = seleccionada
                            )
                        }
                        seleccionada?.let { load(it.id_cuenta) }
                    } else {
                        _state.update { it.copy(isLoading = false, error = response.message) }
                    }
                },
                onFailure = { e -> handleError(e) }
            )
        }
    }

    /**
     * Cambia la cuenta activa (Ahorro/Corriente) y recarga los apartados.
     */
    fun seleccionarCuenta(cuenta: Cuenta) {
        if (cuenta.id_cuenta == currentIdCuenta) return
        _state.update { it.copy(cuentaSeleccionada = cuenta) }
        load(cuenta.id_cuenta)
    }

    fun load(idCuenta: Int) {
        currentIdCuenta = idCuenta
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            repository.getApartados(idCuenta).fold(
                onSuccess = { response ->
                    if (response.success && response.data != null) {
                        _state.update {
                            it.copy(
                                isLoading = false,
                                apartados = response.data.apartados,
                                saldoDisponible = response.data.saldo_disponible ?: 0.0
                            )
                        }
                    } else {
                        _state.update { it.copy(isLoading = false, error = response.message) }
                    }
                },
                onFailure = { e -> handleError(e) }
            )
        }
    }

    fun crear(nombre: String, montoMeta: Double, fechaMeta: String, montoInicial: Double?) {
        if (nombre.isBlank()) { _state.update { it.copy(error = "Ingresa un nombre para el apartado") }; return }
        if (montoMeta <= 0) { _state.update { it.copy(error = "La meta debe ser mayor a $0") }; return }
        postAction(
            ApartadoActionRequest(
                action = "crear",
                id_cuenta = currentIdCuenta,
                nombre = nombre,
                monto = if (montoInicial != null && montoInicial > 0) montoInicial else null,
                monto_meta = montoMeta,
                fecha_meta = fechaMeta.ifBlank { null }
            )
        )
    }

    fun abonar(idApartado: Int, monto: Double) {
        if (monto <= 0) { _state.update { it.copy(error = "El monto debe ser mayor a $0") }; return }
        postAction(ApartadoActionRequest(action = "abonar", id_apartado = idApartado, monto = monto))
    }

    fun retirar(idApartado: Int, monto: Double) {
        if (monto <= 0) { _state.update { it.copy(error = "El monto debe ser mayor a $0") }; return }
        postAction(ApartadoActionRequest(action = "retirar", id_apartado = idApartado, monto = monto))
    }

    fun cerrar(idApartado: Int) {
        postAction(ApartadoActionRequest(action = "cerrar", id_apartado = idApartado))
    }

    private fun postAction(request: ApartadoActionRequest) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null, successMessage = null) }
            repository.postApartado(request).fold(
                onSuccess = { response ->
                    if (response.success) {
                        _state.update { it.copy(successMessage = response.message) }
                        load(currentIdCuenta)
                        // Al abonar/retirar/cerrar también cambia el saldo de la cuenta:
                        // recargamos la lista para que el header muestre el nuevo saldo.
                        refreshCuentas()
                    } else {
                        val msg = traducirError(response.message, request.action)
                        _state.update { it.copy(isLoading = false, error = msg) }
                    }
                },
                onFailure = { e -> handleError(e) }
            )
        }
    }

    private fun refreshCuentas() {
        viewModelScope.launch {
            repository.getAccounts().fold(
                onSuccess = { response ->
                    if (response.success && response.data != null) {
                        val cuentas = response.data.cuentas
                        val seleccionada = cuentas.firstOrNull { it.id_cuenta == currentIdCuenta }
                            ?: _state.value.cuentaSeleccionada
                        _state.update { it.copy(cuentas = cuentas, cuentaSeleccionada = seleccionada) }
                    }
                },
                onFailure = { /* silencioso, no romper la UI por refresco secundario */ }
            )
        }
    }

    /**
     * Traduce el mensaje del servidor a uno más amigable según la acción.
     */
    private fun traducirError(mensaje: String, accion: String?): String {
        val low = mensaje.lowercase()
        return when {
            "saldo" in low || "insufficient" in low -> when (accion) {
                "abonar" -> "Saldo insuficiente en la cuenta. Ingresa una cantidad menor a tu saldo disponible."
                "retirar" -> "El apartado no tiene esa cantidad. Ingresa una cantidad menor al monto del apartado."
                else -> "Saldo insuficiente para realizar la operación."
            }
            "meta" in low -> "Ya alcanzaste o sobrepasas la meta del apartado."
            "no existe" in low || "not found" in low -> "El apartado ya no existe o fue cerrado."
            "duplicad" in low || "exist" in low -> "Ya tienes un apartado con ese nombre."
            mensaje.isNotBlank() -> mensaje
            else -> "No se pudo procesar la operación. Intenta de nuevo."
        }
    }

    private fun handleError(e: Throwable) {
        if (e is HttpException && e.code() == 401) {
            sessionManager.clear()
            _state.update { it.copy(isLoading = false, navigateToLogin = true) }
        } else {
            _state.update { it.copy(isLoading = false, error = "Error de conexión. Verifica que XAMPP esté activo.") }
        }
    }

    fun clearMessages() = _state.update { it.copy(error = null, successMessage = null) }
    fun onNavigationHandled() = _state.update { it.copy(navigateToLogin = false) }
}
