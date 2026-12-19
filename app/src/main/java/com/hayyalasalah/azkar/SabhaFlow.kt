package com.hayyalasalah.azkar

/**
 * السبحة: الانتقال التلقائي (قرار المالك 29 نوفمبر 2026).
 * مع 33 والذكر من التلاتة الأوائل: سبحان الله 33 ← الحمد لله 33 ← الله أكبر 33 ← تمام المائة مرة واحدة ← تمّت.
 * المصدر: صحيح مسلم 597 (عن أبي هريرة). مع 100 أو «مفتوح» مفيش انتقال.
 */
object SabhaFlow {
    /** تمام المائة — صحيح مسلم 597 */
    const val TAMAM = "لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ"
    const val SEQ_TARGET = 33
    /** عدد الأذكار في التسلسل (سبحان الله، الحمد لله، الله أكبر) */
    const val SEQ_LEN = 3

    const val NORMAL = 0
    const val IN_TAMAM = 1
    const val DONE = 2

    data class State(val phrase: Int, val count: Int, val stage: Int = NORMAL)

    sealed interface Event {
        data class Advanced(val from: Int, val to: Int) : Event
        data object Tamam : Event
        data object Done : Event
    }

    data class Step(val state: State, val event: Event? = null)

    fun inSequence(s: State, target: Int, auto: Boolean) = auto && target == SEQ_TARGET && (s.stage != NORMAL || s.phrase in 0 until SEQ_LEN)

    fun tap(s: State, target: Int, auto: Boolean): Step {
        if (!inSequence(s, target, auto)) {
            val reached = target > 0 && s.count >= target
            return Step(s.copy(count = if (reached) 1 else s.count + 1, stage = NORMAL))
        }
        return when (s.stage) {
            DONE -> Step(State(0, 1))
            IN_TAMAM -> Step(s.copy(count = 1, stage = DONE), Event.Done)
            else -> {
                val c = s.count + 1
                when {
                    c < SEQ_TARGET -> Step(s.copy(count = c))
                    s.phrase < SEQ_LEN - 1 -> Step(State(s.phrase + 1, 0), Event.Advanced(s.phrase, s.phrase + 1))
                    else -> Step(State(s.phrase, 0, IN_TAMAM), Event.Tamam)
                }
            }
        }
    }
}
