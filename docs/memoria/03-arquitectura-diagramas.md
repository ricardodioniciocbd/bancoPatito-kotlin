# Parte 3 — Arquitectura y diagramas

> Los diagramas están en **Mermaid** (se renderizan en GitHub, VS Code o [mermaid.live](https://mermaid.live)). Para el PDF, exporta cada uno a PNG en `docs/memoria/diagramas/`.

---

## 3.1 Arquitectura general del sistema

El sistema **Banco Patito** integra cuatro capas: cliente móvil, API REST, base de datos relacional y panel web. La sincronización entre app y web ocurre **indirectamente** al compartir MySQL como fuente de verdad.

```mermaid
flowchart TB
    subgraph cliente["Capa cliente"]
        APK["APK Android\n(Kotlin + Compose)"]
        WEB["Panel web PHP\n(admin / consultas)"]
    end

    subgraph servidor["Capa servidor — XAMPP"]
        API["API REST PHP\n/practica-login/api/*.php"]
    end

    subgraph datos["Capa datos"]
        DB[("MySQL\nBD: validar")]
    end

    APK -->|"HTTP/JSON\nAuthorization: Bearer JWT"| API
    WEB -->|"PHP + SQL"| DB
    API -->|"Prepared statements\nTransacciones + FOR UPDATE"| DB
```

**Flujo de datos típico**

1. El usuario opera en la APK (login, transferencia, etc.).
2. Retrofit envía petición HTTP con JSON al endpoint PHP correspondiente.
3. El servidor valida JWT, ejecuta lógica y actualiza tablas en MySQL.
4. La página web, al recargar o consultar, muestra los mismos datos desde la BD.

---

## 3.2 Arquitectura cliente-servidor (capas)

| Capa | Componente | Responsabilidad |
|------|------------|-----------------|
| **Presentación (móvil)** | `ui/*Screen`, `MainActivity` | UI Compose, navegación, biometría, anti-root, FLAG_SECURE |
| **Lógica de presentación** | `*ViewModel` | Estado de pantalla, llamadas al repositorio |
| **Datos (móvil)** | `BankRepository`, `ApiService`, `RetrofitClient` | HTTP, parseo JSON, manejo de errores/401 |
| **Seguridad local** | `SessionManager`, `BiometricHelper`, etc. | Token cifrado, timeout, re-auth |
| **API (servidor)** | `login.php`, `sync.php`, `transfer.php`, … | Autenticación, reglas de negocio, respuestas estándar |
| **Persistencia** | MySQL `validar` | Usuarios, cuentas, transacciones, apartados, seguridad |

```mermaid
flowchart LR
    subgraph android["APK — com.cbd.bancopatitov1"]
        UI[UI Screens]
        VM[ViewModels]
        REPO[BankRepository]
        SEC[SessionManager\nRetrofitClient]
        UI --> VM --> REPO --> SEC
    end

    subgraph xampp["Servidor XAMPP"]
        PHP[Endpoints PHP]
        CFG[config.php\nJWT · bcrypt · CORS]
        PHP --> CFG
    end

    DB[("MySQL")]

    SEC -->|Retrofit| PHP
    PHP --> DB
```

**Principio de diseño:** el cliente **no** calcula saldos finales ni valida fondos de forma definitiva; solo muestra lo que devuelve la API y envía peticiones. La integridad financiera está en el servidor (transacciones SQL).

---

## 3.3 Arquitectura interna de la APK

```mermaid
flowchart TB
    MA[MainActivity\nFLAG_SECURE · Root · Biometría · Timeout]
    NAV[NavGraph / Routes]
    MA --> NAV

    NAV --> LOGIN[LoginScreen]
    NAV --> DASH[DashboardScreen]
    NAV --> OPS[Transfer · Deposit · Withdraw\nHistory · Apartados · Airtime]
    NAV --> PROF[ChangePassword · Cards]

    DASH --> VM1[DashboardViewModel]
    OPS --> VM2[ViewModels]
    VM1 --> REPO[BankRepository]
    VM2 --> REPO
    REPO --> API[ApiService]
    API --> RET[RetrofitClient + JWT interceptor]
    RET --> SM[SessionManager\nEncryptedSharedPreferences]
```

**Pantallas y rutas** (`navigation/NavGraph.kt`):

| Ruta | Pantalla | Parámetro |
|------|----------|-----------|
| `login` | Login | — |
| `dashboard` | Dashboard | — |
| `transfer/{idCuenta}` | Transferencia | id cuenta origen |
| `deposit/{idCuenta}` | Depósito | id cuenta origen |
| `withdraw/{idCuenta}` | Retiro | id cuenta |
| `history/{idCuenta}` | Historial | id cuenta |
| `apartados/{idCuenta}` | Apartados | id cuenta |
| `airtime/{idCuenta}` | Tiempo aire | id cuenta |
| `change_password` | Cambio contraseña | — |
| `cards` | Tarjetas / info | — |

---

## 3.4 Diagrama de red (entorno de laboratorio)

```mermaid
flowchart LR
    subgraph wifi["Red local WiFi"]
        PHONE["Celular Android\nAPK Banco Patito"]
        PC["PC con XAMPP\nApache + MySQL"]
        WS["Wireshark\n(en PC)"]
    end

    PHONE -->|"HTTP :80\nJSON + JWT\nIP del PC ej. 192.168.x.x"| PC
    WS -.->|"Captura tráfico\nentre celular y PC"| PHONE
    PC -->|"localhost :3306"| MYSQL[("MySQL validar")]
```

| Elemento | Configuración en el proyecto |
|----------|------------------------------|
| URL base API | `util/Constants.kt` → `BASE_URL` (ej. `http://172.20.10.3/practica-login/api/`) |
| Emulador | `http://10.0.2.2/practica-login/api/` (alias a localhost del PC) |
| Cleartext HTTP | `AndroidManifest.xml` → `usesCleartextTraffic="true"` (solo desarrollo) |
| Apache | `httpd-xampp.conf`: `Require all granted` para acceso desde la red |

**Nota para el PDF:** en producción el diagrama sustituiría HTTP por **HTTPS (puerto 443)** y se quitaría cleartext.

---

## 3.5 Diagrama de casos de uso

**Actor principal:** Cliente bancario (usuario de la APK).

```mermaid
flowchart TB
    U((Cliente))

    U --> UC1[Iniciar sesión]
    U --> UC2[Consultar saldos y movimientos]
    U --> UC3[Transferir a otra cuenta]
    U --> UC4[Depositar a otra cuenta]
    U --> UC5[Retirar efectivo virtual]
    U --> UC6[Gestionar apartados]
    U --> UC7[Comprar tiempo aire]
    U --> UC8[Ver historial]
    U --> UC9[Cambiar contraseña]
    U --> UC10[Cerrar sesión]

    UC1 -.->|include| UC11[Autenticación biométrica opcional]
    UC2 -.->|include| UC12[Sincronizar con API sync.php]
```

**Actor secundario (fuera de la APK):** Administrador — usa el panel web PHP para consultas/gestión sobre la misma BD.

---

## 3.6 Diagrama de secuencia — Login y dashboard

```mermaid
sequenceDiagram
    actor U as Usuario
    participant APP as APK
    participant API as API PHP
    participant DB as MySQL

    U->>APP: usuario + contraseña
    APP->>API: POST login.php (JSON)
    API->>DB: verificar bcrypt, rate limit
    DB-->>API: usuario + cuentas
    API-->>APP: JWT + datos (success)
    APP->>APP: guardar token (EncryptedSharedPreferences)

    U->>APP: abrir dashboard
    APP->>API: GET sync.php (Bearer JWT)
    API->>DB: cuentas, transacciones, apartados
    DB-->>API: datos agregados
    API-->>APP: SyncData JSON
    APP-->>U: mostrar saldos y movimientos
```

---

## 3.7 Diagrama de secuencia — Transferencia concurrente

Cuando dos peticiones llegan al mismo tiempo, el servidor usa **transacción SQL** y **`SELECT ... FOR UPDATE`** sobre la fila de la cuenta origen.

```mermaid
sequenceDiagram
    participant A as APK Usuario A
    participant B as APK Usuario B
    participant API as transfer.php
    participant DB as MySQL

    par Operaciones simultáneas
        A->>API: POST transfer (cuenta 1, monto X)
        B->>API: POST transfer (cuenta 1, monto Y)
    end

    API->>DB: BEGIN
    API->>DB: SELECT saldo FOR UPDATE (cuenta 1)
    Note over DB: Segunda petición espera bloqueo
    API->>DB: validar saldo, actualizar, INSERT transacción
    API->>DB: COMMIT
    DB-->>API: OK
    API-->>A: nuevo_saldo, id_transaccion
    API-->>B: nuevo_saldo o error saldo insuficiente
```

---

## 3.8 Modelo entidad-relación (BD `validar`)

Tablas principales usadas por la APK y la API (según `banco_patito.sql` + `migracion_v2.sql`).

```mermaid
erDiagram
    usuarios ||--o| clientes : "id_usuario"
    clientes ||--|{ cuentas : "id_cliente"
    cuentas ||--|{ transacciones : "id_cuenta"
    cuentas ||--|{ apartados : "id_cuenta"
    cuentas ||--|{ recargas_tiempo_aire : "id_cuenta"
    cuentas ||--o{ tarjetas : "id_cuenta"
    clientes ||--o{ prestamos : "id_cliente"
    transacciones ||--o| recargas_tiempo_aire : "id_transaccion"
    usuarios ||--o{ tokens_blacklist : "user_id"
    usuarios ||--o{ login_intentos : "usuario"

    usuarios {
        int id_usuario PK
        string usuario UK
        string password
        string correo
        enum rol
        enum estado
    }

    clientes {
        int id_cliente PK
        int id_usuario FK
        string nombre
        string apellido_paterno
        string curp UK
    }

    cuentas {
        int id_cuenta PK
        int id_cliente FK
        string numero_cuenta UK
        enum tipo_cuenta
        decimal saldo
        enum estado
    }

    transacciones {
        int id_transaccion PK
        int id_cuenta FK
        enum tipo_transaccion
        decimal monto
        string cuenta_destino
        timestamp fecha_transaccion
    }

    apartados {
        int id_apartado PK
        int id_cuenta FK
        string nombre
        decimal monto
        decimal monto_meta
        enum estado
    }

    recargas_tiempo_aire {
        int id_recarga PK
        int id_cuenta FK
        string operador
        string telefono
        decimal monto
        string referencia UK
    }

    login_intentos {
        int id PK
        string usuario
        string ip
        int intentos
        timestamp bloqueado_hasta
    }

    tokens_blacklist {
        int id PK
        string token_hash UK
        int user_id
        timestamp fecha_expiracion
    }
```

### Tablas de seguridad y soporte

| Tabla | Uso |
|-------|-----|
| `login_intentos` | Rate limiting en `login.php` |
| `tokens_blacklist` | Invalidar JWT tras `logout.php` |
| `tarjetas`, `prestamos` | Modelo bancario extendido (web / futuro) |

---

## 3.9 Mapeo pantalla ↔ endpoint API

| Pantalla Android | Endpoint(s) | Método |
|------------------|---------------|--------|
| LoginScreen | `login.php` | POST |
| DashboardScreen | `sync.php` | GET |
| TransferScreen | `transfer.php` | POST |
| DepositScreen | `deposit.php` | POST |
| WithdrawScreen | `withdraw.php` | POST |
| HistoryScreen | `history.php` | GET |
| ApartadosScreen | `apartados.php` | GET / POST |
| AirtimeScreen | `airtime.php` | GET / POST |
| ChangePasswordScreen | `change_password.php` | POST |
| Logout (Dashboard) | `logout.php` | POST |

**Respuesta estándar:** `{ "success", "message", "data" }` — modelada en `ApiResponse<T>` (`data/model/Models.kt`).

---

## 3.10 Exportar diagramas para el PDF

| Diagrama | Archivo PNG sugerido |
|----------|----------------------|
| §3.1 Arquitectura general | `diagramas/arquitectura-general.png` |
| §3.4 Red local | `diagramas/red-local.png` |
| §3.5 Casos de uso | `diagramas/caso-uso.png` |
| §3.6 Secuencia login | `diagramas/secuencia-login.png` |
| §3.7 Secuencia transferencia | `diagramas/secuencia-transferencia.png` |
| §3.8 Modelo E-R | `diagramas/modelo-er.png` |

1. Copiar el bloque Mermaid en https://mermaid.live  
2. Export → PNG  
3. Insertar en Word/Google Docs con pie de figura numerado  

---

**Siguiente archivo sugerido:** `04-desarrollo-tecnico.md` (descripción del código + capturas en `evidencias/`).
