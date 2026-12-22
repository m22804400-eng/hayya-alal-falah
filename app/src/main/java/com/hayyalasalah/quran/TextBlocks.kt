package com.hayyalasalah.quran

/**
 * ملحوظة 6: المصحف بوضع «خط كبير» — النص سطور ورا بعض من فوق لتحت.
 * كل صفحة بتتقسم عند أول كل سورة: [Title] (اسم السورة والبسملة) وبعدها [Ayat].
 * رقم الصفحة متشال مع كل جزء عشان «كمّل» وآخر صفحة يفضلوا شغالين زي وضع الصفحات.
 */
sealed class TextBlock {
    abstract val page: Int
    data class Title(val sura: Sura, val bismillah: String?, override val page: Int) : TextBlock()
    data class Ayat(val from: Int, val to: Int, override val page: Int) : TextBlock()
}

fun QuranData.textBlocks(): List<TextBlock> {
    val out = ArrayList<TextBlock>(pageCount + suras.size)
    for (p in 1..pageCount) {
        var from = -1
        for (g in pageRange(p)) {
            val s = suraOf(g)
            if (g == s.start) {
                if (from >= 0) out += TextBlock.Ayat(from, g - 1, p)
                out += TextBlock.Title(s, splitBismillah(g).first, p)
                from = g
            } else if (from < 0) from = g
        }
        if (from >= 0) out += TextBlock.Ayat(from, pageRange(p).last, p)
    }
    return out
}

/** نص الآية للعرض: من غير البسملة في أول السورة (بتظهر فوق مع الاسم). */
fun QuranData.displayText(g: Int): String = joinMarks(splitBismillah(g).second)

/**
 * علامات الوقف (ۖ ۗ ۚ …) جاية في نص تنزيل كلمة لوحدها بعد مسافة، ولو اتكتبت كده بتظهر جنبها
 * دايرة منقطة. بنلزقها في آخر الكلمة اللي قبلها زي المصحف المطبوع. الحروف والتشكيل زي ما هم.
 */
fun joinMarks(s: String): String {
    val words = s.split(' ')
    val sb = StringBuilder(s.length)
    for (w in words) {
        if (w.isEmpty()) continue
        val mark = Character.getType(w[0]) == Character.NON_SPACING_MARK.toInt()
        if (sb.isNotEmpty() && !mark) sb.append(' ')
        sb.append(w)
    }
    return sb.toString()
}
