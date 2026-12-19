@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.hayyalasalah.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import android.content.Context
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import com.hayyalasalah.R
import kotlin.math.cos
import kotlin.math.sin

/** لون البرنامج: 4 اختيارات من الإعدادات، وكلهم مع الذهبي. */
data class Accent(
    val name: String, val primary: Color, val deep: Color, val soft: Color,
    val nightBg: Color, val nightCard: Color, val nightPrimary: Color, val nightSoft: Color, val nightLine: Color,
)

object Accents {
    val all = listOf(
        Accent("كحلي", Color(0xFF1B2E52), Color(0xFF0E1A33), Color(0xFFE3E8F1),
            Color(0xFF0E1421), Color(0xFF172033), Color(0xFF7C9BD6), Color(0xFF223050), Color(0xFF26324A)),
        Accent("أسود الكسوة", Color(0xFF2B2825), Color(0xFF141210), Color(0xFFECE7DE),
            Color(0xFF121110), Color(0xFF1E1C1A), Color(0xFFC9A15A), Color(0xFF2C2925), Color(0xFF302D29)),
        Accent("بنفسجي ملكي", Color(0xFF4A2B68), Color(0xFF24143A), Color(0xFFECE5F2),
            Color(0xFF161020), Color(0xFF221A30), Color(0xFFA98BD0), Color(0xFF33264A), Color(0xFF352A45)),
        Accent("أزرق فيروزي", Color(0xFF12577A), Color(0xFF0A3550), Color(0xFFE0EDF3),
            Color(0xFF0C1820), Color(0xFF14252F), Color(0xFF5FA9CC), Color(0xFF1E3A48), Color(0xFF223843)),
    )
    /** اللون المختار دلوقتي (بيتقري من الإعدادات أول ما البرنامج يفتح). */
    var index by mutableIntStateOf(0)
    val current: Accent get() = all[index.coerceIn(0, all.lastIndex)]

    private const val FILE = "falah_look"
    fun load(c: Context) { index = c.getSharedPreferences(FILE, Context.MODE_PRIVATE).getInt("accent", 0) }
    fun save(c: Context, i: Int) { index = i; c.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putInt("accent", i).apply() }
}

/** ألوان البرنامج (شاشة القفل والهيدر بيستخدموها في الوضعين). الأساسي بيتغير مع اللون المختار. */
object Hayya {
    val Emerald: Color get() = Accents.current.primary
    val EmeraldDeep: Color get() = Accents.current.deep
    val Paper = Color(0xFFF6F0E2)
    val Card = Color(0xFFFFFBF2)
    val Olive: Color get() = Emerald
    val OliveSoft: Color get() = Accents.current.soft
    val Gold = Color(0xFFC9A15A)
    val GoldLight = Color(0xFFE8CD8E)
    val Ink = Color(0xFF23312B)
    val Muted = Color(0xFF7A847E)
    val NightBg: Color get() = Accents.current.nightBg
    val NightCard: Color get() = Accents.current.nightCard
    val Cream = Color(0xFFEDE6D6)
}

/** ألوان الشاشات العادية حسب الوضع (فاتح / ليلي). */
data class Palette(
    val bg: Color, val card: Color, val ink: Color, val muted: Color, val primary: Color, val soft: Color,
    val line: Color, val gold: Color, val dark: Boolean,
)

fun lightPalette() = Palette(Hayya.Paper, Hayya.Card, Hayya.Ink, Hayya.Muted, Hayya.Emerald, Hayya.OliveSoft, Color(0xFFEDE6D6), Hayya.Gold, false)
fun darkPalette() = Accents.current.let { a -> Palette(a.nightBg, a.nightCard, Hayya.Cream, Color(0xFF9DA0A8), a.nightPrimary, a.nightSoft, a.nightLine, Hayya.GoldLight, true) }

val LocalPalette = staticCompositionLocalOf { lightPalette() }

val Cairo = FontFamily(
    listOf(400, 500, 600, 700).map { w ->
        Font(R.font.cairo, weight = FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
    },
)

/** خط المصحف: Amiri Quran (رخصة OFL). */
val AmiriQuran = FontFamily(Font(R.font.amiri_quran))

/** [mode]: 0 = زي الموبايل، 1 = فاتح، 2 = ليلي. [forceDark] لشاشة القفل. */
@Composable
fun HayyaTheme(dark: Boolean? = null, mode: Int = 0, content: @Composable () -> Unit) {
    val isDark = dark ?: when (mode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val acc = Accents.index
    val pal = remember(isDark, acc) { if (isDark) darkPalette() else lightPalette() }
    val scheme = if (isDark) darkColorScheme(
        primary = pal.primary, onPrimary = Color.White, background = pal.bg, surface = pal.card,
        onBackground = pal.ink, onSurface = pal.ink, secondary = Hayya.Gold,
    ) else lightColorScheme(
        primary = pal.primary, onPrimary = Color.White, background = pal.bg, surface = pal.card,
        onBackground = pal.ink, onSurface = pal.ink, secondary = Hayya.Gold, surfaceVariant = pal.soft,
    )
    val base = Typography()
    val typo = Typography(
        displayLarge = base.displayLarge.copy(fontFamily = Cairo), headlineMedium = base.headlineMedium.copy(fontFamily = Cairo),
        titleLarge = base.titleLarge.copy(fontFamily = Cairo), titleMedium = base.titleMedium.copy(fontFamily = Cairo),
        titleSmall = base.titleSmall.copy(fontFamily = Cairo), bodyLarge = base.bodyLarge.copy(fontFamily = Cairo),
        bodyMedium = base.bodyMedium.copy(fontFamily = Cairo), bodySmall = base.bodySmall.copy(fontFamily = Cairo),
        labelLarge = base.labelLarge.copy(fontFamily = Cairo), labelMedium = base.labelMedium.copy(fontFamily = Cairo),
        labelSmall = base.labelSmall.copy(fontFamily = Cairo),
    )
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalPalette provides pal) {
        MaterialTheme(colorScheme = scheme, typography = typo) {
            CompositionLocalProvider(androidx.compose.material3.LocalTextStyle provides TextStyle(fontFamily = Cairo, color = pal.ink)) {
                content()
            }
        }
    }
}

/** نقش هندسي رقيق (نجمة ثمانية متكررة). */
@Composable
fun Pattern(modifier: Modifier, color: Color, alpha: Float = 0.05f, step: Float = 88f) {
    Canvas(modifier) {
        val r = step * 0.24f
        val stroke = Stroke(width = 1.3f)
        var y = 0f
        var row = 0
        while (y < size.height + step) {
            var x = if (row % 2 == 0) 0f else step / 2
            while (x < size.width + step) {
                val star = Path()
                for (i in 0 until 16) {
                    val a = Math.PI / 8 * i
                    val rr = if (i % 2 == 0) r else r * 0.62f
                    val p = Offset(x + (rr * cos(a)).toFloat(), y + (rr * sin(a)).toFloat())
                    if (i == 0) star.moveTo(p.x, p.y) else star.lineTo(p.x, p.y)
                }
                star.close()
                drawPath(star, color.copy(alpha = alpha), style = stroke)
                x += step
            }
            y += step * 0.866f
            row++
        }
    }
}
