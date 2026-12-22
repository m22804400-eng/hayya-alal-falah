package com.hayyalasalah

import com.hayyalasalah.prayer.Method
import com.hayyalasalah.prayer.Prayer
import com.hayyalasalah.prayer.PrayerTimes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId

/** b3: المواعيد خارج مصر — اقتراح طريقة الحساب، وقاعدة البلاد الشمالية. */
class WorldTimesTest {
    @Test fun suggestsUsualMethodByPlace() {
        assertEquals(Method.EGYPT, Method.suggest(30.04, 31.24))      // القاهرة
        assertEquals(Method.EGYPT, Method.suggest(31.20, 29.92))      // إسكندرية
        assertEquals(Method.UMM_AL_QURA, Method.suggest(21.42, 39.83)) // مكة
        assertEquals(Method.UMM_AL_QURA, Method.suggest(28.38, 36.57)) // تبوك
        assertEquals(Method.DUBAI, Method.suggest(25.20, 55.27))
        assertEquals(Method.KUWAIT, Method.suggest(29.37, 47.98))
        assertEquals(Method.QATAR, Method.suggest(25.29, 51.53))
        assertEquals(Method.TURKEY, Method.suggest(41.01, 28.98))      // إسطنبول
        assertEquals(Method.FRANCE, Method.suggest(48.86, 2.35))       // باريس
        assertEquals(Method.ISNA, Method.suggest(40.71, -74.0))        // نيويورك
        assertEquals(Method.KARACHI, Method.suggest(24.86, 67.0))
        assertEquals(Method.SINGAPORE, Method.suggest(3.14, 101.69))   // كوالالمبور
        assertEquals(Method.MWL, Method.suggest(51.51, -0.13))         // لندن
    }

    @Test fun northernSummerHasRealFajrAndIsha() {
        // لندن 21 يونيو: الشمس ماتنزلش 18° تحت الأفق. لازم الفجر قبل الشروق والعشاء بعد المغرب بفرق معقول.
        val z = ZoneId.of("Europe/London")
        val t = PrayerTimes.forDate(LocalDate.of(2026, 6, 21), 51.51, -0.13, z, 18.0, 17.0)
        val fajr = t.getValue(Prayer.FAJR); val sunrise = t.getValue(Prayer.SUNRISE)
        val maghrib = t.getValue(Prayer.MAGHRIB); val isha = t.getValue(Prayer.ISHA)
        val beforeSunrise = Duration.between(fajr, sunrise).toMinutes()
        val afterMaghrib = Duration.between(maghrib, isha).toMinutes()
        assertTrue("الفجر قبل الشروق بـ $beforeSunrise دقيقة", beforeSunrise in 60..150)
        assertTrue("العشاء بعد المغرب بـ $afterMaghrib دقيقة", afterMaghrib in 60..150)
    }

    @Test fun egyptUnchangedByTheNorthernRule() {
        val z = ZoneId.of("Africa/Cairo")
        val t = PrayerTimes.forDate(LocalDate.of(2026, 6, 21), 30.0444, 31.2357, z)
        val beforeSunrise = Duration.between(t.getValue(Prayer.FAJR), t.getValue(Prayer.SUNRISE)).toMinutes()
        assertTrue("الفجر في القاهرة قبل الشروق بحوالي ساعة و45 دقيقة: $beforeSunrise", beforeSunrise in 95..115)
    }
}
