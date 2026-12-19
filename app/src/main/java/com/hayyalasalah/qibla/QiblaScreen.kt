package com.hayyalasalah.qibla

import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hayyalasalah.data.Prefs
import com.hayyalasalah.ui.HCard
import com.hayyalasalah.ui.Hayya
import com.hayyalasalah.ui.LocalPalette
import com.hayyalasalah.ui.Note
import com.hayyalasalah.ui.SubPage
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** بوصلة القبلة من حساسات الموبايل، من غير نت (الموقع المحفوظ + الانحراف المغناطيسي من النظام). */
@Composable
fun QiblaScreen(prefs: Prefs, back: () -> Unit) {
    val c = LocalContext.current
    val pal = LocalPalette.current
    BackHandler(onBack = back)
    val qibla = remember { Qibla.bearing(prefs.lat, prefs.lng) }
    var heading by remember { mutableStateOf<Float?>(null) }
    var field by remember { mutableStateOf(0f) }
    var accuracy by remember { mutableIntStateOf(SensorManager.SENSOR_STATUS_ACCURACY_HIGH) }
    var flat by remember { mutableStateOf(true) }
    val sm = remember { c.getSystemService(SensorManager::class.java) }
    val declination = remember {
        GeomagneticField(prefs.lat.toFloat(), prefs.lng.toFloat(), 0f, System.currentTimeMillis()).declination
    }
    DisposableEffect(Unit) {
        val rot = FloatArray(9); val ori = FloatArray(3)
        val l = object : SensorEventListener {
            override fun onAccuracyChanged(s: Sensor?, a: Int) { if (s?.type == Sensor.TYPE_MAGNETIC_FIELD || s?.type == Sensor.TYPE_ROTATION_VECTOR) accuracy = a }
            override fun onSensorChanged(e: SensorEvent) {
                when (e.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(rot, e.values)
                        SensorManager.getOrientation(rot, ori)
                        val az = (Math.toDegrees(ori[0].toDouble()).toFloat() + declination + 360f) % 360f
                        val prev = heading
                        // تنعيم بسيط عشان السهم مايترعشش
                        heading = if (prev == null) az else prev + Qibla.diff(az.toDouble(), prev.toDouble()).toFloat() * 0.2f
                        flat = abs(Math.toDegrees(ori[1].toDouble())) < 30 && abs(Math.toDegrees(ori[2].toDouble())) < 30
                    }
                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        val (x, y, z) = Triple(e.values[0], e.values[1], e.values[2])
                        field = sqrt(x * x + y * y + z * z)
                    }
                }
            }
        }
        sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)?.let { sm.registerListener(l, it, SensorManager.SENSOR_DELAY_UI) }
        sm?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)?.let { sm.registerListener(l, it, SensorManager.SENSOR_DELAY_UI) }
        onDispose { sm?.unregisterListener(l) }
    }
    SubPage("القبلة", back) {
        val h = heading
        if (sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) == null) {
            HCard { Note("الموبايل ده مافيهوش بوصلة. اتجاه القبلة من ${prefs.cityName}: ${qibla.roundToInt()}° من الشمال.") }
            return@SubPage
        }
        val d = if (h == null) null else Qibla.diff(qibla, h.toDouble())
        val facing = d != null && abs(d) < 5
        Text(
            when { h == null -> "بيجهّز البوصلة…"; facing -> "✓ انت متجه للقبلة"; else -> "لف لحد ما السهم الدهبي يبقى لفوق" },
            Modifier.fillMaxWidth(), textAlign = TextAlign.Center, fontSize = 18.sp, fontWeight = FontWeight.Bold,
            color = if (facing) pal.primary else pal.ink,
        )
        Box(Modifier.fillMaxWidth().aspectRatio(1f).padding(12.dp), contentAlignment = Alignment.Center) {
            Compass(heading = h ?: 0f, qibla = qibla.toFloat(), facing = facing)
        }
        HCard {
            Text("اتجاه القبلة من ${prefs.cityName}: ${qibla.roundToInt()}° من الشمال", fontSize = 15.sp)
            if (!flat) Text("خلّي الموبايل مفرود على كفّك عشان الاتجاه يبقى مظبوط", color = Hayya.Gold, fontSize = 14.sp)
            val interference = field > 0 && (field < 25f || field > 65f)
            if (interference) Text("فيه تداخل مغناطيسي (${field.roundToInt()} µT) — ابعد عن الحديد والسماعات والشاحن", color = Color(0xFFB0563F), fontSize = 14.sp)
            if (accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW || interference) {
                Note("المعايرة: حرّك الموبايل في الهوا على شكل رقم 8 كام مرة، وبعدين ارجع بص على السهم.")
            }
            Note("الاتجاه محسوب من الموقع المحفوظ في الإعدادات، من غير نت.")
        }
    }
}

@Composable
private fun Compass(heading: Float, qibla: Float, facing: Boolean) {
    val pal = LocalPalette.current
    Canvas(Modifier.fillMaxSize()) {
        val r = size.minDimension / 2 * 0.92f
        val c = center
        drawCircle(pal.card, r, c)
        drawCircle(if (facing) pal.primary else Hayya.Gold, r, c, style = Stroke(3.dp.toPx()))
        // القرص كله بيلف عكس اتجاه الموبايل: الشمال والقبلة في مكانهم الحقيقي
        rotate(-heading, c) {
            for (i in 0 until 72) {
                val long = i % 18 == 0
                rotate(i * 5f, c) {
                    drawLine(pal.muted, Offset(c.x, c.y - r + 6.dp.toPx()), Offset(c.x, c.y - r + (if (long) 18 else 10).dp.toPx()), (if (long) 2.5f else 1.2f).dp.toPx())
                }
            }
            // الشمال
            val n = Path().apply {
                moveTo(c.x, c.y - r + 22.dp.toPx()); lineTo(c.x - 8.dp.toPx(), c.y - r + 40.dp.toPx()); lineTo(c.x + 8.dp.toPx(), c.y - r + 40.dp.toPx()); close()
            }
            drawPath(n, Color(0xFFB0563F))
            // سهم القبلة + الكعبة
            rotate(qibla, c) {
                drawLine(Hayya.Gold, c, Offset(c.x, c.y - r * 0.72f), 6.dp.toPx(), StrokeCap.Round)
                val k = 22.dp.toPx()
                drawRect(Color(0xFF1C2420), Offset(c.x - k / 2, c.y - r * 0.72f - k), Size(k, k))
                drawRect(Hayya.Gold, Offset(c.x - k / 2, c.y - r * 0.72f - k * 0.72f), Size(k, k * 0.16f))
            }
        }
        drawCircle(Hayya.Gold, 7.dp.toPx(), c)
        // علامة أعلى الموبايل
        drawLine(pal.primary, Offset(c.x, c.y - r - 2.dp.toPx()), Offset(c.x, c.y - r + 14.dp.toPx()), 4.dp.toPx(), StrokeCap.Round)
    }
}
