package com.hayyalasalah.ui

import android.content.ContentValues
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hayyalasalah.R
import com.hayyalasalah.quran.QuranPrefs
import com.hayyalasalah.quran.QuranReader
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** نسخة 5: الشاشات الجديدة بتتفتح من غير أعطال، وصورها بتتحفظ عشان نشوف الشكل قبل النشر. */
@RunWith(AndroidJUnit4::class)
class ScreensTest {
    @get:Rule val rule = createComposeRule()
    private val c get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun save(name: String) {
        if (Build.VERSION.SDK_INT < 29) return
        val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
        val v = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, "hayya-$name.png")
            put(MediaStore.Downloads.MIME_TYPE, "image/png")
        }
        val uri = c.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: return
        c.contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun bigTextReaderAndAutoScroll() {
        val qp = QuranPrefs(c)
        qp.mode = QuranPrefs.TEXT; qp.fontSize = 28; qp.scrollSpeed = 1
        try {
            rule.setContent { HayyaTheme(mode = 1) { QuranReader(2, null) {} } }
            rule.waitUntil(20_000) { rule.onAllNodesWithText("تمرير تلقائي").fetchSemanticsNodes().isNotEmpty() }
            save("reader")
            // التمرير التلقائي شغال والساعة متحكَّم فيها عشان الاختبار مايستناش للأبد
            rule.mainClock.autoAdvance = false
            rule.onNodeWithText("▶").performClick()
            rule.mainClock.advanceTimeBy(4_000)
            rule.onNodeWithText("بيتحرك لوحده").assertExists()
            save("reader-playing")
        } finally {
            qp.mode = QuranPrefs.PAGES
        }
    }

    @Test fun heroPhotos() {
        listOf(
            Triple("times", R.drawable.bg_haram, 0.25f),
            Triple("quran", R.drawable.bg_kaaba, 0f),
            Triple("more", R.drawable.bg_face, -0.75f),
        ).forEachIndexed { i, (name, res, focus) ->
            if (i == 0) {
                var cur by androidx.compose.runtime.mutableStateOf(Triple(name, res, focus))
                rule.setContent {
                    HayyaTheme(mode = 1) {
                        SubPage(cur.first, null, hero = cur.second, heroFocus = cur.third) {
                            HCard { Text("كارت تجربة") }
                        }
                    }
                }
                state = { cur = it }
            } else state(Triple(name, res, focus))
            rule.waitForIdle()
            save("hero-$name")
        }
    }

    private var state: (Triple<String, Int, Float>) -> Unit = {}
}
