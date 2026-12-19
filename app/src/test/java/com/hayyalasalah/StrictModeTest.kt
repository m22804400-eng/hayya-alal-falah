package com.hayyalasalah

import com.hayyalasalah.data.Prefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** وضع الالتزام: شغال لحد ما ساعة الإلغاء تخلص بالظبط. */
class StrictModeTest {
    @Test fun offIsOff() = assertFalse(Prefs.strictActive(false, 0, 1_000))

    @Test fun onWithoutCancelStaysOn() = assertTrue(Prefs.strictActive(true, 0, Long.MAX_VALUE / 2))

    @Test fun cancelTakesEffectAfterAnHour() {
        val asked = 1_000_000L
        val offAt = asked + Prefs.STRICT_OFF_DELAY_MS
        assertEquals(60 * 60 * 1000L, Prefs.STRICT_OFF_DELAY_MS)
        assertTrue(Prefs.strictActive(true, offAt, asked))
        assertTrue(Prefs.strictActive(true, offAt, offAt - 1))
        assertFalse(Prefs.strictActive(true, offAt, offAt))
    }
}
