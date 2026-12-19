package com.hayyalasalah

import com.hayyalasalah.data.LockTimes
import com.hayyalasalah.prayer.Prayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** ملحوظة 9: حدود العدّادات، وقاعدة وضع الالتزام (مسموح بس اللي يشدّ القفل). */
class LockTimesTest {
    @Test fun minFloors() {
        assertEquals(5, LockTimes.minFloor(Prayer.FAJR))
        listOf(Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA).forEach { assertEquals(7, LockTimes.minFloor(it)) }
    }

    @Test fun oldValuesClampUp() {
        assertEquals(5, LockTimes.clampMin(Prayer.FAJR, 3))
        assertEquals(7, LockTimes.clampMin(Prayer.MAGHRIB, 4))
        assertEquals(7, LockTimes.clampMin(Prayer.DHUHR, 5))
        assertEquals(10, LockTimes.clampMin(Prayer.DHUHR, 10))
        assertEquals(30, LockTimes.clampMin(Prayer.ISHA, 45))
    }

    @Test fun stepStaysInRange() {
        assertEquals(6, LockTimes.step(5, 1, 0, 30, strict = false, looserWhenUp = true))
        assertEquals(0, LockTimes.step(3, -5, 0, 30, strict = false, looserWhenUp = true))
        assertEquals(30, LockTimes.step(28, 5, 0, 30, strict = false, looserWhenUp = true))
        assertEquals(7, LockTimes.step(7, -1, 7, 30, strict = false, looserWhenUp = false))
    }

    @Test fun strictAllowsOnlyTighter() {
        // السماح بعد الأذان: الزيادة بتخفّف القفل
        assertNull(LockTimes.step(5, 1, 0, 30, strict = true, looserWhenUp = true))
        assertEquals(4, LockTimes.step(5, -1, 0, 30, strict = true, looserWhenUp = true))
        // أقل وقت: التقليل بيخفّف القفل
        assertNull(LockTimes.step(10, -1, 7, 30, strict = true, looserWhenUp = false))
        assertEquals(15, LockTimes.step(10, 5, 7, 30, strict = true, looserWhenUp = false))
    }
}
