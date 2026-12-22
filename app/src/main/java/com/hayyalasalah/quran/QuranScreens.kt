package com.hayyalasalah.quran

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hayyalasalah.ui.*
import kotlinx.coroutines.delay

/** المصحف محمّل؟ لو لسه، بيعرض «بيحمّل» لحظة. */
@Composable
fun rememberQuran(): QuranData? {
    val c = LocalContext.current
    val s by produceState(QuranRepo.cached()) { value = QuranRepo.get(c) }
    return s
}

private enum class Index(val label: String) { SURAS("السور"), JUZ("الأجزاء"), HIZB("الأحزاب"), FAV("المفضلة") }

// ===================== تبويب القرآن =====================

@Composable
fun QuranHome(open: (page: Int, mark: Int?) -> Unit, onSearch: () -> Unit) {
    val c = LocalContext.current
    val pal = LocalPalette.current
    val qp = remember { QuranPrefs(c) }
    val q = rememberQuran()
    var r by remember { mutableIntStateOf(0) }
    var index by remember { mutableStateOf(Index.SURAS) }
    SubPage("القرآن الكريم", null, hero = com.hayyalasalah.R.drawable.bg_kaaba) {
        if (q == null) { Note("بيفتح المصحف..."); return@SubPage }
        val rr = r
        // كمّل
        HCard {
            if (qp.lastPage > 0) {
                val g = if (qp.lastAyah >= 0) qp.lastAyah else q.pageRange(qp.lastPage).first
                val s = q.suraOf(g)
                Text("كمّل القراءة", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Note("سورة ${s.name}" + (if (qp.lastAyah >= 0) " — آية ${q.ayaOf(g)}" else "") + " — صفحة ${if (qp.lastAyah >= 0) q.pageOf(g) else qp.lastPage}")
                Spacer(Modifier.height(4.dp))
                PrimaryButton("كمّل") { open(if (qp.lastAyah >= 0) q.pageOf(g) else qp.lastPage, if (qp.lastAyah >= 0) g else null) }
            } else {
                Text("المصحف كامل من غير نت", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Note("اختار سورة أو جزء من تحت. التطبيق هيفتكر آخر صفحة قريتها.")
                PrimaryButton("ابدأ من الفاتحة") { open(1, null) }
            }
        }
        HCard(padding = 10.dp) { LinkRow("بحث في القرآن", "اكتب كلمة أو أكتر من الآية") { onSearch() } }
        WirdCard(qp, rr, changed = { r++ }, open = { open(it, null) })

        Chips(Index.entries.toList(), index, { it.label }) { index = it }
        when (index) {
            Index.SURAS -> {
                val fav = qp.favSuras()
                q.suras.forEach { s ->
                    SuraRow(s, q.pageOf(s.start), s.index in fav, onStar = { qp.toggleFavSura(s.index); r++ }) { open(q.pageOf(s.start), null) }
                }
            }
            Index.JUZ -> q.juz.forEachIndexed { i, g ->
                val s = q.suraOf(g)
                IndexRow("${i + 1}", "الجزء ${i + 1}", "${s.name} ${q.ayaOf(g)} — صفحة ${q.pageOf(g)}") { open(q.pageOf(g), null) }
            }
            Index.HIZB -> (0 until 60).forEach { h ->
                val g = q.quarters[h * 4]
                val s = q.suraOf(g)
                HCard(padding = 12.dp) {
                    Row(Modifier.fillMaxWidth().clickable { open(q.pageOf(g), null) }, verticalAlignment = Alignment.CenterVertically) {
                        NumberBadge("${h + 1}")
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text("الحزب ${h + 1}", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text("${s.name} ${q.ayaOf(g)} — صفحة ${q.pageOf(g)}", fontSize = 12.sp, color = pal.muted)
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("¼", "½", "¾").forEachIndexed { k, lbl ->
                            val gq = q.quarters[h * 4 + k + 1]
                            Text(
                                "$lbl  ${q.suraOf(gq).name} ${q.ayaOf(gq)}",
                                Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(pal.soft).clickable { open(q.pageOf(gq), gq) }.padding(6.dp),
                                fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            Index.FAV -> {
                val fs = qp.favSuras().sorted(); val fa = qp.favAyat().sorted()
                if (fs.isEmpty() && fa.isEmpty()) Note("مفيش مفضلة لسه. دوس ☆ جنب السورة، أو دوس على أي آية في المصحف واختار «للمفضلة».")
                fs.forEach { i -> val s = q.suras[i - 1]; SuraRow(s, q.pageOf(s.start), true, onStar = { qp.toggleFavSura(i); r++ }) { open(q.pageOf(s.start), null) } }
                fa.forEach { g ->
                    IndexRow("★", "${q.suraOf(g).name} — آية ${q.ayaOf(g)}", q.text[g].take(60) + "…", quran = true) { open(q.pageOf(g), g) }
                }
            }
        }
        Sources()
        if (rr < 0) Text("")
        Spacer(Modifier.height(90.dp))
    }
}

@Composable
private fun WirdCard(qp: QuranPrefs, rr: Int, changed: () -> Unit, open: (Int) -> Unit) {
    val pal = LocalPalette.current
    HCard {
        ToggleRow("الورد اليومي", qp.wirdOn, "اختياري — عدد صفحات كل يوم، والتطبيق يفتكر وصلت لفين") { qp.wirdOn = it; changed() }
        if (!qp.wirdOn) return@HCard
        Text("كام صفحة في اليوم؟", fontSize = 13.sp, color = pal.muted)
        Chips(listOf(1, 2, 4, 10, 20), qp.wirdPages, { "$it" }) { qp.wirdPages = it; changed() }
        val days = (QuranData.PAGES + qp.wirdPages - 1) / qp.wirdPages
        Note("ختمة كل $days يوم تقريبًا.")
        val w = qp.wirdToday()
        if (qp.wirdDoneToday()) {
            Text("✓ ورد النهارده خلص — تقبّل الله", color = pal.primary, fontWeight = FontWeight.SemiBold)
            Text("رجّعه (لو دوست بالغلط)", Modifier.clickable { qp.undoWird(); changed() }.padding(vertical = 4.dp), color = pal.muted, fontSize = 12.sp)
        } else {
            Text("ورد النهارده: من صفحة ${w.first} لصفحة ${w.last}", fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("اقرأ", Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(pal.primary).clickable { open(w.first) }.padding(vertical = 9.dp), color = Color.White, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
                Text("خلّصته ✓", Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(pal.soft).clickable { qp.markWirdDone(); changed() }.padding(vertical = 9.dp), textAlign = TextAlign.Center)
            }
        }
        if (rr < 0) Text("")
    }
}

@Composable
private fun NumberBadge(t: String) {
    Box(Modifier.size(38.dp).border(1.5.dp, Hayya.Gold, CircleShape), contentAlignment = Alignment.Center) {
        Text(t, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = LocalPalette.current.primary)
    }
}

@Composable
private fun SuraRow(s: Sura, page: Int, fav: Boolean, onStar: () -> Unit, onClick: () -> Unit) {
    val pal = LocalPalette.current
    HCard(padding = 12.dp) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
            NumberBadge("${s.index}")
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text("سورة ${s.name}", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text("${if (s.meccan) "مكية" else "مدنية"} · ${s.ayas} آية · صفحة $page", fontSize = 12.sp, color = pal.muted)
            }
            Text(if (fav) "★" else "☆", Modifier.clip(CircleShape).clickable(onClick = onStar).padding(8.dp), fontSize = 22.sp, color = Hayya.Gold)
        }
    }
}

@Composable
private fun IndexRow(badge: String, title: String, sub: String, quran: Boolean = false, onClick: () -> Unit) {
    val pal = LocalPalette.current
    HCard(padding = 12.dp) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
            NumberBadge(badge)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(sub, fontSize = if (quran) 15.sp else 12.sp, color = pal.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = if (quran) TextStyle(fontFamily = AmiriQuran) else TextStyle.Default)
            }
        }
    }
}

/** مصدر النص والخط — شرط من شروط نشر نص تنزيل. */
@Composable
fun Sources() {
    val c = LocalContext.current
    val pal = LocalPalette.current
    HCard {
        Text("المصدر", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Note("نص المصحف: مشروع تنزيل (Tanzil Project) — النص العثماني، الإصدار 1.1، برخصة Creative Commons Attribution 3.0. النص منقول زي ما هو من غير أي تعديل.")
        Text("tanzil.net", Modifier.clickable { runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://tanzil.net")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }.padding(vertical = 4.dp),
            color = pal.primary, fontWeight = FontWeight.SemiBold)
        Note("صفحات المصحف: مرسومة بخطوط مجمع الملك فهد لطباعة المصحف الشريف (مصحف المدينة)، وترتيب السطور من مشروع mushaf-layout. والبحث وأسماء السور من نص تنزيل.")
        Note("خط أسماء السور والبحث: Amiri Quran، تصميم خالد حسني، برخصة SIL Open Font License 1.1.")
        Note("السبحة — تمام المائة بعد 33 تسبيحة و33 تحميدة و33 تكبيرة: «لا إله إلا الله وحده لا شريك له، له الملك وله الحمد وهو على كل شيء قدير» — صحيح مسلم 597، عن أبي هريرة رضي الله عنه.")
        Note(com.hayyalasalah.ui.ADHAN_SOURCE)
    }
}

// ===================== القراءة =====================

@Composable
fun QuranReader(startPage: Int, mark: Int?, back: () -> Unit) {
    val c = LocalContext.current
    val pal = LocalPalette.current
    val qp = remember { QuranPrefs(c) }
    val q = rememberQuran()
    BackHandler(onBack = back)
    // الشاشة ماتطفيش وانت بتقرا (من غير أي صلاحية)
    val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    if (q == null) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("بيفتح المصحف...") }; return }
    if (qp.mode == QuranPrefs.TEXT) { QuranTextReader(q, qp, startPage, mark, back); return }

    val pager = rememberPagerState(initialPage = (startPage - 1).coerceIn(0, q.pageCount - 1)) { q.pageCount }
    LaunchedEffect(pager.currentPage) { qp.lastPage = pager.currentPage + 1 }
    // لون الصفحة الرمادي البيج المريح للعين (وفي الوضع الليلي نسخة غامقة منه)
    val paper = if (pal.dark) Color(0xFF2A2924) else Color(0xFFADAB9F)
    val ink = if (pal.dark) Color(0xFFD6D1C4) else Color(0xFF151515)

    Column(Modifier.fillMaxSize().background(paper).statusBarsPadding().navigationBarsPadding()) {
        val first = q.pageRange(pager.currentPage + 1).first
        Row(Modifier.fillMaxWidth().background(Hayya.EmeraldDeep).padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundGlyphButton(Glyph.BACK, Modifier.clickable(onClick = back))
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text("سورة ${q.suraOf(first).name}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text("الجزء ${arDigits(q.juzOf(first))} · الحزب ${arDigits(q.hizbOf(first))}", color = Hayya.GoldLight, fontSize = 12.sp)
            }
            SmallBtn("🔖") {
                qp.lastAyah = first
                Toast.makeText(c, "اتحفظت الصفحة دي، و«كمّل» هيفتح هنا", Toast.LENGTH_SHORT).show()
            }
        }
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), beyondViewportPageCount = 1) { idx ->
            MushafImage(idx + 1, ink, q)
        }
        Text(arDigits(pager.currentPage + 1), Modifier.fillMaxWidth().padding(vertical = 4.dp), textAlign = TextAlign.Center, color = ink.copy(alpha = 0.7f), fontSize = 14.sp)
    }
}

@Composable
private fun SmallBtn(t: String, size: Int = 14, onClick: () -> Unit) {
    Box(Modifier.size(38.dp).clip(CircleShape).background(Hayya.Paper.copy(alpha = 0.95f)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(t, color = Hayya.Emerald, fontWeight = FontWeight.Bold, fontSize = size.sp)
    }
}

/**
 * صفحة المصحف كصورة زي المطبوع (604 صفحة جوه البرنامج)، والكلام بيتلوّن بلون [ink].
 * الصور WebP من غير فقد (شفافية 8-bit، صيغة أندرويد بيفتحها من أول إصدار). بنجرب ImageDecoder الأول
 * (أندرويد 9+) وبعدين BitmapFactory، ولو الاتنين فشلوا على تليفون معيّن بيظهر نص الصفحة
 * بالرسم العثماني بدل ما الصفحة تفضل فاضية.
 */
@Composable
private fun MushafImage(page: Int, ink: Color, q: QuranData) {
    val c = LocalContext.current
    val state by produceState<Any?>(Unit, page) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { loadMushafPage(c, page) } ?: false
    }
    Box(Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
        when (val v = state) {
            is androidx.compose.ui.graphics.ImageBitmap -> androidx.compose.foundation.Image(
                v, "صفحة $page", Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(ink, androidx.compose.ui.graphics.BlendMode.SrcIn),
            )
            false -> MushafText(page, ink, q)
            else -> Unit
        }
    }
}

internal fun loadMushafPage(c: android.content.Context, page: Int): androidx.compose.ui.graphics.ImageBitmap? {
    val name = "mushaf/p%03d.webp".format(page)
    if (android.os.Build.VERSION.SDK_INT >= 28) runCatching {
        val src = android.graphics.ImageDecoder.createSource(c.assets, name)
        return android.graphics.ImageDecoder.decodeBitmap(src) { d, _, _ ->
            d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
        }.asImageBitmap()
    }
    return runCatching {
        val o = android.graphics.BitmapFactory.Options().apply {
            inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
            inScaled = false
        }
        c.assets.open(name).use { android.graphics.BitmapFactory.decodeStream(it, null, o) }?.asImageBitmap()
    }.getOrNull()
}

/** احتياطي: نص آيات الصفحة بالرسم العثماني لو الصورة ماتفتحتش. */
@Composable
private fun MushafText(page: Int, ink: Color, q: QuranData) {
    val range = q.pageRange(page)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp)) {
        item {
            Text(
                range.joinToString(" ") { g -> joinMarks(q.text[g]) + " ﴿" + arDigits(q.ayaOf(g)) + "﴾" },
                fontFamily = AmiriQuran, fontSize = 22.sp, lineHeight = 44.sp, color = ink,
                textAlign = TextAlign.Justify, modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

// ===================== خط كبير (ملحوظة 6 و7) =====================

/**
 * المصحف بخط كبير: الآيات سطور ورا بعض من فوق لتحت، بحجم بيتغير من «أ» الصغيرة والكبيرة.
 * التمرير التلقائي بيطلّع الكلام لفوق لوحده بـ3 سرعات، وأول لمسة للشاشة بتوقفه.
 */
@Composable
private fun QuranTextReader(q: QuranData, qp: QuranPrefs, startPage: Int, mark: Int?, back: () -> Unit) {
    val c = LocalContext.current
    val pal = LocalPalette.current
    val blocks = remember(q) { q.textBlocks() }
    val start = remember(blocks) {
        mark?.let { m -> blocks.indexOfFirst { it is TextBlock.Ayat && m in it.from..it.to } }?.takeIf { it >= 0 }
            ?: blocks.indexOfFirst { it.page == startPage }.coerceAtLeast(0)
    }
    val list = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = start)
    var fs by remember { mutableIntStateOf(qp.fontSize) }
    var speed by remember { mutableIntStateOf(qp.scrollSpeed) }
    var playing by remember { mutableStateOf(false) }
    val cur = blocks[list.firstVisibleItemIndex.coerceIn(0, blocks.size - 1)]
    val curFirst = when (cur) { is TextBlock.Ayat -> cur.from; is TextBlock.Title -> cur.sura.start }
    LaunchedEffect(cur.page) { qp.lastPage = cur.page }
    val paper = if (pal.dark) Color(0xFF2A2924) else Color(0xFFADAB9F)
    val ink = if (pal.dark) Color(0xFFD6D1C4) else Color(0xFF151515)
    val density = androidx.compose.ui.platform.LocalDensity.current

    LaunchedEffect(playing, speed) {
        if (!playing) return@LaunchedEffect
        // سرعة الطلوع: بطيء / وسط / سريع (dp في الثانية)
        val perSec = with(density) { listOf(8, 14, 22)[speed].dp.toPx() }
        list.scroll {
            var last = androidx.compose.runtime.withFrameNanos { it }
            while (list.canScrollForward) {
                val now = androidx.compose.runtime.withFrameNanos { it }
                scrollBy(perSec * (now - last) / 1_000_000_000f)
                last = now
            }
        }
        playing = false
    }

    Column(Modifier.fillMaxSize().background(paper).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().background(Hayya.EmeraldDeep).padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundGlyphButton(Glyph.BACK, Modifier.clickable(onClick = back))
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text("سورة ${q.suraOf(curFirst).name}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1)
                Text("الجزء ${arDigits(q.juzOf(curFirst))} · صفحة ${arDigits(cur.page)}", color = Hayya.GoldLight, fontSize = 12.sp)
            }
            SmallBtn("أ", 12) { fs = (fs - 2).coerceAtLeast(QuranPrefs.MIN_FONT); qp.fontSize = fs }
            Spacer(Modifier.width(6.dp))
            SmallBtn("أ", 19) { fs = (fs + 2).coerceAtMost(QuranPrefs.MAX_FONT); qp.fontSize = fs }
            Spacer(Modifier.width(6.dp))
            SmallBtn("🔖") {
                qp.lastAyah = curFirst
                Toast.makeText(c, "اتحفظ المكان ده، و«كمّل» هيفتح هنا", Toast.LENGTH_SHORT).show()
            }
        }
        Box(
            Modifier.weight(1f).fillMaxWidth().pointerInput(Unit) {
                // أي لمسة للشاشة بتوقف التمرير التلقائي (والسحب بالإيد شغال عادي)
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    playing = false
                }
            },
        ) {
            LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                items(blocks.size) { i ->
                    when (val b = blocks[i]) {
                        is TextBlock.Title -> SuraTitle(b, fs, ink)
                        is TextBlock.Ayat -> Text(
                            buildAnnotatedString {
                                for (g in b.from..b.to) {
                                    if (g == mark) withStyle(SpanStyle(background = Hayya.Gold.copy(alpha = 0.35f))) { append(q.displayText(g)) }
                                    else append(q.displayText(g))
                                    append(" ﴿" + arDigits(q.ayaOf(g)) + "﴾ ")
                                }
                            },
                            fontFamily = AmiriQuran, fontSize = fs.sp, lineHeight = (fs * 1.9f).sp, color = ink,
                            textAlign = TextAlign.Justify, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        )
                    }
                }
            }
        }
        AutoScrollBar(playing, speed, onPlay = { playing = !playing }, onSpeed = { speed = it; qp.scrollSpeed = it })
    }
}

@Composable
private fun SuraTitle(b: TextBlock.Title, fs: Int, ink: Color) {
    Column(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "سورة ${b.sura.name}",
            Modifier.fillMaxWidth().border(1.5.dp, Hayya.Gold, RoundedCornerShape(14.dp)).padding(vertical = 6.dp),
            fontFamily = AmiriQuran, fontSize = (fs + 2).sp, color = ink, textAlign = TextAlign.Center,
        )
        b.bismillah?.let {
            Text(it, Modifier.padding(top = 8.dp), fontFamily = AmiriQuran, fontSize = fs.sp, lineHeight = (fs * 1.9f).sp, color = ink, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun AutoScrollBar(playing: Boolean, speed: Int, onPlay: () -> Unit, onSpeed: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).clip(RoundedCornerShape(26.dp))
            .background(Hayya.EmeraldDeep).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(52.dp).clip(CircleShape).background(Hayya.Gold).clickable(onClick = onPlay),
            contentAlignment = Alignment.Center,
        ) {
            if (playing) Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(2) { Box(Modifier.size(width = 5.dp, height = 20.dp).background(Color.White)) }
            } else Text("▶", color = Color.White, fontSize = 20.sp)
        }
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(if (playing) "بيتحرك لوحده" else "تمرير تلقائي", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 16.sp)
            Text(if (playing) "المس الشاشة يقف" else "دوس ▶ يبدأ", color = Hayya.GoldLight, fontSize = 11.sp, lineHeight = 14.sp)
        }
        listOf("بطيء", "وسط", "سريع").forEachIndexed { i, t ->
            Text(
                t,
                Modifier.padding(start = 3.dp).clip(RoundedCornerShape(16.dp))
                    .background(if (i == speed) Hayya.Gold else Color.White.copy(alpha = 0.12f))
                    .clickable { onSpeed(i) }.padding(horizontal = 8.dp, vertical = 6.dp),
                color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

// ===================== البحث =====================

@Composable
fun QuranSearch(open: (page: Int, mark: Int) -> Unit, back: () -> Unit) {
    val pal = LocalPalette.current
    val q = rememberQuran()
    BackHandler(onBack = back)
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Int>>(emptyList()) }
    LaunchedEffect(query, q) {
        if (q == null) return@LaunchedEffect
        delay(300)
        results = if (QuranData.normalize(query).length < 2) emptyList() else q.search(query)
    }
    Column(Modifier.fillMaxSize()) {
        PageHeader("بحث في القرآن", back)
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                placeholder = { Text("مثلًا: الحمد لله رب") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = {}),
                shape = RoundedCornerShape(18.dp),
            )
            Note(
                when {
                    q == null -> "بيفتح المصحف..."
                    QuranData.normalize(query).length < 2 -> "اكتب حرفين على الأقل. التشكيل مش لازم، وجزء من الكلمة كفاية، وأكتر من كلمة بأي ترتيب."
                    results.isEmpty() -> "مالقيتش. جرّب كلمة تانية — بعض الكلمات مكتوبة في المصحف بالرسم العثماني (زي «الصلوٰة»)."
                    results.size >= 300 -> "أول 300 آية — زوّد كلمة عشان تضيّق البحث."
                    else -> "لقيت ${results.size} آية"
                },
            )
        }
        if (q != null) LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(results) { g ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(pal.card).clickable { open(q.pageOf(g), g) }.padding(12.dp)) {
                    Text("${q.suraOf(g).name} — آية ${q.ayaOf(g)} — صفحة ${q.pageOf(g)}", fontSize = 12.sp, color = pal.primary, fontWeight = FontWeight.SemiBold)
                    Text(q.text[g], fontFamily = AmiriQuran, fontSize = 18.sp, lineHeight = 34.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
