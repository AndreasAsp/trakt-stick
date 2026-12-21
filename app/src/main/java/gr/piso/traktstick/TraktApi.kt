package gr.piso.traktstick
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
object TraktApi {
    data class Resp(val code: Int, val body: String)
    private fun request(c: Context, method: String, path: String, body: JSONObject?, auth: Boolean): Resp {
        val conn = URL("https://api.trakt.tv$path").openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = 15000; conn.readTimeout = 20000
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("trakt-api-version", "2")
        conn.setRequestProperty("trakt-api-key", Prefs.clientId(c))
        if (auth && Prefs.accessToken(c).isNotEmpty())
            conn.setRequestProperty("Authorization", "Bearer " + Prefs.accessToken(c))
        if (body != null) {
            conn.doOutput = true
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = try {
            if (stream == null) "" else BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
        } catch (_: Throwable) { "" }
        try { conn.disconnect() } catch (_: Throwable) {}
        return Resp(code, text)
    }
    fun deviceCode(c: Context): JSONObject {
        val r = request(c, "POST", "/oauth/device/code",
            JSONObject().put("client_id", Prefs.clientId(c)), false)
        if (r.code !in 200..299) throw Exception("Trakt device code HTTP ${r.code}: ${r.body.take(200)}")
        return JSONObject(r.body)
    }
    // returns true when authorized
    fun pollToken(c: Context, deviceCode: String): Boolean {
        val body = JSONObject().put("code", deviceCode)
            .put("client_id", Prefs.clientId(c))
            .put("client_secret", Prefs.clientSecret(c))
        val r = request(c, "POST", "/oauth/device/token", body, false)
        if (r.code == 200) {
            val j = JSONObject(r.body)
            Prefs.put(c, "access_token", j.optString("access_token"))
            Prefs.put(c, "refresh_token", j.optString("refresh_token"))
            return true
        }
        if (r.code == 400 || r.code == 404 || r.code == 409 || r.code == 418 || r.code == 429) return false
        throw Exception("Trakt token HTTP ${r.code}: ${r.body.take(200)}")
    }
    private fun normalize(s: String): String {
        var t = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
        t = t.replace(Regex("\\p{Mn}+"), "")
        return t.replace(Regex("[^a-z0-9α-ω]+"), " ").trim()
    }
    private fun similarity(a: String, b: String): Double {
        val wa = normalize(a).split(" ").filter { it.length > 1 }.toSet()
        val wb = normalize(b).split(" ").filter { it.length > 1 }.toSet()
        if (wa.isEmpty() || wb.isEmpty()) return 0.0
        if (normalize(a) == normalize(b)) return 1.0
        return wa.intersect(wb).size.toDouble() / maxOf(wa.size, wb.size)
    }
    // Search and add to history. Returns Greek result message.
    fun markWatched(c: Context, title: String, year: Int, season: Int, episode: Int): String {
        if (!Prefs.loggedIn(c)) return "Δεν είσαι συνδεδεμένος στο Trakt."
        val q = URLEncoder.encode(title, "UTF-8")
        val types = if (season > 0) "show" else "movie,show"
        val r = request(c, "GET", "/search/$types?query=$q&extended=full&limit=10", null, true)
        if (r.code !in 200..299) return "Αναζήτηση Trakt απέτυχε HTTP ${r.code}."
        val arr = JSONArray(r.body)
        var best: JSONObject? = null; var bestScore = 0.0; var bestType = ""; var bestTitle = ""
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val type = item.optString("type")
            val obj = item.optJSONObject(type) ?: continue
            val t = obj.optString("title")
            var score = similarity(title, t)
            if (year > 0 && obj.optInt("year") == year) score += 0.25
            if (season > 0 && type == "show") score += 0.1
            LogStore.append(c, "TRAKT υποψήφιο: $type «$t» (${obj.optInt("year")}) βαθμός ${"%.2f".format(score)}")
            if (score > bestScore) { bestScore = score; best = obj; bestType = type; bestTitle = t }
        }
        val chosen = best ?: return "Το Trakt δεν βρήκε τίποτα για «$title»."
        if (bestScore < 0.45) return "Δεν βρέθηκε σίγουρο ταίριασμα στο Trakt για «$title» (καλύτερο «$bestTitle», ${"%.2f".format(bestScore)}). Δεν καταγράφηκε."
        val traktId = chosen.optJSONObject("ids")?.optLong("trakt") ?: 0L
        if (traktId == 0L) return "Το ταίριασμα «$bestTitle» δεν έχει Trakt id."
        val payload = JSONObject()
        if (bestType == "show" && season > 0 && episode > 0) {
            val er = request(c, "GET", "/shows/$traktId/seasons/$season/episodes/$episode", null, true)
            if (er.code !in 200..299) return "Δεν βρέθηκε το επεισόδιο S${season}E${episode} του «$bestTitle»."
            val epId = JSONObject(er.body).optJSONObject("ids")?.optLong("trakt") ?: 0L
            if (epId == 0L) return "Το επεισόδιο δεν έχει Trakt id."
            payload.put("episodes", JSONArray().put(JSONObject().put("ids", JSONObject().put("trakt", epId))))
        } else if (bestType == "show") {
            return "Βρέθηκε σειρά «$bestTitle» αλλά δεν ξέρω σεζόν/επεισόδιο. Δεν καταγράφηκε."
        } else {
            payload.put("movies", JSONArray().put(JSONObject().put("ids", JSONObject().put("trakt", traktId))))
        }
        val hr = request(c, "POST", "/sync/history", payload, true)
        return if (hr.code in 200..299) "✅ Καταγράφηκε στο Trakt ως είδες: «$bestTitle»" +
            (if (season > 0) " S${season}E${episode}" else "")
        else "Καταγραφή Trakt απέτυχε HTTP ${hr.code}: ${hr.body.take(200)}"
    }
}
