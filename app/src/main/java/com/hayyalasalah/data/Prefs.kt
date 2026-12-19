package com.hayyalasalah.data

import android.content.Context
import android.content.SharedPreferences
import com.hayyalasalah.prayer.Prayer
import com.hayyalasalah.prayer.PrayerTimes
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** كل الإعدادات على الموبايل بس — مفيش أي حاجة بتتبعت لأي مكان. */
class Prefs(context: Context) {
    companion object {
        const val NO_SENSORS = 2
        const val STRICT_OFF_DELAY_MS = 60 * 60 * 1000L
        /** وضع الالتزام شغال لو متفعّل ومفيش إلغاء وقته جه. */
        fun strictActive(on: Boolean, offAt: Long, now: Long) = on && (offAt == 0L || now < offAt)

        const val ADHAN = 0
        const val QUIET = 1
        const val OFF = 2
    }

    private val p: SharedPreferences = context.applicationContext.getSharedPreferences("hayya", Context.MODE_PRIVATE)

    // ---------- المكان ----------
    var cityName: String
        get() = p.getString("city", Cities.DEFAULT.name)!!
        set(v) = p.edit().putString("city", v).apply()
    var lat: Double
        get() = p.getFloat("lat", Cities.DEFAULT.lat.toFloat()).toDouble()
        set(v) = p.edit().putFloat("lat", v.toFloat()).apply()
    var lng: Double
        get() = p.getFloat("lng", Cities.DEFAULT.lng.toFloat()).toDouble()
        set(v) = p.edit().putFloat("lng", v.toFloat()).apply()

    /** تعديل يدوي بالدقايق لكل صلاة (لو عاوز تطابق نتيجة مسجدك). */
    fun adjust(pr: Prayer) = p.getInt("adj_${pr.name}", 0)
    fun setAdjust(pr: Prayer, minutes: Int) = p.edit().putInt("adj_${pr.name}", minutes.coerceIn(-15, 15)).apply()

    var method: com.hayyalasalah.prayer.Method
        get() = runCatching { com.hayyalasalah.prayer.Method.valueOf(p.getString("method", "EGYPT")!!) }.getOrDefault(com.hayyalasalah.prayer.Method.EGYPT)
        set(v) = p.edit().putString("method", v.name).apply()
    var hanafiAsr: Boolean
        get() = p.getBoolean("hanafi", false)
        set(v) = p.edit().putBoolean("hanafi", v).apply()

    fun times(date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Map<Prayer, ZonedDateTime> {
        val m = method
        return PrayerTimes.forDate(date, lat, lng, zone, m.fajr, m.isha, m.ishaMinutes, if (hanafiAsr) 2.0 else 1.0)
            .mapValues { (pr, t) -> t.plusMinutes(adjust(pr).toLong()) }
    }

    // ---------- القفل ----------
    /** بعد الأذان بكام دقيقة التطبيقات تتقفل */
    var lockDelayMin: Int
        get() = p.getInt("delay", 5).coerceIn(0, LockTimes.DELAY_MAX)
        set(v) = p.edit().putInt("delay", v.coerceIn(0, LockTimes.DELAY_MAX)).apply()

    /** أقل وقت للصلاة (بالدقايق) لكل صلاة — ملحوظة 9: الفجر من 5، والباقي من 7، ولحد 30. القيمة القديمة الأقل بتتظبط على الحد. */
    fun minMinutes(pr: Prayer) = LockTimes.clampMin(pr, p.getInt("min_${pr.name}", LockTimes.minFloor(pr)))
    fun setMinMinutes(pr: Prayer, m: Int) = p.edit().putInt("min_${pr.name}", LockTimes.clampMin(pr, m)).apply()

    /** السماح بعد الأذان لصلاة معيّنة؛ -1 = زي الإعداد العام */
    fun delayOverride(pr: Prayer) = p.getInt("delay_${pr.name}", -1).let { if (it < 0) -1 else it.coerceIn(0, LockTimes.DELAY_MAX) }
    fun setDelayOverride(pr: Prayer, m: Int) = p.edit().putInt("delay_${pr.name}", m).apply()
    fun delayFor(pr: Prayer) = delayOverride(pr).takeIf { it >= 0 } ?: lockDelayMin

    /**
     * طريقة الفتح: 0 = الموبايل على الأرض (السجود قدام الحساس)، 1 = في الجيب (تجريبي)،
     * 2 = من غير حساسات: الموبايل بعيد وزرار «صليت ✓» بعد أقل وقت للصلاة (قرار المالك 29 نوفمبر 2026).
     */
    var unlockMode: Int
        get() = p.getInt("unlock_mode", 0)
        set(v) = p.edit().putInt("unlock_mode", v).apply()
    val noSensors get() = unlockMode == NO_SENSORS

    // ---------- وضع الالتزام (قرار المالك 29 نوفمبر 2026) ----------
    // شغال = مفيش «طوارئ» ولا «صليت في المسجد» ولا إيقاف مؤقت؛ الخروج من القفل بالصلاة بس.
    // الإلغاء بيتنفّذ بعد ساعة من طلبه (وممكن الرجوع عنه قبلها).
    var strictOn: Boolean
        get() = p.getBoolean("strict_on", false)
        set(v) = p.edit().putBoolean("strict_on", v).putLong("strict_off_at", 0).apply()
    /** وقت تنفيذ الإلغاء (0 = مفيش طلب إلغاء) */
    var strictOffAt: Long
        get() = p.getLong("strict_off_at", 0)
        set(v) = p.edit().putLong("strict_off_at", v).apply()
    /** وضع الالتزام شغال دلوقتي (ولو ساعة الإلغاء خلصت بيتقفل هنا). */
    fun strict(now: Long = System.currentTimeMillis()): Boolean {
        val on = strictActive(strictOn, strictOffAt, now)
        if (!on && strictOn) strictOn = false
        return on
    }

    // ---------- الإيقاف المؤقت ----------
    /** القفل موقوف لحد الوقت ده (0 = مش موقوف) */
    var pauseUntil: Long
        get() = p.getLong("pause_until", 0)
        set(v) = p.edit().putLong("pause_until", v).apply()
    /** «الصلاة الجاية بس»: وقت أذانها اللي القفل بتاعه مايشتغلش */
    var skipAdhanMs: Long
        get() = p.getLong("skip_adhan", 0)
        set(v) = p.edit().putLong("skip_adhan", v).apply()
    fun paused(now: Long = System.currentTimeMillis()) = now < pauseUntil
    /** ملحوظة 7: «لحد ما أرجّعه بنفسي» = موقوف من غير ميعاد رجوع */
    val pausedForever get() = pauseUntil == Long.MAX_VALUE

    // ---------- ملحوظة 8: «محتاج دقيقة» (دقيقتين، مرة واحدة في كل قفل) ----------
    /** التطبيقات مفتوحة لحد الوقت ده والقفل لسه شغال */
    var graceUntil: Long
        get() = p.getLong("grace_until", 0)
        set(v) = p.edit().putLong("grace_until", v).apply()
    /** بداية القفل اللي المهلة اتاخدت فيه (عشان تبقى مرة واحدة بس) */
    var graceFor: Long
        get() = p.getLong("grace_for", 0)
        set(v) = p.edit().putLong("grace_for", v).apply()
    fun inGrace(now: Long = System.currentTimeMillis()) = now < graceUntil

    // ---------- القفل المتأخر (لو الموبايل قفل التطبيق والقفل فاته) ----------
    /** أذان آخر صلاة اتعامل مع قفلها (بدأ، أو اتلغى بإيقاف) — عشان القفل مايتكررش */
    var lastLockAdhan: Long
        get() = p.getLong("last_lock_adhan", 0)
        set(v) = p.edit().putLong("last_lock_adhan", v).apply()
    val lastLockAdhanSet get() = p.contains("last_lock_adhan")
    /** آخر قفل اتجهّز (عشان السجل مايتكررش مع كل إعادة جدولة) */
    var lastScheduledLock: String
        get() = p.getString("last_sched_lock", "")!!
        set(v) = p.edit().putString("last_sched_lock", v).apply()

    // ---------- وضع الجيب: العدّ الحالي (الخدمة بتكتبه والشاشة بتقراه) ----------
    var pocketCount: Int
        get() = p.getInt("pocket_count", 0)
        set(v) = p.edit().putInt("pocket_count", v).apply()

    // ---------- وضع الجيب: اللي التطبيق اتعلمه من صلاة المستخدم (على الموبايل بس) ----------
    /** الحد الشخصي بين القيام والجلوس (درجات). أقل من 0 = لسه ماتعلمش. */
    var pocketThreshold: Float
        get() = p.getFloat("pk_thr", -1f)
        set(v) = p.edit().putFloat("pk_thr", v).apply()
    var pocketStand: Float
        get() = p.getFloat("pk_stand", 0f)
        set(v) = p.edit().putFloat("pk_stand", v).apply()
    var pocketSit: Float
        get() = p.getFloat("pk_sit", 0f)
        set(v) = p.edit().putFloat("pk_sit", v).apply()
    var pocketTrainedAt: Long
        get() = p.getLong("pk_at", 0)
        set(v) = p.edit().putLong("pk_at", v).apply()
    val pocketTrained get() = pocketThreshold > 0f
    /** وضع الجيب شغال فعلًا = اختاره + اتعلم. لو ماتعلمش، الفتح بيبقى بالسجود عادي. */
    val pocketActive get() = unlockMode == 1 && pocketTrained
    /** «افتح بالسجود بدلًا من كده» للقفل الحالي (بوقت بدايته). */
    var sujudInsteadFor: Long
        get() = p.getLong("pk_sujud_for", 0)
        set(v) = p.edit().putLong("pk_sujud_for", v).apply()

    /**
     * ملحوظة 16: الزرار الرئيسي «قفل التطبيقات وقت الصلاة». التطبيق الجديد بيبدأ مقفول؛
     * اللي كان عنده التطبيق قبل كده (خلّص الصلاحيات) بيفضل شغال زي ما كان.
     */
    var lockMaster: Boolean
        get() = p.getBoolean("lock_master", onboarded)
        set(v) = p.edit().putBoolean("lock_master", v).apply()

    /** تثبيت قيمة الزرار الرئيسي أول مرة (قبل ما «onboarded» يتغيّر للمستخدم الجديد). */
    fun pinLockMaster() { if (!p.contains("lock_master")) lockMaster = onboarded }

    /** اختيار الصلاة نفسها (من غير الزرار الرئيسي) */
    fun lockPrayer(pr: Prayer) = p.getBoolean("lock_${pr.name}", true)
    fun lockEnabled(pr: Prayer) = lockMaster && lockPrayer(pr)
    fun setLockEnabled(pr: Prayer, on: Boolean) = p.edit().putBoolean("lock_${pr.name}", on).apply()

    /** فتح القفل لو صليت في المسجد: بعد الأذان بكام دقيقة */
    var mosqueMinutes: Int
        get() = p.getInt("mosque", 20)
        set(v) = p.edit().putInt("mosque", v).apply()

    var vibrateOnSujud: Boolean
        get() = p.getBoolean("vib", false)
        set(v) = p.edit().putBoolean("vib", v).apply()

    /** التطبيقات المسموحة وقت القفل (غير الاتصال والرسايل اللي مسموحين على طول) */
    var allowedApps: Set<String>
        get() = p.getStringSet("allowed", emptySet())!!.toSet()
        set(v) = p.edit().putStringSet("allowed", v).apply()

    /** نتيجة تجربة الحساس: null = لسه، true = شغال، false = مش شغال (الفتح بالوقت + زرار صليت) */
    var sensorWorks: Boolean?
        get() = if (p.contains("sensor_ok")) p.getBoolean("sensor_ok", true) else null
        set(v) { if (v == null) p.edit().remove("sensor_ok").apply() else p.edit().putBoolean("sensor_ok", v).apply() }

    // ---------- التنبيه لكل صلاة (مستقل عن القفل) ----------
    /** 0 = أذان كامل، 1 = تنبيه هادي، 2 = من غير تنبيه */
    fun alertMode(pr: Prayer): Int = p.getInt("alert_${pr.name}", 0)
    fun setAlertMode(pr: Prayer, mode: Int) {
        val e = p.edit().putInt("alert_${pr.name}", mode)
        if (mode != OFF) e.putInt("alert_last_${pr.name}", mode)
        e.apply()
    }
    fun alertOn(pr: Prayer) = alertMode(pr) != OFF
    /** الجرس: بيقفل التنبيه، ولما يتفتح بيرجع لآخر نوع كان مختار */
    fun toggleAlert(pr: Prayer) = setAlertMode(pr, if (alertOn(pr)) OFF else p.getInt("alert_last_${pr.name}", ADHAN))

    // ---------- الأذان ----------
    var adhanOn: Boolean
        get() = p.getBoolean("adhan_on", true)
        set(v) = p.edit().putBoolean("adhan_on", v).apply()
    /** ملف الأذان اللي اختاره المستخدم (تسجيل الشيخ) */
    var adhanUri: String?
        get() = p.getString("adhan_uri", null)
        set(v) = p.edit().putString("adhan_uri", v).apply()
    var adhanName: String?
        get() = p.getString("adhan_name", null)
        set(v) = p.edit().putString("adhan_name", v).apply()
    var fajrUri: String?
        get() = p.getString("fajr_uri", null)
        set(v) = p.edit().putString("fajr_uri", v).apply()
    var fajrName: String?
        get() = p.getString("fajr_name", null)
        set(v) = p.edit().putString("fajr_name", v).apply()

    /** 0 = زي الموبايل، 1 = فاتح، 2 = ليلي */
    var themeMode: Int
        get() = p.getInt("theme", 0)
        set(v) = p.edit().putInt("theme", v).apply()

    /** تعديل التاريخ الهجري (−1 / 0 / +1) لو مختلف عن المعلن في مصر */
    var hijriAdjust: Int
        get() = p.getInt("hijri_adj", 0)
        set(v) = p.edit().putInt("hijri_adj", v.coerceIn(-2, 2)).apply()

    /** التذكيرات: كلها مقفولة في الأول (قرار المالك) */
    fun reminderOn(r: com.hayyalasalah.remind.Reminder) = p.getBoolean("rem_${r.name}", false)
    fun setReminder(r: com.hayyalasalah.remind.Reminder, on: Boolean) = p.edit().putBoolean("rem_${r.name}", on).apply()

    /** ملحوظة 25: يوم تذكير الزكاة (اليوم، الشهر) هجري */
    var zakatDay: Pair<Int, Int>?
        get() = p.getInt("zakat_d", 0).takeIf { it > 0 }?.let { it to p.getInt("zakat_m", 1) }
        set(v) = p.edit().putInt("zakat_d", v?.first ?: 0).putInt("zakat_m", v?.second ?: 1).apply()

    /** قسم متابعة الصلوات (اختياري) */
    var trackingOn: Boolean
        get() = p.getBoolean("tracking", true)
        set(v) = p.edit().putBoolean("tracking", v).apply()

    /** ملحوظة 15: شاشة الترحيب (مرة واحدة بس) */
    var welcomed: Boolean
        get() = p.getBoolean("welcomed", false)
        set(v) = p.edit().putBoolean("welcomed", v).apply()

    var onboarded: Boolean
        get() = p.getBoolean("onboarded", false)
        set(v) = p.edit().putBoolean("onboarded", v).apply()

    // ---------- حالة القفل الحالية ----------
    data class Lock(
        val prayer: Prayer, val adhanMs: Long, val startMs: Long, val required: Int, val minMinutes: Int,
        val mosqueUntilMs: Long?, val trial: Boolean,
    )

    var lock: Lock?
        get() {
            if (!p.getBoolean("lk_on", false)) return null
            return Lock(
                Prayer.valueOf(p.getString("lk_prayer", Prayer.DHUHR.name)!!), p.getLong("lk_adhan", 0), p.getLong("lk_start", 0),
                p.getInt("lk_req", 8), p.getInt("lk_min", 5),
                p.getLong("lk_mosque", 0).takeIf { it > 0 }, p.getBoolean("lk_trial", false),
            )
        }
        set(v) {
            val e = p.edit()
            if (v == null) e.putBoolean("lk_on", false)
            else e.putBoolean("lk_on", true).putString("lk_prayer", v.prayer.name).putLong("lk_adhan", v.adhanMs)
                .putLong("lk_start", v.startMs).putInt("lk_req", v.required).putInt("lk_min", v.minMinutes)
                .putLong("lk_mosque", v.mosqueUntilMs ?: 0).putBoolean("lk_trial", v.trial)
            e.commit()
        }

    /** سجل الفتح (طوارئ / مسجد / سجود + التشخيص) — آخر 60 */
    fun log(text: String) {
        val now = java.text.SimpleDateFormat("d/M HH:mm", java.util.Locale("ar")).format(java.util.Date())
        val list = (listOf("$now — $text") + logs()).take(60)
        p.edit().putString("log", list.joinToString("\n")).apply()
    }
    fun logs(): List<String> = p.getString("log", "")!!.split("\n").filter { it.isNotBlank() }
}

data class City(val name: String, val lat: Double, val lng: Double)

object Cities {
    val ALL = listOf(
        City("القاهرة", 30.0444, 31.2357),
        City("الجيزة", 30.0131, 31.2089),
        City("الإسكندرية", 31.2001, 29.9187),
        City("دمياط", 31.4165, 31.8133),
        City("المنصورة", 31.0409, 31.3785),
        City("طنطا", 30.7865, 31.0004),
        City("الزقازيق", 30.5877, 31.5020),
        City("بنها", 30.4660, 31.1848),
        City("شبين الكوم", 30.5594, 31.0109),
        City("دمنهور", 31.0341, 30.4682),
        City("كفر الشيخ", 31.1107, 30.9388),
        City("بورسعيد", 31.2653, 32.3019),
        City("الإسماعيلية", 30.5965, 32.2715),
        City("السويس", 29.9668, 32.5498),
        City("الفيوم", 29.3084, 30.8428),
        City("بني سويف", 29.0661, 31.0994),
        City("المنيا", 28.1099, 30.7503),
        City("أسيوط", 27.1783, 31.1859),
        City("سوهاج", 26.5591, 31.6957),
        City("قنا", 26.1551, 32.7160),
        City("الأقصر", 25.6872, 32.6396),
        City("أسوان", 24.0889, 32.8998),
        City("الغردقة", 27.2579, 33.8116),
        City("شرم الشيخ", 27.9158, 34.3300),
        City("العريش", 31.1316, 33.7984),
        City("مرسى مطروح", 31.3543, 27.2373),
    )
    val DEFAULT = ALL[0]
}

/**
 * ملحوظة 9 (قرار المالك 30 نوفمبر 2026): حدود العدّادات.
 * القفل بعد الأذان: 0–30. أقل وقت: الفجر 5–30، والباقي 7–30.
 * وضع الالتزام: مسموح بس التغيير اللي بيشدّ القفل (السماح يقل، وأقل وقت يزيد).
 */
object LockTimes {
    const val DELAY_MAX = 30
    const val MIN_MAX = 30
    fun minFloor(pr: Prayer) = if (pr == Prayer.FAJR) 5 else 7
    fun clampMin(pr: Prayer, v: Int) = v.coerceIn(minFloor(pr), MIN_MAX)

    /** القيمة الجديدة بعد [delta] جوه [lo]..[hi]. في وضع الالتزام: لو [looser] صح للتغيير ده، القيمة مابتتغيرش (null). */
    fun step(value: Int, delta: Int, lo: Int, hi: Int, strict: Boolean, looserWhenUp: Boolean): Int? {
        val next = (value + delta).coerceIn(lo, hi)
        if (next == value) return value
        val looser = if (looserWhenUp) next > value else next < value
        return if (strict && looser) null else next
    }
}
