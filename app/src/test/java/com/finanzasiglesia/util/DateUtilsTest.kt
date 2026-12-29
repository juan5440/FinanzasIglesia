package com.finanzasiglesia.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DateUtilsTest {

    @Test
    fun `los limites del dia contable son medianoche UTC`() {
        val day = LocalDate.of(2025, 3, 15)
        val start = DateUtils.startOfDayUtc(day)
        val end = DateUtils.endOfDayUtc(day)
        assertEquals(1_741_996_800_000L, start)
        assertEquals(start + 86_400_000L - 1, end)
        assertEquals(day, DateUtils.toLocalDate(start))
        assertEquals(day, DateUtils.toLocalDate(end))
    }

    @Test
    fun `rangos de mes semana y anio`() {
        assertEquals(
            LocalDate.of(2024, 2, 1) to LocalDate.of(2024, 2, 29),
            DateUtils.monthRange(LocalDate.of(2024, 2, 10))
        )
        assertEquals(
            LocalDate.of(2025, 2, 1) to LocalDate.of(2025, 2, 28),
            DateUtils.monthRange(LocalDate.of(2025, 2, 10))
        )
        // 16 de marzo de 2025 es domingo: la semana contable empieza el lunes 10.
        assertEquals(
            LocalDate.of(2025, 3, 10) to LocalDate.of(2025, 3, 16),
            DateUtils.weekRange(LocalDate.of(2025, 3, 16))
        )
        // 10 de marzo de 2025 es lunes.
        assertEquals(
            LocalDate.of(2025, 3, 10) to LocalDate.of(2025, 3, 16),
            DateUtils.weekRange(LocalDate.of(2025, 3, 10))
        )
        assertEquals(
            LocalDate.of(2025, 1, 1) to LocalDate.of(2025, 12, 31),
            DateUtils.yearRange(2025)
        )
    }

    @Test
    fun `formato y analisis de fechas`() {
        val day = LocalDate.of(2025, 3, 15)
        val millis = DateUtils.startOfDayUtc(day)
        assertEquals("2025-03-15", DateUtils.formatIsoDate(millis))
        assertEquals("15/03/2025", DateUtils.formatDate(millis))
        assertEquals("15/03/2025", DateUtils.displayDate(day))
        assertEquals(day, DateUtils.parseIsoDate("2025-03-15"))
        assertNull(DateUtils.parseIsoDate("15/03/2025"))
        assertEquals(day, DateUtils.parseDisplayDate("15/03/2025"))
        assertNull(DateUtils.parseDisplayDate("2025-03-15"))
        assertEquals("15/03/2025", DateUtils.formatPeriod(day, day))
        assertEquals("15/03/2025 al 31/03/2025", DateUtils.formatPeriod(day, LocalDate.of(2025, 3, 31)))
    }

    @Test
    fun `etiquetas en espaniol`() {
        assertTrue(DateUtils.formatMonthShort(1).startsWith("Ene"))
        assertTrue(DateUtils.formatMonthShort(12).startsWith("Dic"))
        val label = DateUtils.formatMonthYear(DateUtils.startOfDayUtc(LocalDate.of(2025, 3, 1)) + 12 * 3_600_000L)
        assertTrue(label.contains("2025"))
        assertTrue(label.lowercase().contains("mar"))
    }
}
