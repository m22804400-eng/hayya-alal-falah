package com.hayyalasalah.azkar

import android.content.Context
import java.time.LocalDate

/**
 * تقدّم الأذكار لكل يوم (على الموبايل بس) + المفضلة + السبحة.
 * «الجلسة» = صباح / مساء / بعد صلاة معيّنة / نوم / استيقاظ / أدعية — كل واحدة ليها عدّادها.
 */
class AzkarStore(context: Context) {
    private val p = context.applicationContext.getSharedPreferences("azkar", Context.MODE_PRIVATE)

    private fun key(d: LocalDate, session: String, id: String) = "c|$d|$session|$id"

    fun count(d: LocalDate, session: String, id: String) = p.getInt(key(d, session, id), 0)

    fun setCount(d: LocalDate, session: String, id: String, n: Int) {
        p.edit().putInt(key(d, session, id), n).apply()
        cleanup(d)
    }

    /** كام ذكر خلص من الجلسة (عدّه وصل للمطلوب). */
    fun done(d: LocalDate, session: String, items: List<Zikr>) = items.count { count(d, session, it.id) >= it.count }

    fun resetSession(d: LocalDate, session: String, items: List<Zikr>) {
        val e = p.edit(); items.forEach { e.remove(key(d, session, it.id)) }; e.apply()
    }

    /** بنشيل اللي أقدم من أسبوع عشان الملف مايكبرش. */
    private fun cleanup(today: LocalDate) {
        if (p.getString("clean", "") == today.toString()) return
        val limit = today.minusDays(7)
        val e = p.edit()
        p.all.keys.filter { it.startsWith("c|") }.forEach { k ->
            val d = runCatching { LocalDate.parse(k.split("|")[1]) }.getOrNull()
            if (d == null || d.isBefore(limit)) e.remove(k)
        }
        e.putString("clean", today.toString()).apply()
    }

    fun favorites(): Set<String> = p.getStringSet("fav", emptySet())!!
    fun toggleFav(id: String) {
        val s = favorites().toMutableSet()
        if (!s.remove(id)) s.add(id)
        p.edit().putStringSet("fav", s).apply()
    }

    // ---------- السبحة ----------
    var sabhaCount: Int
        get() = p.getInt("sb_count", 0)
        set(v) = p.edit().putInt("sb_count", v).apply()
    var sabhaTarget: Int
        get() = p.getInt("sb_target", 33)
        set(v) = p.edit().putInt("sb_target", v).apply()
    var sabhaPhrase: Int
        get() = p.getInt("sb_phrase", 0)
        set(v) = p.edit().putInt("sb_phrase", v).apply()
    /** ملحوظة: الانتقال التلقائي مع 33 (شغال افتراضيًا) */
    var sabhaAuto: Boolean
        get() = p.getBoolean("sb_auto", true)
        set(v) = p.edit().putBoolean("sb_auto", v).apply()
    /** مرحلة التسلسل: 0 عادي، 1 تمام المائة، 2 تمّت */
    var sabhaStage: Int
        get() = p.getInt("sb_stage", 0)
        set(v) = p.edit().putInt("sb_stage", v).apply()
    var sabhaVibrate: Boolean
        get() = p.getBoolean("sb_vib", true)
        set(v) = p.edit().putBoolean("sb_vib", v).apply()

    fun sabhaToday(d: LocalDate) = p.getInt("sb_day|$d", 0)
    fun addSabhaToday(d: LocalDate) = p.edit().putInt("sb_day|$d", sabhaToday(d) + 1).apply()

    companion object {
        const val MORNING = "am"
        const val EVENING = "pm"
        const val SLEEP = "sl"
        const val WAKE = "wk"
        const val DUA = "du"
        fun after(prayer: String) = "ap_$prayer"

        /** الأذكار اللي بتظهر في جلسة الصباح أو المساء. */
        fun meFor(evening: Boolean) = Azkar.of(Cat.MORNING_EVENING).filter {
            it.time == Time.BOTH || (it.time == Time.EVENING) == evening
        }
    }
}
