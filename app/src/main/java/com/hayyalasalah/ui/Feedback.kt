package com.hayyalasalah.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast

/**
 * «اقترح تطوير أو بلّغ عن مشكلة».
 * بيفتح تطبيق الإيميل بتاع المستخدم على رسالة جاهزة، والمستخدم بيكتب ويبعت بإيده.
 * التطبيق نفسه مابيبعتش أي حاجة.
 */
object Feedback {
    const val EMAIL = "m22804400@gmail.com"

    fun open(c: Context) {
        val version = runCatching { c.packageManager.getPackageInfo(c.packageName, 0).versionName }.getOrNull() ?: "?"
        val body = "\n\n\n—\nنسخة التطبيق: $version\nأندرويد: ${Build.VERSION.RELEASE}\n(تقدر تمسح السطرين دول لو حابب)"
        val i = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
            putExtra(Intent.EXTRA_EMAIL, arrayOf(EMAIL))
            putExtra(Intent.EXTRA_SUBJECT, "اقتراح لتطبيق حيّ على الفلاح")
            putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val ok = runCatching { c.startActivity(i) }.isSuccess
        if (!ok) Toast.makeText(c, "مفيش تطبيق إيميل على الموبايل. ابعت اقتراحك على $EMAIL", Toast.LENGTH_LONG).show()
    }
}
