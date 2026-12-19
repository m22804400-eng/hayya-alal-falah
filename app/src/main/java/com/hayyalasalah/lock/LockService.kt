package com.hayyalasalah.lock

import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.provider.Telephony
import android.telecom.TelecomManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.hayyalasalah.R
import com.hayyalasalah.data.Prefs
import com.hayyalasalah.prayer.Prayer
import com.hayyalasalah.schedule.AdhanService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * طول ما الصلاة لسه: بيشوف أنهي تطبيق قدام (صلاحية «الوصول لبيانات الاستخدام»)،
 * ولو مش مسموح بيفتح شاشة «وقت الصلاة» فوقه (صلاحية «الظهور فوق التطبيقات»).
 * مش بيستخدم «إمكانية الوصول».
 */
class LockService : LifecycleService(), android.hardware.SensorEventListener {
    private var loop: Job? = null
    private var lastLaunch = 0L

    // وضع الجيب (تجريبي): العدّ بيحصل هنا عشان الشاشة بتبقى مطفية والموبايل في الجيب
    private var pocket: PocketCounter? = null
    private var gravity = GravityFilter()
    private var wake: android.os.PowerManager.WakeLock? = null

    private fun startPocket(lock: Prefs.Lock) {
        if (pocket != null) return
        val prefs = Prefs(this)
        // الحد الشخصي اللي اتعلمه من «علّم التطبيق على صلاتك» — مفيش معايرة قبل الصلاة
        pocket = PocketCounter(if (lock.trial) 1 else Pocket.sitsFor(lock.prayer.sujud / 2), prefs.pocketThreshold)
        gravity = GravityFilter()
        prefs.pocketCount = 0
        val sm = getSystemService(android.hardware.SensorManager::class.java)
        sm?.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER)?.let { sm.registerListener(this, it, android.hardware.SensorManager.SENSOR_DELAY_UI) }
        wake = getSystemService(android.os.PowerManager::class.java)
            ?.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "hayya:pocket")?.apply { acquire(60 * 60_000L) }
    }

    private fun stopPocket() {
        getSystemService(android.hardware.SensorManager::class.java)?.unregisterListener(this)
        runCatching { wake?.let { if (it.isHeld) it.release() } }
        wake = null; pocket = null
    }

    override fun onAccuracyChanged(sensor: android.hardware.Sensor?, accuracy: Int) {}

    override fun onSensorChanged(e: android.hardware.SensorEvent) {
        val p = pocket ?: return
        val prefs = Prefs(this)
        val a = gravity.push(e.values[0], e.values[1], e.values[2])
        if (p.onAngle(System.currentTimeMillis(), a)) prefs.pocketCount = p.count
    }

    override fun onDestroy() { stopPocket(); super.onDestroy() }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        val lock = Prefs(this).lock
        if (lock == null) { stopSelf(); return START_NOT_STICKY }
        ServiceCompat.startForeground(
            this, NOTIF_ID, notification(this, lock),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
        )
        if (prefs0().pocketActive) startPocket(lock)
        if (loop?.isActive != true) loop = lifecycleScope.launch { watch() }
        return START_STICKY
    }

    private fun prefs0() = Prefs(this)

    private suspend fun watch() {
        val prefs = Prefs(this)
        val allowed = baseAllowed(this)
        val comm = commAllowed(this)
        var forcedFor = 0L
        while (lifecycleScope.isActive) {
            val lock = prefs.lock ?: break
            val now = System.currentTimeMillis()
            if (lock.mosqueUntilMs != null && now >= lock.mosqueUntilMs) {
                prefs.log("${lock.prayer.label}: اتفتح بعد صلاة المسجد (${minutes(lock, now)} دقيقة)")
                end(this); break
            }
            // وضع الجيب: القعدات خلصت وأقل وقت عدّى ← فتح + إشعار (والتسجيل بسؤال)
            val pk = pocket
            if (pk != null && pk.done && now - lock.startMs >= lock.minMinutes * 60_000L) {
                if (!lock.trial) prefs.log("${lock.prayer.label}: اتفتح بوضع الجيب (${pk.count} قعدات، ${minutes(lock, now)} دقيقة)")
                pocketDone(this, lock)
                end(this); break
            }
            // ملحوظة 8: «محتاج دقيقة» — التطبيقات مفتوحة دقيقتين والقفل والعدّ شغالين
            if (prefs.inGrace(now)) { foregroundApp(now); delay(400); continue }
            val top = foregroundApp(now)
            // ملحوظة 28: بعد «محتاج دقيقتين» القفل يرجع مهما كان آخر تطبيق (حتى الستارة والشاشة الرئيسية)،
            // ما عدا المكالمات والطوارئ والرسايل والتطبيقات اللي المستخدم سامح بيها
            if (forceBackAfterGrace(prefs.graceFor == lock.startMs, LockActivity.shown, top, packageName, comm + prefs.allowedApps, now - lastLaunch)) {
                lastLaunch = now
                if (forcedFor != lock.startMs) { forcedFor = lock.startMs; prefs.log("${lock.prayer.label}: القفل رجع بعد الدقيقتين") }
                runCatching {
                    startActivity(Intent(this, LockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
                }
            } else if (top != null && top != packageName && top !in allowed && top !in prefs.allowedApps && now - lastLaunch > 700) {
                lastLaunch = now
                runCatching {
                    startActivity(Intent(this, LockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
                }
            }
            delay(400)
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private var lastTop: String? = null
    private var lastQuery = 0L

    /** آخر تطبيق اتفتح قدام المستخدم. */
    private fun foregroundApp(now: Long): String? {
        val usm = getSystemService(UsageStatsManager::class.java) ?: return null
        val events = usm.queryEvents(if (lastQuery == 0L) now - 60_000 else lastQuery - 1_000, now)
        val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            if (e.eventType == UsageEvents.Event.ACTIVITY_RESUMED || e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) lastTop = e.packageName
        }
        lastQuery = now
        return lastTop
    }

    companion object {
        const val NOTIF_ID = 200
        const val DONE_ID = 201

        fun minutes(lock: Prefs.Lock, now: Long = System.currentTimeMillis()) = ((now - lock.startMs) / 60_000).toInt()

        /** بعد الفتح بوضع الجيب: «تقبّل الله» + زرار «أيوه، سجّلها» (مايتسجلش من الحساسات لوحدها). */
        private fun pocketDone(c: Context, lock: Prefs.Lock) {
            AdhanService.channels(c)
            val b = NotificationCompat.Builder(c, AdhanService.CH_ADHAN)
                .setSmallIcon(R.drawable.ic_notif).setContentTitle("تقبّل الله")
                .setContentText(if (lock.trial) "التجربة نجحت — التطبيقات اتفتحت" else "التطبيقات اتفتحت. هل أتممت صلاة ${lock.prayer.label}؟")
                .setAutoCancel(true)
            if (!lock.trial && Prefs(c).trackingOn) {
                val i = Intent(c, com.hayyalasalah.track.TrackReceiver::class.java)
                    .putExtra("prayer", lock.prayer.name).putExtra("adhan", lock.adhanMs)
                b.addAction(0, "أيوه، سجّلها", PendingIntent.getBroadcast(c, 40, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            }
            c.getSystemService(NotificationManager::class.java).notify(DONE_ID, b.build())
        }

        /** الاتصال والرسايل والشاشة الرئيسية وواجهة النظام مسموحين على طول. */
        /** ملحوظة 28: المكالمات والطوارئ والرسايل بس (من غير الستارة والشاشة الرئيسية) */
        fun commAllowed(c: Context): Set<String> {
            val s = mutableSetOf("com.android.emergency", "com.google.android.dialer", "com.android.phone", "com.android.server.telecom")
            runCatching { c.getSystemService(TelecomManager::class.java)?.defaultDialerPackage }.getOrNull()?.let(s::add)
            runCatching { Telephony.Sms.getDefaultSmsPackage(c) }.getOrNull()?.let(s::add)
            return s
        }

        /**
         * ملحوظة 28: الدقيقتين اتاخدوا وخلصوا (الحلقة مش هنا لو لسه جوه المهلة) وشاشة القفل مش ظاهرة
         * ← ترجع كل ثانيتين، إلا لو قدامه مكالمة/طوارئ/رسايل أو تطبيق هو سامح بيه.
         */
        fun forceBackAfterGrace(graceUsed: Boolean, lockShown: Boolean, top: String?, self: String, exempt: Set<String>, sinceLastLaunchMs: Long): Boolean =
            graceUsed && !lockShown && top != self && (top == null || top !in exempt) && sinceLastLaunchMs > 2_000

        fun baseAllowed(c: Context): Set<String> {
            val s = mutableSetOf("com.android.systemui", "android")
            s += commAllowed(c)
            runCatching {
                c.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
            }.getOrNull()?.let(s::add)
            return s
        }

        fun notification(c: Context, lock: Prefs.Lock): android.app.Notification {
            AdhanService.channels(c)
            val open = PendingIntent.getActivity(c, 3, Intent(c, LockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
            return NotificationCompat.Builder(c, AdhanService.CH_LOCK)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle(if (lock.trial) "تجربة القفل" else "وقت صلاة ${lock.prayer.label}")
                .setContentText(if (lock.mosqueUntilMs != null) "هتتفتح الساعة ${AdhanService.time(lock.mosqueUntilMs)}" else "التطبيقات هتتفتح بعد الصلاة — ${lock.required} سجدات")
                .setOngoing(true)
                .setContentIntent(open)
                .build()
        }

        /** بداية القفل (من المنبّه، أو تجربة من الإعدادات). */
        /** [startMs]: بداية القفل (القفل المتأخر بيبدأ من ميعاده الأصلي — ملحوظة 14). */
        fun begin(c: Context, prayer: Prayer, adhanMs: Long, trial: Boolean, startMs: Long = System.currentTimeMillis()) {
            val prefs = Prefs(c)
            prefs.lock = Prefs.Lock(
                prayer = prayer, adhanMs = adhanMs, startMs = minOf(startMs, System.currentTimeMillis()),
                required = if (trial) 2 else prayer.sujud, minMinutes = if (trial) 0 else prefs.minMinutes(prayer),
                mosqueUntilMs = null, trial = trial,
            )
            prefs.pocketCount = 0
            if (!trial) { prefs.lastLockAdhan = adhanMs; prefs.log("${prayer.label}: بدأ القفل") }
            runCatching { ContextCompat.startForegroundService(c, Intent(c, LockService::class.java)) }
            runCatching { c.startActivity(Intent(c, LockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }

        fun refreshNotification(c: Context) {
            val lock = Prefs(c).lock ?: return
            c.getSystemService(NotificationManager::class.java).notify(NOTIF_ID, notification(c, lock))
        }

        /** ملحوظة 8: مدة «محتاج دقيقة» */
        const val GRACE_MS = 2 * 60_000L

        /** مسموح بالمهلة؟ مرة واحدة في كل قفل، ومش في التجربة ولا وضع الالتزام. */
        fun graceAllowed(prefs: Prefs, lock: Prefs.Lock, now: Long = System.currentTimeMillis()) =
            !lock.trial && !prefs.strict(now) && prefs.graceFor != lock.startMs

        fun startGrace(c: Context, now: Long = System.currentTimeMillis()): Boolean {
            val prefs = Prefs(c)
            val lock = prefs.lock ?: return false
            if (!graceAllowed(prefs, lock, now)) return false
            prefs.graceFor = lock.startMs
            prefs.graceUntil = now + GRACE_MS
            prefs.log("${lock.prayer.label}: محتاج دقيقتين — التليفون اتفتح دقيقتين (${minutes(lock, now)} دقيقة من القفل)")
            // ملحوظة 11: منبّه يرجّع القفل بعد الدقيقتين لو الموبايل قفل الخدمة
            runCatching { com.hayyalasalah.schedule.Scheduler.graceAlarm(c, prefs.graceUntil) }
            return true
        }

        fun end(c: Context) {
            Prefs(c).graceUntil = 0
            Prefs(c).lock = null
            c.getSystemService(NotificationManager::class.java).cancel(NOTIF_ID)
            c.stopService(Intent(c, LockService::class.java))
        }
    }
}
