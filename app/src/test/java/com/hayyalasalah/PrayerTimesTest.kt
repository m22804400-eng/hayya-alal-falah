package com.hayyalasalah

import com.hayyalasalah.prayer.Prayer
import com.hayyalasalah.prayer.PrayerTimes
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs

class PrayerTimesTest {
    private val cairo = ZoneId.of("Africa/Cairo")

    private fun near(expected: String, actual: LocalTime, tol: Int = 3) {
        val e = LocalTime.parse(expected)
        val diff = abs(actual.toSecondOfDay() - e.toSecondOfDay()) / 60
        assertTrue("متوقع حوالي $expected وطلع $actual", diff <= tol)
    }

    @Test fun cairoWinter() {
        // القاهرة 28 نوفمبر 2026 (الهيئة المصرية): تقريبًا 4:58 / 6:28 / 11:43 / 2:35 / 4:57 / 6:16
        val t = PrayerTimes.forDate(LocalDate.of(2026, 11, 28), 30.0444, 31.2357, cairo).mapValues { it.value.toLocalTime() }
        near("04:58", t.getValue(Prayer.FAJR))
        near("06:28", t.getValue(Prayer.SUNRISE), 4)
        near("11:43", t.getValue(Prayer.DHUHR), 2)
        near("14:35", t.getValue(Prayer.ASR))
        near("16:57", t.getValue(Prayer.MAGHRIB), 4)
        near("18:16", t.getValue(Prayer.ISHA))
    }

    @Test fun orderAndSummerOffset() {
        val t = PrayerTimes.forDate(LocalDate.of(2026, 6, 21), 31.4165, 31.8133, cairo)
        val list = Prayer.entries.map { t.getValue(it) }
        assertTrue(list.zipWithNext().all { (a, b) -> a.isBefore(b) })
        // الصيف: الظهر بعد 12:30 (التوقيت الصيفي)
        assertTrue(t.getValue(Prayer.DHUHR).toLocalTime().isAfter(LocalTime.of(12, 30)))
    }
}

class HijriTest {
    @Test fun knownDate() {
        // 28 نوفمبر 2026 = 18 جمادى الآخرة 1448 (أم القرى)
        val h = com.hayyalasalah.prayer.Hijri.of(LocalDate.of(2026, 11, 28))
        org.junit.Assert.assertEquals(18, h.day)
        org.junit.Assert.assertEquals("جمادى الآخرة", h.monthName)
        org.junit.Assert.assertEquals(1448, h.year)
        org.junit.Assert.assertEquals(19, com.hayyalasalah.prayer.Hijri.of(LocalDate.of(2026, 11, 28), 1).day)
    }
}

class MethodsTest {
    private val cairo = java.time.ZoneId.of("Africa/Cairo")
    private val d = LocalDate.of(2026, 11, 28)

    @Test fun egyptDefaultUnchanged() {
        val a = PrayerTimes.forDate(d, 30.0444, 31.2357, cairo)
        val m = com.hayyalasalah.prayer.Method.EGYPT
        val b = PrayerTimes.forDate(d, 30.0444, 31.2357, cairo, m.fajr, m.isha, m.ishaMinutes, 1.0)
        org.junit.Assert.assertEquals(a, b)
    }

    @Test fun otherMethods() {
        val eg = PrayerTimes.forDate(d, 30.0444, 31.2357, cairo)
        val uq = com.hayyalasalah.prayer.Method.UMM_AL_QURA.let { PrayerTimes.forDate(d, 30.0444, 31.2357, cairo, it.fajr, it.isha, it.ishaMinutes) }
        org.junit.Assert.assertEquals(90L, java.time.Duration.between(uq.getValue(Prayer.MAGHRIB), uq.getValue(Prayer.ISHA)).toMinutes())
        val hanafi = PrayerTimes.forDate(d, 30.0444, 31.2357, cairo, asrFactor = 2.0)
        assertTrue(hanafi.getValue(Prayer.ASR).isAfter(eg.getValue(Prayer.ASR).plusMinutes(20)))
        val isna = com.hayyalasalah.prayer.Method.ISNA.let { PrayerTimes.forDate(d, 30.0444, 31.2357, cairo, it.fajr, it.isha) }
        assertTrue(isna.getValue(Prayer.FAJR).isAfter(eg.getValue(Prayer.FAJR)))
    }
}

class QiblaTest {
    @Test fun knownBearings() {
        // القاهرة ≈ 136° ، والإسكندرية ≈ 140° ، ولندن ≈ 119°
        val cairo = com.hayyalasalah.qibla.Qibla.bearing(30.0444, 31.2357)
        assertTrue("cairo $cairo", kotlin.math.abs(cairo - 136.1) < 1.5)
        val london = com.hayyalasalah.qibla.Qibla.bearing(51.5074, -0.1278)
        assertTrue("london $london", kotlin.math.abs(london - 118.99) < 1.5)
        org.junit.Assert.assertEquals(-10.0, com.hayyalasalah.qibla.Qibla.diff(350.0, 0.0), 0.001)
        org.junit.Assert.assertEquals(20.0, com.hayyalasalah.qibla.Qibla.diff(10.0, 350.0), 0.001)
    }
}

class RemindersTest {
    @Test fun nextDates() {
        // السبت 28 نوفمبر 2026 الساعة 3 العصر
        val now = java.time.LocalDateTime.of(2026, 11, 28, 15, 0)
        val (monThu, t1) = com.hayyalasalah.remind.Reminder.MON_THU.next(now, 0)!!
        org.junit.Assert.assertEquals(java.time.LocalDateTime.of(2026, 11, 29, 20, 0), monThu) // الحد بالليل قبل الاتنين
        assertTrue(t1.contains("الاتنين"))
        val (fri, _) = com.hayyalasalah.remind.Reminder.KAHF.next(now, 0)!!
        org.junit.Assert.assertEquals(java.time.LocalDateTime.of(2026, 12, 4, 10, 0), fri)
        // الأيام البيض: 13 جمادى الآخرة 1448 = ؟ أول تذكير لازم يكون ليلة يوم هجري 13 أو 14 أو 15
        val (white, t2) = com.hayyalasalah.remind.Reminder.WHITE_DAYS.next(now, 0)!!
        val day = com.hayyalasalah.prayer.Hijri.of(white.toLocalDate().plusDays(1)).day
        assertTrue(day in 13..15)
        assertTrue(t2.contains("الأيام البيض"))
    }
}
