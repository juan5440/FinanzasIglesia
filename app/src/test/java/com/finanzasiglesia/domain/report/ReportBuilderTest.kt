package com.finanzasiglesia.domain.report

import com.finanzasiglesia.domain.AppException
import com.finanzasiglesia.domain.model.ReportScope
import com.finanzasiglesia.domain.model.TransactionStatus
import com.finanzasiglesia.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportBuilderTest {

    @Test
    fun `reporte de departamento calcula saldos solo con confirmados`() {
        val report = ReportFixtures.report(ReportScope.DEPARTAMENTO, departmentId = "d1")
        assertEquals("Reporte por departamento", report.title)
        assertEquals("Jóvenes", report.scopeLabel)
        assertEquals("Teso Jóvenes", report.reviewedBy)
        assertNull(report.partialScopeNotice)
        assertEquals(5, report.transactions.size)
        assertTrue(report.transactions.none { it.departmentId == "d2" })
        assertEquals(ReportBuilder.LEGAL_NOTE, report.legalNote)

        val s = report.summary
        assertEquals(104_000L, s.openingCents) // 1000.00 + (50.00 - 10.00); ignora el corregido previo
        assertEquals(50_000L, s.incomeCents)
        assertEquals(20_000L, s.expenseCents)
        assertEquals(0L, s.transferInCents)
        assertEquals(10_000L, s.transferOutCents)
        assertEquals(20_000L, s.netCents)
        assertEquals(124_000L, s.closingCents)
        assertEquals(3, s.confirmedCount)
        assertEquals(1, s.correctedCount)
        assertEquals(1, s.annulledCount)

        assertEquals(listOf("Fondo Jóvenes"), report.fundTotals.map { it.fundName })
        val f = report.fundTotals.single()
        assertEquals(50_000L, f.incomeCents)
        assertEquals(20_000L, f.expenseCents)
        assertEquals(10_000L, f.transferOutCents)
        assertEquals(20_000L, f.netCents)

        assertEquals(
            listOf(
                Triple(TransactionType.INGRESO, "Diezmos", 50_000L),
                Triple(TransactionType.EGRESO, "Materiales", 20_000L)
            ),
            report.categoryTotals.map { Triple(it.type, it.name, it.totalCents) }
        )
    }

    @Test
    fun `reporte general incluye todos los departamentos y fondos`() {
        val report = ReportFixtures.report(ReportScope.GENERAL)
        assertEquals("Reporte general de ingresos y egresos", report.title)
        assertEquals("Toda la iglesia", report.scopeLabel)
        assertNull(report.reviewedBy)
        assertNull(report.partialScopeNotice)
        assertEquals(7, report.transactions.size)

        val s = report.summary
        // f1: 1000 + 40 = 1040; f2: 500 + 25 = 525
        assertEquals(156_500L, s.openingCents)
        assertEquals(80_000L, s.incomeCents)
        assertEquals(20_000L, s.expenseCents)
        assertEquals(10_000L, s.transferInCents)
        assertEquals(10_000L, s.transferOutCents)
        assertEquals(60_000L, s.netCents)
        assertEquals(216_500L, s.closingCents)
        assertEquals(5, s.confirmedCount)
        assertEquals(1, s.correctedCount)
        assertEquals(1, s.annulledCount)

        // Ordenados por departamento y luego fondo: Damas antes que Jóvenes.
        assertEquals(listOf("Fondo Damas", "Fondo Jóvenes"), report.fundTotals.map { it.fundName })
        val damas = report.fundTotals[0]
        assertEquals(30_000L, damas.incomeCents)
        assertEquals(10_000L, damas.transferInCents)
        assertEquals(40_000L, damas.netCents)
        val jovenes = report.fundTotals[1]
        assertEquals(50_000L, jovenes.incomeCents)
        assertEquals(20_000L, jovenes.expenseCents)
        assertEquals(10_000L, jovenes.transferOutCents)
        assertEquals(20_000L, jovenes.netCents)

        assertEquals(
            listOf("Diezmos", "Ofrendas", "Materiales"),
            report.categoryTotals.map { it.name }
        )
        assertEquals(listOf(50_000L, 30_000L, 20_000L), report.categoryTotals.map { it.totalCents })
        assertEquals(listOf(1, 1, 1), report.categoryTotals.map { it.count })
    }

    @Test
    fun `usuario no administrador solo ve sus departamentos y recibe aviso de alcance parcial`() {
        val report = ReportFixtures.report(ReportScope.GENERAL, actor = ReportFixtures.treasurer)
        assertEquals("Departamentos autorizados", report.scopeLabel)
        assertNotNull(report.partialScopeNotice)
        assertTrue(report.partialScopeNotice!!.contains("departamentos a los que el usuario tiene acceso"))
        assertEquals(5, report.transactions.size)
        assertTrue(report.transactions.all { it.departmentId == "d1" })
        assertEquals(104_000L, report.summary.openingCents)
        assertEquals(124_000L, report.summary.closingCents)
        assertEquals(listOf("Fondo Jóvenes"), report.fundTotals.map { it.fundName })

        val error = assertThrows(AppException::class.java) {
            ReportFixtures.report(ReportScope.DEPARTAMENTO, actor = ReportFixtures.treasurer, departmentId = "d2")
        }
        assertTrue(error.message!!.contains("No tiene acceso"))
    }

    @Test
    fun `reporte por encargado muestra solo flujo sin saldos`() {
        val report = ReportFixtures.report(
            ReportScope.ENCARGADO,
            responsibleUserId = "u2",
            departmentId = null
        )
        assertEquals("Reporte por encargado", report.title)
        assertEquals("María López", report.scopeLabel)
        assertTrue(report.fundTotals.isNotEmpty())
        assertTrue(report.transactions.all { it.responsibleUserId == "u2" })

        val s = report.summary
        assertNull(s.openingCents)
        assertNull(s.netCents)
        assertNull(s.closingCents)
        assertEquals(30_000L, s.incomeCents)
        assertEquals(20_000L, s.expenseCents)
        assertEquals(2, s.confirmedCount)
        assertEquals(1, s.annulledCount)

        assertEquals(listOf("Fondo Damas", "Fondo Jóvenes"), report.fundTotals.map { it.fundName })
        val damas = report.fundTotals[0]
        assertEquals(30_000L, damas.netCents)
        assertEquals(30_000L, damas.incomeCents)
        assertEquals(0L, damas.expenseCents)
        val jovenes = report.fundTotals[1]
        assertEquals(-20_000L, jovenes.netCents)
        assertEquals(0L, jovenes.incomeCents)
        assertEquals(20_000L, jovenes.expenseCents)
    }

    @Test
    fun `reporte por encargado restringido a un departamento conserva aviso`() {
        val report = ReportFixtures.report(
            ReportScope.ENCARGADO,
            actor = ReportFixtures.treasurer,
            responsibleUserId = "u2",
            departmentId = null
        )
        assertNotNull(report.partialScopeNotice)
        assertEquals("María López", report.scopeLabel)
        assertEquals(setOf("t2", "t4"), report.transactions.map { it.id }.toSet())
        assertEquals(0L, report.summary.incomeCents)
        assertEquals(20_000L, report.summary.expenseCents)
        assertEquals(1, report.summary.confirmedCount)
        assertEquals(1, report.summary.annulledCount)
    }

    @Test
    fun `valida solicitudes incompletas o invertidas`() {
        val missingDept = assertThrows(AppException::class.java) {
            ReportFixtures.report(ReportScope.DEPARTAMENTO, departmentId = null)
        }
        assertTrue(missingDept.message!!.contains("departamento"))

        val missingResponsible = assertThrows(AppException::class.java) {
            ReportFixtures.report(ReportScope.ENCARGADO, responsibleUserId = null, departmentId = null)
        }
        assertTrue(missingResponsible.message!!.contains("encargado"))

        val unknownDept = assertThrows(AppException::class.java) {
            ReportFixtures.report(ReportScope.DEPARTAMENTO, departmentId = "no-existe")
        }
        assertTrue(unknownDept.message!!.contains("no existe"))

        val inverted = assertThrows(AppException::class.java) {
            ReportBuilder.build(
                church = ReportFixtures.church,
                actor = ReportFixtures.admin,
                request = ReportRequest(
                    scope = ReportScope.GENERAL,
                    startDate = ReportFixtures.rangeEnd,
                    endDate = ReportFixtures.rangeStart
                ),
                rangeTransactions = ReportFixtures.rangeTransactions,
                priorTransactions = ReportFixtures.priorTransactions,
                funds = ReportFixtures.funds,
                departments = ReportFixtures.departments,
                generatedAt = 0L
            )
        }
        assertTrue(inverted.message!!.contains("fecha de inicio"))
    }

    @Test
    fun `resumen vacio produce totales en cero y conserva periodo y firma`() {
        val report = ReportBuilder.build(
            church = ReportFixtures.church,
            actor = ReportFixtures.admin,
            request = ReportFixtures.request(ReportScope.DEPARTAMENTO, departmentId = "d1"),
            rangeTransactions = emptyList(),
            priorTransactions = emptyList(),
            funds = ReportFixtures.funds,
            departments = ReportFixtures.departments,
            generatedAt = 1_743_520_000_000L
        )
        assertEquals(100_000L, report.summary.openingCents)
        assertEquals(100_000L, report.summary.closingCents)
        assertEquals(0L, report.summary.netCents)
        assertEquals(0, report.summary.confirmedCount)
        assertTrue(report.transactions.isEmpty())
        assertTrue(report.categoryTotals.isEmpty())
        assertEquals(1, report.fundTotals.size)
        assertTrue(report.elaboratedBy.startsWith("Ana Admin"))
        assertEquals("Mensual", report.presetLabel)
        assertEquals("01/03/2025 al 31/03/2025", report.periodLabel)
        // El total de fondos no debe confundirse con el saldo del resumen.
        assertEquals(0L, report.fundTotals.single().netCents)
    }
}
