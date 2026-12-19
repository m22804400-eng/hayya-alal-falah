package com.hayyalasalah.quran

/**
 * نص المصحف: مشروع تنزيل (Tanzil) — النص العثماني 1.1، من غير أي تعديل في الحروف أو التشكيل.
 * الملف متخزّن زي ما هو في assets/quran ومعاه حقوقه. هنا بنقراه بس.
 */
class Sura(val index: Int, val ayas: Int, val start: Int, val name: String, val meccan: Boolean)

class QuranData(
    /** نص كل آية بالترتيب (6236). الرقم العام = ترتيبها من 0. */
    val text: List<String>,
    val suras: List<Sura>,
    /** أول آية (رقم عام) في كل جزء (30) وكل ربع حزب (240) وكل صفحة (604). */
    val juz: IntArray,
    val quarters: IntArray,
    val pages: IntArray,
    val sajdas: Set<Int>,
) {
    val count get() = text.size
    val pageCount get() = pages.size

    fun global(sura: Int, aya: Int) = suras[sura - 1].start + aya - 1
    private val suraStarts = IntArray(suras.size) { suras[it].start }
    fun suraOf(g: Int): Sura = suras[floorIndex(suraStarts, g)]
    fun ayaOf(g: Int) = g - suraOf(g).start + 1
    fun pageOf(g: Int) = floorIndex(pages, g) + 1
    fun juzOf(g: Int) = floorIndex(juz, g) + 1
    /** الربع (من 1 لـ 240)، والحزب = (الربع - 1) / 4 + 1. */
    fun quarterOf(g: Int) = floorIndex(quarters, g) + 1
    fun hizbOf(g: Int) = (quarterOf(g) - 1) / 4 + 1
    fun isQuarterStart(g: Int) = quarters.binarySearch(g) >= 0

    /** الآيات اللي في الصفحة (من 1 لـ 604). */
    fun pageRange(page: Int): IntRange {
        val s = pages[page - 1]
        val e = if (page < pages.size) pages[page] - 1 else text.size - 1
        return s..e
    }

    /**
     * البسملة في أول كل سورة (غير الفاتحة والتوبة) جاية في تنزيل جوه نص الآية الأولى.
     * بنعرضها لوحدها فوق السورة زي المصحف الورق، والنص نفسه مابيتغيرش: (البسملة، باقي الآية).
     */
    fun splitBismillah(g: Int): Pair<String?, String> {
        val s = suraOf(g)
        if (g != s.start || s.index == 1 || s.index == 9) return null to text[g]
        val words = text[g].split(' ')
        return words.take(4).joinToString(" ") to words.drop(4).joinToString(" ")
    }

    // ---------- البحث ----------
    private val norm: List<String> by lazy { text.map { normalize(it) } }

    /** كل كلمات البحث لازم تكون في الآية (بأي ترتيب، وجزء من الكلمة كفاية). */
    fun search(query: String, limit: Int = 300): List<Int> {
        val words = normalize(query).split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        val out = ArrayList<Int>()
        for (i in norm.indices) {
            val t = norm[i]
            if (words.all { t.contains(it) }) { out += i; if (out.size >= limit) break }
        }
        return out
    }

    companion object {
        const val AYAT = 6236
        const val PAGES = 604

        fun floorIndex(starts: IntArray, g: Int): Int {
            val i = starts.binarySearch(g)
            return if (i >= 0) i else (-i - 2).coerceAtLeast(0)
        }

        /** تشيل التشكيل وعلامات المصحف وتوحّد الألف والياء والتاء المربوطة، للبحث بس. */
        fun normalize(s: String): String {
            val b = StringBuilder(s.length)
            for (ch in s) {
                val c = ch.code
                when {
                    c in 0x064B..0x065F || c == 0x0670 || c in 0x06D6..0x06ED || c == 0x0640 || c in 0x08D3..0x08FF -> {}
                    ch == 'ٱ' || ch == 'أ' || ch == 'إ' || ch == 'آ' -> b.append('ا')
                    ch == 'ى' -> b.append('ي')
                    ch == 'ة' -> b.append('ه')
                    ch.isWhitespace() -> if (b.isNotEmpty() && b.last() != ' ') b.append(' ')
                    else -> b.append(ch)
                }
            }
            return b.toString().trim()
        }

        fun parse(textLines: Sequence<String>, xml: String): QuranData {
            val text = ArrayList<String>(AYAT)
            for (l in textLines) {
                if (l.isEmpty() || !l[0].isDigit()) continue
                val a = l.indexOf('|'); val b = l.indexOf('|', a + 1)
                text += l.substring(b + 1).trimEnd('\r', '\n')
            }
            val suras = Regex("""<sura index="(\d+)" ayas="(\d+)" start="(\d+)" name="([^"]+)"[^>]*?type="(\w+)"""")
                .findAll(xml).map { m ->
                    val (i, n, st, name, type) = m.destructured
                    Sura(i.toInt(), n.toInt(), st.toInt(), name, type == "Meccan")
                }.toList()
            fun starts(tag: String): IntArray =
                Regex("""<$tag index="\d+" sura="(\d+)" aya="(\d+)"""").findAll(xml)
                    .map { suras[it.groupValues[1].toInt() - 1].start + it.groupValues[2].toInt() - 1 }.toList().toIntArray()
            return QuranData(text, suras, starts("juz"), starts("quarter"), starts("page"), starts("sajda").toSet())
        }
    }
}

/** أرقام مشرقية (٣) — للمصحف بس. */
fun arDigits(n: Int): String = n.toString().map { if (it in '0'..'9') '٠' + (it - '0') else it }.joinToString("")
