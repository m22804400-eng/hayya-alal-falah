package com.hayyalasalah

import com.hayyalasalah.schedule.StaleLock
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** ملحوظة 12: القفل اللي فضل معلّق بيتقفل لوحده أول ما ميعاد قفل الصلاة اللي بعده ييجي. */
class StaleLockTest {
    private val m = 60_000L

    @Test fun realLockStaysUntilNextLockTime() {
        // العصر بدأ 879، قفل المغرب 1024
        assertFalse(StaleLock.isStale(trial = false, startMs = 879 * m, nextLockMs = 1024 * m, nowMs = 1000 * m))
        assertFalse(StaleLock.isStale(false, 879 * m, 1024 * m, 1024 * m - 1))
    }

    @Test fun realLockEndsAtNextLockTime() {
        assertTrue(StaleLock.isStale(false, 879 * m, 1024 * m, 1024 * m))
        assertTrue(StaleLock.isStale(false, 879 * m, 1024 * m, 1110 * m))
    }

    @Test fun unknownNextLockNeverEndsRealLock() {
        assertFalse(StaleLock.isStale(false, 879 * m, null, 5000 * m))
    }

    @Test fun trialEndsAfterAnHour() {
        assertFalse(StaleLock.isStale(true, 100 * m, null, 159 * m))
        assertTrue(StaleLock.isStale(true, 100 * m, null, 161 * m))
    }
}
