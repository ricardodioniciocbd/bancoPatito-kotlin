package com.cbd.bancopatitov1.ui.login

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cbd.bancopatitov1.data.api.RetrofitClient
import com.cbd.bancopatitov1.data.model.LoginData
import com.cbd.bancopatitov1.data.repository.BankRepository
import com.cbd.bancopatitov1.security.SessionManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import retrofit2.HttpException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * LoginViewModel — Lógica de negocio para la pantalla de inicio de sesión.
 *
 * Implementa dos capas de protección contra fuerza bruta (defensa en profundidad):
 *
 *   Capa 1 — Backend (login.php):
 *     Registra cada intento fallido en la tabla `login_intentos` de MySQL.
 *     Después de 5 intentos en 60 segundos, el servidor devuelve HTTP 429.
 *     El bloqueo persiste en la BD incluso si el usuario reinstala la app.
 *
 *   Capa 2 — Cliente (este ViewModel):
 *     Lleva un contador local de intentos fallidos (intentosFallidos).
 *     Al llegar a MAX_INTENTOS (5), bloquea la UI durante SEGUNDOS_BLOQUEO (60s)
 *     con una cuenta regresiva visible. Esto evita peticiones masivas antes del 429.
 *
 * OWASP MASWE relacionado:
 *   MASWE-0031 — Ausencia de mecanismo de bloqueo por intentos fallidos.
 *
 * Patrón de estados (sealed class State):
 *   Idle     → estado inicial, formulario habilitado
 *   Loading  → petición HTTP en vuelo, botón deshabilitado
 *   Success  → login exitoso, NavGraph navega a Dashboard
 *   Error    → credenciales inválidas o error de red, muestra mensaje
 *   Blocked  → demasiados intentos, cuenta regresiva activa
 */
class LoginViewModel(application: Application) : AndroidViewModel(application) {

    // SessionManager provee acceso cifrado al token JWT y datos del usuario
    private val sessionManager = SessionManager(application)

    // BankRepository es la capa de acceso a datos; no se llama a ApiService directamente
    // RetrofitClient.create(sessionManager) crea el cliente HTTP con el interceptor JWT
    private val repository = BankRepository(RetrofitClient.create(sessionManager))

    /**
     * Estados posibles de la pantalla de login.
     * LoginScreen observa este StateFlow y re-compone la UI según el estado.
     */
    sealed class State {
        object Idle : State()           // Formulario vacío, listo para recibir input
        object Loading : State()        // Petición en vuelo, mostrar CircularProgressIndicator
        data class Success(val data: LoginData) : State()  // Login OK, token guardado
        data class Error(
            val message: String,                  // Mensaje a mostrar al usuario
            val intentosRestantes: Int? = null    // Cuántos intentos le quedan antes del bloqueo
        ) : State()
        data class Blocked(val segundosRestantes: Int) : State()  // Cuenta regresiva visible
    }

    // _state es privado (solo este ViewModel puede cambiarlo)
    private val _state = MutableStateFlow<State>(State.Idle)

    // state es público (solo lectura para LoginScreen)
    val state: StateFlow<State> = _state.asStateFlow()

    // Contador de intentos fallidos en esta sesión de la UI
    // Se resetea a 0 al login exitoso o al terminar el bloqueo
    private var intentosFallidos = 0

    companion object {
        private const val MAX_INTENTOS = 5       // Intentos antes del bloqueo de UI
        private const val SEGUNDOS_BLOQUEO = 60  // Duración del bloqueo en segundos
    }

    /**
     * Inicia el proceso de autenticación.
     * Se llama cuando el usuario presiona el botón "Iniciar sesión".
     *
     * @param usuario Nombre de usuario (sin espacios, se hace trim())
     * @param password Contraseña en texto plano (el servidor la valida con bcrypt)
     */
    fun login(usuario: String, password: String) {
        // Si hay un bloqueo activo, ignorar el intento (el botón debería estar deshabilitado,
        // pero esta es una segunda línea de defensa)
        if (_state.value is State.Blocked) return

        // Validación de campos vacíos antes de hacer la petición HTTP
        if (usuario.isBlank() || password.isBlank()) {
            _state.value = State.Error("Ingresa tu usuario y contraseña")
            return
        }

        viewModelScope.launch {
            // Cambiar a estado Loading para deshabilitar el botón y mostrar el spinner
            _state.value = State.Loading

            // Llamar al repositorio (que a su vez llama a ApiService.login())
            // .trim() elimina espacios accidentales al inicio/fin del usuario
            repository.login(usuario.trim(), password).fold(
                onSuccess = { response ->
                    if (response.success && response.data != null) {
                        // ── Login exitoso ─────────────────────────────────────────
                        intentosFallidos = 0 // Resetear contador de intentos fallidos

                        // Guardar el JWT en EncryptedSharedPreferences para que el
                        // JWT Interceptor lo incluya en todas las peticiones siguientes
                        sessionManager.saveToken(response.data.token)

                        // Guardar nombre, usuario y correo para mostrarlos en la UI
                        // sin necesidad de hacer una petición adicional al servidor
                        sessionManager.saveUserInfo(
                            response.data.user.nombre_completo,
                            response.data.user.usuario,
                            response.data.user.correo
                        )

                        // Emitir Success → NavGraph navegará a DashboardScreen
                        _state.value = State.Success(response.data)
                    } else {
                        // El servidor devolvió success=false (credenciales inválidas, cuenta bloqueada, etc.)
                        registrarIntentoFallido(response.message.ifBlank { "Credenciales inválidas" })
                    }
                },
                onFailure = { e ->
                    val mensaje = mensajeLoginError(e)
                    // Solo contar como intento fallido si el error fue de credenciales (401/403)
                    // Los errores de red (sin conexión, timeout) no penalizan al usuario
                    val esCredencialMala = e is HttpException && (e.code() == 401 || e.code() == 403)
                    if (esCredencialMala) {
                        registrarIntentoFallido(mensaje)
                    } else {
                        _state.value = State.Error(mensaje) // Error de red, no de credenciales
                    }
                }
            )
        }
    }

    /**
     * Incrementa el contador de intentos fallidos y decide si mostrar error o bloqueo.
     */
    private fun registrarIntentoFallido(mensajeServidor: String) {
        intentosFallidos++
        val restantes = MAX_INTENTOS - intentosFallidos

        if (restantes <= 0) {
            // Límite alcanzado: iniciar bloqueo con cuenta regresiva
            iniciarBloqueo()
        } else {
            // Mostrar error con cuántos intentos quedan
            _state.value = State.Error(
                message = mensajeServidor,
                intentosRestantes = restantes
            )
        }
    }

    /**
     * Lanza una coroutine que emite State.Blocked cada segundo con el tiempo restante.
     * Al terminar, resetea el contador y vuelve a State.Idle.
     */
    private fun iniciarBloqueo() {
        viewModelScope.launch {
            // Cuenta regresiva de SEGUNDOS_BLOQUEO hasta 1
            for (segundos in SEGUNDOS_BLOQUEO downTo 1) {
                _state.value = State.Blocked(segundos) // LoginScreen muestra el número
                delay(1000) // Esperar 1 segundo real
            }
            // Bloqueo terminado: resetear todo y volver al formulario
            intentosFallidos = 0
            _state.value = State.Idle
        }
    }

    /**
     * Convierte una excepción de red o HTTP en un mensaje legible para el usuario.
     * Intenta extraer el campo "message" del body JSON del servidor si está disponible.
     */
    private fun mensajeLoginError(e: Throwable): String = when (e) {
        is HttpException -> {
            // Intentar leer el mensaje de error del cuerpo JSON de la respuesta del servidor
            val serverMsg = try {
                val body = e.response()?.errorBody()?.string() ?: ""
                JSONObject(body).optString("message", "")
            } catch (_: Exception) { "" }

            when {
                serverMsg.isNotBlank() -> serverMsg // Usar el mensaje del servidor si existe
                e.code() == 401 || e.code() == 403 -> "Credenciales inválidas"
                e.code() == 429 -> "Demasiados intentos. Espera 60 segundos." // Rate limiting
                else -> "Error del servidor (${e.code()}). Intenta de nuevo."
            }
        }
        // Sin conexión: XAMPP no está corriendo o la IP en Constants.kt es incorrecta
        is ConnectException, is UnknownHostException ->
            "No se pudo conectar al servidor.\nVerifica que XAMPP esté activo."
        // Servidor tardó demasiado (conectTimeout o readTimeout de 15s expiró)
        is SocketTimeoutException ->
            "El servidor tardó demasiado en responder."
        else ->
            "Error inesperado. Intenta de nuevo."
    }

    /**
     * Restablece el estado a Idle para limpiar mensajes de error.
     * No actúa si hay un bloqueo activo (la cuenta regresiva debe terminar sola).
     */
    fun resetState() { if (_state.value !is State.Blocked) _state.value = State.Idle }
}
