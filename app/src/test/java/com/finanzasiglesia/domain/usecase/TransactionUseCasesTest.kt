package com.finanzasiglesia.domain.usecase

import com.finanzasiglesia.domain.AppException
import com.finanzasiglesia.domain.model.ALL_PERMISSIONS
import com.finanzasiglesia.domain.model.Department
import com.finanzasiglesia.domain.model.DepartmentDraft
import com.finanzasiglesia.domain.model.DepartmentStatus
import com.finanzasiglesia.domain.model.Fund
import com.finanzasiglesia.domain.model.FundDraft
import com.finanzasiglesia.domain.model.FundStatus
import com.finanzasiglesia.domain.model.FundUpdateDraft
import com.finanzasiglesia.domain.model.PermissionCode
import com.finanzasiglesia.domain.model.Receipt
import com.finanzasiglesia.domain.model.Transaction
import com.finanzasiglesia.domain.model.TransactionStatus
import com.finanzasiglesia.domain.model.TransactionType
import com.finanzasiglesia.domain.model.UserContext
import com.finanzasiglesia.domain.model.UserRole
import com.finanzasiglesia.domain.model.UserSession
import com.finanzasiglesia.domain.repository.FundRepository
import com.finanzasiglesia.domain.repository.ReceiptDraft
import com.finanzasiglesia.domain.repository.SessionRepository
import com.finanzasiglesia.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TransactionUseCasesTest {

    private class FakeSessionRepository(var context: UserContext?) : SessionRepository {
        override val session: Flow<UserSession?> = MutableStateFlow(null)
        override suspend fun currentSession(): UserSession? = null
        override suspend fun currentContext(): UserContext? = context
        override suspend fun requireSession(): UserSession = throw AppException("Sin sesión")
        override suspend fun requireContext(): UserContext = context ?: throw AppException("Sin sesión")
        override suspend fun start(userId: String) {}
        override suspend fun selectDepartment(departmentId: String) {}
        override suspend fun clearActiveDepartment() {}
        override suspend fun clear() { context = null }
        override suspend fun checkInactivity() {}
        override suspend fun markBackground() {}
    }

    private class FakeFundRepository(private val funds: Map<String, Fund>) : FundRepository {
        override fun observeFunds(churchId: String): Flow<List<Fund>> = flowOf(funds.values.toList())
        override suspend fun getFunds(churchId: String): List<Fund> = funds.values.toList()
        override fun observeFund(id: String): Flow<Fund?> = flowOf(funds[id])
        override suspend fun getFund(id: String): Fund? = funds[id]
        override suspend fun createFund(actor: UserContext, departmentId: String, draft: FundDraft, initialBalanceCents: Long): Fund =
            error("No usado")
        override suspend fun updateFund(actor: UserContext, fundId: String, draft: FundUpdateDraft): Fund =
            error("No usado")
    }

    private class RecordingTransactionRepository(
        private val stored: MutableMap<String, Transaction> = linkedMapOf()
    ) : TransactionRepository {
        var lastOverspendAuthorizer: String? = null
        var lastIncomeCents: Long? = null
        var lastReversedId: String? = null

        override fun observeTransactions(churchId: String): Flow<List<Transaction>> = flowOf(stored.values.toList())
        override fun observeTransaction(id: String): Flow<Transaction?> = flowOf(stored[id])
        override fun observeReceipts(transactionId: String): Flow<List<Receipt>> = flowOf(emptyList())
        override suspend fun getTransaction(id: String): Transaction? = stored[id]
        override suspend fun getTransactionsBetween(churchId: String, startDate: Long, endDate: Long): List<Transaction> = stored.values.toList()
        override suspend fun getReceipts(transactionId: String): List<Receipt> = emptyList()

        override suspend fun registerIncome(
            actorUserId: String, churchId: String, departmentId: String, fundId: String,
            categoryId: String?, date: Long, description: String, amountCents: Long,
            receiptNumber: String?, observations: String?, receipts: List<ReceiptDraft>
        ): Transaction {
            lastIncomeCents = amountCents
            return sampleTx("new-inc", churchId, departmentId, fundId, TransactionType.INGRESO, amountCents)
        }

        override suspend fun registerExpense(
            actorUserId: String, churchId: String, departmentId: String, fundId: String,
            categoryId: String?, date: Long, description: String, amountCents: Long,
            beneficiary: String?, receiptNumber: String?, observations: String?,
            overspendAuthorizedById: String?, overspendJustification: String?, receipts: List<ReceiptDraft>
        ): Transaction {
            lastOverspendAuthorizer = overspendAuthorizedById
            return sampleTx("new-exp", churchId, departmentId, fundId, TransactionType.EGRESO, amountCents)
        }

        override suspend fun registerTransfer(
            actorUserId: String, churchId: String, sourceFundId: String, destinationFundId: String,
            date: Long, amountCents: Long, description: String, observations: String?
        ): Transaction = sampleTx("new-trf", churchId, "d1", sourceFundId, TransactionType.TRANSFERENCIA_SALIDA, amountCents)

        override suspend fun correctTransaction(
            actorUserId: String, originalId: String, fundId: String, categoryId: String?,
            date: Long, description: String, amountCents: Long, beneficiary: String?,
            receiptNumber: String?, observations: String?, overspendAuthorizedById: String?,
            overspendJustification: String?, reason: String, newReceipts: List<ReceiptDraft>, keepExistingReceipts: Boolean
        ): Transaction {
            lastOverspendAuthorizer = overspendAuthorizedById
            return sampleTx("new-cor", "ch-1", "d1", fundId, TransactionType.EGRESO, amountCents)
        }

        override suspend fun reverseTransaction(actorUserId: String, transactionId: String, reason: String): Transaction {
            lastReversedId = transactionId
            return stored.getValue(transactionId).copy(status = TransactionStatus.ANULADO)
        }
    }

    companion object {
        private fun fund(id: String, churchId: String = "ch-1", deptId: String = "d1") = Fund(
            id = id, churchId = churchId, departmentId = deptId, departmentName = "Depto $deptId",
            name = "Fondo $id", description = "", initialBalanceCents = 10_000L, status = FundStatus.ACTIVO,
            createdAt = 1L, updatedAt = 1L, totalIncomeCents = 0L, totalExpenseCents = 0L,
            transferInCents = 0L, transferOutCents = 0L, netMovementCents = 0L
        )

        private fun sampleTx(
            id: String, churchId: String, deptId: String, fundId: String,
            type: TransactionType, amountCents: Long
        ) = Transaction(
            id = id, churchId = churchId, departmentId = deptId, departmentName = "Depto",
            fundId = fundId, fundName = "Fondo", categoryId = "c1", categoryName = "Cat",
            movementNumber = "MOV-$id", type = type, status = TransactionStatus.CONFIRMADO,
            date = 1_750_000_000_000L, description = "Prueba", amountCents = amountCents,
            beneficiary = null, responsibleUserId = "u1", responsibleName = "Usuario",
            receiptNumber = null, observations = null, overspendAuthorizedBy = null,
            overspendJustification = null, transferGroupId = null, replacesTransactionId = null,
            supersededByTransactionId = null, createdAt = 1L, updatedAt = 1L, updatedBy = "u1"
        )
    }

    private val admin = UserContext(
        userId = "u-admin", churchId = "ch-1", fullName = "Admin", username = "admin",
        role = UserRole.ADMIN_GENERAL, permissions = ALL_PERMISSIONS, departmentIds = emptySet(), churchName = "Iglesia"
    )
    private val treasurerD1 = UserContext(
        userId = "u-teso", churchId = "ch-1", fullName = "Tesorero", username = "teso",
        role = UserRole.TESORERO,
        permissions = setOf(
            PermissionCode.VER_MOVIMIENTOS,
            PermissionCode.REGISTRAR_INGRESOS,
            PermissionCode.REGISTRAR_EGRESOS,
            PermissionCode.ADMINISTRAR_FONDOS
        ),
        departmentIds = setOf("d1"), churchName = "Iglesia"
    )
    private val today = LocalDate.of(2025, 6, 15)

    @Test
    fun `aisla departamentos y valida permisos y montos en ingresos y egresos`() = runTest {
        val session = FakeSessionRepository(treasurerD1)
        val txRepo = RecordingTransactionRepository()
        val registerIncome = RegisterIncomeUseCase(session, txRepo)
        val registerExpense = RegisterExpenseUseCase(session, txRepo)

        // Tesorero de d1 no puede registrar en d2.
        val crossDept = registerIncome("d2", "f2", "c1", today, "Ofrenda", "10.00", null, null, emptyList())
        assertTrue(crossDept.isFailure)
        assertTrue(crossDept.exceptionOrNull()!!.message!!.contains("departamento"))

        // Monto inválido o cero se rechaza antes de tocar repositorio.
        assertTrue(registerIncome("d1", "f1", "c1", today, "Ofrenda", "0.00", null, null, emptyList()).isFailure)
        assertTrue(registerIncome("d1", "f1", "c1", today, "Ofrenda", "abc", null, null, emptyList()).isFailure)

        // Ingreso válido con formato con coma de miles se convierte a centavos.
        val okIncome = registerIncome("d1", "f1", "c1", today, "Ofrenda", "1,250.50", null, null, emptyList())
        assertTrue(okIncome.isSuccess)
        assertEquals(125_050L, txRepo.lastIncomeCents)

        // Tesorero sin AUTORIZAR_SOBREGIRO no puede autorizar sobregiro.
        val noOverspendPerm = registerExpense("d1", "f1", "c1", today, "Compra", "50.00", null, null, null, true, "Urgente para actividad", emptyList())
        assertTrue(noOverspendPerm.isFailure)
        assertTrue(noOverspendPerm.exceptionOrNull()!!.message!!.contains("Autorizar sobregiro"))

        // Admin sí puede autorizar sobregiro y se registra su userId.
        session.context = admin
        val adminOverspend = registerExpense("d1", "f1", "c1", today, "Compra", "50.00", null, null, null, true, "Urgente para actividad", emptyList())
        assertTrue(adminOverspend.isSuccess)
        assertEquals(admin.userId, txRepo.lastOverspendAuthorizer)
    }

    @Test
    fun `transferencias correcciones y anulaciones validan iglesia departamento y motivo`() = runTest {
        val fD1 = fund("f1", "ch-1", "d1")
        val fD2 = fund("f2", "ch-1", "d2")
        val fOtherChurch = fund("f3", "ch-2", "d1")
        val fundRepo = FakeFundRepository(mapOf("f1" to fD1, "f2" to fD2, "f3" to fOtherChurch))

        val txD1 = sampleTx("tx-1", "ch-1", "d1", "f1", TransactionType.EGRESO, 5000L)
        val txD2 = sampleTx("tx-2", "ch-1", "d2", "f2", TransactionType.EGRESO, 5000L)
        val txOtherChurch = sampleTx("tx-3", "ch-2", "d1", "f3", TransactionType.EGRESO, 5000L)
        val txRepo = RecordingTransactionRepository(linkedMapOf("tx-1" to txD1, "tx-2" to txD2, "tx-3" to txOtherChurch))

        val session = FakeSessionRepository(treasurerD1)
        val transfer = RegisterTransferUseCase(session, txRepo, fundRepo)
        val correct = CorrectTransactionUseCase(session, txRepo, fundRepo)
        val reverse = ReverseTransactionUseCase(session, txRepo)

        // Transferencia a fondo de otro departamento sin acceso o de otra iglesia falla.
        assertTrue(transfer("f1", "f1", today, "10.00", "Mismo fondo", null).isFailure)
        assertTrue(transfer("f1", "f2", today, "10.00", "Otro depto", null).isFailure)
        assertTrue(transfer("f1", "f3", today, "10.00", "Otra iglesia", null).isFailure)

        // Tesorero sin permiso de corregir ni anular es rechazado.
        assertTrue(correct("tx-1", "f1", "c1", today, "Desc", "10.00", null, null, null, false, null, "Error de monto", emptyList(), true).isFailure)
        assertTrue(reverse("tx-1", "Duplicado").isFailure)

        // Con permiso en d1 pero movimiento en d2 o en ch-2 falla por aislamiento.
        session.context = treasurerD1.copy(
            permissions = treasurerD1.permissions + PermissionCode.CORREGIR_MOVIMIENTOS + PermissionCode.ANULAR_MOVIMIENTOS
        )
        assertTrue(correct("tx-2", "f1", "c1", today, "Desc", "10.00", null, null, null, false, null, "Error de monto", emptyList(), true).isFailure)
        assertTrue(correct("tx-3", "f1", "c1", today, "Desc", "10.00", null, null, null, false, null, "Error de monto", emptyList(), true).isFailure)
        assertTrue(reverse("tx-2", "Motivo válido").isFailure)
        assertTrue(reverse("tx-3", "Motivo válido").isFailure)

        // Motivo muy corto falla; motivo válido en d1 sí procede.
        assertTrue(reverse("tx-1", "mal").isFailure)
        val okReverse = reverse("tx-1", "Comprobante duplicado")
        assertTrue(okReverse.isSuccess)
        assertEquals("tx-1", txRepo.lastReversedId)
    }
}
