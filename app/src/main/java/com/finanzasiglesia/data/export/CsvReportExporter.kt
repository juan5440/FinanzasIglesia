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
        line("Generado por", "${report.generatedByName} (${report.generatedByRole})")
        report.partialScopeNotice?.let { line("Aviso", it) }
        blank()

        line("RESUMEN")
        line("Concepto", "Monto USD")
        val s = report.summary
        s.openingCents?.let { line("Saldo inicial", Money.centsToPlain(it)) }
        line("Entradas confirmadas", Money.centsToPlain(s.incomeCents))
        line("Salidas confirmadas", Money.centsToPlain(s.expenseCents))
        if (s.transferInCents != 0L || s.transferOutCents != 0L) {
            line("Otros movimientos (transferencias)", signedPlain(s.transferInCents - s.transferOutCents))
        }
        s.closingCents?.let { line("Saldo final", Money.centsToPlain(it)) }
        blank()

        line("MOVIMIENTOS DEL PERÍODO")
        line("Fecha", "N.º movimiento", "Tipo", "Estado", "Descripción", "Responsable", "Monto USD")
        report.transactions.forEach { t ->
            line(
                DateUtils.formatDate(t.date),
                t.movementNumber,
                t.type.label,
                t.status.label,
                t.description,
                t.responsibleName,
                if (t.status == TransactionStatus.CONFIRMADO) signedPlain(t.signedAmountCents)
                else Money.centsToPlain(t.amountCents)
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
