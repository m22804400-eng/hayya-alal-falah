package com.hayyalasalah.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.widget.RemoteViews
import com.hayyalasalah.R
import com.hayyalasalah.data.Prefs
import com.hayyalasalah.prayer.Prayer
import com.hayyalasalah.schedule.Scheduler
import com.hayyalasalah.ui.MainActivity
import com.hayyalasalah.ui.timeFmt
import java.time.ZonedDateTime

/**
 * ويدجت الشاشة الرئيسية. العداد بيمشي من النظام نفسه (Chronometer) من غير ما التطبيق يصحى كل دقيقة؛
 * الويدجت بيتحدّث بس مع كل أذان، وأول اليوم، ولما الإعدادات تتغير.
 */
class PrayerWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        com.hayyalasalah.schedule.Scheduler.catchUp(context)
        update(context)
    }

    companion object {
        private val IDS = intArrayOf(R.id.p0, R.id.p1, R.id.p2, R.id.p3, R.id.p4)

        fun update(c: Context) {
            val manager = AppWidgetManager.getInstance(c)
            val ids = manager.getAppWidgetIds(ComponentName(c, PrayerWidget::class.java))
            if (ids.isEmpty()) return
            val prefs = Prefs(c)
            val now = ZonedDateTime.now()
            val next = Scheduler.nextPrayer(prefs, now)
            val today = prefs.times(now.toLocalDate(), now.zone)
            val v = RemoteViews(c.packageName, R.layout.widget_prayer)
            v.setTextViewText(R.id.next_label, "${next.prayer.label} — ${timeFmt.format(next.at)}")
            v.setTextViewText(R.id.city, prefs.cityName)
            val leftMs = next.at.toInstant().toEpochMilli() - System.currentTimeMillis()
            v.setChronometer(R.id.countdown, SystemClock.elapsedRealtime() + leftMs, null, true)
            v.setChronometerCountDown(R.id.countdown, true)
            Prayer.FIVE.forEachIndexed { i, pr -> v.setTextViewText(IDS[i], "${pr.label}\n${timeFmt.format(today.getValue(pr))}") }
            v.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(c, 20, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            manager.updateAppWidget(ids, v)
        }
    }
}
