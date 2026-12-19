package com.hayyalasalah.lock

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import com.hayyalasalah.data.Prefs
import com.hayyalasalah.prayer.Prayer
import com.hayyalasalah.schedule.AdhanService
import com.hayyalasalah.schedule.Scheduler
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * الإيقاف المؤقت للقفل لصاحب الموبايل: ببصمته أو قفل شاشته (من غير رقم سري جديد).
 * المدد: الصلاة الحالية (الافتراضي) / ساعة / لحد آخر اليوم / لحد ما أرجّعه بنفسي (ملحوظة 7). الطوارئ زي ما هي.
 */
object LockPause {
    enum class Kind { CURRENT, HOUR, DAY, FOREVER }

    data class Option(val kind: Kind, val title: String, val detail: String)

    /** النصوص بتوضح القفل هيرجع إمتى قبل التأكيد. */
    fun options(c: Context, prefs: Prefs, now: ZonedDateTime = ZonedDateTime.now()): List<Option> {
        val lock = prefs.lock
        val current = if (lock != null) "الصلاة دي (${lock.prayer.label}) — التطبيقات تفتح دلوقتي، والقفل يرجع الصلاة الجاية"
        else Scheduler.nextPrayer(prefs, now).let { "الصلاة الجاية (${it.prayer.label} ${AdhanService.time(it.at.toInstant().toEpochMilli())}) بس" }
        val hour = now.plusHours(1)
        return listOf(
            Option(Kind.CURRENT, if (lock != null) "الصلاة الحالية" else "الصلاة الجاية", current),
            Option(Kind.HOUR, "ساعة", "القفل يرجع الساعة ${AdhanService.time(hour.toInstant().toEpochMilli())}"),
            Option(Kind.DAY, "لحد آخر اليوم", "القفل يرجع من أول بكره (الساعة 12 بالليل)"),
            Option(Kind.FOREVER, "لحد ما أرجّعه بنفسي", "القفل مش هيرجع لوحده. ترجّعه من الإعدادات"),
        )
    }

    /** تنفيذ الإيقاف بعد التأكيد. */
    fun apply(c: Context, kind: Kind, now: ZonedDateTime = ZonedDateTime.now()) {
        val prefs = Prefs(c)
        val lock = prefs.lock
        when (kind) {
            Kind.CURRENT -> if (lock == null) {
                val next = Scheduler.nextPrayer(prefs, now)
                prefs.skipAdhanMs = next.at.toInstant().toEpochMilli()
                prefs.log("إيقاف مؤقت: قفل ${next.prayer.label} الجاي مش هيشتغل")
            } else prefs.log("${lock.prayer.label}: إيقاف مؤقت للصلاة دي (${LockService.minutes(lock)} دقيقة)")
            Kind.HOUR -> { prefs.pauseUntil = now.plusHours(1).toInstant().toEpochMilli(); prefs.log("إيقاف مؤقت ساعة لحد ${AdhanService.time(prefs.pauseUntil)}") }
            Kind.DAY -> {
                prefs.pauseUntil = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                prefs.log("إيقاف مؤقت لحد آخر اليوم")
            }
            Kind.FOREVER -> { prefs.pauseUntil = Long.MAX_VALUE; prefs.skipAdhanMs = 0; prefs.log("إيقاف القفل لحد ما يرجّعه بنفسه") }
        }
        if (lock != null) LockService.end(c)
        if (kind == Kind.FOREVER) showStopped(c)
    }

    /** نص حالة الإيقاف للرئيسية والسجل. */
    fun statusText(prefs: Prefs) = when {
        prefs.pausedForever -> "القفل متوقف لحد ما ترجّعه"
        prefs.paused() -> "القفل موقوف مؤقتًا لحد ${AdhanService.time(prefs.pauseUntil)}"
        else -> "قفل الصلاة الجاية مش هيشتغل (إيقاف مؤقت)"
    }

    const val STOPPED_ID = 202

    /** إشعار ثابت وهادي: «القفل متوقف — دوس لتشغيله» (ملحوظة 7). الدوسة بترجّع القفل على طول. */
    fun showStopped(c: Context) {
        AdhanService.channels(c)
        val pi = android.app.PendingIntent.getBroadcast(c, 41, android.content.Intent(c, ResumeReceiver::class.java),
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)
        val n = androidx.core.app.NotificationCompat.Builder(c, AdhanService.CH_LOCK)
            .setSmallIcon(com.hayyalasalah.R.drawable.ic_notif)
            .setContentTitle("القفل متوقف")
            .setContentText("دوس لتشغيله")
            .setOngoing(true).setSilent(true)
            .setContentIntent(pi)
            .build()
        runCatching { c.getSystemService(android.app.NotificationManager::class.java).notify(STOPPED_ID, n) }
    }

    fun resume(c: Context) {
        val prefs = Prefs(c)
        prefs.pauseUntil = 0; prefs.skipAdhanMs = 0
        prefs.log("القفل رجع (إلغاء الإيقاف المؤقت)")
        runCatching { c.getSystemService(android.app.NotificationManager::class.java).cancel(STOPPED_ID) }
    }

    /** الموبايل عليه قفل شاشة؟ من غيره مفيش إيقاف مؤقت. */
    fun available(c: Context) = c.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    /** البصمة أو قفل الشاشة. النظام بيرد بـ«نعم أو لأ» بس، والتطبيق مابيشوفش البصمة. */
    fun authenticate(a: Activity, onOk: () -> Unit, onFail: (String) -> Unit) {
        if (!available(a)) { onFail("الموبايل مالوش قفل شاشة، فالإيقاف المؤقت مش متاح. الطوارئ موجودة زي ما هي."); return }
        if (Build.VERSION.SDK_INT >= 28) {
            val b = BiometricPrompt.Builder(a).setTitle("إيقاف مؤقت للقفل").setSubtitle("أكّد إنك صاحب الموبايل")
            if (Build.VERSION.SDK_INT >= 30) b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            else @Suppress("DEPRECATION") b.setDeviceCredentialAllowed(true)
            b.build().authenticate(CancellationSignal(), a.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) = onOk()
                override fun onAuthenticationError(code: Int, msg: CharSequence?) = onFail(msg?.toString() ?: "اتلغى")
            })
        } else {
            @Suppress("DEPRECATION")
            val i = a.getSystemService(KeyguardManager::class.java).createConfirmDeviceCredentialIntent("إيقاف مؤقت للقفل", "أكّد إنك صاحب الموبايل")
            if (i == null) onOk() else { pendingOk = onOk; a.startActivityForResult(i, REQ) }
        }
    }

    const val REQ = 77
    var pendingOk: (() -> Unit)? = null

    fun requiredLabel(pr: Prayer) = pr.label
}

/** دوسة إشعار «القفل متوقف»: القفل يرجع على طول (مش محتاج بصمة لأنه بيشدّ القفل مش بيفكّه). */
class ResumeReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(c: Context, intent: android.content.Intent) {
        LockPause.resume(c)
        Scheduler.rescheduleAll(c)
        android.widget.Toast.makeText(c, "القفل رجع ✓", android.widget.Toast.LENGTH_SHORT).show()
    }
}
