package com.hayyalasalah.ui

import android.Manifest
import android.app.AlarmManager
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.Process
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.hayyalasalah.data.Cities
import com.hayyalasalah.data.Prefs
import com.hayyalasalah.lock.LockService
import com.hayyalasalah.prayer.Hijri
import com.hayyalasalah.prayer.Prayer
import com.hayyalasalah.schedule.AdhanService
import com.hayyalasalah.schedule.Scheduler
import java.time.LocalDate
import java.time.ZonedDateTime

class MainActivity : ComponentActivity() {
    /** فتح صفحة من بره (زي «أذكار بعد الصلاة» من شاشة القفل): "ap:FAJR" */
    private val openReq = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AdhanService.channels(this)
        Prefs(this).pinLockMaster() // ملحوظة 16
        Scheduler.catchUp(this)
        Scheduler.rescheduleAll(this)
        if (savedInstanceState == null) openReq.value = intent?.getStringExtra(EXTRA_OPEN)
        Accents.load(this)
        Thread { com.hayyalasalah.update.Updater.checkQuietly() }.start()
        setContent { App(openReq) }
    }

    override fun onResume() {
        super.onResume()
        Scheduler.catchUp(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(EXTRA_OPEN)?.let { openReq.value = it }
    }

    companion object {
        const val EXTRA_OPEN = "open"
        fun openAzkarAfter(c: android.content.Context, prayer: Prayer) = c.startActivity(
            Intent(c, MainActivity::class.java).putExtra(EXTRA_OPEN, "ap:${prayer.name}")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        )
    }

    @Deprecated("API < 28: تأكيد قفل الشاشة للإيقاف المؤقت")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == com.hayyalasalah.lock.LockPause.REQ && resultCode == RESULT_OK) {
            com.hayyalasalah.lock.LockPause.pendingOk?.invoke(); com.hayyalasalah.lock.LockPause.pendingOk = null
        }
    }
}

enum class Tab(val label: String, val glyph: Glyph) {
    HOME("الرئيسية", Glyph.HOME), TIMES("المواعيد", Glyph.CALENDAR), QURAN("القرآن", Glyph.BOOK), MORE("المزيد", Glyph.GRID)
}

enum class Page { SETTINGS, PERMISSIONS, CITY, SENSOR, APPS, LOG, PRIVACY, QIBLA, REMINDERS, LOCK_TIMES, RECORD, READER, QURAN_SEARCH, AZKAR, SABHA, ABOUT, ZAKAT }

@Composable
private fun App(openReq: MutableState<String?>) {
    val c = LocalContext.current
    val prefs = remember { Prefs(c) }
    var themeMode by remember { mutableIntStateOf(prefs.themeMode) }
    HayyaTheme(mode = themeMode) {
        val pal = LocalPalette.current
        var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
        var page by remember { mutableStateOf(if (!prefs.onboarded) Page.PERMISSIONS else null) }
        var welcome by remember { mutableStateOf(!prefs.welcomed) }
        var tick by remember { mutableIntStateOf(0) }
        var refresh by remember { mutableIntStateOf(0) }
        // المصحف: الصفحة اللي هتتفتح + الآية اللي تتعلّم
        var readerPage by rememberSaveable { mutableIntStateOf(1) }
        var readerMark by rememberSaveable { mutableStateOf<Int?>(null) }
        var readerFromSearch by rememberSaveable { mutableStateOf(false) }
        // الأذكار: أنهي جلسة تتفتح (am/pm/ap/sl/wk/du/fav) وبعد أنهي صلاة
        var azkarStart by rememberSaveable { mutableStateOf("am") }
        var azkarPrayer by rememberSaveable { mutableStateOf<String?>(null) }
        fun openAzkar(key: String, prayer: String? = null) { azkarStart = key; azkarPrayer = prayer; page = Page.AZKAR }
        LaunchedEffect(openReq.value) {
            val o = openReq.value ?: return@LaunchedEffect
            openReq.value = null
            if (o.startsWith("ap:") && prefs.onboarded) openAzkar("ap", o.removePrefix("ap:"))
        }
        val owner = LocalLifecycleOwner.current
        DisposableEffect(owner) {
            val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
            owner.lifecycle.addObserver(o)
            onDispose { owner.lifecycle.removeObserver(o) }
        }
        BackHandler(welcome) { }
        BackHandler(!welcome && (page != null || tab != Tab.HOME)) {
            page = when (page) {
                Page.APPS, Page.SENSOR, Page.LOG, Page.LOCK_TIMES, Page.RECORD -> Page.SETTINGS
                Page.READER -> if (readerFromSearch) Page.QURAN_SEARCH else null
                null -> { tab = Tab.HOME; null }
                else -> null
            }
        }
        Box(Modifier.fillMaxSize().background(pal.bg)) {
            // صور الوالد: الرئيسية والقرآن الكعبة، المواعيد باب الحرم، المزيد صورته (فوق، صافية).
            // نسخة 5: الصفحات الأربعة الرئيسية الصورة فيها صافية فوق (HeroPhoto). الصفحات الفرعية فاضلة بالخلفية القديمة.
            if (page != null) {
                BackgroundPhoto(com.hayyalasalah.R.drawable.bg_haram, pal.bg)
                Box(Modifier.fillMaxSize().background(pal.bg.copy(alpha = 0.35f)))
            }
            when (page) {
                Page.SETTINGS -> SettingsPage(prefs, refresh, onTheme = { themeMode = it }, changed = { refresh++ }, go = { page = it }, back = { page = null })
                Page.PERMISSIONS -> PermissionsPage(tick) {
                    // ملحوظة 21: أول تشغيل بس — بعد الصلاحيات نسأل عن المدينة
                    if (!prefs.onboarded) page = Page.CITY
                    else page = if (prefs.lockMaster) Page.SENSOR else null
                }
                Page.CITY -> CityPage(prefs) {
                    prefs.onboarded = true
                    refresh++
                    // ملحوظة 16: تجربة الحساس بس لو القفل شغال
                    page = if (prefs.lockMaster) Page.SENSOR else null
                }
                Page.SENSOR -> SensorTestPage(prefs) { page = if (prefs.onboarded && tab == Tab.HOME) null else Page.SETTINGS }
                Page.APPS -> AppsPage(prefs) { page = Page.SETTINGS }
                Page.LOG -> LogPage(prefs) { page = Page.SETTINGS }
                Page.PRIVACY -> PrivacyPage { page = null }
                Page.ABOUT -> AboutPage { page = null }
                Page.QIBLA -> com.hayyalasalah.qibla.QiblaScreen(prefs) { page = null }
                Page.REMINDERS -> RemindersPage(prefs) { page = null }
                Page.LOCK_TIMES -> LockTimesPage(prefs) { page = Page.SETTINGS }
                Page.RECORD -> RecordPage(prefs, back = { page = Page.SETTINGS }, changed = { refresh++ })
                Page.READER -> com.hayyalasalah.quran.QuranReader(readerPage, readerMark) { page = if (readerFromSearch) Page.QURAN_SEARCH else null }
                Page.AZKAR -> com.hayyalasalah.azkar.AzkarScreen(
                    prefs, azkarStart, azkarPrayer?.let { n -> runCatching { Prayer.valueOf(n) }.getOrNull() },
                ) { page = null }
                Page.SABHA -> com.hayyalasalah.azkar.SabhaScreen { page = null }
                Page.ZAKAT -> com.hayyalasalah.zakat.ZakatScreen(prefs) { page = null }
                Page.QURAN_SEARCH -> com.hayyalasalah.quran.QuranSearch(
                    open = { p, m -> readerPage = p; readerMark = m; readerFromSearch = true; page = Page.READER },
                ) { page = null }
                null -> {
                    Box(Modifier.fillMaxSize().navigationBarsPadding()) {
                        when (tab) {
                            Tab.HOME -> HomeScreen(prefs, tick, refresh, onSettings = { page = Page.SETTINGS }, onOpen = { tab = it }, onPage = { page = it },
                                onPermissions = { page = Page.PERMISSIONS }, onBell = { pr -> prefs.toggleAlert(pr); refresh++ },
                                onAzkar = { openAzkar(it) })
                            Tab.TIMES -> TimesScreen(prefs)
                            Tab.QURAN -> com.hayyalasalah.quran.QuranHome(
                                open = { p, m -> readerPage = p; readerMark = m; readerFromSearch = false; page = Page.READER },
                                onSearch = { page = Page.QURAN_SEARCH },
                            )
                            Tab.MORE -> MoreScreen(go = { page = it }, azkar = { openAzkar(com.hayyalasalah.azkar.AzkarOpen.auto(prefs)) })
                        }
                        BottomNav(tab, Modifier.align(Alignment.BottomCenter)) { tab = it }
                    }
                }
            }
            // ملحوظة 15: شاشة الترحيب — مرة واحدة بس، أول فتحة بعد التثبيت
            if (welcome) WelcomePage { prefs.welcomed = true; welcome = false }
        }
    }
}

// ===================== الشريط اللي تحت =====================

@Composable
private fun BottomNav(current: Tab, modifier: Modifier, onPick: (Tab) -> Unit) {
    Row(
        modifier.padding(horizontal = 12.dp, vertical = 10.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp))
            .background(Hayya.EmeraldDeep).padding(6.dp),
    ) {
        Tab.entries.forEach { t ->
            val on = t == current
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(20.dp))
                    .background(if (on) Brush.verticalGradient(listOf(Hayya.GoldLight, Color(0xFFB0812F))) else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent)))
                    .clickable { onPick(t) }.padding(vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val col = if (on) Hayya.EmeraldDeep else Color(0xFFDCE7E0)
                GlyphIcon(t.glyph, col, Modifier.size(24.dp))
                Text(t.label, fontSize = 12.sp, color = col, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}

// ===================== المواعيد (الأسبوع) =====================

@Composable
private fun TimesScreen(prefs: Prefs) {
    val pal = LocalPalette.current
    val today = LocalDate.now()
    val c = LocalContext.current
    val tracker = remember { com.hayyalasalah.track.Tracker(c) }
    var tr by remember { mutableIntStateOf(0) }
    SubPage("المواعيد", null, hero = com.hayyalasalah.R.drawable.bg_haram, heroFocus = 0.25f) {
        if (prefs.trackingOn) {
            val trr = tr
            val done = tracker.day(today)
            HCard {
                Text("متابعة النهارده", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Note("دوس على الصلاة تسجّلها أو تشيل تسجيلها. ده لنفسك بس، ومتخزّن على الموبايل.")
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Prayer.FIVE.forEach { pr ->
                        val src = done[pr]
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (src != null) pal.primary else pal.soft)
                                .clickable {
                                    if (src != null) tracker.unmark(today, pr) else tracker.mark(today, pr, com.hayyalasalah.track.Tracker.Source.MANUAL)
                                    tr++
                                }.padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(pr.label, fontSize = 13.sp, color = if (src != null) Color.White else pal.ink, fontWeight = FontWeight.SemiBold)
                            Text(if (src != null) "✓ ${src.label}" else "—", fontSize = 10.sp, color = if (src != null) Color.White.copy(alpha = 0.85f) else pal.muted)
                        }
                    }
                }
                Text("الأسبوع", fontSize = 14.sp, color = pal.muted, modifier = Modifier.padding(top = 10.dp))
                Row(Modifier.fillMaxWidth()) {
                    tracker.week(today).forEach { (d, n) ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(Hijri.weekday(d).take(3), fontSize = 11.sp, color = pal.muted)
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                repeat(5) { i -> Box(Modifier.size(5.dp).clip(RoundedCornerShape(3.dp)).background(if (i < n) Hayya.Gold else pal.line)) }
                            }
                            Text("$n", fontSize = 11.sp)
                        }
                    }
                }
                if (trr < 0) Text("")
            }
        }
        Note("${prefs.cityName} — ${prefs.method.label}")
        (0L..6L).forEach { d ->
            val date = today.plusDays(d)
            val t = prefs.times(date)
            HCard(padding = 12.dp, bg = if (d == 0L) pal.soft else null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (d == 0L) "النهارده" else Hijri.weekday(date), fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Text("${date.dayOfMonth}/${date.monthValue} — ${Hijri.of(date, prefs.hijriAdjust).let { "${it.day} ${it.monthName}" }}", fontSize = 12.sp, color = pal.muted)
                }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Prayer.FIVE.forEach { pr ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(pr.label, fontSize = 12.sp, color = pal.muted)
                            Text(timeFmt.format(t.getValue(pr)).replace(" ", " "), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(90.dp))
    }
}

@Composable
private fun MoreScreen(go: (Page) -> Unit, azkar: () -> Unit) {
    val c = LocalContext.current
    SubPage("المزيد", null, hero = com.hayyalasalah.R.drawable.bg_face, heroFocus = -0.75f) {
        HCard {
            LinkRow("الأذكار والأدعية", "الصباح والمساء، وبعد الصلاة، والنوم، وأدعية") { azkar() }
            LinkRow("السبحة", "عدّاد بالضغط") { go(Page.SABHA) }
            LinkRow("القبلة", "البوصلة من غير نت") { go(Page.QIBLA) }
            LinkRow("التذكيرات", "صيام الاتنين والخميس، والأيام البيض، والجمعة") { go(Page.REMINDERS) }
            LinkRow("الخصوصية", "إيه اللي متخزّن، وإيه اللي محتاج نت") { go(Page.PRIVACY) }
            LinkRow("💡 اقترح تطوير أو بلّغ عن مشكلة", "بيفتح الإيميل بتاعك — التطبيق نفسه مابيبعتش حاجة") { Feedback.open(c) }
            LinkRow("عن التطبيق", "صدقة جارية لوجه الله") { go(Page.ABOUT) }
        }
        Spacer(Modifier.height(90.dp))
    }
}

@Composable
private fun PrivacyPage(back: () -> Unit) {
    BackHandler(onBack = back)
    SubPage("الخصوصية", back) {
        HCard {
            Text("كل حاجة على موبايلك", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Note("الإعدادات وسجل الفتح متخزّنين جوه التطبيق بس. مفيش حساب، ومفيش إعلانات، ومفيش أي بيانات بتتبعت لأي حد.")
            Text("الإنترنت", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(top = 8.dp))
            Note("البرنامج بيستخدم النت في حاجة واحدة بس: يشوف لو فيه نسخة جديدة ويحمّلها لما توافق. مفيش أي بيانات بتطلع من موبايلك.")
            Text("الموقع", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(top = 8.dp))
            Note("«استخدم موقعي» بياخد الموقع مرة واحدة عشان المواعيد، وبيتحفظ على الموبايل بس. ولو اخترت مدينة من القايمة، مش بنطلب الموقع خالص.")
            Text("الصلاحيات", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(top = 8.dp))
            Note("«الوصول لبيانات الاستخدام» بيعرّف التطبيق اسم التطبيق اللي مفتوح وقت الصلاة بس، من غير ما يشوف أي حاجة جواه.")
            Text("المصحف", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(top = 8.dp))
            Note("المصحف كامل جوه التطبيق ومابيحتاجش نت. آخر موضع والمفضلة والورد متخزّنين على الموبايل بس.")
            Text("الأذكار والسبحة", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(top = 8.dp))
            Note("عدّاد كل ذكر والمفضلة والسبحة على الموبايل بس، والعدّاد بيتمسح بعد أسبوع.")
            Text("الاقتراحات", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(top = 8.dp))
            Note("«اقترح تطوير» بيفتح تطبيق الإيميل بتاعك على رسالة جاهزة، وانت اللي بتكتب وتبعت بإيدك من إيميلك. الرسالة فيها رقم نسخة التطبيق وإصدار أندرويد، وتقدر تمسحهم قبل ما تبعت. التطبيق نفسه مابيبعتش أي حاجة.")
            Text("وضع الجيب", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(top = 8.dp))
            Note("«علّم التطبيق على صلاتك» بيحفظ 3 أرقام بس (زاوية القيام والجلوس والحد بينهم) على الموبايل. الحركة نفسها مابتتحفظش.")
        }
        com.hayyalasalah.quran.Sources()
    }
}

// ===================== عن التطبيق =====================

@Composable
private fun AboutPage(back: () -> Unit) {
    val c = LocalContext.current
    val pal = LocalPalette.current
    BackHandler(onBack = back)
    val version = remember { runCatching { c.packageManager.getPackageInfo(c.packageName, 0).versionName }.getOrNull() ?: "" }
    SubPage("عن التطبيق", back) {
        HCard {
            Text("حيّ على الصلاة", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = pal.primary)
            Text("«حيّ على الصلاة» صدقة جارية لوجه الله تعالى. مجاني بالكامل، بلا إعلانات ولا اشتراكات، ولا يجمع أي بيانات.", fontSize = 16.sp, lineHeight = 26.sp)
        }
        HCard(bg = Hayya.EmeraldDeep) {
            Text("إن نفعك التطبيق، فلا تنسَ والدي الحاج عبدالمنعم حسين عبدالوهاب من دعائك بالرحمة والمغفرة.",
                color = Hayya.Cream, fontSize = 17.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold)
        }
        HCard {
            Text("المطوّر: محمد عبدالمنعم حبيب", fontSize = 15.sp)
            if (version.isNotEmpty()) Text("الإصدار $version", fontSize = 13.sp, color = pal.muted)
        }
        HCard(padding = 12.dp) {
            LinkRow("💡 اقترح تطوير أو بلّغ عن مشكلة", "بيفتح الإيميل بتاعك على رسالة جاهزة") { Feedback.open(c) }
        }
        com.hayyalasalah.update.UpdateCard(alwaysShow = true)
        Spacer(Modifier.height(40.dp))
    }
}

// ===================== أقل وقت والسماح لكل صلاة =====================

@Composable
private fun LockTimesPage(prefs: Prefs, back: () -> Unit) {
    val c = LocalContext.current
    val pal = LocalPalette.current
    BackHandler(onBack = back)
    var r by remember { mutableIntStateOf(0) }
    SubPage("أقل وقت والسماح", back) {
        Note("أقل وقت = التطبيقات ماتفتحش قبله حتى لو العدد خلص (الفجر من 5 دقايق، والباقي من 7). السماح = القفل يبدأ بعد الأذان بكام دقيقة. الدوسة الطويلة على + أو − بتغيّر 5 مرة واحدة.")
        if (prefs.strict()) Note("وضع الالتزام شغال: مسموح بس اللي يشدّ القفل (أقل وقت يزيد، والسماح يقل).")
        val rr = r
        Prayer.FIVE.forEach { pr ->
            GroupCard(pr.label) {
                val lt = com.hayyalasalah.data.LockTimes
                Text("أقل وقت للصلاة", color = pal.muted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 4.dp))
                val mn = prefs.minMinutes(pr)
                Stepper(mn, lt.minFloor(pr), lt.MIN_MAX, { "$it دقيقة" }) { d ->
                    lockStep(c, prefs, mn, d, lt.minFloor(pr), lt.MIN_MAX, looserWhenUp = false) { prefs.setMinMinutes(pr, it); r++ }
                }
                Text("القفل بعد الأذان بـ", color = pal.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
                val ov = prefs.delayOverride(pr)
                if (ov < 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("زي العام (${delayLabel(prefs.lockDelayMin)})", Modifier.weight(1f), fontSize = 15.sp)
                        TextButton(onClick = { prefs.setDelayOverride(pr, prefs.lockDelayMin); r++ }) { Text("خصّصه للصلاة دي") }
                    }
                } else {
                    Stepper(ov, 0, lt.DELAY_MAX, ::delayLabel) { d ->
                        lockStep(c, prefs, ov, d, 0, lt.DELAY_MAX, looserWhenUp = true) { prefs.setDelayOverride(pr, it); r++; Scheduler.rescheduleAll(c) }
                    }
                    TextButton(onClick = {
                        if (prefs.strict() && prefs.lockDelayMin > ov) strictToast(c)
                        else { prefs.setDelayOverride(pr, -1); r++; Scheduler.rescheduleAll(c) }
                    }) { Text("زي العام (${delayLabel(prefs.lockDelayMin)})") }
                }
            }
        }
        if (rr < 0) Text("")
    }
}

// ===================== وضع الجيب: علّم التطبيق على صلاتك =====================

@Composable
private fun RecordPage(prefs: Prefs, back: () -> Unit, changed: () -> Unit) {
    val c = LocalContext.current
    val pal = LocalPalette.current
    BackHandler(onBack = back)
    val st = remember { com.hayyalasalah.lock.PocketRecordService.state(c) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(500); tick++ } }
    SubPage("علّم التطبيق على صلاتك", back) {
        val t = tick
        val on = st.getBoolean("on", false)
        HCard {
            Text("وضع الجيب (تجريبي)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Note("كل واحد قيامه وجلوسه وجيبه مختلفين، فالتطبيق بيتعلم عليك انت مرة واحدة. الأرقام بتتحفظ على موبايلك بس.")
            Text("1. دوس «ابدأ» وحط الموبايل في جيب البنطلون الأمامي.\n2. صلّي ركعتين عادي.\n3. طلّع الموبايل ودوس «خلصت».", fontSize = 15.sp, lineHeight = 24.sp)
            Spacer(Modifier.height(6.dp))
            if (!on) PrimaryButton(if (prefs.pocketTrained) "علّمه من جديد" else "ابدأ") { com.hayyalasalah.lock.PocketRecordService.start(c) }
            else {
                val a = st.getFloat("angle", -1f)
                val sec = ((System.currentTimeMillis() - st.getLong("start", 0)) / 1000).toInt()
                Text("بيتعلم… ${sec / 60}:${"%02d".format(sec % 60)}", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = pal.primary)
                if (a >= 0) Text("زاوية الفخد دلوقتي: ${a.toInt()}°", fontSize = 14.sp, color = pal.muted)
                Spacer(Modifier.height(8.dp))
                PrimaryButton("خلصت") { com.hayyalasalah.lock.PocketRecordService.stop(c) }
            }
            if (t < 0) Text("")
        }
        val res = st.getString("res", null)
        if (!on && res != null) HCard {
            val f = res.split("|")
            when (f[0]) {
                "ok" -> {
                    Text("اتعلّم ✓", fontWeight = FontWeight.Bold, color = pal.primary, fontSize = 17.sp)
                    Note("قيامك ${f[1]}°، وجلوسك ${f[2]}°، والحد بينهم ${f[3]}°. عدّ الـ 3 جلسات صح.")
                }
                "close" -> {
                    Text("الجيب ده مش مناسب", fontWeight = FontWeight.Bold, color = Hayya.Gold, fontSize = 17.sp)
                    Note("القيام (${f[1]}°) والجلوس (${f[2]}°) قريبين من بعض أوي، فالتطبيق مش هيفرّق بينهم. جرّب جيب أضيق، أو استخدم السجود والموبايل على الأرض — ده الأدق.")
                }
                "count" -> {
                    Text("ماقدرتش أتعلم — جرّب تاني", fontWeight = FontWeight.Bold, color = Hayya.Gold, fontSize = 17.sp)
                    Note("عدّيت ${f[1]} جلسات والمفروض 3 في الركعتين (بين السجدتين مرتين + التشهد). اتأكد إن الموبايل ثابت في الجيب، وإنك صليت ركعتين بس.")
                }
                else -> {
                    Text("الوقت قصير — جرّب تاني", fontWeight = FontWeight.Bold, color = Hayya.Gold, fontSize = 17.sp)
                    Note("محتاج الركعتين كاملين (دقيقة على الأقل) قبل ما تدوس «خلصت».")
                }
            }
        }
        if (prefs.pocketTrained) HCard {
            Text("اللي التطبيق عارفه عنك", fontWeight = FontWeight.Bold)
            Note("قيام ${prefs.pocketStand.toInt()}° — جلوس ${prefs.pocketSit.toInt()}° — الحد ${prefs.pocketThreshold.toInt()}°")
            if (prefs.unlockMode != 1) PrimaryButton("استخدم وضع الجيب في القفل") { prefs.unlockMode = 1; changed() }
            else Note("وضع الجيب شغال في القفل. لو غيّرت البنطلون أو الموبايل، علّمه من جديد.")
        }
    }
}

// ===================== التذكيرات =====================

@Composable
private fun RemindersPage(prefs: Prefs, back: () -> Unit) {
    val c = LocalContext.current
    BackHandler(onBack = back)
    var r by remember { mutableIntStateOf(0) }
    SubPage("التذكيرات", back) {
        Note("كلها مقفولة لحد ما تفعّل اللي انت عاوزه. مفيش أي إشعار هييجي من غير ما تختاره.")
        HCard {
            val rr = r
            com.hayyalasalah.remind.Reminder.entries.filter { it != com.hayyalasalah.remind.Reminder.ZAKAT }.forEach { rem ->
                ToggleRow(rem.title, prefs.reminderOn(rem), rem.desc) {
                    prefs.setReminder(rem, it); r++
                    com.hayyalasalah.remind.Reminders.reschedule(c)
                    if (it && android.os.Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                        (c as? ComponentActivity)?.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2)
                }
            }
            if (rr < 0) Text("")
        }
    }
}

// ===================== الإعدادات =====================

@Composable
private fun SettingsPage(prefs: Prefs, refresh: Int, onTheme: (Int) -> Unit, changed: () -> Unit, go: (Page) -> Unit, back: () -> Unit) {
    val c = LocalContext.current
    val pal = LocalPalette.current
    fun ch() { changed(); Scheduler.rescheduleAll(c) }
    var pickCity by remember { mutableStateOf(false) }
    var askPause by remember { mutableStateOf(false) }
    if (askPause) PauseDialog(prefs, onDismiss = { askPause = false }) { askPause = false; ch() }
    val pickAdhan = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { keep(c, uri); prefs.adhanUri = uri.toString(); prefs.adhanName = name(c, uri); ch() }
    }
    val pickFajr = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { keep(c, uri); prefs.fajrUri = uri.toString(); prefs.fajrName = name(c, uri); ch() }
    }
    val locPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) locate(c, prefs) { ch() } }
    BackHandler(onBack = back)
    val r = refresh
    SubPage("الإعدادات", back) {
        GroupCard("المكان") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                PlaceTile("اختار مدينة", prefs.cityName, Modifier.weight(1f)) { pickCity = true }
                PlaceTile("استخدم موقعي", "مرة واحدة، من غير نت", Modifier.weight(1f)) {
                    if (ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) locate(c, prefs) { ch() }
                    else locPerm.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                }
            }
            MethodPicker(prefs) { ch() }
        }
        GroupCard("قفل التطبيقات") {
            // ملحوظة 16: الزرار الرئيسي — لما يتشغّل، صلاحيات القفل بتتطلب لو ناقصة
            ToggleRow("قفل التطبيقات وقت الصلاة", prefs.lockMaster) { on ->
                prefs.lockMaster = on; ch()
                if (on && missingPermissions(c).isNotEmpty()) go(Page.PERMISSIONS)
            }
            if (!prefs.lockMaster) Note("مقفول — الأذان والتنبيه والمواقيت شغالين عادي. شغّله لو عاوز التطبيقات تتقفل لحد ما تصلي.")
            if (prefs.lockMaster) {
            Prayer.FIVE.forEach { pr -> ToggleRow("${pr.label} (${pr.sujud} سجدات)", prefs.lockPrayer(pr)) { prefs.setLockEnabled(pr, it); ch() } }
            Text("القفل بعد الأذان بـ", color = pal.muted, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp, bottom = 6.dp))
            Stepper(prefs.lockDelayMin, 0, com.hayyalasalah.data.LockTimes.DELAY_MAX, ::delayLabel) { d ->
                lockStep(c, prefs, prefs.lockDelayMin, d, 0, com.hayyalasalah.data.LockTimes.DELAY_MAX, looserWhenUp = true) { prefs.lockDelayMin = it; ch() }
            }
            Text("لو صليت في المسجد، يفتح بعد الأذان بـ", color = pal.muted, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
            Chips(listOf(15, 20, 30), prefs.mosqueMinutes, { "$it دقيقة" }) { prefs.mosqueMinutes = it; ch() }
            Spacer(Modifier.height(6.dp))
            ToggleRow("اهتزاز خفيف مع كل سجدة", prefs.vibrateOnSujud) { prefs.vibrateOnSujud = it; ch() }
            LinkRow("أقل وقت والسماح لكل صلاة", "لو عاوز صلاة معيّنة تختلف عن الباقي") { go(Page.LOCK_TIMES) }
            }
        }
        // ملحوظة 22: كل حاجة تبع القفل (والحساس) مابتظهرش غير لما المستخدم يشغّل القفل بنفسه
        if (prefs.lockMaster) {
        GroupCard("طريقة الفتح") {
            Chips(listOf(0, 1, Prefs.NO_SENSORS), prefs.unlockMode, { when (it) { 0 -> "على الأرض"; 1 -> "في الجيب (تجريبي)"; else -> "من غير حساسات" } }) {
                // وضع الجيب محتاج التطبيق يتعلم عليك الأول
                if (it == 1 && !prefs.pocketTrained) go(Page.RECORD) else { prefs.unlockMode = it; ch() }
            }
            Note(
                if (prefs.unlockMode == 0) "السجود قدام الحساس والموبايل على الأرض مكان سجودك. ده الأدق."
                else if (prefs.noSensors) "حط الموبايل بعيد عنك وصلّي من غير ما يشغلك. زرار «صليت ✓» بيظهر بعد أقل وقت للصلاة (من «أقل وقت والسماح لكل صلاة»)، ومن غير حساسات خالص."
                else "الموبايل في جيب البنطلون، والتطبيق بيعدّ القعدات (الجلسة بين السجدتين والتشهد) بالحد اللي اتعلمه عليك: الفجر 3، المغرب 5، والرباعية 6. تجريبي وأقل دقة من الأرض، ولو مااشتغلش في صلاة تقدر تفتح بالسجود من شاشة القفل."
            )
            LinkRow("علّم التطبيق على صلاتك (وضع الجيب)", if (prefs.pocketTrained) "اتعلّم ✓ — الحد ${prefs.pocketThreshold.toInt()}°" else "ركعتين مرة واحدة") { go(Page.RECORD) }
        }
        StrictCard(prefs) { ch() }
        HCard(padding = 12.dp) {
            val paused = prefs.paused() || prefs.skipAdhanMs > 0
            if (paused) LinkRow(if (prefs.pausedForever) "القفل متوقف — رجّعه دلوقتي" else "القفل موقوف مؤقتًا — رجّعه دلوقتي", color = Hayya.Gold) { com.hayyalasalah.lock.LockPause.resume(c); ch() }
            else if (prefs.strict()) LinkRow("إيقاف مؤقت للقفل", "مش متاح ووضع الالتزام شغال") { }
            else LinkRow("إيقاف مؤقت للقفل", "بالبصمة: الصلاة الجاية / ساعة / لحد آخر اليوم / لحد ما ترجّعه") { askPause = true }
        }
        HCard(padding = 12.dp) {
            LinkRow("التطبيقات المسموحة وقت القفل (${prefs.allowedApps.size})") { go(Page.APPS) }
            LinkRow("تجربة حساس السجود", when (prefs.sensorWorks) { true -> "شغال ✓"; false -> "مش شغال — الفتح بزرار «صليت»"; null -> "لسه ماتجربش" }) { go(Page.SENSOR) }
            LinkRow("جرّب القفل دلوقتي (سجدتين)") { LockService.begin(c, Prayer.DHUHR, System.currentTimeMillis(), trial = true) }
            LinkRow("سجل الفتح") { go(Page.LOG) }
        }
        }
        // السجل فيه كمان سطور الأذان («أذان X اشتغل») — بيفضل موجود والقفل مقفول عشان لو الأذان اتأخر نعرف ليه
        if (!prefs.lockMaster) HCard(padding = 12.dp) { LinkRow("السجل", "مواعيد الأذان اللي اشتغلت") { go(Page.LOG) } }
        GroupCard("الأذان والتنبيه") {
            ToggleRow("تشغيل صوت الأذان", prefs.adhanOn) { prefs.adhanOn = it; ch() }
            // ملحوظة 10: الأذان الجاهز (الدوحة) هو الافتراضي، واختيار ملف من الموبايل زي ما هو
            LinkRow("صوت الأذان", prefs.adhanName ?: "أذان الدوحة (جاهز في التطبيق) — دوس لاختيار ملف تاني") { pickAdhan.launch(arrayOf("audio/*")) }
            LinkRow("أذان الفجر", prefs.fajrName ?: if (prefs.adhanName == null) "أذان الفجر من الدوحة (فيه «الصلاة خير من النوم»)" else "نفس الأذان") { pickFajr.launch(arrayOf("audio/*")) }
            if (prefs.adhanUri != null || prefs.fajrUri != null) LinkRow("رجّع الأذان الجاهز", "يشيل الملفات اللي اخترتها ويرجّع أذان الدوحة") {
                prefs.adhanUri = null; prefs.adhanName = null; prefs.fajrUri = null; prefs.fajrName = null; ch()
            }
            // تجربة الأذان: نفس طريقة وقت الصلاة، من غير قفل ولا تسجيل
            LinkRow("جرّب الأذان دلوقتي", "على صوت المنبّه، وتوقفه من الإشعار") {
                com.hayyalasalah.schedule.AdhanService.test(c, fajr = false)
            }
            LinkRow("جرّب أذان الفجر") { com.hayyalasalah.schedule.AdhanService.test(c, fajr = true) }
            if (prefs.adhanName == null || prefs.fajrName == null) Note(ADHAN_SOURCE)
            Text("التنبيه لكل صلاة (مستقل عن القفل)", color = pal.muted, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
            Prayer.FIVE.forEach { pr ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                    Text(pr.label, Modifier.width(64.dp), fontSize = 14.sp)
                    Box(Modifier.weight(1f)) { Chips(listOf(Prefs.ADHAN, Prefs.QUIET, Prefs.OFF), prefs.alertMode(pr), { listOf("أذان", "هادي", "مفيش")[it] }) { prefs.setAlertMode(pr, it); ch() } }
                }
            }
        }
        GroupCard("الشكل والتاريخ") {
            Text("🎨 لون البرنامج", color = pal.muted, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp, bottom = 6.dp))
            AccentPicker()
            Text("الوضع", color = pal.muted, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp, bottom = 6.dp))
            Chips(listOf(0, 1, 2), prefs.themeMode, { listOf("زي الموبايل", "فاتح", "ليلي")[it] }) { prefs.themeMode = it; onTheme(it); ch() }
            Text("التاريخ الهجري: ${Hijri.of(LocalDate.now(), prefs.hijriAdjust)}", color = pal.muted, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
            Chips(listOf(-1, 0, 1), prefs.hijriAdjust, { when (it) { -1 -> "يوم ناقص"; 1 -> "يوم زيادة"; else -> "زي ما هو" } }) { prefs.hijriAdjust = it; ch() }
        }
        GroupCard("المصحف") {
            // ملحوظة 6: شكل المصحف وحجم الخط
            val qp = remember { com.hayyalasalah.quran.QuranPrefs(c) }
            var qm by remember { mutableIntStateOf(qp.mode) }
            var qf by remember { mutableIntStateOf(qp.fontSize) }
            Text("شكل المصحف", color = pal.muted, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp, bottom = 6.dp))
            Chips(listOf(com.hayyalasalah.quran.QuranPrefs.PAGES, com.hayyalasalah.quran.QuranPrefs.TEXT), qm, { if (it == com.hayyalasalah.quran.QuranPrefs.TEXT) "خط كبير" else "صفحات المصحف" }) { qp.mode = it; qm = it }
            Note(
                if (qm == com.hayyalasalah.quran.QuranPrefs.TEXT) "نص الآيات بحجم تختاره، بتقرا من فوق لتحت، وفيه تمرير تلقائي."
                else "زي المصحف المطبوع، وبتقلّب الصفحات يمين وشمال.",
            )
            if (qm == com.hayyalasalah.quran.QuranPrefs.TEXT) {
                Text("حجم الخط", color = pal.muted, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
                Slider(
                    qf.toFloat(), { qf = Math.round(it); qp.fontSize = qf },
                    valueRange = com.hayyalasalah.quran.QuranPrefs.MIN_FONT.toFloat()..com.hayyalasalah.quran.QuranPrefs.MAX_FONT.toFloat(),
                    steps = (com.hayyalasalah.quran.QuranPrefs.MAX_FONT - com.hayyalasalah.quran.QuranPrefs.MIN_FONT) / 2 - 1,
                )
                Text(
                    "بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ", Modifier.fillMaxWidth(),
                    fontFamily = AmiriQuran, fontSize = qf.sp, lineHeight = (qf * 1.9f).sp, textAlign = TextAlign.Center,
                )
            }
        }
        GroupCard("متابعة الصلوات") {
            ToggleRow("إظهار متابعة الصلوات", prefs.trackingOn, "في «المواعيد»، وكارت «أعمال اليوم» في الرئيسية، وسؤال «هل أتممت الصلاة؟» بعد الفتح") { prefs.trackingOn = it; ch() }
        }
        GroupCard("تعديل المواعيد بالدقايق") {
            Note("لو مسجدك بيأذّن بفرق دقيقة أو اتنين")
            Prayer.entries.forEach { pr ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(pr.label, Modifier.weight(1f), fontSize = 15.sp)
                    TextButton(onClick = { prefs.setAdjust(pr, prefs.adjust(pr) - 1); ch() }) { Text("−", fontSize = 20.sp, color = pal.primary) }
                    Text("${prefs.adjust(pr)}", Modifier.width(32.dp), textAlign = TextAlign.Center)
                    TextButton(onClick = { prefs.setAdjust(pr, prefs.adjust(pr) + 1); ch() }) { Text("+", fontSize = 20.sp, color = pal.primary) }
                }
            }
        }
        HCard(padding = 12.dp) { LinkRow("راجع الصلاحيات") { go(Page.PERMISSIONS) } }
        Spacer(Modifier.height(24.dp))
        if (r < 0) Text("")
    }
    if (pickCity) AlertDialog(
        onDismissRequest = { pickCity = false },
        confirmButton = { TextButton(onClick = { pickCity = false }) { Text("قفل") } },
        title = { Text("المدينة") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Cities.ALL.forEach { city ->
                    Text(city.name, Modifier.fillMaxWidth().clickable {
                        prefs.cityName = city.name; prefs.lat = city.lat; prefs.lng = city.lng; pickCity = false; ch()
                    }.padding(vertical = 10.dp), fontSize = 17.sp)
                }
            }
        },
    )
}

@Composable
private fun PlaceTile(title: String, sub: String, modifier: Modifier, onClick: () -> Unit) {
    val pal = LocalPalette.current
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(pal.bg).clickable(onClick = onClick).padding(vertical = 14.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(sub, fontSize = 12.sp, color = pal.muted, textAlign = TextAlign.Center)
    }
}

private fun keep(c: Context, uri: Uri) {
    runCatching { c.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
}

private fun name(c: Context, uri: Uri): String = runCatching {
    c.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
}.getOrNull() ?: "ملف صوت"

private fun locate(c: Context, prefs: Prefs, done: () -> Unit) {
    val lm = c.getSystemService(LocationManager::class.java) ?: return
    val provider = if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) LocationManager.NETWORK_PROVIDER else LocationManager.GPS_PROVIDER
    val onLoc = androidx.core.util.Consumer<android.location.Location?> { loc ->
        val l = loc ?: runCatching {
            @Suppress("MissingPermission") lm.getLastKnownLocation(provider)
        }.getOrNull()
        if (l != null) {
            prefs.lat = l.latitude; prefs.lng = l.longitude
            prefs.cityName = "موقعي (%.2f، %.2f)".format(java.util.Locale.US, l.latitude, l.longitude)
            // b3: طريقة الحساب المعتادة في البلد اللي هو فيه (تقدر تغيّرها من «طريقة الحساب»)
            val m = com.hayyalasalah.prayer.Method.suggest(l.latitude, l.longitude)
            if (m != prefs.method) {
                prefs.method = m
                android.widget.Toast.makeText(c, "طريقة الحساب اتظبطت على «${m.label}» حسب مكانك — تقدر تغيّرها من الإعدادات", android.widget.Toast.LENGTH_LONG).show()
            }
            done()
        } else android.widget.Toast.makeText(c, "مقدرتش أحدد الموقع — شغّل الـ GPS أو اختار مدينة", android.widget.Toast.LENGTH_LONG).show()
    }
    try {
        @Suppress("MissingPermission")
        LocationManagerCompat.getCurrentLocation(lm, provider, null as androidx.core.os.CancellationSignal?, ContextCompat.getMainExecutor(c), onLoc)
    } catch (_: SecurityException) {
    }
}

// ===================== الصلاحيات =====================

private data class Perm(val name: String, val why: String, val ok: Boolean, val fix: (Context) -> Unit)

private fun perms(c: Context): List<Perm> {
    val list = mutableListOf<Perm>()
    if (Build.VERSION.SDK_INT >= 33) list += Perm(
        "الإشعارات", "عشان إشعار الأذان",
        ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
    ) { (it as? ComponentActivity)?.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1) }
    if (Build.VERSION.SDK_INT >= 31) {
        val am = c.getSystemService(AlarmManager::class.java)
        list += Perm(
            "المنبّهات بالظبط",
            "عشان الأذان والقفل ييجوا في ميعادهم بالدقيقة. من غيرها ممكن يتأخروا كام دقيقة. «افتح الإعداد» ← فعّل «السماح بضبط المنبّهات والتذكيرات».",
            am.canScheduleExactAlarms(),
        ) {
            it.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${it.packageName}")))
        }
    }
    // ملحوظة 16: صلاحيات القفل بتتطلب بس لما القفل يكون شغال
    if (Prefs(c).lockMaster) list += Perm(
        "الوصول لبيانات الاستخدام",
        "عشان التطبيق يعرف أنهي تطبيق مفتوح وقت الصلاة (من غير ما يقرا أي حاجة جواه). لو ظهرت رسالة «تم منع التطبيق»: معلومات التطبيق ← ⋮ ← «السماح بالإعدادات المقيّدة».",
        usageOk(c),
    ) { it.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
    if (Prefs(c).lockMaster) list += Perm("الظهور فوق التطبيقات", "عشان شاشة «وقت الصلاة» تغطي التطبيق المفتوح", Settings.canDrawOverlays(c)) {
        it.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${it.packageName}")))
    }
    val pm = c.getSystemService(PowerManager::class.java)
    list += Perm(
        "البطارية من غير قيود",
        "عشان الموبايل مايقفلش التطبيق في الخلفية. في Honor كمان: الإعدادات ← البطارية ← تشغيل التطبيقات ← حيّ على الصلاة ← اقفل «الإدارة التلقائية» وفعّل التلاتة.",
        pm.isIgnoringBatteryOptimizations(c.packageName),
    ) { it.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
    return list
}

private fun usageOk(c: Context): Boolean {
    val ops = c.getSystemService(AppOpsManager::class.java)
    @Suppress("DEPRECATION")
    val mode = if (Build.VERSION.SDK_INT >= 29) ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
    else ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
    return mode == AppOpsManager.MODE_ALLOWED
}

fun missingPermissions(c: Context) = perms(c).filter { !it.ok && it.name != "البطارية من غير قيود" }.map { it.name }

@Composable
private fun PermissionsPage(tick: Int, onDone: () -> Unit) {
    val c = LocalContext.current
    val pal = LocalPalette.current
    val list = remember(tick) { perms(c) }
    SubPage("الصلاحيات", null) {
        Note(
            if (Prefs(c).lockMaster) "التطبيق محتاج الصلاحيات دي عشان الأذان ويقفل التطبيقات وقت الصلاة. كل حاجة بتفضل على موبايلك، ومفيش أي بيانات بتتبعت لأي مكان."
            else "الصلاحيات دي عشان الأذان والتنبيه ييجوا في ميعادهم. قفل التطبيقات وقت الصلاة اختياري ومقفول، وتقدر تشغّله من الإعدادات. كل حاجة بتفضل على موبايلك، ومفيش أي بيانات بتتبعت لأي مكان."
        )
        list.forEach { p ->
            HCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(p.name, Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(if (p.ok) "✓" else "✗", color = if (p.ok) pal.primary else Color(0xFFB0563F), fontSize = 18.sp)
                }
                Note(p.why)
                if (!p.ok) Text("افتح الإعداد", Modifier.clickable { p.fix(c) }.padding(top = 4.dp), color = pal.primary, fontWeight = FontWeight.Bold)
            }
        }
        PrimaryButton("كمّل", onDone)
        Spacer(Modifier.height(24.dp))
    }
}

// ===================== المدينة (أول تشغيل) =====================

/** ملحوظة 21: خطوة «انت في أنهي مدينة؟» بعد الصلاحيات في أول تشغيل. القاهرة متعلّمة افتراضيًا، والموقع اختياري. */
@Composable
private fun CityPage(prefs: Prefs, onDone: () -> Unit) {
    val c = LocalContext.current
    val pal = LocalPalette.current
    var city by remember { mutableStateOf(prefs.cityName) }
    fun saved() { city = prefs.cityName; Scheduler.rescheduleAll(c) }
    val locPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) locate(c, prefs) { saved() } }
    BackHandler { }
    SubPage("انت في أنهي مدينة؟", null) {
        Note("عشان مواعيد الصلاة والأذان تبقى مظبوطة عندك. لو مش في القاهرة اختار مدينتك — الفرق ممكن يوصل لدقايق. وتقدر تغيّرها بعدين من الإعدادات.")
        HCard(padding = 12.dp) {
            PlaceTile("استخدم موقعي", if (city.startsWith("موقعي")) "اتحدد ✓" else "اختياري — مرة واحدة، من غير نت", Modifier.fillMaxWidth()) {
                if (ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) locate(c, prefs) { saved() }
                else locPerm.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
        }
        HCard(padding = 12.dp) {
            Cities.ALL.forEach { ct ->
                val on = ct.name == city
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (on) pal.soft else Color.Transparent)
                        .clickable { prefs.cityName = ct.name; prefs.lat = ct.lat; prefs.lng = ct.lng; saved() }
                        .padding(vertical = 10.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(ct.name, Modifier.weight(1f), fontSize = 17.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
                    if (on) Text("✓", color = pal.primary, fontSize = 18.sp)
                }
            }
        }
        PrimaryButton("كمّل — ${city}", onDone)
        Spacer(Modifier.height(24.dp))
    }
}

// ===================== تجربة الحساس =====================

@Composable
private fun SensorTestPage(prefs: Prefs, onDone: () -> Unit) {
    val c = LocalContext.current
    val pal = LocalPalette.current
    BackHandler(onBack = onDone)
    var tick by remember { mutableIntStateOf(0) }
    val counter = remember { com.hayyalasalah.lock.SujudCounter(2) }
    var count by remember { mutableIntStateOf(0) }
    val hub = remember {
        var h: com.hayyalasalah.lock.SensorHub? = null
        h = com.hayyalasalah.lock.SensorHub(c) {
            val hh = h ?: return@SensorHub
            if (counter.onSample(System.currentTimeMillis(), hh.near, hh.stable)) count = counter.count
            tick++
        }
        h
    }
    DisposableEffect(Unit) { hub.start(); onDispose { hub.stop() } }
    LaunchedEffect(Unit) {
        while (true) { kotlinx.coroutines.delay(250); if (counter.onSample(System.currentTimeMillis(), hub.near, hub.stable)) count = counter.count; tick++ }
    }
    val t = tick
    val glow = !hub.proxEverChanged && hub.light != null
    val activity = c as? ComponentActivity
    DisposableEffect(glow) {
        activity?.window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = if (glow) 0.6f else android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE } }
        onDispose { activity?.window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE } } }
    }
    SubPage("تجربة حساس السجود", onDone) {
        if (!hub.hasAny) {
            Note("الموبايل ده مافيهوش حساس قرب ولا إضاءة. الفتح هيبقى بعد أقل وقت للصلاة وزرار «صليت».")
            PrimaryButton("تمام") { prefs.sensorWorks = false; onDone() }
            return@SubPage
        }
        Text("حط الموبايل على الأرض والشاشة لفوق، واسجد سجدتين وجبهتك فوق أعلى الشاشة (مكان الكاميرا الأمامية).", textAlign = TextAlign.Center, fontSize = 16.sp, lineHeight = 26.sp, modifier = Modifier.fillMaxWidth())
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.size(120.dp).clip(RoundedCornerShape(60.dp)).background(if (hub.near) Hayya.Gold else pal.soft), contentAlignment = Alignment.Center) {
                Text(if (hub.near) "قريب" else "بعيد", fontSize = 20.sp, color = if (hub.near) Color.White else pal.ink)
            }
        }
        Text(if (hub.stable) "الموبايل ثابت ✓" else "ثبّت الموبايل على الأرض", color = if (hub.stable) pal.primary else Hayya.Gold, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        Text("$count من 2 سجدات", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = pal.primary, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        HCard {
            Text("قراءات الحساسات", fontWeight = FontWeight.Bold, color = pal.primary, fontSize = 14.sp)
            Text("القرب: " + (hub.proximity?.let { "${hub.proxValue ?: "—"} من ${it.maximumRange}" + if (hub.proxEverChanged) " ✓ بيتغير" else " (لسه مااتغيرش)" } ?: "مش موجود"), fontSize = 13.sp)
            Text("الإضاءة: " + (hub.light?.let { "%.0f لوكس — العادي %.0f — يعدّ من %.0f".format(java.util.Locale.US, hub.lux ?: 0f, hub.lightDip.baseline ?: 0f, hub.lightDip.threshold ?: 0f) + if (hub.lightDip.near) " (قرب)" else "" } ?: "مش موجود"), fontSize = 13.sp)
            Text("الميل: %.1f (لازم فوق 7.5 والموبايل مفرود)".format(java.util.Locale.US, hub.z), fontSize = 13.sp)
            if (t < 0) Text("")
        }
        if (count >= 2) {
            Text("العدّ شغال على موبايلك ✓", color = pal.primary, fontSize = 17.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            PrimaryButton("تمام") { prefs.sensorWorks = true; onDone() }
        } else {
            LinkRow("مش بيعدّ — استخدم زرار «صليت» بداله", color = pal.muted) { prefs.sensorWorks = false; onDone() }
            LinkRow("بعدين", color = pal.muted, onClick = onDone)
        }
    }
}

// ===================== التطبيقات المسموحة والسجل =====================

@Composable
private fun AppsPage(prefs: Prefs, back: () -> Unit) {
    val c = LocalContext.current
    BackHandler(onBack = back)
    val apps = remember {
        val pm = c.packageManager
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .filter { it.first != c.packageName }.distinctBy { it.first }.sortedBy { it.second }
    }
    var allowed by remember { mutableStateOf(prefs.allowedApps) }
    SubPage("المسموح وقت القفل", back) {
        Note("الاتصال والرسايل والشاشة الرئيسية مسموحين على طول. اختار أي تطبيق تاني ضروري (المصحف، الخرايط وانت سايق...).")
        HCard(padding = 8.dp) {
            apps.forEach { (pkg, label) ->
                Row(Modifier.fillMaxWidth().clickable {
                    allowed = if (pkg in allowed) allowed - pkg else allowed + pkg; prefs.allowedApps = allowed
                }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = pkg in allowed, onCheckedChange = { on -> allowed = if (on) allowed + pkg else allowed - pkg; prefs.allowedApps = allowed })
                    Text(label, fontSize = 15.sp)
                }
            }
        }
    }
}

@Composable
private fun LogPage(prefs: Prefs, back: () -> Unit) {
    BackHandler(onBack = back)
    SubPage("سجل الفتح", back) {
        val logs = prefs.logs()
        HCard {
            if (logs.isEmpty()) Note("لسه مفيش")
            logs.forEach { Text(it, fontSize = 14.sp) }
        }
    }
}

// ===================== طريقة الحساب =====================

@Composable
private fun MethodPicker(prefs: Prefs, changed: () -> Unit) {
    val pal = LocalPalette.current
    var open by remember { mutableStateOf(false) }
    LinkRow("طريقة الحساب", "${prefs.method.label} — العصر ${if (prefs.hanafiAsr) "حنفي" else "شافعي"}") { open = true }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        confirmButton = { TextButton(onClick = { open = false }) { Text("تمام") } },
        title = { Text("طريقة الحساب") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                com.hayyalasalah.prayer.Method.entries.forEach { m ->
                    Row(Modifier.fillMaxWidth().clickable { prefs.method = m; changed() }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = prefs.method == m, onClick = { prefs.method = m; changed() })
                        Column {
                            Text(m.label, fontSize = 15.sp)
                            Text(m.detail, fontSize = 12.sp, color = pal.muted)
                        }
                    }
                }
                ToggleRow("العصر على المذهب الحنفي", prefs.hanafiAsr, "الشافعي (الافتراضي في مصر): ظل المثل. الحنفي: ظل المثلين") { prefs.hanafiAsr = it; changed() }
            }
        },
    )
}

/** ملحوظة 9: نص قيمة «القفل بعد الأذان بـ». */
fun delayLabel(m: Int) = if (m == 0) "مع الأذان" else "$m دقيقة"

private fun strictToast(c: Context) =
    android.widget.Toast.makeText(c, "وضع الالتزام شغال: مسموح بس اللي يشدّ القفل", android.widget.Toast.LENGTH_LONG).show()

/** خطوة عدّاد مع حدودها، وفي وضع الالتزام بيرفض اللي يخفّف القفل. */
private fun lockStep(c: Context, prefs: Prefs, value: Int, d: Int, lo: Int, hi: Int, looserWhenUp: Boolean, set: (Int) -> Unit) {
    val next = com.hayyalasalah.data.LockTimes.step(value, d, lo, hi, prefs.strict(), looserWhenUp)
    if (next == null) strictToast(c) else if (next != value) set(next)
}

/** ملحوظة 10: مصدر الأذان الجاهز ورخصته. */
const val ADHAN_SOURCE = "الأذان الجاهز: «Adhan Recordings from Doha, Qatar» على archive.org (تسجيلات 2013–2014)، وعليها علامة Public Domain Mark 1.0 (ملكية عامة). اسم المؤذن مش مكتوب في المصدر. الملف اتضغط عشان المساحة بس، من غير أي تعديل في الأذان."


@Composable
private fun BackgroundPhoto(res: Int, bg: Color) {
    val painter = androidx.compose.ui.res.painterResource(res)
    val ratio = painter.intrinsicSize.let { if (it.width > 0f && it.height > 0f) it.width / it.height else 0.75f }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth().aspectRatio(ratio)) {
            androidx.compose.foundation.Image(
                painter, null, Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.FillWidth,
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(0f to bg, 0.14f to Color.Transparent, 0.86f to Color.Transparent, 1f to bg),
                ),
            )
        }
    }
}

/** صفحة الترحيب: صدقة جارية — بتظهر مرة واحدة بس، وصورة الوالد واضحة في النص. الدعاء: صحيح مسلم (963). */
@Composable
private fun WelcomePage(onStart: () -> Unit) {
    val deep = Hayya.EmeraldDeep
    Box(
        Modifier.fillMaxSize().background(deep)
            .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { },
    ) {
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(com.hayyalasalah.R.drawable.father_bg), null, Modifier.fillMaxSize(),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to deep.copy(alpha = 0.88f), 0.2f to deep.copy(alpha = 0.25f), 0.35f to Color.Transparent,
                    0.56f to Color.Transparent, 0.72f to deep.copy(alpha = 0.82f), 1f to deep.copy(alpha = 0.97f),
                ),
            ),
        )
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 22.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(58.dp).background(Hayya.Emerald, RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.foundation.Image(
                        androidx.compose.ui.res.painterResource(com.hayyalasalah.R.drawable.logo_mark), null, Modifier.size(46.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("حيّ على الصلاة", color = Hayya.GoldLight, fontSize = 30.sp, fontWeight = FontWeight.Black)
                    Text("مجاني لوجه الله · بدون إعلانات", color = Hayya.Cream, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.weight(1f))
            Text("هذا التطبيق صدقة جارية على روح المرحوم", color = Hayya.Cream, fontSize = 14.sp, textAlign = TextAlign.Center)
            Text("الحاج عبدالمنعم حسين عبدالوهاب", color = Hayya.GoldLight, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text("اللَّهُمَّ اغْفِرْ لَهُ وَارْحَمْهُ، وَعَافِهِ وَاعْفُ عَنْهُ", color = Color.White, fontSize = 19.sp, lineHeight = 32.sp, textAlign = TextAlign.Center)
            Text("رواه مسلم (963)", color = Hayya.Cream, fontSize = 11.sp)
            Spacer(Modifier.height(10.dp))
            Text("لا تنسَه من دعائك 🤍", color = Hayya.GoldLight, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Hayya.Emerald)
                    .border(1.dp, Hayya.Gold, RoundedCornerShape(16.dp)).clickable(onClick = onStart).padding(vertical = 13.dp),
                contentAlignment = Alignment.Center,
            ) { Text("ابدأ", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        }
    }
}
