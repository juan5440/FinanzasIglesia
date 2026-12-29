package com.finanzasiglesia.data.export

import com.finanzasiglesia.domain.model.TransactionStatus
import com.finanzasiglesia.domain.report.ReportData
import com.finanzasiglesia.util.DateUtils
import com.finanzasiglesia.util.Money
import java.math.BigDecimal

/** Exporta el reporte a CSV UTF-8 con BOM y separador punto y coma (compatible con Excel en español). */
object CsvReportExporter {
    private const val SEP = ";"

    fun export(report: ReportData): ByteArray {
        val sb = StringBuilder()
        fun line(vararg cells: String) {
            sb.append(cells.joinToString(SEP) { escape(it) }).append("\r\n")
        }
        fun blank() = sb.append("\r\n")

        line("FINANZAS IGLESIA - REPORTE FINANCIERO")
        line("Iglesia", report.church.name)
        line("Reporte", report.title)
        line("Alcance", report.scopeLabel)
        line("Período", report.periodLabel)
        line("Tipo de período", report.presetLabel)
        line("Generado", DateUtils.formatDateTime(report.generatedAt))
        line("Generado por", "${report.generatedByName} (${report.generatedByRole})")
        report.partialScopeNotice?.let { line("Aviso", it) }
        blank()

        line("RESUMEN FINANCIERO")
        line("Concepto", "Monto USD")
        val s = report.summary
        s.openingCents?.let { line("Saldo inicial", Money.centsToPlain(it)) }
        line("Ingresos confirmados", Money.centsToPlain(s.incomeCents))
        line("Egresos confirmados", Money.centsToPlain(s.expenseCents))
        line("Transferencias recibidas", Money.centsToPlain(s.transferInCents))
        line("Transferencias enviadas", Money.centsToPlain(s.transferOutCents))
        s.netCents?.let { line("Efecto neto del período", signedPlain(it)) }
        s.closingCents?.let { line("Saldo final", Money.centsToPlain(it)) }
        line("Movimientos confirmados", s.confirmedCount.toString())
        line("Movimientos corregidos (reemplazados)", s.correctedCount.toString())
        line("Movimientos anulados", s.annulledCount.toString())
        blank()

        line("RESUMEN POR CATEGORÍA (SOLO CONFIRMADOS)")
        line("Tipo", "Categoría", "Cantidad", "Total USD")
        if (report.categoryTotals.isEmpty()) {
            line("Sin movimientos confirmados en el período")
        } else {
            report.categoryTotals.forEach { c ->
                line(c.type.label, c.name, c.count.toString(), Money.centsToPlain(c.totalCents))
            }
        }
        blank()

        line("RESUMEN POR FONDO (SOLO CONFIRMADOS)")
        line("Departamento", "Fondo", "Ingresos USD", "Egresos USD", "Transferencias recibidas USD", "Transferencias enviadas USD", "Efecto neto USD")
        if (report.fundTotals.isEmpty()) {
            line("Sin fondos en el alcance del reporte")
        } else {
            report.fundTotals.forEach { f ->
                line(
                    f.departmentName, f.fundName, Money.centsToPlain(f.incomeCents), Money.centsToPlain(f.expenseCents),
                    Money.centsToPlain(f.transferInCents), Money.centsToPlain(f.transferOutCents), signedPlain(f.netCents)
                )
            }
        }
        blank()

        line("DETALLE DE MOVIMIENTOS (INCLUYE CORREGIDOS Y ANULADOS; SOLO LOS CONFIRMADOS AFECTAN SALDOS)")
        line(
            "Fecha", "N.º movimiento", "Tipo", "Estado", "Departamento", "Fondo", "Categoría", "Descripción",
            "Beneficiario", "N.º comprobante", "Responsable", "Monto USD", "Efecto en saldo USD"
        )
        report.transactions.forEach { t ->
            val effectCents = if (t.status == TransactionStatus.CONFIRMADO) t.signedAmountCents else 0L
            line(
                DateUtils.formatDate(t.date),
                t.movementNumber,
                t.type.label,
                t.status.label,
                t.departmentName,
                t.fundName,
                t.categoryName ?: "",
                t.description,
                t.beneficiary.orEmpty(),
                t.receiptNumber.orEmpty(),
                t.responsibleName,
                Money.centsToPlain(t.amountCents),
                signedPlain(effectCents)
            )
        }
        blank()

        line("FIRMAS")
        line("Elaborado por", report.elaboratedBy)
        line("Revisado por", report.reviewedBy.orEmpty())
        line("Autorizado por", report.authorizedBy.orEmpty())
        blank()
        line("NOTA LEGAL")
        line(report.legalNote)

        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        return bom + sb.toString().toByteArray(Charsets.UTF_8)
    }

    private fun signedPlain(cents: Long): String =
        BigDecimal.valueOf(cents, 2).toPlainString()

    private fun escape(value: String): String {
        val needsQuotes = value.any { it == ';' || it == '"' || it == '\n' || it == '\r' }
        val safe = value.replace("\r\n", " ").replace("\n", " ").replace("\r", " ")
        return if (needsQuotes) "\"${safe.replace("\"", "\"\"")}\"" else safe
    }
}
