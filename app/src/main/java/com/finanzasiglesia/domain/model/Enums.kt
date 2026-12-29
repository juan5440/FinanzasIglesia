package com.finanzasiglesia.domain.model

enum class UserRole(val label: String, val description: String) {
    ADMIN_GENERAL("Administrador general", "Configura la iglesia, departamentos, usuarios, permisos, respaldos y reportes generales."),
    TESORERO("Tesorero/a", "Registra ingresos y egresos, administra fondos autorizados, consulta saldos y genera reportes."),
    SECRETARIO("Secretario/a", "Consulta movimientos, registra información según sus permisos, revisa operaciones y valida registros.");

    companion object {
        fun from(value: String): UserRole = entries.firstOrNull { it.name == value } ?: SECRETARIO
    }
}

enum class PermissionCode(val label: String, val description: String, val group: String) {
    VER_MOVIMIENTOS("Ver movimientos", "Consultar el historial y los saldos de los departamentos autorizados.", "Consulta"),
    REGISTRAR_INGRESOS("Registrar ingresos", "Crear movimientos de ingreso en los fondos autorizados.", "Movimientos"),
    REGISTRAR_EGRESOS("Registrar egresos", "Crear movimientos de egreso en los fondos autorizados.", "Movimientos"),
    CORREGIR_MOVIMIENTOS("Corregir movimientos", "Corregir un movimiento confirmado conservando el original y el motivo.", "Movimientos"),
    ANULAR_MOVIMIENTOS("Anular movimientos", "Anular movimientos confirmados con motivo y trazabilidad.", "Movimientos"),
    REVISAR_OPERACIONES("Revisar operaciones", "Revisar y validar la información financiera del departamento.", "Consulta"),
    ADMINISTRAR_FONDOS("Administrar fondos", "Crear fondos y realizar transferencias entre fondos.", "Administración"),
    ADMINISTRAR_DEPARTAMENTOS("Administrar departamentos", "Crear y editar departamentos y asignar secretario y tesorero.", "Administración"),
    ADMINISTRAR_USUARIOS("Administrar usuarios", "Crear usuarios, asignar roles y configurar permisos.", "Administración"),
    GENERAR_REPORTES("Generar reportes", "Consultar y exportar reportes en PDF, Excel y CSV.", "Reportes"),
    VER_AUDITORIA("Ver auditoría", "Consultar el historial de cambios y acciones del sistema.", "Auditoría"),
    ADMINISTRAR_RESPALDOS("Administrar respaldos", "Crear y restaurar respaldos cifrados.", "Administración"),
    SINCRONIZAR("Sincronizar", "Intercambiar información con otro dispositivo mediante la red local.", "Sincronización"),
    AUTORIZAR_SOBREGIRO("Autorizar sobregiro", "Autorizar un egreso superior al saldo disponible con justificación.", "Movimientos");

    companion object {
        fun from(value: String): PermissionCode? = entries.firstOrNull { it.name == value }
    }
}

val ALL_PERMISSIONS: Set<PermissionCode> = PermissionCode.entries.toSet()

fun defaultPermissionsFor(role: UserRole): Set<PermissionCode> = when (role) {
    UserRole.ADMIN_GENERAL -> ALL_PERMISSIONS
    UserRole.TESORERO -> setOf(
        PermissionCode.VER_MOVIMIENTOS,
        PermissionCode.REGISTRAR_INGRESOS,
        PermissionCode.REGISTRAR_EGRESOS,
        PermissionCode.ADMINISTRAR_FONDOS,
        PermissionCode.GENERAR_REPORTES,
        PermissionCode.SINCRONIZAR
    )
    UserRole.SECRETARIO -> setOf(
        PermissionCode.VER_MOVIMIENTOS,
        PermissionCode.REGISTRAR_INGRESOS,
        PermissionCode.REGISTRAR_EGRESOS,
        PermissionCode.REVISAR_OPERACIONES,
        PermissionCode.GENERAR_REPORTES,
        PermissionCode.SINCRONIZAR
    )
}

enum class ChurchStatus(val label: String) { ACTIVA("Activa"), INACTIVA("Inactiva") }
enum class AccountStatus(val label: String) { ACTIVO("Activo"), INACTIVO("Inactivo") }
enum class DepartmentStatus(val label: String) { ACTIVO("Activo"), INACTIVO("Inactivo") }
enum class FundStatus(val label: String) { ACTIVO("Activo"), INACTIVO("Inactivo") }
enum class PeriodStatus(val label: String) { ABIERTO("Abierto"), CERRADO("Cerrado") }

enum class TransactionType(val label: String) {
    INGRESO("Ingreso"),
    EGRESO("Egreso"),
    TRANSFERENCIA_SALIDA("Transferencia enviada"),
    TRANSFERENCIA_ENTRADA("Transferencia recibida");

    val isIncome: Boolean get() = this == INGRESO || this == TRANSFERENCIA_ENTRADA
    val isExpense: Boolean get() = this == EGRESO || this == TRANSFERENCIA_SALIDA
    val isTransfer: Boolean get() = this == TRANSFERENCIA_SALIDA || this == TRANSFERENCIA_ENTRADA

    companion object {
        fun from(value: String): TransactionType = entries.firstOrNull { it.name == value } ?: INGRESO
    }
}

enum class TransactionStatus(val label: String) {
    CONFIRMADO("Confirmado"),
    CORREGIDO("Corregido"),
    ANULADO("Anulado");

    companion object {
        fun from(value: String): TransactionStatus = entries.firstOrNull { it.name == value } ?: CONFIRMADO
    }
}

enum class MemberRole(val label: String) {
    SECRETARIO("Secretario/a"), TESORERO("Tesorero/a"), MIEMBRO("Miembro");

    fun toUserRole(): UserRole = when (this) {
        SECRETARIO -> UserRole.SECRETARIO
        TESORERO -> UserRole.TESORERO
        MIEMBRO -> UserRole.SECRETARIO
    }

    companion object {
        fun from(value: String): MemberRole = entries.firstOrNull { it.name == value } ?: MIEMBRO
    }
}

enum class SyncConflictStatus(val label: String) {
    PENDIENTE("Pendiente"), RESUELTO_LOCAL("Resuelto: se conservó local"), RESUELTO_REMOTO("Resuelto: se aplicó remoto")
}

enum class SyncDirection(val label: String) { ENVIO("Envío"), RECEPCION("Recepción"), INTERCAMBIO("Intercambio") }
enum class SyncStatus(val label: String) { EXITOSO("Exitoso"), FALLIDO("Fallido"), EN_PROGRESO("En progreso") }
enum class BackupType(val label: String) { EXPORTACION("Exportación"), RESTAURACION("Restauración") }
enum class ReportScope(val label: String) {
    DEPARTAMENTO("Por departamento"), GENERAL("General de la iglesia"), ENCARGADO("Por encargado")
}
enum class ReportPeriodPreset(val label: String) {
    DIARIO("Diario"), SEMANAL("Semanal"), MENSUAL("Mensual"), ANUAL("Anual"), PERSONALIZADO("Personalizado")
}
enum class ExportFormat(val label: String, val extension: String, val mime: String) {
    PDF("PDF", "pdf", "application/pdf"),
    EXCEL("Excel", "xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    CSV("CSV", "csv", "text/csv")
}
