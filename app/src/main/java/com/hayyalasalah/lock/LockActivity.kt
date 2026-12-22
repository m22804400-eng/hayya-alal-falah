package com.hayyalasalah.lock

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hayyalasalah.data.Prefs
import com.hayyalasalah.schedule.AdhanService
import com.hayyalasalah.ui.Hayya
import com.hayyalasalah.ui.HayyaTheme
import com.hayyalasalah.ui.Pattern
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sqrt

/** شاشة «وقت الصلاة»: بتغطي أي تطبيق لحد ما الصلاة تخلص (عدد السجدات + أقل وقت). */
class LockActivity : ComponentActivity() {
    private lateinit var prefs: Prefs
    private var counter: SujudCounter? = null
    private lateinit var hub: SensorHub

    private var count by mutableIntStateOf(0)
    private var moving by mutableStateOf(false)
    private var glow by mutableStateOf(false)
    private var now by mutableLongStateOf(System.currentTimeMillis())
    private var finished by mutableStateOf(false)
    private val fg get() = if (glow) Hayya.Ink else Hayya.Cream

    override fun onCreate(savedInstanceState: Bundle?) {
        // ملحوظة 20 (ب): العرض لحد حافة الشاشة زي MainActivity (أندرويد 15)، والأشرطة شفافة على الخلفية الغامقة
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) { override fun handleOnBackPressed() {} })
        hub = SensorHub(this) { feed(System.currentTimeMillis()) }
        val lock = prefs.lock
        if (lock == null) { finish(); return }
        counter = SujudCounter(lock.required)
        com.hayyalasalah.ui.Accents.load(this)
        setContent { HayyaTheme(dark = true) { Screen() } }
    }

    @Deprecated("API < 28: تأكيد قفل الشاشة للإيقاف المؤقت")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == LockPause.REQ && resultCode == RESULT_OK) { LockPause.pendingOk?.invoke(); LockPause.pendingOk = null }
    }

    override fun onResume() {
        super.onResume()
        shown = true
        if (prefs.lock == null && !finished) { finish(); return }
        // «من غير حساسات»: مفيش داعي نشغّل الحساسات ولا ننوّر الشاشة
        if (!prefs.noSensors) hub.start()
        brightness()
    }

    override fun onPause() {
        hub.stop()
        super.onPause()
    }

    // ملحوظة 28: الستارة فوق القفل مش بتخفيه (لسه ظاهر)، إنما الخروج منه بيخفيه
    override fun onStop() {
        shown = false
        super.onStop()
    }

    /** حساس القرب شغال: الشاشة غامقة وواطية. بيعدّ بالإضاءة: الشاشة فاتحة وسطوعها متوسط وثابت عشان انعكاسها على الجبهة يتحس. */
    private fun brightness() {
        val g = !finished && !hub.proxEverChanged && hub.light != null
        if (g != glow || finished) glow = g
        window.attributes = window.attributes.apply {
            screenBrightness = when { finished -> WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE; glow -> 0.6f; else -> 0.05f }
        }
    }

    private fun feed(t: Long) {
        val c = counter ?: return
        if (c.onSample(t, hub.near, hub.stable)) {
            count = c.count
            if (prefs.vibrateOnSujud) vibrate()
        }
        moving = c.moving
        val g = !finished && !hub.proxEverChanged && hub.light != null
        if (g != glow) brightness()
    }

    private fun vibrate() {
        val v = getSystemService(Vibrator::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) v.vibrate(VibrationEffect.createOneShot(40, 60)) else @Suppress("DEPRECATION") v.vibrate(40)
    }

    /** بعد الفتح بالسجود أو «صليت»: سؤال «هل أتممت الصلاة؟» (مايتسجلش من الحساسات لوحدها). */
    private var ask by mutableStateOf<Prefs.Lock?>(null)
    private var answered by mutableStateOf(false)

    /** الصلاة اللي القفل بتاعها اتفتح (عشان زرار «أذكار بعد الصلاة»). */
    private var doneLock by mutableStateOf<Prefs.Lock?>(null)

    private fun unlock(how: String, askIfPrayed: Boolean = false) {
        val lock = prefs.lock
        doneLock = lock
        if (lock != null && !lock.trial) prefs.log("${lock.prayer.label}: $how (${LockService.minutes(lock)} دقيقة)")
        if (askIfPrayed && lock != null && !lock.trial && prefs.trackingOn) ask = lock
        finished = true
        brightness()
        LockService.end(this)
    }

    @Composable
    private fun Screen() {
        val lock = prefs.lock
        var emergency by remember { mutableStateOf<Int?>(null) }
        var askMosque by remember { mutableStateOf(false) }
        var askPause by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            while (true) {
                now = System.currentTimeMillis()
                feed(now) // عشان مدة القرب والحركة تتحسب حتى لو الحساس ماغيّرش قيمته
                val c = counter
                val l = prefs.lock
                val pocketNow = l != null && prefs.pocketActive && prefs.sujudInsteadFor != l.startMs
                if (!pocketNow && !prefs.noSensors && !finished && c != null && l != null && SujudCounter.canUnlock(c, l.startMs, l.minMinutes, now)) unlock("اتفتح بالسجود (${c.count} سجدات)", askIfPrayed = true)
                if (emergency != null && l != null && !l.trial && prefs.strict(now)) emergency = null
                emergency?.let { s -> if (s <= 1) { emergency = null; unlock("خروج طوارئ") } else emergency = s - 1 }
                delay(if (emergency != null) 1_000 else 250)
            }
        }
        LaunchedEffect(finished, answered) {
            if (finished) { delay(if (ask != null && !answered) 60_000 else 4_000); finish() }
        }

        // الخلفية تحت الأشرطة، والمحتوى بعيد عنها (safeDrawingPadding)
        Box(Modifier.fillMaxSize().background(if (glow) GLOW_BG else Hayya.NightBg).safeDrawingPadding()) {
            Pattern(Modifier.fillMaxSize(), Hayya.Gold, alpha = 0.05f)
            if (finished) {
                Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("تقبّل الله", color = Hayya.Gold, fontSize = 40.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(16.dp))
                    Text("أستغفر الله، أستغفر الله، أستغفر الله\nاللهم أنت السلام ومنك السلام، تباركت يا ذا الجلال والإكرام",
                        color = fg, fontSize = 18.sp, textAlign = TextAlign.Center, lineHeight = 30.sp)
                    val a = ask
                    if (a != null && !answered) {
                        Spacer(Modifier.height(28.dp))
                        Text("هل أتممت صلاة ${a.prayer.label}؟", color = fg, fontSize = 18.sp)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            GoldButton("أيوه، سجّلها") {
                                val d = java.time.Instant.ofEpochMilli(a.adhanMs).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                                com.hayyalasalah.track.Tracker(this@LockActivity).mark(d, a.prayer, com.hayyalasalah.track.Tracker.Source.SUJUD)
                                answered = true
                            }
                            TextButton(onClick = { answered = true }) { Text("لأ", color = fg) }
                        }
                    } else if (a != null) Text("اتسجلت ✓", color = Hayya.Gold, fontSize = 15.sp, modifier = Modifier.padding(top = 20.dp))
                    // قرار المالك: زرار اختياري بيظهر بعد الفتح بس، ومابيغيّرش أي حاجة في القفل
                    if (doneLock?.trial == false) {
                        Spacer(Modifier.height(24.dp))
                        TextButton(onClick = {
                            com.hayyalasalah.ui.MainActivity.openAzkarAfter(this@LockActivity, doneLock!!.prayer)
                            finish()
                        }) { Text("أذكار بعد الصلاة ‹", color = Hayya.Gold, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
                    }
                }
                return@Box
            }
            if (lock == null) return@Box
            val c = counter
            // وضع الجيب شغال لو المستخدم اختاره واتعلم، وماضغطش «افتح بالسجود بدلًا من كده»
            var sujudInstead by remember { mutableStateOf(prefs.sujudInsteadFor == lock.startMs) }
            val pocketMode = prefs.pocketActive && !sujudInstead
            val noSensors = prefs.noSensors
            val sensorOk = !pocketMode && !noSensors && hub.hasAny && prefs.sensorWorks != false
            val elapsedMin = ((now - lock.startMs) / 60_000).toInt()
            // وضع الالتزام: مفيش طوارئ ولا مسجد ولا إيقاف مؤقت
            val strict = !lock.trial && prefs.strict(now)
            Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (lock.trial) "تجربة القفل" else "صلاة ${lock.prayer.label}", color = fg.copy(alpha = 0.7f), fontSize = 18.sp)
                Spacer(Modifier.height(8.dp))
                Text("حيّ على الصلاة", color = Hayya.Gold, fontSize = 42.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(14.dp))
                Text("﴿ إِنَّ الصَّلَاةَ كَانَتْ عَلَى الْمُؤْمِنِينَ كِتَابًا مَّوْقُوتًا ﴾", color = fg, fontSize = 19.sp, textAlign = TextAlign.Center, lineHeight = 32.sp)
                Spacer(Modifier.weight(1f))
                if (sensorOk && c != null) {
                    Text("حط الموبايل على السجادة مكان سجودك، والشاشة لفوق", color = fg, fontSize = 17.sp, textAlign = TextAlign.Center)
                    if (glow) Text("الشاشة منوّرة عشان حساس الإضاءة يعدّ السجود", color = Hayya.Ink, fontSize = 13.sp)
                    Spacer(Modifier.height(22.dp))
                    Dots(count, c.required)
                    Spacer(Modifier.height(12.dp))
                    Text("$count من ${c.required} سجدات", color = fg.copy(alpha = 0.8f), fontSize = 16.sp)
                    if (moving) Text("ثبّت الموبايل على الأرض", color = Hayya.Gold, fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp))
                    if (c.done) {
                        val left = lock.minMinutes - elapsedMin
                        if (left > 0) Text("الصلاة تمّت ✓ — هتتفتح بعد $left دقيقة", color = Hayya.Gold, fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp))
                    }
                    // وضع الالتزام: حماية لو الحساس ماعدّش السجود (عشان محدش يتحبس)
                    if (strict && !c.done && elapsedMin >= lock.minMinutes + STRICT_FALLBACK_MIN) {
                        Spacer(Modifier.height(14.dp))
                        Text("الحساس ماعدّش السجود؟", color = fg.copy(alpha = 0.7f), fontSize = 14.sp)
                        GoldButton("صليت ✓") { unlock("اتفتح بزرار صليت (الحساس ماعدّش — وضع الالتزام)", askIfPrayed = true) }
                    }
                } else if (pocketMode) {
                    // وضع الجيب (تجريبي): العدّ في الخدمة، والشاشة بتعرضه بس
                    val need = Pocket.sitsFor(lock.prayer.sujud / 2).let { if (lock.trial) 1 else it }
                    Text("حط الموبايل في جيب البنطلون وصلّي — التطبيقات هتفتح لوحدها بعد الصلاة", color = fg, fontSize = 17.sp, textAlign = TextAlign.Center)
                    Text("وضع الجيب (تجريبي)", color = fg.copy(alpha = 0.6f), fontSize = 13.sp)
                    Spacer(Modifier.height(14.dp))
                    Text("القعدات: ${prefs.pocketCount} من $need", color = Hayya.Gold, fontSize = 17.sp)
                    if (elapsedMin >= lock.minMinutes + 5) GoldButton("صليت ✓") { unlock("اتفتح بزرار صليت (وضع الجيب)", askIfPrayed = true) }
                    Spacer(Modifier.height(10.dp))
                    TextButton(onClick = { prefs.sujudInsteadFor = lock.startMs; sujudInstead = true; prefs.log("${lock.prayer.label}: اتحول للسجود بدل الجيب") }) {
                        Text("افتح بالسجود بدلًا من كده", color = fg.copy(alpha = 0.8f), fontSize = 15.sp)
                    }
                } else if (noSensors) {
                    // «من غير حساسات» (اختيار المستخدم): الموبايل بعيد، وزرار «صليت» بعد أقل وقت للصلاة
                    Text("حط الموبايل بعيد عنك وصلّي بخشوع", color = fg, fontSize = 17.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(14.dp))
                    if (elapsedMin >= lock.minMinutes) {
                        GoldButton("صليت ✓") { unlock("اتفتح بزرار صليت (من غير حساسات)", askIfPrayed = true) }
                    } else Text("زرار «صليت» هيظهر بعد ${lock.minMinutes - elapsedMin} دقيقة", color = Hayya.Gold, fontSize = 17.sp)
                } else {
                    // الموبايل مافيهوش حساس قرب أو التجربة فشلت: أقل وقت + زرار «صليت»
                    val need = lock.minMinutes + 2
                    if (elapsedMin >= need) {
                        GoldButton("صليت ✓") { unlock("اتفتح بزرار صليت", askIfPrayed = true) }
                    } else Text("زرار «صليت» هيظهر بعد ${need - elapsedMin} دقيقة", color = fg, fontSize = 17.sp)
                }
                Spacer(Modifier.weight(1f))
                // ملحوظة 8: «محتاج دقيقة» — دقيقتين من غير بصمة، مرة واحدة في الصلاة دي
                if (LockService.graceAllowed(prefs, lock, now)) {
                    TextButton(onClick = {
                        if (LockService.startGrace(this@LockActivity)) {
                            android.widget.Toast.makeText(this@LockActivity, "معاك دقيقتين، وبعدها القفل يرجع", android.widget.Toast.LENGTH_LONG).show()
                            // الشاشة الرئيسية، والشاشة دي تفضل في الخلفية بعدد السجدات زي ما هو
                            runCatching { startActivity(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        }
                    }) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("⏱ محتاج دقيقتين", color = Hayya.Gold, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text("التليفون يفتح دقيقتين — مرة واحدة في الصلاة دي", color = fg.copy(alpha = 0.6f), fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                if (strict) {
                    Text("🤲 وضع الالتزام شغال — الخروج بالصلاة بس", color = fg.copy(alpha = 0.6f), fontSize = 14.sp)
                } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { askMosque = true }) { Text("صليت في المسجد", color = fg.copy(alpha = 0.7f)) }
                    if (!lock.trial) TextButton(onClick = { askPause = true }) { Text("إيقاف مؤقت", color = fg.copy(alpha = 0.7f)) }
                    TextButton(onClick = { emergency = if (emergency == null) 60 else null }) {
                        Text(emergency?.let { "إلغاء الطوارئ ($it)" } ?: "طوارئ", color = fg.copy(alpha = 0.7f))
                    }
                }
            }
            if (askPause) com.hayyalasalah.ui.PauseDialog(prefs, onDismiss = { askPause = false }) { askPause = false; this@LockActivity.finish() }
            if (askMosque) {
                val until = lock.adhanMs + prefs.mosqueMinutes * 60_000L
                AlertDialog(
                    onDismissRequest = { askMosque = false },
                    title = { Text("صليت في المسجد؟") },
                    text = { Text(if (until <= now) "هتتفتح دلوقتي." else "التطبيقات هتتفتح الساعة ${AdhanService.time(until)} (بعد الأذان بـ ${prefs.mosqueMinutes} دقيقة).") },
                    confirmButton = {
                        TextButton(onClick = {
                            askMosque = false
                            // «صليت في المسجد» بيسجل الصلاة لوحده (قرار المالك)
                            if (!lock.trial && prefs.trackingOn) {
                                val d = java.time.Instant.ofEpochMilli(lock.adhanMs).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                                com.hayyalasalah.track.Tracker(this@LockActivity).mark(d, lock.prayer, com.hayyalasalah.track.Tracker.Source.MOSQUE)
                            }
                            if (until <= now) unlock("صليت في المسجد")
                            else {
                                prefs.lock = lock.copy(mosqueUntilMs = until)
                                LockService.refreshNotification(this@LockActivity)
                            }
                        }) { Text("أيوه") }
                    },
                    dismissButton = { TextButton(onClick = { askMosque = false }) { Text("لأ") } },
                )
            }
            prefs.lock?.mosqueUntilMs?.let { u ->
                Text("هتتفتح الساعة ${AdhanService.time(u)}", color = Hayya.Gold, fontSize = 15.sp,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp))
            }
        }
    }

    @Composable
    private fun Dots(done: Int, total: Int) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(total) { i ->
                Box(
                    Modifier.size(18.dp).clip(CircleShape)
                        .background(if (i < done) Hayya.Gold else Hayya.NightBg)
                        .border(1.5.dp, Hayya.Gold, CircleShape),
                )
            }
        }
    }

    companion object {
        /** ملحوظة 28: شاشة القفل ظاهرة دلوقتي ولا لأ */
        @Volatile var shown = false
        /** وضع الالتزام: «صليت ✓» بيظهر في وضع السجود لو الحساس ماعدّش بعد أقل وقت + الدقايق دي */
        const val STRICT_FALLBACK_MIN = 10
        fun open(c: Context) = c.startActivity(android.content.Intent(c, LockActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

private val GLOW_BG = androidx.compose.ui.graphics.Color(0xFFFFFDF6)

@Composable
fun GoldButton(text: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp)).background(Hayya.Gold).padding(horizontal = 18.dp),
    ) { Text(text, color = Hayya.NightBg, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
}
