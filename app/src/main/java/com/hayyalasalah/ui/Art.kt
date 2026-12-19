package com.hayyalasalah.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/** رسومات التطبيق كلها مرسومة بالكود (مفيش صور منقولة). */

/** هيدر أخضر زمردي بتدرّج + نقش خفيف + مساجد مبسّطة بالدهبي + خط دهبي منحني تحت. */
@Composable
fun Header(height: Dp, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxWidth().height(height)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            val curve = h * 0.09f
            val shape = Path().apply {
                moveTo(0f, 0f); lineTo(w, 0f); lineTo(w, h - curve)
                quadraticTo(w / 2, h + curve * 0.2f, 0f, h - curve); close()
            }
            drawPath(shape, Brush.verticalGradient(listOf(Hayya.Emerald.copy(alpha = 0.90f), Hayya.EmeraldDeep.copy(alpha = 0.95f))))
            // المساجد عند أسفل الهيدر
            skyline(this, h - curve * 0.55f, Hayya.GoldLight.copy(alpha = 0.2f))
            val edge = Path().apply { moveTo(0f, h - curve); quadraticTo(w / 2, h + curve * 0.2f, w, h - curve) }
            drawPath(edge, Hayya.Gold, style = Stroke(width = 2.dp.toPx()))
        }
        Pattern(Modifier.fillMaxSize().clip(HeaderShape), Hayya.Gold, alpha = 0.1f, step = 70f)
        content()
    }
}

private val HeaderShape = androidx.compose.foundation.shape.GenericShape { size, _ ->
    val curve = size.height * 0.09f
    moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height - curve)
    quadraticTo(size.width / 2, size.height + curve * 0.2f, 0f, size.height - curve); close()
}

private fun skyline(s: DrawScope, base: Float, color: Color) = with(s) {
    val w = size.width
    val k = w / 400f
    fun dome(cx: Float, b: Float, r: Float) = Path().apply {
        moveTo((cx - r) * k, b)
        cubicTo((cx - r) * k, b - r * 1.1f * k, (cx - r * 0.3f) * k, b - r * 1.2f * k, cx * k, b - r * 1.75f * k)
        cubicTo((cx + r * 0.3f) * k, b - r * 1.2f * k, (cx + r) * k, b - r * 1.1f * k, (cx + r) * k, b)
        close()
    }
    fun minaret(x: Float, h: Float) = Path().apply {
        moveTo((x - 4) * k, base); lineTo((x - 4) * k, base - h * k); lineTo(x * k, base - (h + 14) * k)
        lineTo((x + 4) * k, base - h * k); lineTo((x + 4) * k, base); close()
    }
    listOf(dome(70f, base - 18 * k, 22f), dome(200f, base - 26 * k, 38f), dome(330f, base - 16 * k, 20f),
        dome(140f, base - 10 * k, 14f), dome(265f, base - 12 * k, 16f)).forEach { drawPath(it, color) }
    listOf(118f to 70f, 282f to 78f, 30f to 50f, 372f to 56f).forEach { (x, h) -> drawPath(minaret(x, h), color) }
    drawRect(color, Offset(0f, base - 26 * k), Size(w, 40 * k))
}

/** أيقونة كل صلاة. */
@Composable
fun PrayerGlyph(kind: Int, modifier: Modifier = Modifier.size(28.dp)) {
    val gold = Hayya.Gold
    val pal = LocalPalette.current
    Canvas(modifier) {
        val c = center; val u = size.minDimension / 28f
        when (kind) {
            0 -> { crescent(c, 11 * u, pal.primary); drawCircle(gold, 1.6f * u, Offset(c.x - 8 * u, c.y - 7 * u)) } // الفجر
            1 -> sunHalf(c, u, gold) // الشروق
            2, 3 -> sun(c, u, gold) // الظهر والعصر
            4 -> sunHalf(c, u, Color(0xFFD9874E)) // المغرب
            else -> crescent(c, 11 * u, gold) // العشاء
        }
    }
}

private fun DrawScope.crescent(c: Offset, r: Float, color: Color) {
    val p = Path().apply {
        addOval(androidx.compose.ui.geometry.Rect(c, r))
    }
    val cut = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(c.x + r * 0.45f, c.y - r * 0.35f), r * 0.85f)) }
    val res = Path().apply { op(p, cut, androidx.compose.ui.graphics.PathOperation.Difference) }
    drawPath(res, color)
}

private fun DrawScope.sun(c: Offset, u: Float, color: Color) {
    drawCircle(color, 6.5f * u, c)
    for (i in 0 until 8) rotate(i * 45f, c) { drawLine(color, Offset(c.x, c.y - 10 * u), Offset(c.x, c.y - 13 * u), 1.8f * u, StrokeCap.Round) }
}

private fun DrawScope.sunHalf(c: Offset, u: Float, color: Color) {
    drawArc(color, 180f, 180f, true, Offset(c.x - 11 * u, c.y - 7 * u), Size(22 * u, 22 * u))
    drawLine(color, Offset(c.x - 14 * u, c.y + 6 * u), Offset(c.x + 14 * u, c.y + 6 * u), 1.8f * u, StrokeCap.Round)
}

@Composable
fun BellGlyph(on: Boolean, modifier: Modifier = Modifier.size(22.dp)) {
    val off = LocalPalette.current.muted.copy(alpha = 0.6f)
    Canvas(modifier) {
        val u = size.minDimension / 22f; val c = center
        val col = if (on) Hayya.Gold else off
        val p = Path().apply {
            moveTo(c.x - 7 * u, c.y + 4 * u)
            cubicTo(c.x - 7 * u, c.y - 2 * u, c.x - 6 * u, c.y - 8 * u, c.x, c.y - 8 * u)
            cubicTo(c.x + 6 * u, c.y - 8 * u, c.x + 7 * u, c.y - 2 * u, c.x + 7 * u, c.y + 4 * u)
            lineTo(c.x + 9 * u, c.y + 6 * u); lineTo(c.x - 9 * u, c.y + 6 * u); close()
        }
        if (on) drawPath(p, col) else drawPath(p, col, style = Stroke(1.6f * u))
        drawCircle(col, 2f * u, Offset(c.x, c.y + 8.5f * u))
        if (!on) drawLine(col, Offset(c.x - 9 * u, c.y - 9 * u), Offset(c.x + 9 * u, c.y + 9 * u), 1.6f * u)
    }
}

@Composable
fun LockGlyph(on: Boolean, modifier: Modifier = Modifier.size(18.dp)) {
    val pal = LocalPalette.current
    Canvas(modifier) {
        val u = size.minDimension / 18f; val c = center
        val col = if (on) pal.primary else pal.muted.copy(alpha = 0.35f)
        drawRoundRect(col, Offset(c.x - 5.5f * u, c.y - 1 * u), Size(11 * u, 9 * u), CornerRadius(2 * u))
        drawArc(col, 180f, 180f, false, Offset(c.x - 3.5f * u, c.y - 7.5f * u), Size(7 * u, 7 * u), style = Stroke(1.7f * u))
        drawLine(col, Offset(c.x - 3.5f * u, c.y - 4 * u), Offset(c.x - 3.5f * u, c.y - 1 * u), 1.7f * u)
        drawLine(col, Offset(c.x + 3.5f * u, c.y - 4 * u), Offset(c.x + 3.5f * u, c.y - 1 * u), 1.7f * u)
    }
}

/** أيقونات المربعات والشريط. */
enum class Glyph { BOOK, HANDS, BEADS, KAABA, HOME, CALENDAR, GRID, GEAR, BACK, BELL_SET, SHIELD, COINS }

@Composable
fun GlyphIcon(g: Glyph, color: Color, modifier: Modifier = Modifier.size(26.dp)) {
    Canvas(modifier) {
        val u = size.minDimension / 40f; val c = center
        val gold = Brush.verticalGradient(listOf(Hayya.GoldLight, Color(0xFFB0812F)))
        val st = Stroke(2.6f * u, cap = StrokeCap.Round)
        when (g) {
            Glyph.BOOK -> {
                val p = Path().apply {
                    moveTo(c.x - 18 * u, c.y - 10 * u); quadraticTo(c.x - 9 * u, c.y - 15 * u, c.x, c.y - 8 * u)
                    quadraticTo(c.x + 9 * u, c.y - 15 * u, c.x + 18 * u, c.y - 10 * u); lineTo(c.x + 18 * u, c.y + 10 * u)
                    quadraticTo(c.x + 9 * u, c.y + 5 * u, c.x, c.y + 12 * u); quadraticTo(c.x - 9 * u, c.y + 5 * u, c.x - 18 * u, c.y + 10 * u); close()
                }
                drawPath(p, gold); drawLine(Hayya.EmeraldDeep, Offset(c.x, c.y - 8 * u), Offset(c.x, c.y + 12 * u), 1.4f * u)
            }
            Glyph.HANDS -> {
                fun hand(s: Float) = Path().apply {
                    moveTo(c.x - 4 * u * s, c.y + 14 * u)
                    cubicTo(c.x - 16 * u * s, c.y + 8 * u, c.x - 16 * u * s, c.y - 6 * u, c.x - 8 * u * s, c.y - 14 * u)
                    cubicTo(c.x - 5 * u * s, c.y - 4 * u, c.x - 3 * u * s, c.y + 4 * u, c.x - 4 * u * s, c.y + 14 * u); close()
                }
                drawPath(hand(1f), gold); drawPath(hand(-1f), gold)
            }
            Glyph.BEADS -> {
                for (k in 0 until 14) {
                    val a = k / 14.0 * 2 * Math.PI
                    drawCircle(Hayya.Emerald, 3f * u, Offset(c.x + 13 * u * cos(a).toFloat(), c.y - 2 * u + 13 * u * sin(a).toFloat()))
                }
                drawLine(Hayya.Gold, Offset(c.x, c.y + 11 * u), Offset(c.x, c.y + 20 * u), 3f * u)
            }
            Glyph.KAABA -> {
                drawRoundRect(Color(0xFF1C2420), Offset(c.x - 15 * u, c.y - 13 * u), Size(30 * u, 28 * u), CornerRadius(2 * u))
                drawRect(Hayya.Gold, Offset(c.x - 15 * u, c.y - 6 * u), Size(30 * u, 5 * u))
            }
            Glyph.HOME -> {
                val p = Path().apply {
                    moveTo(c.x - 13 * u, c.y - 1 * u); lineTo(c.x, c.y - 13 * u); lineTo(c.x + 13 * u, c.y - 1 * u)
                    lineTo(c.x + 13 * u, c.y + 13 * u); lineTo(c.x - 13 * u, c.y + 13 * u); close()
                }
                drawPath(p, color, style = st)
            }
            Glyph.CALENDAR -> {
                drawRoundRect(color, Offset(c.x - 13 * u, c.y - 11 * u), Size(26 * u, 24 * u), CornerRadius(4 * u), style = st)
                drawLine(color, Offset(c.x - 13 * u, c.y - 3 * u), Offset(c.x + 13 * u, c.y - 3 * u), 2.6f * u)
            }
            Glyph.GRID -> for (dx in listOf(-1, 1)) for (dy in listOf(-1, 1)) {
                drawRoundRect(color, Offset(c.x + dx * 7 * u - 5 * u, c.y + dy * 7 * u - 5 * u), Size(10 * u, 10 * u), CornerRadius(2.5f * u))
            }
            Glyph.GEAR -> {
                for (i in 0 until 8) rotate(i * 45f, c) { drawLine(color, Offset(c.x, c.y - 11 * u), Offset(c.x, c.y - 15 * u), 4f * u, StrokeCap.Round) }
                drawCircle(color, 10 * u, c, style = Stroke(3f * u)); drawCircle(color, 3.5f * u, c, style = Stroke(2.5f * u))
            }
            Glyph.BACK -> { // سهم رجوع (RTL = لليمين)
                drawLine(color, Offset(c.x - 6 * u, c.y - 10 * u), Offset(c.x + 5 * u, c.y), 3f * u, StrokeCap.Round)
                drawLine(color, Offset(c.x + 5 * u, c.y), Offset(c.x - 6 * u, c.y + 10 * u), 3f * u, StrokeCap.Round)
            }
            Glyph.BELL_SET -> {
                drawCircle(Hayya.Gold, 12 * u, c, style = Stroke(2.6f * u)); drawCircle(Hayya.Gold, 3 * u, c)
            }
            Glyph.COINS -> { // عملات دهب متراصّة
                for (k in 0 until 3) {
                    val y = c.y + 10 * u - k * 7 * u
                    drawOval(Color(0xFFB0812F), Offset(c.x - 13 * u, y - 2 * u), Size(26 * u, 9 * u))
                    drawOval(gold, Offset(c.x - 13 * u, y - 5 * u), Size(26 * u, 9 * u))
                }
            }
            Glyph.SHIELD -> {
                val p = Path().apply {
                    moveTo(c.x, c.y - 15 * u); lineTo(c.x + 13 * u, c.y - 9 * u); lineTo(c.x + 11 * u, c.y + 5 * u)
                    quadraticTo(c.x + 6 * u, c.y + 13 * u, c.x, c.y + 16 * u); quadraticTo(c.x - 6 * u, c.y + 13 * u, c.x - 11 * u, c.y + 5 * u)
                    lineTo(c.x - 13 * u, c.y - 9 * u); close()
                }
                drawPath(p, color, style = st)
            }
        }
    }
}

/** دايرة عاجي فيها أيقونة (زرار الإعدادات/الرجوع في الهيدر). */
@Composable
fun RoundGlyphButton(g: Glyph, modifier: Modifier = Modifier) {
    Box(modifier.size(42.dp).background(Hayya.Paper.copy(alpha = 0.95f), androidx.compose.foundation.shape.CircleShape), contentAlignment = androidx.compose.ui.Alignment.Center) {
        GlyphIcon(g, Hayya.Emerald, Modifier.size(24.dp))
    }
}
