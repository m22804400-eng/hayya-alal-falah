package com.hayyalasalah.lock

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.max
import kotlin.math.sqrt

/**
 * وضع الجيب (تجريبي) — التصميم الجديد اللي المالك وافق عليه (28 نوفمبر 2026):
 * كل واحد بيعلّم التطبيق على صلاته مرة واحدة، والتطبيق بيعدّ القعدات بالحد بتاعه هو.
 *
 * الإشارة: زاوية الفخد عن الوضع الرأسي = زاوية محور الموبايل (الطويل أو العرضي، أيهما أقرب للرأسي) عن اتجاه الجاذبية.
 * مش فارقة الموبايل مقلوب في الجيب ولا الشاشة لجوه ولا لبره، فمفيش معايرة قبل كل صلاة.
 * - قيام وركوع: الفخد رأسي ← زاوية صغيرة.
 * - سجود: الفخد مايل شوية.
 * - جلوس (بين السجدتين والتشهد): الفخد أفقي ← زاوية كبيرة.
 * منطق نقي (من غير أندرويد) عشان يتختبر.
 */
object Pocket {
    /** زاوية الفخد عن الرأسي (بالدرجات) من الجاذبية في محاور الموبايل. */
    fun angleDeg(x: Float, y: Float, z: Float): Float {
        val n = sqrt(x * x + y * y + z * z).coerceAtLeast(0.1f)
        val c = (max(abs(x), abs(y)) / n).coerceIn(0f, 1f)
        return Math.toDegrees(acos(c).toDouble()).toFloat()
    }

    /** عدد القعدات لكل صلاة: الجلسة بين السجدتين في كل ركعة + التشهد (أول وآخر). */
    fun sitsFor(rakaat: Int) = when (rakaat) { 2 -> 3; 3 -> 5; else -> 6 }
}

/** فلتر بيشيل الحركة ويسيب الجاذبية. */
class GravityFilter(private val k: Float = 0.15f) {
    private val g = FloatArray(3)
    private var has = false
    fun push(x: Float, y: Float, z: Float): Float {
        if (!has) { g[0] = x; g[1] = y; g[2] = z; has = true }
        else { g[0] += k * (x - g[0]); g[1] += k * (y - g[1]); g[2] += k * (z - g[2]) }
        return Pocket.angleDeg(g[0], g[1], g[2])
    }
}

/**
 * بيعدّ القعدات بالحد الشخصي [threshold].
 * القعدة بتتحسب لو الزاوية فوق الحد [sitMs] على الأقل (ثانيتين)، واللي بعدها لازم يسبقها قيام أو سجود [leaveMs].
 * فيه هامش [hyst] حوالين الحد عشان الاهتزاز الصغير مايعدّش مرتين.
 */
class PocketCounter(
    val required: Int,
    val threshold: Float,
    private val sitMs: Long = 2_000,
    private val leaveMs: Long = 1_000,
    private val hyst: Float = 4f,
    /** أول جلسة ماتتحسبش غير بعد قيام متواصل المدة دي (الموبايل في الإيد قبل الجيب مايتحسبش). */
    private val firstStandMs: Long = 5_000,
) {
    var count = 0
        private set
    var sitting = false
        private set
    private var sitSince: Long? = null
    private var counted = false
    private var leaveSince: Long? = null
    private var armed = false
    private var stoodOnce = false
    val done get() = count >= required

    /** بيرجع true لو اتحسبت قعدة جديدة. */
    fun onAngle(t: Long, angle: Float): Boolean {
        sitting = if (sitting) angle > threshold - hyst else angle > threshold + hyst
        if (sitting) {
            leaveSince = null
            if (sitSince == null) sitSince = t
            if (armed && !counted && t - sitSince!! >= sitMs) {
                counted = true; armed = false; count++
                return true
            }
        } else {
            sitSince = null; counted = false
            if (leaveSince == null) leaveSince = t
            val need = if (stoodOnce) leaveMs else firstStandMs
            if (t - leaveSince!! >= need) { armed = true; stoodOnce = true }
        }
        return false
    }
}

/** «علّم التطبيق على صلاتك»: ركعتين والموبايل في الجيب ← زاوية القيام والجلوس والحد. */
object PocketTrainer {
    const val NEED_SITS = 3        // الركعتين: جلسة بين السجدتين مرتين + التشهد
    const val MIN_GAP = 20f        // أقل فرق بين القيام والجلوس
    const val MIN_MS = 60_000L     // الركعتين ماينفعش يبقوا أقل من دقيقة
    const val SKIP_START_MS = 6_000L  // بعد «ابدأ»: لسه بيحط الموبايل في جيبه
    const val SKIP_END_MS = 8_000L    // قبل «خلصت»: بيطلّع الموبايل من جيبه

    sealed class Result {
        data class Ok(val stand: Float, val sit: Float, val threshold: Float) : Result()
        data class TooClose(val stand: Float, val sit: Float) : Result()
        data class WrongCount(val counted: Int, val stand: Float, val sit: Float) : Result()
        object TooShort : Result()
    }

    /** [samples] = (الوقت بالمللي، الزاوية بعد الفلتر). */
    fun learn(all: List<Pair<Long, Float>>): Result {
        if (all.isEmpty()) return Result.TooShort
        val from = all.first().first + SKIP_START_MS
        val to = all.last().first - SKIP_END_MS
        val samples = all.filter { it.first in from..to }
        if (samples.size < 20 || samples.last().first - samples.first().first < MIN_MS) return Result.TooShort
        val sorted = samples.map { it.second }.sorted()
        fun pct(p: Double) = sorted[((sorted.size - 1) * p).toInt()]
        val stand = pct(0.20)   // القيام بياخد أغلب الوقت
        val sit = pct(0.90)     // الجلوس حوالي ربع الوقت (التشهد أطول جلسة)
        if (sit - stand < MIN_GAP) return Result.TooClose(stand, sit)
        val thr = (stand + sit) / 2f
        val c = PocketCounter(99, thr)
        samples.forEach { c.onAngle(it.first, it.second) }
        return if (c.count == NEED_SITS) Result.Ok(stand, sit, thr) else Result.WrongCount(c.count, stand, sit)
    }
}
