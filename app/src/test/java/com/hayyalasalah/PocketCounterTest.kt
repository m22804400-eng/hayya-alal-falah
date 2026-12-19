package com.hayyalasalah

import com.hayyalasalah.lock.GravityFilter
import com.hayyalasalah.lock.Pocket
import com.hayyalasalah.lock.PocketCounter
import com.hayyalasalah.lock.PocketTrainer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

/** وضع الجيب الجديد: تعليم شخصي مرة واحدة، والعدّ بالحد بتاع كل واحد. */
class PocketCounterTest {
    private var t = 0L
    private val rec = ArrayList<Pair<Long, Float>>()

    /**
     * الفخد مايل [deg] عن الرأسي لمدة [ms]. [flip]: الموبايل مقلوب في الجيب، [sideways]: نايم بالعرض.
     * [personal]: زاوية زيادة لكل شخص (جيب أوسع، أو فخد مش رأسي تمامًا وهو واقف).
     */
    private fun hold(deg: Double, ms: Long, flip: Boolean = false, sideways: Boolean = false, f: GravityFilter, sink: (Long, Float) -> Unit) {
        val a = Math.toRadians(deg)
        val end = t + ms
        while (t < end) {
            val along = (9.81 * cos(a)).toFloat() * if (flip) -1 else 1
            val across = (9.81 * sin(a)).toFloat()
            val ang = if (sideways) f.push(along, 0f, across) else f.push(0f, along, -across)
            sink(t, ang)
            t += 50
        }
    }

    private fun prayer(rakaat: Int, standDeg: Double, sitDeg: Double, sujudDeg: Double = 35.0, flip: Boolean = false, sideways: Boolean = false, sink: (Long, Float) -> Unit) {
        val f = GravityFilter()
        fun h(d: Double, ms: Long) = hold(d, ms, flip, sideways, f, sink)
        for (r in 1..rakaat) {
            h(standDeg, 20_000)          // قيام
            h(standDeg + 8, 4_000)       // ركوع (الفخد لسه شبه رأسي)
            h(standDeg, 2_000)
            h(sujudDeg, 4_000)           // سجود
            h(sitDeg, 3_000)             // جلسة بين السجدتين
            h(sujudDeg, 4_000)           // سجود
            val tashahhud = r == 2 || r == rakaat
            if (tashahhud) h(sitDeg, if (r == rakaat) 25_000 else 12_000)
        }
    }

    @Test fun angleIgnoresHowThePhoneSitsInThePocket() {
        assertEquals(0f, Pocket.angleDeg(0f, 9.81f, 0f), 0.5f)
        assertEquals(0f, Pocket.angleDeg(0f, -9.81f, 0f), 0.5f)   // مقلوب
        assertEquals(0f, Pocket.angleDeg(9.81f, 0f, 0f), 0.5f)    // بالعرض
        assertEquals(90f, Pocket.angleDeg(0f, 0f, 9.81f), 0.5f)   // نايم (الفخد أفقي)
    }

    @Test fun learnsEachPersonsOwnAngles() {
        // شخص أول: قيام 10°، جلوس 80°
        prayer(2, 10.0, 80.0) { a, b -> rec += a to b }
        val r1 = PocketTrainer.learn(rec)
        assertTrue(r1 is PocketTrainer.Result.Ok)
        val ok1 = r1 as PocketTrainer.Result.Ok
        assertEquals(45f, ok1.threshold, 6f)

        // شخص تاني بجيب واسع: قيام 25°، جلوس 62°، والموبايل مقلوب
        rec.clear(); t = 0
        prayer(2, 25.0, 62.0, flip = true) { a, b -> rec += a to b }
        val r2 = PocketTrainer.learn(rec) as PocketTrainer.Result.Ok
        assertEquals(43.5f, r2.threshold, 6f)
        assertTrue(r2.threshold != ok1.threshold)
    }

    @Test fun countsWithThePersonalThreshold() {
        prayer(2, 25.0, 62.0, sideways = true) { a, b -> rec += a to b }
        val thr = (PocketTrainer.learn(rec) as PocketTrainer.Result.Ok).threshold
        for ((rakaat, need) in listOf(2 to 3, 3 to 5, 4 to 6)) {
            val c = PocketCounter(Pocket.sitsFor(rakaat), thr)
            t = 0
            prayer(rakaat, 25.0, 62.0, sideways = true) { a, b -> c.onAngle(a, b) }
            assertEquals("$rakaat ركعات", need, c.count)
            assertTrue(c.done)
        }
    }

    @Test fun refusesPocketWhereStandAndSitLookTheSame() {
        prayer(2, 30.0, 42.0, sujudDeg = 36.0) { a, b -> rec += a to b }
        assertTrue(PocketTrainer.learn(rec) is PocketTrainer.Result.TooClose)
    }

    @Test fun refusesWhenTheCountIsWrong() {
        // صلّى 3 ركعات بدل ركعتين في التعليم ← 5 جلسات مش 3
        prayer(3, 10.0, 80.0) { a, b -> rec += a to b }
        val r = PocketTrainer.learn(rec)
        assertTrue(r is PocketTrainer.Result.WrongCount)
        assertEquals(5, (r as PocketTrainer.Result.WrongCount).counted)
    }

    @Test fun tooShortIsRefused() {
        val f = GravityFilter()
        hold(10.0, 20_000, f = f) { a, b -> rec += a to b }
        assertTrue(PocketTrainer.learn(rec) is PocketTrainer.Result.TooShort)
    }

    @Test fun phoneInTheHandIsNotASit() {
        // التعليم: ماسك الموبايل 4 ثواني بعد «ابدأ» و5 ثواني قبل «خلصت» (مايل 55°)
        val f0 = GravityFilter()
        hold(55.0, 4_000, f = f0) { a, b -> rec += a to b }
        prayer(2, 10.0, 80.0) { a, b -> rec += a to b }
        hold(55.0, 5_000, f = f0) { a, b -> rec += a to b }
        assertTrue(PocketTrainer.learn(rec) is PocketTrainer.Result.Ok)

        // القفل: ماسك الموبايل 4 ثواني قبل ما يحطه في الجيب ← مايتحسبش جلسة
        val c = PocketCounter(3, 45f)
        val f = GravityFilter()
        t = 0
        hold(60.0, 4_000, f = f) { a, b -> c.onAngle(a, b) }
        hold(10.0, 3_000, f = f) { a, b -> c.onAngle(a, b) }   // أقل من 5 ثواني قيام
        hold(80.0, 3_000, f = f) { a, b -> c.onAngle(a, b) }   // لسه مش متحسبة
        assertEquals(0, c.count)
        hold(10.0, 6_000, f = f) { a, b -> c.onAngle(a, b) }   // وقف 5 ثواني ← اتجهّز
        hold(80.0, 3_000, f = f) { a, b -> c.onAngle(a, b) }
        assertEquals(1, c.count)
    }

    @Test fun quickBendIsNotASit() {
        val c = PocketCounter(3, 45f)
        val f = GravityFilter()
        hold(10.0, 4_000, f = f) { a, b -> c.onAngle(a, b) }
        hold(85.0, 1_200, f = f) { a, b -> c.onAngle(a, b) }   // أقل من ثانيتين
        hold(10.0, 3_000, f = f) { a, b -> c.onAngle(a, b) }
        assertEquals(0, c.count)
    }
}
