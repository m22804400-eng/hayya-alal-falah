package com.hayyalasalah.remind

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.hayyalasalah.R
import com.hayyalasalah.data.Prefs
import com.hayyalasalah.prayer.Hijri
import com.hayyalasalah.ui.MainActivity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * التذكيرات الاختيارية. كلها مقفولة أول ما التطبيق يتسطب، وكل واحدة بمفتاح لوحدها.
 * بمنبّه غير دقيق (نافذة ربع ساعة) عشان البطارية.
 */
enum class Reminder(val title: String, val desc: String) {
    MON_THU("صيام الاتنين والخميس", "الساعة 8 بالليل يوم الحد والأربع"),
    WHITE_DAYS("الأيام البيض", "الساعة 8 بالليل قبل 13 و14 و15 من الشهر الهجري"),
    FRIDAY("يوم الجمعة", "الجمعة الساعة 9 الصبح"),
    KAHF("سورة الكهف", "الجمعة الساعة 10 الصبح"),
    SALAWAT("الصلاة على النبي ﷺ يوم الجمعة", "الجمعة الساعة 1 الضهر"),
    /** ملحوظة 25: بيتفعّل من حاسبة الزكاة بس (مش من صفحة التذكيرات) */
    ZAKAT("زكاة المال", "كل سنة هجرية في اليوم اللي اخترته");

    fun enabled(p: Prefs) = p.reminderOn(this)

    /** أقرب موعد للتذكير ده بعد [now] (في الـ 35 يوم الجايين) ونصّه. */
    fun next(now: LocalDateTime, hijriAdjust: Int, zakatDay: Pair<Int, Int>? = null): Pair<LocalDateTime, String>? {
        if (this == ZAKAT && zakatDay == null) return null
        for (d in 0L..35L) {
            val date = now.toLocalDate().plusDays(d)
            val at = when (this) {
                MON_THU -> if (date.dayOfWeek == DayOfWeek.SUNDAY || date.dayOfWeek == DayOfWeek.WEDNESDAY) date.atTime(20, 0) else null
                WHITE_DAYS -> if (Hijri.of(date.plusDays(1), hijriAdjust).day in 13..15) date.atTime(20, 0) else null
                FRIDAY -> if (date.dayOfWeek == DayOfWeek.FRIDAY) date.atTime(9, 0) else null
                KAHF -> if (date.dayOfWeek == DayOfWeek.FRIDAY) date.atTime(10, 0) else null
                SALAWAT -> if (date.dayOfWeek == DayOfWeek.FRIDAY) date.atTime(13, 0) else null
                ZAKAT -> Hijri.of(date, hijriAdjust).let { h -> if (h.day == zakatDay!!.first && h.month == zakatDay.second) date.atTime(10, 0) else null }
            } ?: continue
            if (!at.isAfter(now)) continue
            return at to text(date, hijriAdjust)
        }
        return null
    }

    private fun text(date: LocalDate, adj: Int): String = when (this) {
        MON_THU -> "بكره ${if (date.dayOfWeek == DayOfWeek.SUNDAY) "الاتنين" else "الخميس"} — لو ناوي تصوم، افتكر تتسحّر"
        WHITE_DAYS -> Hijri.of(date.plusDays(1), adj).let { "بكره ${it.day} ${it.monthName} من الأيام البيض — لو ناوي تصوم، افتكر تتسحّر" }
        FRIDAY -> "جمعة مباركة — افتكر الغسل والتبكير لصلاة الجمعة"
        KAHF -> "تذكير بقراءة سورة الكهف النهارده"
        SALAWAT -> "تذكير بالإكثار من الصلاة على النبي ﷺ النهارده"
        ZAKAT -> "النهارده ميعاد زكاة مالك (${Hijri.of(date, adj)}) — افتح «حاسبة الزكاة» واحسبها"
    }
}

object Reminders {
    const val CH = "reminders"
    private const val ACTION = "com.hayyaalalfalah.REMIND"

    fun reschedule(c: Context) {
        val p = Prefs(c)
        val now = LocalDateTime.now()
        val next = Reminder.entries.filter { it.enabled(p) }.mapNotNull { r -> r.next(now, p.hijriAdjust, p.zakatDay)?.let { Triple(r, it.first, it.second) } }.minByOrNull { it.second }
        val am = c.getSystemService(AlarmManager::class.java)
        val intent = Intent(c, ReminderReceiver::class.java).setAction(ACTION)
        if (next == null) {
            PendingIntent.getBroadcast(c, 30, intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)?.let { am.cancel(it) }
            return
        }
        val (r, at, text) = next
        val pi = PendingIntent.getBroadcast(
            c, 30, intent.putExtra("r", r.name).putExtra("t", text), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val ms = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        am.setWindow(AlarmManager.RTC_WAKEUP, ms, 15 * 60_000L, pi)
    }

    fun post(c: Context, r: Reminder, text: String) {
        val nm = c.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(CH, "التذكيرات", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(c, 31, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        nm.notify(300 + r.ordinal, NotificationCompat.Builder(c, CH).setSmallIcon(R.drawable.ic_notif).setContentTitle(r.title)
            .setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text)).setContentIntent(open).setAutoCancel(true).build())
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        com.hayyalasalah.schedule.Scheduler.catchUp(c)
        val r = runCatching { Reminder.valueOf(i.getStringExtra("r") ?: "") }.getOrNull()
        if (r != null && Prefs(c).reminderOn(r)) Reminders.post(c, r, i.getStringExtra("t") ?: r.title)
        Reminders.reschedule(c)
    }
}
