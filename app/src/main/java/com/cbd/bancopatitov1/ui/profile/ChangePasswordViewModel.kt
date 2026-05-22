package com.cbd.bancopatitov1.ui.profile

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cbd.bancopatitov1.data.api.RetrofitClient
import com.cbd.bancopatitov1.data.model.ChangePasswordRequest
import com.cbd.bancopatitov1.data.repository.BankRepository
import com.cbd.bancopatitov1.security.SessionManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import retrofit2.HttpException

data class ChangePasswordUiState(
    val isLoading: Boolean = false,
    val success: Boolean = false,
    val error: String? = null,
    val navigateToLogin: Boolean = false
)

class ChangePasswordViewModel(application: Application) : AndroidViewModel(application) {

    private val sessionManager = SessionManager(application)
    private val repository = BankRepository(RetrofitClient.create(sessionManager))

    private val _state = MutableStateFlow(ChangePasswordUiState())
    val state: StateFlow<ChangePasswordUiState> = _state.asStateFlow()

    fun changePassword(actual: String, nuevo: String, confirmar: String) {
        // Validaciones locales primero (no tocan la red)
        if (actual.isBlank() || nuevo.isBlank() || confirmar.isBlank()) {
            _state.update { it.copy(error = "Completa todos los campos") }
            return
        }
        if (nuevo != confirmar) {
            _state.update { it.copy(error = "Las contraseñas nuevas no coinciden") }
            return
        }
        if (nuevo.length < 4) {
            _state.update { it.copy(error = "La nueva contraseña debe tener al menos 4 caracteres") }
            return
        }
        if (nuevo == actual) {
            _state.update { it.copy(error = "La nueva contraseña debe ser diferente a la actual") }
            return
        }

        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            repository.changePassword(
                ChangePasswordRequest(actual, nuevo, confirmar)
            ).fold(
                onSuccess = { response ->
                    if (response.success) {
                        _state.update { it.copy(isLoading = false, success = true) }
                    } else {
                        val msg = when {
                            response.message.contains("actual", ignoreCase = true) ||
                            response.message.contains("incorrecta", ignoreCase = true) ||
                            response.message.contains("wrong", ignoreCase = true) ->
                                "La contraseña actual es incorrecta."
                            response.message.isNotBlank() -> response.message
                            else -> "No se pudo cambiar la contraseña. Intenta de nuevo."
                        }
                        _state.update { it.copy(isLoading = false, error = msg) }
                    }
                },
                onFailure = { e ->
                    when (e) {
                        is HttpException -> {
                            if (e.code() == 401) {
                                // Token expirado
                                sessionManager.clear()
                                _state.update { it.copy(isLoading = false, navigateToLogin = true) }
                            } else {
                                // Intenta leer el mensaje de error del body HTTP
                                val serverMsg = try {
                                    JSONObject(e.response()?.errorBody()?.string() ?: "")
                                        .optString("message", "")
                                } catch (_: Exception) { "" }
                                _state.update {
                                    it.copy(
                                        isLoading = false,
                                        error = serverMsg.ifBlank { "Error del servidor (${e.code()})." }
                                    )
                                }
                            }
                        }
                        else -> _state.update {
                            it.copy(
                                isLoading = false,
                                error = "Error de conexión. Verifica que XAMPP esté activo."
                            )
                        }
                    }
                }
            )
        }
    }

    fun reset() = _state.update { it.copy(success = false, error = null) }
    fun onNavigationHandled() = _state.update { it.copy(navigateToLogin = false) }
}
