package com.hayyalasalah.schedule

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import com.hayyalasalah.data.Prefs
import com.hayyalasalah.lock.LockService
import com.hayyalasalah.prayer.Prayer
import com.hayyalasalah.ui.MainActivity
import java.time.LocalDate
import java.time.ZonedDateTime

/** الأحداث الجاية: أذان الصلاة الجاية، وقفل التطبيقات بعدها بـ [Prefs.lockDelayMin]. */
object Scheduler {
    const val ACTION_ADHAN = "com.hayyaalalfalah.ADHAN"
    const val ACTION_LOCK = "com.hayyaalalfalah.LOCK"
    /** ملحوظة 11: نهاية «محتاج دقيقتين» — منبّه حقيقي يرجّع القفل */
    const val ACTION_GRACE = "com.hayyaalalfalah.GRACE_END"
    const val EXTRA_PRAYER = "prayer"
    const val EXTRA_ADHAN_MS = "adhan_ms"

    data class Next(val prayer: Prayer, val at: ZonedDateTime)

    /** الصلاة الجاية بعد [now] (النهارده أو بكرة). */
    fun nextPrayer(prefs: Prefs, now: ZonedDateTime = ZonedDateTime.now()): Next {
        for (d in 0L..1L) {
            val date: LocalDate = now.toLocalDate().plusDays(d)
            val t = prefs.times(date, now.zone)
            Prayer.FIVE.forEach { pr -> val at = t.getValue(pr); if (at.isAfter(now)) return Next(pr, at) }
        }
        val t = prefs.times(now.toLocalDate().plusDays(2), now.zone)
        return Next(Prayer.FAJR, t.getValue(Prayer.FAJR))
    }

    /** القفل الجاي: أول صلاة القفل بتاعها مفعّل ووقت القفل (الأذان + التأخير) لسه ماجاش. */
    private fun nextLock(prefs: Prefs, now: ZonedDateTime): Pair<Prayer, ZonedDateTime>? {
        for (d in -1L..2L) {
            val t = prefs.times(now.toLocalDate().plusDays(d), now.zone)
            Prayer.FIVE.forEach { pr ->
                val adhan = t.getValue(pr)
                if (prefs.lockEnabled(pr) && adhan.plusMinutes(prefs.delayFor(pr).toLong()).isAfter(now)) return pr to adhan
            }
        }
        return null
    }

    fun rescheduleAll(context: Context) {
        runCatching { com.hayyalasalah.widget.PrayerWidget.update(context) }
        runCatching { com.hayyalasalah.remind.Reminders.reschedule(context) }
        val prefs = Prefs(context)
        // هامش نص دقيقة: عشان المنبّه اللي لسه رانّ مايتجدولش تاني
        val now = ZonedDateTime.now().plusSeconds(30)
        val next = nextPrayer(prefs, now)
        set(context, 1, next.at.toInstant().toEpochMilli(), ACTION_ADHAN, next.prayer, next.at.toInstant().toEpochMilli())
        nextLock(prefs, now)?.let { (pr, adhan) ->
            val at = adhan.plusMinutes(prefs.delayFor(pr).toLong()).toInstant().toEpochMilli()
            set(context, 2, at, ACTION_LOCK, pr, adhan.toInstant().toEpochMilli())
            // سطر في السجل لكل قفل جديد بيتجهّز (مرة واحدة، مش مع كل فتحة للتطبيق)
            val key = "${pr.name}@$at"
            if (prefs.lastScheduledLock != key) {
                prefs.lastScheduledLock = key
                prefs.log("اتجهّز قفل ${pr.label} الساعة ${AdhanService.time(at)}")
            }
        }
    }

    /** أقصى تأخير نبدأ بعده القفل اللي فات (بالدقايق) */
    const val LATE_WINDOW_MIN = 30L

    /**
     * القفل المتأخر: لو الموبايل قفل التطبيق في الخلفية والقفل ماابتداش في ميعاده،
     * أول ما التطبيق يشتغل بأي شكل (فتح، أذان، تذكير، ويدجت، تشغيل الموبايل) القفل يبدأ لو لسه في آخر [LATE_WINDOW_MIN] دقيقة.
     * القفل اللي اتعامل معاه قبل كده (بدأ أو اتلغى بإيقاف) مابيتكررش.
     */
    fun catchUp(context: Context) = runCatching {
        endStale(context)
        val prefs = Prefs(context)
        val now = ZonedDateTime.now()
        val cands = (-1L..0L).flatMap { d ->
            val t = prefs.times(now.toLocalDate().plusDays(d), now.zone)
            Prayer.FIVE.filter { prefs.lockEnabled(it) }.map { pr ->
                val adhan = t.getValue(pr).toInstant().toEpochMilli()
                LateLock.Cand(pr, adhan, adhan + prefs.delayFor(pr) * 60_000L)
            }
        }
        val due = LateLock.pick(cands, now.toInstant().toEpochMilli(), LATE_WINDOW_MIN * 60_000L) ?: return@runCatching
        // أول مرة بعد التحديث: نعلّم بس، من غير ما نقفل (عشان مانقفلش صلاة اتقفلت قبل التحديث)
        if (!prefs.lastLockAdhanSet) { prefs.lastLockAdhan = due.adhanMs; return@runCatching }
        if (prefs.lastLockAdhan == due.adhanMs || prefs.lock != null) return@runCatching
        prefs.lastLockAdhan = due.adhanMs
        val late = (now.toInstant().toEpochMilli() - due.lockMs) / 60_000L
        when {
            prefs.paused() -> prefs.log("${due.prayer.label}: القفل ماتشغّلش (" + (if (prefs.pausedForever) "متوقف لحد ما يرجّعه" else "إيقاف مؤقت لحد ${AdhanService.time(prefs.pauseUntil)}") + ")")
            prefs.skipAdhanMs == due.adhanMs -> { prefs.skipAdhanMs = 0; prefs.log("${due.prayer.label}: القفل ماتشغّلش (إيقاف مؤقت للصلاة دي)") }
            else -> {
                prefs.log("${due.prayer.label}: القفل اتأخر $late دقيقة (الموبايل كان قافل التطبيق في الخلفية)")
                // ملحوظة 14: أقل وقت للصلاة بيتحسب من ميعاد القفل الأصلي
                LockService.begin(context, due.prayer, due.adhanMs, trial = false, startMs = due.lockMs)
            }
        }
    }

    /** ميعاد قفل الصلاة اللي بعد أذان [adhanMs] (أذانها + التأخير بتاعها)، أو null. */
    fun nextLockAfter(prefs: Prefs, adhanMs: Long): Long? {
        val zone = java.time.ZoneId.systemDefault()
        val day = java.time.Instant.ofEpochMilli(adhanMs).atZone(zone).toLocalDate()
        return (0L..1L).flatMap { d -> prefs.times(day.plusDays(d), zone).map { (pr, t) -> pr to t.toInstant().toEpochMilli() } }
            .filter { it.first in Prayer.FIVE && it.second > adhanMs }
            .minByOrNull { it.second }
            ?.let { (pr, t) -> t + prefs.delayFor(pr) * 60_000L }
    }

    /**
     * ملحوظة 12: قفل فضل متسجّل «شغال» من غير ما يتفتح (الموبايل قفل خدمة القفل) بيتقفل لوحده
     * أول ما ميعاد قفل الصلاة اللي بعده ييجي، عشان مايمنعش القفل الجاي ولا القفل المتأخر.
     */
    fun endStale(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean = runCatching {
        val prefs = Prefs(context)
        val lock = prefs.lock ?: return@runCatching false
        if (!StaleLock.isStale(lock.trial, lock.startMs, nextLockAfter(prefs, lock.adhanMs), nowMs)) return@runCatching false
        if (!lock.trial) prefs.log("قفل ${lock.prayer.label} اتقفل لوحده (فضل معلّق من غير فتح)")
        LockService.end(context)
        true
    }.getOrDefault(false)

    /** ملحوظة 11 و17: منبّه نهاية «محتاج دقيقتين» */
    fun graceAlarm(context: Context, atMs: Long) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            context, 4, Intent(context, AlarmReceiver::class.java).setAction(ACTION_GRACE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // ملحوظة 17: «منبّه ساعة» زي منبّه القفل — مابيتأجّلش في توفير البطارية (كان بيتأخر ~8 دقايق)
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (exact) {
            val show = PendingIntent.getActivity(context, 9, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            am.setAlarmClock(AlarmManager.AlarmClockInfo(atMs, show), pi)
        } else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi)
    }

    private fun set(context: Context, code: Int, atMs: Long, action: String, prayer: Prayer, adhanMs: Long) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            context, code,
            Intent(context, AlarmReceiver::class.java).setAction(action).putExtra(EXTRA_PRAYER, prayer.name).putExtra(EXTRA_ADHAN_MS, adhanMs),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (exact) {
            // منبّه زي المنبّه العادي: أدق حاجة وبيصحّي الموبايل
            val show = PendingIntent.getActivity(context, 9, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            am.setAlarmClock(AlarmManager.AlarmClockInfo(atMs, show), pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi)
        }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prefs = Prefs(context)
        val prayer = runCatching { Prayer.valueOf(intent.getStringExtra(Scheduler.EXTRA_PRAYER) ?: "") }.getOrNull()
        val adhanMs = intent.getLongExtra(Scheduler.EXTRA_ADHAN_MS, System.currentTimeMillis())
        if (intent.action != Scheduler.ACTION_LOCK) Scheduler.catchUp(context) else Scheduler.endStale(context)
        when (intent.action) {
            Scheduler.ACTION_GRACE -> {
                // ملحوظة 11: الدقيقتين خلصوا — القفل يرجع حتى لو الموبايل قفل الخدمة
                val lock = prefs.lock
                if (lock != null && prefs.graceFor == lock.startMs) {
                    prefs.graceUntil = 0
                    prefs.log("${lock.prayer.label}: الدقيقتين خلصوا والقفل رجع")
                    runCatching { ContextCompat.startForegroundService(context, Intent(context, LockService::class.java)) }
                    runCatching { context.startActivity(Intent(context, com.hayyalasalah.lock.LockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
                return
            }
            Scheduler.ACTION_ADHAN -> if (prayer != null) {
                AdhanService.start(context, prayer, adhanMs)
            }
            Scheduler.ACTION_LOCK -> if (prayer != null && prefs.lockEnabled(prayer)) {
                // ملحوظة 13: نعرف إن المنبّه رنّ فعلًا
                prefs.log("منبّه قفل ${prayer.label} رنّ")
                // الإيقاف المؤقت (بالبصمة): مفيش قفل يبدأ
                when {
                    // القفل المتأخر بدأه قبل كده
                    prefs.lastLockAdhan == adhanMs && prefs.lastLockAdhanSet -> Unit
                    prefs.paused() -> { prefs.lastLockAdhan = adhanMs; prefs.log("${prayer.label}: القفل ماتشغّلش (" + (if (prefs.pausedForever) "متوقف لحد ما يرجّعه" else "إيقاف مؤقت لحد ${AdhanService.time(prefs.pauseUntil)}") + ")") }
                    prefs.skipAdhanMs == adhanMs -> { prefs.lastLockAdhan = adhanMs; prefs.skipAdhanMs = 0; prefs.log("${prayer.label}: القفل ماتشغّلش (إيقاف مؤقت للصلاة دي)") }
                    else -> LockService.begin(context, prayer, adhanMs, trial = false)
                }
            }
        }
        Scheduler.rescheduleAll(context)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Scheduler.catchUp(context)
        Scheduler.rescheduleAll(context)
        if (Prefs(context).pausedForever) com.hayyalasalah.lock.LockPause.showStopped(context)
        if (Prefs(context).lock != null) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, LockService::class.java)) }
        }
    }
}

/** ملحوظة 12: القفل المعلّق (من غير أندرويد، عشان الاختبار). */
object StaleLock {
    /** التجربة بتتقفل بعد ساعة؛ القفل الحقيقي أول ما ميعاد قفل الصلاة اللي بعده ييجي. */
    fun isStale(trial: Boolean, startMs: Long, nextLockMs: Long?, nowMs: Long): Boolean =
        if (trial) nowMs - startMs > 60 * 60_000L else nextLockMs != null && nowMs >= nextLockMs
}

/** اختيار القفل المتأخر (من غير أندرويد، عشان الاختبار). */
object LateLock {
    data class Cand(val prayer: Prayer, val adhanMs: Long, val lockMs: Long)

    /** آخر قفل ميعاده جه في آخر [windowMs]، بشرط إن أذان الصلاة اللي بعده ماجاش. */
    fun pick(cands: List<Cand>, nowMs: Long, windowMs: Long): Cand? {
        val sorted = cands.sortedBy { it.adhanMs }
        val due = sorted.filter { it.lockMs <= nowMs && nowMs - it.lockMs <= windowMs }.maxByOrNull { it.lockMs } ?: return null
        val nextAdhan = sorted.firstOrNull { it.adhanMs > due.adhanMs }?.adhanMs
        return if (nextAdhan != null && nextAdhan <= nowMs) null else due
    }
}
