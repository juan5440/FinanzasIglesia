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
    fun `exporta encabezado resumen simple firmas y nota legal`() {
        val report = ReportFixtures.report(ReportScope.DEPARTAMENTO, departmentId = "d1")
        val csv = decode(CsvReportExporter.export(report))

        assertTrue(csv.startsWith("FINANZAS IGLESIA - REPORTE FINANCIERO\r\n"))
        assertTrue(csv.contains("Iglesia;Iglesia Central\r\n"))
        assertTrue(csv.contains("Reporte;Reporte por departamento\r\n"))
        assertTrue(csv.contains("Alcance;Jóvenes\r\n"))
        assertTrue(csv.contains("Período;01/03/2025 al 31/03/2025\r\n"))
        assertTrue(csv.contains("Generado por;Ana Admin (Administrador general)\r\n"))

        assertTrue(csv.contains("RESUMEN\r\nConcepto;Monto USD\r\n"))
        assertTrue(csv.contains("Saldo inicial;1040.00\r\n"))
        assertTrue(csv.contains("Entradas confirmadas;500.00\r\n"))
        assertTrue(csv.contains("Salidas confirmadas;200.00\r\n"))
        assertTrue(csv.contains("Saldo final;1240.00\r\n"))

        assertTrue(csv.contains("MOVIMIENTOS DEL PERÍODO\r\nFecha;N.º movimiento;Tipo;Estado;Descripción;Responsable;Monto USD\r\n"))
        assertTrue(csv.contains("FIRMAS\r\nElaborado por;Ana Admin (Administrador general)\r\nRevisado por;Teso Jóvenes\r\nAutorizado por;\r\n"))
        assertTrue(csv.contains("NOTA LEGAL\r\n${ReportBuilder.LEGAL_NOTE}\r\n"))
    }

    @Test
    fun `incluye todos los estados y solo confirmados afectan el monto con signo`() {
        val report = ReportFixtures.report(ReportScope.DEPARTAMENTO, departmentId = "d1")
        val csv = decode(CsvReportExporter.export(report))
        val lines = csv.split("\r\n")

        assertTrue(lines.contains("10/03/2025;MOV-2025-t1;Ingreso;Confirmado;Diezmo dominical;Juan Pérez;500.00"))
        assertTrue(lines.contains("12/03/2025;MOV-2025-t3;Egreso;Corregido;Gasto corregido;Juan Pérez;90.00"))
        assertTrue(lines.contains("13/03/2025;MOV-2025-t4;Ingreso;Anulado;Ingreso anulado;María López;70.00"))
        assertTrue(lines.contains("14/03/2025;MOV-2025-t5;Transferencia enviada;Confirmado;Transferencia a Damas;Juan Pérez;-100.00"))

        // Descripción con comillas, punto y coma, salto de línea, & y < > se escapa entre comillas.
        assertTrue(
            lines.contains(
                "11/03/2025;MOV-2025-t2;Egreso;Confirmado;\"Compra de \"\"materiales\"\"; urgente segunda línea & <especial>\";María López;-200.00"
            )
        )
    }

    @Test
    fun `reporte por encargado omite saldos inicial y final`() {
        val report = ReportFixtures.report(ReportScope.ENCARGADO, responsibleUserId = "u2", departmentId = null)
        val csv = decode(CsvReportExporter.export(report))
        assertTrue(!csv.contains("Saldo inicial;"))
        assertTrue(!csv.contains("Saldo final;"))
        assertTrue(csv.contains("Entradas confirmadas;300.00\r\n"))
        assertTrue(csv.contains("Salidas confirmadas;200.00\r\n"))
        assertTrue(csv.contains("FIRMAS\r\n"))
    }

    @Test
    fun `reporte restringido incluye aviso de alcance parcial`() {
        val report = ReportFixtures.report(ReportScope.GENERAL, actor = ReportFixtures.treasurer)
        val csv = decode(CsvReportExporter.export(report))
        assertTrue(csv.contains("Aviso;Este reporte incluye únicamente los departamentos a los que el usuario tiene acceso.\r\n"))
        assertTrue(csv.contains("Alcance;Departamentos autorizados\r\n"))
        assertTrue(csv.contains("Saldo inicial;1040.00\r\n"))
        assertTrue(csv.contains("Saldo final;1240.00\r\n"))
    }
}
