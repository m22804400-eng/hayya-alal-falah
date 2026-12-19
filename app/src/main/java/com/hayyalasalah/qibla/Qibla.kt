package com.hayyalasalah.qibla

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** اتجاه القبلة (الزاوية من الشمال الحقيقي، مع عقارب الساعة) بحساب الدائرة العظمى. */
object Qibla {
    const val KAABA_LAT = 21.422487
    const val KAABA_LNG = 39.826206

    fun bearing(lat: Double, lng: Double): Double {
        val p1 = Math.toRadians(lat)
        val p2 = Math.toRadians(KAABA_LAT)
        val dl = Math.toRadians(KAABA_LNG - lng)
        val b = Math.toDegrees(atan2(sin(dl), cos(p1) * tan(p2) - sin(p1) * cos(dl)))
        return (b + 360) % 360
    }

    /** الفرق بين اتجاه الموبايل والقبلة من -180 لـ 180 */
    fun diff(qibla: Double, heading: Double): Double {
        var d = (qibla - heading) % 360
        if (d > 180) d -= 360
        if (d < -180) d += 360
        return d
    }
}
