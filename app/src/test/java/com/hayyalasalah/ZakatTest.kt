package com.hayyalasalah

import com.hayyalasalah.zakat.Zakat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZakatTest {
    private fun egp(n: Long) = n * 100

    @Test fun nisabIs85GramsOf21AndDebtsAreDeducted() {
        // سعر عيار 21 = 4,000 ج → النصاب 340,000
        val r = Zakat.calc(Zakat.Input(gold21Price = egp(4_000), cash = egp(50_000), bank = egp(300_000), trade = egp(10_000), debts = egp(20_000)))
        assertEquals(egp(340_000), r.nisab)
        assertEquals(egp(340_000), r.total)
        assertTrue(r.reached)
        assertEquals(egp(8_500), r.due)
    }

    @Test fun belowNisabNoZakat() {
        val r = Zakat.calc(Zakat.Input(gold21Price = egp(4_000), cash = egp(339_999)))
        assertFalse(r.reached)
        assertEquals(0L, r.due)
    }

    @Test fun savingsGoldByKarat() {
        // 21 جرام عيار 24 = قيمة 24 جرام عيار 21
        val r = Zakat.calc(Zakat.Input(gold21Price = egp(4_000), goldMg = 21_000, goldKarat = 24))
        assertEquals(egp(96_000), r.goldValue)
    }

    @Test fun parsing() {
        assertEquals(egp(1_500) + 50, Zakat.parseMoney("١٬٥٠٠٫٥".replace("٬", ",")))
        assertEquals(12_500L, Zakat.parseGrams("12.5"))
        assertEquals(null, Zakat.parseMoney("-5"))
        assertEquals("1,234.05", Zakat.money(123_405))
    }
}
