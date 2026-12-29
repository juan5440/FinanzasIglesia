# Diagramas actualizados — RAVAD v1.0

Documento único de diagramas acordes a la **versión simplificada**: registro único de primer ingreso (datos personales → iglesia y pastor → cargo → departamentos), registro solo de **entradas** (ofrendas, donaciones) y **salidas** (insumos para actividades, compras), **sin transferencias en la interfaz**, vista de movimientos con **botón de búsqueda plegable que no tapa la lista** y **reportes sencillos con firmas al final**. Nombre visible **RAVAD** con icono adaptado; `applicationId` conservado como `com.finanzasiglesia` para actualizar sin desinstalar.

> Para el detalle técnico de reglas de mezcla, cifrado, numeración y riesgos, ver [`ARQUITECTURA.md`](ARQUITECTURA.md). Para tablas y columnas, ver [`MODELO_ER.md`](MODELO_ER.md). Para la versión de iPhone (PWA), ver [`PWA_IPHONE.md`](PWA_IPHONE.md).

---

## 1. Diagrama general de funcionamiento

```mermaid
flowchart TB
    subgraph OFF["Todo funciona sin Internet"]
        INIT["Registro único sencillo<br/>Datos personales (nombre, contraseña, PIN) →<br/>Iglesia y pastor → Cargo → Departamento(s)"]
        LOGIN["Inicio de sesión<br/>Contraseña o PIN · 5 intentos · bloqueo temporal"]
        REST["Restaurar respaldo cifrado<br/>también disponible desde Login"]
    end

    subgraph TABS["Navegación principal"]
        INI["Inicio<br/>Saldo · Entradas/Salidas del mes · Acciones rápidas"]
        MOV["Movimientos<br/>Botón de búsqueda plegable + filtros"]
        FON["Fondos<br/>Saldos calculados · crear/editar fondos"]
        REP["Reportes<br/>Resumen + movimientos + firmas"]
        MAS["Más<br/>Departamentos · Usuarios · Categorías · Períodos ·<br/>Auditoría · Iglesia · Sync · Respaldos · Perfil · Acerca de"]
    end

    subgraph REG["Registro simplificado"]
        FORM["Formulario de Entrada o Salida<br/>Categoría · Monto · Descripción · Fecha ·<br/>Comprobante opcional"]
        VAL["Validaciones de dominio<br/>Sesión · Permiso · Iglesia/Departamento ·<br/>Período abierto · Fondo · Saldo"]
        AUTH{"¿Salida mayor<br/>al saldo?"}
        ADMIN["Autorización especial del<br/>Administrador general + justificación"]
        SAVE["Transacción Room<br/>Movimiento + contador + recibo + auditoría"]
        CIPHER["Comprobante cifrado<br/>AES-256-GCM · Android Keystore"]
    end

    subgraph OUT["Salidas de información"]
        EXP["Exportación real<br/>PDF · Excel .xlsx · CSV"]
        SYNC["Sincronización local cifrada<br/>Wi-Fi/hotspot · TCP :8988 · código 6 dígitos"]
        BAK["Respaldo cifrado .fibk<br/>GZIP + PBKDF2 + AES-256-GCM"]
    end

    INIT --> LOGIN
    REST --> LOGIN
    LOGIN --> INI
    INI --> MOV
    INI --> FON
    INI --> REP
    INI --> MAS

    INI -->|"Registrar entrada / Registrar salida"| FORM
    FORM --> VAL
    VAL -->|"Sin período abierto o sin permiso"| FORM
    VAL --> AUTH
    AUTH -->|"Sí · solo ADMIN_GENERAL"| ADMIN --> SAVE
    AUTH -->|"No"| SAVE
    FORM -.->|"Adjuntar imagen"| CIPHER
    SAVE --> CIPHER
    SAVE --> MOV
    SAVE --> INI
    SAVE --> FON

    REP --> EXP
    MAS --> SYNC
    MAS --> BAK
    BAK --> REST
```

---

## 2. Flujo de registro de una entrada o salida

```mermaid
sequenceDiagram
    actor U as Usuario (Tesorero / Secretario / Admin)
    participant UI as Formulario Compose
    participant VM as TransactionFormViewModel
    participant UC as RegisterIncome / RegisterExpense
    participant DB as Room (transacción)
    participant KS as Keystore / archivos cifrados
    participant AU as audit_logs

    U->>UI: Elige Entrada o Salida, categoría, monto, descripción y fecha
    UI->>VM: Guardar (+ comprobantes opcionales)
    VM->>UC: Ejecutar caso de uso con la sesión actual
    UC->>UC: Verificar sesión, permiso, iglesia, departamento y período ABIERTO
    alt No hay período abierto que cubra la fecha
        UC-->>VM: AppException("La fecha no está cubierta por un período abierto")
        VM-->>UI: Muestra error
    end
    UC->>DB: Consultar fondo y saldo calculado
    alt Salida > saldo disponible
        UC-->>VM: Requiere autorización de sobregiro
        VM-->>UI: Muestra bloque de autorización (solo ADMIN_GENERAL)
        U->>UI: Marca autorización y escribe justificación (≥ 10 caracteres)
        UI->>VM: Reintentar guardado
    end
    UC->>KS: Cifrar y guardar comprobantes adjuntos (AES-256-GCM)
    UC->>DB: BEGIN: insertar movimiento CONFIRMADO, actualizar contador,<br/>recibos y auditoría, COMMIT
    DB-->>UC: Movimiento con número ING/EGR-AAAA-CCCC-NNNNNN
    UC->>AU: Registrar acción, usuario, fecha y valores
    UC-->>VM: Resultado
    VM-->>UI: Cerrar formulario y volver a Movimientos
```

**Categorías iniciales**
- Entradas: `Ofrendas`, `Donaciones`, `Actividades`, `Diezmos`, `Aportes`, `Otros ingresos`.
- Salidas: `Insumos para actividades`, `Compras`, `Alimentación`, `Materiales`, `Servicios`, `Transporte`, `Mantenimiento`, `Ayuda social`, `Construcción`, `Otros gastos`.

---

## 3. Estados y trazabilidad de un movimiento

```mermaid
stateDiagram-v2
    [*] --> CONFIRMADO: registrar entrada o salida
    CONFIRMADO --> CORREGIDO: corrección (crea reemplazo CONFIRMADO)
    CONFIRMADO --> ANULADO: anulación con motivo
    CORREGIDO --> CORREGIDO
    ANULADO --> ANULADO
    note right of CORREGIDO
      El original permanece visible y
      nunca se borra ni se edita en sus
      importes. El reemplaza a
      replacesTransactionId y es el
      único que afecta saldos.
    end note
    note right of ANULADO
      Permanece visible en el historial
      y reportes con el motivo,
      usuario y fecha de anulación.
    end note
```

---

## 4. Vista de movimientos: botón de búsqueda plegable

```mermaid
flowchart LR
    B["Estado normal<br/>solo lista de movimientos"] --> BTN["Botón de búsqueda<br/>en la barra superior"]
    BTN -->|"Tocar"| EXP["Barra plegable compacta<br/>Campo de búsqueda + filtros:<br/>Todos / Entradas / Salidas · Categoría ▾ · Estado ▾ · Limpiar"]
    EXP --> TOT["Totales de entradas y salidas<br/>según el filtro"]
    TOT --> LIST["Lista de movimientos<br/>siempre visible debajo"]
    EXP -->|"Tocar ✕"| B
```

> No hay buscador permanente ni diálogos: los filtros aparecen solo al pulsar el botón y se ocultan al cerrarlo. La lista de movimientos nunca queda tapada. Los botones *Registrar entrada* y *Registrar salida* viven en **Inicio**, no en Movimientos.

---

## 5. Flujo del reporte sencillo y exportación

```mermaid
sequenceDiagram
    actor U as Usuario con GENERAR_REPORTES
    participant UI as Pantalla Reportes
    participant VM as ReportsViewModel
    participant UC as GenerateReportUseCase
    participant RB as ReportBuilder
    participant EX as Pdf / Xlsx / Csv Exporter
    participant SAF as Selector de archivos

    U->>UI: Elige ámbito (Departamento o General), período y fechas
    UI->>VM: Generar reporte
    VM->>UC: Solicitud de reporte
    UC->>RB: Construir con movimientos del rango y fondos
    RB->>RB: Aislar por iglesia/departamentos accesibles
    RB->>RB: Resumen: saldo inicial, entradas, salidas, saldo final
    RB-->>UI: ReportData + movimientos + firmas + nota legal
    Note over UI: Vista previa: encabezado, 4 cifras,<br/>movimientos y FIRMAS AL FINAL
    U->>UI: Elegir PDF / Excel / CSV
    UI->>EX: Exportar ReportData
    EX-->>SAF: Archivo real (PDF A4, .xlsx OOXML, CSV UTF-8 BOM)
    SAF-->>U: Guardado en el destino elegido
```

```mermaid
flowchart LR
    RD["ReportData"] --> PDF["PDF<br/>Resumen + movimientos + firmas + nota legal"]
    RD --> XLS["Excel .xlsx<br/>Hoja Resumen (firmas) + Hoja Movimientos"]
    RD --> CSV["CSV UTF-8 BOM con punto y coma<br/>Resumen + movimientos + firmas + nota legal"]
```

---

## 6. Navegación de la aplicación

```mermaid
flowchart LR
    SP["Splash"] -->|"sin iglesias"| WE["Bienvenida"]
    SP -->|"iglesias · sin sesión"| LO["Inicio de sesión"]
    SP -->|"sesión activa"| IN["Inicio"]
    WE --> SU["Registro único<br/>Datos → Iglesia/pastor → Cargo → Departamentos"] --> IN
    WE --> RE["Registro de usuario"] --> LO
    LO -->|"o restaura respaldo .fibk"| IN

    IN --> MO["Movimientos"]
    IN --> FU["Fondos"]
    IN --> RP["Reportes"]
    IN --> MA["Más"]

    MO --> TD["Detalle de movimiento"]
    TD --> CO["Corregir movimiento"]
    TD --> AN["Anular movimiento"]
    MO --> FE["Formulario Entrada / Salida"]
    IN --> FE

    FU --> FF["Nuevo / Editar fondo"]
    MA --> DE["Departamentos"]
    MA --> US["Usuarios y permisos"]
    MA --> CA["Categorías"]
    MA --> PE["Períodos financieros"]
    MA --> AU["Auditoría"]
    MA --> CH["Datos de la iglesia"]
    MA --> SY["Sincronización local"]
    MA --> BK["Respaldos cifrados"]
    MA --> PR["Mi perfil"]
    MA --> AB["Acerca de / Nota legal"]
```

---

## 7. Arquitectura por capas

```mermaid
flowchart TB
    subgraph UI["Presentación (Compose + Hilt)"]
        SC["Pantallas y componentes"]
        VM["ViewModels · StateFlow / UiState"]
        NV["Navigation Compose"]
        SC --> VM
        NV --> SC
    end

    subgraph DOM["Dominio (sin Android)"]
        UC["Casos de uso<br/>Setup · Login · RegisterIncome/Expense ·<br/>Correct · Reverse · Reports · Sync · Backup"]
        MD["Modelos y permisos"]
        RI["Interfaces de repositorio"]
        UC --> MD
        UC --> RI
    end

    subgraph DAT["Datos"]
        RP["Repositorios Room + DataStore"]
        DB[(SQLite / Room)]
        FS["Archivos privados cifrados"]
        SEC["PBKDF2 · AES-GCM · Keystore"]
        RP --> DB
        RP --> FS
        RP --> SEC
    end

    subgraph SRV["Servicios transversales"]
        EXP["Reportes PDF / XLSX / CSV"]
        SYN["SyncEngine + TCP local"]
        BAK["BackupManager"]
        AUD["audit_logs"]
    end

    VM --> UC
    RP -. implementa .-> RI
    EXP --> MD
    SYN --> RP
    BAK --> RP
    UC --> AUD
```

---

## 8. Sincronización local cifrada (sin Internet)

```mermaid
sequenceDiagram
    participant A as Dispositivo A (anfitrión)
    participant B as Dispositivo B (invitado)
    Note over A,B: Misma red Wi-Fi o zona Wi-Fi del hotspot, sin Internet
    A->>A: Genera código de 6 dígitos, escucha TCP :8988
    B->>A: HandshakeHello (versión, churchId, dispositivo)
    A-->>B: HostGreeting con sal aleatoria de 16 bytes
    B->>B: Deriva clave AES-256 (PBKDF2-HMAC-SHA256, 120 000 iteraciones)
    B->>A: SyncEnvelope cifrado (foto local)
    A->>A: MergePlanner.plan: nunca sobrescribe en silencio
    A-->>B: SyncEnvelope cifrado (foto local + resultado)
    B->>B: Aplica cambios y registra conflictos PENDIENTE
    B->>A: SyncAck cifrado
    A-->>B: Cierre · registro de sincronización
```

---

## 9. Respaldos cifrados y recuperación

```mermaid
flowchart LR
    subgraph CRE["Crear respaldo"]
        C1["Toda la base + comprobantes<br/>descifrados"] --> C2["JSON → GZIP"]
        C2 --> C3["AES-256-GCM<br/>PBKDF2 200 000 iteraciones"]
        C3 --> C4[".fibk<br/>FIBK1 + sal + nonce + ciphertext"]
        C4 --> C5["Guardar vía selector de archivos<br/>+ registro en backups"]
    end

    subgraph RES["Restaurar respaldo"]
        R1["Seleccionar .fibk<br/>desde Respaldos o desde Login"] --> R2["Frase ≥ 8 caracteres"]
        R2 --> R3["Descifrar y validar<br/>referencias + SHA-256 de recibos"]
        R3 -->|"Fragmento o frase incorrecta"| R4["Rechazar sin modificar la base"]
        R3 -->|"Válido"| R5["Reemplazar tablas en una transacción<br/>y re-cifrar recibos con Keystore local"]
        R5 --> R6["Cerrar sesión → volver a Login"]
    end
```

---

## 10. Modelo de datos (resumen)

```mermaid
erDiagram
    churches ||--o{ users : tiene
    churches ||--o{ departments : organiza
    churches ||--o{ funds : posee
    churches ||--o{ transaction_categories : define
    churches ||--o{ accounting_periods : abre
    churches ||--o{ transactions : registra
    churches ||--o{ audit_logs : audita
    departments ||--o{ funds : administra
    departments ||--o{ department_members : agrupa
    users ||--o{ user_permissions : efectivos
    funds ||--o{ transactions : mueve
    transaction_categories ||--o{ transactions : clasifica
    users ||--o{ transactions : responsable
    transactions ||--o{ receipts : comprobante
```

Detalle completo de columnas, índices e invariantes en [`MODELO_ER.md`](MODELO_ER.md).
