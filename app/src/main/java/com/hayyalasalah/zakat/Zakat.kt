package com.hayyalasalah.zakat

/**
 * ملحوظة 25 (قرار المالك 10 ديسمبر 2026: على المعمول بيه في دار الإفتاء المصرية).
 * - النصاب = قيمة 85 جرام ذهب عيار 21 (فتاوى 6203 و23878)، والحول سنة هجرية، والمقدار 2.5%.
 * - الديون اللي عليك المستحقة بتتخصم (المال لازم يكون خالي من الدين).
 * - الفلوس اللي ليك عند ناس مابتدخلش: بتتزكّى لما تقبضها عن سنة واحدة (فتوى 23878).
 * - ذهب الزينة الملبوس مالوش زكاة (فتوى 6571: «وهذا هو المعتمد في الفتوى»)؛ ذهب الادخار عليه زكاة.
 * كل المبالغ بالقرش (Long)، والذهب بالملّي جرام.
 */
object Zakat {
    const val NISAB_GRAMS = 85
    const val BASE_KARAT = 21

    data class Input(
        /** سعر جرام عيار 21 بالقرش */
        val gold21Price: Long,
        val cash: Long = 0,
        val bank: Long = 0,
        /** ذهب الادخار بالملّي جرام، وعياره */
        val goldMg: Long = 0,
        val goldKarat: Int = BASE_KARAT,
        val trade: Long = 0,
        val debts: Long = 0,
    )

    data class Result(val goldValue: Long, val total: Long, val nisab: Long, val due: Long) {
        val reached get() = nisab > 0 && total >= nisab
    }

    fun calc(i: Input): Result {
        require(i.goldKarat in listOf(24, 21, 18)) { "العيار 24 أو 21 أو 18" }
        val price = i.gold21Price.coerceAtLeast(0)
        // قيمة ذهب الادخار: الجرام بعيار تاني بيتحسب بنسبة الذهب الخالص فيه لعيار 21
        val goldValue = Math.round(i.goldMg.coerceAtLeast(0) / 1000.0 * price * i.goldKarat / BASE_KARAT)
        val total = (i.cash.coerceAtLeast(0) + i.bank.coerceAtLeast(0) + goldValue + i.trade.coerceAtLeast(0) - i.debts.coerceAtLeast(0)).coerceAtLeast(0)
        val nisab = price * NISAB_GRAMS
        val due = if (nisab > 0 && total >= nisab) Math.round(total * 0.025) else 0L
        return Result(goldValue, total, nisab, due)
    }

    /** "12,345.50" ← قرش */
    fun money(piasters: Long): String {
        val p = kotlin.math.abs(piasters)
        val s = "%,d".format(java.util.Locale.US, p / 100) + (if (p % 100 != 0L) ".%02d".format(java.util.Locale.US, p % 100) else "")
        return if (piasters < 0) "−$s" else s
    }

    /** نص الخانة → قرش (بيقبل الأرقام العربي والفاصلة). null لو فاضي أو غلط. */
    fun parseMoney(t: String): Long? = parseScaled(t, 100)

    /** نص الجرامات → ملّي جرام. */
    fun parseGrams(t: String): Long? = parseScaled(t, 1000)

    private fun parseScaled(t: String, scale: Int): Long? {
        val n = t.trim().map { ch -> if (ch in '٠'..'٩') '0' + (ch - '٠') else ch }.joinToString("")
            .replace("٫", ".").replace(",", "").replace("،", "")
        if (n.isEmpty()) return null
        val d = n.toBigDecimalOrNull() ?: return null
        if (d.signum() < 0) return null
        return d.multiply(java.math.BigDecimal(scale)).setScale(0, java.math.RoundingMode.HALF_UP).toLong()
    }
}
