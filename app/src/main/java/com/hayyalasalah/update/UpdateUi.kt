package com.hayyalasalah.update

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hayyalasalah.ui.HCard
import com.hayyalasalah.ui.LocalPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** كارت التحديث: بيظهر في «عن التطبيق» دايمًا، وفي الرئيسية لما يبقى فيه نسخة جديدة. */
@Composable
fun UpdateCard(alwaysShow: Boolean) {
    val c = LocalContext.current
    val pal = LocalPalette.current
    val scope = rememberCoroutineScope()
    val l = Updater.latest.value
    val isNew = Updater.hasNew(c, l)
    var hidden by remember(l?.build) { mutableStateOf(l != null && !alwaysShow && Updater.postponed(c, l.build)) }
    var busy by remember { mutableStateOf(false) }
    var dl by remember { mutableStateOf(false) }
    var prog by remember { mutableFloatStateOf(0f) }
    var msg by remember { mutableStateOf<String?>(null) }
    if (!alwaysShow && (!isNew || hidden)) return

    HCard {
        if (isNew && l != null) {
            Text("فيه نسخة جديدة من البرنامج", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = pal.primary)
            l.notes.forEach { Text("• $it", fontSize = 14.sp) }
        } else {
            Text("التحديثات", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = pal.primary)
            Text("النسخة اللي عندك: ${Updater.current(c)}", fontSize = 13.sp, color = pal.muted)
        }
        if (busy && dl) {
            LinearProgressIndicator(progress = { prog }, Modifier.fillMaxWidth().padding(vertical = 6.dp))
            val mb = FastDownload.speedBps / 1_000_000.0
            Text("بيحمّل ${(prog * 100).toInt()}% — ${"%.1f".format(mb)} ميجا/ثانية. لو النت فصل هيكمّل لوحده.", fontSize = 12.sp, color = pal.muted)
        }
        msg?.let { Text(it, fontSize = 13.sp, color = pal.muted) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (isNew && l != null) {
                Button(enabled = !busy, onClick = {
                    if (!Updater.canInstall(c)) {
                        msg = "اسمح للبرنامج يثبّت التحديث مرة واحدة، وارجع دوس «حدّث» تاني."
                        Updater.openInstallPermission(c); return@Button
                    }
                    busy = true; dl = true; msg = null
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { runCatching { Updater.download(c, l) { prog = it } } }
                        busy = false; dl = false
                        r.onSuccess { Updater.install(c, it) }.onFailure { msg = "التحميل وقف: ${it.message ?: "مشكلة في النت"}. دوس «حدّث» تاني وهيكمّل." }
                    }
                }) { Text("حدّث دلوقتي") }
                if (!alwaysShow) TextButton({ Updater.later(c, l.build); hidden = true }) { Text("بعدين") }
            } else {
                OutlinedButton(enabled = !busy, onClick = {
                    busy = true; msg = null
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { runCatching { Updater.checkNow() } }
                        busy = false
                        r.onSuccess { if (!Updater.hasNew(c, it)) Toast.makeText(c, "عندك آخر نسخة ✓", Toast.LENGTH_SHORT).show() }
                            .onFailure { msg = "مش عارف أوصل للتحديثات دلوقتي. اتأكد من النت وجرّب تاني." }
                    }
                }) { Text("دوّر على تحديث") }
            }
        }
    }
}
