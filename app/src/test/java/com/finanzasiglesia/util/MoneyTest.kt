package com.finanzasiglesia.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyTest {

    @Test
    fun `parsea formatos usuales de dolares a centavos`() {
        assertEquals(123_456L, Money.parseToCents("1,234.56"))
        assertEquals(123_456L, Money.parseToCents("1234.56"))
        assertEquals(123_456L, Money.parseToCents("$1,234.56"))
        assertEquals(150L, Money.parseToCents("1,50"))
        assertEquals(150L, Money.parseToCents("1.50"))
        assertEquals(1250L, Money.parseToCents("12.5"))
        assertEquals(0L, Money.parseToCents("0"))
        assertEquals(0L, Money.parseToCents("0.00"))
        assertEquals(123_456_789L, Money.parseToCents("1,234,567.89"))
    }

    @Test
    fun `interpreta punto con tres digitos como separador de miles`() {
        assertEquals(100_000L, Money.parseToCents("1.000"))
        assertEquals(100_000_000L, Money.parseToCents("1.000.000"))
        assertEquals(100_050L, Money.parseToCents("1,000.50"))
        assertEquals(1_234_500L, Money.parseToCents("12.345"))
    }

    @Test
    fun `rechaza entradas invalidas sin lanzar excepciones`() {
        assertNull(Money.parseToCents(""))
        assertNull(Money.parseToCents("   "))
        assertNull(Money.parseToCents("abc"))
        assertNull(Money.parseToCents("-5"))
        assertNull(Money.parseToCents("12.3456"))
        assertNull(Money.parseToCents("12."))
        assertNull(Money.parseToCents("12,"))
        assertNull(Money.parseToCents("1.234,56"))
        assertNull(Money.parseToCents("1,23,45"))
        assertNull(Money.parseToCents("1.2.3"))
    }

    @Test
    fun `formatea y convierte centavos sin perder precision`() {
        assertEquals("1234.56", Money.centsToPlain(123_456L))
        assertEquals("0.05", Money.centsToPlain(5L))
        assertEquals("-12.30", Money.centsToPlain(-1230L))
        assertEquals("123456789012345.67", Money.centsToPlain(12_345_678_901_234_567L))
        assertEquals("$1,234.56", Money.format(123_456L))
        assertEquals("+$1.50", Money.formatSigned(150L))
        assertEquals("\u2212" + "$" + "1.50", Money.formatSigned(-150L))
    }
}
