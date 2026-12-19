package com.hayyalasalah.lock

/**
 * «قرب» من حساس الإضاءة (لموبايلات حساس القرب فيها افتراضي ومابيوصلش للتطبيقات، زي Honor).
 *
 * أي تغيير كبير مفاجئ في الاتجاهين بيبقى «قرب»:
 * - طلوع لأكتر من [upRatio]× العادي + 5 (جبهتك بتعكس نور الشاشة على الحساس — ده اللي بيحصل في Honor).
 * - نزول لأقل من [ratio] من العادي (راسك بتضلّم الحساس في أوضة منوّرة).
 *
 * «النور العادي» (baseline) بيتحدّث بس والموبايل مكشوف، ولو القرب طوّل أكتر من [resetMs]
 * (نور اتولّع أو اتطفى في الأوضة) بيتعاد حسابه.
 */
class LightDip(
    private val ratio: Float = 1f / 3f,
    private val upRatio: Float = 1.5f,
    val darkBelow: Float = 15f,
    private val resetMs: Long = 20_000,
) {
    var baseline: Float? = null
        private set
    var near = false
        private set
    private var nearSince = 0L

    /** الأوضة ضلمة (الشاشة لازم تنوّر عشان العدّ يشتغل). */
    val dark get() = (baseline ?: Float.MAX_VALUE) < darkBelow

    private fun upThreshold(b: Float) = b * upRatio + 5f

    /** الحد اللي فوقه القراية تتعدّ «قرب» (لشاشة التجربة) */
    val threshold: Float? get() = baseline?.let(::upThreshold)

    fun onLux(timeMs: Long, lux: Float): Boolean {
        val b = baseline
        if (b == null) { baseline = lux; return false }
        val now = (b >= darkBelow && lux < b * ratio) || lux > upThreshold(b)
        if (now) {
            if (!near) nearSince = timeMs
            if (timeMs - nearSince > resetMs) { baseline = lux; near = false; return false }
        } else {
            baseline = b * 0.9f + lux * 0.1f
        }
        near = now
        return near
    }
}
