package com.hayyalasalah.azkar

import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hayyalasalah.data.Prefs
import com.hayyalasalah.prayer.Prayer
import com.hayyalasalah.quran.QuranData
import com.hayyalasalah.quran.arDigits
import com.hayyalasalah.quran.rememberQuran
import com.hayyalasalah.ui.*
import java.time.LocalDate
import java.time.ZonedDateTime

/** أنهي جلسة تتفتح: am / pm / ap / sl / wk / du / fav */
object AzkarOpen {
    /** الجلسة اللي تتفتح لوحدها: المساء من العصر لحد الفجر، وغير كده الصباح. */
    fun isEvening(prefs: Prefs, now: ZonedDateTime = ZonedDateTime.now()): Boolean {
        val t = prefs.times(now.toLocalDate(), now.zone)
        return !now.isBefore(t.getValue(Prayer.ASR)) || now.isBefore(t.getValue(Prayer.FAJR))
    }

    fun auto(prefs: Prefs) = if (isEvening(prefs)) "pm" else "am"
}

private data class AzTab(val key: String, val label: String)

private val TABS = listOf(
    AzTab("am", "الصباح"), AzTab("pm", "المساء"), AzTab("ap", "بعد الصلاة"),
    AzTab("sl", "النوم"), AzTab("wk", "الاستيقاظ"), AzTab("du", "أدعية"), AzTab("fav", "المفضلة"),
)

@Composable
fun AzkarScreen(prefs: Prefs, start: String, prayer: Prayer?, back: () -> Unit) {
    val c = LocalContext.current
    val pal = LocalPalette.current
    val store = remember { AzkarStore(c) }
    BackHandler(onBack = back)
    var tab by remember { mutableStateOf(start) }
    var r by remember { mutableIntStateOf(0) }
    val today = LocalDate.now()
    val afterPrayer = prayer ?: currentPrayer(prefs, ZonedDateTime.now()) ?: Prayer.FAJR
    val session = when (tab) {
        "am" -> AzkarStore.MORNING; "pm" -> AzkarStore.EVENING; "ap" -> AzkarStore.after(afterPrayer.name)
        "sl" -> AzkarStore.SLEEP; "wk" -> AzkarStore.WAKE; "du" -> AzkarStore.DUA; else -> "fav"
    }
    val evening = tab == "pm" || (tab == "fav" && AzkarOpen.isEvening(prefs))
    val items = remember(tab, r) {
        when (tab) {
            "am" -> AzkarStore.meFor(false); "pm" -> AzkarStore.meFor(true); "ap" -> Azkar.of(Cat.AFTER_PRAYER)
            "sl" -> Azkar.of(Cat.SLEEP); "wk" -> Azkar.of(Cat.WAKE); "du" -> Azkar.of(Cat.DUA)
            else -> store.favorites().mapNotNull { Azkar.byId(it) }
        }
    }
    val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }

    SubPage("الأذكار", back) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TABS.forEach { t ->
                val on = t.key == tab
                Text(
                    t.label,
                    Modifier.clip(RoundedCornerShape(20.dp)).background(if (on) pal.primary else pal.soft).clickable { tab = t.key }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    color = if (on) Color.White else pal.ink, fontSize = 14.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
        val rr = r
        HCard(padding = 12.dp) {
            val title = when (tab) {
                "am" -> "أذكار الصباح"; "pm" -> "أذكار المساء"; "ap" -> "أذكار بعد صلاة ${afterPrayer.label}"
                "sl" -> Cat.SLEEP.label; "wk" -> Cat.WAKE.label; "du" -> Cat.DUA.label; else -> "المفضلة"
            }
            Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            if (items.isEmpty()) Note("مفيش مفضلة لسه. دوس ☆ على أي ذكر عشان يتضاف هنا.")
            else {
                val done = store.done(today, session, items)
                Text("خلّصت $done من ${items.size}" + if (done == items.size) " — تقبّل الله" else "", color = pal.primary, fontSize = 14.sp)
                Note("دوس على الذكر عشان تعدّ، ودوسة طويلة تصفّره.")
                if (done > 0) Text("ابدأ من الأول", Modifier.clickable { store.resetSession(today, session, items); r++ }.padding(vertical = 2.dp), color = pal.muted, fontSize = 12.sp)
            }
            if (rr < 0) Text("")
        }
        val fav = remember(r) { store.favorites() }
        items.forEach { z ->
            ZikrCard(z, evening, store.count(today, session, z.id), z.id in fav,
                onTap = {
                    val n = store.count(today, session, z.id)
                    if (n < z.count) {
                        store.setCount(today, session, z.id, n + 1)
                        vibrate(c, if (n + 1 == z.count) 70 else 20)
                        r++
                    }
                },
                onReset = { store.setCount(today, session, z.id, 0); r++ },
                onStar = { store.toggleFav(z.id); r++ },
            )
        }
        HCard(padding = 12.dp) {
            Text("المصدر", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Note("كتاب «حصن المسلم من أذكار الكتاب والسنة» للشيخ سعيد بن علي بن وهف القحطاني، بنفس التخريج المكتوب فيه، والأرقام بترقيم الكتب المشهور. الآيات من نص المصحف (مشروع تنزيل). اللي جنبه علامة «مختلف في درجته» حسّنه بعض العلماء وضعّفه غيرهم، والدرجة مكتوبة تحته.")
        }
        Spacer(Modifier.height(40.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ZikrCard(z: Zikr, evening: Boolean, n: Int, fav: Boolean, onTap: () -> Unit, onReset: () -> Unit, onStar: () -> Unit) {
    val pal = LocalPalette.current
    val done = n >= z.count
    val body = TextStyle(fontFamily = AmiriQuran, fontSize = 21.sp, lineHeight = 40.sp, color = pal.ink, textAlign = TextAlign.Justify)
    HCard(Modifier.combinedClickable(onClick = onTap, onLongClick = onReset), padding = 14.dp) {
        Column(Modifier.alpha(if (done) 0.55f else 1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (z.note != null) Text(z.note, Modifier.weight(1f), fontSize = 12.sp, color = pal.muted) else Spacer(Modifier.weight(1f))
                Text(if (fav) "★" else "☆", Modifier.clip(CircleShape).clickable(onClick = onStar).padding(6.dp), fontSize = 20.sp, color = Hayya.Gold)
            }
            if (z.before != null) Text(z.before, Modifier.fillMaxWidth(), style = body.copy(fontSize = 17.sp, textAlign = TextAlign.Center))
            if (z.quran.isNotEmpty()) QuranText(z.quran, body)
            val text = if (evening) z.evening ?: z.text else z.text
            if (text.isNotEmpty()) Text(text, Modifier.fillMaxWidth().padding(top = 2.dp), style = body)
            if (z.virtue != null) Text("الفضل: ${z.virtue}", Modifier.padding(top = 6.dp), fontSize = 13.sp, color = pal.primary, lineHeight = 20.sp)
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${z.source}", fontSize = 12.sp, color = pal.muted)
                    Text(
                        (if (z.disputed) "مختلف في درجته — " else "") + z.grade, fontSize = 12.sp,
                        color = if (z.disputed) Color(0xFFB07A1E) else pal.muted, fontWeight = if (z.disputed) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
                Box(
                    Modifier.size(52.dp).clip(CircleShape).background(if (done) pal.primary else pal.soft).border(1.5.dp, Hayya.Gold, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (done) "✓" else if (z.count == 1) "${n}/1" else "$n/${z.count}", color = if (done) Color.White else pal.ink, fontSize = if (done) 20.sp else 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** آيات من نص المصحف نفسه (تنزيل)، بأرقام الآيات المشرقية زي المصحف. */
@Composable
private fun QuranText(refs: List<QRef>, style: TextStyle) {
    val q = rememberQuran()
    if (q == null) { Note("بيفتح المصحف..."); return }
    refs.forEach { ref ->
        val first = q.global(ref.sura, ref.from)
        val b = q.splitBismillah(first).first
        if (b != null) Text(b, Modifier.fillMaxWidth(), style = style.copy(textAlign = TextAlign.Center))
        val s = buildAnnotatedString {
            append("﴿ ")
            for (a in ref.from..ref.to) {
                val g = q.global(ref.sura, a)
                append(q.splitBismillah(g).second)
                withStyle(SpanStyle(color = Hayya.Gold)) { append(" ۝" + arDigits(a)) }
                append(" ")
            }
            append("﴾")
        }
        Text(s, Modifier.fillMaxWidth(), style = style)
        Text("${q.suras[ref.sura - 1].name}: ${if (ref.from == ref.to) "${ref.from}" else "${ref.from}–${ref.to}"}", fontSize = 11.sp, color = LocalPalette.current.muted)
    }
}

fun vibrate(c: android.content.Context, ms: Long) {
    val v = c.getSystemService(Vibrator::class.java) ?: return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) v.vibrate(VibrationEffect.createOneShot(ms, if (ms > 40) 120 else 50)) else @Suppress("DEPRECATION") v.vibrate(ms)
}

// ===================== السبحة =====================

private val PHRASES = listOf(
    "سُبْحَانَ اللَّهِ", "الْحَمْدُ لِلَّهِ", "اللَّهُ أَكْبَرُ", "لَا إِلَهَ إِلَّا اللَّهُ", "أَسْتَغْفِرُ اللَّهَ", "",
)

@Composable
fun SabhaScreen(back: () -> Unit) {
    val c = LocalContext.current
    val pal = LocalPalette.current
    val store = remember { AzkarStore(c) }
    BackHandler(onBack = back)
    val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    var count by remember { mutableIntStateOf(store.sabhaCount) }
    var target by remember { mutableIntStateOf(store.sabhaTarget) }
    var phrase by remember { mutableIntStateOf(store.sabhaPhrase) }
    var vib by remember { mutableStateOf(store.sabhaVibrate) }
    var auto by remember { mutableStateOf(store.sabhaAuto) }
    var stage by remember { mutableIntStateOf(store.sabhaStage) }
    var msg by remember { mutableStateOf<String?>(null) }
    var today by remember { mutableIntStateOf(store.sabhaToday(LocalDate.now())) }
    val seq = SabhaFlow.inSequence(SabhaFlow.State(phrase, count, stage), target, auto)
    val reached = if (seq) stage == SabhaFlow.DONE else target > 0 && count >= target
    fun resetStage() { stage = SabhaFlow.NORMAL; store.sabhaStage = 0; msg = null }
    SubPage("السبحة", back) {
        HCard(padding = 12.dp) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PHRASES.forEachIndexed { i, p ->
                    val on = i == phrase
                    Text(
                        p.ifEmpty { "من غير ذكر" },
                        Modifier.clip(RoundedCornerShape(20.dp)).background(if (on) pal.primary else pal.soft)
                            .clickable { phrase = i; store.sabhaPhrase = i; resetStage() }.padding(horizontal = 14.dp, vertical = 8.dp),
                        color = if (on) Color.White else pal.ink, fontSize = 15.sp, fontFamily = if (p.isEmpty()) null else AmiriQuran,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Chips(listOf(33, 100, 0), target, { if (it == 0) "مفتوح" else "$it" }) { target = it; store.sabhaTarget = it; resetStage() }
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(250.dp).clip(CircleShape)
                    .background(if (reached) pal.primary else pal.card)
                    .border(3.dp, Hayya.Gold, CircleShape)
                    .clickable {
                        // بعد ما العدد يكمل، الضغطة الجاية بتبدأ دورة جديدة؛ ومع 33 والانتقال التلقائي بينقل للي بعده
                        val st = SabhaFlow.tap(SabhaFlow.State(phrase, count, stage), target, auto)
                        phrase = st.state.phrase; count = st.state.count; stage = st.state.stage
                        store.sabhaPhrase = phrase; store.sabhaCount = count; store.sabhaStage = stage
                        store.addSabhaToday(LocalDate.now()); today++
                        msg = when (val e = st.event) {
                            is SabhaFlow.Event.Advanced -> "✓ ${PHRASES[e.from]} — دلوقتي: ${PHRASES[e.to]}"
                            SabhaFlow.Event.Tamam -> "✓ ${PHRASES[2]} — وتمام المائة مرة واحدة"
                            SabhaFlow.Event.Done -> "تمّت ✓ — تقبّل الله"
                            null -> if (stage == SabhaFlow.NORMAL && count > 3) null else msg
                        }
                        if (vib) vibrate(c, when {
                            st.event != null -> 250
                            target > 0 && count == target -> 90
                            else -> 15
                        })
                    },
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (seq && stage != SabhaFlow.NORMAL) {
                        // تمام المائة (صحيح مسلم 597)
                        Text(SabhaFlow.TAMAM, Modifier.padding(horizontal = 22.dp), fontFamily = AmiriQuran, fontSize = 17.sp, lineHeight = 30.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = if (reached) Color.White else pal.ink)
                        Text(if (reached) "تمّت ✓ — تقبّل الله" else "مرة واحدة — تمام المائة", fontSize = 14.sp, color = if (reached) Color.White else pal.muted,
                            modifier = Modifier.padding(top = 8.dp))
                    } else {
                        if (PHRASES[phrase].isNotEmpty()) Text(PHRASES[phrase], fontFamily = AmiriQuran, fontSize = 24.sp, color = if (reached) Color.White else pal.ink)
                        Text("$count", fontSize = 64.sp, fontWeight = FontWeight.Bold, color = if (reached) Color.White else pal.primary)
                        Text(if (target > 0) (if (reached) "تمّ ✓ — دوس تبدأ من جديد" else "من $target") else "دوس عشان تعدّ", fontSize = 14.sp, color = if (reached) Color.White else pal.muted)
                    }
                }
            }
        }
        msg?.let { Text(it, Modifier.fillMaxWidth().padding(bottom = 8.dp), color = pal.primary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
        HCard(padding = 12.dp) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("النهارده: $today", Modifier.weight(1f), fontSize = 15.sp)
                Text("صفّر", Modifier.clip(RoundedCornerShape(18.dp)).background(pal.soft).clickable { count = 0; store.sabhaCount = 0; resetStage() }.padding(horizontal = 18.dp, vertical = 8.dp))
            }
            ToggleRow("اهتزاز مع كل ضغطة", vib) { vib = it; store.sabhaVibrate = it }
            ToggleRow("انتقال تلقائي مع 33", auto, sub = "سبحان الله ← الحمد لله ← الله أكبر ← تمام المائة (صحيح مسلم 597)") {
                auto = it; store.sabhaAuto = it; resetStage()
            }
        }
        Spacer(Modifier.height(40.dp))
    }
}
