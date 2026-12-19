package com.hayyalasalah.schedule

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.hayyalasalah.R
import com.hayyalasalah.data.Prefs
import com.hayyalasalah.prayer.Prayer
import com.hayyalasalah.ui.MainActivity
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** تشغيل الأذان كامل (تسجيل الشيخ اللي اختاره المستخدم) مع إشعار فيه زرار إيقاف وموعد القفل. */
class AdhanService : Service() {
    private var player: MediaPlayer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopAll(); return START_NOT_STICKY }
        val prayer = runCatching { Prayer.valueOf(intent?.getStringExtra(Scheduler.EXTRA_PRAYER) ?: "") }.getOrDefault(Prayer.DHUHR)
        val adhanMs = intent?.getLongExtra(Scheduler.EXTRA_ADHAN_MS, System.currentTimeMillis()) ?: System.currentTimeMillis()
        val test = intent?.getBooleanExtra(EXTRA_TEST, false) == true
        val n = if (test) testNotification(this, prayer) else notification(this, prayer, adhanMs, playing = true)
        ServiceCompat.startForeground(
            this, NOTIF_ID, n,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0,
        )
        play(prayer, test)
        return START_NOT_STICKY
    }

    /** ملحوظة 13: الأذان الحقيقي (مش التجربة) بيكتب في السجل إذا اشتغل أو لأ */
    private var logPrayer: Prayer? = null

    private fun play(prayer: Prayer, test: Boolean = false) {
        val prefs = Prefs(this)
        logPrayer = if (test) null else prayer
        val uri = soundUri(this, prefs, prayer)
        player?.release()
        // لو ملف المستخدم اتمسح أو مابيشتغلش: الأذان الجاهز بدل السكوت
        var err: Throwable? = null
        player = runCatching { startPlayer(uri) }
            .recoverCatching { e -> err = e; startPlayer(builtIn(this, prayer == Prayer.FAJR)) }
            .getOrElse { e -> if (!test) prefs.log("أذان ${prayer.label} مااشتغلش (${e.javaClass.simpleName})"); finishPlaying(); null }
        if (player != null && !test) {
            val vol = runCatching { getSystemService(android.media.AudioManager::class.java).getStreamVolume(android.media.AudioManager.STREAM_ALARM) }.getOrDefault(-1)
            prefs.log("أذان ${prayer.label} اشتغل" + (if (err != null) " (بالأذان الجاهز — ملفك مااشتغلش)" else "") +
                (if (vol == 0) " — صوت المنبّه على صفر، الأذان مش هيتسمع" else ""))
        }
    }

    private fun startPlayer(uri: Uri) = MediaPlayer().apply {
        setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        setDataSource(this@AdhanService, uri)
        setOnCompletionListener { finishPlaying() }
        setOnErrorListener { _, what, extra ->
            logPrayer?.let { Prefs(this@AdhanService).log("أذان ${it.label} وقف بخطأ في التشغيل ($what/$extra)") }
            finishPlaying(); true
        }
        prepare()
        start()
    }

    /** الأذان خلص: الإشعار يفضل (من غير صوت) لحد ما يتقفل. */
    private fun finishPlaying() {
        player?.release(); player = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
        stopSelf()
    }

    private fun stopAll() {
        player?.release(); player = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
        stopSelf()
    }

    override fun onDestroy() { player?.release(); player = null; super.onDestroy() }

    companion object {
        const val ACTION_STOP = "com.hayyaalalfalah.ADHAN_STOP"
        const val NOTIF_ID = 100
        const val CH_ADHAN = "adhan"
        const val CH_LOCK = "lock"
        const val CH_QUIET = "quiet"
        const val EXTRA_TEST = "test"

        /**
         * ملحوظة 10: الأذان الجاهز جوه التطبيق — «Adhan Recordings from Doha, Qatar» (archive.org، Public Domain Mark 1.0):
         * ملف الفجر للفجر، وملف الظهر لباقي الصلوات.
         */
        fun builtIn(c: Context, fajr: Boolean): Uri =
            Uri.parse("android.resource://${c.packageName}/" + if (fajr) R.raw.adhan_doha_fajr else R.raw.adhan_doha_dhuhr)

        /** الصوت اللي هيشتغل: ملف المستخدم لو اختاره، وإلا الأذان الجاهز. الفجر: ملف الفجر ← ملف الأذان بتاعه ← فجر الدوحة. */
        fun soundUri(c: Context, prefs: Prefs, prayer: Prayer): Uri {
            val custom = if (prayer == Prayer.FAJR) prefs.fajrUri ?: prefs.adhanUri else prefs.adhanUri
            return custom?.let(Uri::parse) ?: builtIn(c, prayer == Prayer.FAJR)
        }

        /** تجربة الأذان من الإعدادات: صوت بس — مفيش قفل ولا تسجيل صلاة. */
        fun test(c: Context, fajr: Boolean) {
            val prayer = if (fajr) Prayer.FAJR else Prayer.DHUHR
            runCatching {
                ContextCompat.startForegroundService(
                    c, Intent(c, AdhanService::class.java)
                        .putExtra(Scheduler.EXTRA_PRAYER, prayer.name)
                        .putExtra(EXTRA_TEST, true),
                )
            }
        }

        private fun testNotification(c: Context, prayer: Prayer): Notification {
            channels(c)
            val stop = PendingIntent.getService(c, 1, Intent(c, AdhanService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
            return NotificationCompat.Builder(c, CH_ADHAN)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle(if (prayer == Prayer.FAJR) "تجربة أذان الفجر" else "تجربة الأذان")
                .setContentText("دي تجربة بس — مفيش قفل ولا تسجيل.")
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .addAction(0, "إيقاف الأذان", stop)
                .build()
        }

        fun channels(c: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = c.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CH_ADHAN, "الأذان", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null); description = "إشعار وقت الصلاة (الصوت من الأذان نفسه)"
            })
            nm.createNotificationChannel(NotificationChannel(CH_QUIET, "تنبيه هادي", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "صوت إشعار قصير بدل الأذان للصلوات اللي تختار لها كده"
            })
            nm.createNotificationChannel(NotificationChannel(CH_LOCK, "وقت الصلاة (القفل)", NotificationManager.IMPORTANCE_LOW).apply {
                description = "بيفضل ظاهر طول ما التطبيقات مقفولة"
            })
        }

        fun time(ms: Long): String =
            DateTimeFormatter.ofPattern("h:mm a", Locale("ar")).format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

        fun notification(c: Context, prayer: Prayer, adhanMs: Long, playing: Boolean, quiet: Boolean = false): Notification {
            channels(c)
            val prefs = Prefs(c)
            val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            val stop = PendingIntent.getService(c, 1, Intent(c, AdhanService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
            val lockAt = adhanMs + prefs.delayFor(prayer) * 60_000L
            val text = if (prefs.lockEnabled(prayer) && !prefs.paused() && prefs.skipAdhanMs != adhanMs)
                (if (prefs.delayFor(prayer) == 0) "التطبيقات اتقفلت مع الأذان — اتوضّى وجهّز سجادتك"
                else "التطبيقات هتتقفل الساعة ${time(lockAt)} (بعد ${prefs.delayFor(prayer)} دقيقة) — اتوضّى وجهّز سجادتك")
            else "حان الآن موعد صلاة ${prayer.label}"
            return NotificationCompat.Builder(c, if (quiet) CH_QUIET else CH_ADHAN)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle("حيّ على الفلاح — ${prayer.label}")
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .apply { if (playing) addAction(0, "إيقاف الأذان", stop) }
                .build()
        }

        fun start(c: Context, prayer: Prayer, adhanMs: Long) {
            val prefs = Prefs(c)
            // التنبيه لكل صلاة مستقل عن القفل: مقفول = مفيش إشعار أذان خالص (القفل بيشتغل عادي)
            when (prefs.alertMode(prayer)) {
                Prefs.OFF -> return
                Prefs.QUIET -> {
                    channels(c)
                    c.getSystemService(NotificationManager::class.java).notify(NOTIF_ID, notification(c, prayer, adhanMs, playing = false, quiet = true))
                    return
                }
            }
            if (!prefs.adhanOn) {
                c.getSystemService(NotificationManager::class.java).notify(NOTIF_ID, notification(c, prayer, adhanMs, playing = false))
                return
            }
            runCatching {
                ContextCompat.startForegroundService(
                    c, Intent(c, AdhanService::class.java).putExtra(Scheduler.EXTRA_PRAYER, prayer.name).putExtra(Scheduler.EXTRA_ADHAN_MS, adhanMs),
                )
            }.onFailure {
                c.getSystemService(NotificationManager::class.java).notify(NOTIF_ID, notification(c, prayer, adhanMs, playing = false))
            }
        }
    }
}
