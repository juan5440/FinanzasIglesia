package com.finanzasiglesia.data.export

import com.finanzasiglesia.domain.model.ReportScope
import com.finanzasiglesia.domain.report.ReportBuilder
import com.finanzasiglesia.domain.report.ReportFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvReportExporterTest {

    private fun decode(bytes: ByteArray): String {
        assertTrue("Debe iniciar con BOM UTF-8", bytes.size >= 3)
        assertEquals(0xEF.toByte(), bytes[0])
        assertEquals(0xBB.toByte(), bytes[1])
        assertEquals(0xBF.toByte(), bytes[2])
        return bytes.copyOfRange(3, bytes.size).toString(Charsets.UTF_8)
    }

    @Test
    fun `exporta encabezado resumen firmas y nota legal`() {
        val report = ReportFixtures.report(ReportScope.DEPARTAMENTO, departmentId = "d1")
        val csv = decode(CsvReportExporter.export(report))

        assertTrue(csv.startsWith("FINANZAS IGLESIA - REPORTE FINANCIERO\r\n"))
        assertTrue(csv.contains("Iglesia;Iglesia Central\r\n"))
        assertTrue(csv.contains("Reporte;Reporte por departamento\r\n"))
        assertTrue(csv.contains("Alcance;Jóvenes\r\n"))
        assertTrue(csv.contains("Período;01/03/2025 al 31/03/2025\r\n"))
        assertTrue(csv.contains("Tipo de período;Mensual\r\n"))
        assertTrue(csv.contains("Generado por;Ana Admin (Administrador general)\r\n"))

        assertTrue(csv.contains("RESUMEN FINANCIERO\r\nConcepto;Monto USD\r\n"))
        assertTrue(csv.contains("Saldo inicial;1040.00\r\n"))
        assertTrue(csv.contains("Ingresos confirmados;500.00\r\n"))
        assertTrue(csv.contains("Egresos confirmados;200.00\r\n"))
        assertTrue(csv.contains("Transferencias recibidas;0.00\r\n"))
        assertTrue(csv.contains("Transferencias enviadas;100.00\r\n"))
        assertTrue(csv.contains("Efecto neto del período;200.00\r\n"))
        assertTrue(csv.contains("Saldo final;1240.00\r\n"))
        assertTrue(csv.contains("Movimientos confirmados;3\r\n"))
        assertTrue(csv.contains("Movimientos corregidos (reemplazados);1\r\n"))
        assertTrue(csv.contains("Movimientos anulados;1\r\n"))

        assertTrue(csv.contains("RESUMEN POR CATEGORÍA (SOLO CONFIRMADOS)\r\n"))
        assertTrue(csv.contains("Ingreso;Diezmos;1;500.00\r\n"))
        assertTrue(csv.contains("Egreso;Materiales;1;200.00\r\n"))
        assertTrue(csv.contains("Jóvenes;Fondo Jóvenes;500.00;200.00;0.00;100.00;200.00\r\n"))

        assertTrue(csv.contains("FIRMAS\r\nElaborado por;Ana Admin (Administrador general)\r\nRevisado por;Teso Jóvenes\r\nAutorizado por;\r\n"))
        assertTrue(csv.contains("NOTA LEGAL\r\n${ReportBuilder.LEGAL_NOTE}\r\n"))
    }

    @Test
    fun `incluye todos los estados y solo confirmados afectan el efecto en saldo`() {
        val report = ReportFixtures.report(ReportScope.DEPARTAMENTO, departmentId = "d1")
        val csv = decode(CsvReportExporter.export(report))
        val dataLines = csv.split("\r\n")

        val confirmedIncome = dataLines.single { it.startsWith("10/03/2025;MOV-2025-t1;Ingreso;Confirmado;") }
        assertTrue(confirmedIncome.endsWith(";500.00;500.00"))

        val corrected = dataLines.single { it.startsWith("12/03/2025;MOV-2025-t3;Egreso;Corregido;") }
        assertTrue(corrected.endsWith(";90.00;0.00"))

        val annulled = dataLines.single { it.startsWith("13/03/2025;MOV-2025-t4;Ingreso;Anulado;") }
        assertTrue(annulled.endsWith(";70.00;0.00"))

        val transferOut = dataLines.single { it.startsWith("14/03/2025;MOV-2025-t5;Transferencia enviada;Confirmado;") }
        assertTrue(transferOut.endsWith(";100.00;-100.00"))

        // El egreso confirmado t2 incluye caracteres especiales y se escapa entre comillas.
        val expense = dataLines.single { it.startsWith("11/03/2025;MOV-2025-t2;Egreso;Confirmado;") }
        assertTrue(expense.contains(";\"Compra de \"\"materiales\"\"; urgente segunda línea & <especial>\";"))
        assertTrue(expense.endsWith(";200.00;-200.00"))
    }

    @Test
    fun `reporte por encargado omite saldos inicial y final`() {
        val report = ReportFixtures.report(ReportScope.ENCARGADO, responsibleUserId = "u2", departmentId = null)
        val csv = decode(CsvReportExporter.export(report))
        assertTrue(csv.contains("Tipo de período;Mensual\r\n"))
        assertTrue(!csv.contains("Saldo inicial;"))
        assertTrue(!csv.contains("Saldo final;"))
        assertTrue(!csv.contains("Efecto neto del período;"))
        assertTrue(csv.contains("Ingresos confirmados;300.00\r\n"))
        assertTrue(csv.contains("Egresos confirmados;200.00\r\n"))
        assertTrue(csv.contains("Ingreso;Ofrendas;1;300.00\r\n"))
        assertTrue(csv.contains("Egreso;Materiales;1;200.00\r\n"))
    }

    @Test
    fun `reporte restringido incluye aviso de alcance parcial`() {
        val report = ReportFixtures.report(ReportScope.GENERAL, actor = ReportFixtures.treasurer)
        val csv = decode(CsvReportExporter.export(report))
        assertTrue(csv.contains("Aviso;Este reporte incluye únicamente los departamentos a los que el usuario tiene acceso.\r\n"))
        assertTrue(csv.contains("Departamentos autorizados\r\n"))
        assertTrue(csv.contains("Saldo inicial;1040.00\r\n"))
        assertTrue(csv.contains("Saldo final;1240.00\r\n"))
    }
}
