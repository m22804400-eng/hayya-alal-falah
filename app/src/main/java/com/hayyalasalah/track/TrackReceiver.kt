package com.hayyalasalah.track

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.hayyalasalah.prayer.Prayer
import java.time.Instant
import java.time.ZoneId

/** زرار «أيوه، سجّلها» في إشعار وضع الجيب. */
class TrackReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val pr = runCatching { Prayer.valueOf(i.getStringExtra("prayer") ?: "") }.getOrNull() ?: return
        val d = Instant.ofEpochMilli(i.getLongExtra("adhan", System.currentTimeMillis())).atZone(ZoneId.systemDefault()).toLocalDate()
        Tracker(c).mark(d, pr, Tracker.Source.SUJUD)
        c.getSystemService(NotificationManager::class.java).cancel(com.hayyalasalah.lock.LockService.DONE_ID)
    }
}
