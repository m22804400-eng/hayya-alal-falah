package com.hayyalasalah

import com.hayyalasalah.prayer.Prayer
import com.hayyalasalah.schedule.LateLock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** القفل المتأخر: لو الموبايل قفل التطبيق والقفل فاته، يبدأ أول ما التطبيق يشتغل (في آخر 30 دقيقة بس). */
class LateLockTest {
    private val m = 60_000L
    private val win = 30 * m
    // يوم توضيحي بالدقايق: الفجر 300، الظهر 703، العصر 878، المغرب 1018، العشا 1100 — والسماح 6
    private val day = listOf(Prayer.FAJR to 300L, Prayer.DHUHR to 703L, Prayer.ASR to 878L, Prayer.MAGHRIB to 1018L, Prayer.ISHA to 1100L)
        .map { (p, a) -> LateLock.Cand(p, a * m, (a + 6) * m) }

    @Test fun beforeLockTimeNothing() = assertNull(LateLock.pick(day, 705 * m, win))

    @Test fun missedDhuhrStartsLate() {
        val c = LateLock.pick(day, 720 * m, win)
        assertEquals(Prayer.DHUHR, c?.prayer)
    }

    @Test fun exactlyAtLockTime() = assertEquals(Prayer.DHUHR, LateLock.pick(day, 709 * m, win)?.prayer)

    @Test fun tooLateNothing() = assertNull(LateLock.pick(day, 750 * m, win))

    @Test fun nextAdhanAlreadyCameNothing() {
        // سماح طويل للعشا (30) والمغرب بعده بشوية: لو أذان الصلاة اللي بعدها جه، مفيش قفل قديم
        val c = listOf(LateLock.Cand(Prayer.MAGHRIB, 1018 * m, 1048 * m), LateLock.Cand(Prayer.ISHA, 1060 * m, 1066 * m))
        assertNull(LateLock.pick(c, 1062 * m, win))
    }

    @Test fun delayZeroAtAdhan() {
        val c = listOf(LateLock.Cand(Prayer.ASR, 878 * m, 878 * m))
        assertEquals(Prayer.ASR, LateLock.pick(c, 878 * m, win)?.prayer)
    }
}
