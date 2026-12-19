package com.hayyalasalah.prayer

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.tan

/** الصلوات الخمس + الشروق (للعرض بس، مالوش أذان ولا قفل). */
enum class Prayer(val label: String, val sujud: Int, val minMinutes: Int) {
    FAJR("الفجر", 4, 3),
    SUNRISE("الشروق", 0, 0),
    DHUHR("الظهر", 8, 5),
    ASR("العصر", 8, 5),
    MAGHRIB("المغرب", 6, 4),
    ISHA("العشاء", 8, 5);

    val isPrayer get() = this != SUNRISE

    companion object {
        val FIVE = listOf(FAJR, DHUHR, ASR, MAGHRIB, ISHA)
    }
}

/**
 * حساب المواعيد من غير نت — طريقة الهيئة المصرية العامة للمساحة:
 * الفجر 19.5°، العشاء 17.5°، العصر على المذهب الشافعي (ظل المثل).
 * الحساب الفلكي المعروف (praytimes)، بدورة تصحيح واحدة لموقع الشمس وقت كل صلاة.
 */
object PrayerTimes {
    const val FAJR_ANGLE = 19.5
    const val ISHA_ANGLE = 17.5
    private const val SUN_ANGLE = 0.833

    /**
     * الافتراضي = الهيئة المصرية (19.5° / 17.5° / شافعي) زي ما هو.
     * الطرق التانية بتغيّر الزوايا بس في نفس المعادلة؛ [ishaMinutes] = العشاء بعد المغرب بدقايق ثابتة (أم القرى وقطر).
     */
    fun forDate(
        date: LocalDate, lat: Double, lng: Double, zone: ZoneId,
        fajrAngle: Double = FAJR_ANGLE, ishaAngle: Double = ISHA_ANGLE, ishaMinutes: Int? = null, asrFactor: Double = 1.0,
    ): Map<Prayer, ZonedDateTime> {
        val tz = zone.rules.getOffset(date.atTime(12, 0)).totalSeconds / 3600.0
        val jd = julian(date.year, date.monthValue, date.dayOfMonth) - lng / (15 * 24.0)

        // تقدير أولي بالساعات، وبعدين تصحيح بموقع الشمس في الوقت ده
        var t = doubleArrayOf(5.0, 6.0, 12.0, 13.0, 18.0, 18.0)
        repeat(2) {
            val p = DoubleArray(6) { t[it] / 24.0 }
            t = doubleArrayOf(
                sunAngleTime(jd, p[0], fajrAngle, lat, ccw = true),
                sunAngleTime(jd, p[1], SUN_ANGLE, lat, ccw = true),
                midDay(jd, p[2]),
                asrTime(jd, p[3], asrFactor, lat),
                sunAngleTime(jd, p[4], SUN_ANGLE, lat, ccw = false),
                sunAngleTime(jd, p[5], ishaAngle, lat, ccw = false),
            )
        }
        if (ishaMinutes != null) t[5] = t[4] + ishaMinutes / 60.0
        val adjusted = t.map { it + tz - lng / 15.0 }
        return Prayer.entries.mapIndexed { i, pr -> pr to toZoned(date, adjusted[i], zone) }.toMap()
    }

    private fun toZoned(date: LocalDate, hours: Double, zone: ZoneId): ZonedDateTime {
        // تقريب لأقرب دقيقة
        val minutes = (fixHour(hours) * 60).roundToLong()
        return LocalDateTime.of(date, LocalTime.MIDNIGHT).plusMinutes(minutes).atZone(zone)
    }

    // ---------- رياضيات الشمس ----------
    private fun dsin(d: Double) = sin(Math.toRadians(d))
    private fun dcos(d: Double) = cos(Math.toRadians(d))
    private fun dtan(d: Double) = tan(Math.toRadians(d))
    private fun darcsin(x: Double) = Math.toDegrees(asin(x))
    private fun darccos(x: Double) = Math.toDegrees(acos(x.coerceIn(-1.0, 1.0)))
    private fun darctan2(y: Double, x: Double) = Math.toDegrees(atan2(y, x))
    private fun darccot(x: Double) = Math.toDegrees(atan(1 / x))
    private fun fix(a: Double, b: Double): Double { val r = a - b * floor(a / b); return if (r < 0) r + b else r }
    private fun fixAngle(a: Double) = fix(a, 360.0)
    private fun fixHour(a: Double) = fix(a, 24.0)

    fun julian(y0: Int, m0: Int, d: Int): Double {
        var y = y0; var m = m0
        if (m <= 2) { y -= 1; m += 12 }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + d + b - 1524.5
    }

    private data class Sun(val declination: Double, val equation: Double)

    private fun sunPosition(jd: Double): Sun {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * dsin(g) + 0.020 * dsin(2 * g))
        val e = 23.439 - 0.00000036 * d
        val ra = darctan2(dcos(e) * dsin(l), dcos(l)) / 15.0
        val eqt = q / 15.0 - fixHour(ra)
        val decl = darcsin(dsin(e) * dsin(l))
        return Sun(decl, eqt)
    }

    private fun midDay(jd: Double, portion: Double): Double {
        val eqt = sunPosition(jd + portion).equation
        return fixHour(12 - eqt)
    }

    private fun sunAngleTime(jd: Double, portion: Double, angle: Double, lat: Double, ccw: Boolean): Double {
        val decl = sunPosition(jd + portion).declination
        val noon = midDay(jd, portion)
        val t = darccos((-dsin(angle) - dsin(decl) * dsin(lat)) / (dcos(decl) * dcos(lat))) / 15.0
        return noon + if (ccw) -t else t
    }

    private fun asrTime(jd: Double, portion: Double, factor: Double, lat: Double): Double {
        val decl = sunPosition(jd + portion).declination
        val angle = -darccot(factor + dtan(abs(lat - decl)))
        return sunAngleTime(jd, portion, angle, lat, ccw = false)
    }
}

/** طرق الحساب. المصرية هي الافتراضي ومحدش بيغيّرها غير المستخدم. */
enum class Method(val label: String, val detail: String, val fajr: Double, val isha: Double, val ishaMinutes: Int? = null) {
    EGYPT("الهيئة المصرية العامة للمساحة", "الفجر 19.5° — العشاء 17.5°", 19.5, 17.5),
    MWL("رابطة العالم الإسلامي", "الفجر 18° — العشاء 17°", 18.0, 17.0),
    UMM_AL_QURA("أم القرى (مكة)", "الفجر 18.5° — العشاء بعد المغرب بـ 90 دقيقة", 18.5, 0.0, 90),
    KARACHI("جامعة العلوم الإسلامية بكراتشي", "الفجر 18° — العشاء 18°", 18.0, 18.0),
    ISNA("أمريكا الشمالية (ISNA)", "الفجر 15° — العشاء 15°", 15.0, 15.0),
    DUBAI("دبي", "الفجر 18.2° — العشاء 18.2°", 18.2, 18.2),
    KUWAIT("الكويت", "الفجر 18° — العشاء 17.5°", 18.0, 17.5),
    QATAR("قطر", "الفجر 18° — العشاء بعد المغرب بـ 90 دقيقة", 18.0, 0.0, 90),
}
