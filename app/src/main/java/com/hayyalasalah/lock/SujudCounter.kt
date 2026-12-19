package com.hayyalasalah.lock

/**
 * عدّ السجدات من حساس القرب، ومن حساس الحركة عشان الموبايل يكون ثابت على الأرض.
 *
 * السجدة = القرب يفضل [minNearMs] على الأقل وبعدين يبعد.
 * بين نهاية سجدة وبداية اللي بعدها [minGapMs] على الأقل (الجلسة بين السجدتين).
 * لو الموبايل اتحرك أثناء القرب، السجدة دي مابتتحسبش (حماية من إيد قدام الحساس).
 *
 * منطق نقي (من غير أندرويد) عشان يتختبر.
 */
class SujudCounter(
    val required: Int,
    private val minNearMs: Long = 1_500,
    private val minGapMs: Long = 2_000,
    /** قرب أطول من كده مش سجدة (موبايل متغطّي، أو النور في الأوضة اتغيّر) */
    private val maxNearMs: Long = 15_000,
) {
    var count = 0
        private set
    private var nearSince: Long? = null
    private var spoiled = false
    private var lastEnd: Long? = null

    /** الموبايل كان بيتحرك آخر مرة؟ (للعرض: «ثبّت الموبايل على الأرض») */
    var moving = false
        private set

    val done get() = count >= required

    /** [near] = حساس القرب حاسس بحاجة، [stable] = الموبايل مفرود وثابت. بيرجع true لو اتحسبت سجدة جديدة. */
    fun onSample(timeMs: Long, near: Boolean, stable: Boolean): Boolean {
        moving = !stable
        if (near) {
            if (nearSince == null) {
                val gapOk = lastEnd?.let { timeMs - it >= minGapMs } ?: true
                nearSince = timeMs
                spoiled = !gapOk || !stable
            } else if (!stable) {
                spoiled = true
            }
            return false
        }
        val start = nearSince ?: return false
        nearSince = null
        val ok = !spoiled && timeMs - start >= minNearMs && timeMs - start <= maxNearMs
        spoiled = false
        if (ok) {
            count++
            lastEnd = timeMs
        }
        return ok
    }

    companion object {
        /** الفتح: العدد خلص وأقل وقت للصلاة عدّى من بداية القفل. */
        fun canUnlock(counter: SujudCounter, lockStartMs: Long, minMinutes: Int, nowMs: Long): Boolean =
            counter.done && nowMs - lockStartMs >= minMinutes * 60_000L
    }
}
