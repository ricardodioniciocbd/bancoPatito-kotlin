package com.cbd.bancopatitov1.security

import android.content.Context
import com.scottyab.rootbeer.RootBeer

/**
 * OWASP MASWE-0048 — Detección de Root
 *
 * Verifica si el dispositivo está rooteado (acceso root al sistema).
 * Un dispositivo rooteado permite a un atacante:
 *   • Leer /data/data/<pkg>/ aunque usemos EncryptedSharedPreferences
 *     (puede dumpear la clave maestra del Keystore en algunos casos)
 *   • Inyectar código con Frida / Xposed
 *   • Interceptar tráfico aunque haya SSL Pinning
 *
 * Estrategia: Defensa en profundidad. Si detectamos root, mostramos pantalla
 * de bloqueo. NO es seguridad absoluta (RootBeer es bypaseable con MagiskHide),
 * pero eleva la barra para atacantes ocasionales.
 *
 * Vulnerabilidad mitigada: Bancos reales (BBVA, Santander, Banamex) bloquean
 * dispositivos rooteados por la misma razón.
 */
object RootDetector {

    /**
     * Realiza múltiples comprobaciones de root:
     *   - Existencia de binarios su/busybox
     *   - Test-keys en la build (ROMs custom)
     *   - Apps de root instaladas (SuperSU, Magisk, Kingroot)
     *   - Rutas no estándar de escritura
     */
    fun isDeviceRooted(context: Context): Boolean {
        return try {
            val rootBeer = RootBeer(context)
            rootBeer.isRooted
        } catch (e: Exception) {
            // Si la propia detección falla (puede pasar con MagiskHide muy agresivo),
            // por precaución NO bloqueamos: dejaríamos al usuario sin acceso.
            false
        }
    }
}
