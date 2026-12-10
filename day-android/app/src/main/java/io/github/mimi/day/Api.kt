package io.github.mimi.day

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder

/** 데이(Apps Script) 서버와 주고받기. 주소·열쇠는 폰 안에만 저장 */
object Api {
    const val DAY_SITE = "https://godnjs132456-arch.github.io/gongsu/day/"

    fun prefs(c: Context) = c.getSharedPreferences("day", Context.MODE_PRIVATE)
    fun api(c: Context) = prefs(c).getString("api", "") ?: ""
    fun key(c: Context) = prefs(c).getString("k", "") ?: ""
    fun configured(c: Context) = api(c).isNotEmpty() && key(c).isNotEmpty()

    /** 텔레그램에서 받은 데이 앱 주소(#api=…&k=…) 또는 위젯 주소(…/exec?key=…)를 저장 */
    fun saveLink(c: Context, link: String): Boolean {
        var api: String? = null
        var k: String? = null
        val frag = Regex("#(api=[^\\s]+)").find(link)?.groupValues?.get(1) ?: ""
        if (frag.isNotEmpty()) {
            frag.split('&').forEach {
                val p = it.split('=', limit = 2)
                if (p.size == 2) {
                    val v = URLDecoder.decode(p[1].trim(), "UTF-8")
                    if (p[0] == "api") api = v
                    if (p[0] == "k") k = v
                }
            }
        }
        if (api.isNullOrBlank() || k.isNullOrBlank()) {
            val m = Regex("(https://script\\.google\\.com/macros/s/[^/?#\\s]+/exec)\\?key=([A-Za-z0-9]+)").find(link)
            if (m != null) { api = m.groupValues[1]; k = m.groupValues[2] }
        }
        if (api.isNullOrBlank() || k.isNullOrBlank() || !api!!.startsWith("https://script.google.com/")) return false
        prefs(c).edit().putString("api", api).putString("k", k).apply()
        return true
    }

    fun siteUrl(c: Context) =
        DAY_SITE + "#api=" + URLEncoder.encode(api(c), "UTF-8") + "&k=" + URLEncoder.encode(key(c), "UTF-8")

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 40000
            instanceFollowRedirects = false
        }

    /** Apps Script는 결과를 다른 주소로 넘겨줌(302) → 직접 따라감 */
    private fun follow(first: HttpURLConnection): String {
        var c = first
        var n = 0
        while (c.responseCode in 300..399 && n < 5) {
            val loc = c.getHeaderField("Location") ?: break
            c.disconnect()
            c = open(loc)
            n++
        }
        val stream = if (c.responseCode in 200..299) c.inputStream else c.errorStream
        return stream?.bufferedReader()?.use { it.readText() } ?: ""
    }

    private fun keep(c: Context, j: JSONObject): JSONObject {
        if (j.has("todos")) {
            prefs(c).edit().putString("cache", j.toString())
                .putLong("at", System.currentTimeMillis()).remove("err").apply()
        }
        return j
    }

    fun dash(c: Context): JSONObject {
        val url = api(c) + "?api=day&key=" + URLEncoder.encode(key(c), "UTF-8") + "&action=dash&t=" + System.currentTimeMillis()
        return keep(c, JSONObject(follow(open(url))))
    }

    fun post(c: Context, body: JSONObject): JSONObject {
        val conn = open(api(c) + "?api=day&key=" + URLEncoder.encode(key(c), "UTF-8"))
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "text/plain;charset=utf-8")
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        return keep(c, JSONObject(follow(conn)))
    }

    fun cache(c: Context): JSONObject? =
        prefs(c).getString("cache", null)?.let { runCatching { JSONObject(it) }.getOrNull() }

    fun saveCache(c: Context, j: JSONObject) = prefs(c).edit().putString("cache", j.toString()).apply()
}
