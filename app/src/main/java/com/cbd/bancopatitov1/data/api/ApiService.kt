package com.cbd.bancopatitov1.data.api

import com.cbd.bancopatitov1.data.model.*
import com.google.gson.JsonObject
import retrofit2.http.*

/**
 * ApiService — Contrato de la API REST del backend PHP (Banco Patito).
 *
 * Esta interfaz define los 12 endpoints disponibles en el servidor XAMPP.
 * Retrofit genera automáticamente la implementación en tiempo de ejecución;
 * el desarrollador solo declara el método HTTP, la ruta relativa a BASE_URL,
 * los parámetros y el tipo de respuesta.
 *
 * Convenciones:
 *   @GET    → consulta, no modifica datos (idempotente)
 *   @POST   → crea o modifica datos en el servidor
 *   @Body   → objeto Kotlin serializado a JSON en el cuerpo de la petición
 *   @Query  → parámetro añadido a la URL (?clave=valor)
 *   suspend → la función es asíncrona (se llama desde coroutines del ViewModel)
 *
 * Flujo típico:
 *   ViewModel → BankRepository → ApiService (generado por Retrofit)
 *               → OkHttp (agrega Bearer token) → API PHP → JSON → Gson → modelo Kotlin
 */
interface ApiService {

    // ── 1. Login ─────────────────────────────────────────────────────────────
    // POST /api/login.php
    // Request body: { "usuario": "...", "password": "..." }
    // Response:     ApiResponse<LoginData> → { success, message, data: { token, usuario, cuentas[] } }
    // El servidor valida la contraseña con bcrypt y devuelve un JWT firmado con HS256.
    // También comprueba la tabla login_intentos para aplicar rate limiting (max 5 intentos).
    @POST("login.php")
    suspend fun login(@Body request: LoginRequest): ApiResponse<LoginData>

    // ── 2. Logout ─────────────────────────────────────────────────────────────
    // POST /api/logout.php
    // Header requerido: Authorization: Bearer <token>
    // Response:     ApiResponse<EmptyData> → { success, message, data: null }
    // El servidor inserta el token en la tabla tokens_blacklist con fecha de expiración.
    // De esta forma, aunque alguien robe el token, ya no puede usarlo después del logout.
    @POST("logout.php")
    suspend fun logout(): ApiResponse<EmptyData>

    // ── 3. Sync (dashboard) ───────────────────────────────────────────────────
    // GET /api/sync.php
    // Header requerido: Authorization: Bearer <token>
    // Response:     ApiResponse<SyncData> → cuentas con saldos, últimas transacciones,
    //               apartados activos y recargas recientes del usuario autenticado.
    // Diseño deliberado: una sola llamada reemplaza varias peticiones separadas,
    // reduciendo latencia y simplificando el DashboardViewModel.
    @GET("sync.php")
    suspend fun sync(): ApiResponse<SyncData>

    // ── 4. Cuentas ────────────────────────────────────────────────────────────
    // GET /api/accounts.php
    // Header requerido: Authorization: Bearer <token>
    // Response:     ApiResponse<AccountsData> → lista de cuentas del usuario con sus tipos y saldos.
    // Se usa cuando solo se necesitan las cuentas sin el resto del estado del dashboard.
    @GET("accounts.php")
    suspend fun getAccounts(): ApiResponse<AccountsData>

    // ── 5. Transferencia ──────────────────────────────────────────────────────
    // POST /api/transfer.php
    // Header requerido: Authorization: Bearer <token>
    // Request body: { "id_cuenta_origen": 1, "cuenta_destino": "1002...", "monto": 500.0, "descripcion": "..." }
    // Response:     ApiResponse<OperationData> → { success, message, data: { nuevo_saldo, id_transaccion } }
    //
    // Seguridad en el servidor (transfer.php):
    //   • SELECT ... FOR UPDATE: bloquea las filas mientras se procesa para evitar doble gasto.
    //   • Transacción SQL: si cualquier paso falla, se hace ROLLBACK completo.
    //   • Verifica que la cuenta destino exista y no sea la misma que el origen.
    @POST("transfer.php")
    suspend fun transfer(@Body request: TransferRequest): ApiResponse<OperationData>

    // ── 6. Depósito ───────────────────────────────────────────────────────────
    // POST /api/deposit.php
    // Header requerido: Authorization: Bearer <token>
    // Request body: { "id_cuenta_origen": 1, "cuenta_destino": "1002...", "monto": 200.0, "descripcion": "..." }
    // Response:     ApiResponse<OperationData> → nuevo_saldo, id_transaccion
    @POST("deposit.php")
    suspend fun deposit(@Body request: DepositRequest): ApiResponse<OperationData>

    // ── 7. Retiro ─────────────────────────────────────────────────────────────
    // POST /api/withdraw.php
    // Header requerido: Authorization: Bearer <token>
    // Request body: { "id_cuenta": 1, "monto": 100.0, "descripcion": "..." }
    // Response:     ApiResponse<OperationData> → nuevo_saldo, id_transaccion
    @POST("withdraw.php")
    suspend fun withdraw(@Body request: WithdrawRequest): ApiResponse<OperationData>

    // ── 8. Historial ──────────────────────────────────────────────────────────
    // GET /api/history.php?id_cuenta=1&limit=50&offset=0
    // Header requerido: Authorization: Bearer <token>
    // Response:     ApiResponse<HistoryData> → lista de Transaccion + total de registros
    //
    // Los parámetros @Query se añaden automáticamente a la URL por Retrofit:
    //   id_cuenta → qué cuenta consultar (el usuario puede tener múltiples)
    //   limit     → máximo de registros (paginación)
    //   offset    → cuántos registros saltar (para cargar más al hacer scroll)
    @GET("history.php")
    suspend fun getHistory(
        @Query("id_cuenta") idCuenta: Int,
        @Query("limit") limit: Int = 50,
        @Query("offset") offset: Int = 0
    ): ApiResponse<HistoryData>

    // ── 9. Apartados ──────────────────────────────────────────────────────────
    // GET /api/apartados.php?id_cuenta=1
    // Header requerido: Authorization: Bearer <token>
    // Response:     ApiResponse<ApartadosData> → lista de apartados del usuario con monto y meta.
    @GET("apartados.php")
    suspend fun getApartados(
        @Query("id_cuenta") idCuenta: Int
    ): ApiResponse<ApartadosData>

    // POST /api/apartados.php
    // Request body: { "action": "crear|abonar|retirar|cerrar", ... campos según acción }
    // Response:     ApiResponse<ApartadoData> → detalle del apartado afectado.
    @POST("apartados.php")
    suspend fun postApartado(@Body request: ApartadoActionRequest): ApiResponse<ApartadoData>

    // ── 10. Tiempo Aire ───────────────────────────────────────────────────────
    // GET /api/airtime.php
    // El servidor puede devolver el JSON con nombres de campo variables
    // ("operadores" / "operators", "montos" / "amounts"), por lo que usamos
    // JsonObject crudo en lugar de una data class para parsear con flexibilidad
    // en BankRepository.getAirtimeCatalog().
    @GET("airtime.php")
    suspend fun getAirtimeCatalogRaw(): JsonObject

    // POST /api/airtime.php
    // Request body: { "id_cuenta": 1, "operador": "Telcel", "telefono": "5512345678", "monto": 50.0 }
    // Response:     ApiResponse<AirtimeData> → referencia de la recarga y nuevo_saldo.
    @POST("airtime.php")
    suspend fun buyAirtime(@Body request: AirtimeRequest): ApiResponse<AirtimeData>

    // ── 11. Cambio de contraseña ──────────────────────────────────────────────
    // POST /api/change_password.php
    // Header requerido: Authorization: Bearer <token>
    // Request body: { "password_actual": "...", "password_nuevo": "...", "password_confirmar": "..." }
    // Response:     ApiResponse<EmptyData> → success/error.
    // El servidor verifica la contraseña actual con password_verify() (bcrypt)
    // antes de actualizar con password_hash() para almacenar el hash nuevo.
    @POST("change_password.php")
    suspend fun changePassword(@Body request: ChangePasswordRequest): ApiResponse<EmptyData>
}
