package com.hayyalasalah

import com.hayyalasalah.lock.SujudCounter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SujudCounterTest {
    /** سجدة: قرب [ms] وبعدين بعد. */
    private fun SujudCounter.sujud(at: Long, ms: Long = 2_500, stable: Boolean = true): Long {
        onSample(at, near = true, stable = stable)
        onSample(at + ms / 2, near = true, stable = stable)
        onSample(at + ms, near = false, stable = true)
        return at + ms
    }

    @Test fun fajrFourSujudUnlocks() {
        val c = SujudCounter(4)
        var t = 0L
        repeat(4) { t = c.sujud(t + 3_000) }
        assertEquals(4, c.count)
        assertTrue(c.done)
        assertTrue(SujudCounter.canUnlock(c, 0, 0, t))
    }

    @Test fun quickTapIsNotSujud() {
        val c = SujudCounter(2)
        c.sujud(1_000, ms = 400)
        assertEquals(0, c.count)
    }

    @Test fun movingPhoneSpoilsSujud() {
        val c = SujudCounter(2)
        c.sujud(1_000, stable = false)
        assertEquals(0, c.count)
        c.sujud(10_000)
        assertEquals(1, c.count)
    }

    @Test fun gapBetweenSujudRequired() {
        val c = SujudCounter(2)
        val end = c.sujud(1_000)
        c.sujud(end + 500) // بعد نص ثانية بس
        assertEquals(1, c.count)
        c.sujud(end + 5_000)
        assertEquals(2, c.count)
    }

    @Test fun minimumPrayerTime() {
        val c = SujudCounter(2)
        var t = 0L
        repeat(2) { t = c.sujud(t + 3_000) }
        assertTrue(c.done)
        assertFalse(SujudCounter.canUnlock(c, 0, 5, t))
        assertTrue(SujudCounter.canUnlock(c, 0, 5, 5 * 60_000L))
    }
}

class LightDipTest {
    @Test fun brightRoomHeadDarkens() {
        val d = com.hayyalasalah.lock.LightDip()
        var t = 0L
        repeat(10) { d.onLux(t, 150f); t += 200 }
        assertFalse(d.near)
        assertTrue(d.onLux(t, 12f))
        assertFalse(d.onLux(t + 2_000, 140f))
        assertFalse(d.dark)
    }

    @Test fun darkRoomReflectionSpikes() {
        val d = com.hayyalasalah.lock.LightDip()
        var t = 0L
        repeat(10) { d.onLux(t, 3f); t += 200 }
        assertTrue(d.dark)
        assertFalse(d.onLux(t, 1f)) // نزول بسيط في الضلمة مش سجدة
        assertTrue(d.onLux(t + 200, 30f)) // انعكاس نور الشاشة على الجبهة
    }

    @Test fun lightChangeResetsAfterTwentySeconds() {
        val d = com.hayyalasalah.lock.LightDip()
        d.onLux(0, 150f)
        assertTrue(d.onLux(1_000, 5f))
        assertFalse(d.onLux(22_000, 5f)) // النور اتطفى في الأوضة: ده العادي الجديد
        assertFalse(d.near)
    }

    @Test fun veryLongNearIsNotSujud() {
        val c = SujudCounter(1)
        c.onSample(0, near = true, stable = true)
        c.onSample(20_000, near = false, stable = true)
        assertEquals(0, c.count)
    }
}

class HonorReflectionTest {
    @Test fun reflectionRiseCounts() {
        // أرقام موبايل المالك: العادي حوالي 50، والإيد فوق الشاشة 110
        val d = com.hayyalasalah.lock.LightDip()
        var t = 0L
        repeat(10) { d.onLux(t, 50f); t += 200 }
        assertEquals(80f, d.threshold!!, 1f)
        assertTrue(d.onLux(t, 110f))
        assertFalse(d.onLux(t + 2_000, 52f))
        val c = SujudCounter(1)
        c.onSample(0, near = true, stable = true)
        c.onSample(2_000, near = false, stable = true)
        assertEquals(1, c.count)
    }

    @Test fun smallFlickerIsNotNear() {
        val d = com.hayyalasalah.lock.LightDip()
        var t = 0L
        repeat(10) { d.onLux(t, 50f); t += 200 }
        assertFalse(d.onLux(t, 70f))
        assertFalse(d.onLux(t + 200, 30f))
    }
}
