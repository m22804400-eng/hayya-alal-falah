package com.hayyalasalah.lock

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.hayyalasalah.R
import com.hayyalasalah.data.Prefs
import com.hayyalasalah.schedule.AdhanService

/**
 * «علّم التطبيق على صلاتك» (وضع الجيب، تجريبي): بيسجّل زاوية الفخد وانت بتصلي ركعتين والموبايل في الجيب،
 * وبعد «خلصت» بيحسب زاوية قيامك وجلوسك والحد بينهم (PocketTrainer). مفيش قفل ولا فتح هنا.
 * شغال كخدمة عشان يكمّل والشاشة مطفية. الأرقام بتتحفظ على الموبايل بس.
 */
class PocketRecordService : Service(), SensorEventListener {
    private val filter = GravityFilter()
    private val samples = ArrayList<Pair<Long, Float>>()
    private var wake: PowerManager.WakeLock? = null
    private var lastAt = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            // «خلصت» اتداس تاني بعد ما التعليم خلص: مانمسحش النتيجة
            if (state(this).getBoolean("on", false) && samples.isNotEmpty()) finishTraining() else stopSelf()
            return START_NOT_STICKY
        }
        AdhanService.channels(this)
        val n = NotificationCompat.Builder(this, AdhanService.CH_LOCK).setSmallIcon(R.drawable.ic_notif)
            .setContentTitle("بيتعلم على صلاتك").setContentText("صلّي ركعتين والموبايل في جيب البنطلون، وبعدها دوس «خلصت»").setOngoing(true).build()
        ServiceCompat.startForeground(this, ID, n, if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        samples.clear()
        state(this).edit().putBoolean("on", true).putLong("start", System.currentTimeMillis()).putFloat("angle", -1f).remove("res").apply()
        val sm = getSystemService(SensorManager::class.java)
        sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        wake = getSystemService(PowerManager::class.java)?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "hayya:train")?.apply { acquire(MAX_MS) }
        return START_NOT_STICKY
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onSensorChanged(e: SensorEvent) {
        val t = System.currentTimeMillis()
        val a = filter.push(e.values[0], e.values[1], e.values[2])
        if (t - lastAt < 100) return // 10 قرايات في الثانية كفاية
        lastAt = t
        samples += t to a
        state(this).edit().putFloat("angle", a).apply()
        if (samples.first().first + MAX_MS < t) finishTraining() // 15 دقيقة ومادستش «خلصت»
    }

    private var finished = false

    private fun finishTraining() {
        if (finished) return
        finished = true
        getSystemService(SensorManager::class.java)?.unregisterListener(this)
        val r = PocketTrainer.learn(samples)
        val prefs = Prefs(this)
        val res = when (r) {
            is PocketTrainer.Result.Ok -> {
                prefs.pocketThreshold = r.threshold; prefs.pocketStand = r.stand; prefs.pocketSit = r.sit
                prefs.pocketTrainedAt = System.currentTimeMillis()
                "ok|${r.stand.toInt()}|${r.sit.toInt()}|${r.threshold.toInt()}"
            }
            is PocketTrainer.Result.TooClose -> "close|${r.stand.toInt()}|${r.sit.toInt()}"
            is PocketTrainer.Result.WrongCount -> "count|${r.counted}"
            PocketTrainer.Result.TooShort -> "short"
        }
        state(this).edit().putBoolean("on", false).putString("res", res).apply()
        samples.clear()
        stopSelf()
    }

    override fun onDestroy() {
        getSystemService(SensorManager::class.java)?.unregisterListener(this)
        runCatching { wake?.let { if (it.isHeld) it.release() } }
        getSystemService(NotificationManager::class.java).cancel(ID)
        if (state(this).getBoolean("on", false)) state(this).edit().putBoolean("on", false).apply()
        super.onDestroy()
    }

    companion object {
        const val ID = 210
        const val STOP = "com.hayyaalalfalah.REC_STOP"
        const val MAX_MS = 15 * 60_000L
        fun state(c: Context) = c.getSharedPreferences("pocket_rec", Context.MODE_PRIVATE)
        fun start(c: Context) = ContextCompat.startForegroundService(c, Intent(c, PocketRecordService::class.java))
        fun stop(c: Context) = c.startService(Intent(c, PocketRecordService::class.java).setAction(STOP))
    }
}
