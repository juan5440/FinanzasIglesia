package com.finanzasiglesia.data.export

import com.finanzasiglesia.domain.model.TransactionStatus
import com.finanzasiglesia.domain.report.ReportData
import com.finanzasiglesia.util.DateUtils
import com.finanzasiglesia.util.Money
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Generador OOXML (.xlsx) propio, sin dependencias externas.
 * Contiene dos hojas: "Resumen" y "Movimientos". Los importes se escriben como números con formato de moneda.
 */
object XlsxReportExporter {

    fun export(report: ReportData): ByteArray {
        val resumen = buildResumenSheet(report)
        val movimientos = buildMovimientosSheet(report)
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun put(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            put("[Content_Types].xml", CONTENT_TYPES)
            put("_rels/.rels", ROOT_RELS)
            put("xl/workbook.xml", WORKBOOK)
            put("xl/_rels/workbook.xml.rels", WORKBOOK_RELS)
            put("xl/styles.xml", STYLES)
            put("xl/worksheets/sheet1.xml", resumen)
            put("xl/worksheets/sheet2.xml", movimientos)
        }
        return out.toByteArray()
    }

    // ---------- Hoja Resumen ----------

    private fun buildResumenSheet(report: ReportData): String {
        val sheet = Sheet(listOf(34.0, 26.0, 16.0, 16.0, 18.0, 18.0, 18.0))
        sheet.row(text(report.church.name, ST_TITLE))
        sheet.row(text("FINANZAS IGLESIA · Control financiero interno · Documento generado localmente", ST_NOTE))
        sheet.row(text(report.title, ST_SECTION_PLAIN))
        sheet.row(text("Alcance: ${report.scopeLabel}", ST_PLAIN))
        sheet.row(text("Período: ${report.periodLabel} (${report.presetLabel})", ST_PLAIN))
        sheet.row(text("Generado: ${DateUtils.formatDateTime(report.generatedAt)} por ${report.generatedByName} (${report.generatedByRole})", ST_PLAIN))
        report.partialScopeNotice?.let { sheet.row(text("Aviso: $it", ST_NOTE)) }
        sheet.blank()

        sheet.row(text("RESUMEN FINANCIERO", ST_SECTION))
        sheet.row(text("Concepto", ST_HEADER), text("Valor", ST_HEADER))
        val s = report.summary
        s.openingCents?.let { sheet.row(text("Saldo inicial", ST_LABEL), money(it)) }
        sheet.row(text("Ingresos confirmados", ST_LABEL), money(s.incomeCents))
        sheet.row(text("Egresos confirmados", ST_LABEL), money(s.expenseCents))
        sheet.row(text("Transferencias recibidas", ST_LABEL), money(s.transferInCents))
        sheet.row(text("Transferencias enviadas", ST_LABEL), money(s.transferOutCents))
        s.netCents?.let { sheet.row(text("Efecto neto del período", ST_LABEL), money(it)) }
        s.closingCents?.let { sheet.row(text("Saldo final", ST_LABEL), money(it)) }
        sheet.row(text("Movimientos confirmados", ST_LABEL), integer(s.confirmedCount.toLong()))
        sheet.row(text("Movimientos corregidos (reemplazados, no afectan saldo)", ST_LABEL), integer(s.correctedCount.toLong()))
        sheet.row(text("Movimientos anulados (no afectan saldo)", ST_LABEL), integer(s.annulledCount.toLong()))
        sheet.blank()

        sheet.row(text("RESUMEN POR CATEGORÍA (SOLO CONFIRMADOS)", ST_SECTION))
        sheet.row(text("Tipo", ST_HEADER), text("Categoría", ST_HEADER), text("Cantidad", ST_HEADER), text("Total USD", ST_HEADER))
        if (report.categoryTotals.isEmpty()) {
            sheet.row(text("Sin movimientos confirmados en el período.", ST_NOTE))
        } else {
            report.categoryTotals.forEach { c ->
                sheet.row(text(c.type.label, ST_CELL), text(c.name, ST_CELL), integer(c.count.toLong()), money(c.totalCents))
            }
        }
        sheet.blank()

        sheet.row(text("RESUMEN POR FONDO (SOLO CONFIRMADOS)", ST_SECTION))
        sheet.row(
            text("Departamento", ST_HEADER), text("Fondo", ST_HEADER), text("Ingresos", ST_HEADER),
            text("Egresos", ST_HEADER), text("Transf. recibidas", ST_HEADER), text("Transf. enviadas", ST_HEADER),
            text("Efecto neto", ST_HEADER)
        )
        if (report.fundTotals.isEmpty()) {
            sheet.row(text("Sin fondos en el alcance del reporte.", ST_NOTE))
        } else {
            report.fundTotals.forEach { f ->
                sheet.row(
                    text(f.departmentName, ST_CELL), text(f.fundName, ST_CELL), money(f.incomeCents), money(f.expenseCents),
                    money(f.transferInCents), money(f.transferOutCents), money(f.netCents)
                )
            }
        }
        sheet.blank()

        sheet.row(text("FIRMAS", ST_SECTION))
        sheet.row(text("Elaborado por", ST_LABEL), text(report.elaboratedBy, ST_CELL))
        sheet.row(text("Revisado por", ST_LABEL), text(report.reviewedBy.orEmpty(), ST_CELL))
        sheet.row(text("Autorizado por", ST_LABEL), text(report.authorizedBy.orEmpty(), ST_CELL))
        sheet.blank()

        sheet.row(text("NOTA LEGAL", ST_SECTION))
        sheet.row(text(report.legalNote, ST_NOTE))
        sheet.row(text("Los movimientos con estado Corregido o Anulado se muestran en la hoja Movimientos para fines de trazabilidad, pero no afectan los saldos.", ST_NOTE))
        return sheet.build()
    }

    // ---------- Hoja Movimientos ----------

    private fun buildMovimientosSheet(report: ReportData): String {
        val sheet = Sheet(listOf(12.0, 24.0, 22.0, 12.0, 26.0, 26.0, 22.0, 44.0, 24.0, 16.0, 26.0, 16.0, 18.0))
        sheet.row(text("MOVIMIENTOS DEL PERÍODO · ${report.scopeLabel} · ${report.periodLabel}", ST_SECTION_PLAIN))
        sheet.row(
            text("Fecha", ST_HEADER), text("N.º movimiento", ST_HEADER), text("Tipo", ST_HEADER), text("Estado", ST_HEADER),
            text("Departamento", ST_HEADER), text("Fondo", ST_HEADER), text("Categoría", ST_HEADER), text("Descripción", ST_HEADER),
            text("Beneficiario", ST_HEADER), text("N.º comprobante", ST_HEADER), text("Responsable", ST_HEADER),
            text("Monto USD", ST_HEADER), text("Efecto en saldo USD", ST_HEADER)
        )
        report.transactions.forEach { t ->
            val effect = if (t.status == TransactionStatus.CONFIRMADO) t.signedAmountCents else 0L
            sheet.row(
                text(DateUtils.formatDate(t.date), ST_CELL),
                text(t.movementNumber, ST_CELL),
                text(t.type.label, ST_CELL),
                text(t.status.label, ST_CELL),
                text(t.departmentName, ST_CELL),
                text(t.fundName, ST_CELL),
                text(t.categoryName ?: "—", ST_CELL),
                text(t.description, ST_CELL),
                text(t.beneficiary.orEmpty(), ST_CELL),
                text(t.receiptNumber.orEmpty(), ST_CELL),
                text(t.responsibleName, ST_CELL),
                money(t.amountCents),
                moneySigned(effect)
            )
        }
        if (report.transactions.isEmpty()) {
            sheet.row(text("No hay movimientos registrados en el período seleccionado.", ST_NOTE))
        }
        return sheet.build()
    }

    // ---------- Celdas y hoja ----------

    private const val ST_PLAIN = 0
    private const val ST_TITLE = 1
    private const val ST_HEADER = 2
    private const val ST_CELL = 3
    private const val ST_MONEY = 4
    private const val ST_LABEL_BOLD = 5
    private const val ST_MONEY_TOTAL = 6
    private const val ST_SECTION = 7
    private const val ST_NOTE = 8
    private const val ST_LABEL = 9
    private const val ST_INTEGER = 11
    private const val ST_SECTION_PLAIN = 13

    private data class Cell(val isNumber: Boolean, val value: String, val style: Int)

    private fun text(value: String, style: Int): Cell = Cell(false, value, style)
    private fun money(cents: Long): Cell = Cell(true, Money.centsToDecimal(cents).toPlainString(), ST_MONEY)
    private fun moneySigned(cents: Long): Cell = Cell(true, BigDecimal.valueOf(cents, 2).toPlainString(), ST_MONEY)
    private fun integer(value: Long): Cell = Cell(true, value.toString(), ST_INTEGER)

    private class Sheet(private val widths: List<Double>) {
        private val rowsXml = StringBuilder()
        private var rowNumber = 0
        private var maxCols = 0

        fun row(vararg cells: Cell) {
            rowNumber++
            maxCols = maxOf(maxCols, cells.size)
            rowsXml.append("<row r=\"$rowNumber\">")
            cells.forEachIndexed { index, cell ->
                val ref = "${colName(index)}$rowNumber"
                if (cell.isNumber) {
                    rowsXml.append("<c r=\"$ref\" s=\"${cell.style}\"><v>${cell.value}</v></c>")
                } else {
                    rowsXml.append("<c r=\"$ref\" s=\"${cell.style}\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${xml(cell.value)}</t></is></c>")
                }
            }
            rowsXml.append("</row>")
        }

        fun blank() {
            rowNumber++
        }

        fun build(): String {
            val cols = StringBuilder("<cols>")
            widths.forEachIndexed { i, w ->
                cols.append("<col min=\"${i + 1}\" max=\"${i + 1}\" width=\"$w\" customWidth=\"1\"/>")
            }
            cols.append("</cols>")
            return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">" +
                "<sheetViews><sheetView workbookViewId=\"0\"/></sheetViews>" +
                cols + "<sheetData>" + rowsXml + "</sheetData></worksheet>"
        }
    }

    private fun colName(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.insert(0, ('A' + (n % 26)))
            n = n / 26 - 1
        }
        return sb.toString()
    }

    private fun xml(value: String): String {
        val clean = buildString(value.length) {
            value.forEach { ch ->
                if (ch == '\t' || ch == '\n' || ch == '\r' || ch.code >= 0x20) append(ch)
            }
        }
        return clean.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            .replace("\"", "&quot;").replace("'", "&apos;")
    }

    private const val STYLES = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
<numFmts count="1"><numFmt numFmtId="164" formatCode="#,##0.00"/></numFmts>
<fonts count="5">
<font><sz val="11"/><color rgb="FF1F2937"/><name val="Calibri"/></font>
<font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
<font><b/><sz val="14"/><color rgb="FF0B2545"/><name val="Calibri"/></font>
<font><b/><sz val="11"/><color rgb="FF0B2545"/><name val="Calibri"/></font>
<font><i/><sz val="9"/><color rgb="FF4B5563"/><name val="Calibri"/></font>
</fonts>
<fills count="5">
<fill><patternFill patternType="none"/></fill>
<fill><patternFill patternType="gray125"/></fill>
<fill><patternFill patternType="solid"><fgColor rgb="FF0B2545"/><bgColor indexed="64"/></patternFill></fill>
<fill><patternFill patternType="solid"><fgColor rgb="FFF2F4F7"/><bgColor indexed="64"/></patternFill></fill>
<fill><patternFill patternType="solid"><fgColor rgb="FFFAF0D7"/><bgColor indexed="64"/></patternFill></fill>
</fills>
<borders count="2">
<border><left/><right/><top/><bottom/><diagonal/></border>
<border><left style="thin"><color rgb="FFD0D5DD"/></left><right style="thin"><color rgb="FFD0D5DD"/></right><top style="thin"><color rgb="FFD0D5DD"/></top><bottom style="thin"><color rgb="FFD0D5DD"/></bottom><diagonal/></border>
</borders>
<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
<cellXfs count="14">
<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
<xf numFmtId="0" fontId="2" fillId="0" borderId="0" xfId="0" applyFont="1"/>
<xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
<xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment vertical="center" wrapText="0"/></xf>
<xf numFmtId="164" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
<xf numFmtId="0" fontId="3" fillId="0" borderId="0" xfId="0" applyFont="1"/>
<xf numFmtId="164" fontId="3" fillId="4" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1"><alignment horizontal="right"/></xf>
<xf numFmtId="0" fontId="3" fillId="4" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1"/>
<xf numFmtId="0" fontId="4" fillId="0" borderId="0" xfId="0" applyFont="1" applyAlignment="1"><alignment wrapText="1" vertical="top"/></xf>
<xf numFmtId="0" fontId="3" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1"/>
<xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment horizontal="right"/></xf>
<xf numFmtId="1" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right"/></xf>
<xf numFmtId="0" fontId="3" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center"/></xf>
<xf numFmtId="0" fontId="3" fillId="0" borderId="0" xfId="0" applyFont="1"/>
</cellXfs>
<cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles>
</styleSheet>"""

    private const val CONTENT_TYPES = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
<Default Extension="xml" ContentType="application/xml"/>
<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
<Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
<Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""

    private const val ROOT_RELS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private const val WORKBOOK = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
<sheets><sheet name="Resumen" sheetId="1" r:id="rId1"/><sheet name="Movimientos" sheetId="2" r:id="rId2"/></sheets>
</workbook>"""

    private const val WORKBOOK_RELS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
<Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""
}
