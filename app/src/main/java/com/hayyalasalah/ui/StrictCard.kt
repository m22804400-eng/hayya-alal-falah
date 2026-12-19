package com.hayyalasalah.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.hayyalasalah.data.Prefs
import com.hayyalasalah.lock.LockPause
import com.hayyalasalah.schedule.AdhanService

/**
 * وضع الالتزام (قرار المالك 29 نوفمبر 2026): المستخدم بيشغّله بنفسه، ووقتها الخروج من القفل بالصلاة بس —
 * مفيش «طوارئ» ولا «صليت في المسجد» ولا إيقاف مؤقت. الإلغاء بيتنفّذ بعد ساعة، وممكن الرجوع عنه قبلها.
 */
@Composable
fun StrictCard(prefs: Prefs, changed: () -> Unit) {
    val c = LocalContext.current
    var askOn by remember { mutableStateOf(false) }
    var askOff by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    val on = prefs.strict(now)
    val offAt = prefs.strictOffAt
    GroupCard("وضع الالتزام") {
        ToggleRow(
            "🤲 وضع الالتزام", on,
            sub = when {
                !on -> "لو عايز تشدّ على نفسك: الخروج من القفل بالصلاة بس"
                offAt > 0 -> "هيتلغي الساعة ${AdhanService.time(offAt)}"
                else -> "شغال — مفيش طوارئ ولا مسجد ولا إيقاف مؤقت"
            },
        ) { want -> if (want) askOn = true else if (offAt == 0L) askOff = true }
        if (on && offAt > 0) LinkRow("رجوع عن الإلغاء", "يفضل شغال زي ما هو", color = Hayya.Gold) {
            prefs.strictOffAt = 0; prefs.log("وضع الالتزام: اتلغى طلب الإلغاء"); changed()
        }
        Note("وضع الالتزام بيشيل «طوارئ» و«صليت في المسجد» والإيقاف المؤقت. الفتح بطريقة الفتح اللي اخترتها بس، والتطبيقات المسموحة (زي التليفون) شغالة عادي. لو الحساس ماعدّش السجود، زرار «صليت ✓» بيظهر بعد أقل وقت بعشر دقايق عشان ماتتحبسش.")
    }
    if (askOn) AlertDialog(
        onDismissRequest = { askOn = false },
        title = { Text("تشغيل وضع الالتزام؟", fontFamily = Cairo) },
        text = { Text("مش هتقدر تخرج من القفل غير بالصلاة: مفيش طوارئ ولا «صليت في المسجد» ولا إيقاف مؤقت.\nولو حبيت تلغيه، الإلغاء بيتنفّذ بعد ساعة.", fontFamily = Cairo) },
        confirmButton = {
            TextButton(onClick = {
                askOn = false
                prefs.strictOn = true
                // أي إيقاف مؤقت شغال بيتلغي عشان الوضع يبدأ فعلًا
                if (prefs.paused() || prefs.skipAdhanMs > 0) LockPause.resume(c)
                prefs.log("وضع الالتزام: اتشغّل")
                changed()
            }) { Text("أيوه، شغّله", fontFamily = Cairo) }
        },
        dismissButton = { TextButton(onClick = { askOn = false }) { Text("لأ", fontFamily = Cairo) } },
    )
    if (askOff) AlertDialog(
        onDismissRequest = { askOff = false },
        title = { Text("إلغاء وضع الالتزام؟", fontFamily = Cairo) },
        text = { Text("هيفضل شغال ساعة كمان، وبعدها يتلغي لوحده. ولو جه وقت صلاة في الساعة دي، القفل هيشتغل بوضع الالتزام عادي.", fontFamily = Cairo) },
        confirmButton = {
            TextButton(onClick = {
                askOff = false
                prefs.strictOffAt = System.currentTimeMillis() + Prefs.STRICT_OFF_DELAY_MS
                prefs.log("وضع الالتزام: طلب إلغاء (بعد ساعة)")
                changed()
            }) { Text("إلغاء بعد ساعة", fontFamily = Cairo) }
        },
        dismissButton = { TextButton(onClick = { askOff = false }) { Text("خليه شغال", fontFamily = Cairo) } },
    )
}
