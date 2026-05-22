# Parte 2 — Marco teórico

> Referencias amplias y bibliografía formal van en la **Parte 8**. Aquí solo los conceptos **usados en Banco Patito**, con definición breve.

---

## 2.1 Arquitectura y comunicación

| Concepto | Definición breve |
|----------|------------------|
| **Arquitectura cliente-servidor** | La APK (cliente) consume servicios del servidor (API PHP); el servidor accede a MySQL. La lógica bancaria crítica reside en el servidor. |
| **API REST** | Interfaz HTTP con recursos identificados por URL (`login.php`, `transfer.php`, etc.) y verbos estándar (GET, POST). |
| **JSON** | Formato de intercambio de datos entre app y API: `{ "success", "message", "data" }`. |
| **Retrofit** | Cliente HTTP en Android que declara endpoints como interfaces Kotlin y serializa JSON con Gson. |
| **OkHttp** | Motor HTTP bajo Retrofit; en este proyecto añade interceptores (JWT, logs). |
| **Sincronización por base de datos** | La app y la página web no se comunican directamente; ambas leen/escriben la misma BD MySQL como fuente de verdad. |
| **Endpoint `sync.php`** | Una petición GET que devuelve cuentas, saldos y movimientos recientes para actualizar el dashboard. |

---

## 2.2 Autenticación y sesiones

| Concepto | Definición breve |
|----------|------------------|
| **Autenticación** | Verificar identidad del usuario (usuario + contraseña) antes de permitir operaciones. |
| **JWT (JSON Web Token)** | Token firmado que el servidor emite en el login; el cliente lo envía en `Authorization: Bearer` en cada petición protegida. |
| **Bearer token** | Esquema HTTP donde el token va en el header `Authorization`, sin enviar usuario/contraseña en cada request. |
| **Expiración de token** | El JWT del backend expira en 1 hora; pasado ese tiempo el servidor responde 401 y la app redirige al login. |
| **Blacklist de tokens** | Al hacer logout, el token se invalida en servidor (tabla `tokens_blacklist`) para que no pueda reutilizarse. |
| **Sesión móvil** | Estado en el dispositivo: token guardado, última actividad, preferencia biométrica; se limpia con logout o timeout. |
| **Timeout por inactividad** | Si la app permanece en segundo plano más de 5 minutos, se borra la sesión local aunque el JWT siga válido en servidor. |
| **Rate limiting** | Límite de intentos de login fallidos (5 intentos → bloqueo 60 s) para reducir fuerza bruta. |

---

## 2.3 Cifrado y almacenamiento

| Concepto | Definición breve |
|----------|------------------|
| **Bcrypt** | Función hash lenta para contraseñas en BD; no se almacena la contraseña en texto plano. |
| **AES-256** | Algoritmo simétrico usado por Android para cifrar valores en almacenamiento local. |
| **Android Keystore** | Almacén seguro del SO para claves criptográficas; protege la clave maestra de `EncryptedSharedPreferences`. |
| **EncryptedSharedPreferences** | API que cifra claves y valores (p. ej. el JWT) en disco; mitiga lectura con acceso al filesystem. |
| **HMAC-SHA256** | Firma del JWT en el servidor; garantiza que el token no fue alterado sin la clave secreta. |
| **Biometría (BiometricPrompt)** | Re-autenticación con huella/rostro antes de mostrar el dashboard si el usuario la activó. |

---

## 2.4 Red y transporte

| Concepto | Definición breve |
|----------|------------------|
| **HTTP** | Protocolo usado en desarrollo (XAMPP en red local); el cuerpo JSON viaja en texto si no hay TLS. |
| **HTTPS** | HTTP sobre TLS; cifra tráfico en tránsito. Recomendado en producción; en el encargo se contrasta con HTTP de laboratorio. |
| **Cleartext traffic** | Permiso Android (`usesCleartextTraffic`) para permitir HTTP sin cifrar; solo para entorno de pruebas. |
| **MITM (Man-in-the-Middle)** | Ataque en red WiFi donde un intruso intercepta o modifica peticiones; riesgo mayor con HTTP. |
| **Wireshark** | Analizador de paquetes para capturar y examinar tráfico HTTP/JSON durante la exposición. |
| **Interceptor HTTP** | Código que modifica cada request (p. ej. añadir el header Bearer) antes de enviarlo al servidor. |

---

## 2.5 Base de datos y operaciones bancarias

| Concepto | Definición breve |
|----------|------------------|
| **MySQL** | Motor relacional donde viven usuarios, cuentas, transacciones, apartados, blacklist, etc. |
| **Prepared statements** | Consultas SQL con parámetros enlazados; evitan inyección SQL al no concatenar entrada del usuario. |
| **Transacción SQL** | Grupo de operaciones que se confirman (`COMMIT`) o revierten (`ROLLBACK`) juntas; evita estados intermedios inválidos. |
| **`FOR UPDATE` (bloqueo de fila)** | Bloquea la fila de la cuenta durante una transferencia/depósito hasta terminar la transacción; control de concurrencia. |
| **Integridad de saldo** | El saldo solo cambia en servidor dentro de transacciones; el cliente no calcula ni persiste saldos finales. |
| **Concurrencia** | Dos operaciones simultáneas (p. ej. dos transferencias); el bloqueo y las transacciones evitan duplicados o saldos erróneos. |

---

## 2.6 Seguridad móvil (OWASP)

| Concepto | Definición breve |
|----------|------------------|
| **OWASP Mobile** | Conjunto de guías y estándares para seguridad en apps móviles (MASVS, MASWE, MASTG). |
| **MASVS** | Estándar de verificación: requisitos de seguridad que la app debería cumplir. |
| **MASWE** | Catálogo de debilidades móviles conocidas (ej. almacenamiento inseguro, root, capturas de pantalla). |
| **MASTG** | Guía de pruebas: cómo verificar controles (análisis estático, dinámico, red). |
| **MASWE-0001** | Almacenamiento inseguro de datos sensibles en el dispositivo. |
| **MASWE-0008 / 0009** | Credenciales mal gestionadas / exposición de secretos (logs, hardcode). |
| **MASWE-0024** | Autenticación local insuficiente (falta de re-auth biométrica). |
| **MASWE-0048** | Ejecución en entorno comprometido (root/jailbreak). |
| **MASWE-0049** | Filtración por captura de pantalla o grabación. |
| **`FLAG_SECURE`** | Flag de ventana Android que impide screenshots y grabación de la UI. |
| **Root / jailbreak** | Elevación de privilegios en el dispositivo; permite leer datos de otras apps en `/data/data/`. |

---

## 2.7 Desarrollo Android (relevante al proyecto)

| Concepto | Definición breve |
|----------|------------------|
| **APK** | Paquete instalable de la app generado con Android Studio / Gradle. |
| **Jetpack Compose** | UI declarativa en Kotlin para pantallas (login, dashboard, transferencias, etc.). |
| **ViewModel + Repository** | Capa de presentación (`ViewModel`) y acceso a datos (`BankRepository` → API); separa UI de red. |
| **MVVM (simplificado)** | Patrón usado: Screen observa estado del ViewModel; ViewModel llama al repositorio. |
| **AndroidManifest** | Declara permisos (`INTERNET`), actividad principal y flags como `usesCleartextTraffic`. |
| **BuildConfig** | Constantes de compilación (p. ej. desactivar logs HTTP en release). |

---

## 2.8 Conceptos de la exposición (red + demo)

| Concepto | Definición breve |
|----------|------------------|
| **Paquete TCP/IP** | Unidad de datos en red; Wireshark muestra capas (Ethernet, IP, TCP, HTTP). |
| **Payload JSON** | Cuerpo de la petición POST (usuario, montos, cuentas) visible en HTTP sin cifrar. |
| **Header `Authorization`** | Donde viaja el JWT en peticiones autenticadas; observable en capturas de red. |
| **Demostración en dispositivo real** | Requisito académico: operar la APK en celular físico, no solo emulador. |

---

## Nota para ampliar

Cada concepto puede desarrollarse con definición formal, ventajas/limitaciones y cita bibliográfica en la **Parte 8** o en fuentes externas (OWASP, Android Developers, RFC 7519 para JWT, documentación PHP/MySQL).

**Siguiente archivo sugerido:** `03-arquitectura-diagramas.md`
