package com.sayyanaty.app.update

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * فحص التحديثات من GitHub Releases.
 * قراءة بس: مفيش تحميل ولا تثبيت تلقائي — المستخدم هو اللي ينزّل من المتصفح.
 */
object Update {

    const val API = "https://api.github.com/repos/tefaalexandria/sayyanaty/releases/latest"
    const val RELEASES = "https://github.com/tefaalexandria/sayyanaty/releases/latest"

    /** بيرجع tag_name لآخر ريلز، ولا null لو الشبكة مش متاحة أو الرد مش مفهوم. */
    fun fetchLatestTag(timeoutMs: Int = 8000): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(API).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Sayyanaty")
            }
            if (conn.responseCode != 200) {
                null
            } else {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                JSONObject(body).optString("tag_name", "").ifBlank { null }
            }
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
