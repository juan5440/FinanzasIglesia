package com.finanzasiglesia.domain.report

import com.finanzasiglesia.domain.model.ALL_PERMISSIONS
import com.finanzasiglesia.domain.model.Church
import com.finanzasiglesia.domain.model.ChurchStatus
import com.finanzasiglesia.domain.model.Department
import com.finanzasiglesia.domain.model.DepartmentStatus
import com.finanzasiglesia.domain.model.Fund
import com.finanzasiglesia.domain.model.FundStatus
import com.finanzasiglesia.domain.model.PermissionCode
import com.finanzasiglesia.domain.model.ReportPeriodPreset
import com.finanzasiglesia.domain.model.ReportScope
import com.finanzasiglesia.domain.model.Transaction
import com.finanzasiglesia.domain.model.TransactionStatus
import com.finanzasiglesia.domain.model.TransactionType
import com.finanzasiglesia.domain.model.UserContext
import com.finanzasiglesia.domain.model.UserRole
import com.finanzasiglesia.util.DateUtils
import java.time.LocalDate

/** Datos deterministas para probar ReportBuilder y los exportadores. */
object ReportFixtures {
    private const val DAY = 86_400_000L

    val rangeStart: Long = DateUtils.startOfDayUtc(LocalDate.of(2025, 3, 1))
    val rangeEnd: Long = DateUtils.endOfDayUtc(LocalDate.of(2025, 3, 31))
    val day10: Long = DateUtils.startOfDayUtc(LocalDate.of(2025, 3, 10))
    val day11: Long = day10 + DAY
    val day12: Long = day10 + 2 * DAY
    val day13: Long = day10 + 3 * DAY
    val day14: Long = day10 + 4 * DAY
    val day15: Long = day10 + 5 * DAY

    val church = Church(
        id = "ch-1",
        name = "Iglesia Central",
        address = "Av. Principal 100",
        municipality = "San Salvador",
        department = "San Salvador",
        contactPhone = "2222-0000",
        contactEmail = "tesoreria@iglesia.org",
        pastorName = "Pastor Ejemplo",
        status = ChurchStatus.ACTIVA,
        createdAt = 1_700_000_000_000L,
        updatedAt = 1_700_000_000_000L
    )

    val admin = UserContext(
        userId = "u-admin",
        churchId = "ch-1",
        fullName = "Ana Admin",
        username = "ana.admin",
        role = UserRole.ADMIN_GENERAL,
        permissions = ALL_PERMISSIONS,
        departmentIds = emptySet(),
        churchName = church.name
    )

    val treasurer = UserContext(
        userId = "u-teso",
        churchId = "ch-1",
        fullName = "Teso Jóvenes",
        username = "teso.jovenes",
        role = UserRole.TESORERO,
        permissions = setOf(
            PermissionCode.VER_MOVIMIENTOS,
            PermissionCode.REGISTRAR_INGRESOS,
            PermissionCode.REGISTRAR_EGRESOS,
            PermissionCode.GENERAR_REPORTES
        ),
        departmentIds = setOf("d1"),
        churchName = church.name
    )

    val departments = listOf(
        Department(
            id = "d1",
            churchId = "ch-1",
            name = "Jóvenes",
            description = "Departamento de Jóvenes",
            secretaryUserId = "u-sec",
            treasurerUserId = "u-teso",
            secretaryName = "Sec Jóvenes",
            treasurerName = "Teso Jóvenes",
            status = DepartmentStatus.ACTIVO,
            createdAt = 1_700_000_000_000L,
            updatedAt = 1_700_000_000_000L
        ),
        Department(
            id = "d2",
            churchId = "ch-1",
            name = "Damas",
            description = "Concilio Femenil",
            secretaryUserId = null,
            treasurerUserId = null,
            secretaryName = null,
            treasurerName = null,
            status = DepartmentStatus.ACTIVO,
            createdAt = 1_700_000_000_000L,
            updatedAt = 1_700_000_000_000L
        )
    )

    val fundYouth = Fund(
        id = "f1",
        churchId = "ch-1",
        departmentId = "d1",
        departmentName = "Jóvenes",
        name = "Fondo Jóvenes",
        description = "Fondo del departamento de jóvenes",
        initialBalanceCents = 100_000L,
        status = FundStatus.ACTIVO,
        createdAt = 1_700_000_000_000L,
        updatedAt = 1_700_000_000_000L,
        totalIncomeCents = 0L,
        totalExpenseCents = 0L,
        transferInCents = 0L,
        transferOutCents = 0L,
        netMovementCents = 0L
    )

    val fundWomen = Fund(
        id = "f2",
        churchId = "ch-1",
        departmentId = "d2",
        departmentName = "Damas",
        name = "Fondo Damas",
        description = "Fondo del concilio femenil",
        initialBalanceCents = 50_000L,
        status = FundStatus.ACTIVO,
        createdAt = 1_700_000_000_000L,
        updatedAt = 1_700_000_000_000L,
        totalIncomeCents = 0L,
        totalExpenseCents = 0L,
        transferInCents = 0L,
        transferOutCents = 0L,
        netMovementCents = 0L
    )

    val funds = listOf(fundYouth, fundWomen)

    fun tx(
        id: String,
        type: TransactionType,
        status: TransactionStatus,
        amountCents: Long,
        date: Long,
        fund: Fund = fundYouth,
        categoryName: String? = null,
        description: String = "Movimiento $id",
        responsibleUserId: String = "u1",
        responsibleName: String = "Juan Pérez"
    ): Transaction = Transaction(
        id = id,
        churchId = "ch-1",
        departmentId = fund.departmentId,
        departmentName = fund.departmentName,
        fundId = fund.id,
        fundName = fund.name,
        categoryId = categoryName?.let { "cat-$it" },
        categoryName = categoryName,
        movementNumber = "MOV-2025-$id",
        type = type,
        status = status,
        date = date,
        description = description,
        amountCents = amountCents,
        beneficiary = null,
        responsibleUserId = responsibleUserId,
        responsibleName = responsibleName,
        receiptNumber = null,
        observations = null,
        overspendAuthorizedBy = null,
        overspendJustification = null,
        transferGroupId = if (type.isTransfer) "tg-1" else null,
        replacesTransactionId = null,
        supersededByTransactionId = null,
        createdAt = date + 1_000L,
        updatedAt = date + 2_000L,
        updatedBy = responsibleUserId
    )

    val rangeTransactions: List<Transaction> = listOf(
        tx("t1", TransactionType.INGRESO, TransactionStatus.CONFIRMADO, 50_000L, day10, categoryName = "Diezmos", description = "Diezmo dominical"),
        tx(
            "t2", TransactionType.EGRESO, TransactionStatus.CONFIRMADO, 20_000L, day11,
            categoryName = "Materiales",
            description = "Compra de \"materiales\"; urgente\nsegunda línea & <especial>",
            responsibleUserId = "u2", responsibleName = "María López"
        ),
        tx("t3", TransactionType.EGRESO, TransactionStatus.CORREGIDO, 9_000L, day12, categoryName = "Materiales", description = "Gasto corregido"),
        tx(
            "t4", TransactionType.INGRESO, TransactionStatus.ANULADO, 7_000L, day13,
            categoryName = "Ofrendas", description = "Ingreso anulado", responsibleUserId = "u2", responsibleName = "María López"
        ),
        tx("t5", TransactionType.TRANSFERENCIA_SALIDA, TransactionStatus.CONFIRMADO, 10_000L, day14, description = "Transferencia a Damas"),
        tx(
            "t6", TransactionType.TRANSFERENCIA_ENTRADA, TransactionStatus.CONFIRMADO, 10_000L, day14,
            fund = fundWomen, description = "Transferencia desde Jóvenes"
        ),
        tx(
            "t7", TransactionType.INGRESO, TransactionStatus.CONFIRMADO, 30_000L, day15,
            fund = fundWomen, categoryName = "Ofrendas", description = "Ofrenda de Damas",
            responsibleUserId = "u2", responsibleName = "María López"
        )
    )

    val priorTransactions: List<Transaction> = listOf(
        tx("p1", TransactionType.INGRESO, TransactionStatus.CONFIRMADO, 5_000L, rangeStart - 5 * DAY, categoryName = "Diezmos"),
        tx("p2", TransactionType.EGRESO, TransactionStatus.CONFIRMADO, 1_000L, rangeStart - 4 * DAY, categoryName = "Materiales"),
        tx("p3", TransactionType.INGRESO, TransactionStatus.CORREGIDO, 8_000L, rangeStart - 3 * DAY, categoryName = "Diezmos"),
        tx("p4", TransactionType.INGRESO, TransactionStatus.CONFIRMADO, 2_500L, rangeStart - 2 * DAY, fund = fundWomen, categoryName = "Ofrendas")
    )

    fun request(
        scope: ReportScope,
        actor: UserContext = admin,
        departmentId: String? = null,
        responsibleUserId: String? = null,
        preset: ReportPeriodPreset = ReportPeriodPreset.MENSUAL
    ) = ReportRequest(
        scope = scope,
        departmentId = departmentId,
        responsibleUserId = responsibleUserId,
        startDate = rangeStart,
        endDate = rangeEnd,
        preset = preset
    )

    fun report(
        scope: ReportScope = ReportScope.DEPARTAMENTO,
        actor: UserContext = admin,
        departmentId: String? = "d1",
        responsibleUserId: String? = null
    ): ReportData = ReportBuilder.build(
        church = church,
        actor = actor,
        request = request(scope, actor, departmentId, responsibleUserId),
        rangeTransactions = rangeTransactions,
        priorTransactions = priorTransactions,
        funds = funds,
        departments = departments,
        generatedAt = DateUtils.startOfDayUtc(LocalDate.of(2025, 4, 1)) + 15 * 3_600_000L
    )
}
