package com.hayyalasalah.azkar

import com.hayyalasalah.quran.QuranData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AzkarDataTest {
    private val q by lazy {
        val dir = File("src/main/assets/quran")
        QuranData.parse(File(dir, "quran-uthmani.txt").readLines(Charsets.UTF_8).asSequence(), File(dir, "quran-data.xml").readText(Charsets.UTF_8))
    }

    @Test fun everyZikrHasSourceGradeAndContent() {
        val ids = Azkar.all.map { it.id }
        assertEquals("الأرقام مش مكررة", ids.size, ids.toSet().size)
        Azkar.all.forEach { z ->
            assertTrue(z.id, z.source.isNotBlank() && z.grade.isNotBlank())
            assertTrue(z.id, z.count > 0)
            assertTrue(z.id, z.text.isNotBlank() || z.quran.isNotEmpty())
        }
    }

    @Test fun ownerDecisions() {
        // الـ 8 المختلف في درجتها موجودة ودرجتها مكتوبة
        val d = Azkar.all.filter { it.disputed }
        assertEquals(8, d.size)
        d.forEach { assertTrue(it.id, it.grade.contains("خلاف") || it.grade.contains("ضعّفه")) }
        assertEquals(24, Azkar.of(Cat.MORNING_EVENING).size)
        assertEquals(7, Azkar.of(Cat.AFTER_PRAYER).size)
        assertEquals(11, Azkar.of(Cat.SLEEP).size)
        assertEquals(3, Azkar.of(Cat.WAKE).size)
        assertEquals(8, Azkar.of(Cat.DUA).size)
    }

    @Test fun morningAndEveningSessions() {
        val am = AzkarStore.meFor(false).map { it.id }
        val pm = AzkarStore.meFor(true).map { it.id }
        assertTrue("me_adada" in am && "me_adada" !in pm)
        assertTrue("me_kalimat" in pm && "me_kalimat" !in am)
        assertTrue("me_sayyid" in am && "me_sayyid" in pm)
    }

    @Test fun quranRefsPointToRealAyat() {
        Azkar.all.flatMap { it.quran }.forEach { r ->
            val s = q.suras[r.sura - 1]
            assertTrue("${r.sura}:${r.from}-${r.to}", r.from in 1..r.to && r.to <= s.ayas)
        }
        // آية الكرسي من نص المصحف نفسه
        assertTrue(QuranData.normalize(q.text[q.global(2, 255)]).startsWith("الله لا اله الا هو الحي القيوم"))
    }
}
