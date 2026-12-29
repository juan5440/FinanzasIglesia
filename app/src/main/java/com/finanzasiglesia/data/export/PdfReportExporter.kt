package com.finanzasiglesia.data.export

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.finanzasiglesia.domain.model.TransactionStatus
import com.finanzasiglesia.domain.model.TransactionType
import com.finanzasiglesia.domain.report.ReportData
import com.finanzasiglesia.util.DateUtils
import com.finanzasiglesia.util.Money
import java.io.ByteArrayOutputStream

/**
 * Exportador PDF nativo (android.graphics.pdf.PdfDocument) en A4 horizontal.
 * Incluye encabezado, resumen financiero, tablas de categorías, fondos y movimientos,
 * bloque de firmas, nota legal y pie de página con numeración.
 */
object PdfReportExporter {
    private const val PAGE_W = 842
    private const val PAGE_H = 595
    private const val MARGIN = 28f
    private const val FOOTER_ZONE = 22f

    private val NAVY = Color.rgb(11, 37, 69)
    private val GOLD = Color.rgb(198, 162, 74)
    private val GREEN = Color.rgb(27, 127, 76)
    private val RED = Color.rgb(179, 38, 30)
    private val TEXT = Color.rgb(31, 41, 55)
    private val MUTED = Color.rgb(95, 106, 122)
    private val LINE = Color.rgb(208, 213, 221)
    private val LIGHT = Color.rgb(244, 246, 249)
    private val GOLD_LIGHT = Color.rgb(251, 243, 221)
    private val WHITE = Color.WHITE

    fun export(report: ReportData): ByteArray {
        val pdf = PdfDocument()
        val writer = Writer(pdf, report)
        writer.render()
        val out = ByteArrayOutputStream()
        pdf.writeTo(out)
        pdf.close()
        return out.toByteArray()
    }

    private class Row(val cells: List<String>, val colors: List<Int?> = emptyList())

    private class Writer(private val pdf: PdfDocument, private val report: ReportData) {
        private val contentW = PAGE_W - 2 * MARGIN
        private val bottomLimit = PAGE_H - MARGIN - FOOTER_ZONE
        private var pageNumber = 0
        private var page: PdfDocument.Page? = null
        private var canvas: Canvas? = null
        private var y = 0f

        private fun textPaint(color: Int = TEXT, size: Float = 8f, bold: Boolean = false, italic: Boolean = false): Paint =
            Paint().apply {
                isAntiAlias = true
                this.color = color
                textSize = size
                typeface = Typeface.create(
                    Typeface.SANS_SERIF,
                    when {
                        bold && italic -> Typeface.BOLD_ITALIC
                        bold -> Typeface.BOLD
                        italic -> Typeface.ITALIC
                        else -> Typeface.NORMAL
                    }
                )
            }

        private fun fillPaint(color: Int): Paint = Paint().apply {
            style = Paint.Style.FILL
            this.color = color
        }

        private val strokePaint: Paint = Paint().apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.6f
            color = LINE
        }

        fun render() {
            newPage()
            drawCoverHeader()
            drawSummaryBoxes()
            drawCategoryTable()
            drawFundTable()
            drawMovementsTable()
            drawSignaturesAndLegal()
            finishCurrentPage()
        }

        private fun newPage() {
            finishCurrentPage()
            pageNumber++
            val p = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create())
            page = p
            canvas = p.canvas
            val c = p.canvas
            c.drawRect(0f, 0f, PAGE_W.toFloat(), 22f, fillPaint(NAVY))
            c.drawRect(0f, 22f, PAGE_W.toFloat(), 24.5f, fillPaint(GOLD))
            c.drawText("FINANZAS IGLESIA", MARGIN, 15f, textPaint(WHITE, 9f, bold = true))
            val right = "Control financiero interno · Documento generado localmente"
            val rp = textPaint(WHITE, 7f)
            c.drawText(right, PAGE_W - MARGIN - rp.measureText(right), 14.5f, rp)
            y = 40f
        }

        private fun finishCurrentPage() {
            val p = page ?: return
            val c = canvas ?: return
            c.drawLine(MARGIN, PAGE_H - 22f, PAGE_W - MARGIN, PAGE_H - 22f, strokePaint)
            val left = "FINANZAS IGLESIA · ${report.church.name} · Documento de control interno (no sustituye la contabilidad formal)"
            c.drawText(fit(left, textPaint(MUTED, 6.5f), contentW - 80f), MARGIN, PAGE_H - 11f, textPaint(MUTED, 6.5f))
            val pageText = "Página $pageNumber"
            val pp = textPaint(MUTED, 6.5f)
            c.drawText(pageText, PAGE_W - MARGIN - pp.measureText(pageText), PAGE_H - 11f, pp)
            pdf.finishPage(p)
            page = null
            canvas = null
        }

        private fun ensure(height: Float) {
            if (y + height > bottomLimit) newPage()
        }

        private fun fit(text: String, paint: Paint, maxWidth: Float): String {
            if (maxWidth <= 0f) return ""
            val clean = text.replace('\n', ' ').trim()
            if (paint.measureText(clean) <= maxWidth) return clean
            var end = clean.length
            while (end > 1 && paint.measureText(clean.substring(0, end) + "…") > maxWidth) end--
            return clean.substring(0, maxOf(1, end)).trimEnd() + "…"
        }

        private fun wrap(text: String, paint: Paint, maxWidth: Float): List<String> {
            val lines = mutableListOf<String>()
            text.split('\n').forEach { paragraph ->
                var current = StringBuilder()
                paragraph.split(' ').filter { it.isNotEmpty() }.forEach { word ->
                    var w = word
                    while (paint.measureText(w) > maxWidth && w.length > 1) {
                        var cut = w.length
                        while (cut > 1 && paint.measureText(w.substring(0, cut)) > maxWidth) cut--
                        if (current.isNotEmpty()) {
                            lines += current.toString()
                            current = StringBuilder()
                        }
                        lines += w.substring(0, cut)
                        w = w.substring(cut)
                    }
                    if (current.isEmpty()) {
                        current.append(w)
                    } else if (paint.measureText(current.toString() + " " + w) <= maxWidth) {
                        current.append(' ').append(w)
                    } else {
                        lines += current.toString()
                        current = StringBuilder(w)
                    }
                }
                if (current.isNotEmpty()) lines += current.toString()
            }
            return if (lines.isEmpty()) listOf("") else lines
        }

        private fun drawCoverHeader() {
            val c = canvas ?: return
            c.drawText(fit(report.church.name, textPaint(NAVY, 15f, bold = true), contentW), MARGIN, y + 12f, textPaint(NAVY, 15f, bold = true))
            y += 21f
            c.drawText(report.title, MARGIN, y + 10f, textPaint(TEXT, 12f, bold = true))
            y += 17f
            val meta = textPaint(MUTED, 8.2f)
            c.drawText(fit("Alcance: ${report.scopeLabel}", meta, contentW), MARGIN, y + 8f, meta)
            y += 12f
            c.drawText(fit("Período: ${report.periodLabel}   ·   Tipo: ${report.presetLabel}", meta, contentW), MARGIN, y + 8f, meta)
            y += 12f
            c.drawText(
                fit("Generado: ${DateUtils.formatDateTime(report.generatedAt)}   ·   Usuario: ${report.generatedByName} (${report.generatedByRole})", meta, contentW),
                MARGIN, y + 8f, meta
            )
            y += 14f
            report.partialScopeNotice?.let { notice ->
                val np = textPaint(RED, 7.2f, italic = true)
                wrap("Aviso: $notice", np, contentW).forEach { line ->
                    c.drawText(line, MARGIN, y + 7f, np)
                    y += 9.5f
                }
            }
            y += 3f
            c.drawLine(MARGIN, y, PAGE_W - MARGIN, y, strokePaint)
            y += 8f
        }

        private fun drawSummaryBoxes() {
            val c = canvas ?: return
            val s = report.summary
            val boxes: List<Triple<String, String, Int>> = if (s.openingCents != null) {
                listOf(
                    Triple("SALDO INICIAL", Money.format(s.openingCents), NAVY),
                    Triple("INGRESOS", Money.format(s.incomeCents), GREEN),
                    Triple("EGRESOS", Money.format(s.expenseCents), RED),
                    Triple("SALDO FINAL", Money.format(s.closingCents ?: 0L), NAVY)
                )
            } else {
                listOf(
                    Triple("INGRESOS", Money.format(s.incomeCents), GREEN),
                    Triple("EGRESOS", Money.format(s.expenseCents), RED),
                    Triple("TRANSFERENCIAS RECIBIDAS", Money.format(s.transferInCents), NAVY),
                    Triple("TRANSFERENCIAS ENVIADAS", Money.format(s.transferOutCents), NAVY)
                )
            }
            val gap = 8f
            val boxW = (contentW - gap * 3) / 4f
            val boxH = 42f
            ensure(boxH + 24f)
            boxes.forEachIndexed { i, (label, value, color) ->
                val x = MARGIN + i * (boxW + gap)
                c.drawRect(x, y, x + boxW, y + boxH, fillPaint(LIGHT))
                c.drawRect(x, y, x + 3f, y + boxH, fillPaint(color))
                c.drawText(fit(label, textPaint(MUTED, 6.5f, bold = true), boxW - 14f), x + 9f, y + 12f, textPaint(MUTED, 6.5f, bold = true))
                c.drawText(fit(value, textPaint(color, 12.5f, bold = true), boxW - 14f), x + 9f, y + 31f, textPaint(color, 12.5f, bold = true))
            }
            y += boxH + 7f
            val counts = textPaint(MUTED, 7.2f)
            val countsText = "Movimientos en el período: ${s.confirmedCount} confirmados · ${s.correctedCount} corregidos (reemplazados) · ${s.annulledCount} anulados. " +
                "Solo los confirmados afectan los saldos. Las transferencias no son ingresos ni egresos de la iglesia."
            wrap(countsText, counts, contentW).forEach { line ->
                c.drawText(line, MARGIN, y + 7f, counts)
                y += 9f
            }
            y += 3f
        }

        private fun drawTable(title: String, headers: List<String>, widths: List<Float>, rightAligned: Set<Int>, rows: List<Row>, emptyMessage: String) {
            val c = canvas ?: return
            val titlePaint = textPaint(NAVY, 9.5f, bold = true)
            val headerPaint = textPaint(WHITE, 7.2f, bold = true)
            val cellPaint = textPaint(TEXT, 7.2f)
            val headerH = 16f
            val rowH = 14.5f

            fun drawHeader() {
                val cc = canvas ?: return
                cc.drawRect(MARGIN, y, MARGIN + contentW, y + headerH, fillPaint(NAVY))
                var x = MARGIN
                headers.forEachIndexed { i, h ->
                    val inner = widths[i] - 8f
                    val p = Paint(headerPaint)
                    val text = fit(h, p, inner)
                    val tx = if (i in rightAligned) x + widths[i] - 4f - p.measureText(text) else x + 4f
                    cc.drawText(text, tx, y + 11.2f, p)
                    x += widths[i]
                }
                y += headerH
            }

            ensure(36f)
            c.drawText(title, MARGIN, y + 9f, titlePaint)
            y += 14f
            if (rows.isEmpty()) {
                val p = textPaint(MUTED, 7.4f, italic = true)
                wrap(emptyMessage, p, contentW).forEach { line ->
                    ensure(11f)
                    canvas?.drawText(line, MARGIN, y + 8f, p)
                    y += 10f
                }
                y += 8f
                return
            }
            drawHeader()
            rows.forEachIndexed { rowIndex, row ->
                if (y + rowH > bottomLimit) {
                    newPage()
                    val cont = textPaint(NAVY, 8f, bold = true)
                    canvas?.drawText("$title (continuación)", MARGIN, y + 8f, cont)
                    y += 12f
                    drawHeader()
                }
                val cc = canvas ?: return
                if (rowIndex % 2 == 1) {
                    cc.drawRect(MARGIN, y, MARGIN + contentW, y + rowH, fillPaint(Color.rgb(248, 249, 251)))
                }
                var x = MARGIN
                row.cells.forEachIndexed { i, raw ->
                    val color = row.colors.getOrNull(i) ?: TEXT
                    val p = textPaint(color, 7.2f)
                    val text = fit(raw, p, widths[i] - 8f)
                    val tx = if (i in rightAligned) x + widths[i] - 4f - p.measureText(text) else x + 4f
                    cc.drawText(text, tx, y + 10.2f, p)
                    x += widths[i]
                }
                cc.drawLine(MARGIN, y + rowH, MARGIN + contentW, y + rowH, strokePaint)
                y += rowH
            }
            // Borde inferior marcado
            canvas?.drawLine(MARGIN, y, MARGIN + contentW, y, strokePaint)
            y += 12f
        }

        private fun drawCategoryTable() {
            val rows = report.categoryTotals.map { c ->
                Row(
                    cells = listOf(c.type.label, c.name, c.count.toString(), Money.format(c.totalCents)),
                    colors = listOf(if (c.type == TransactionType.INGRESO) GREEN else RED, TEXT, TEXT, TEXT)
                )
            }
            drawTable(
                title = "RESUMEN POR CATEGORÍA (solo movimientos confirmados)",
                headers = listOf("Tipo", "Categoría", "Cantidad", "Total"),
                widths = listOf(80f, 496f, 90f, 120f),
                rightAligned = setOf(2, 3),
                rows = rows,
                emptyMessage = "No hay ingresos ni egresos confirmados en el período seleccionado."
            )
        }

        private fun drawFundTable() {
            val rows = report.fundTotals.map { f ->
                Row(
                    cells = listOf(
                        f.departmentName, f.fundName, Money.format(f.incomeCents), Money.format(f.expenseCents),
                        Money.format(f.transferInCents), Money.format(f.transferOutCents), Money.format(f.netCents)
                    ),
                    colors = listOf(TEXT, TEXT, GREEN, RED, TEXT, TEXT, if (f.netCents < 0) RED else NAVY)
                )
            }
            drawTable(
                title = "RESUMEN POR FONDO (solo movimientos confirmados)",
                headers = listOf("Departamento", "Fondo", "Ingresos", "Egresos", "Transf. recibidas", "Transf. enviadas", "Efecto neto"),
                widths = listOf(122f, 178f, 84f, 84f, 104f, 104f, 110f),
                rightAligned = setOf(2, 3, 4, 5, 6),
                rows = rows,
                emptyMessage = "No hay fondos en el alcance de este reporte."
            )
        }

        private fun drawMovementsTable() {
            val widths = listOf(46f, 86f, 62f, 46f, 82f, 82f, 64f, 236f, 82f)
            val rows = report.transactions.map { t ->
                val confirmed = t.status == TransactionStatus.CONFIRMADO
                val amountColor = when {
                    !confirmed -> MUTED
                    t.type == TransactionType.INGRESO || t.type == TransactionType.TRANSFERENCIA_ENTRADA -> GREEN
                    else -> RED
                }
                val amountText = if (confirmed) Money.formatSigned(t.signedAmountCents) else Money.format(t.amountCents)
                val statusColor = when (t.status) {
                    TransactionStatus.CONFIRMADO -> GREEN
                    TransactionStatus.CORREGIDO -> MUTED
                    TransactionStatus.ANULADO -> RED
                }
                Row(
                    cells = listOf(
                        DateUtils.formatDate(t.date),
                        t.movementNumber,
                        t.type.label,
                        t.status.label,
                        t.departmentName,
                        t.fundName,
                        t.categoryName ?: "—",
                        if (t.beneficiary.isNullOrBlank()) t.description else "${t.description} · Beneficiario: ${t.beneficiary}",
                        amountText
                    ),
                    colors = listOf(TEXT, TEXT, TEXT, statusColor, TEXT, TEXT, TEXT, TEXT, amountColor)
                )
            }
            drawTable(
                title = "DETALLE DE MOVIMIENTOS (incluye corregidos y anulados para trazabilidad)",
                headers = listOf("Fecha", "N.º movimiento", "Tipo", "Estado", "Departamento", "Fondo", "Categoría", "Descripción", "Monto"),
                widths = widths,
                rightAligned = setOf(8),
                rows = rows,
                emptyMessage = "No hay movimientos registrados en el período seleccionado."
            )
        }

        private fun drawSignaturesAndLegal() {
            ensure(118f)
            val c = canvas ?: return
            val colW = contentW / 3f
            val labelPaint = textPaint(NAVY, 7.6f, bold = true)
            val namePaint = textPaint(TEXT, 7.6f)
            val titles = listOf("Elaborado por", "Revisado por", "Autorizado por")
            val names = listOf(report.elaboratedBy, report.reviewedBy, report.authorizedBy)
            val baseY = y + 16f
            titles.forEachIndexed { i, title ->
                val x = MARGIN + i * colW
                c.drawText(title, x, baseY, labelPaint)
                c.drawLine(x, baseY + 26f, x + colW - 24f, baseY + 26f, strokePaint)
                val name = names[i]
                if (!name.isNullOrBlank()) {
                    c.drawText(fit(name, namePaint, colW - 24f), x, baseY + 37f, namePaint)
                } else {
                    c.drawText("Nombre y firma", x, baseY + 37f, textPaint(MUTED, 6.8f, italic = true))
                }
            }
            y = baseY + 48f

            ensure(52f)
            val cc = canvas ?: return
            cc.drawRect(MARGIN, y, MARGIN + contentW, y + 12.5f, fillPaint(GOLD_LIGHT))
            cc.drawText("NOTA LEGAL Y ALCANCE DEL DOCUMENTO", MARGIN + 5f, y + 9f, textPaint(NAVY, 7.2f, bold = true))
            y += 16f
            val notePaint = textPaint(MUTED, 6.6f)
            wrap(report.legalNote, notePaint, contentW).forEach { line ->
                ensure(9f)
                canvas?.drawText(line, MARGIN, y + 6.5f, notePaint)
                y += 8.6f
            }
            ensure(10f)
            val ts = textPaint(MUTED, 6.2f)
            val stamp = "Documento generado por FINANZAS IGLESIA v${report.let { runCatching { com.finanzasiglesia.BuildConfig.VERSION_NAME }.getOrDefault("1.0.0") }} · ${DateUtils.formatDateTime(report.generatedAt)}"
            canvas?.drawText(fit(stamp, ts, contentW), MARGIN, y + 7f, ts)
            y += 10f
        }
    }
}
