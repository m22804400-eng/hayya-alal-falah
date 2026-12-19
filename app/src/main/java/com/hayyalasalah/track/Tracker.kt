package com.hayyalasalah.track

import android.content.Context
import com.hayyalasalah.prayer.Prayer
import java.time.LocalDate

/**
 * متابعة الصلوات (اختيارية، على الموبايل بس).
 * المصدر: مسجد (تلقائي من «صليت في المسجد») / سجود (بعد تأكيد «هل أتممت الصلاة؟») / يدوي.
 */
class Tracker(context: Context) {
    private val p = context.applicationContext.getSharedPreferences("tracking", Context.MODE_PRIVATE)

    enum class Source(val code: String, val label: String) { MOSQUE("m", "في المسجد"), SUJUD("s", "بعد القفل"), MANUAL("h", "يدوي") }

    private fun key(d: LocalDate) = "d_$d"

    /** الصلوات المسجّلة في اليوم ومصدر كل واحدة */
    fun day(d: LocalDate): Map<Prayer, Source> = p.getStringSet(key(d), emptySet())!!.mapNotNull { e ->
        val (n, s) = e.split(":").let { it[0] to it.getOrElse(1) { "h" } }
        val pr = runCatching { Prayer.valueOf(n) }.getOrNull() ?: return@mapNotNull null
        pr to (Source.entries.firstOrNull { it.code == s } ?: Source.MANUAL)
    }.toMap()

    fun mark(d: LocalDate, pr: Prayer, src: Source) {
        val set = p.getStringSet(key(d), emptySet())!!.filterNot { it.startsWith("${pr.name}:") }.toMutableSet()
        set += "${pr.name}:${src.code}"
        p.edit().putStringSet(key(d), set).apply()
    }

    fun unmark(d: LocalDate, pr: Prayer) {
        val set = p.getStringSet(key(d), emptySet())!!.filterNot { it.startsWith("${pr.name}:") }.toSet()
        p.edit().putStringSet(key(d), set).apply()
    }

    fun isDone(d: LocalDate, pr: Prayer) = day(d).containsKey(pr)

    /** آخر 7 أيام لحد [today]: كام صلاة متسجلة كل يوم */
    fun week(today: LocalDate): List<Pair<LocalDate, Int>> = (6L downTo 0L).map { today.minusDays(it) }.map { it to day(it).size }
}
