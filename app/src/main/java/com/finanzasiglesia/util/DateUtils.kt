package com.finanzasiglesia.util

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/**
 * Fechas contables: se guardan como medianoche UTC del día elegido.
 * La presentación usa la zona horaria de El Salvador.
 */
object DateUtils {
    val EL_SALVADOR: ZoneId = ZoneId.of("America/El_Salvador")
    private val iso = DateTimeFormatter.ISO_LOCAL_DATE
    private val displayDate = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale("es", "SV"))
    private val displayDateTime = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale("es", "SV"))
    private val monthYear = DateTimeFormatter.ofPattern("MMMM yyyy", Locale("es", "SV"))
    private val monthShort = DateTimeFormatter.ofPattern("MMM", Locale("es", "SV"))

    fun today(): LocalDate = LocalDate.now(EL_SALVADOR)

    /** Medianoche UTC del día contable. */
    fun startOfDayUtc(date: LocalDate): Long =
        date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    /** Último milisegundo del día contable. */
    fun endOfDayUtc(date: LocalDate): Long =
        date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() - 1

    fun toLocalDate(epochUtcDay: Long): LocalDate =
        Instant.ofEpochMilli(epochUtcDay).atZone(ZoneOffset.UTC).toLocalDate()

    fun formatDate(epochMillis: Long): String =
        toLocalDate(epochMillis).format(displayDate)

    fun formatIsoDate(epochMillis: Long): String = toLocalDate(epochMillis).format(iso)

    fun formatDateTime(epochMillis: Long): String =
        Instant.ofEpochMilli(epochMillis).atZone(EL_SALVADOR).format(displayDateTime)

    fun formatDateTimeUtc(epochMillis: Long): String =
        Instant.ofEpochMilli(epochMillis).atZone(ZoneOffset.UTC).format(displayDateTime) + " UTC"

    fun formatMonthYear(epochMillis: Long): String =
        Instant.ofEpochMilli(epochMillis).atZone(EL_SALVADOR).format(monthYear)

    fun formatMonthShort(month: Int): String =
        LocalDate.of(2024, month, 1).format(monthShort).replace(".", "").replaceFirstChar { it.uppercase() }

    fun parseIsoDate(text: String): LocalDate? = try {
        LocalDate.parse(text, iso)
    } catch (_: Exception) {
        null
    }

    fun parseDisplayDate(text: String): LocalDate? = try {
        LocalDate.parse(text.trim(), displayDate)
    } catch (_: Exception) {
        null
    }

    fun displayDate(date: LocalDate): String = date.format(displayDate)

    fun monthRange(date: LocalDate): Pair<LocalDate, LocalDate> =
        date.withDayOfMonth(1) to date.with(TemporalAdjusters.lastDayOfMonth())

    fun weekRange(date: LocalDate): Pair<LocalDate, LocalDate> {
        val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return monday to monday.plusDays(6)
    }

    fun yearRange(year: Int): Pair<LocalDate, LocalDate> = LocalDate.of(year, 1, 1) to LocalDate.of(year, 12, 31)

    fun formatPeriod(start: LocalDate, end: LocalDate): String =
        if (start == end) displayDate(start) else "${displayDate(start)} al ${displayDate(end)}"

    fun nowMillis(): Long = System.currentTimeMillis()

    fun localDateTimeNow(): LocalDateTime = LocalDateTime.now(EL_SALVADOR)
}
