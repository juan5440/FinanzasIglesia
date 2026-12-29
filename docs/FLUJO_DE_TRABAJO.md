# Estructura y Flujo de Trabajo — RAVAD v1.0

Este documento describe el **flujo operativo de negocio** (versión simplificada: solo entradas y salidas, filtros compactos y reportes con firmas) y el **flujo técnico y de desarrollo**.

> Diagramas completos y actualizados en [`DIAGRAMAS.md`](DIAGRAMAS.md). Arquitectura en [`ARQUITECTURA.md`](ARQUITECTURA.md).

---

## 1. Flujo operativo del usuario e iglesia

```mermaid
flowchart TD
    START([Abrir app]) --> CHECK{¿Existe iglesia?}
    CHECK -->|No| WEL[Bienvenida]
    WEL -->|Registrarse| WIZ["Registro único<br/>Datos personales → Iglesia y pastor →<br/>Cargo → Departamentos"]
    WEL -->|Restaurar .fibk| RES1[Restaurar respaldo desde Bienvenida]
    CHECK -->|Sí · sin sesión| LOG[Login usuario / contraseña o PIN]
    LOG -->|Restaurar .fibk| RES2[Restaurar respaldo desde Login]
    WIZ --> DASH[Inicio]
    LOG -->|OK| DASH
    RES1 --> LOG
    RES2 --> LOG

    DASH --> MOV[Movimientos<br/>botón de búsqueda plegable + lista]
    DASH -->|"Registrar entrada / Registrar salida"| FORM[Formulario simple de Entrada o Salida]
    MOV --> DET[Detalle de movimiento]
    FORM --> VAL{¿Período abierto,<br/>permiso y saldo OK?}
    VAL -->|Egreso > saldo| OVER{¿Admin autoriza<br/>sobregiro con justificación?}
    OVER -->|No| ERR[Rechazar operación]
    OVER -->|Sí| SAVE[Guardar en Room + comprobante cifrado + auditoría]
    VAL -->|Sí| SAVE

    SAVE --> MOV
    DET -->|Corregir| COR[Original = CORREGIDO<br/>Nuevo = CONFIRMADO -C1]
    DET -->|Anular| ANU[Estado = ANULADO<br/>Conserva historial y motivo]

    DASH --> REP[Reportes sencillos<br/>Por departamento / General]
    REP --> PRE[Vista previa: resumen + movimientos + FIRMAS]
    PRE --> EXP[Exportar PDF / XLSX / CSV vía SAF]

    DASH --> SYNC[Sync Wi-Fi local<br/>Anfitrión ↔ Invitado]
    SYNC -->|Sin conflictos| DONE[Convergencia de dispositivos]
    SYNC -->|Cambio simultáneo| CONF[Resolución manual en sync_conflicts]

    DASH --> BAK[Respaldo completo cifrado .fibk]
```

### Reglas invariantes del flujo financiero
1. **Todo saldo es derivado:** `saldo = saldo_inicial + entradas − salidas`, considerando solo filas `CONFIRMADO` (el motor conserva los términos de transferencias históricas solo para coherencia de datos previos; la app no crea transferencias).
2. **Inmutabilidad:** los movimientos confirmados nunca se borran ni sobrescriben en monto; toda corrección crea un reemplazo enlazado (`replacesTransactionId` / `supersededByTransactionId`) y toda anulación cambia su estado con motivo y auditoría.
3. **Aislamiento multi-iglesia y por departamento:** cada consulta y caso de uso obtiene `churchId` y `departmentIds` desde la sesión autenticada (`SessionRepository`), nunca desde parámetros editables en UI.
4. **Control de período:** ningún registro ni corrección procede fuera de un período `ABIERTO`.
5. **Reportes ordenados:** todo reporte (pantalla, PDF, Excel y CSV) termina con bloque de **firmas** (*Elaborado por*, *Revisado por*, *Autorizado por*) y nota legal de control interno.

---

## 2. Flujo técnico por capas (Clean Architecture + MVVM)

```mermaid
flowchart LR
    UI["Compose Screen<br/>(presentation/*)"] -->|Eventos de UI| VM["ViewModel<br/>StateFlow&lt;UiState&gt;"]
    VM -->|Invoca| UC["UseCase<br/>(domain/usecase)"]
    UC -->|Valida sesión, permiso,<br/>iglesia y depto| REPO["Repository Impl<br/>(data/repositories)"]
    REPO -->|db.withTransaction| ROOM["Room / SQLite<br/>(DAOs + Entities)"]
    REPO -->|Cifra/descifra| REC["EncryptedReceiptStorage<br/>(Android Keystore)"]
    REPO -->|Registra| AUD["AuditWriter<br/>(audit_logs)"]
    ROOM -->|Flow reactivo| VM
```

### Responsabilidades por paquete
- `domain/model`: enums (`UserRole`, `PermissionCode`, `TransactionType`, `TransactionStatus`, `ReportScope`, etc.) y modelos puros (`UserContext`, `Fund`, `Transaction`, `ReportData`).
- `domain/usecase`: validación de sesión, permisos (`actor.require(...)`), aislamiento departamental y captura controlada de errores (`appRunCatching`). El registro de transferencias permanece en dominio solo para compatibilidad; no se expone en la UI.
- `domain/report`: `ReportBuilder` (resumen de saldo inicial, entradas, salidas y saldo final, lista de movimientos, firmas y nota legal; valida permisos y alcance).
- `data/database` & `data/dao`: esquema Room (`AppDatabase`) con proyecciones SQL para saldos dinámicos.
- `data/security`: `Pbkdf2PasswordHasher`, `BackupCipher`, `EncryptedReceiptStorage`, `AppPreferences`.
- `data/synchronization`: `MergePlanner` (función pura de mezcla por hash SHA-256), `SyncEngine` y `LocalSyncTransport` (TCP cifrado AES-256-GCM).
- `data/backup`: `BackupManager` (snapshot JSON → GZIP → `FIBK1` AES-256-GCM).
- `data/export`: `PdfReportExporter`, `XlsxReportExporter`, `CsvReportExporter` (reporte simple, sin tablas de categorías/fondos, con firmas al final).
- `presentation/*`: pantallas Jetpack Compose y ViewModels por pantalla; navegación en `AppRoot.kt` con rutas en `navigation/Routes.kt`.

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
   .\gradlew.bat testDebugUnitTest assembleDebug
   ```
4. **Actualizar artefacto distribuible (si se libera una versión):**
   ```powershell
   Copy-Item "app\build\outputs\apk\debug\app-debug.apk" "dist\FinanzasIglesia-debug.apk" -Force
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
   - Crea una etiqueta (ej. `v1.0.0`), adjunta `dist/FinanzasIglesia-debug.apk` (o el APK release firmado) y publica.
