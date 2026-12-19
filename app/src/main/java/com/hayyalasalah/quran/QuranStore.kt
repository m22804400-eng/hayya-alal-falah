package com.hayyalasalah.quran

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** بيقرا المصحف من ملفات التطبيق مرة واحدة (من غير نت). */
object QuranRepo {
    @Volatile private var data: QuranData? = null
    private val lock = Mutex()

    fun cached(): QuranData? = data

    suspend fun get(context: Context): QuranData = data ?: lock.withLock {
        data ?: withContext(Dispatchers.IO) {
            val a = context.applicationContext.assets
            val xml = a.open("quran/quran-data.xml").bufferedReader(Charsets.UTF_8).use { it.readText() }
            a.open("quran/quran-uthmani.txt").bufferedReader(Charsets.UTF_8).useLines { QuranData.parse(it, xml) }
        }.also { data = it }
    }
}

/** آخر موضع والمفضلة والورد وحجم الخط — على الموبايل بس. */
class QuranPrefs(context: Context) {
    private val p: SharedPreferences = context.applicationContext.getSharedPreferences("quran", Context.MODE_PRIVATE)

    /** آخر صفحة اتفتحت (0 = لسه ماقريتش). */
    var lastPage: Int
        get() = p.getInt("last_page", 0)
        set(v) = p.edit().putInt("last_page", v).apply()
    /** آخر آية علّمت عليها بإيدك (-1 = مفيش). */
    var lastAyah: Int
        get() = p.getInt("last_ayah", -1)
        set(v) = p.edit().putInt("last_ayah", v).apply()
    var fontSize: Int
        get() = p.getInt("font", 24)
        set(v) = p.edit().putInt("font", v.coerceIn(18, 40)).apply()

    fun favSuras(): Set<Int> = p.getStringSet("fav_suras", emptySet())!!.mapNotNull { it.toIntOrNull() }.toSet()
    fun toggleFavSura(i: Int) = toggle("fav_suras", i)
    fun favAyat(): Set<Int> = p.getStringSet("fav_ayat", emptySet())!!.mapNotNull { it.toIntOrNull() }.toSet()
    fun toggleFavAyah(g: Int) = toggle("fav_ayat", g)

    private fun toggle(key: String, v: Int) {
        val s = p.getStringSet(key, emptySet())!!.toMutableSet()
        if (!s.remove(v.toString())) s.add(v.toString())
        p.edit().putStringSet(key, s).apply()
    }

    // ---------- الورد اليومي (اختياري، مقفول في الأول) ----------
    var wirdOn: Boolean
        get() = p.getBoolean("wird_on", false)
        set(v) = p.edit().putBoolean("wird_on", v).apply()
    var wirdPages: Int
        get() = p.getInt("wird_pages", 4)
        set(v) = p.edit().putInt("wird_pages", v).apply()
    /** أول صفحة في ورد النهارده. */
    var wirdNext: Int
        get() = p.getInt("wird_next", 1)
        set(v) = p.edit().putInt("wird_next", v).apply()
    private var wirdDoneDay: String
        get() = p.getString("wird_done", "")!!
        set(v) = p.edit().putString("wird_done", v).apply()

    fun wirdDoneToday() = wirdDoneDay == LocalDate.now().toString()

    /** ورد النهارده: من صفحة لصفحة (لو خلصت المصحف بيرجع لأوله). */
    fun wirdToday(): IntRange {
        val s = wirdNext
        return s..minOf(QuranData.PAGES, s + wirdPages - 1)
    }

    fun markWirdDone() {
        if (wirdDoneToday()) return
        val end = wirdToday().last
        p.edit().putInt("wird_prev", wirdNext).apply()
        wirdNext = if (end >= QuranData.PAGES) 1 else end + 1
        wirdDoneDay = LocalDate.now().toString()
    }

    /** لو دوست «خلّصته» بالغلط النهارده. */
    fun undoWird() {
        if (!wirdDoneToday()) return
        wirdNext = p.getInt("wird_prev", 1)
        wirdDoneDay = ""
    }
}
