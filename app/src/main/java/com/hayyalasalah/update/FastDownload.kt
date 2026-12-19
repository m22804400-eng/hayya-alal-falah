package com.hayyalasalah.update

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/** تحميل ملف التحديث على 4 حتت مع بعض، وبيكمّل لوحده لو النت فصل، وبيتأكد من sha256 قبل التثبيت. */
object FastDownload {
    const val PARTS = 4
    private const val RETRIES = 25

    /** السرعة الحالية (بايت/ثانية) للعرض. */
    @Volatile var speedBps: Long = 0

    fun get(
        urls: List<String>, out: File, size: Long, sha256: String, workDir: File,
        progress: (Float) -> Unit,
    ): File {
        var last: Throwable? = null
        for (u in urls.distinct()) {
            try {
                return one(u, out, size, sha256, File(workDir, "u" + (u.hashCode().toLong() and 0xffffffffL)), progress)
            } catch (e: Throwable) {
                last = e
            }
        }
        throw last ?: IllegalStateException("مفيش رابط للتحميل")
    }

    private fun open(url: String, range: String?): HttpURLConnection {
        val con = URL(url).openConnection() as HttpURLConnection
        con.instanceFollowRedirects = true
        con.connectTimeout = 15000
        con.readTimeout = 30000
        con.useCaches = false
        if (range != null) con.setRequestProperty("Range", range)
        return con
    }

    /** الحجم ولو السيرفر بيدعم Range. */
    private fun probe(url: String, size: Long): Pair<Long, Boolean> {
        val con = open(url, "bytes=0-0")
        try {
            val code = con.responseCode
            if (code == 206) {
                val total = con.getHeaderField("Content-Range")?.substringAfter('/')?.trim()?.toLongOrNull() ?: size
                return (if (total > 0) total else size) to true
            }
            if (code == 200) return (if (size > 0) size else con.contentLengthLong) to false
            throw IllegalStateException("الملف مش متاح ($code)")
        } finally {
            con.disconnect()
        }
    }

    private fun one(url: String, out: File, size: Long, sha256: String, dir: File, progress: (Float) -> Unit): File {
        dir.mkdirs()
        val (total, ranges) = probe(url, size)
        if (total <= 0 || !ranges) return single(url, out, total, sha256, progress)
        val n = if (total < 2L * 1024 * 1024) 1 else PARTS
        val chunk = (total + n - 1) / n
        val parts = (0 until n).map { i ->
            val start = i * chunk
            val end = minOf(total, start + chunk) - 1
            Triple(File(dir, "part$i"), start, end)
        }
        // حتة أكبر من المفروض (من محاولة قديمة بحجم مختلف) بتتمسح
        parts.forEach { (f, s, e) -> if (f.length() > e - s + 1) f.delete() }
        val done = AtomicLong(parts.sumOf { it.first.length() })
        val error = AtomicReference<Throwable?>(null)
        val t0 = System.nanoTime()
        val base = done.get()
        val report = {
            val d = done.get()
            val sec = (System.nanoTime() - t0) / 1e9
            if (sec > 0.5) speedBps = ((d - base) / sec).toLong()
            progress((d.toDouble() / total).toFloat().coerceIn(0f, 1f))
        }
        report()
        val pool = Executors.newFixedThreadPool(n)
        parts.forEach { (f, s, e) ->
            pool.execute {
                var tries = 0
                while (error.get() == null) {
                    val have = f.length()
                    if (have >= e - s + 1) break
                    try {
                        val con = open(url, "bytes=${s + have}-$e")
                        try {
                            if (con.responseCode != 206) throw IOException("السيرفر رد ${con.responseCode}")
                            con.inputStream.use { input ->
                                RandomAccessFile(f, "rw").use { raf ->
                                    raf.seek(have)
                                    val buf = ByteArray(128 * 1024)
                                    var lastReport = 0L
                                    while (true) {
                                        val r = input.read(buf)
                                        if (r < 0) break
                                        raf.write(buf, 0, r)
                                        done.addAndGet(r.toLong())
                                        val now = System.nanoTime()
                                        if (now - lastReport > 300_000_000L) { lastReport = now; report() }
                                    }
                                }
                            }
                        } finally {
                            con.disconnect()
                        }
                        tries = 0
                    } catch (x: Throwable) {
                        // النت فصل أو الشاشة قفلت: نستنى ونكمّل من نفس المكان
                        if (++tries > RETRIES) { error.compareAndSet(null, x); break }
                        Thread.sleep(minOf(10_000L, 1_000L * tries))
                    }
                }
            }
        }
        pool.shutdown()
        while (!pool.awaitTermination(500, TimeUnit.MILLISECONDS)) report()
        error.get()?.let { throw it }
        report()
        // تجميع الحتت + التأكد من الـ sha256
        val md = MessageDigest.getInstance("SHA-256")
        out.parentFile?.mkdirs()
        out.outputStream().buffered(256 * 1024).use { o ->
            val buf = ByteArray(256 * 1024)
            parts.forEach { (f, _, _) ->
                f.inputStream().buffered(256 * 1024).use { input ->
                    while (true) {
                        val r = input.read(buf)
                        if (r < 0) break
                        o.write(buf, 0, r); md.update(buf, 0, r)
                    }
                }
            }
        }
        val sha = md.digest().joinToString("") { "%02x".format(it) }
        if (!sha.equals(sha256, ignoreCase = true)) {
            out.delete()
            dir.deleteRecursively()
            throw IllegalStateException("الملف اللي اتحمّل مش سليم، جرّب تاني")
        }
        dir.deleteRecursively()
        return out
    }

    /** السيرفر مش بيدعم Range: تحميل عادي زي الأول. */
    private fun single(url: String, out: File, total: Long, sha256: String, progress: (Float) -> Unit): File {
        val con = open(url, null)
        try {
            if (con.responseCode != 200) throw IllegalStateException("الملف مش متاح (${con.responseCode})")
            val size = if (total > 0) total else con.contentLengthLong
            val md = MessageDigest.getInstance("SHA-256")
            val t0 = System.nanoTime()
            con.inputStream.buffered(256 * 1024).use { input ->
                out.outputStream().buffered(256 * 1024).use { o ->
                    val buf = ByteArray(256 * 1024)
                    var done = 0L
                    var lastPct = -1
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        o.write(buf, 0, n); md.update(buf, 0, n); done += n
                        val sec = (System.nanoTime() - t0) / 1e9
                        if (sec > 0.5) speedBps = (done / sec).toLong()
                        if (size > 0) {
                            val pct = ((done * 100) / size).toInt().coerceIn(0, 100)
                            if (pct != lastPct) { lastPct = pct; progress(pct / 100f) }
                        }
                    }
                }
            }
            val sha = md.digest().joinToString("") { "%02x".format(it) }
            if (!sha.equals(sha256, ignoreCase = true)) {
                out.delete()
                throw IllegalStateException("الملف اللي اتحمّل مش سليم، جرّب تاني")
            }
            return out
        } finally {
            con.disconnect()
        }
    }
}
