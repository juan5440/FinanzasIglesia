package com.finanzasiglesia.data.export

import com.finanzasiglesia.domain.model.ReportScope
import com.finanzasiglesia.domain.report.ReportBuilder
import com.finanzasiglesia.domain.report.ReportFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.xml.sax.InputSource
import java.io.ByteArrayInputStream
import java.io.StringReader
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

class XlsxReportExporterTest {

    private fun unzip(bytes: ByteArray): Map<String, String> {
        val entries = LinkedHashMap<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory) {
                    entries[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                }
            }
        }
        return entries
    }

    private fun assertWellFormedXml(name: String, xml: String) {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = false
        val builder = factory.newDocumentBuilder()
        val doc = builder.parse(InputSource(StringReader(xml)))
        assertNotNull("$name debe tener un elemento raíz", doc.documentElement)
    }

    @Test
    fun `genera un paquete OOXML completo y bien formado`() {
        val report = ReportFixtures.report(ReportScope.DEPARTAMENTO, departmentId = "d1")
        val bytes = XlsxReportExporter.export(report)
        assertTrue(bytes.size > 1_000)
        assertEquals("PK", bytes.copyOfRange(0, 2).toString(Charsets.US_ASCII))

        val entries = unzip(bytes)
        assertEquals(
            setOf(
                "[Content_Types].xml",
                "_rels/.rels",
                "xl/workbook.xml",
                "xl/_rels/workbook.xml.rels",
                "xl/styles.xml",
                "xl/worksheets/sheet1.xml",
                "xl/worksheets/sheet2.xml"
            ),
            entries.keys
        )
        entries.forEach { (name, xml) -> assertWellFormedXml(name, xml) }

        val workbook = entries.getValue("xl/workbook.xml")
        assertTrue(workbook.contains("<sheet name=\"Resumen\" sheetId=\"1\" r:id=\"rId1\"/>"))
        assertTrue(workbook.contains("<sheet name=\"Movimientos\" sheetId=\"2\" r:id=\"rId2\"/>"))

        val rels = entries.getValue("xl/_rels/workbook.xml.rels")
        assertTrue(rels.contains("Target=\"worksheets/sheet1.xml\""))
        assertTrue(rels.contains("Target=\"worksheets/sheet2.xml\""))
        assertTrue(rels.contains("Target=\"styles.xml\""))

        val contentTypes = entries.getValue("[Content_Types].xml")
        assertTrue(contentTypes.contains("spreadsheetml.sheet.main+xml"))
        assertTrue(contentTypes.contains("spreadsheetml.styles+xml"))
    }

    @Test
    fun `la hoja resumen contiene iglesia totales simples firmas y nota legal`() {
        val report = ReportFixtures.report(ReportScope.DEPARTAMENTO, departmentId = "d1")
        val sheet = unzip(XlsxReportExporter.export(report)).getValue("xl/worksheets/sheet1.xml")

        assertTrue(sheet.contains(">Iglesia Central<"))
        assertTrue(sheet.contains(">Reporte por departamento<"))
        assertTrue(sheet.contains(">Alcance: Jóvenes<"))
        assertTrue(sheet.contains(">Período: 01/03/2025 al 31/03/2025<"))
        assertTrue(sheet.contains(">Saldo inicial<"))
        assertTrue(sheet.contains("<v>1040.00</v>"))
        assertTrue(sheet.contains("<v>500.00</v>"))
        assertTrue(sheet.contains("<v>200.00</v>"))
        assertTrue(sheet.contains("<v>1240.00</v>"))
        assertTrue(sheet.contains(">FIRMAS<"))
        assertTrue(sheet.contains(">Ana Admin (Administrador general)<"))
        assertTrue(sheet.contains(">Teso Jóvenes<"))
        assertTrue(sheet.contains(">Autorizado por<"))
        assertTrue(sheet.contains(">NOTA LEGAL<"))
        assertTrue(sheet.contains(">${ReportBuilder.LEGAL_NOTE}<"))
        assertFalse(sheet.contains(">RESUMEN POR CATEGORÍA"))
        assertFalse(sheet.contains(">RESUMEN POR FONDO"))
    }

    @Test
    fun `la hoja de movimientos incluye estados y escapa caracteres XML`() {
        val report = ReportFixtures.report(ReportScope.DEPARTAMENTO, departmentId = "d1")
        val sheet = unzip(XlsxReportExporter.export(report)).getValue("xl/worksheets/sheet2.xml")

        assertTrue(sheet.contains(">MOVIMIENTOS DEL PERÍODO · Jóvenes · 01/03/2025 al 31/03/2025<"))
        assertTrue(sheet.contains(">Fecha<"))
        assertTrue(sheet.contains(">Descripción<"))
        assertTrue(sheet.contains(">Responsable<"))
        assertTrue(sheet.contains(">Confirmado<"))
        assertTrue(sheet.contains(">Corregido<"))
        assertTrue(sheet.contains(">Anulado<"))
        assertTrue(sheet.contains(">MOV-2025-t1<"))
        assertTrue(sheet.contains(">MOV-2025-t3<"))
        assertTrue(sheet.contains(">MOV-2025-t4<"))

        // Descripción con comillas, punto y coma, salto de línea, & y < >.
        assertTrue(sheet.contains("Compra de &quot;materiales&quot;; urgente"))
        assertTrue(sheet.contains("segunda línea &amp; &lt;especial&gt;"))

        assertTrue(sheet.contains("<v>500.00</v>"))
        assertTrue(sheet.contains("<v>-200.00</v>"))
        assertTrue(sheet.contains("<v>-100.00</v>"))
        assertFalse(sheet.contains(" >"))
    }

    @Test
    fun `reporte por encargado no imprime saldos inicial ni final`() {
        val report = ReportFixtures.report(ReportScope.ENCARGADO, responsibleUserId = "u2", departmentId = null)
        val entries = unzip(XlsxReportExporter.export(report))
        val summary = entries.getValue("xl/worksheets/sheet1.xml")
        assertTrue(summary.contains(">Reporte por encargado<"))
        assertTrue(summary.contains(">Alcance: María López<"))
        assertFalse(summary.contains(">Saldo inicial<"))
        assertFalse(summary.contains(">Saldo final<"))
        assertTrue(summary.contains(">Entradas confirmadas<"))
        assertTrue(summary.contains("<v>300.00</v>"))
        assertTrue(summary.contains(">FIRMAS<"))
        val movements = entries.getValue("xl/worksheets/sheet2.xml")
        assertTrue(movements.contains(">MOV-2025-t2<"))
        assertTrue(movements.contains(">MOV-2025-t7<"))
        assertFalse(movements.contains(">MOV-2025-t1<"))
    }

    @Test
    fun `reporte vacio sigue siendo un xlsx valido con firmas`() {
        val empty = ReportBuilder.build(
            church = ReportFixtures.church,
            actor = ReportFixtures.admin,
            request = ReportFixtures.request(ReportScope.DEPARTAMENTO, departmentId = "d1"),
            rangeTransactions = emptyList(),
            priorTransactions = emptyList(),
            funds = ReportFixtures.funds,
            departments = ReportFixtures.departments,
            generatedAt = 1_743_520_000_000L
        )
        val entries = unzip(XlsxReportExporter.export(empty))
        entries.forEach { (name, xml) -> assertWellFormedXml(name, xml) }
        assertTrue(entries.getValue("xl/worksheets/sheet2.xml").contains(">No hay movimientos registrados en el período seleccionado.<"))
        assertTrue(entries.getValue("xl/worksheets/sheet1.xml").contains(">FIRMAS<"))
        assertTrue(entries.getValue("xl/worksheets/sheet1.xml").contains(">NOTA LEGAL<"))
    }
}
