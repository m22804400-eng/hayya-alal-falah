package com.hayyalasalah.quran

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import androidx.compose.ui.graphics.asAndroidBitmap

/** b3: كل صفحات المصحف الـ604 لازم تتفتح على الإصدار ده من أندرويد، وفيها كلام فعلًا. */
@RunWith(AndroidJUnit4::class)
class MushafPagesTest {
    @Test fun everyPageDecodesWithInk() {
        val c = InstrumentationRegistry.getInstrumentation().targetContext
        val failed = mutableListOf<Int>()
        for (page in 1..604) {
            val img = loadMushafPage(c, page)
            if (img == null) { failed += page; continue }
            val bmp = img.asAndroidBitmap()
            // في نص الصفحة لازم يكون فيه بكسلات حبر (شفافية > 0)، مش صفحة فاضية
            var ink = 0
            for (y in bmp.height / 4 until bmp.height * 3 / 4 step 8)
                for (x in 0 until bmp.width step 8) if (android.graphics.Color.alpha(bmp.getPixel(x, y)) > 64) ink++
            if (ink < 50) failed += page
        }
        assertTrue("صفحات مافتحتش أو فاضية: $failed", failed.isEmpty())
    }

    @Test fun sizeIsTheSame() {
        val c = InstrumentationRegistry.getInstrumentation().targetContext
        val bmp = loadMushafPage(c, 1)
        assertNotNull(bmp)
        assertEquals(1080, bmp!!.width)
        assertEquals(1720, bmp.height)
    }
}

