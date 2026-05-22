package com.cbd.bancopatitov1.security

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * OWASP MASWE-0024 — Autenticación local (biometría)
 *
 * Wrapper sobre androidx.biometric para presentar el BiometricPrompt
 * con UI uniforme (huella, Face Unlock, PIN del dispositivo como fallback).
 *
 * Estrategia "MFA local":
 *   • Algo que sabes  → contraseña (login API)
 *   • Algo que tienes → huella registrada en el dispositivo
 *
 * Vulnerabilidad mitigada: Robo del celular con sesión abierta.
 * Aunque el atacante tenga el JWT en EncryptedSharedPreferences,
 * sin huella no podrá entrar al dashboard.
 */
object BiometricHelper {

    sealed class Status {
        object Available : Status()
        object NoneEnrolled : Status()   // El usuario no tiene huella registrada
        object NotSupported : Status()   // Dispositivo sin sensor
        object Unavailable : Status()    // Hardware presente pero no disponible
    }

    /**
     * Comprueba si el dispositivo puede usar biometría fuerte (clase 3).
     * Si retorna NoneEnrolled, podemos sugerir al usuario que registre una huella
     * en Ajustes → Seguridad antes de activar la opción en la app.
     */
    fun checkAvailability(context: Context): Status {
        val manager = BiometricManager.from(context)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL

        return when (manager.canAuthenticate(authenticators)) {
            BiometricManager.BIOMETRIC_SUCCESS -> Status.Available
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> Status.NoneEnrolled
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> Status.NotSupported
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> Status.Unavailable
            else -> Status.Unavailable
        }
    }

    /**
     * Lanza el prompt de biometría. El callback se invoca en main thread.
     *
     * @param activity FragmentActivity (MainActivity hereda de ComponentActivity,
     *                 que también es FragmentActivity).
     */
    fun authenticate(
        activity: FragmentActivity,
        title: String = "Banco Patito",
        subtitle: String = "Desbloquea tu sesión",
        description: String = "Usa tu huella para acceder",
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        val executor = ContextCompat.getMainExecutor(activity)

        val prompt = BiometricPrompt(activity, executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(
                    result: BiometricPrompt.AuthenticationResult
                ) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    // Errores comunes:
                    //   ERROR_USER_CANCELED, ERROR_NEGATIVE_BUTTON → usuario canceló
                    //   ERROR_LOCKOUT → demasiados intentos fallidos (30 s de bloqueo)
                    onFailure(errString.toString())
                }
            }
        )

        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setDescription(description)
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()

        prompt.authenticate(info)
    }
}
