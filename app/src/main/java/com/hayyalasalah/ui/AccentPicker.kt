package com.hayyalasalah.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** اختيار لون البرنامج: 4 ألوان، والتغيير بيحصل على طول في كل الصفحات. */
@Composable
fun AccentPicker() {
    val c = LocalContext.current
    val pal = LocalPalette.current
    val sel = Accents.index
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Accents.all.chunked(2).forEachIndexed { row, pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEachIndexed { col, a ->
                    val i = row * 2 + col
                    val on = i == sel
                    Box(Modifier.weight(1f)) {
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                .background(if (on) Hayya.Gold.copy(alpha = 0.12f) else Color.Transparent)
                                .border(if (on) 2.dp else 1.dp, if (on) Hayya.Gold else pal.line, RoundedCornerShape(16.dp))
                                .clickable { Accents.save(c, i) }.padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(12.dp)).background(a.primary)) {
                                Box(Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Hayya.Gold))
                            }
                            Text(a.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = pal.ink, modifier = Modifier.padding(top = 4.dp))
                        }
                        if (on) Box(
                            Modifier.align(Alignment.TopStart).offset((-6).dp, (-6).dp).size(22.dp).clip(CircleShape).background(Hayya.Gold),
                            contentAlignment = Alignment.Center,
                        ) { Text("✓", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}
