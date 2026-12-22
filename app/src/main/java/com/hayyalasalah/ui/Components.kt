package com.hayyalasalah.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** كارت عاجي بحواف مدوّرة وظل خفيف. */
@Composable
fun HCard(modifier: Modifier = Modifier, bg: Color? = null, padding: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    val pal = LocalPalette.current
    Column(
        modifier.fillMaxWidth().shadow(3.dp, RoundedCornerShape(22.dp), ambientColor = Hayya.EmeraldDeep.copy(alpha = 0.15f), spotColor = Hayya.EmeraldDeep.copy(alpha = 0.15f))
            .clip(RoundedCornerShape(22.dp)).background(bg ?: pal.card).padding(padding),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        content = content,
    )
}

/** مجموعة إعدادات: عنوان على شريط أخضر + المحتوى. */
@Composable
fun GroupCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    val pal = LocalPalette.current
    Column(
        Modifier.fillMaxWidth().shadow(3.dp, RoundedCornerShape(22.dp), ambientColor = Hayya.EmeraldDeep.copy(alpha = 0.15f), spotColor = Hayya.EmeraldDeep.copy(alpha = 0.15f))
            .clip(RoundedCornerShape(22.dp)).background(pal.card),
    ) {
        Text(
            title, Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(Hayya.EmeraldDeep, Hayya.Emerald))).padding(horizontal = 18.dp, vertical = 11.dp),
            color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold,
        )
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp), content = content)
    }
}

@Composable
fun ToggleRow(label: String, on: Boolean, sub: String? = null, onChange: (Boolean) -> Unit) {
    val pal = LocalPalette.current
    Row(Modifier.fillMaxWidth().clickable { onChange(!on) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 15.sp, color = pal.ink)
            if (sub != null) Text(sub, fontSize = 12.sp, color = pal.muted)
        }
        Switch(
            checked = on, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = pal.primary, checkedThumbColor = Color.White),
        )
    }
}

@Composable
fun LinkRow(label: String, sub: String? = null, color: Color? = null, onClick: () -> Unit) {
    val pal = LocalPalette.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 15.sp, color = color ?: pal.primary, fontWeight = FontWeight.SemiBold)
            if (sub != null) Text(sub, fontSize = 12.sp, color = pal.muted)
        }
        Text("‹", fontSize = 22.sp, color = pal.muted)
    }
}

@Composable
fun <T> Chips(options: List<T>, selected: T, label: (T) -> String, onPick: (T) -> Unit) {
    val pal = LocalPalette.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o ->
            val on = o == selected
            Text(
                label(o),
                Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(if (on) pal.primary else pal.soft).clickable { onPick(o) }.padding(vertical = 8.dp),
                color = if (on) Color.White else pal.ink, fontSize = 14.sp, textAlign = TextAlign.Center,
                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
            )
        }
    }
}

@Composable
fun Note(text: String) = Text(text, color = LocalPalette.current.muted, fontSize = 13.sp, lineHeight = 20.sp)

/** هيدر الصفحات الفرعية: سهم رجوع + العنوان. */
@Composable
fun PageHeader(title: String, onBack: (() -> Unit)?) {
    Header(150.dp) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) RoundGlyphButton(Glyph.BACK, Modifier.clickable(onClick = onBack)) else Spacer(Modifier.size(42.dp))
            Text(title, Modifier.weight(1f), color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.size(42.dp))
        }
    }
}

/** صفحة فرعية قابلة للتمرير تحت الهيدر. */
@Composable
fun SubPage(title: String, onBack: (() -> Unit)?, hero: Int? = null, heroFocus: Float = 0f, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize()) {
        PageHeader(title, onBack)
        Column(Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState())) {
            if (hero != null) HeroPhoto(hero, heroFocus)
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp), content = content,
            )
        }
    }
}

/**
 * ملحوظة 5 و8: صورة الوالد صافية في أول الصفحة (من غير كلام فوقها)، والكروت تحتها.
 * بعرض الشاشة بنسبة 4:3، والصور الطولية بتتقص من فوق وتحت حوالين [focus] (-1 فوق، 0 النص، 1 تحت).
 * طرفها اللي تحت بيدوب في لون الخلفية، وبتطلع لفوق مع الصفحة لما تنزل.
 */
@Composable
fun HeroPhoto(res: Int, focus: Float = 0f) {
    val bg = LocalPalette.current.bg
    Box(Modifier.fillMaxWidth().aspectRatio(4f / 3f)) {
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(res), null, Modifier.fillMaxSize(),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            alignment = androidx.compose.ui.BiasAlignment(0f, focus),
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.78f to Color.Transparent, 1f to bg)))
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(
            text, Modifier.clip(RoundedCornerShape(26.dp)).background(LocalPalette.current.primary).clickable(onClick = onClick).padding(horizontal = 48.dp, vertical = 12.dp),
            color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
        )
    }
}


/**
 * ملحوظة 9: عدّاد «− 5 دقايق +». الدوسة دقيقة، والدوسة الطويلة 5.
 * [onStep] بياخد الفرق (+1/−1/+5/−5) وبيرجّع false لو التغيير مرفوض (مثلًا وضع الالتزام).
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun Stepper(value: Int, lo: Int, hi: Int, label: (Int) -> String, onStep: (Int) -> Unit) {
    val pal = LocalPalette.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        @Composable
        fun Btn(text: String, enabled: Boolean, d: Int) = Text(
            text,
            Modifier.size(44.dp).clip(RoundedCornerShape(22.dp)).background(if (enabled) pal.primary else pal.soft)
                .combinedClickable(enabled = enabled, onClick = { onStep(d) }, onLongClick = { onStep(d * 5) })
                .wrapContentHeight(Alignment.CenterVertically),
            color = if (enabled) Color.White else pal.muted, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        )
        Btn("−", value > lo, -1)
        Text(label(value), Modifier.weight(1f), color = pal.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Btn("+", value < hi, +1)
    }
}
