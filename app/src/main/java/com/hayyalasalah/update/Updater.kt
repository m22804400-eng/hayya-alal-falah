package com.hayyalasalah.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * التحديث من جوه البرنامج: بيقرا version.json من آخر إصدار على GitHub بس، ومفيش أي بيانات بتطلع من الموبايل.
 * لو فيه نسخة أحدث بيحمّل الـ APK ويتأكد منه، ويفتح شاشة التثبيت بتاعة أندرويد والمستخدم هو اللي بيوافق.
 */
object Updater {
    const val REPO = "https://github.com/m22804400-eng/hayya-alal-falah"
    private const val LATEST = "$REPO/releases/latest/download/version.json"
    private const val FILE = "falah_update"
    private const val K_LATER = "later_build"

    data class Latest(val build: Int, val url: String, val sha256: String, val size: Long, val notes: List<String>)

    val latest = mutableStateOf<Latest?>(null)

    fun current(c: Context): Int = runCatching {
        val i = c.packageManager.getPackageInfo(c.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) i.longVersionCode.toInt() else @Suppress("DEPRECATION") i.versionCode
    }.getOrDefault(0)

    fun fetch(): Latest {
        val con = URL(LATEST + "?t=" + System.currentTimeMillis()).openConnection() as HttpURLConnection
        try {
            con.connectTimeout = 8000
            con.readTimeout = 10000
            con.useCaches = false
            con.instanceFollowRedirects = true
            if (con.responseCode != 200) throw IllegalStateException("مفيش تحديثات منشورة لسه (${con.responseCode})")
            val o = JSONObject(con.inputStream.bufferedReader().readText())
            val notes = o.optJSONArray("notes")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
            return Latest(o.getInt("build"), o.getString("url"), o.getString("sha256"), o.optLong("size"), notes)
        } finally {
            con.disconnect()
        }
    }

    /** فحص هادي مع فتح البرنامج. أي خطأ (زي مفيش نت) بيتساب في صمت. */
    fun checkQuietly() { runCatching { fetch() }.onSuccess { latest.value = it } }

    fun checkNow(): Latest = fetch().also { latest.value = it }

    fun hasNew(c: Context, l: Latest?): Boolean = l != null && l.build > current(c)

    fun later(c: Context, build: Int) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putInt(K_LATER, build).apply()
    fun postponed(c: Context, build: Int): Boolean = c.getSharedPreferences(FILE, Context.MODE_PRIVATE).getInt(K_LATER, 0) >= build

    /** بيحمّل في cache/updates، وبيكمّل من مكان ما وقف لو النت فصل. [progress] من 0 لـ 1. */
    fun download(c: Context, l: Latest, progress: (Float) -> Unit): File {
        val dir = File(c.cacheDir, "updates").apply { mkdirs() }
        val keep = setOf("falah-${l.build}.apk", "work-${l.build}")
        dir.listFiles()?.filter { it.name !in keep }?.forEach { it.deleteRecursively() }
        val out = File(dir, "falah-${l.build}.apk")
        val pm = c.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
        val lock = pm.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "falah:update").apply { setReferenceCounted(false) }
        runCatching { lock.acquire(30 * 60 * 1000L) }
        try {
            return FastDownload.get(listOf(l.url), out, l.size, l.sha256, File(dir, "work-${l.build}"), progress)
        } finally {
            runCatching { if (lock.isHeld) lock.release() }
        }
    }

    fun canInstall(c: Context): Boolean = Build.VERSION.SDK_INT < 26 || c.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(c: Context) {
        if (Build.VERSION.SDK_INT >= 26) c.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + c.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    fun install(c: Context, apk: File) {
        val uri = FileProvider.getUriForFile(c, c.packageName + ".files", apk)
        c.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    fun openPage(c: Context) {
        c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("$REPO/releases/latest")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
