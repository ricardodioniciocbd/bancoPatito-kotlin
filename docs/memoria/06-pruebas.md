# Parte 6 — Pruebas realizadas

> Esta sección documenta **todas las pruebas técnicas** ejecutadas para validar funcionalidad, seguridad, concurrencia y monitoreo de red del sistema Banco Patito. Incluye evidencias de la APK, página web, base de datos y análisis de tráfico con Wireshark.

---

## 6.1 Plan general de pruebas

| Tipo de prueba | Objetivo | Herramientas | Evidencias |
|----------------|----------|--------------|------------|
| **Funcional** | Validar las 10 operaciones obligatorias | APK + Postman | Capturas UI + JSON responses |
| **Seguridad** | Verificar controles OWASP MASWE | APK + MobSF (opcional) + código | Capturas root, biometría, FLAG_SECURE |
| **Concurrencia** | Probar operaciones simultáneas sin inconsistencias | 2 dispositivos/emuladores | Logs BD + saldos finales |
| **Sincronización** | Validar app ↔ web ↔ BD | APK + navegador + phpMyAdmin | Capturas antes/después |
| **Red (HTTP)** | Analizar tráfico sin cifrar (laboratorio) | Wireshark + filtros | Paquetes JSON visibles |
| **Red (HTTPS)** | Analizar tráfico cifrado (producción) | Wireshark + filtros TLS | Handshake, datos encriptados |
| **API** | Validar contratos JSON y códigos HTTP | Postman/curl | Colección de requests |

---

## 6.2 Pruebas funcionales — 10 operaciones obligatorias

### Checklist del encargo

| # | Operación | Pantalla APK | Endpoint API | Estado |
|---|-----------|--------------|--------------|--------|
| 1 | Inicio de sesión seguro | LoginScreen | `POST login.php` | ✅ |
| 2 | Consulta de saldo | DashboardScreen | `GET sync.php` | ✅ |
| 3 | Depósitos a otras cuentas | DepositScreen | `POST deposit.php` | ✅ |
| 4 | Retiros virtuales | WithdrawScreen | `POST withdraw.php` | ✅ |
| 5 | Transferencias entre usuarios | TransferScreen | `POST transfer.php` | ✅ |
| 6 | Apartados de dinero | ApartadosScreen | `GET/POST apartados.php` | ✅ |
| 7 | Compra de tiempo aire | AirtimeScreen | `GET/POST airtime.php` | ✅ |
| 8 | Historial de movimientos | HistoryScreen | `GET history.php` | ✅ |
| 9 | Cambio de contraseña | ChangePasswordScreen | `POST change_password.php` | ✅ |
| 10 | Cierre seguro de sesión | Dashboard (logout) | `POST logout.php` | ✅ |

---

### 6.2.1 Prueba 1 — Login seguro con rate limiting

**Objetivo:** Validar autenticación JWT + rate limiting en servidor + bloqueo local tras 5 intentos.

**Pasos:**

1. Abrir la APK en el celular.
2. Ingresar usuario/contraseña **incorrectos** 3 veces.
3. Observar el mensaje: "Intentos restantes: 2 de 5".
4. Fallar 2 veces más (total 5 intentos).
5. Verificar que la UI se bloquea 60 segundos con countdown.
6. Esperar el desbloqueo.
7. Ingresar credenciales **correctas** (usuario: `carlos`, password: `123`).
8. Aceptar o rechazar el prompt de biometría (primera vez).
9. Validar que se guarda el JWT en `EncryptedSharedPreferences` (no visible en UI, verificar con Logcat en debug).

**Resultado esperado:**

- Login exitoso devuelve JSON con `token`, `user`, `cuentas`.
- El token se guarda cifrado localmente.
- Navegación al `DashboardScreen`.

**Evidencias:**

| Evidencia | Tipo | Nombre archivo |
|-----------|------|----------------|
| Login con error (intento 3/5) | Captura APK | `pruebas/01-login-intento-3.png` |
| Login bloqueado (countdown 60s) | Captura APK | `pruebas/02-login-bloqueado.png` |
| Login exitoso → prompt biometría | Captura APK | `pruebas/03-login-exitoso-bio.png` |
| Response JSON del login (Postman) | Captura API | `pruebas/04-postman-login-response.png` |

---

### 📸 **ACCIÓN:** Captura de login bloqueado + response Postman

**Comando Postman/curl:**

```bash
curl -X POST http://172.20.10.3/practica-login/api/login.php \
  -H "Content-Type: application/json" \
  -d '{"usuario":"carlos","password":"123"}'
```

Guarda el `token` de la respuesta para las siguientes pruebas.

---

### 6.2.2 Prueba 2 — Consulta de saldo (sync)

**Objetivo:** Validar que `GET /api/sync.php` devuelve cuentas, saldos, transacciones recientes y apartados.

**Pasos:**

1. Tras login, el dashboard llama automáticamente `sync.php`.
2. Observar la tarjeta de **Saldo Total** (suma de todas las cuentas).
3. Observar tarjetas de cuentas individuales (tipo, número, saldo, disponible, apartado).
4. Observar últimas transacciones.

**Resultado esperado:**

- Respuesta JSON con:
  ```json
  {
    "success": true,
    "data": {
      "perfil": { "nombre_completo": "Carlos García López", "correo": "..." },
      "cuentas": [
        {
          "id_cuenta": 1,
          "numero_cuenta": "1001234567",
          "tipo_cuenta": "ahorro",
          "saldo": 50000.00,
          "saldo_disponible": 35000.00,
          "total_apartado": 15000.00,
          "ultimas_transacciones": [...]
        }
      ],
      "saldo_total": 50000.00,
      "apartados": [...],
      "ultimas_recargas": [...]
    }
  }
  ```

**Evidencias:**

| Evidencia | Tipo | Nombre archivo |
|-----------|------|----------------|
| Dashboard con datos (saldo total, cuentas, transacciones) | Captura APK | `pruebas/05-dashboard-sync.png` |
| Response JSON de sync.php (Postman con Bearer token) | Captura API | `pruebas/06-postman-sync.png` |

---

### 📸 **ACCIÓN:** Captura dashboard + Postman sync con Bearer token

**Comando Postman:**

```bash
curl http://172.20.10.3/practica-login/api/sync.php \
  -H "Authorization: Bearer {TU_TOKEN_JWT}"
```

---

### 6.2.3 Prueba 3 — Transferencia entre cuentas

**Objetivo:** Validar transferencia con validación de saldo + transacción SQL.

**Pasos:**

1. Desde el dashboard, seleccionar una cuenta y presionar **Transferir**.
2. Ingresar:
   - Cuenta destino: `1002345678` (cuenta de maría)
   - Monto: `1000.00`
   - Descripción: `Pago de renta`
3. Presionar **Transferir**.
4. Observar pantalla de éxito con:
   - Nuevo saldo de la cuenta origen
   - ID de transacción
   - Fecha y hora

**Resultado esperado:**

- Saldo origen disminuye en $1,000.
- Saldo destino aumenta en $1,000.
- Se registran 2 filas en la tabla `transacciones` (origen y destino).
- Response JSON:
  ```json
  {
    "success": true,
    "message": "Transferencia exitosa",
    "data": {
      "nuevo_saldo": 49000.00,
      "id_transaccion": 123,
      "fecha": "2026-05-21 11:15:30"
    }
  }
  ```

**Evidencias:**

| Evidencia | Tipo | Nombre archivo |
|-----------|------|----------------|
| Formulario de transferencia llenado | Captura APK | `pruebas/07-transfer-form.png` |
| Pantalla de éxito con nuevo saldo | Captura APK | `pruebas/08-transfer-exitosa.png` |
| phpMyAdmin: tabla `transacciones` con nueva fila | Captura BD | `pruebas/09-bd-transaccion.png` |
| phpMyAdmin: saldo actualizado en tabla `cuentas` | Captura BD | `pruebas/10-bd-saldo-actualizado.png` |

---

### 📸 **ACCIÓN:** Captura transfer exitosa + BD actualizada

---

### 6.2.4 Prueba 4 — Depósito a otra cuenta

**Objetivo:** Validar depósito con incremento de saldo destino.

**Pasos:**

1. Desde el dashboard, presionar **Depositar**.
2. Ingresar cuenta destino, monto $500, descripción "Apoyo".
3. Confirmar.
4. Verificar saldo de cuenta destino (en dashboard de maría o en phpMyAdmin).

**Resultado esperado:**

- Saldo origen disminuye $500.
- Saldo destino aumenta $500.

**Evidencias:**

| Evidencia | Tipo | Nombre archivo |
|-----------|------|----------------|
| Depósito exitoso | Captura APK | `pruebas/11-deposito-exitoso.png` |

---

### 6.2.5 Prueba 5 — Retiro virtual

**Pasos:**

1. Presionar **Retirar**.
2. Ingresar monto $2,000.
3. Confirmar.
4. Verificar nuevo saldo.

**Evidencias:**

| Evidencia | Tipo | Nombre archivo |
|-----------|------|----------------|
| Retiro exitoso | Captura APK | `pruebas/12-retiro-exitoso.png` |

---

### 6.2.6 Prueba 6 — Apartados (crear, abonar, retirar, cerrar)

**Objetivo:** Validar gestión completa de apartados.

**Pasos — Crear apartado:**

1. Ir a **Apartados** desde el dashboard.
2. Presionar botón **Crear nuevo apartado**.
3. Llenar:
   - Nombre: `Vacaciones 2027`
   - Monto inicial: `5000`
   - Monto meta: `20000`
   - Fecha meta: `2027-06-01`
4. Confirmar.
5. Verificar que aparece en la lista con barra de progreso (25%).

**Pasos — Abonar:**

1. Seleccionar el apartado creado.
2. Presionar **Abonar**.
3. Ingresar monto: `3000`.
4. Confirmar.
5. Verificar que:
   - Monto del apartado aumenta a $8,000.
   - Saldo disponible de la cuenta disminuye $3,000.
   - Barra de progreso actualiza (40%).

**Pasos — Retirar:**

1. Presionar **Retirar** del apartado.
2. Ingresar monto: `2000`.
3. Confirmar.
4. Verificar que:
   - Monto del apartado disminuye a $6,000.
   - Saldo disponible aumenta $2,000.

**Pasos — Cerrar:**

1. Presionar **Cerrar apartado**.
2. Confirmar en el diálogo.
3. Verificar que:
   - El apartado desaparece de la lista (estado = `cerrado` en BD).
   - El monto restante ($6,000) regresa al saldo disponible.

**Evidencias:**

| Evidencia | Tipo | Nombre archivo |
|-----------|------|----------------|
| Lista de apartados (mínimo 2) | Captura APK | `pruebas/13-apartados-lista.png` |
| Dialog crear apartado | Captura APK | `pruebas/14-apartados-crear.png` |
| Abonar exitoso | Captura APK | `pruebas/15-apartados-abonar.png` |
| BD: tabla `apartados` con registros | Captura BD | `pruebas/16-bd-apartados.png` |

---

### 6.2.7 Prueba 7 — Tiempo aire

**Pasos:**

1. Ir a **Tiempo Aire**.
2. Seleccionar operador: `Telcel`.
3. Ingresar teléfono: `5551234567`.
4. Seleccionar monto: `$100`.
5. Confirmar.
6. Verificar:
   - Pantalla de éxito con referencia de compra.
   - Nuevo saldo disminuido $100.
   - Nueva fila en tabla `recargas_tiempo_aire`.

**Evidencias:**

| Evidencia | Tipo | Nombre archivo |
|-----------|------|----------------|
| Formulario tiempo aire | Captura APK | `pruebas/17-airtime-form.png` |
| Compra exitosa con referencia | Captura APK | `pruebas/18-airtime-exitosa.png` |

---

### 6.2.8 Prueba 8 — Historial de movimientos

**Pasos:**

1. Ir a **Historial** de una cuenta.
2. Observar lista de transacciones paginada (últimas 50).
3. Verificar que cada ítem muestra:
   - Tipo (icono: ↓ depósito, ↑ retiro, ⇄ transferencia, 📱 tiempo aire, 🏦 apartado).
   - Descripción.
   - Fecha.
   - Monto con signo +/- y color verde/rojo.

**Evidencias:**

| Evidencia | Tipo | Nombre archivo |
|-----------|------|----------------|
| Historial con varios tipos de transacciones | Captura APK | `pruebas/19-historial.png` |

---

### 6.2.9 Prueba 9 — Cambio de contraseña

**Pasos:**

1. Ir a menú → **Cambiar contraseña**.
2. Ingresar:
   - Contraseña actual: `123`
   - Nueva contraseña: `NuevaSegura@2026`
   - Confirmar nueva: `NuevaSegura@2026`
3. Confirmar.
4. Verificar mensaje de éxito.
5. Hacer logout y volver a entrar con la nueva contraseña.

**Evidencias:**

| Evidencia | Tipo | Nombre archivo |
|-----------|------|----------------|
| Formulario cambio contraseña | Captura APK | `pruebas/20-change-password.png` |
| Éxito | Captura APK | `pruebas/21-change-password-exitosa.png` |

---

### 6.2.10 Prueba 10 — Logout seguro

**Pasos:**

1. Desde el dashboard, abrir menú → **Cerrar sesión**.
2. Confirmar.
3. Verificar:
   - Llamada a `POST /api/logout.php` (invalida JWT en blacklist).
   - `SessionManager.clear()` borra token local.
   - Navegación al `LoginScreen`.
4. Intentar volver atrás (botón back) → debe quedarse en login.
5. Abrir phpMyAdmin → tabla `tokens_blacklist` → verificar nueva fila con hash del token.

**Evidencias:**

| Evidencia | Tipo | Nombre archivo |
|-----------|------|----------------|
| Menú con opción "Cerrar sesión" | Captura APK | `pruebas/22-logout-menu.png` |
| Login tras logout | Captura APK | `pruebas/23-logout-login.png` |
| BD: tabla `tokens_blacklist` con token invalidado | Captura BD | `pruebas/24-bd-blacklist.png` |

---

## 6.3 Pruebas de seguridad móvil (OWASP MASWE)

### 6.3.1 Detección de root (MASWE-0048)

**Objetivo:** Validar que la app se bloquea en dispositivos rooteados.

**Pasos:**

1. Instalar la APK en un dispositivo **con root** (o emulador con Magisk).
2. Abrir la app.
3. Observar `BlockedScreen` con mensaje:
   - "⛔ Dispositivo no soportado"
   - "Esta aplicación no puede ejecutarse en dispositivos rooteados por razones de seguridad."
   - Código: "OWASP MASWE-0048"

**Resultado esperado:**

- La app **no** permite acceder a ninguna pantalla de negocio.
- `RootDetector.isDeviceRooted()` devuelve `true`.

**Evidencias:**

| Evidencia | Tipo | Nombre archivo |
|-----------|------|----------------|
| BlockedScreen en dispositivo rooteado | Captura APK | `pruebas/25-blocked-root.png` |
| Código de `RootDetector.kt` | Captura código | `evidencias/codigo/05-RootDetector.png` |

**Nota:** Si no tienes dispositivo rooteado, documenta que la comprobación existe en el código (líneas 20–50 de `RootDetector.kt`).

---

### 6.3.2 FLAG_SECURE — Bloqueo de screenshots (MASWE-0049)

**Objetivo:** Validar que no se pueden tomar capturas de pantalla ni grabar la app.

**Pasos:**

1. Abrir la app en el celular (con sesión activa).
2. Intentar tomar screenshot (botón power + volumen abajo).
3. Observar mensaje del sistema:
   - Android 10+: "No se puede tomar captura de pantalla por restricción de la app"
   - O pantalla negra en la galería.

**Resultado esperado:**

- La captura falla o muestra una pantalla negra.
- Código en `MainActivity.kt` línea 52:
  ```kotlin
  window.setFlags(
      WindowManager.LayoutParams.FLAG_SECURE,
      WindowManager.LayoutParams.FLAG_SECURE
  )
  ```

**Evidencias:**

| Evidencia | Tipo | Nombre archivo |
|-----------|------|----------------|
| Código de MainActivity con FLAG_SECURE | Captura código | `evidencias/codigo/02-MainActivity.png` |
| Screenshot fallido o pantalla negra | Foto externa o nota | `pruebas/26-flag-secure-nota.txt` |

**Nota alternativa:** Toma una foto con otro celular a la pantalla del dashboard mostrando que la captura normal desde dentro de la app no funciona.

---

### 6.3.3 Autenticación biométrica (MASWE-0024)

**Objetivo:** Validar re-autenticación con huella tras cerrar y reabrir la app.

**Pasos:**

1. Hacer login y **activar** la opción de biometría.
2. Cerrar la app (no logout, solo minimizar).
3. Abrir la app nuevamente.
4. Observar `LockScreen` con prompt biométrico del sistema.
5. Colocar huella (o simular en emulador).
6. Verificar que se desbloquea el dashboard.

**Resultado esperado:**

- Aunque el JWT esté vigente, el usuario debe re-autenticarse biométricamente.
- Si falla 3 veces, la app cierra sesión.

**Evidencias:**

| Evidencia | Tipo | Nombre archivo |
|-----------|------|----------------|
| LockScreen con prompt biométrico | Captura APK | `pruebas/27-lock-biometric.png` |
| Código de `BiometricHelper.kt` | Captura código | `evidencias/codigo/04-BiometricHelper.png` |

---

### 6.3.4 Timeout de sesión (5 minutos de inactividad)

**Objetivo:** Validar que la sesión se cierra tras 5 min en background.

**Pasos:**

1. Abrir la app, hacer login, llegar al dashboard.
2. Minimizar la app (home).
3. Esperar **6 minutos** sin abrir la app.
4. Volver a abrir la app.
5. Observar que redirige automáticamente al `LoginScreen`.

**Resultado esperado:**

- `SessionTimeoutObserver` detecta inactividad.
- `SessionManager.clear()` borra el token.
- Mensaje opcional: "Sesión expirada por inactividad".

**Evidencias:**

| Evidencia | Tipo | Nombre archivo |
|-----------|------|----------------|
| Login tras timeout (con timestamp o reloj visible) | Captura APK | `pruebas/28-timeout-login.png` |
| Código de `SessionTimeoutObserver.kt` | Captura código | `evidencias/codigo/06-SessionTimeoutObserver.png` |

---

### 6.3.5 Token expirado (401) — Logout automático

**Objetivo:** Validar que si el servidor responde 401, la app limpia la sesión.

**Pasos:**

1. Login exitoso.
2. Esperar **1 hora** (expiración del JWT en servidor) o modificar manualmente el token en `SessionManager` (requiere debug).
3. Intentar hacer una operación (transferencia, sync, etc.).
4. Observar que la app redirige al login con mensaje "Sesión expirada".

**Resultado esperado:**

- `BankRepository` detecta `HttpException` con código 401.
- Llama `sessionManager.clear()`.
- ViewModel actualiza estado `navigateToLogin = true`.

**Evidencias:**

| Evidencia | Tipo | Nombre archivo |
|-----------|------|----------------|
| Código de `BankRepository.kt` (manejo 401) | Captura código | `evidencias/codigo/12-BankRepository.png` |
| Logcat mostrando error 401 + clear session | Captura Logcat | `pruebas/29-logcat-401.png` |

---

## 6.4 Prueba de concurrencia — Transacciones simultáneas

**Objetivo:** Validar que el sistema maneja correctamente **dos operaciones simultáneas** sobre la misma cuenta sin generar saldo inconsistente ni duplicados.

### Escenario: Doble transferencia desde la misma cuenta

**Requisitos:**

- 2 dispositivos Android (o 1 emulador + 1 celular).
- Ambos con sesión del mismo usuario (carlos).
- Saldo inicial de cuenta: $10,000.

**Pasos:**

1. **Dispositivo A:** Abrir transferencia, ingresar cuenta destino, monto $3,000.
2. **Dispositivo B:** Abrir transferencia, ingresar cuenta destino (otra), monto $4,000.
3. **Sincronizar:** Presionar **Transferir** en ambos dispositivos **al mismo tiempo** (diferencia <2 segundos).
4. Observar respuestas:
   - Una transferencia exitosa.
   - La otra puede ser exitosa si el saldo alcanza, o error "Saldo insuficiente" si la primera se ejecutó primero.
5. Verificar en phpMyAdmin:
   - Saldo final de la cuenta = `10000 - 3000 - 4000 = 3000` (si ambas pasaron).
   - O saldo = `10000 - 3000 = 7000` (si solo pasó una).
   - **No debe quedar saldo negativo ni duplicados.**

**Mecanismo de protección (backend):**

```php
// transfer.php
$conn->begin_transaction();

// Bloquear fila de cuenta origen (evita condición de carrera)
$stmt = $conn->prepare("SELECT saldo FROM cuentas WHERE id_cuenta = ? FOR UPDATE");
$stmt->bind_param("i", $id_cuenta_origen);
$stmt->execute();
$result = $stmt->get_result()->fetch_assoc();

if ($result['saldo'] < $monto) {
    throw new Exception('Saldo insuficiente');
}

// Actualizar saldos...
$conn->commit();
```

**Clave:** `FOR UPDATE` bloquea la fila hasta que termine la transacción; la segunda petición **espera** hasta que la primera libere el bloqueo.

**Evidencias:**

| Evidencia | Tipo | Nombre archivo |
|-----------|------|----------------|
| Dispositivo A: transferencia exitosa | Captura APK | `pruebas/30-concurrencia-A-exitosa.png` |
| Dispositivo B: error "Saldo insuficiente" | Captura APK | `pruebas/31-concurrencia-B-error.png` |
| phpMyAdmin: saldo final correcto (sin negativos) | Captura BD | `pruebas/32-bd-concurrencia-saldo.png` |
| phpMyAdmin: 1 o 2 transacciones registradas (no duplicadas) | Captura BD | `pruebas/33-bd-concurrencia-transacciones.png` |
| Código de `transfer.php` con `FOR UPDATE` | Captura código | `evidencias/codigo/30-transfer-php.png` |

---

### 📸 **ACCIÓN:** Prueba de concurrencia con 2 dispositivos

**Alternativa (si solo tienes 1 dispositivo):**

1. Usar **Postman** para enviar 2 peticiones POST `transfer.php` simultáneas (con mismo token).
2. Verificar que el servidor las serializa correctamente.

---

## 6.5 Prueba de sincronización — App ↔ Web ↔ BD

**Objetivo:** Validar que una operación hecha en la APK **se refleja** en la página web y viceversa.

### 6.5.1 Sincronización: APK → Web → BD

**Pasos:**

1. Abrir página web `http://172.20.10.3/practica-login/dashboard.php` (login con carlos).
2. Tomar captura del **saldo inicial** (ej. $10,000).
3. En la **APK**, hacer una transferencia de $2,000.
4. Verificar éxito en la app.
5. **Recargar** la página web (F5).
6. Observar que el saldo ahora es $8,000.
7. Abrir **phpMyAdmin** → tabla `cuentas` → verificar `saldo = 8000.00`.
8. Abrir tabla `transacciones` → verificar nueva fila con tipo `transferencia`.

**Evidencias:**

| Evidencia | Tipo | Nombre archivo |
|-----------|------|----------------|
| Web: saldo ANTES de la operación ($10,000) | Captura web | `pruebas/34-web-antes.png` |
| APK: transferencia exitosa | Captura APK | `pruebas/35-apk-transfer.png` |
| Web: saldo DESPUÉS ($8,000) | Captura web | `pruebas/36-web-despues.png` |
| BD: tabla `cuentas` con saldo actualizado | Captura BD | `pruebas/37-bd-saldo-actualizado.png` |
| BD: tabla `transacciones` con nueva fila | Captura BD | `pruebas/38-bd-transaccion-nueva.png` |

---

### 6.5.2 Sincronización: Web → APK → BD

**Pasos (opcional, si la web permite operaciones):**

1. Desde la página web, hacer un **depósito o retiro**.
2. Verificar en phpMyAdmin que el saldo cambió.
3. En la APK, **hacer pull-to-refresh** o volver al dashboard.
4. Observar que el saldo en la app se actualizó.

**Evidencias:**

| Evidencia | Tipo | Nombre archivo |
|-----------|------|----------------|
| Web: operación exitosa | Captura web | `pruebas/39-web-operacion.png` |
| APK: dashboard actualizado tras sync | Captura APK | `pruebas/40-apk-sync-actualizado.png` |

---

## 6.6 Monitoreo de red con Wireshark

**Objetivo:** Capturar y analizar el tráfico de red entre la APK y el servidor en **HTTP (sin cifrar)** y **HTTPS (cifrado)** para demostrar la diferencia de seguridad.

### 6.6.1 Preparación de Wireshark

**Instalación:**

- Descargar Wireshark desde https://www.wireshark.org/
- Instalar en la PC donde está XAMPP.

**Configuración:**

1. Abrir Wireshark.
2. Seleccionar interfaz de red:
   - Si el celular está en la misma WiFi que la PC: seleccionar **Wi-Fi** o **WLAN**.
   - Si usas emulador: seleccionar **Loopback (127.0.0.1)** o interfaz ethernet.
3. Iniciar captura (botón azul de aleta de tiburón).

---

### 6.6.2 Filtros útiles de Wireshark

| Filtro | Qué muestra | Uso |
|--------|-------------|-----|
| `ip.addr == 172.20.10.3` | Todo el tráfico hacia/desde el servidor | General |
| `http` | Solo paquetes HTTP (sin cifrar) | Análisis HTTP |
| `http.request.method == POST` | Solo peticiones POST | Login, transfer, etc. |
| `http.response` | Respuestas del servidor | Ver JSON responses |
| `tls` o `ssl` | Solo tráfico HTTPS | Análisis HTTPS |
| `tcp.port == 80` | Puerto HTTP | HTTP |
| `tcp.port == 443` | Puerto HTTPS | HTTPS |

---

### 6.6.3 Captura HTTP (laboratorio) — Tráfico sin cifrar

**Configuración APK para HTTP:**

```kotlin
// util/Constants.kt
const val BASE_URL = "http://172.20.10.3/practica-login/api/"

// AndroidManifest.xml
android:usesCleartextTraffic="true"
```

**Pasos:**

1. Compilar y ejecutar la APK con `BASE_URL` en HTTP.
2. Iniciar captura en Wireshark (filtro: `ip.addr == 172.20.10.3 && http`).
3. Hacer **login** en la APK (usuario `carlos`, password `123`).
4. Detener captura.
5. Buscar paquete `POST /practica-login/api/login.php HTTP/1.1`.
6. **Click derecho → Follow → HTTP Stream** (o TCP Stream).
7. Observar:
   - **Request body (JSON):**
     ```json
     {"usuario":"carlos","password":"123"}
     ```
   - **Response body (JSON):**
     ```json
     {
       "success": true,
       "data": {
         "token": "eyJ0eXAiOiJKV1QiLCJhbGc...",
         "user": {...},
         "cuentas": [...]
       }
     }
     ```
   - **Todos los datos están en texto plano**, incluidos usuario, contraseña (en el body JSON) y el token JWT.

**Riesgos observados:**

| Dato sensible | Visible en HTTP | Riesgo |
|---------------|-----------------|--------|
| Usuario + contraseña | Sí (body JSON) | Un atacante en la misma WiFi puede capturar credenciales con Wireshark |
| Token JWT | Sí (response JSON y headers subsecuentes) | Token puede ser robado y reutilizado hasta expirar (1 hora) |
| Saldos, cuentas | Sí (sync.php response) | Filtración de información financiera |
| Monto de transferencia | Sí (transfer.php body) | El atacante sabe cuánto transfirió el usuario y a quién |

**Evidencias HTTP:**

| Evidencia | Tipo | Nombre archivo |
|-----------|------|----------------|
| Wireshark: lista de paquetes HTTP capturados | Captura Wireshark | `pruebas/41-wireshark-http-paquetes.png` |
| HTTP Stream: POST login con body JSON visible | Captura Wireshark | `pruebas/42-wireshark-http-login-body.png` |
| HTTP Stream: response con token JWT visible | Captura Wireshark | `pruebas/43-wireshark-http-jwt-visible.png` |
| HTTP Stream: sync.php con saldos en texto plano | Captura Wireshark | `pruebas/44-wireshark-http-sync-saldos.png` |
| Paquete POST transfer con monto visible | Captura Wireshark | `pruebas/45-wireshark-http-transfer.png` |

---

### 📸 **ACCIÓN:** Captura de Wireshark con HTTP

**Pasos detallados:**

1. Wireshark corriendo con filtro `http`.
2. APK: hacer login.
3. Wireshark: Find Packet (Ctrl+F) → String → buscar `"usuario"` → encontrar paquete POST login.php.
4. Click derecho → Follow → HTTP Stream.
5. Captura pantalla completa del stream mostrando JSON legible.
6. Repetir para sync.php y transfer.php.

---

### 6.6.4 Captura HTTPS (producción) — Tráfico cifrado

**Configuración APK para HTTPS:**

```kotlin
// util/Constants.kt
const val BASE_URL = "https://172.20.10.3/practica-login/api/"

// AndroidManifest.xml
android:usesCleartextTraffic="false"  // o quitar el atributo
```

**Configuración XAMPP para HTTPS:**

1. Habilitar SSL en Apache (módulo `ssl_module` en `httpd.conf`).
2. Configurar certificado (por defecto XAMPP trae uno autofirmado).
3. Reiniciar Apache.
4. Verificar que `https://172.20.10.3/practica-login/` carga en el navegador (aceptar certificado autofirmado).

**Configuración Android (certificado autofirmado):**

Crear archivo `res/xml/network_security_config.xml`:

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

Y en `AndroidManifest.xml`:

```xml
<application
    android:networkSecurityConfig="@xml/network_security_config"
    ...
```

**Pasos:**

1. Compilar APK con HTTPS.
2. Instalar certificado autofirmado en el celular:
   - Exportar certificado de XAMPP (`C:\xampp\apache\conf\ssl.crt\server.crt`).
   - Enviar al celular por correo/USB.
   - Configuración → Seguridad → Instalar certificado → CA certificate.
3. Iniciar captura Wireshark (filtro: `ip.addr == 172.20.10.3 && tls`).
4. Hacer login en la APK.
5. Detener captura.
6. Buscar paquete **TLS Handshake** (Client Hello, Server Hello, Certificate).
7. Buscar paquete **Application Data** (tráfico cifrado).
8. Intentar Follow → TLS Stream → observar que los datos están **encriptados** (caracteres ilegibles).

**Diferencias HTTPS vs HTTP:**

| Aspecto | HTTP | HTTPS |
|---------|------|-------|
| **Handshake** | No existe | TLS Handshake (intercambio de claves, certificado) visible |
| **Body JSON** | Texto plano | Cifrado (Application Data) |
| **Contraseña** | Visible | Cifrada |
| **Token JWT** | Visible | Cifrado |
| **Saldos** | Visibles | Cifrados |
| **Riesgo MITM** | Alto (atacante puede leer y modificar) | Bajo (atacante solo ve tráfico cifrado) |

**Evidencias HTTPS:**

| Evidencia | Tipo | Nombre archivo |
|-----------|------|----------------|
| Wireshark: lista de paquetes TLS capturados | Captura Wireshark | `pruebas/46-wireshark-https-paquetes.png` |
| TLS Handshake: Client Hello + Server Hello | Captura Wireshark | `pruebas/47-wireshark-https-handshake.png` |
| Certificado del servidor (Subject, Issuer) | Captura Wireshark | `pruebas/48-wireshark-https-certificate.png` |
| Application Data (tráfico cifrado, ilegible) | Captura Wireshark | `pruebas/49-wireshark-https-encrypted.png` |
| TLS Stream mostrando datos cifrados | Captura Wireshark | `pruebas/50-wireshark-https-stream-encrypted.png` |

---

### 📸 **ACCIÓN:** Captura de Wireshark con HTTPS

**Pasos detallados:**

1. Wireshark corriendo con filtro `tls`.
2. APK: hacer login.
3. Wireshark: buscar paquete "Client Hello".
4. Expandir: TLSv1.2 → Handshake Protocol → captura pantalla.
5. Buscar "Application Data" → Follow → TLS Stream → captura pantalla mostrando caracteres ilegibles.

---

### 6.6.5 Análisis comparativo HTTP vs HTTPS

**Tabla resumen para el PDF:**

| Protocolo | Puerto | Cifrado | Contraseña visible | JWT visible | Saldos visibles | Protección MITM | Recomendación |
|-----------|--------|---------|-------------------|-------------|-----------------|-----------------|---------------|
| **HTTP** | 80 | No | ✅ Sí | ✅ Sí | ✅ Sí | ❌ No | Solo laboratorio controlado |
| **HTTPS** | 443 | TLS 1.2/1.3 | ❌ No | ❌ No | ❌ No | ✅ Sí | **Producción obligatorio** |

**Explicación en el PDF:**

> En el entorno de laboratorio, se utilizó HTTP (`usesCleartextTraffic="true"`) para facilitar la depuración y el análisis con Wireshark. Como se observa en las capturas 41–45, todo el tráfico JSON (credenciales, tokens, saldos) viaja **en texto plano**, lo que representa un riesgo alto de ataque MITM en una red WiFi pública.
>
> En un entorno de **producción**, la aplicación **debe** usar HTTPS con un certificado válido (no autofirmado). El protocolo TLS cifra todo el tráfico; como se observa en las capturas 46–50, solo el handshake TLS es visible (intercambio de claves y certificado del servidor), pero el contenido de las peticiones y respuestas queda **completamente cifrado** (Application Data).
>
> **Mitigación adicional recomendada:** SSL Pinning (anclar el certificado del servidor en la APK) para evitar ataques MITM con certificados falsos instalados en el dispositivo.

---

## 6.7 Pruebas de API con Postman

**Objetivo:** Validar contratos JSON y códigos HTTP de todos los endpoints.

### 6.7.1 Colección Postman — Endpoints probados

| # | Endpoint | Método | Header | Body | Código esperado | Validación |
|---|----------|--------|--------|------|-----------------|------------|
| 1 | `login.php` | POST | — | `{"usuario":"carlos","password":"123"}` | 200 OK | `success: true`, token presente |
| 2 | `sync.php` | GET | `Authorization: Bearer {token}` | — | 200 OK | `data.cuentas` array no vacío |
| 3 | `transfer.php` | POST | Bearer | `{"id_cuenta_origen":1,"cuenta_destino":"1002345678","monto":1000}` | 200 OK | `data.nuevo_saldo` numérico |
| 4 | `deposit.php` | POST | Bearer | `{...}` | 200 OK | `success: true` |
| 5 | `withdraw.php` | POST | Bearer | `{...}` | 200 OK | `success: true` |
| 6 | `history.php` | GET | Bearer | Query: `id_cuenta=1` | 200 OK | Array de transacciones |
| 7 | `apartados.php` | GET | Bearer | Query: `id_cuenta=1` | 200 OK | Array de apartados |
| 8 | `apartados.php` | POST | Bearer | `{"action":"crear",...}` | 200 OK | `success: true` |
| 9 | `airtime.php` | GET | Bearer | — | 200 OK | Catálogo de operadores |
| 10 | `airtime.php` | POST | Bearer | `{...}` | 200 OK | `data.referencia` presente |
| 11 | `change_password.php` | POST | Bearer | `{...}` | 200 OK | `success: true` |
| 12 | `logout.php` | POST | Bearer | — | 200 OK | Token invalidado |

### Casos de error (validar respuestas)

| Caso | Endpoint | Input | Código esperado | Mensaje esperado |
|------|----------|-------|-----------------|------------------|
| Credenciales inválidas | `login.php` | `{"usuario":"xxx","password":"xxx"}` | 401 Unauthorized | "Credenciales inválidas" |
| Token expirado | `sync.php` | Header con token viejo | 401 Unauthorized | "Token expirado" |
| Sin token | `sync.php` | Sin header Authorization | 401 Unauthorized | "Token no proporcionado" |
| Saldo insuficiente | `transfer.php` | Monto > saldo | 400 Bad Request | "Saldo insuficiente" |
| Cuenta destino no existe | `transfer.php` | Cuenta inexistente | 404 Not Found | "Cuenta destino no encontrada" |
| Rate limiting | `login.php` (6 intentos) | Fallar 6 veces | 429 Too Many Requests | "Demasiados intentos" |

**Evidencias Postman:**

| Evidencia | Tipo | Nombre archivo |
|-----------|------|----------------|
| Colección Postman con 12 endpoints | Captura Postman | `pruebas/51-postman-coleccion.png` |
| Login exitoso (200 OK + token) | Captura Postman | `pruebas/52-postman-login-ok.png` |
| Login fallido (401 Unauthorized) | Captura Postman | `pruebas/53-postman-login-401.png` |
| Sync con Bearer token (200 OK) | Captura Postman | `pruebas/54-postman-sync.png` |
| Transfer exitosa (200 OK + nuevo saldo) | Captura Postman | `pruebas/55-postman-transfer.png` |
| Transfer con saldo insuficiente (400) | Captura Postman | `pruebas/56-postman-transfer-error.png` |

---

### 📸 **ACCIÓN:** Exportar colección Postman

**Pasos:**

1. Crear colección "Banco Patito API" en Postman.
2. Agregar los 12 requests con variables `{{base_url}}` y `{{token}}`.
3. Ejecutar todos (Runner).
4. Capturar pantalla de resultados.
5. Exportar colección como JSON: File → Export → `BancoPatito.postman_collection.json`.
6. Adjuntar JSON al proyecto: `docs/postman/BancoPatito.postman_collection.json`.

---

## 6.8 Pruebas de interfaz gráfica (UI/UX)

**Objetivo:** Validar que la APK es **clara, funcional y profesional** según el encargo.

### Checklist de diseño

| Criterio | Cumplimiento | Evidencia |
|----------|--------------|-----------|
| Logo bancario (patito) | ✅ Sí | Captura login + dashboard |
| Colores profesionales (azul bancario) | ✅ Sí | Capturas de todas las pantallas |
| Gradientes modernos | ✅ Sí | Login, dashboard |
| Material Design 3 | ✅ Sí | Botones, cards, elevación |
| Iconos claros (Material Icons) | ✅ Sí | Transferir, depositar, etc. |
| Feedback visual (loading, éxito, error) | ✅ Sí | CircularProgressIndicator, colores |
| Tipografía legible | ✅ Sí | Roboto, tamaños jerárquicos |
| Navegación intuitiva | ✅ Sí | Dashboard → operaciones → back |
| Sin errores de UI (overlaps, textos cortados) | ✅ Sí | Validado en múltiples pantallas |

**Evidencias:**

- Las 24+ capturas de UI en `evidencias/apk/` sirven como prueba de diseño.

---

## 6.9 Resumen de evidencias por categoría

| Categoría | Cantidad de capturas | Carpeta destino |
|-----------|----------------------|-----------------|
| **Código** | 31 capturas | `evidencias/codigo/` |
| **UI APK** | 28+ capturas | `evidencias/apk/` o `pruebas/` |
| **Web** | 4 capturas | `evidencias/web/` o `pruebas/` |
| **BD (phpMyAdmin)** | 6 capturas | `evidencias/base-datos/` o `pruebas/` |
| **Wireshark HTTP** | 5 capturas | `pruebas/` |
| **Wireshark HTTPS** | 5 capturas | `pruebas/` |
| **Postman** | 6 capturas | `pruebas/` |
| **Total estimado** | **85+ capturas** | — |

---

## 6.10 Tabla resumen de pruebas vs rúbricas

| Rúbrica | Prueba realizada | Evidencia clave |
|---------|------------------|-----------------|
| 1. Funcionamiento general APK | 10 operaciones obligatorias | Capturas 01–23 |
| 2. Integración APK–Web–BD | Sincronización app ↔ web | Capturas 34–40 |
| 3. Implementación OWASP MASWE | Root, FLAG_SECURE, biometría, timeout, 401 | Capturas 25–29 + código |
| 4. Seguridad autenticación/sesiones | JWT, logout, rate limiting, blacklist | Capturas 01–04, 22–24, código |
| 5. Cifrado y protección de datos | EncryptedSharedPreferences, bcrypt | Código SessionManager, config.php |
| 6. Monitoreo Wireshark | HTTP vs HTTPS con análisis detallado | Capturas 41–50 |
| 7. Funcionamiento concurrente | Transacciones simultáneas sin inconsistencias | Capturas 30–33 |
| 8. Diseño e interfaz gráfica | UI clara, profesional, Material 3 | Todas las capturas APK |
| 9. Funcionamiento APIs | 12 endpoints validados con Postman | Capturas 51–56 |
| 10. Documentación técnica | (Partes 1–8 del PDF) | Este documento |
| 13. Evidencias prácticas | 85+ capturas organizadas | Carpetas `evidencias/`, `pruebas/` |
| 15. Detección y mitigación vulnerabilidades | Formato 5 puntos en Parte 5 | Parte 5 del PDF |
| 16. Realiza todas las operaciones | Sí, en móvil y web | Capturas 01–40 |

---

## 6.11 Checklist final antes de la exposición

- [ ] APK instalada en **celular físico** (requisito del encargo).
- [ ] Hacer login exitoso frente al profesor.
- [ ] Ejecutar **1 transferencia** en vivo → mostrar saldo actualizado.
- [ ] Abrir página web en la laptop → mostrar que el saldo cambió.
- [ ] Ejecutar **prueba de concurrencia** (2 dispositivos si es posible).
- [ ] Abrir phpMyAdmin → mostrar tabla `transacciones` con movimientos recientes.
- [ ] Abrir Wireshark → mostrar captura HTTP (JSON visible) vs HTTPS (cifrado).
- [ ] Tener Postman abierto con la colección lista para demostrar endpoints.
- [ ] Preparar slides con:
  - Diagrama de arquitectura (Parte 3).
  - Tabla OWASP MASWE (Parte 5).
  - Capturas de Wireshark.
  - Código de `transfer.php` con `FOR UPDATE`.

**Tiempo estimado de demo:** 5–7 minutos (de 15 minutos totales de exposición).

---

**Siguiente archivo sugerido:** `05-seguridad-owasp-maswe.md` (formato de 5 puntos por cada mitigación).

**¿Continúo con la Parte 5 (OWASP) o quieres ajustar algo de las pruebas?**
