package com.cbd.bancopatitov1.data.repository

import com.cbd.bancopatitov1.data.api.ApiService
import com.cbd.bancopatitov1.data.model.*
import com.google.gson.JsonObject
import retrofit2.HttpException

/**
 * BankRepository — Capa de acceso a datos de la aplicación.
 *
 * Es la única clase que habla directamente con ApiService (Retrofit).
 * Los ViewModels NO llaman a ApiService directamente; siempre pasan por aquí.
 *
 * Responsabilidades:
 *   1. Envolver cada llamada de API en Result<T> (éxito o falla) para que
 *      el ViewModel reciba un tipo uniforme, sin tratar excepciones HTTP.
 *   2. Propagar los HttpException con código 401 tal como están, para que
 *      el ViewModel los detecte y limpie la sesión (token expirado/revocado).
 *   3. Parsear el catálogo de airtime con lógica flexible (distintos nombres
 *      de campo posibles en la respuesta JSON del servidor).
 *
 * Patrón de diseño: Repository Pattern (MVVM)
 *   Screen → ViewModel → Repository → ApiService → API REST PHP
 *
 * OWASP MASWE — Control de Sesiones:
 *   El código 401 (Unauthorized) significa que el token JWT expiró o fue
 *   invalidado (logout desde otro dispositivo, expiración de 1 hora).
 *   El ViewModel que recibe el 401 llama sessionManager.clear() para borrar
 *   el token local y redirige al usuario al LoginScreen.
 */
class BankRepository(private val api: ApiService) {

    // ── Operaciones de autenticación ─────────────────────────────────────────

    /**
     * Iniciar sesión. Envía usuario y contraseña al servidor.
     * Si tiene éxito, la respuesta contiene el token JWT y la lista de cuentas.
     * El ViewModel se encarga de guardar el token en SessionManager.
     */
    suspend fun login(usuario: String, password: String) =
        safeCall { api.login(LoginRequest(usuario, password)) }

    /**
     * Cerrar sesión. Invalida el token en la blacklist del servidor (tabla tokens_blacklist).
     * Aunque el servidor falle, el ViewModel debe limpiar la sesión local igualmente.
     */
    suspend fun logout() =
        safeCall { api.logout() }

    // ── Dashboard y cuentas ──────────────────────────────────────────────────

    /**
     * Obtiene el estado completo del usuario en una sola petición GET /api/sync.php.
     * Devuelve: cuentas con saldos, últimas transacciones, apartados y recargas recientes.
     * Se llama al iniciar el DashboardScreen y al volver de cualquier operación.
     */
    suspend fun sync() =
        safeCall { api.sync() }

    /**
     * Lista todas las cuentas del usuario autenticado.
     * Alternativa a sync() cuando solo se necesitan las cuentas sin transacciones.
     */
    suspend fun getAccounts() =
        safeCall { api.getAccounts() }

    // ── Operaciones financieras ──────────────────────────────────────────────

    /**
     * Transferencia de fondos entre cuentas.
     * El servidor ejecuta esta operación dentro de una transacción SQL con
     * SELECT ... FOR UPDATE para evitar condiciones de carrera (doble gasto).
     *
     * @param request Contiene: id_cuenta_origen, cuenta_destino (número), monto, descripción.
     */
    suspend fun transfer(request: TransferRequest) =
        safeCall { api.transfer(request) }

    /**
     * Depósito a otra cuenta.
     * Similar a transfer pero el contexto es diferente: el usuario "deposita" en una cuenta ajena.
     *
     * @param request Contiene: id_cuenta_origen, cuenta_destino, monto, descripción.
     */
    suspend fun deposit(request: DepositRequest) =
        safeCall { api.deposit(request) }

    /**
     * Retiro de efectivo virtual de la propia cuenta.
     * El servidor reduce el saldo y registra una transacción de tipo "retiro".
     *
     * @param request Contiene: id_cuenta, monto, descripción.
     */
    suspend fun withdraw(request: WithdrawRequest) =
        safeCall { api.withdraw(request) }

    // ── Historial ────────────────────────────────────────────────────────────

    /**
     * Historial paginado de transacciones de una cuenta.
     *
     * @param idCuenta ID de la cuenta a consultar.
     * @param limit    Máximo de registros por página (default 50, máx 100 en servidor).
     * @param offset   Cuántos registros saltar (para paginación futura).
     */
    suspend fun getHistory(idCuenta: Int, limit: Int = 50, offset: Int = 0) =
        safeCall { api.getHistory(idCuenta, limit, offset) }

    // ── Apartados ────────────────────────────────────────────────────────────

    /**
     * Lista los apartados activos de una cuenta.
     * Un apartado es un fondo de ahorro virtual que reserva parte del saldo
     * sin sacarlo de la cuenta (saldo disponible = saldo total - total apartado).
     *
     * @param idCuenta ID de la cuenta.
     */
    suspend fun getApartados(idCuenta: Int) =
        safeCall { api.getApartados(idCuenta) }

    /**
     * Ejecuta una acción sobre apartados vía POST /api/apartados.php.
     * La acción se especifica en el campo "action" del request:
     *   "crear"  → nuevo apartado con nombre, monto inicial, meta y fecha objetivo.
     *   "abonar" → añadir dinero al apartado (resta del saldo disponible).
     *   "retirar"→ devolver dinero al saldo disponible.
     *   "cerrar" → cerrar el apartado y devolver fondos al saldo disponible.
     *
     * @param request Objeto con "action" y los campos correspondientes a cada acción.
     */
    suspend fun postApartado(request: ApartadoActionRequest) =
        safeCall { api.postApartado(request) }

    // ── Tiempo Aire ──────────────────────────────────────────────────────────

    /**
     * Obtiene el catálogo de operadores y montos disponibles para tiempo aire.
     *
     * El servidor puede devolver los campos con distintos nombres ("operadores",
     * "operators", "carriers", "montos", "amounts", etc.) dependiendo de la versión
     * del PHP. Este método intenta múltiples claves hasta encontrar la correcta.
     * Si el parsing falla, devuelve valores por defecto del README.
     */
    suspend fun getAirtimeCatalog(): Result<AirtimeCatalogData> = safeCall {
        // Obtener el JSON crudo (no se puede deserializar directamente por la variabilidad)
        val json: JsonObject = api.getAirtimeCatalogRaw()

        // Algunos backends envuelven los datos en {"success":true,"data":{...}}
        // Otros devuelven el objeto raíz directamente
        val dataObj: JsonObject = when {
            json.has("data") && !json.get("data").isJsonNull -> {
                val d = json.get("data")
                if (d.isJsonObject) d.asJsonObject else json
            }
            else -> json
        }

        // Intentar extraer la lista de operadores con nombres de campo alternativos
        // firstNotNullOfOrNull itera la lista y devuelve el primer resultado no nulo
        val operadores: List<String> = listOf("operadores", "operators", "carriers", "proveedores")
            .firstNotNullOfOrNull { key ->
                dataObj.get(key)?.takeIf { it.isJsonArray }
                    ?.asJsonArray?.map { it.asString }
            } ?: listOf("Telcel", "AT&T", "Movistar", "Unefon", "Virgin Mobile", "Bait")

        // Intentar extraer la lista de montos disponibles con nombres alternativos
        val montos: List<Double> = listOf("montos", "amounts", "valores", "precios", "monto")
            .firstNotNullOfOrNull { key ->
                dataObj.get(key)?.takeIf { it.isJsonArray }
                    ?.asJsonArray?.map { it.asDouble }
            } ?: listOf(20.0, 30.0, 50.0, 100.0, 150.0, 200.0, 300.0, 500.0)

        AirtimeCatalogData(operadores = operadores, montos = montos)
    }

    /**
     * Comprar tiempo aire para un número telefónico.
     *
     * @param request Contiene: id_cuenta, operador, telefono (10 dígitos), monto.
     * La respuesta incluye la referencia de la recarga y el nuevo saldo de la cuenta.
     */
    suspend fun buyAirtime(request: AirtimeRequest) =
        safeCall { api.buyAirtime(request) }

    // ── Perfil ───────────────────────────────────────────────────────────────

    /**
     * Cambio de contraseña del usuario autenticado.
     * El servidor valida la contraseña actual con bcrypt antes de actualizar.
     *
     * @param request Contiene: password_actual, password_nuevo, password_confirmar.
     */
    suspend fun changePassword(request: ChangePasswordRequest) =
        safeCall { api.changePassword(request) }

    // ── Función utilitaria ───────────────────────────────────────────────────

    /**
     * Envuelve cualquier llamada suspendida en un bloque try-catch y devuelve Result<T>.
     *
     * Result.success(value) → la llamada fue exitosa.
     * Result.failure(exception) → ocurrió un error.
     *
     * Los ViewModels usan .fold(onSuccess, onFailure) para manejar ambos casos
     * sin necesidad de manejar excepciones directamente en la UI.
     *
     * IMPORTANTE: Los HttpException con código 401 se propagan sin alterar.
     * El ViewModel los detecta con: if (e is HttpException && e.code() == 401)
     * y llama sessionManager.clear() para cerrar la sesión local.
     */
    private suspend fun <T> safeCall(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: HttpException) {
        // Error HTTP del servidor (4xx, 5xx) → propagar para que el ViewModel lo maneje
        // El 401 en particular indica token expirado o inválido
        Result.failure(e)
    } catch (e: Exception) {
        // Error de red (sin conexión, timeout, DNS) u otro error inesperado
        Result.failure(e)
    }
}
