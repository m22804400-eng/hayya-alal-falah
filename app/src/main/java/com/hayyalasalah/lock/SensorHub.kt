package com.hayyalasalah.lock

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * الحساسات التلاتة مع بعض: القرب (لو شغال)، والإضاءة (بديل)، والحركة (الثبات على الأرض).
 * السجدة «قرب» لو أي واحد من القرب أو الإضاءة حسّ.
 */
class SensorHub(context: Context, private val onChange: () -> Unit) : SensorEventListener {
    private val sm = context.getSystemService(SensorManager::class.java)
    val proximity: Sensor? = sm?.getDefaultSensor(Sensor.TYPE_PROXIMITY)
    val light: Sensor? = sm?.getDefaultSensor(Sensor.TYPE_LIGHT)
    private val accel: Sensor? = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    val lightDip = LightDip()
    var proxValue: Float? = null; private set
    var proxNear = false; private set
    /** القرب اتغيّر ولو مرة (يعني الحساس فعلًا بيوصل للتطبيق) */
    var proxEverChanged = false; private set
    var lux: Float? = null; private set
    var z = 0f; private set
    var stable = true; private set
    private var lastMag = 9.81f
    private var lastJerk = 0L

    val near get() = proxNear || lightDip.near
    val hasAny get() = proximity != null || light != null

    fun start() {
        listOfNotNull(proximity, light, accel).forEach { sm?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
    }

    fun stop() = sm?.unregisterListener(this)

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onSensorChanged(e: SensorEvent) {
        val t = System.currentTimeMillis()
        when (e.sensor.type) {
            Sensor.TYPE_PROXIMITY -> {
                val v = e.values[0]
                if (proxValue != null && proxValue != v) proxEverChanged = true
                proxValue = v
                proxNear = v < (proximity?.maximumRange ?: 5f).coerceAtMost(5f)
            }
            Sensor.TYPE_LIGHT -> {
                lux = e.values[0]
                lightDip.onLux(t, e.values[0])
            }
            Sensor.TYPE_ACCELEROMETER -> {
                val x = e.values[0]; val y = e.values[1]; z = e.values[2]
                val mag = sqrt(x * x + y * y + z * z)
                if (abs(mag - lastMag) > 1.5f) lastJerk = t
                lastMag = mag
                // مفرود (الشاشة لفوق) ومن غير هزّة في آخر ثانية
                stable = z > 7.5f && abs(x) < 3f && abs(y) < 3f && t - lastJerk > 1_000
            }
        }
        onChange()
    }
}
