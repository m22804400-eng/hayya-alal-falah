package com.hayyalasalah.quran

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** نسخة 5: وضع «خط كبير» لازم يعرض كل آية مرة واحدة بالترتيب، ومن غير ما يغيّر حرف. */
class TextBlocksTest {
    private val dir = File("src/main/assets/quran")
    private val q by lazy {
        QuranData.parse(File(dir, "quran-uthmani.txt").readLines(Charsets.UTF_8).asSequence(), File(dir, "quran-data.xml").readText(Charsets.UTF_8))
    }

    @Test fun everyAyahOnceInOrder() {
        val b = q.textBlocks()
        val ayat = b.filterIsInstance<TextBlock.Ayat>().flatMap { (it.from..it.to).toList() }
        assertEquals((0 until 6236).toList(), ayat)
        assertEquals(114, b.count { it is TextBlock.Title })
        // رقم الصفحة مع كل جزء صح، وماشي بالترتيب
        b.filterIsInstance<TextBlock.Ayat>().forEach { a -> assertEquals(q.pageOf(a.from), a.page); assertEquals(q.pageOf(a.to), a.page) }
        assertEquals((1..604).toList(), b.map { it.page }.distinct())
    }

    @Test fun suraHeaderComesBeforeItsFirstAyah() {
        val b = q.textBlocks()
        b.forEachIndexed { i, x ->
            if (x is TextBlock.Title) {
                val next = b[i + 1] as TextBlock.Ayat
                assertEquals(x.sura.start, next.from)
                assertEquals(x.sura.index != 1 && x.sura.index != 9, x.bismillah != null)
            }
        }
    }

    @Test fun marksJoinedLettersUntouched() {
        for (g in 0 until q.count) {
            val shown = q.displayText(g)
            val original = q.splitBismillah(g).second
            // نفس الحروف بالظبط، الفرق مسافات بس
            assertEquals(original.replace(" ", ""), shown.replace(" ", ""))
            assertFalse(shown.split(' ').any { it.isNotEmpty() && Character.getType(it[0]) == Character.NON_SPACING_MARK.toInt() })
        }
        assertTrue(joinMarks("كلمة ۖ وبعدها").startsWith("كلمةۖ "))
    }
}
