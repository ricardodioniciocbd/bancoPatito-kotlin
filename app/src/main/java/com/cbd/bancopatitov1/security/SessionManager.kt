package com.cbd.bancopatitov1.security

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * SessionManager — Gestor de sesión y almacenamiento seguro de credenciales.
 *
 * Guarda el token JWT y los datos del usuario en EncryptedSharedPreferences,
 * que cifra los datos en reposo usando el Android Keystore del hardware del dispositivo.
 *
 * Algoritmos de cifrado utilizados:
 *   • Clave maestra: AES-256-GCM (generada y guardada en Android Keystore)
 *   • Claves del mapa (nombres de las preferencias): AES-256-SIV
 *   • Valores (token, nombre, etc.): AES-256-GCM
 *
 * Vulnerabilidad mitigada (OWASP MASWE-0001):
 *   Sin este cifrado, el token JWT quedaría en texto plano en:
 *   /data/data/com.cbd.bancopatitov1/shared_prefs/prefs.xml
 *   Un atacante con acceso root o un backup no cifrado podría leerlo.
 *   Con EncryptedSharedPreferences, el archivo es ilegible sin la clave del Keystore.
 *
 * También gestiona:
 *   • Timeout de sesión por inactividad (MASWE — Control de Sesiones)
 *   • Estado de activación de biometría (MASWE-0024)
 */
class SessionManager(context: Context) {

    // ── Clave maestra en Android Keystore ────────────────────────────────────
    // MasterKey genera (o recupera si ya existe) una clave AES-256-GCM
    // protegida por el Android Keystore. En dispositivos con Strongbox/TEE,
    // la clave nunca sale del hardware (no puede ser exportada).
    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    // ── EncryptedSharedPreferences ───────────────────────────────────────────
    // Crea (o abre si ya existe) el archivo cifrado de preferencias.
    //   "banco_patito_secure_prefs" → nombre del archivo en disco
    //   PrefKeyEncryptionScheme.AES256_SIV   → cifra los nombres de las keys
    //   PrefValueEncryptionScheme.AES256_GCM → cifra los valores
    private val prefs = EncryptedSharedPreferences.create(
        context,
        "banco_patito_secure_prefs",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    // ── Token JWT ────────────────────────────────────────────────────────────

    /**
     * Guarda el token JWT recibido del servidor tras un login exitoso.
     * Este token se incluirá en el header Authorization de cada request
     * a través del jwtInterceptor en RetrofitClient.
     */
    fun saveToken(token: String) {
        prefs.edit().putString(KEY_TOKEN, token).apply()
    }

    /**
     * Devuelve el token JWT almacenado, o null si no hay sesión activa.
     * Es llamado por el JWT Interceptor en CADA petición HTTP.
     */
    fun getToken(): String? = prefs.getString(KEY_TOKEN, null)

    // ── Datos del usuario ────────────────────────────────────────────────────

    /**
     * Guarda los datos básicos del usuario para mostrarlos en la UI (dashboard, lock screen)
     * sin necesidad de hacer una petición adicional al servidor.
     */
    fun saveUserInfo(nombreCompleto: String, usuario: String, correo: String) {
        prefs.edit()
            .putString(KEY_NOMBRE, nombreCompleto)
            .putString(KEY_USUARIO, usuario)
            .putString(KEY_CORREO, correo)
            .apply()
    }

    /** Nombre completo del usuario para mostrar en el dashboard y la LockScreen. */
    fun getNombreCompleto(): String? = prefs.getString(KEY_NOMBRE, null)

    /** Nombre de usuario (login) para mostrar en la UI. */
    fun getUsuario(): String? = prefs.getString(KEY_USUARIO, null)

    /**
     * Indica si hay una sesión activa comprobando si el token JWT existe.
     * El NavGraph usa esto para decidir si mostrar LoginScreen o DashboardScreen.
     */
    fun isLoggedIn(): Boolean = getToken() != null

    // ── Timeout de sesión por inactividad ────────────────────────────────────
    // Estrategia: guardar el timestamp de la última actividad conocida.
    // Si al reanudar la app el tiempo transcurrido supera SESSION_TIMEOUT_MS,
    // se considera que la sesión expiró localmente y se limpia el token.
    //
    // SESSION_TIMEOUT_MS = 1 minuto (60,000 ms)
    // En producción se recomienda entre 5 y 15 minutos según políticas de seguridad.

    /**
     * Actualiza el timestamp de última actividad.
     * Se llama en onResume() de MainActivity y tras autenticación biométrica exitosa.
     */
    fun touchActivity() {
        prefs.edit().putLong(KEY_LAST_ACTIVITY, System.currentTimeMillis()).apply()
    }

    /**
     * Verifica si la sesión expiró por inactividad comparando el timestamp
     * guardado contra el tiempo actual.
     *
     * @return true si pasó más de SESSION_TIMEOUT_MS desde la última actividad.
     *         false si no hay timestamp (primer uso) o si la sesión sigue vigente.
     */
    fun isSessionExpiredByInactivity(): Boolean {
        val last = prefs.getLong(KEY_LAST_ACTIVITY, 0L)
        if (last == 0L) return false // Sin timestamp → sesión no rastreada, no expirada
        return (System.currentTimeMillis() - last) > SESSION_TIMEOUT_MS
    }

    // ── Biometría (MASWE-0024) ───────────────────────────────────────────────

    /**
     * Indica si el usuario activó la autenticación biométrica en la configuración de la app.
     * Si true, MainActivity mostrará LockScreen al abrir la app con sesión activa.
     */
    fun isBiometricEnabled(): Boolean = prefs.getBoolean(KEY_BIOMETRIC, false)

    /**
     * Activa o desactiva la re-autenticación biométrica.
     * Se llama desde la pantalla de configuración de la app.
     */
    fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC, enabled).apply()
    }

    // ── Limpieza de sesión ───────────────────────────────────────────────────

    /**
     * Borra todos los datos de sesión del almacenamiento cifrado.
     *
     * Se invoca en dos situaciones:
     *   1. Logout exitoso (el usuario presionó "Cerrar sesión").
     *   2. El servidor respondió 401 Unauthorized (token expirado o revocado).
     *
     * IMPORTANTE: La preferencia de biometría NO se borra porque es una
     * configuración del dispositivo del usuario, independiente de la sesión.
     * Si el usuario tenía biometría activa, seguirá activa en el próximo login.
     */
    fun clear() {
        val biometric = isBiometricEnabled() // Preservar preferencia de biometría
        prefs.edit().clear().apply()          // Borrar token, nombre, usuario, timestamps
        if (biometric) setBiometricEnabled(true) // Restaurar preferencia de biometría
    }

    companion object {
        // Claves del mapa de preferencias cifradas
        private const val KEY_TOKEN = "jwt_token"           // Token JWT del servidor
        private const val KEY_NOMBRE = "nombre_completo"    // Nombre para mostrar en UI
        private const val KEY_USUARIO = "usuario"           // Login del usuario
        private const val KEY_CORREO = "correo"             // Correo del usuario
        private const val KEY_LAST_ACTIVITY = "last_activity_ts" // Timestamp de última actividad
        private const val KEY_BIOMETRIC = "biometric_enabled"    // ¿Biometría activada?

        // Tiempo máximo de inactividad antes de cerrar la sesión localmente
        // 1 * 60 * 1000L = 60,000 ms = 1 minuto
        private const val SESSION_TIMEOUT_MS = 1 * 60 * 1000L
    }
}
