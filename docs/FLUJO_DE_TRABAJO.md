# Estructura y Flujo de Trabajo — Finanzas Iglesia

Este documento describe tanto el **flujo operativo de negocio** (cómo circula la información financiera dentro de la app) como el **flujo técnico y de desarrollo** (arquitectura interna y flujo Git).

---

## 1. Flujo operativo del usuario e iglesia

```mermaid
flowchart TD
    START([Abrir app]) --> CHECK{¿Existe iglesia?}
    CHECK -->|No| WEL[Bienvenida]
    WEL -->|Nueva iglesia| WIZ[Asistente 7 pasos]
    WEL -->|Restaurar| RES1[Restaurar .fibk]
    CHECK -->|Sí, sin sesión| LOG[Login usuario / PIN]
    LOG -->|Restaurar| RES2[Restaurar .fibk]
    WIZ --> DASH[Panel Principal]
    LOG -->|OK| DASH
    RES1 --> LOG
    RES2 --> LOG

    DASH --> MOV[Registrar Ingreso / Egreso / Transferencia]
    MOV --> VAL{¿Período abierto,<br/>permiso y saldo OK?}
    VAL -->|Egreso > saldo| OVER{¿Admin autoriza<br/>sobregiro?}
    OVER -->|No| ERR[Rechazar operación]
    OVER -->|Sí + justificación| SAVE[Guardar en Room + Comprobante cifrado + Auditoría]
    VAL -->|Sí| SAVE

    SAVE --> DET[Detalle de movimiento]
    DET -->|Corregir| COR[Original = CORREGIDO<br/>Nuevo = CONFIRMADO -C1]
    DET -->|Anular| ANU[Estado = ANULADO<br/>Conserva historial]

    DASH --> REP[Reportes: Depto / General / Encargado]
    REP --> EXP[Exportar PDF / XLSX / CSV vía SAF]

    DASH --> SYNC[Sync Wi-Fi local<br/>Anfitrión <-> Invitado]
    SYNC -->|Sin conflictos| DONE[Convergencia de dispositivos]
    SYNC -->|Cambio simultáneo| CONF[Resolución manual en sync_conflicts]

    DASH --> BAK[Respaldo completo cifrado .fibk]
```

### Reglas invariantes del flujo financiero
1. **Todo saldo es derivado:** `saldo = saldo_inicial + ingresos + transferencias_entrada − egresos − transferencias_salida` considerando solo filas en estado `CONFIRMADO`.
2. **Inmutabilidad:** los movimientos confirmados nunca se borran ni sobrescriben en monto; toda corrección crea un reemplazo enlazado (`replacesTransactionId` / `supersededByTransactionId`) y toda anulación cambia su estado con motivo y auditoría.
3. **Aislamiento multi-iglesia y por departamento:** cada consulta y caso de uso obtiene `churchId` y `departmentIds` desde la sesión autenticada (`SessionRepository`), nunca desde parámetros editables en UI.
4. **Control de período:** ningún registro, corrección o transferencia procede fuera de un período `ABIERTO`.

---

## 2. Flujo técnico por capas (Clean Architecture + MVVM)

```mermaid
flowchart LR
    UI["Compose Screen<br/>(presentation/*)"] -->|Eventos de UI| VM["ViewModel<br/>StateFlow<UiState>"]
    VM -->|Invoca| UC["UseCase<br/>(domain/usecase)"]
    UC -->|Valida sesión, permiso,<br/>iglesia y depto| REPO["Repository Impl<br/>(data/repositories)"]
    REPO -->|db.withTransaction| ROOM["Room / SQLite<br/>(DAOs + Entities)"]
    REPO -->|Cifra/descifra| REC["EncryptedReceiptStorage<br/>(Android Keystore)"]
    REPO -->|Registra| AUD["AuditWriter<br/>(audit_logs)"]
    ROOM -->|Flow reactivo| VM
```

### Responsabilidades por paquete
- `domain/model`: enums (`UserRole`, `PermissionCode`, `TransactionType`, `TransactionStatus`, `ReportScope`, etc.) y modelos puros (`UserContext`, `Fund`, `Transaction`, `ReportData`).
- `domain/usecase`: validación de sesión, permisos (`actor.require(...)`), aislamiento departamental (`actor.requireDepartment(...)`) y captura controlada de errores (`appRunCatching`).
- `domain/report`: `ReportBuilder` (cálculo determinista de resúmenes, saldos de apertura/cierre y totales por categoría/fondo).
- `data/database` & `data/dao`: esquema Room (`AppDatabase`, 19 entidades) con proyecciones SQL para saldos dinámicos (`Sql.FUND_BALANCE_SELECT`).
- `data/security`: `Pbkdf2PasswordHasher`, `BackupCipher`, `EncryptedReceiptStorage`, `AppPreferences`.
- `data/synchronization`: `MergePlanner` (función pura de mezcla por hash SHA-256), `SyncEngine` y `LocalSyncTransport` (TCP cifrado AES-256-GCM).
- `data/backup`: `BackupManager` (snapshot JSON → GZIP → `FIBK1` AES-256-GCM).
- `data/export`: `PdfReportExporter`, `XlsxReportExporter`, `CsvReportExporter`.
- `presentation/*`: pantallas Jetpack Compose sin reglas de negocio críticas y navegación por rutas tipadas en `Routes.kt`.

---

## 3. Flujo de trabajo de desarrollo y GitHub

### Ciclo recomendado para nuevos cambios
1. **Crear rama de trabajo desde `main`:**
   ```powershell
   git checkout -b feature/nombre-cambio
   ```
2. **Implementar cambios respetando las capas:**
   - Nueva regla financiera o permiso → `domain/` + `data/repositories/` + pruebas unitarias en `app/src/test/`.
   - Nueva pantalla o ajuste visual → `presentation/` consumiendo `UseCase` y `StateFlow`.
3. **Verificar pruebas y compilación antes de hacer commit:**
   ```powershell
   gradle testDebugUnitTest assembleDebug --no-configuration-cache
   ```
4. **Actualizar artefacto distribuible (si se libera una versión):**
   ```powershell
   Copy-Item "app\build\outputs\apk\debug\app-debug.apk" "dist\FinanzasIglesia-1.0.0-debug.apk" -Force
   ```
5. **Commit y push a GitHub:**
   ```powershell
   git add .
   git status
   git commit -m "Describe el cambio realizado"
   git push -u origin feature/nombre-cambio
   ```
6. **Publicar descarga fácil en GitHub Releases (recomendado para usuarios finales):**
   - En tu repositorio de GitHub, ve a **Releases → Draft a new release**.
   - Crea una etiqueta (ej. `v1.0.0`), adjunta `dist/FinanzasIglesia-1.0.0-debug.apk` (o el APK release firmado) y publica. Así los usuarios descargan el `.apk` con un solo clic desde la sección **Releases**.
