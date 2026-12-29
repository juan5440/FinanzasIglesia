# Modelo entidad-relación — FINANZAS IGLESIA

Base: SQLite gestionada por Room. Todos los IDs son UUID en `TEXT`. Las fechas son `INTEGER` (epoch millis). Los montos son `INTEGER` en centavos de USD. Los estados y tipos son `TEXT` con valores de enum controlados por la capa de dominio.

> Versión 1.0 simplificada: la interfaz solo crea movimientos `INGRESO` (entradas: ofrendas, donaciones) y `EGRESO` (salidas: insumos para actividades, compras). Las columnas y tipos de transferencia se conservan únicamente para compatibilidad con datos históricos y respaldos. Diagramas actualizados en [`DIAGRAMAS.md`](DIAGRAMAS.md).

## Diagrama ER

```mermaid
erDiagram
    churches {
        TEXT id PK
        TEXT name
        TEXT address
        TEXT municipality
        TEXT department
        TEXT contactPhone
        TEXT contactEmail
        TEXT pastorName
        TEXT status
        INTEGER createdAt
        INTEGER updatedAt
    }
    roles {
        TEXT id PK
        TEXT name
        TEXT description
    }
    permissions {
        TEXT code PK
        TEXT name
        TEXT description
        TEXT category
    }
    role_permissions {
        TEXT roleId PK, FK
        TEXT permissionCode PK, FK
    }
    users {
        TEXT id PK
        TEXT churchId FK
        TEXT fullName
        TEXT photoPath
        TEXT position
        TEXT username UK
        TEXT passwordHash
        TEXT pinHash
        TEXT roleId FK
        TEXT status
        INTEGER failedAttempts
        INTEGER lockedUntil
        INTEGER lastAccessAt
        INTEGER createdAt
        INTEGER updatedAt
    }
    user_permissions {
        TEXT userId PK, FK
        TEXT permissionCode PK, FK
        INTEGER granted
    }
    departments {
        TEXT id PK
        TEXT churchId FK
        TEXT name
        TEXT description
        TEXT secretaryUserId FK
        TEXT treasurerUserId FK
        TEXT status
        INTEGER createdAt
        INTEGER updatedAt
    }
    department_members {
        TEXT id PK
        TEXT churchId FK
        TEXT departmentId FK
        TEXT userId FK
        TEXT role
        INTEGER joinedAt
        INTEGER updatedAt
    }
    funds {
        TEXT id PK
        TEXT churchId FK
        TEXT departmentId FK
        TEXT name
        TEXT description
        INTEGER initialBalanceCents
        TEXT status
        INTEGER createdAt
        INTEGER updatedAt
    }
    transaction_categories {
        TEXT id PK
        TEXT churchId FK
        TEXT name
        TEXT type
        INTEGER isDefault
        INTEGER active
        INTEGER createdAt
        INTEGER updatedAt
    }
    accounting_periods {
        TEXT id PK
        TEXT churchId FK
        TEXT name
        INTEGER startDate
        INTEGER endDate
        TEXT status
        INTEGER createdAt
        INTEGER updatedAt
    }
    transactions {
        TEXT id PK
        TEXT churchId FK
        TEXT departmentId FK
        TEXT fundId FK
        TEXT categoryId FK
        TEXT movementNumber UK
        TEXT type
        TEXT status
        INTEGER date
        TEXT description
        INTEGER amountCents
        TEXT beneficiary
        TEXT responsibleUserId FK
        TEXT receiptNumber
        TEXT observations
        TEXT overspendAuthorizedBy
        TEXT overspendJustification
        TEXT transferGroupId
        TEXT replacesTransactionId
        TEXT supersededByTransactionId
        INTEGER createdAt
        INTEGER updatedAt
        TEXT updatedBy
    }
    receipts {
        TEXT id PK
        TEXT churchId FK
        TEXT transactionId FK
        TEXT fileName
        TEXT mimeType
        TEXT storedPath
        INTEGER sizeBytes
        TEXT sha256
        INTEGER createdAt
        INTEGER updatedAt
    }
    audit_logs {
        TEXT id PK
        TEXT churchId FK
        TEXT userId
        TEXT departmentId
        TEXT action
        TEXT entityType
        TEXT entityId
        TEXT beforeJson
        TEXT afterJson
        TEXT reason
        INTEGER createdAt
    }
    backups {
        TEXT id PK
        TEXT churchId
        TEXT fileName
        INTEGER createdAt
        TEXT createdBy
        INTEGER sizeBytes
        TEXT sha256
        INTEGER encrypted
        TEXT type
        TEXT status
    }
    synchronization_records {
        TEXT id PK
        TEXT churchId
        TEXT deviceId
        TEXT peerDeviceName
        TEXT peerDeviceId
        TEXT direction
        INTEGER startedAt
        INTEGER finishedAt
        TEXT status
        INTEGER recordsSent
        INTEGER recordsReceived
        INTEGER conflicts
        TEXT errorMessage
    }
    sync_conflicts {
        TEXT id PK
        TEXT churchId
        TEXT entityType
        TEXT entityId
        INTEGER localUpdatedAt
        INTEGER remoteUpdatedAt
        TEXT localJson
        TEXT remoteJson
        TEXT status
        INTEGER createdAt
        INTEGER resolvedAt
        TEXT resolvedBy
        TEXT resolutionNote
    }
    sync_state {
        TEXT churchId PK
        TEXT entityType PK
        TEXT entityId PK
        INTEGER lastSyncedAt
        TEXT lastSyncedHash
    }
    movement_counters {
        TEXT churchId PK
        INTEGER year PK
        TEXT docType PK
        INTEGER lastValue
    }
```

## Relaciones y reglas de integridad

- `churches 1—N users/departments/funds/categories/transactions/periods/audit_logs/backups/sync_records/conflicts`. Borrado en cascada no permitido para datos financieros (`RESTRICT`); las iglesias no se eliminan desde la UI.
- `users N—1 roles`. `users.username` es único global para permitir inicio de sesión sin seleccionar iglesia. Un usuario pertenece a una sola iglesia.
- `user_permissions` contiene los permisos **efectivos** del usuario (se copian de la plantilla del rol al crear y el admin puede ajustarlos). El rol `ADMIN_GENERAL` siempre tiene todos los permisos.
- `departments.secretaryUserId` y `treasurerUserId` son claves foráneas a `users` con `ON DELETE SET NULL`. Un mismo usuario no puede ser secretario y tesorero del mismo departamento. Ambos deben ser usuarios activos de la misma iglesia y con el rol correspondiente.
- `department_members` relaciona usuarios con departamentos; los líderes asignados se reflejan aquí. `UNIQUE(departmentId, userId)`.
- `funds` pertenece a un departamento de la misma iglesia. `UNIQUE(departmentId, name)`. El saldo inicial es inmutable una vez creado el fondo; los ajustes se hacen con movimientos.
- `transaction_categories` es por iglesia y tipo (`INGRESO`/`EGRESO`). Al configurar la iglesia se siembran: entradas (`Ofrendas`, `Donaciones`, `Actividades`, `Diezmos`, `Aportes`, `Otros ingresos`) y salidas (`Insumos para actividades`, `Compras`, `Alimentación`, `Materiales`, `Servicios`, `Transporte`, `Mantenimiento`, `Ayuda social`, `Construcción`, `Otros gastos`).
- `transactions`:
  - `fundId`, `departmentId`, `churchId` deben ser coherentes (el caso de uso lo valida; las FK lo garantizan parcialmente).
  - `movementNumber` es único por iglesia. Formato implementado: `PREFIJO-AAAA-CCCC-NNNNNN`, donde `PREFIJO` es `ING` o `EGR` (`TRF` solo histórico), `AAAA` el año contable, `CCCC` los 4 primeros caracteres del ID de dispositivo y `NNNNNN` el consecutivo local por iglesia/año/prefijo. Las correcciones usan sufijo `-C1`, `-C2` para no colisionar.
  - `type ∈ {INGRESO, EGRESO, TRANSFERENCIA_SALIDA, TRANSFERENCIA_ENTRADA}`; **la app v1.0 solo crea `INGRESO` y `EGRESO`**, los tipos de transferencia existen solo para lectura de datos previos.
  - `status ∈ {CONFIRMADO, CORREGIDO, ANULADO}`. Solo `CONFIRMADO` afecta saldos.
  - `categoryId` es obligatorio para entradas y salidas; no se usa en transferencias históricas.
  - `transferGroupId` solo se aplica a transferencias históricas (ambas patas se anulan juntas).
  - `replacesTransactionId` / `supersededByTransactionId` enlazan versiones por corrección.
  - `overspendAuthorizedBy` / `overspendJustification` documentan una autorización especial de sobre-giro.
  - No se permite `DELETE` de movimientos desde la aplicación.
- `receipts` referencia un movimiento; el archivo cifrado vive en `filesDir/receipts/`. Se guarda `sha256` del contenido descifrado para verificación.
- `audit_logs`: append-only desde la app. Guarda `action`, `entityType`, `entityId`, `beforeJson`, `afterJson`, `reason`, `userId`, `createdAt`.
- `accounting_periods`: por iglesia, con `startDate <= endDate`. No se permite registrar movimientos con fecha fuera de un período `ABIERTO` o dentro de uno `CERRADO`. No se permiten períodos abiertos superpuestos.
- `sync_state`: último hash SHA-256 del contenido canónico sincronizado por entidad; base para detección de conflictos.
- `sync_conflicts`: conflicto pendiente o resuelto; `status ∈ {PENDIENTE, RESUELTO_LOCAL, RESUELTO_REMOTO}`.
- `backups`: registro de auditoría de respaldos exportados/restaurados; no forma parte de los datos respaldados.

## Índices principales

| Tabla | Índice | Motivo |
|---|---|---|
| users | `username` único, `churchId` | Login y listado por iglesia |
| departments | `(churchId, name)` único | Evitar duplicados por iglesia |
| funds | `(departmentId, name)` único, `churchId` | Listado y unicidad |
| transactions | `(churchId, date)`, `(departmentId, date)`, `(fundId, status)`, `(churchId, movementNumber)` único, `transferGroupId`, `responsibleUserId` | Historial, saldos, reportes, búsquedas |
| receipts | `transactionId` | Carga de comprobantes |
| audit_logs | `(churchId, createdAt)` | Pantalla de auditoría |
| sync_state | PK compuesta | Resolución de conflictos |
| sync_conflicts | `(churchId, status)` | Bandeja de conflictos |

## Invariantes verificadas por pruebas

1. `saldo = saldoInicial + Σ(confirmados con signo)` en todo momento.
2. No se crean transferencias desde la interfaz; si existen registros históricos, no alteran los totales de entradas/salidas ni el saldo total de la iglesia.
3. Un egreso sin autorización no puede dejar el fondo en negativo.
4. Los movimientos `CORREGIDO` y `ANULADO` no afectan saldos, pero permanecen en el historial.
5. Un usuario nunca lee ni modifica datos de otra iglesia; fuera del rol admin, solo de sus departamentos.
6. Los números de movimiento no se repiten dentro de una iglesia.
7. La sincronización no duplica registros ni sobrescribe cambios simultáneos.
8. Un respaldo cifrado no se puede leer con una frase incorrecta.
