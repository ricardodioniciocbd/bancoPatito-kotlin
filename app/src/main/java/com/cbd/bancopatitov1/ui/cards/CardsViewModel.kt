package com.cbd.bancopatitov1.ui.cards

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cbd.bancopatitov1.data.api.RetrofitClient
import com.cbd.bancopatitov1.data.model.Cuenta
import com.cbd.bancopatitov1.data.repository.BankRepository
import com.cbd.bancopatitov1.security.SessionManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException

data class CardsUiState(
    val isLoading: Boolean = true,
    val cuentas: List<Cuenta> = emptyList(),
    val saldoTotal: Double = 0.0,
    val nombreTitular: String = "",
    val error: String? = null,
    val navigateToLogin: Boolean = false
)

class CardsViewModel(application: Application) : AndroidViewModel(application) {

    private val sessionManager = SessionManager(application)
    private val repository = BankRepository(RetrofitClient.create(sessionManager))

    private val _state = MutableStateFlow(CardsUiState())
    val state: StateFlow<CardsUiState> = _state.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isLoading = true,
                    error = null,
                    nombreTitular = sessionManager.getNombreCompleto() ?: "Cliente"
                )
            }
            repository.getAccounts().fold(
                onSuccess = { response ->
                    if (response.success && response.data != null) {
                        _state.update {
                            it.copy(
                                isLoading = false,
                                cuentas = response.data.cuentas,
                                saldoTotal = response.data.saldo_total
                            )
                        }
                    } else {
                        _state.update { it.copy(isLoading = false, error = response.message) }
                    }
                },
                onFailure = { e ->
                    if (e is HttpException && e.code() == 401) {
                        sessionManager.clear()
                        _state.update { it.copy(isLoading = false, navigateToLogin = true) }
                    } else {
                        _state.update { it.copy(isLoading = false, error = "No se pudieron cargar las tarjetas. Verifica la conexión.") }
                    }
                }
            )
        }
    }

    fun onNavigationHandled() = _state.update { it.copy(navigateToLogin = false) }
}
