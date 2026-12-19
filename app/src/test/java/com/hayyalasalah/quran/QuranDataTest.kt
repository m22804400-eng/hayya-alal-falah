package com.hayyalasalah.quran

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

class QuranDataTest {
    private val dir = File("src/main/assets/quran")
    private val q by lazy {
        QuranData.parse(File(dir, "quran-uthmani.txt").readLines(Charsets.UTF_8).asSequence(), File(dir, "quran-data.xml").readText(Charsets.UTF_8))
    }

    @Test fun textIsTheVerifiedTanzilFile() {
        // نفس ملف تنزيل اللي المالك نزّله بالظبط — أي تغيير في حرف يفشّل الاختبار
        val sha = MessageDigest.getInstance("SHA-256").digest(File(dir, "quran-uthmani.txt").readBytes()).joinToString("") { "%02x".format(it) }
        assertEquals("6933e133dd56db778c801bf738848454e43648105a151e8d84d86a7cae39ec5f", sha)
        assertTrue(File(dir, "quran-uthmani.txt").readText().contains("CHANGING IT IS NOT ALLOWED"))
    }

    @Test fun counts() {
        assertEquals(6236, q.count)
        assertEquals(114, q.suras.size)
        assertEquals(30, q.juz.size)
        assertEquals(240, q.quarters.size)
        assertEquals(604, q.pageCount)
        assertEquals(15, q.sajdas.size)
        assertEquals(6236, q.suras.sumOf { it.ayas })
        // كل الصفحات مع بعض = كل الآيات من غير تكرار
        assertEquals(6236, (1..604).sumOf { q.pageRange(it).count() })
    }

    @Test fun lookups() {
        assertEquals("الفاتحة", q.suras[0].name)
        assertEquals(2, q.pageOf(q.global(2, 1)))
        assertEquals(2, q.juzOf(q.global(2, 142)))
        assertEquals(1, q.juzOf(q.global(2, 141)))
        assertEquals(604, q.pageOf(q.global(114, 6)))
        assertEquals(255, q.ayaOf(q.global(2, 255)))
        assertEquals("البقرة", q.suraOf(q.global(2, 255)).name)
        assertEquals(60, q.hizbOf(q.count - 1))
        assertTrue(q.isQuarterStart(q.global(2, 26)))
        assertTrue(q.sajdas.contains(q.global(7, 206)))
    }

    @Test fun bismillahShownApartWithoutChangingText() {
        assertNull(q.splitBismillah(q.global(1, 1)).first)
        assertNull(q.splitBismillah(q.global(9, 1)).first)
        // «ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ» من الفاتحة نفسها
        val tail = q.text[0].split(' ').drop(1).joinToString(" ")
        for (s in q.suras) {
            if (s.index == 1 || s.index == 9) continue
            val (b, rest) = q.splitBismillah(s.start)
            assertTrue("سورة ${s.index}", b!!.endsWith(tail))
            assertEquals(q.text[s.start], "$b $rest")
        }
    }

    @Test fun search() {
        val r = q.search("الحمد لله رب")
        assertTrue(r.contains(q.global(1, 2)))
        // جزء من الكلمة وبأي ترتيب
        assertTrue(q.search("الوسواس شر").contains(q.global(114, 4)))
        assertTrue(q.search("الرحمن").size > 50)
        assertTrue(q.search("  ").isEmpty())
    }

    @Test fun easternDigits() {
        assertEquals("٢٥٥", arDigits(255))
    }
}
