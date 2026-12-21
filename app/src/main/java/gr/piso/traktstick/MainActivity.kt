package gr.piso.traktstick
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
class MainActivity : Activity() {
    private var logView: TextView? = null
    private var statusView: TextView? = null
    private val handler = Handler(Looper.getMainLooper())
    private val refresher = object : Runnable {
        override fun run() {
            try { refresh() } catch (_: Throwable) {}
            try { handler.postDelayed(this, 3000) } catch (_: Throwable) {}
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            val root = LinearLayout(this)
            root.orientation = LinearLayout.VERTICAL
            root.setPadding(48, 32, 48, 32)
            root.setBackgroundColor(Color.rgb(17, 17, 17))
            val title = TextView(this)
            title.text = "Trakt Stick — Δοκιμή"
            title.textSize = 28f
            title.setTextColor(Color.WHITE)
            root.addView(title)
            statusView = TextView(this).apply { textSize = 18f; setTextColor(Color.rgb(255, 204, 0)); setPadding(0, 12, 0, 12) }
            root.addView(statusView)
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            val b1 = Button(this).apply {
                text = "1. Άδεια ειδοποιήσεων"; textSize = 18f; isFocusable = true
                setOnClickListener {
                    try { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                    catch (_: Throwable) { statusView?.text = "Η οθόνη άδειας δεν ανοίγει στο στικ. Η άδεια μπαίνει με την εντολή adb." }
                }
            }
            val b2 = Button(this).apply {
                text = "2. Ανανέωση"; textSize = 18f; isFocusable = true
                setOnClickListener { try { refresh() } catch (_: Throwable) {} }
            }
            val b3 = Button(this).apply {
                text = "Καθαρισμός"; textSize = 18f; isFocusable = true
                setOnClickListener { LogStore.clear(this@MainActivity); try { refresh() } catch (_: Throwable) {} }
            }
            row.addView(b1); row.addView(b2); row.addView(b3)
            root.addView(row)
            val hint = TextView(this)
            hint.text = "Άνοιξε Netflix ή Magenta TV, πήγαινε στην περιγραφή της ταινίας/σειράς και βάλε κάτι να παίζει για 1 λεπτό. Μετά γύρνα εδώ.\nΑν η προσβασιμότητα δεν είναι ενεργή, μπαίνει με τις δύο εντολές adb που σου έστειλε η Muse, γιατί το στικ κρύβει τη ρύθμιση."
            hint.textSize = 17f; hint.setTextColor(Color.LTGRAY); hint.setPadding(0, 12, 0, 12)
            root.addView(hint)
            logView = TextView(this).apply { textSize = 16f; setTextColor(Color.WHITE) }
            val scroll = ScrollView(this)
            scroll.addView(logView)
            scroll.layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
            root.addView(scroll)
            setContentView(root)
            try { refresh() } catch (_: Throwable) {}
            try { b2.requestFocus() } catch (_: Throwable) {}
        } catch (e: Throwable) {
            try {
                val tv = TextView(this)
                tv.text = "Trakt Stick — Δοκιμή\nΣφάλμα οθόνης: ${e.message}"
                tv.textSize = 20f; tv.setTextColor(Color.WHITE); tv.setPadding(48, 48, 48, 48)
                setContentView(tv)
            } catch (_: Throwable) {}
        }
    }
    override fun onResume() {
        super.onResume()
        try { handler.removeCallbacks(refresher); handler.post(refresher) } catch (_: Throwable) {}
    }
    override fun onPause() {
        try { handler.removeCallbacks(refresher) } catch (_: Throwable) {}
        super.onPause()
    }
    private fun refresh() {
        val notif = try {
            Settings.Secure.getString(contentResolver, "enabled_notification_listeners")?.contains(packageName) == true
        } catch (_: Throwable) { false }
        val access = try {
            Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)?.contains(packageName) == true
        } catch (_: Throwable) { false }
        statusView?.text = "Ειδοποιήσεις: " + (if (notif) "ΕΝΕΡΓΕΣ" else "ΟΧΙ") +
            "  |  Οθόνη (προσβασιμότητα): " + (if (access) "ΕΝΕΡΓΗ" else "ΟΧΙ — βάλε τις εντολές adb")
        logView?.text = LogStore.read(this)
    }
}
