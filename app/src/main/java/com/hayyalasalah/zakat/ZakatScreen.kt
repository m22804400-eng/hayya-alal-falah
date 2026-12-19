package com.hayyalasalah.zakat

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hayyalasalah.data.Prefs
import com.hayyalasalah.prayer.Hijri
import com.hayyalasalah.remind.Reminder
import com.hayyalasalah.remind.Reminders
import com.hayyalasalah.ui.Chips
import com.hayyalasalah.ui.HCard
import com.hayyalasalah.ui.LocalPalette
import com.hayyalasalah.ui.Note
import com.hayyalasalah.ui.SubPage
import com.hayyalasalah.ui.ToggleRow
import java.time.LocalDate

/** ملحوظة 25: حاسبة زكاة المال (دار الإفتاء المصرية). من غير إنترنت، واللي بيتكتب بيفضل على الموبايل بس. */
@Composable
fun ZakatScreen(prefs: Prefs, back: () -> Unit) {
    val c = LocalContext.current
    BackHandler(onBack = back)
    val store = remember { c.getSharedPreferences("zakat", Context.MODE_PRIVATE) }
    fun field(key: String) = mutableStateOf(store.getString(key, "") ?: "")
    val price = remember { field("price21") }
    val cash = remember { field("cash") }
    val bank = remember { field("bank") }
    val gold = remember { field("gold_g") }
    var karat by remember { mutableIntStateOf(store.getInt("gold_k", Zakat.BASE_KARAT)) }
    val trade = remember { field("trade") }
    val debts = remember { field("debts") }
    fun save(key: String, s: MutableState<String>, v: String) { s.value = v; store.edit().putString(key, v).apply() }

    val r = Zakat.calc(
        Zakat.Input(
            gold21Price = Zakat.parseMoney(price.value) ?: 0,
            cash = Zakat.parseMoney(cash.value) ?: 0, bank = Zakat.parseMoney(bank.value) ?: 0,
            goldMg = Zakat.parseGrams(gold.value) ?: 0, goldKarat = karat,
            trade = Zakat.parseMoney(trade.value) ?: 0, debts = Zakat.parseMoney(debts.value) ?: 0,
        ),
    )
    val pal = LocalPalette.current

    SubPage("حاسبة الزكاة", back) {
        HCard {
            Text("سعر جرام الذهب عيار 21 النهارده", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            MoneyField(price.value, "بالجنيه") { save("price21", price, it) }
            Note("اكتبه من الصاغة أو الأخبار — الحاسبة من غير إنترنت. دار الإفتاء بتحسب النصاب على عيار 21.")
        }
        HCard {
            Text("فلوسك اللي عدّى عليها سنة هجرية", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Label("كاش معاك"); MoneyField(cash.value, "بالجنيه") { save("cash", cash, it) }
            Label("في البنك والمحافظ"); MoneyField(bank.value, "بالجنيه") { save("bank", bank, it) }
            Label("ذهب للادخار (سبايك وجنيهات دهب) بالجرام"); MoneyField(gold.value, "بالجرام") { save("gold_g", gold, it) }
            Chips(listOf(24, 21, 18), karat, { "عيار $it" }) { karat = it; store.edit().putInt("gold_k", it).apply() }
            Label("بضاعة للتجارة (بسعر البيع النهارده)"); MoneyField(trade.value, "بالجنيه") { save("trade", trade, it) }
            Label("− ديون عليك مستحقة"); MoneyField(debts.value, "بالجنيه") { save("debts", debts, it) }
        }
        val ok = r.nisab > 0
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(if (r.reached) pal.primary else pal.soft).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val ink = if (r.reached) androidx.compose.ui.graphics.Color.White else pal.ink
            if (!ok) Text("اكتب سعر جرام عيار 21 الأول عشان نحسب النصاب", color = ink, fontSize = 15.sp)
            else {
                ResultRow("المجموع", Zakat.money(r.total) + " ج", ink)
                ResultRow("النصاب (85 جرام × سعر عيار 21)", Zakat.money(r.nisab) + " ج", ink)
                if (r.reached) {
                    Spacer(Modifier.height(4.dp))
                    ResultRow("زكاتك (2.5%)", Zakat.money(r.due) + " ج", ink, big = true)
                } else Text("مالك لسه ما وصلش النصاب، فمفيش عليه زكاة دلوقتي.", color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        HCard {
            Note("• الفلوس اللي ليك عند ناس ما بتدخلش هنا: لما ترجعلك زكّيها عن سنة واحدة.")
            Note("• ذهب الزينة اللي بيتلبس مالوش زكاة، وكمان البيت والعربية وحاجات الاستعمال.")
            Note("• الحساب ده للتسهيل على المعمول بيه في دار الإفتاء المصرية. لو حالتك فيها تفاصيل اسأل دار الإفتاء (107).")
        }
        ReminderCard(prefs)
    }
}

@Composable
private fun ReminderCard(prefs: Prefs) {
    val c = LocalContext.current
    var on by remember { mutableStateOf(prefs.reminderOn(Reminder.ZAKAT)) }
    HCard {
        ToggleRow("فكّرني بالزكاة كل سنة هجرية", on, prefs.zakatDay?.let { (d, m) -> "يوم $d ${Hijri.MONTHS[m - 1]} كل سنة، الساعة 10 الصبح" } ?: "من النهارده") { v ->
            if (v) {
                val h = Hijri.of(LocalDate.now(), prefs.hijriAdjust)
                prefs.zakatDay = h.day to h.month
            }
            prefs.setReminder(Reminder.ZAKAT, v); on = v
            Reminders.reschedule(c)
            if (v && android.os.Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                (c as? ComponentActivity)?.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2)
        }
        if (on) Note("لو عاوز تغيّر اليوم: اقفله وافتحه تاني في اليوم اللي يناسبك.")
    }
}

@Composable
private fun Label(t: String) = Text(t, fontSize = 13.sp, color = LocalPalette.current.muted, modifier = Modifier.padding(top = 6.dp))

@Composable
private fun MoneyField(v: String, hint: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        v, { s -> onChange(s.filter { it.isDigit() || it in ".,٫،" }) }, Modifier.fillMaxWidth(), singleLine = true,
        placeholder = { Text(hint) }, shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}

@Composable
private fun ResultRow(k: String, v: String, ink: androidx.compose.ui.graphics.Color, big: Boolean = false) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(k, Modifier.weight(1f), color = ink, fontSize = if (big) 18.sp else 14.sp, fontWeight = if (big) FontWeight.Bold else FontWeight.Normal)
        Text(v, color = ink, fontSize = if (big) 24.sp else 15.sp, fontWeight = FontWeight.Bold)
    }
}
