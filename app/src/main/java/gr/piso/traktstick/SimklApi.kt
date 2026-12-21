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
object SimklApi {
    data class Resp(val code: Int, val body: String)
    private fun request(c: Context, method: String, path: String, body: JSONObject?, auth: Boolean): Resp {
        val sep = if (path.contains("?")) "&" else "?"
        val url = "https://api.simkl.com$path${sep}client_id=" +
            URLEncoder.encode(Prefs.clientId(c), "UTF-8") + "&app-name=trakt-stick&app-version=8"
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = 15000; conn.readTimeout = 20000
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("simkl-api-key", Prefs.clientId(c))
        conn.setRequestProperty("User-Agent", "trakt-stick/8")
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
    fun pinCode(c: Context): JSONObject {
        val r = request(c, "GET", "/oauth/pin", null, false)
        if (r.code !in 200..299) throw Exception("Simkl PIN HTTP ${r.code}: ${r.body.take(200)}")
        return JSONObject(r.body)
    }
    fun pollPin(c: Context, userCode: String): Boolean {
        val r = request(c, "GET", "/oauth/pin/" + URLEncoder.encode(userCode, "UTF-8"), null, false)
        if (r.code in 200..299) {
            val j = try { JSONObject(r.body) } catch (_: Throwable) { return false }
            val token = j.optString("access_token")
            if (token.isNotEmpty()) { Prefs.put(c, "access_token", token); return true }
        }
        return false
    }
    private fun normalize(s: String): String {
        var t = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
        t = t.replace(Regex("\\p{Mn}+"), "")
        return t.replace(Regex("[^a-z0-9α-ω]+"), " ").trim()
    }
    private fun similarity(a: String, b: String): Double {
        if (normalize(a) == normalize(b) && a.isNotEmpty()) return 1.0
        val wa = normalize(a).split(" ").filter { it.length > 1 }.toSet()
        val wb = normalize(b).split(" ").filter { it.length > 1 }.toSet()
        if (wa.isEmpty() || wb.isEmpty()) return 0.0
        return wa.intersect(wb).size.toDouble() / maxOf(wa.size, wb.size)
    }
    fun markWatched(c: Context, title: String, year: Int, season: Int, episode: Int): String {
        if (!Prefs.loggedIn(c)) return "Δεν είσαι συνδεδεμένος στο Simkl."
        val q = URLEncoder.encode(title + if (year > 0) " $year" else "", "UTF-8")
        val type = if (season > 0) "tv" else "all"
        val r = request(c, "GET", "/search/$type?q=$q&extended=full&limit=10", null, false)
        if (r.code !in 200..299) return "Αναζήτηση Simkl απέτυχε HTTP ${r.code}."
        val arr = JSONArray(r.body)
        var best: JSONObject? = null; var bestScore = 0.0; var bestTitle = ""; var bestType = ""
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val t = item.optString("title")
            var score = similarity(title, t)
            val all = item.optJSONArray("all_titles")
            if (all != null) for (k in 0 until all.length()) {
                val alt = all.optJSONObject(k)?.optString("title") ?: all.optString(k)
                score = maxOf(score, similarity(title, alt))
            }
            if (year > 0 && item.optInt("year") == year) score += 0.25
            LogStore.append(c, "SIMKL υποψήφιο: ${item.optString("endpoint_type")} «$t» (${item.optInt("year")}) βαθμός ${"%.2f".format(score)}")
            if (score > bestScore) {
                bestScore = score; best = item; bestTitle = t
                bestType = item.optString("endpoint_type")
            }
        }
        val chosen = best ?: return "Το Simkl δεν βρήκε τίποτα για «$title»."
        if (bestScore < 0.45) return "Δεν βρέθηκε σίγουρο ταίριασμα στο Simkl για «$title» (καλύτερο «$bestTitle»). Δεν καταγράφηκε."
        val ids = chosen.optJSONObject("ids")
        val simklId = ids?.optLong("simkl", 0L) ?: 0L
        val simklId2 = if (simklId == 0L) ids?.optLong("simkl_id", 0L) ?: 0L else simklId
        if (simklId2 == 0L) return "Το ταίριασμα «$bestTitle» δεν έχει Simkl id."
        val payload = JSONObject()
        val entry = JSONObject().put("ids", JSONObject().put("simkl", simklId2))
            .put("title", bestTitle)
        if (chosen.optInt("year") > 0) entry.put("year", chosen.optInt("year"))
        if (bestType == "tv" || bestType == "anime") {
            if (season <= 0 || episode <= 0)
                return "Βρέθηκε σειρά «$bestTitle» αλλά δεν ξέρω σεζόν/επεισόδιο. Δεν καταγράφηκε."
            entry.put("seasons", JSONArray().put(JSONObject().put("number", season)
                .put("episodes", JSONArray().put(JSONObject().put("number", episode)))))
            payload.put("shows", JSONArray().put(entry))
        } else {
            payload.put("movies", JSONArray().put(entry))
        }
        val hr = request(c, "POST", "/sync/history", payload, true)
        return if (hr.code in 200..299) "✅ Καταγράφηκε στο Simkl ως είδες: «$bestTitle»" +
            (if (season > 0) " S${season}E${episode}" else "")
        else "Καταγραφή Simkl απέτυχε HTTP ${hr.code}: ${hr.body.take(200)}"
    }
}
