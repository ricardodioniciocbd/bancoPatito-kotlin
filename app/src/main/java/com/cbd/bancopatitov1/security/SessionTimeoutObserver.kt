package com.cbd.bancopatitov1.security

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

/**
 * OWASP MASWE — Control de sesiones (timeout por inactividad)
 *
 * Se engancha a ProcessLifecycleOwner para detectar cuándo la app
 * pasa a background y cuándo vuelve.
 *
 * Al ir a background → guardamos timestamp con SessionManager.touchActivity()
 * Al volver           → MainActivity consulta isSessionExpiredByInactivity()
 *
 * Vulnerabilidad mitigada: Si el usuario deja el celular desatendido y
 * alguien lo toma, no podrá abrir la app de banca sin volver a autenticarse
 * después de 5 minutos. Imita el comportamiento de apps reales (BBVA, BanCoppel).
 */
class SessionTimeoutObserver(
    private val sessionManager: SessionManager
) : DefaultLifecycleObserver {

    override fun onStop(owner: LifecycleOwner) {
        // App pasa a background (Home, otra app, pantalla apagada)
        sessionManager.touchActivity()
    }
}
