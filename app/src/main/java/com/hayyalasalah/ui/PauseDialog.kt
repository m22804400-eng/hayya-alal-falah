package com.hayyalasalah.ui

import android.app.Activity
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hayyalasalah.data.Prefs
import com.hayyalasalah.lock.LockPause

/** اختيار مدة الإيقاف (الافتراضي: الصلاة الحالية)، والمدة بتبان قبل التأكيد بالبصمة. */
@Composable
fun PauseDialog(prefs: Prefs, onDismiss: () -> Unit, onDone: () -> Unit) {
    val c = LocalContext.current
    val options = remember { LockPause.options(c, prefs) }
    var pick by remember { mutableStateOf(LockPause.Kind.CURRENT) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إيقاف مؤقت للقفل", fontFamily = Cairo) },
        text = {
            Column {
                options.forEach { o ->
                    Row(Modifier.fillMaxWidth().clickable { pick = o.kind }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = pick == o.kind, onClick = { pick = o.kind })
                        Column {
                            Text(o.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = Cairo)
                            Text(o.detail, fontSize = 12.sp, fontFamily = Cairo)
                        }
                    }
                }
                Text("هيتطلب بصمتك أو قفل الشاشة، والإيقاف بيتسجل في السجل.", fontSize = 12.sp, fontFamily = Cairo, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val a = c as? Activity ?: return@TextButton
                LockPause.authenticate(a, onOk = { LockPause.apply(c, pick); onDone() }, onFail = { Toast.makeText(c, it, Toast.LENGTH_LONG).show() })
            }) { Text("تأكيد", fontFamily = Cairo) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", fontFamily = Cairo) } },
    )
}
