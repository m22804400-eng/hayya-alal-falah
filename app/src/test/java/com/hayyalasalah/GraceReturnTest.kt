package com.hayyalasalah

import com.hayyalasalah.lock.LockService
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** ملحوظة 28: القفل يرجع بعد «محتاج دقيقتين» حتى لو المستخدم في الستارة أو الشاشة الرئيسية */
class GraceReturnTest {
    private val self = "com.hayyalasalah"
    private val exempt = setOf("com.google.android.dialer", "com.android.emergency", "com.whatsapp")

    @Test fun shadeAfterGraceBringsLockBack() =
        assertTrue(LockService.forceBackAfterGrace(true, false, "com.android.systemui", self, exempt, 5_000))

    @Test fun homeScreenAfterGraceBringsLockBack() =
        assertTrue(LockService.forceBackAfterGrace(true, false, "com.hihonor.android.launcher", self, exempt, 5_000))

    @Test fun unknownTopStillBringsLockBack() =
        assertTrue(LockService.forceBackAfterGrace(true, false, null, self, exempt, 5_000))

    @Test fun callsAndUserAllowedAppsStayOpen() {
        assertFalse(LockService.forceBackAfterGrace(true, false, "com.google.android.dialer", self, exempt, 5_000))
        assertFalse(LockService.forceBackAfterGrace(true, false, "com.whatsapp", self, exempt, 5_000))
    }

    @Test fun nothingWhenLockAlreadyShownOrGraceNotUsed() {
        assertFalse(LockService.forceBackAfterGrace(true, true, "com.android.systemui", self, exempt, 5_000))
        assertFalse(LockService.forceBackAfterGrace(false, false, "com.android.systemui", self, exempt, 5_000))
    }

    @Test fun waitsTwoSecondsBetweenTries() =
        assertFalse(LockService.forceBackAfterGrace(true, false, "com.android.systemui", self, exempt, 1_500))
}
