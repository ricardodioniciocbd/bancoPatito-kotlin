# Banco Patito — Aplicación Bancaria Móvil Segura

**Proyecto académico de desarrollo seguro de aplicaciones móviles**

Sistema bancario completo compuesto por una aplicación Android nativa, API REST en PHP, base de datos MySQL y panel web administrativo. Implementa múltiples controles de seguridad basados en OWASP MASWE (Mobile Application Security Weaknesses Enumeration).

---

## Tabla de Contenidos

- [Descripción General](#descripción-general)
- [Características Principales](#características-principales)
- [Arquitectura del Sistema](#arquitectura-del-sistema)
- [Tecnologías Utilizadas](#tecnologías-utilizadas)
- [Controles de Seguridad OWASP MASWE](#controles-de-seguridad-owasp-maswe)
- [Requisitos Previos](#requisitos-previos)
- [Instalación y Configuración](#instalación-y-configuración)
- [Estructura del Proyecto](#estructura-del-proyecto)
- [Operaciones Bancarias Implementadas](#operaciones-bancarias-implementadas)
- [API REST — Endpoints](#api-rest--endpoints)
- [Pruebas y Validación](#pruebas-y-validación)
- [Documentación Técnica](#documentación-técnica)
- [Licencia](#licencia)

---

## Descripción General

**Banco Patito** es una aplicación bancaria móvil desarrollada con Android Studio (Kotlin + Jetpack Compose) que se conecta a un backend PHP mediante una API REST. El proyecto implementa las mejores prácticas de seguridad móvil establecidas por OWASP, incluyendo:

- Almacenamiento cifrado de tokens JWT
- Autenticación biométrica
- Detección de dispositivos comprometidos (root)
- Control de sesiones con timeout
- Protección contra capturas de pantalla
- Rate limiting en login
- Transacciones concurrentes sin inconsistencias

El sistema permite a los usuarios realizar operaciones bancarias completas: consultar saldos, transferir fondos, gestionar apartados de ahorro, comprar tiempo aire, y cambiar contraseñas de forma segura.

---

## Características Principales

### Funcionalidades Bancarias

- **Autenticación segura:** Login con JWT, rate limiting (5 intentos/60s), bcrypt
- **Gestión de cuentas:** Consulta de saldos en múltiples cuentas (ahorro, corriente)
- **Transferencias:** Entre usuarios con validación de saldo y transacciones SQL
- **Depósitos y retiros:** Operaciones con control de concurrencia
- **Apartados de dinero:** Crear metas de ahorro, abonar, retirar, cerrar
- **Tiempo aire:** Compra de recargas para múltiples operadores (Telcel, AT&T, Movistar, etc.)
- **Historial:** Consulta paginada de movimientos con filtros
- **Cambio de contraseña:** Con validación de contraseña actual

### Seguridad

- **MASWE-0001:** Almacenamiento cifrado con `EncryptedSharedPreferences` (AES-256-GCM)
- **MASWE-0008/0009:** Sin credenciales hardcodeadas, logs solo en debug
- **MASWE-0024:** Re-autenticación biométrica opcional
- **MASWE-0048:** Detección de root y bloqueo de la aplicación
- **MASWE-0049:** `FLAG_SECURE` para prevenir capturas de pantalla
- **Control de sesiones:** Timeout de 5 minutos por inactividad
- **Invalidación de tokens:** Blacklist en servidor tras logout
- **Concurrencia:** Transacciones SQL con `FOR UPDATE` para evitar doble gasto

### Sincronización

- La aplicación móvil y la página web comparten la misma base de datos MySQL
- Los cambios realizados en la app se reflejan instantáneamente en la web y viceversa
- Endpoint `/sync.php` para actualización completa del estado del usuario

---

## Arquitectura del Sistema

```
┌─────────────────┐
│   APK Android   │
│ (Kotlin+Compose)│
└────────┬────────┘
         │ HTTP/HTTPS + JSON
         │ Authorization: Bearer JWT
         │
┌────────▼────────┐
│   API REST PHP  │
│  (12 endpoints) │
└────────┬────────┘
         │ SQL (prepared statements)
         │ Transacciones + FOR UPDATE
         │
┌────────▼────────┐
│  MySQL (validar)│
│  Base de datos  │
└────────┬────────┘
         │
┌────────▼────────┐
│  Página Web PHP │
│    (dashboard)  │
└─────────────────┘
```

**Flujo típico:**

1. Usuario abre la APK y hace login
2. Servidor valida credenciales, genera JWT firmado (HMAC-SHA256)
3. Token se guarda cifrado localmente con Android Keystore
4. Cada operación envía el token en header `Authorization: Bearer`
5. Servidor valida token, ejecuta operación en BD, responde JSON estándar
6. Cliente actualiza UI según respuesta

---

## Tecnologías Utilizadas

### Frontend Móvil (APK)

| Tecnología | Uso |
|------------|-----|
| **Kotlin** | Lenguaje principal |
| **Jetpack Compose** | UI declarativa |
| **Retrofit 2** | Cliente HTTP REST |
| **OkHttp 4** | Motor HTTP + interceptores |
| **Gson** | Serialización JSON |
| **AndroidX Security Crypto** | `EncryptedSharedPreferences` |
| **AndroidX Biometric** | `BiometricPrompt` |
| **Material Design 3** | Componentes UI (Button, Card, TextField, etc.) |
| **Coroutines** | Operaciones asíncronas |
| **ViewModel + StateFlow** | Arquitectura MVVM |

### Backend (API REST)

| Tecnología | Uso |
|------------|-----|
| **PHP 8.x** | Lenguaje del backend |
| **XAMPP** | Servidor Apache + MySQL local |
| **MySQL 8.0** | Base de datos relacional |
| **Firebase PHP-JWT** | Generación y validación de tokens JWT |
| **Bcrypt** | Hash de contraseñas |

### Herramientas de Desarrollo

- **Android Studio Ladybug** (2024+)
- **Gradle 8.x**
- **Postman** (pruebas de API)
- **Wireshark** (análisis de red)
- **Git** (control de versiones)

---

## Controles de Seguridad OWASP MASWE

El proyecto implementa múltiples controles de seguridad siguiendo el estándar OWASP Mobile Application Security Weaknesses Enumeration (MASWE):

### Controles en la Aplicación Móvil

| ID MASWE | Vulnerabilidad Mitigada | Implementación |
|----------|-------------------------|----------------|
| **MASWE-0001** | Almacenamiento inseguro de datos sensibles | `EncryptedSharedPreferences` con AES-256-GCM + Android Keystore |
| **MASWE-0008** | Credenciales hardcodeadas | Token dinámico desde API, interceptor JWT centralizado |
| **MASWE-0009** | Exposición de secretos en logs | Logs HTTP solo en `BuildConfig.DEBUG`, deshabilitados en release |
| **MASWE-0024** | Falta de re-autenticación local | `BiometricPrompt` obligatorio si el usuario lo activa |
| **MASWE-0048** | Ejecución en dispositivo comprometido | Detección de root (archivos `su`, paquetes Magisk) → bloqueo total |
| **MASWE-0049** | Filtración por capturas de pantalla | `FLAG_SECURE` en `MainActivity` → screenshots bloqueados |

### Controles en el Backend

| Mecanismo | Protección Contra | Implementación |
|-----------|-------------------|----------------|
| **JWT con HMAC-SHA256** | Falsificación de tokens | Firma con clave secreta del servidor |
| **Token blacklist** | Reuso de tokens tras logout | Tabla `tokens_blacklist` + validación en cada request |
| **Rate limiting** | Fuerza bruta en login | 5 intentos/60s por usuario+IP, tabla `login_intentos` |
| **Bcrypt** | Contraseñas en texto plano | Hash con cost factor 10 |
| **Prepared statements** | SQL Injection | Uso de `bind_param()` en todas las consultas |
| **Transacciones SQL** | Inconsistencias de datos | `BEGIN`, `COMMIT`, `ROLLBACK` en operaciones críticas |
| **`FOR UPDATE`** | Condiciones de carrera (race conditions) | Bloqueo de filas durante transferencias concurrentes |

### Controles de Sesión

| Control | Descripción | Archivo |
|---------|-------------|---------|
| **Timeout de sesión** | Cierra sesión tras 5 min de inactividad | `SessionTimeoutObserver.kt` |
| **Logout seguro** | Invalida token en servidor + limpia sesión local | `BankRepository.logout()` |
| **Manejo de 401** | Token expirado → logout automático | `BankRepository.kt` |

---

## Requisitos Previos

### Para el Backend (XAMPP)

- Windows 10/11 o Linux/macOS
- XAMPP 8.2+ (https://www.apachefriends.org/)
- PHP 8.0+
- MySQL 8.0+
- Extensión PHP: `php_openssl` (para JWT)

### Para la APK (Android)

- Android Studio Ladybug o superior
- JDK 17+
- Android SDK API 26+ (Android 8.0 Oreo)
- Dispositivo Android físico o emulador con:
  - Android 8.0+ (API 26+)
  - Conexión a la misma red WiFi que el servidor XAMPP (si es celular físico)
  - Sensor biométrico (opcional, para MASWE-0024)

---

## Instalación y Configuración

### Paso 1: Configurar el Backend (XAMPP + MySQL)

#### 1.1 Instalar XAMPP

```bash
# Descargar de https://www.apachefriends.org/
# Instalar en C:\xampp (Windows) o /opt/lampp (Linux)
```

#### 1.2 Iniciar servicios

```bash
# Iniciar Apache y MySQL desde el panel de control de XAMPP
# O desde terminal:
sudo /opt/lampp/lampp start  # Linux
C:\xampp\xampp-control.exe   # Windows
```

#### 1.3 Clonar/copiar el backend

```bash
# Copiar la carpeta del backend a htdocs
cp -r practica-login/ C:/xampp/htdocs/
```

#### 1.4 Crear la base de datos

1. Abrir phpMyAdmin: http://localhost/phpmyadmin
2. Crear base de datos: `validar` (charset `utf8mb4`, collation `utf8mb4_unicode_ci`)
3. Importar esquema:
   ```sql
   -- Ejecutar C:\xampp\htdocs\practica-login\database\banco_patito.sql
   -- Luego ejecutar C:\xampp\htdocs\practica-login\database\migracion_v2.sql
   ```

#### 1.5 Migrar contraseñas a bcrypt

```bash
# Visitar en el navegador:
http://localhost/practica-login/generar_hashes.php
```

#### 1.6 Configurar acceso desde red local (para celular físico)

**Windows:**

1. Obtener IP del PC:
   ```cmd
   ipconfig
   # Buscar IPv4 Address (ej: 192.168.1.10)
   ```

2. Editar `C:\xampp\apache\conf\extra\httpd-xampp.conf`:
   ```apache
   # Cambiar:
   <Directory "C:/xampp/htdocs">
       Require local
   # Por:
       Require all granted
   </Directory>
   ```

3. Reiniciar Apache desde el panel de control de XAMPP.

4. Probar desde el celular:
   ```
   http://192.168.1.10/practica-login/
   ```

---

### Paso 2: Configurar y Compilar la APK

#### 2.1 Clonar el proyecto Android

```bash
git clone https://github.com/TU_USUARIO/BancoPatitov1.git
cd BancoPatitov1
```

#### 2.2 Abrir en Android Studio

- File → Open → Seleccionar carpeta `BancoPatitov1`
- Esperar sincronización de Gradle

#### 2.3 Configurar la URL de la API

Editar `app/src/main/java/com/cbd/bancopatitov1/util/Constants.kt`:

```kotlin
object Constants {
    /**
     * Para EMULADOR:
     * const val BASE_URL = "http://10.0.2.2/practica-login/api/"
     * 
     * Para CELULAR FÍSICO (misma WiFi):
     * const val BASE_URL = "http://TU_IP_PC/practica-login/api/"
     * Ejemplo: http://192.168.1.10/practica-login/api/
     */
    const val BASE_URL = "http://192.168.1.10/practica-login/api/"
}
```

#### 2.4 Configurar cleartext traffic (solo para HTTP en desarrollo)

Si usas HTTP (no HTTPS), verifica que `AndroidManifest.xml` tenga:

```xml
<application
    android:usesCleartextTraffic="true"
    ...>
```

**Nota:** En producción, cambiar a HTTPS y poner `false`.

#### 2.5 Compilar e instalar

**Opción A: Emulador**

1. Crear AVD (Android Virtual Device) desde Android Studio:
   - Tools → Device Manager → Create Virtual Device
   - Seleccionar: Pixel 5, Android 11+
2. Run → Run 'app'

**Opción B: Celular físico**

1. Activar "Opciones de desarrollador" en el celular:
   - Configuración → Acerca del teléfono → Tocar "Número de compilación" 7 veces
2. Habilitar "Depuración USB"
3. Conectar celular al PC por USB
4. Run → Run 'app'

---

### Paso 3: Probar el Sistema

#### 3.1 Usuarios de prueba

| Usuario | Contraseña | Cuentas | Saldo inicial |
|---------|------------|---------|---------------|
| carlos | 123 | 1001234567 (ahorro), 1001234568 (corriente) | $50,000 |
| maria | 456 | 1002345678 (ahorro) | $30,000 |
| admin | 789 | Sin cuentas (solo panel web) | N/A |

#### 3.2 Flujo de prueba básico

1. Abrir la APK en el celular
2. Login con `carlos` / `123`
3. Aceptar o rechazar biometría
4. Ver dashboard con saldo total
5. Hacer una transferencia de $1,000 a cuenta `1002345678`
6. Verificar éxito en la app
7. Abrir página web: http://TU_IP/practica-login/dashboard.php
8. Login con `carlos` / `123`
9. Verificar que el saldo cambió en la web

---

## Estructura del Proyecto

### Proyecto Android (`BancoPatitov1/`)

```
app/src/main/java/com/cbd/bancopatitov1/
├── MainActivity.kt                      # Punto de entrada, seguridad preventiva
├── navigation/
│   └── NavGraph.kt                      # Rutas Compose
├── ui/
│   ├── login/                           # Login con rate limiting
│   ├── dashboard/                       # Dashboard principal (sync)
│   ├── transfer/                        # Transferencias
│   ├── deposit/                         # Depósitos
│   ├── withdraw/                        # Retiros
│   ├── history/                         # Historial de transacciones
│   ├── apartados/                       # Gestión de apartados
│   ├── airtime/                         # Compra de tiempo aire
│   ├── profile/                         # Cambio de contraseña
│   ├── cards/                           # Información de tarjetas
│   ├── security/                        # LockScreen, BlockedScreen
│   └── theme/                           # Colores, tipografía Material 3
├── data/
│   ├── api/
│   │   ├── ApiService.kt                # Contratos Retrofit
│   │   └── RetrofitClient.kt            # Configuración HTTP + JWT interceptor
│   ├── model/
│   │   └── Models.kt                    # DTOs JSON
│   └── repository/
│       └── BankRepository.kt            # Capa intermedia, manejo de errores
├── security/
│   ├── SessionManager.kt                # EncryptedSharedPreferences
│   ├── BiometricHelper.kt               # Wrapper de BiometricPrompt
│   ├── RootDetector.kt                  # Detección de root
│   └── SessionTimeoutObserver.kt        # LifecycleObserver para timeout
└── util/
    ├── Constants.kt                     # BASE_URL
    └── TransaccionUtil.kt               # Helpers de formato
```

### Backend PHP (`practica-login/`)

```
practica-login/
├── api/
│   ├── config.php                       # JWT secret, conexión MySQL, CORS
│   ├── login.php                        # POST: autenticación + JWT
│   ├── logout.php                       # POST: invalidar token (blacklist)
│   ├── sync.php                         # GET: dashboard completo
│   ├── transfer.php                     # POST: transferencia con transacción SQL
│   ├── deposit.php                      # POST: depósito
│   ├── withdraw.php                     # POST: retiro
│   ├── history.php                      # GET: historial paginado
│   ├── apartados.php                    # GET/POST: gestión apartados
│   ├── airtime.php                      # GET/POST: tiempo aire
│   ├── change_password.php              # POST: cambio de contraseña
│   ├── accounts.php                     # GET: lista de cuentas
│   └── balance.php                      # GET: saldo de cuenta específica
├── database/
│   ├── banco_patito.sql                 # Esquema inicial
│   └── migracion_v2.sql                 # Apartados, tiempo aire, seguridad
├── index.php                            # Página web: login
├── dashboard.php                        # Panel web: cuentas y movimientos
├── apartados.php                        # Gestión web de apartados
├── tiempo_aire.php                      # Recargas web
├── generar_hashes.php                   # Migración de contraseñas a bcrypt
└── README.md                            # Documentación de la API
```

---

## Operaciones Bancarias Implementadas

### 1. Login Seguro

- **Endpoint:** `POST /api/login.php`
- **Body:** `{"usuario": "carlos", "password": "123"}`
- **Response:** JWT + datos del usuario + cuentas
- **Seguridad:** Rate limiting (5 intentos/60s), bcrypt, contador local en APK

### 2. Consulta de Saldo (Sync)

- **Endpoint:** `GET /api/sync.php`
- **Headers:** `Authorization: Bearer {token}`
- **Response:** Cuentas, saldos, transacciones recientes, apartados, recargas
- **UI:** Dashboard con tarjetas de cuentas, saldo total, últimos movimientos

### 3. Transferencia

- **Endpoint:** `POST /api/transfer.php`
- **Body:** `{"id_cuenta_origen": 1, "cuenta_destino": "1002345678", "monto": 1000.00, "descripcion": "Pago"}`
- **Seguridad:** Transacción SQL + `FOR UPDATE` (evita doble gasto)
- **Response:** Nuevo saldo, ID de transacción

### 4. Depósito

- **Endpoint:** `POST /api/deposit.php`
- Similar a transferencia, pero el origen es el emisor

### 5. Retiro

- **Endpoint:** `POST /api/withdraw.php`
- **Body:** `{"id_cuenta": 1, "monto": 2000.00, "descripcion": "Retiro cajero"}`

### 6. Apartados

- **GET:** `GET /api/apartados.php?id_cuenta=1` → lista apartados activos
- **POST:** `POST /api/apartados.php` con `action`:
  - `crear`: Nuevo apartado con nombre, monto inicial, meta, fecha
  - `abonar`: Agregar dinero al apartado (resta del saldo disponible)
  - `retirar`: Devolver dinero al saldo disponible
  - `cerrar`: Eliminar apartado y devolver fondos

### 7. Tiempo Aire

- **GET:** `GET /api/airtime.php` → catálogo de operadores y montos
- **POST:** `POST /api/airtime.php` → comprar recarga
- **Operadores:** Telcel, AT&T, Movistar, Unefon, Virgin Mobile, Bait
- **Montos:** $20, $30, $50, $100, $150, $200, $300, $500

### 8. Historial

- **Endpoint:** `GET /api/history.php?id_cuenta=1&limit=50&offset=0`
- **Filtros opcionales:** `tipo` (deposito, retiro, transferencia, tiempo_aire, apartado)

### 9. Cambio de Contraseña

- **Endpoint:** `POST /api/change_password.php`
- **Body:** `{"password_actual": "123", "password_nuevo": "Nueva@2026", "password_confirmar": "Nueva@2026"}`
- **Seguridad:** Valida contraseña actual, actualiza con bcrypt

### 10. Logout Seguro

- **Endpoint:** `POST /api/logout.php`
- **Efecto:** Token agregado a blacklist, sesión local limpiada
- **Navegación:** Redirige al login

---

## API REST — Endpoints

### Respuesta Estándar

Todos los endpoints devuelven JSON con este formato:

```json
{
  "success": true,
  "message": "Operación exitosa",
  "data": { ... }
}
```

En caso de error:

```json
{
  "success": false,
  "message": "Descripción del error",
  "data": null
}
```

### Códigos HTTP

| Código | Significado | Cuándo se usa |
|--------|-------------|---------------|
| **200 OK** | Éxito | Login, operaciones exitosas |
| **400 Bad Request** | Datos inválidos | Saldo insuficiente, cuenta no existe |
| **401 Unauthorized** | Sin autenticación o token inválido | Sin Bearer token, token expirado/revocado |
| **404 Not Found** | Recurso no encontrado | Cuenta destino no existe |
| **429 Too Many Requests** | Rate limiting | Más de 5 intentos de login fallidos |
| **500 Internal Server Error** | Error del servidor | Excepción no manejada |

### Autenticación

Todos los endpoints **excepto `login.php`** requieren:

```
Authorization: Bearer {token_jwt}
```

El token:
- Se obtiene en el login
- Expira en **1 hora**
- Se invalida al hacer logout (blacklist)
- Se valida en cada request (firma HMAC-SHA256)

---

## Pruebas y Validación

### Pruebas Funcionales

- 10 operaciones obligatorias validadas (login, sync, transfer, deposit, withdraw, apartados, airtime, history, change password, logout)
- Capturas de pantalla de cada flujo exitoso y casos de error

### Pruebas de Seguridad

- **Root detection:** App bloqueada en dispositivos con Magisk
- **FLAG_SECURE:** Screenshots bloqueados (pantalla negra)
- **Biometría:** Re-autenticación funcional con huella
- **Timeout:** Sesión cerrada tras 6 min de inactividad
- **Rate limiting:** UI bloqueada tras 5 intentos fallidos

### Pruebas de Concurrencia

- 2 dispositivos ejecutando transferencias simultáneas desde la misma cuenta
- Resultado: solo una ejecutada o ambas con saldos correctos (sin negativos)
- Mecanismo: `FOR UPDATE` bloquea la fila hasta terminar la transacción

### Pruebas de Sincronización

- Operación en APK → verificación en web → verificación en phpMyAdmin
- Los tres componentes muestran datos consistentes (misma BD)

### Monitoreo con Wireshark

- **HTTP:** Tráfico en texto plano visible (JSON con credenciales, tokens, saldos)
- **HTTPS:** Tráfico cifrado (TLS handshake, Application Data encriptada)
- Filtros: `ip.addr == TU_IP && http`, `tcp.port == 443`

### Pruebas de API (Postman)

- Colección con 12 endpoints probados
- Casos de éxito (200 OK) y error (401, 400, 429)
- Validación de contratos JSON

---

## Documentación Técnica

El proyecto incluye documentación técnica completa en la carpeta `docs/memoria/`:

| Archivo | Contenido | Páginas |
|---------|-----------|---------|
| `00-parte-0-estructura-y-materiales.md` | Checklist de evidencias, inventario MASWE | 10 |
| `01-introduccion.md` | Introducción, objetivos, planteamiento del problema | 2–3 |
| `02-marco-teorico.md` | Conceptos técnicos (JWT, bcrypt, OWASP, etc.) | 5 |
| `03-arquitectura-diagramas.md` | Diagramas de arquitectura, red, UML, E-R | 12 |
| `04-desarrollo-tecnico.md` | Desarrollo paso a paso (código, decisiones, capturas) | 50+ |
| `05-seguridad-owasp-maswe.md` | 7 mitigaciones formato 5 puntos | 27 |
| `06-pruebas.md` | Pruebas funcionales, seguridad, concurrencia, Wireshark | 30+ |
| `08-conclusiones-referencias.md` | Conclusiones y referencias bibliográficas | 2 |

**Total:** ~140 páginas de documentación técnica.

---

## Configuración Adicional (Opcional)

### HTTPS en Producción

#### Configurar XAMPP con SSL

1. Habilitar módulo SSL en `httpd.conf`:
   ```apache
   LoadModule ssl_module modules/mod_ssl.so
   Include conf/extra/httpd-ssl.conf
   ```

2. Reiniciar Apache

3. Acceder a: `https://localhost/practica-login/`

#### Configurar Android para HTTPS

1. Cambiar `Constants.kt`:
   ```kotlin
   const val BASE_URL = "https://TU_IP/practica-login/api/"
   ```

2. Si usas certificado autofirmado, crear `res/xml/network_security_config.xml`:
   ```xml
   <?xml version="1.0" encoding="utf-8"?>
   <network-security-config>
       <base-config cleartextTrafficPermitted="false" />
       <debug-overrides>
           <trust-anchors>
               <certificates src="user" />
               <certificates src="system" />
           </trust-anchors>
       </debug-overrides>
   </network-security-config>
   ```

3. Agregar en `AndroidManifest.xml`:
   ```xml
   <application
       android:networkSecurityConfig="@xml/network_security_config"
       android:usesCleartextTraffic="false"
       ...>
   ```

4. Instalar certificado en el celular:
   - Exportar `C:\xampp\apache\conf\ssl.crt\server.crt`
   - Enviar al celular
   - Configuración → Seguridad → Instalar certificado

---

## Solución de Problemas Comunes

### Error: "No se puede conectar al servidor"

**Causa:** XAMPP no está activo o el celular no está en la misma red.

**Solución:**
1. Verificar que Apache esté corriendo (verde en XAMPP Control Panel)
2. Verificar IP del PC: `ipconfig` (Windows) o `ifconfig` (Linux)
3. Ping desde el celular: abrir navegador → `http://TU_IP/`
4. Verificar firewall de Windows (permitir Apache en red privada)

### Error: "Token expirado" en cada petición

**Causa:** El token no se está guardando correctamente o la fecha del servidor está mal configurada.

**Solución:**
1. Verificar que `SessionManager.saveToken()` se llama tras login exitoso
2. Verificar fecha/hora del servidor: `SELECT NOW();` en phpMyAdmin
3. Revisar logs de Logcat (Android Studio) para ver si el token se lee correctamente

### Error: "Saldo insuficiente" pero tengo saldo

**Causa:** Concurrencia o saldos en apartados.

**Solución:**
1. Verificar `saldo_disponible` vs `saldo` en el dashboard
2. Si hay apartados activos, el saldo disponible es menor que el saldo total
3. Consultar directamente la BD: `SELECT * FROM cuentas WHERE id_cuenta = 1;`

### La app se bloquea inmediatamente (BlockedScreen)

**Causa:** El dispositivo está rooteado o tiene Magisk instalado.

**Solución:**
1. Si es intencional (prueba de seguridad): documentar como evidencia de MASWE-0048
2. Si no es intencional: desinstalar Magisk o usar un dispositivo sin root
3. **Solo para desarrollo:** comentar temporalmente la línea en `MainActivity.kt`:
   ```kotlin
   // val isRooted = RootDetector.isDeviceRooted(applicationContext)
   val isRooted = false  // TEMPORALMENTE para desarrollo
   ```

### Error: "Usuario o contraseña incorrectos" aunque sean correctos

**Causa:** Las contraseñas en la BD están en texto plano (no se ejecutó `generar_hashes.php`).

**Solución:**
1. Abrir: `http://localhost/practica-login/generar_hashes.php`
2. Verificar en phpMyAdmin que la columna `password` ahora tiene hashes bcrypt (60 caracteres)

---

## Contribuciones

Este es un proyecto académico. No se aceptan contribuciones externas, pero puedes:

- Reportar bugs en la sección Issues
- Sugerir mejoras de seguridad
- Usar el código como referencia para tu propio proyecto (respetando la licencia)

---

## Licencia

Este proyecto fue desarrollado con fines académicos para la materia de **Seguridad en Aplicaciones Móviles**.

**Uso permitido:**
- Estudio y análisis del código
- Referencia para proyectos académicos similares
- Pruebas en entornos de laboratorio controlados

**Uso NO permitido:**
- Despliegue en producción sin auditoría de seguridad completa
- Manejo de fondos reales
- Uso comercial sin autorización

**Advertencia:** Este sistema fue diseñado para demostrar conceptos de seguridad en un entorno académico. Aunque implementa múltiples controles de OWASP MASWE, **no debe usarse en producción sin una auditoría de seguridad exhaustiva realizada por profesionales certificados**.

---

## Contacto

**Desarrollado por:** [Tu Nombre / Equipo]  
**Institución:** Tecnológico de Estudios Superiores de Jocotitlán  
**Materia:** Desarrollo Seguro de Aplicaciones Móviles  
**Fecha:** Mayo 2026  

**Profesor:** [Nombre del Profesor]

---

## Referencias

- OWASP Mobile Application Security: https://owasp.org/www-project-mobile-app-security/
- OWASP MASWE: https://mas.owasp.org/MASWE/
- OWASP MASVS: https://github.com/OWASP/owasp-masvs
- OWASP Mobile Security Testing Guide: https://mas.owasp.org/MASTG/
- Android Security Best Practices: https://developer.android.com/topic/security/best-practices
- JWT.io: https://jwt.io/
- Jetpack Compose Documentation: https://developer.android.com/jetpack/compose
- AndroidX Security Crypto: https://developer.android.com/reference/androidx/security/crypto/package-summary

---

**Última actualización:** Mayo 22, 2026
