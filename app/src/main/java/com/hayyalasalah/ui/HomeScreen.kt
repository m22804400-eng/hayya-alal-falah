package com.hayyalasalah.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hayyalasalah.data.Prefs
import com.hayyalasalah.lock.LockActivity
import com.hayyalasalah.prayer.Hijri
import com.hayyalasalah.prayer.Prayer
import com.hayyalasalah.schedule.Scheduler
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

val timeFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale("ar")).withDecimalStyle(java.time.format.DecimalStyle.STANDARD)

/** الصلاة الحالية = آخر صلاة دخل وقتها (قبل الفجر = عشاء امبارح، وبين الشروق والظهر مفيش). */
fun currentPrayer(prefs: Prefs, now: ZonedDateTime): Prayer? {
    val t = prefs.times(now.toLocalDate(), now.zone)
    if (now.isBefore(t.getValue(Prayer.FAJR))) return Prayer.ISHA
    val passed = Prayer.entries.filter { !t.getValue(it).isAfter(now) }.lastOrNull()
    return if (passed == Prayer.SUNRISE) null else passed
}

@Composable
fun HomeScreen(prefs: Prefs, tick: Int, refresh: Int, onSettings: () -> Unit, onOpen: (Tab) -> Unit, onPage: (Page) -> Unit, onPermissions: () -> Unit, onBell: (Prayer) -> Unit, onAzkar: (String) -> Unit) {
    val c = LocalContext.current
    val pal = LocalPalette.current
    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { now = ZonedDateTime.now(); delay(1_000) } }
    var localR by remember { mutableIntStateOf(0) }
    val r = refresh + localR
    val today = prefs.times(now.toLocalDate(), now.zone)
    val next = Scheduler.nextPrayer(prefs, now)
    val current = currentPrayer(prefs, now)
    val missing = remember(tick) { missingPermissions(c) }
    val hijri = Hijri.of(now.toLocalDate(), prefs.hijriAdjust)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Header(310.dp) {
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 18.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    PrayerGlyph(5, Modifier.size(34.dp))
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(Hijri.gregorian(now.toLocalDate()), color = Color(0xFFE7EFEA), fontSize = 14.sp)
                        Text(hijri.toString(), color = Hayya.GoldLight, fontSize = 14.sp)
                    }
                    RoundGlyphButton(Glyph.GEAR, Modifier.clickable(onClick = onSettings))
                }
                Spacer(Modifier.height(18.dp))
                Text("${next.prayer.label} بعد", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Text(countdown(Duration.between(now, next.at)), color = Color.White, fontSize = 58.sp, fontWeight = FontWeight.Bold, lineHeight = 64.sp)
                Text("الساعة ${timeFmt.format(next.at)} — ${prefs.cityName}", color = Hayya.GoldLight, fontSize = 16.sp)
            }
        }
        HeroPhoto(com.hayyalasalah.R.drawable.bg_kaaba)
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            com.hayyalasalah.update.UpdateCard(alwaysShow = false)
            if (missing.isNotEmpty()) HCard(bg = Color(0xFFF6E7CF)) {
                Text("القفل مش هيشتغل لحد ما تدي صلاحية: ${missing.joinToString("، ")}", color = Hayya.Ink, fontSize = 14.sp)
                Text("ظبّطها من هنا", Modifier.clickable(onClick = onPermissions).padding(top = 4.dp), color = Hayya.Emerald, fontWeight = FontWeight.Bold)
            }
            if (prefs.paused() || prefs.skipAdhanMs > 0) HCard(bg = Color(0xFFF6E7CF)) {
                Text(
                    com.hayyalasalah.lock.LockPause.statusText(prefs),
                    color = Hayya.Ink, fontSize = 14.sp,
                )
                Text("رجّعه دلوقتي", Modifier.clickable { com.hayyalasalah.lock.LockPause.resume(c); localR++ }.padding(top = 4.dp), color = Hayya.Emerald, fontWeight = FontWeight.Bold)
            }
            prefs.lock?.let { l ->
                HCard(bg = Hayya.EmeraldDeep) {
                    Text("التطبيقات مقفولة — صلاة ${l.prayer.label}", color = Hayya.Cream, fontSize = 16.sp)
                    Text("افتح شاشة الصلاة", Modifier.clickable { LockActivity.open(c) }.padding(top = 4.dp), color = Hayya.GoldLight, fontWeight = FontWeight.Bold)
                }
            }
            HCard(padding = 10.dp) {
                Prayer.entries.forEach { pr ->
                    val isNext = pr == next.prayer && next.at.toLocalDate() == now.toLocalDate()
                    val isNow = pr == current && !isNext
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .background(if (isNext) pal.soft else Color.Transparent)
                            .then(if (isNow) Modifier.border(1.3.dp, Hayya.Gold, RoundedCornerShape(14.dp)) else Modifier)
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PrayerGlyph(pr.ordinal)
                        Spacer(Modifier.width(10.dp))
                        Text(pr.label, fontSize = 17.sp, color = if (pr.isPrayer) pal.ink else pal.muted, fontWeight = if (isNext) FontWeight.Bold else FontWeight.Medium)
                        Spacer(Modifier.width(8.dp))
                        if (isNext) Tag("الجاية", pal.primary)
                        if (isNow) Tag("الحالية", Hayya.Gold)
                        Spacer(Modifier.weight(1f))
                        Text(timeFmt.format(today.getValue(pr)), fontSize = 17.sp, color = if (isNext) pal.primary else pal.ink, fontWeight = if (isNext) FontWeight.Bold else FontWeight.Medium)
                        Spacer(Modifier.width(10.dp))
                        if (pr.isPrayer) {
                            Box(Modifier.size(30.dp).clip(RoundedCornerShape(15.dp)).clickable { onBell(pr) }, contentAlignment = Alignment.Center) { BellGlyph(prefs.alertOn(pr)) }
                            LockGlyph(prefs.lockEnabled(pr))
                        } else Spacer(Modifier.width(48.dp))
                    }
                }
                Text("الجرس = التنبيه، والقفل = قفل التطبيقات، وكل واحد لوحده", Modifier.fillMaxWidth().padding(top = 4.dp), fontSize = 11.sp, color = pal.muted, textAlign = TextAlign.Center)
            }
            if (prefs.trackingOn) TodayCard(prefs, now, r, onOpen, onAzkar)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Tile("المصحف", Glyph.BOOK, Modifier.weight(1f), sub = "من غير نت") { onOpen(Tab.QURAN) }
                Tile("الأذكار", Glyph.HANDS, Modifier.weight(1f), sub = if (com.hayyalasalah.azkar.AzkarOpen.isEvening(prefs, now)) "أذكار المساء" else "أذكار الصباح") {
                    onAzkar(com.hayyalasalah.azkar.AzkarOpen.auto(prefs))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Tile("السبحة", Glyph.BEADS, Modifier.weight(1f), sub = "عدّاد بالضغط") { onPage(Page.SABHA) }
                Tile("القبلة", Glyph.KAABA, Modifier.weight(1f), sub = "اتجاهها من مكانك") { onPage(Page.QIBLA) }
            }
            // ملحوظة 25
            Tile("حاسبة الزكاة", Glyph.COINS, Modifier.fillMaxWidth(), sub = "زكاة المال على دار الإفتاء") { onPage(Page.ZAKAT) }
            Spacer(Modifier.height(90.dp))
            if (r < 0) Text("")
        }
    }
}

/**
 * كارت «أعمال اليوم» (المرحلة 6): الصلوات، وأذكار الصباح والمساء، والورد، وأذكار النوم.
 * اختياري: بيختفي لو «متابعة الصلوات» مقفولة. مفيش نقاط ولا لوم.
 * الصباح بيظهر من الفجر للضهر، والمساء من العصر للعشا، والنوم بعد العشا (أو لو بدأت فيهم).
 */
@Composable
private fun TodayCard(prefs: Prefs, now: ZonedDateTime, r: Int, onOpen: (Tab) -> Unit, onAzkar: (String) -> Unit) {
    val c = LocalContext.current
    val pal = LocalPalette.current
    val day = now.toLocalDate()
    val t = prefs.times(day, now.zone)
    val tracker = remember { com.hayyalasalah.track.Tracker(c) }
    val store = remember { com.hayyalasalah.azkar.AzkarStore(c) }
    val qp = remember { com.hayyalasalah.quran.QuranPrefs(c) }
    val done = remember(r, now.minute) { tracker.day(day) }
    HCard(padding = 14.dp) {
        Text("أعمال اليوم", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onOpen(Tab.TIMES) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("الصلوات", Modifier.width(92.dp), fontSize = 14.sp)
            Prayer.FIVE.forEach { pr ->
                val ok = pr in done
                Box(
                    Modifier.weight(1f).padding(horizontal = 2.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (ok) pal.primary else pal.soft).padding(vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(if (ok) "✓" else pr.label.removePrefix("ال"), fontSize = 11.sp, color = if (ok) Color.White else pal.muted) }
            }
        }
        fun inWin(a: Prayer, b: Prayer) = !now.isBefore(t.getValue(a)) && now.isBefore(t.getValue(b))
        val am = remember { com.hayyalasalah.azkar.AzkarStore.meFor(false) }
        val pm = remember { com.hayyalasalah.azkar.AzkarStore.meFor(true) }
        val sl = remember { com.hayyalasalah.azkar.Azkar.of(com.hayyalasalah.azkar.Cat.SLEEP) }
        // بيتحسب كل دقيقة أو لما ترجع للرئيسية، مش كل ثانية
        val (amDone, pmDone, slDone) = remember(r, now.minute, day) {
            Triple(
                store.done(day, com.hayyalasalah.azkar.AzkarStore.MORNING, am),
                store.done(day, com.hayyalasalah.azkar.AzkarStore.EVENING, pm),
                store.done(day, com.hayyalasalah.azkar.AzkarStore.SLEEP, sl),
            )
        }
        if (inWin(Prayer.FAJR, Prayer.DHUHR) || amDone > 0) TodayRow("أذكار الصباح", amDone, am.size, inWin(Prayer.FAJR, Prayer.DHUHR)) { onAzkar("am") }
        if (inWin(Prayer.ASR, Prayer.ISHA) || pmDone > 0) TodayRow("أذكار المساء", pmDone, pm.size, inWin(Prayer.ASR, Prayer.ISHA)) { onAzkar("pm") }
        if (qp.wirdOn) {
            val w = qp.wirdToday()
            TodayRow("الورد", if (qp.wirdDoneToday()) 1 else 0, 1, false, sub = if (qp.wirdDoneToday()) "خلص ✓" else "صفحة ${w.first}–${w.last}") { onOpen(Tab.QURAN) }
        }
        if (!now.isBefore(t.getValue(Prayer.ISHA)) || slDone > 0) TodayRow("أذكار النوم", slDone, sl.size, !now.isBefore(t.getValue(Prayer.ISHA))) { onAzkar("sl") }
        Text("تقدر تقفل الكارت ده من الإعدادات (متابعة الصلوات).", fontSize = 11.sp, color = pal.muted)
    }
}

@Composable
private fun TodayRow(label: String, done: Int, total: Int, now: Boolean, sub: String? = null, onClick: () -> Unit) {
    val pal = LocalPalette.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 14.sp, fontWeight = if (now) FontWeight.SemiBold else FontWeight.Normal)
        if (now && done < total) Tag("دلوقتي", Hayya.Gold)
        Spacer(Modifier.width(8.dp))
        Text(sub ?: if (done >= total) "✓" else "$done من $total", fontSize = 13.sp, color = if (done >= total) pal.primary else pal.muted, fontWeight = FontWeight.SemiBold)
    }
}

/** النص تحت كل مربع (بيتغير لما الميزة تتبني). */
object Features {
    var qiblaSub = "قريبًا إن شاء الله"
}

@Composable
private fun Tag(text: String, bg: Color) {
    Text(text, Modifier.clip(RoundedCornerShape(10.dp)).background(bg).padding(horizontal = 9.dp, vertical = 1.dp), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun Tile(title: String, g: Glyph, modifier: Modifier, sub: String = "قريبًا إن شاء الله", onClick: () -> Unit) {
    HCard(modifier.clickable(onClick = onClick), padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(sub, fontSize = 11.sp, color = LocalPalette.current.muted)
            }
            GlyphIcon(g, LocalPalette.current.primary, Modifier.size(40.dp))
        }
    }
}

fun countdown(d: Duration): String {
    val s = d.seconds.coerceAtLeast(0)
    return "%d:%02d:%02d".format(Locale.US, s / 3600, (s % 3600) / 60, s % 60)
}
