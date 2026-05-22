package com.cbd.bancopatitov1.data.model

import com.google.gson.annotations.SerializedName

// ────────────────────────────────────────────────────────────
// Respuesta estándar que envuelve todos los endpoints
// { "success": bool, "message": string, "data": T }
// ────────────────────────────────────────────────────────────
data class ApiResponse<T>(
    val success: Boolean,
    val message: String,
    val data: T?
)

// ── Login ─────────────────────────────────────────────────────

data class LoginRequest(
    val usuario: String,
    val password: String
)

data class LoginData(
    val token: String,
    val expires_in: Int,
    val user: UserInfo,
    val cuentas: List<Cuenta>
)

data class UserInfo(
    val id_usuario: Int,
    val usuario: String,
    val correo: String,
    val rol: String,
    val nombre_completo: String,
    val id_cliente: Int
)

data class Cuenta(
    val id_cuenta: Int,
    val numero_cuenta: String,
    val tipo_cuenta: String,
    val saldo: Double,
    val estado: String
)

// ── Sync (dashboard) ──────────────────────────────────────────

data class SyncData(
    val timestamp: String,
    val perfil: Perfil,
    val cuentas: List<CuentaSync>,
    val saldo_total: Double,
    val apartados: List<Apartado>,
    val ultimas_recargas: List<Recarga>
)

data class Perfil(
    val nombre_completo: String,
    val correo: String
)

data class CuentaSync(
    val id_cuenta: Int,
    val numero_cuenta: String? = null,
    val tipo_cuenta: String? = null,
    val saldo: Double,
    val saldo_disponible: Double,
    val total_apartado: Double,
    val ultimas_transacciones: List<Transaccion>
)

data class Transaccion(
    val id_transaccion: Int = 0,
    val tipo: String = "",
    val monto: Double = 0.0,
    val descripcion: String? = null,
    val fecha: String = "",
    val saldo_despues: Double? = null
)

/**
 * Apartado — se agrega @SerializedName con alternates porque distintas
 * versiones del backend pueden devolver el saldo del apartado con distintos
 * nombres de campo: monto_actual, monto, saldo, saldo_actual.
 * Gson usará el primero que encuentre en el JSON.
 */
data class Apartado(
    val id_apartado: Int,
    val nombre: String,
    @SerializedName(value = "monto_actual", alternate = ["saldo", "monto", "saldo_actual", "monto_guardado"])
    val monto_actual: Double = 0.0,
    @SerializedName(value = "monto_meta", alternate = ["meta", "objetivo", "monto_objetivo"])
    val monto_meta: Double = 0.0,
    @SerializedName(value = "fecha_meta", alternate = ["fecha_objetivo", "fecha_limite"])
    val fecha_meta: String? = null,
    val estado: String = "activo"
)

data class Recarga(
    val id_transaccion: Int,
    val operador: String?,
    val telefono: String?,
    val monto: Double,
    val fecha: String
)

// ── Transfer ──────────────────────────────────────────────────

data class TransferRequest(
    val id_cuenta_origen: Int,
    val cuenta_destino: String,
    val monto: Double,
    val descripcion: String = ""
)

data class OperationData(
    val nuevo_saldo: Double,
    val id_transaccion: Int,
    val fecha: String
)

// ── Deposit ───────────────────────────────────────────────────

data class DepositRequest(
    val id_cuenta_origen: Int,
    val cuenta_destino: String,
    val monto: Double,
    val descripcion: String = ""
)

// ── Withdraw ──────────────────────────────────────────────────

data class WithdrawRequest(
    val id_cuenta: Int,
    val monto: Double,
    val descripcion: String = "Retiro virtual"
)

// ── History ───────────────────────────────────────────────────

data class HistoryData(
    val transacciones: List<Transaccion>,
    val total: Int,
    val id_cuenta: Int
)

// ── Accounts ──────────────────────────────────────────────────

data class AccountsData(
    val cuentas: List<Cuenta>,
    val total_cuentas: Int,
    val saldo_total: Double
)

// ── Apartados ─────────────────────────────────────────────────

data class ApartadosData(
    val apartados: List<Apartado>,
    val total_apartado: Double? = null,
    val saldo_disponible: Double? = null
)

data class ApartadoActionRequest(
    val action: String,
    val id_cuenta: Int? = null,
    val id_apartado: Int? = null,
    val nombre: String? = null,
    val monto: Double? = null,
    val monto_meta: Double? = null,
    val fecha_meta: String? = null
)

data class ApartadoData(
    val id_apartado: Int? = null,
    val nuevo_saldo: Double? = null,
    val monto_actual: Double? = null,
    val message: String? = null
)

// ── Airtime ───────────────────────────────────────────────────

/**
 * Los montos del catálogo se reciben como Number (JSON number) para evitar
 * ClassCastException que ocurre cuando Gson deserializa List<Int> y en
 * tiempo de ejecución los trata como Double por type erasure de generics.
 * En la UI se muestran como enteros con .toInt().
 */
data class AirtimeCatalogData(
    val operadores: List<String>,
    val montos: List<Double>          // Double es seguro con Gson+Kotlin generics
)

data class AirtimeRequest(
    val id_cuenta: Int,
    val operador: String,
    val telefono: String,
    val monto: Int
)

data class AirtimeData(
    val referencia: String? = null,
    val nuevo_saldo: Double,
    val id_transaccion: Int
)

// ── Change Password ───────────────────────────────────────────

data class ChangePasswordRequest(
    val password_actual: String,
    val password_nuevo: String,
    val password_confirmar: String
)

// Respuesta vacía/genérica para endpoints que solo devuelven success+message
data class EmptyData(val dummy: String? = null)
