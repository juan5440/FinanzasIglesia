# RAVAD — Arquitectura técnica

> Documentación técnica de la **versión 1.0 implementada**. Los diagramas completos y actualizados están en [`DIAGRAMAS.md`](DIAGRAMAS.md); el detalle de tablas en [`MODELO_ER.md`](MODELO_ER.md).

## 1. Resumen ejecutivo

RAVAD es una aplicación Android nativa, **offline-first**, para el control financiero interno de iglesias en El Salvador. Cada iglesia es un tenant lógico aislado. La app no requiere Internet para operar: autenticación, datos, comprobantes, reportes, respaldos y sincronización local funcionan en la red local o en el propio dispositivo.

La app es un sistema de **control financiero interno** (libro de entradas, salidas, movimientos, fondos y comprobantes). No sustituye la contabilidad formal ni garantiza por sí sola el cumplimiento tributario salvadoreño; se diseña para exportar información ordenada que un contador autorizado pueda revisar.

**Simplificación de uso (versión 1.0, marca RAVAD):** el **primer registro** es una sola pantalla ordenada como *datos personales (nombre completo, usuario, contraseña, PIN) → iglesia a la que pertenece y pastor → cargo → departamento(s)*, y crea automáticamente fondos y período abierto. La interfaz se limita a **entradas** (principalmente ofrendas y donaciones) y **salidas** (principalmente compra de insumos para actividades y compras); los botones *Registrar entrada* y *Registrar salida* están en **Inicio** (ambos disponibles también para `SECRETARIO`). No se ofrece registro de transferencias porque la iglesia no las utiliza; el dominio y la base conservan el tipo por compatibilidad con datos y respaldos. La vista de movimientos muestra solo un **botón de búsqueda** que despliega el campo y los filtros (tipo, categoría, estado) sin diálogos ni paneles que tapen la lista. Los reportes muestran encabezado, resumen de cuatro cifras, lista de movimientos y **firmas al final** (elaborado, revisado, autorizado) más la nota legal; lo mismo se exporta a PDF, Excel y CSV.

**Identidad de la app:** nombre visible **RAVAD**, icono adaptado desde `RAVAD.png` (PNG por densidad + icono adaptativo con zona segura), `applicationId = com.finanzasiglesia` sin cambios para que la actualización se instale sobre la versión anterior sin desinstalar ni perder datos.

**Versión PWA para iPhone:** en la raíz del repositorio se incluye una PWA offline-first (`index.html`, `app.js`, `exporters.js`, `styles.css`, `sw.js`, `manifest.webmanifest`, `icons/`) que reimplementa el flujo simplificado con almacenamiento local, PBKDF2/Web Crypto, exportadores propios PDF/XLSX/CSV y respaldos cifrados `.ravad`. Se sirve por GitHub Pages e instalable desde Safari (*Agregar a pantalla de inicio*). No comparte la sincronización TCP local de Android; ver [`PWA_IPHONE.md`](PWA_IPHONE.md).

### Decisiones transversales

| Tema | Decisión |
|---|---|
| Dinero | Se almacena en **centavos de USD como `Long`**. Nunca `Double`/`Float`. |
| Identificadores | **UUID v4** en texto para sincronización y respaldos. |
| Fechas | `Long` epoch millis. Fechas contables normalizadas a medianoche UTC; visualización en `America/El Salvador`. |
| Saldos | **Calculados**, no almacenados: `saldo = saldo inicial + entradas − salidas` sobre movimientos `CONFIRMADO` (incluye el efecto de transferencias históricas si las hubiera). |
| Movimientos | Inmutables en lo esencial: no se eliminan. Se **corrigen** (reemplazo versionado) o **anulan** (estado), conservando el original y auditoría. |
| Iglesia/departamento | Toda consulta y mutación se filtra por `churchId` y por los departamentos accesibles del usuario. |
| Sync | JSON cifrado con AES-256-GCM sobre TCP en red Wi-Fi local, emparejamiento por código de 6 dígitos. Sin servidores ni Firebase. |
| Respaldos | Archivo cifrado con frase de contraseña (PBKDF2-HMAC-SHA256 + AES-256-GCM), con comprobantes incluidos. |
| Legal | Control interno + trazabilidad + exportaciones. Validación con contador/abogado tributario en El Salvador. |

---

## 2. Arquitectura técnica propuesta

Se usa **MVVM + Clean Architecture** en tres capas, con Hilt como inyección de dependencias:

```mermaid
flowchart TB
    subgraph UI["Capa de presentación (presentation)"]
        C["Jetpack Compose<br/>Screens + Components"]
        VM["ViewModels<br/>(StateFlow / UiState)"]
        NAV["Navigation Compose"]
        C --> VM
        NAV --> C
    end

    subgraph DOMAIN["Capa de dominio (domain)"]
        UC["Casos de uso<br/>RegisterExpense, CorrectTransaction, ..."]
        MODELS["Modelos de dominio<br/>(enums, data classes)"]
        REPOI["Interfaces de repositorio"]
        UC --> MODELS
        UC --> REPOI
    end

    subgraph DATA["Capa de datos (data)"]
        REPO["Implementaciones de repositorio"]
        ROOM["Room / SQLite<br/>AppDatabase + DAOs"]
        DS["DataStore<br/>(sesión, dispositivo)"]
        SEC["Seguridad<br/>PBKDF2, AES-GCM, Keystore"]
        FILES["Almacenamiento privado<br/>comprobantes cifrados"]
        REPO --> ROOM
        REPO --> DS
        REPO --> FILES
        REPO --> SEC
    end

    subgraph SERVICES["Servicios de aplicación"]
        EXP["Reportes<br/>PDF / XLSX / CSV"]
        SYNC["SyncEngine<br/>+ TCP local cifrado"]
        BAK["BackupManager<br/>respaldo / restauración"]
        AUDIT["Auditoría<br/>(audit_logs)"]
    end

    VM --> UC
    REPO -. implementa .-> REPOI
    EXP --> REPO
    SYNC --> REPO
    BAK --> REPO
    UC --> AUDIT
```

### Patrones y responsabilidades

- **Presentación:** pantallas Compose sin lógica financiera; los ViewModels exponen `StateFlow<UiState>`, validan formularios y llaman casos de uso. La navegación usa rutas tipadas mediante constantes.
- **Dominio:** casos de uso con validaciones de negocio, permisos, aislamiento por iglesia/departamento, control de período y auditoría. No conoce Android ni Room.
- **Datos:** repositorios implementados con Room, DataStore y archivos privados. Room usa transacciones para toda operación que modifique saldos, contadores y auditoría.
- **Reportes:** `PdfDocument` nativo de Android para PDF; generador OOXML propio para `.xlsx` (sin dependencias pesadas); CSV UTF-8 con BOM. Se escriben a través de Storage Access Framework (SAF).
- **Sincronización:** `SyncEngine` es independiente del transporte. El transporte actual es TCP sobre red Wi-Fi local con frames cifrados; el contrato está preparado para añadir Wi-Fi Direct o un servidor futuro sin cambiar la lógica de mezcla.
- **Seguridad:** contraseñas/PIN con PBKDF2-HMAC-SHA256 y sal aleatoria; comprobantes cifrados con AES-GCM usando clave de Android Keystore; respaldos cifrados con frase de contraseña; bloqueo por intentos fallidos; sesión con caducidad por inactividad; respaldo de Android desactivado (`allowBackup=false`); `FLAG_SECURE` opcional en configuración.

### Estructura de carpetas

```text
FinanzasIglesia/
├─ app/src/main/java/com/finanzasiglesia/
│  ├─ FinanzasIglesiaApp.kt
│  ├─ MainActivity.kt
│  ├─ di/                         # Módulos Hilt
│  ├─ domain/
│  │  ├─ model/                   # Modelos y enums de dominio
│  │  ├─ repository/              # Interfaces de repositorio
│  │  └─ usecase/                 # Casos de uso
│  ├─ data/
│  │  ├─ database/                # AppDatabase
│  │  ├─ entities/                # Entidades Room (@Serializable)
│  │  ├─ dao/                     # DAOs y proyecciones
│  │  ├─ repositories/            # Implementaciones
│  │  ├─ security/                # PasswordHasher, ReceiptCipher, BackupCipher
│  │  ├─ backup/                  # BackupManager y DTOs
│  │  ├─ export/                  # ReportData, PDF, XLSX, CSV
│  │  └─ synchronization/         # SyncEngine, protocolo y transporte TCP
│  ├─ domain/security/            # Contratos de hashing y almacenamiento cifrado
│  ├─ presentation/
│  │  ├─ AppRoot.kt               # RootViewModel + NavHost
│  │  ├─ navigation/              # Rutas y extensión stringArg
│  │  ├─ theme/                   # Colores, tipografía, tema
│  │  ├─ components/              # Componentes reutilizables (AppPage, TabScaffold, etc.)
│  │  ├─ auth/                    # Splash, Bienvenida, Registro, Login, Asistente
│  │  ├─ transactions/            # Inicio, Movimientos, Detalle, Formulario, Fondos
│  │  ├─ reports/                 # Reporte sencillo y exportación
│  │  ├─ admin/                   # Departamentos, Usuarios, Categorías, Períodos, Auditoría, Iglesia
│  │  ├─ backup/                  # Respaldos cifrados y restauración desde Login
│  │  ├─ sync/                    # Sincronización local y conflictos
│  │  └─ misc/                    # Perfil y Acerca de / nota legal
│  └─ util/                       # Money, DateUtils, Constants, ImageUtils, Extensions
├─ app/src/main/res/              # Recursos Android, FileProvider, tema XML
├─ app/src/test/                  # 54 pruebas unitarias JVM puras (sin Robolectric)
├─ docs/                          # DIAGRAMAS, ARQUITECTURA, MODELO_ER
├─ gradle/libs.versions.toml      # Catálogo de versiones
├─ build.gradle.kts
└─ settings.gradle.kts
```

---

## 3. Diagrama de funcionamiento

### 3.1 Flujo principal de un movimiento

```mermaid
sequenceDiagram
    actor U as Usuario (Tesorero/Secretario/Admin)
    participant UI as Formulario Entrada / Salida
    participant VM as TransactionFormViewModel
    participant UC as RegisterIncome / RegisterExpense
    participant DB as Room (transacción)
    participant FS as Archivos cifrados
    participant AU as audit_logs

    U->>UI: Elige Entrada o Salida, categoría, monto, descripción y fecha
    UI->>VM: Guardar (+ comprobantes opcionales)
    VM->>UC: Ejecutar caso de uso
    UC->>UC: Sesión, permiso, iglesia, departamento, período ABIERTO
    alt Sin período abierto que cubra la fecha
        UC-->>VM: Error de validación
        VM-->>UI: Muestra mensaje
    end
    UC->>DB: Consultar fondo y saldo calculado
    alt Salida mayor al saldo disponible
        UC-->>VM: Requiere autorización especial
        VM-->>UI: Bloque de autorización (solo ADMIN_GENERAL) + justificación
        U->>UI: Autoriza y justifica
        UI->>VM: Reintentar guardado
    end
    UC->>FS: Guardar comprobantes cifrados (AES-256-GCM)
    UC->>DB: BEGIN · insertar movimiento CONFIRMADO, contador, recibos y auditoría · COMMIT
    DB-->>UC: Movimiento con número automático
    UC-->>VM: Resultado
    VM-->>UI: Éxito / error → vuelve a Movimientos
```

El diagrama detallado con alternativas y la lista de categorías están en [`DIAGRAMAS.md`](DIAGRAMAS.md#2-flujo-de-registro-de-una-entrada-o-salida).

### 3.2 Cálculo de saldos

```text
Saldo actual del fondo =
    saldo_inicial
  + Σ movimientos CONFIRMADO de ENTRADA (INGRESO)
  − Σ movimientos CONFIRMADO de SALIDA   (EGRESO)
```

En la interfaz solo se registran entradas y salidas. El motor de saldos conserva en el cálculo los términos de transferencias (`TRANSFERENCIA_ENTRADA` / `TRANSFERENCIA_SALIDA`) únicamente para que los datos históricos o restaurados sigan siendo coherentes; no se crean transferencias nuevas.

**Numeración de movimientos.** El formato es `PREFIJO-AAAA-CCCC-NNNNNN`: prefijo `ING` (entrada) o `EGR` (salida) — `TRF` solo en registros históricos; año contable; `CCCC` = primeros 4 caracteres hexadecimales del identificador del dispositivo (o `LOCL` si no existiera); y consecutivo local de 6 dígitos por iglesia/año/prefijo (`movement_counters`). El sufijo de dispositivo evita colisiones cuando dos teléfonos registran movimientos sin conexión antes de sincronizarse; el consecutivo es local y no se renumera al sincronizar.

### 3.3 Corrección y anulación

```mermaid
stateDiagram-v2
    [*] --> CONFIRMADO: registrar
    CONFIRMADO --> CORREGIDO: corrección (crea reemplazo CONFIRMADO)
    CONFIRMADO --> ANULADO: anulación con motivo
    CORREGIDO --> CORREGIDO
    ANULADO --> ANULADO
    note right of CORREGIDO
      El original permanece visible.
      El reemplazo queda CONFIRMADO y
      enlazado con replacesTransactionId.
      Solo el reemplazo afecta saldos.
    end note
```

- El original **nunca se edita ni se borra** en sus importes: cambia de estado y se enlaza con su reemplazo.
- Toda corrección/anulación guarda en `audit_logs`: usuario, fecha/hora, motivo, `beforeJson`, `afterJson`.
- Si existiera una transferencia histórica, se anula por grupo y no se corrige directamente; la interfaz actual no permite crearlas.

### 3.4 Sincronización local sin Internet

```mermaid
sequenceDiagram
    participant A as Dispositivo A (anfitrión)
    participant B as Dispositivo B (invitado)
    Note over A,B: Misma red Wi-Fi local o zona Wi-Fi del hotspot (sin Internet)
    A->>A: Código aleatorio de 6 dígitos, escucha TCP :8988
    B->>A: TCP + HandshakeHello (versión, churchId, dispositivo)
    A-->>B: HostGreeting con sal aleatoria de 16 bytes (o error de iglesia/versión)
    B->>B: Deriva clave AES-256 con PBKDF2-HMAC-SHA256(código, sal, 120 000 iteraciones)
    B->>A: Frame cifrado AES-256-GCM con SyncEnvelope (foto local)
    A->>A: Descifra con su clave, si el código no coincide el GCM falla y rechaza
    A->>A: SyncEngine mezcla con MergePlanner y responde con su foto
    A-->>B: SyncEnvelope cifrado (registros locales + resultado de la mezcla)
    B->>B: Mezcla, aplica cambios y registra conflictos pendientes
    B->>A: SyncAck cifrado (ok, enviados, recibidos, conflictos)
    A-->>B: Cierre y registro de sincronización (historial local)
```

- El código de 6 dígitos **nunca se transmite**. La sal es aleatoria por sesión y la clave se deriva en ambos extremos; un código incorrecto provoca fallo de autenticación GCM (no se descifra ni se mezcla nada).
- Los frames tienen prefijo de longitud con máximo de 96 MB. Los mensajes de saludo (`HandshakeHello`, `HostGreeting`) viajan en texto claro; los sobres (`SyncEnvelope`, `SyncAck`) y la lista de registros viajan cifrados.
- Tipos sincronizables: `IGLESIA`, `USUARIO` (con permisos incrustados), `DEPARTAMENTO` (con miembros incrustados), `FONDO`, `CATEGORIA`, `PERIODO`, `MOVIMIENTO`, `COMPROBANTE` (metadatos + bytes en Base64, re-cifrados con el Keystore del receptor) y `AUDITORIA`. El orden de aplicación es `SyncEntityType.APPLY_ORDER` para respetar llaves foráneas: iglesia → usuario → departamento → categoría → fondo → período → movimiento → comprobante → auditoría.

Reglas de mezcla (`MergePlanner.plan`, función pura):

1. Cada registro sincronizable tiene `entityType`, `entityId`, `updatedAt` y un hash SHA-256 del `payload` canónico. Los registros recibidos cuyo hash no coincides con su `payload` se descartan. Si un mismo lote trae dos versiones de la misma entidad, se conserva la última.
2. `sync_state` guarda el último hash sincronizado por entidad (`entityType|entityId`). No se confía solo en la fecha del reloj.
3. Si un registro solo existe en el lado local, se conserva; si solo existe en el remoto, se inserta y se marca su hash como sincronizado.
4. Si ambos tienen el mismo hash, no se aplica nada; solo se registra el hash sincronizado y se cierra automáticamente cualquier conflicto pendiente de esa entidad.
5. Si solo un lado cambió desde el último hash sincronizado (la base coincide con el hash local → se aplica el remoto; la base coincide con el remoto → se conserva el local y se propagará en el siguiente envío), se acepta el cambio.
6. Si ambos cambiaron y son distintos (o no hay base), **no se sobrescribe**: se crea un `sync_conflicts` en estado `PENDIENTE` (o se actualiza el `remoteJson` si el remoto volvió a cambiar) y el usuario decide local o remoto desde la pantalla de sincronización.
7. Resolución (solo para conflictos `PENDIENTE`):
   - Elegir remoto: se aplica el contenido remoto y se fija `sync_state.lastSyncedHash = hash(remoto)`; se registra auditoría `CONFLICTO_RESUELTO_REMOTO`.
   - Elegir local: se conserva el contenido local y se fija `sync_state.lastSyncedHash = hash(remoto)` para que el siguiente intercambio propague la decisión como cambio local; se registra auditoría `CONFLICTO_RESUELTO_LOCAL`.
8. No se sincronizan `backups`, `synchronization_records`, `sync_state`, `sync_conflicts`, tablas estáticas ni contadores como entidades de negocio. Los comprobantes viajan descifrados en Base64 dentro del canal cifrado y se vuelven a cifrar con la clave local del dispositivo receptor.
9. La sincronización es **por iglesia**: si los `churchId` no coinciden, se rechaza antes de enviar datos. Al finalizar, el anfitrión registra un `SynchronizationRecord` (historial de los últimos 50).

> El transporte TCP local es sustituible: `LocalSyncTransport` usa el contrato `SyncEngine`. Una versión futura puede usar Wi-Fi Direct, Bluetooth, USB o un servidor HTTPS sin rehacer las reglas de mezcla. La sincronización funciona en primer plano con la pantalla encendida; no hay servicio en segundo plano.

### 3.5 Respaldos

- **Crear:** se serializa toda la base (iglesias, usuarios, permisos, departamentos, fondos, movimientos, comprobantes descifrados, auditoría, períodos, conflictos y estado de sync), se comprime con GZIP y se cifra con AES-256-GCM usando una clave derivada de la frase de contraseña (PBKDF2-HMAC-SHA256, 200 000 iteraciones, sal aleatoria). Formato `FIBK1` + sal + nonce + ciphertext.
- **Restaurar:** se descifra y valida (integridad de referencias y SHA-256 de comprobantes); se pide confirmación explícita y la frase de respaldo; se reemplaza la base en una transacción y se vuelven a cifrar los comprobantes con la clave del dispositivo. La sesión se cierra y se vuelve al inicio. Es accesible tanto desde "Respaldos cifrados" (con sesión y permiso) como desde la pantalla de inicio de sesión (recuperación sin acceso a ningún usuario).
- El respaldo es **completo** (todas las iglesias del dispositivo). Esto permite recuperación total y también intercambio entre dispositivos; para intercambio selectivo se usa la sincronización local.

---

## 4. Modelo entidad-relación

Detalle completo en [`MODELO_ER.md`](MODELO_ER.md). Resumen:

```mermaid
erDiagram
    churches ||--o{ users : tiene
    churches ||--o{ departments : tiene
    churches ||--o{ funds : posee
    churches ||--o{ transaction_categories : define
    churches ||--o{ transactions : registra
    churches ||--o{ accounting_periods : abre
    churches ||--o{ audit_logs : audita
    churches ||--o{ backups : genera
    churches ||--o{ synchronization_records : sincroniza
    churches ||--o{ sync_conflicts : reporta
    roles ||--o{ users : asigna
    roles ||--o{ role_permissions : plantilla
    permissions ||--o{ role_permissions : contiene
    users ||--o{ user_permissions : efectivos
    permissions ||--o{ user_permissions : concede
    users ||--o{ department_members : integra
    departments ||--o{ department_members : agrupa
    users ||--o{ departments : secretario
    users ||--o{ departments : tesorero
    departments ||--o{ funds : administra
    departments ||--o{ transactions : contiene
    funds ||--o{ transactions : mueve
    transaction_categories ||--o{ transactions : clasifica
    users ||--o{ transactions : responsable
    transactions ||--o{ receipts : respalda
    transactions ||--o{ audit_logs : trazabilidad
```

Tablas adicionales de soporte: `movement_counters` (consecutivos por iglesia/año/tipo), `sync_state` (último hash sincronizado) y las tablas estáticas `roles`, `permissions`, `role_permissions`.

---

## 5. Flujo de navegación

Diagrama completo en [`DIAGRAMAS.md`](DIAGRAMAS.md#6-navegación-de-la-aplicación). Resumen:

```mermaid
flowchart LR
    S[Splash] -->|sin iglesias| W[Bienvenida]
    S -->|iglesias · sin sesión| L[Inicio de sesión / Restaurar .fibk]
    S -->|sesión activa| D[Inicio]
    W --> SU[Registro único sencillo] --> D
    W --> REG[Registro de usuario] --> L
    L --> D
    D --> T[Movimientos · filtros compactos]
    D --> F[Fondos]
    D --> R[Reportes sencillos]
    D --> M[Más]
    T --> TD[Detalle] --> CO[Corregir / Anular]
    T --> FE[Formulario Entrada / Salida]
    D --> FE
    F --> FF[Nuevo / Editar fondo]
    M --> DEP[Departamentos]
    M --> US[Usuarios y permisos]
    M --> AUD[Auditoría]
    M --> SYNC[Sincronización local]
    M --> BK[Respaldos cifrados]
    M --> OT[Iglesia · Categorías · Períodos · Perfil · Acerca de]
```

- En pantallas compactas: barra de navegación inferior con **Inicio, Movimientos, Fondos, Reportes, Más**; en pantallas anchas (≥ 600 dp), riel lateral.
- **No existe ruta ni botón de transferencias**: el registro se limita a *Registrar entrada* y *Registrar salida* desde **Inicio**. Movimientos solo tiene el botón de búsqueda plegable y la lista.
- Las acciones sensibles se ocultan o deshabilitan según permisos; además los casos de uso vuelven a validar el permiso (defensa en profundidad).

---

## 6. Estado de implementación por etapas

| Etapa | Alcance entregado | Verificación |
|---|---|---|
| 1 | Proyecto Android, Gradle 8.9, Compose, Room, Hilt, navegación, tema, utilidades | `assembleDebug` exitoso |
| 2 | Registro único (datos personales → iglesia/pastor → cargo → departamentos), roles/permisos, login, PIN, bloqueo y sesión | Pruebas de credenciales, aislamiento y autenticación |
| 3 | Departamentos, miembros, fondos, categorías y períodos financieros | Pruebas de aislamiento por iglesia/departamento |
| 4 | **Entradas y salidas** (sin transferencias en UI), comprobantes cifrados, sobregiro autorizado | Pruebas de registro y autorización |
| 5 | Saldos calculados, historial con filtros compactos, detalle, correcciones, anulaciones, auditoría | Pruebas de casos de uso y trazabilidad |
| 6 | Reportes sencillos por departamento/general con **firmas al final**; PDF/XLSX/CSV | Pruebas de ReportBuilder, CSV y XLSX |
| 7 | Matriz de permisos, auditoría visible, protección de recibos y sesión | Validación en dominio + pruebas |
| 8 | SyncEngine, protocolo TCP cifrado, conflictos `PENDIENTE` | Pruebas de MergePlanner y round-trip del protocolo |
| 9 | Respaldos `.fibk` cifrados, restauración validada (incluida desde Login) | Pruebas de BackupCipher y recibos cifrados |
| 10 | Ajustes de simplicidad, documentación y APK | **54 pruebas JVM, 0 fallos**; APK en `dist/` |

Pendiente de validación en dispositivo físico: ejecución interactiva, cámara/galería de comprobantes y sincronización entre dos teléfonos reales.

---

## 7. Riesgos técnicos y mitigaciones

### 7.1 Sincronización sin Internet entre dos teléfonos

| Riesgo | Mitigación |
|---|---|
| No hay Internet ni servidor de señalización | Transporte TCP en red Wi-Fi local; el anfitrión muestra su IP y un código de 6 dígitos. En una red dominical o hotspot funciona sin Internet. |
| Suplantación / escucha en la red | Canal cifrado AES-256-GCM con clave derivada del código de emparejamiento; código temporal de un solo uso; verificación de `churchId`; el código no viaja por la red. |
| Colisiones de IDs | UUID v4; los registros nuevos creados en dispositivos distintos no colisionan. |
| Ediciones simultáneas del mismo registro | `sync_state` + hashes: si ambos cambiaron desde la última sincronización, se genera conflicto; nunca se sobrescribe silenciosamente. |
| Relojes desincronizados | La detección de conflictos no depende de `updatedAt`; los hashes y el último estado sincronizado son la fuente de verdad. |
| Dependencias entre tablas | Orden de mezcla: iglesia → usuarios → permisos → departamentos → miembros → categorías → fondos → períodos → movimientos → recibos → auditoría. |
| Comprobantes grandes | Fotos comprimidas antes de guardar; transferencia por bloques TCP con longitud explícita; límite razonable por archivo. |
| Pérdida de conexión a mitad | El invitado solo confirma tras recibir y validar; el anfitrión registra el estado. Los registros son idempotentes por UUID, se puede reintentar. |
| Android restringe IP local en versiones nuevas | Se usa red Wi-Fi local + IP mostrada; no se requiere permiso de ubicación. Para una futura versión se puede añadir Wi-Fi Direct como transporte alterno. |
| Pantalla apagada / app en segundo plano | La sincronización se ejecuta en primer plano mientras la pantalla está visible; para volúmenes grandes se puede migrar a un Foreground Service. |
| Conflicto resuelto en ambos dispositivos a la vez | La UI explica resolver en un solo dispositivo y volver a sincronizar; si reaparece, se puede volver a resolver. |

### 7.2 Protección de registros financieros

| Riesgo | Mitigación |
|---|---|
| Alteración de saldos por edición directa | Movimientos confirmados no se editan ni borran. Corrección = nuevo registro enlazado; anulación = cambio de estado. |
| Eliminación silenciosa | No hay endpoint de borrado de movimientos. Las pantallas no ofrecen eliminar; la auditoría conserva antes/después. |
| Error de redondeo | Montos en centavos `Long`; parsing con `BigDecimal`; nunca punto flotante. |
| Egreso sin respaldo | Validación de saldo; sobre-giro solo con administrador, autorización explícita y justificación guardada. |
| Fuga entre iglesias | Todo repositorio y caso de uso recibe `churchId` de la sesión; nunca del formulario. Pruebas de aislamiento. |
| Acceso no autorizado | Hash PBKDF2, bloqueo temporal, sesión con caducidad, permisos por rol y por usuario, validación en dominio. |
| Robo del dispositivo | Datos en almacenamiento privado; comprobantes cifrados con Keystore; respaldos cifrados; `allowBackup=false`. |
| Base SQLite legible con root | Mitigación parcial: almacenamiento privado y Keystore. Endurecimiento futuro recomendado: SQLCipher o base cifrada por hardware. Se documenta como riesgo residual. |
| Comprobantes manipulados | Nombre y ruta no accesibles a otras apps; hash SHA-256; los archivos se guardan cifrados. |
| Respaldos en la nube o extraviados | El archivo exportado siempre está cifrado con la frase del usuario; sin ella no se puede leer. |
| Fuerza bruta | Bloqueo de 5 minutos tras 5 intentos fallidos; contraseñas mínimas de 8 caracteres; PIN de 6 dígitos. |
| Aplicación en segundo plano | Cierre de sesión tras 10 minutos de inactividad; opción de bloqueo manual. |

### 7.3 Riesgos funcionales y legales

- **Control interno vs. contabilidad formal:** la app no lleva partida doble ni libros legales. Se recomienda que un contador autorizado valide el plan de cuentas y los libros requeridos según el régimen de la iglesia.
- **Régimen tributario de iglesias en El Salvador:** las iglesias y entidades religiosas pueden tener tratamientos específicos (por ejemplo, en materia de impuesto sobre la renta y deberes formales). No se asume una exención general. La app no presenta declaraciones ni emite documentos tributarios (CCF, DTE). Hay que validar con un profesional la obligación de emitir documentos, llevar contabilidad formal, conservar registros y plazos de conservación.
- **Períodos:** el cierre de período bloquea nuevos movimientos con fechas dentro de él; no reemplaza un cierre contable formal.
- **Datos personales:** los perfiles y comprobantes pueden contener datos personales; el acceso debe restringirse y los respaldos guardarse cifrados.

---

## 8. Seguridad: modelo de amenazas resumido

- **Activo principal:** integridad de saldos y movimientos, confidencialidad de comprobantes y datos de usuarios, disponibilidad offline.
- **Controles implementados:** autenticación local, permisos granulares, aislamiento por iglesia/departamento, transacciones Room, auditoría inmutable desde la UI, cifrado de comprobantes y respaldos, canal de sincronización cifrado, bloqueo de sesión, respaldo Android desactivado.
- **Riesgo residual aceptado y documentado:** la base SQLite principal no está cifrada a nivel de archivo; se apoya en el sandbox de Android. Si el dispositivo está comprometido (root), un atacante podría leer la base. Se recomienda evaluación posterior para SQLCipher si el modelo de amenaza lo exige.

---

## 9. Normativa salvadoreña: puntos a validar

> Esta sección es orientativa y no constituye asesoría legal ni tributaria.

1. **Código Tributario:** deberes formales de documentación, registro y conservación de información; plazos de conservación; obligaciones de emitir comprobantes cuando corresponda.
2. **Ley de Impuesto sobre la Renta:** tratamiento de iglesias y entidades religiosas; no asumir exención automática; revisar obligaciones de retención o informes si realizan actividades económicas.
3. **Libros contables:** determinar si la entidad está obligada a contabilidad formal y qué libros debe llevar; la app entrega libros de ingresos, egresos y movimientos como control interno, no como libros legalizados.
4. **Documentos tributarios:** la app almacena número de comprobante y foto, pero no genera DTE ni CCF; validar si la iglesia emite documentos y cómo integrarlos.
5. **Protección de datos personales:** aplicar buenas prácticas de minimización, acceso y resguardo de la información de miembros y proveedores.

Preguntas para el contador/abogado: ¿la iglesia está inscrita como entidad religiosa y bajo qué régimen?, ¿emite comprobantes?, ¿lleva contabilidad formal?, ¿qué plazo de conservación aplica?, ¿cómo debe tratar transferencias entre fondos y aportes de miembros?
