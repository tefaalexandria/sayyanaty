package com.sayyanaty.app.update

import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** نسخة منشورة على جيت هاب: رقمها، ولينك الـAPK، وبصمة الملف. */
data class Release(
    val tag: String,
    val version: String,
    val apkUrl: String,
    val sha256: String?,
    val sizeBytes: Long
)

/**
 * التحديث من جوه التطبيق: قراءة آخر ريلز من GitHub، تنزيل الـAPK، والتحقق من sha256.
 * مفيش أي تثبيت صامت — الملف بيتفتح في مثبّت أندرويد والمستخدم هو اللي يوافق.
 */
object Update {

    const val API = "https://api.github.com/repos/tefaalexandria/sayyanaty/releases/latest"
    const val RELEASES = "https://github.com/tefaalexandria/sayyanaty/releases/latest"

    /** أقل مدة بين فحصين تلقائيين. */
    const val MIN_GAP_MS = 30L * 60L * 1000L

    /** آخر ريلز، ولا null لو الشبكة مش متاحة أو الرد مش مفهوم. */
    fun fetchLatest(timeoutMs: Int = 12000): Release? {
        val body = get(API, timeoutMs) ?: return null
        return try {
            val o = JSONObject(body)
            val tag = o.optString("tag_name", "")
            if (tag.isBlank()) return null
            val assets = o.optJSONArray("assets") ?: return null
            val names = ArrayList<String>()
            val urls = ArrayList<String>()
            val digests = ArrayList<String>()
            val sizes = ArrayList<Long>()
            for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                names.add(a.optString("name", ""))
                urls.add(a.optString("browser_download_url", ""))
                digests.add(a.optString("digest", ""))
                sizes.add(a.optLong("size", 0L))
            }
            val idx = pickApkIndex(names)
            if (idx < 0 || urls[idx].isBlank()) return null
            Release(
                tag = tag,
                version = tag.trim().removePrefix("v").removePrefix("V"),
                apkUrl = urls[idx],
                sha256 = digests[idx].trim().removePrefix("sha256:").ifBlank { null },
                sizeBytes = sizes[idx]
            )
        } catch (e: Throwable) {
            null
        }
    }

    /** أول أصل اسمه بينتهي بـ.apk — بيرجع -1 لو مفيش. */
    fun pickApkIndex(names: List<String>): Int {
        for (i in names.indices) {
            if (names[i].endsWith(".apk", ignoreCase = true)) return i
        }
        return -1
    }

    /** بينزّل لينك في ملف؛ بيرجع عدد البايتات، ولا -1 لو فشل. */
    fun download(url: String, dest: File, timeoutMs: Int = 30000): Long {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/octet-stream")
                setRequestProperty("User-Agent", "Sayyanaty")
            }
            if (conn.responseCode != 200) return -1
            var total = 0L
            conn.inputStream.use { input ->
                dest.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        total += n
                    }
                }
            }
            total
        } catch (e: Throwable) {
            -1
        } finally {
            try {
                conn?.disconnect()
            } catch (e: Throwable) {
                // مفيش حاجة تتعمل
            }
        }
    }

    fun sha256Hex(file: File): String = sha256Hex(file.readBytes())

    fun sha256Hex(bytes: ByteArray): String {
        val d = MessageDigest.getInstance("SHA-256").digest(bytes)
        val sb = StringBuilder(d.size * 2)
        for (b in d) sb.append(String.format("%02x", b))
        return sb.toString()
    }

    private fun get(url: String, timeoutMs: Int): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Sayyanaty")
            }
            if (conn.responseCode != 200) null
            else conn.inputStream.bufferedReader().use { it.readText() }
        } catch (e: Throwable) {
            null
        } finally {
            try {
                conn?.disconnect()
            } catch (e: Throwable) {
                // مفيش حاجة تتعمل
            }
        }
    }

    /** "v1.2.10" → [1, 2, 10] */
    fun parts(v: String): List<Int> =
        v.trim().removePrefix("v").removePrefix("V")
            .split('.', '-', '+', ' ')
            .map { seg -> seg.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }

    /** true لو النسخة اللي على جيت هاب أحدث من اللي عندنا. */
    fun isNewer(current: String, remote: String): Boolean {
        val a = parts(current)
        val b = parts(remote)
        if (b.isEmpty()) return false
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (y != x) return y > x
        }
        return false
    }

    /** النسخة الجديدة بس لو فعلاً أحدث، من غير حرف v، وإلا null. */
    fun newerThanCurrent(current: String, remote: String?): String? {
        if (remote.isNullOrBlank()) return null
        return if (isNewer(current, remote)) remote.trim().removePrefix("v").removePrefix("V") else null
    }
}
