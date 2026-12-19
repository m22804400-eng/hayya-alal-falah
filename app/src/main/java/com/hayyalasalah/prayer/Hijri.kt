package com.hayyalasalah.prayer

import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

/** التاريخ الهجري (تقويم أم القرى من النظام، مع تعديل ±يوم يدوي). */
object Hijri {
    val MONTHS = listOf(
        "محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
        "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة",
    )

    data class Day(val day: Int, val month: Int, val year: Int) {
        val monthName get() = MONTHS[month - 1]
        override fun toString() = "$day $monthName $year هـ"
    }

    fun of(date: LocalDate, adjust: Int = 0): Day {
        val h = HijrahDate.from(date.plusDays(adjust.toLong()))
        return Day(h.get(ChronoField.DAY_OF_MONTH), h.get(ChronoField.MONTH_OF_YEAR), h.get(ChronoField.YEAR))
    }

    private val WEEKDAYS = listOf("الاتنين", "التلات", "الأربع", "الخميس", "الجمعة", "السبت", "الأحد")
    private val GMONTHS = listOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")

    fun weekday(date: LocalDate) = WEEKDAYS[date.dayOfWeek.value - 1]
    fun gregorian(date: LocalDate) = "${weekday(date)} ${date.dayOfMonth} ${GMONTHS[date.monthValue - 1]} ${date.year}"
}
