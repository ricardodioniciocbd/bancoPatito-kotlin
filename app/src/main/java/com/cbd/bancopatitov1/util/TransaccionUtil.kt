package com.cbd.bancopatitov1.util

import com.cbd.bancopatitov1.data.model.Transaccion

/**
 * Determina si una transacción es un INGRESO (verde, +) o EGRESO (rojo, -)
 * desde la perspectiva del usuario actual.
 *
 * Estrategia heurística (porque el backend puede usar distintos nombres):
 *   1. Tipos explícitos de ingreso (depósito, transferencia recibida, etc.)
 *   2. Tipos que contengan palabras clave como "recib", "ingr", "abon", "entrada"
 *   3. Descripción que mencione "recibida" / "recibido"
 *   4. Monto con signo positivo explícito si el backend lo manda así
 *      (algunos PHPs devuelven montos negativos para egresos)
 */
fun esIngreso(tx: Transaccion): Boolean {
    val tipo = tx.tipo.lowercase()

    // 1. Tipos explícitos
    if (tipo in TIPOS_INGRESO) return true

    // 2. Palabras clave en el tipo
    if (PALABRAS_INGRESO.any { tipo.contains(it) }) return true

    // 3. Descripción
    val desc = tx.descripcion?.lowercase() ?: ""
    if (PALABRAS_INGRESO.any { desc.contains(it) }) return true

    // 4. Monto con signo (el backend puede mandar negativo para egresos)
    if (tx.monto > 0 && tipo in TIPOS_AMBIGUOS && desc.contains("de ")) return true

    return false
}

private val TIPOS_INGRESO = setOf(
    "deposito",
    "deposito_recibido",
    "transferencia_recibida",
    "transferencia_entrada",
    "ingreso",
    "abono",
    "abono_apartado"
)

private val TIPOS_AMBIGUOS = setOf("transferencia", "pago")

private val PALABRAS_INGRESO = listOf("recib", "ingres", "entrad", "abon")
