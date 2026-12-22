package gr.piso.traktstick
import android.content.Context
object WatchTracker {
    private var title = ""
    private var durationSec = 0
    private var lastPosSec = 0
    private var lastPosAt = 0L
    private var playing = false
    private var year = 0
    private var season = 0
    private var episode = 0
    private var reportedKey = ""
    private var lastAttemptAt = 0L
    private var busy = false
    private var lastLoggedPosMin = -1

    private fun greekToSec(s: String): Int {
        var total = 0
        Regex("(\\d+)\\s*(?:ώρες|ώρα|ωρ)").find(s)?.let { total += it.groupValues[1].toInt() * 3600 }
        Regex("(\\d+)\\s*(?:λεπτά|λεπτό|λεπ)").find(s)?.let { total += it.groupValues[1].toInt() * 60 }
        Regex("(\\d+)\\s*(?:δευτερόλεπτα|δευτερόλεπτο)").find(s)?.let { total += it.groupValues[1].toInt() }
        return total
    }
    @Synchronized
    fun onMagentaTexts(c: Context, texts: List<String>) {
        try {
            val joined = texts.joinToString(" | ")
            // season/episode/year hints from detail screen
            Regex("(?i)S(\\d{1,2})\\s*E(\\d{1,2})").find(joined)?.let {
                season = it.groupValues[1].toInt(); episode = it.groupValues[2].toInt()
            }
            Regex("Σεζόν\\s*(\\d+).*?Επεισόδιο\\s*(\\d+)").find(joined)?.let {
                season = it.groupValues[1].toInt(); episode = it.groupValues[2].toInt()
            }
            Regex("\\b(19\\d{2}|20\\d{2})\\b").find(joined)?.let { year = it.groupValues[1].toInt() }
            // Player text: "<title> Dolby Digital 5.1 <pos> από <duration> Παίζει ..."
            for (t in texts) {
                val m = Regex("^(.+?)\\s+(?:Dolby[^0-9]*?)?(\\d+[^|]*?)\\s+από\\s+(.+?)\\s+(?:Παίζει|Παύση|Player).*$").find(t)
                    ?: continue
                val newTitle = m.groupValues[1].trim().removeSuffix("|").trim()
                val pos = greekToSec(m.groupValues[2])
                val dur = greekToSec(m.groupValues[3])
                if (newTitle.isEmpty() || dur <= 0) continue
                if (newTitle != title) {
                    title = newTitle; reportedKey = ""; lastLoggedPosMin = -1
                    LogStore.append(c, "▶️ Ξεκίνησε στη Magenta: «$title» διάρκεια ${dur / 60} λεπτά")
                }
                durationSec = dur; lastPosSec = pos; lastPosAt = System.currentTimeMillis()
                playing = t.contains("Παίζει")
                val pct = if (dur > 0) pos * 100 / dur else 0
                if (pos / 60 != lastLoggedPosMin) {
                    lastLoggedPosMin = pos / 60
                    LogStore.append(c, "Θέση «$title»: ${pos / 60}/${dur / 60} λεπτά ($pct%)")
                }
                check(c, pos)
                return
            }
        } catch (_: Throwable) {}
    }
    @Synchronized
    fun tick(c: Context) {
        try {
            if (title.isEmpty() || durationSec <= 0 || !playing) return
            val est = lastPosSec + ((System.currentTimeMillis() - lastPosAt) / 1000).toInt()
            if (est in 0..durationSec + 600) check(c, minOf(est, durationSec))
        } catch (_: Throwable) {}
    }
    private fun check(c: Context, posSec: Int) {
        if (durationSec <= 0) return
        val pct = posSec * 100 / durationSec
        if (pct < 80) return
        val key = "$title|$durationSec|$season|$episode"
        if (key == reportedKey || busy) return
        val now = System.currentTimeMillis()
        if (now - lastAttemptAt < 5 * 60 * 1000) return
        lastAttemptAt = now
        if (!Prefs.loggedIn(c)) {
            LogStore.append(c, "⏳ Το «$title» έφτασε $pct%, αλλά δεν είσαι συνδεδεμένος στο Simkl. Σύνδεσου από την εφαρμογή.")
            Prefs.put(c, "pending_title", title); Prefs.put(c, "pending_year", year.toString())
            Prefs.put(c, "pending_season", season.toString()); Prefs.put(c, "pending_episode", episode.toString())
            return
        }
        busy = true
        val t = title; val y = year; val s = season; val e = episode
        Thread {
            try {
                LogStore.append(c, "🎯 Το «$t» έφτασε $pct%. Ψάχνω στο Simkl…")
                val msg = SimklApi.markWatched(c, t, y, s, e)
                LogStore.append(c, msg)
                synchronized(WatchTracker) {
                    if (msg.startsWith("✅")) reportedKey = key
                }
            } catch (ex: Throwable) {
                LogStore.append(c, "Σφάλμα Simkl: ${ex.message}")
            } finally {
                synchronized(WatchTracker) { busy = false }
            }
        }.start()
    }
    fun retryPending(c: Context) {
        val t = Prefs.get(c, "pending_title")
        if (t.isEmpty() || !Prefs.loggedIn(c)) return
        Thread {
            try {
                val msg = SimklApi.markWatched(c, t,
                    Prefs.get(c, "pending_year").toIntOrNull() ?: 0,
                    Prefs.get(c, "pending_season").toIntOrNull() ?: 0,
                    Prefs.get(c, "pending_episode").toIntOrNull() ?: 0)
                LogStore.append(c, msg)
                if (msg.startsWith("✅")) Prefs.put(c, "pending_title", "")
            } catch (ex: Throwable) { LogStore.append(c, "Σφάλμα Simkl: ${ex.message}") }
        }.start()
    }
}
