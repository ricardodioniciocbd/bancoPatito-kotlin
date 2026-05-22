package com.cbd.bancopatitov1.data.api

import com.cbd.bancopatitov1.BuildConfig
import com.cbd.bancopatitov1.security.SessionManager
import com.cbd.bancopatitov1.util.Constants
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * RetrofitClient — Fábrica del cliente HTTP que conecta la APK con la API REST PHP.
 *
 * Responsabilidades:
 *   1. Crear el cliente OkHttp con dos interceptores:
 *      a) JWT Interceptor: inyecta automáticamente el Bearer token en cada request.
 *      b) Logging Interceptor: registra en Logcat solo si estamos en debug.
 *   2. Configurar TLS (HTTPS):
 *      • DEBUG: TrustManager permisivo para aceptar el certificado autofirmado de XAMPP.
 *      • RELEASE: validación TLS estándar del sistema operativo.
 *   3. Construir la instancia de Retrofit apuntando a BASE_URL con Gson como convertidor.
 *
 * Vulnerabilidades OWASP MASWE mitigadas:
 *   MASWE-0008 — Credenciales hardcodeadas: el token no está en el código,
 *                viene de SessionManager que lo lee del almacenamiento cifrado.
 *   MASWE-0009 — Secretos en logs: los logs HTTP se desactivan en release mediante
 *                BuildConfig.ENABLE_HTTP_LOGS (definido en build.gradle.kts).
 *   MASWE-0052 — Tráfico en texto claro: la BASE_URL usa HTTPS en todos los builds.
 */
object RetrofitClient {

    /**
     * Crea una instancia de ApiService lista para usar.
     *
     * @param sessionManager Proveedor del token JWT almacenado cifrado localmente.
     *                       Se lee en CADA petición (no se cachea) para que un logout
     *                       o expiración de sesión se refleje inmediatamente.
     */
    fun create(sessionManager: SessionManager): ApiService {

        // ── Interceptor 1: JWT Bearer ─────────────────────────────────────────
        // Este interceptor se ejecuta ANTES de enviar cada request HTTP.
        // Lee el token de SessionManager (EncryptedSharedPreferences) y lo agrega
        // como header "Authorization: Bearer eyJ..." en todas las peticiones.
        // Si no hay token (usuario no logueado), omite el header y el servidor
        // responderá 401 para los endpoints protegidos.
        val jwtInterceptor = okhttp3.Interceptor { chain ->
            val token = sessionManager.getToken() // Leer token cifrado desde disco
            val request = chain.request().newBuilder().apply {
                if (token != null) {
                    // Añadir el header de autenticación Bearer
                    // Formato: "Authorization: Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9..."
                    addHeader("Authorization", "Bearer $token")
                }
                // Indicar al servidor que esperamos JSON como respuesta
                addHeader("Accept", "application/json")
            }.build()
            // Continuar con la cadena de interceptores y luego enviar el request modificado
            chain.proceed(request)
        }

        // ── Interceptor 2: Logging HTTP ───────────────────────────────────────
        // MASWE-0009: En release los tokens JWT y datos sensibles NO deben aparecer en Logcat.
        // ENABLE_HTTP_LOGS es un buildConfigField definido en build.gradle.kts:
        //   debug   → true  (BODY: imprime headers, body de request y response)
        //   release → false (NONE: silencio total, ningún token viaja a Logcat)
        val loggingInterceptor = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.ENABLE_HTTP_LOGS) {
                HttpLoggingInterceptor.Level.BODY  // Debug: ver JSON completo
            } else {
                HttpLoggingInterceptor.Level.NONE  // Release: sin logs
            }
        }

        // ── Configuración del cliente OkHttp ──────────────────────────────────
        // OkHttp es el motor HTTP bajo Retrofit. Aquí configuramos:
        //   - Los dos interceptores en orden: JWT primero, logs después
        //   - Timeouts: 15s para conectar y 15s para leer respuesta
        val clientBuilder = OkHttpClient.Builder()
            .addInterceptor(jwtInterceptor)       // Interceptor 1: agregar Bearer
            .addInterceptor(loggingInterceptor)   // Interceptor 2: registrar en Logcat
            .connectTimeout(15, TimeUnit.SECONDS) // Timeout de conexión TCP
            .readTimeout(15, TimeUnit.SECONDS)    // Timeout de lectura de respuesta

        if (BuildConfig.DEBUG) {
            // ── TLS para desarrollo (DEBUG) ───────────────────────────────────
            // XAMPP local usa un certificado SSL autofirmado (self-signed) que Android
            // no reconoce como válido (no está firmado por una CA confiable).
            // Para evitar SSLHandshakeException durante desarrollo, creamos un
            // TrustManager que acepta CUALQUIER certificado.
            //
            // ADVERTENCIA: Este bloque NUNCA debe ejecutarse en producción.
            // En release, este bloque no se incluye (BuildConfig.DEBUG == false)
            // y OkHttp usa la validación TLS estándar del sistema operativo.
            val trustAllCerts = arrayOf<TrustManager>(object : X509TrustManager {
                // Aceptar cualquier certificado del cliente (no aplica en este caso)
                override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = Unit
                // Aceptar cualquier certificado del servidor (incluyendo autofirmados de XAMPP)
                override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) = Unit
                // No requerir CAs reconocidas
                override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
            })

            // Crear un contexto SSL que use nuestro TrustManager permisivo
            val sslContext = SSLContext.getInstance("TLS").apply {
                init(null, trustAllCerts, SecureRandom())
            }

            clientBuilder
                // Usar el socketFactory del contexto SSL permisivo
                .sslSocketFactory(sslContext.socketFactory, trustAllCerts[0] as X509TrustManager)
                // Deshabilitar la verificación del hostname (ej. 172.20.10.3 vs localhost)
                .hostnameVerifier { _, _ -> true }
        }
        // En RELEASE: no se ejecuta el bloque DEBUG, OkHttp valida TLS normalmente.

        // ── Construcción de Retrofit ──────────────────────────────────────────
        // Retrofit convierte las llamadas de ApiService (interfaz con anotaciones)
        // en peticiones HTTP reales usando OkHttp como transporte.
        return Retrofit.Builder()
            .baseUrl(Constants.BASE_URL)              // URL raíz de la API (ej. https://172.20.10.3/practica-login/api/)
            .client(clientBuilder.build())            // Cliente OkHttp configurado arriba
            .addConverterFactory(GsonConverterFactory.create()) // Serializar/deserializar JSON con Gson
            .build()
            .create(ApiService::class.java)           // Generar la implementación de la interfaz ApiService
    }
}
