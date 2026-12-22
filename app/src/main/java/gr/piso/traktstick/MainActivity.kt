package gr.piso.traktstick
import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
class MainActivity : Activity() {
    private var logView: TextView? = null
    private var statusView: TextView? = null
    private var codeView: TextView? = null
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
            root.setPadding(48, 28, 48, 28)
            root.setBackgroundColor(Color.rgb(17, 17, 17))
            root.addView(TextView(this).apply {
                text = "Trakt Stick"; textSize = 28f; setTextColor(Color.WHITE)
            })
            statusView = TextView(this).apply {
                textSize = 17f; setTextColor(Color.rgb(255, 204, 0)); setPadding(0, 8, 0, 8)
            }
            root.addView(statusView)
            root.addView(TextView(this).apply {
                text = "Σύνδεση Simkl: 1) Στο κινητό/υπολογιστή άνοιξε simkl.com/settings/developer και φτιάξε εφαρμογή με όνομα «Trakt Stick». 2) Αντίγραψε εδώ το Client ID. 3) Πάτα Αποθήκευση, μετά Σύνδεση Simkl και βάλε τον κωδικό που θα δείξει στο simkl.com/pin."
                textSize = 15f; setTextColor(Color.LTGRAY)
            })
            val idInput = EditText(this).apply {
                hint = "Simkl Client ID"; textSize = 16f; setTextColor(Color.WHITE)
                setHintTextColor(Color.GRAY); isFocusable = true
                setText(Prefs.clientId(this@MainActivity))
            }
            root.addView(idInput)
            val row = LinearLayout(this); row.orientation = LinearLayout.HORIZONTAL
            val saveBtn = Button(this).apply {
                text = "Αποθήκευση"; textSize = 17f; isFocusable = true
                setOnClickListener {
                    Prefs.put(this@MainActivity, "client_id", idInput.text.toString().trim())
                    LogStore.append(this@MainActivity, "Αποθηκεύτηκε το Simkl Client ID.")
                    refresh()
                }
            }
            val loginBtn = Button(this).apply {
                text = "Σύνδεση Simkl"; textSize = 17f; isFocusable = true
                setOnClickListener { startDeviceLogin() }
            }
            val refreshBtn = Button(this).apply {
                text = "Ανανέωση"; textSize = 17f; isFocusable = true
                setOnClickListener { refresh() }
            }
            val clearBtn = Button(this).apply {
                text = "Καθαρισμός"; textSize = 17f; isFocusable = true
                setOnClickListener { LogStore.clear(this@MainActivity); refresh() }
            }
            row.addView(saveBtn); row.addView(loginBtn); row.addView(refreshBtn); row.addView(clearBtn)
            root.addView(row)
            codeView = TextView(this).apply {
                textSize = 30f; setTextColor(Color.rgb(0, 230, 118)); setPadding(0, 10, 0, 10)
            }
            root.addView(codeView)
            logView = TextView(this).apply { textSize = 15f; setTextColor(Color.WHITE) }
            val scroll = ScrollView(this)
            scroll.addView(logView)
            scroll.layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
            root.addView(scroll)
            setContentView(root)
            refresh()
            try { refreshBtn.requestFocus() } catch (_: Throwable) {}
        } catch (e: Throwable) {
            try {
                val tv = TextView(this)
                tv.text = "Trakt Stick\nΣφάλμα οθόνης: ${e.message}"
                tv.textSize = 20f; tv.setTextColor(Color.WHITE); tv.setPadding(48, 48, 48, 48)
                setContentView(tv)
            } catch (_: Throwable) {}
        }
    }
    private fun startDeviceLogin() {
        if (Prefs.clientId(this).isEmpty()) {
            codeView?.text = "Βάλε πρώτα το Client ID και πάτα Αποθήκευση."
            return
        }
        codeView?.text = "Ζητάω κωδικό από το Simkl…"
        Thread {
            try {
                val j = SimklApi.pinCode(this)
                val userCode = j.optString("user_code")
                val deviceCode = j.optString("user_code")
                val url = j.optString("verification_url", "https://simkl.com/pin")
                val interval = maxOf(5, j.optInt("interval", 5))
                val expires = j.optInt("expires_in", 600)
                runOnUiThread {
                    codeView?.text = "Άνοιξε $url και βάλε κωδικό: $userCode"
                }
                LogStore.append(this, "Simkl κωδικός σύνδεσης: $userCode στο $url")
                val deadline = System.currentTimeMillis() + expires * 1000L
                var ok = false
                while (System.currentTimeMillis() < deadline) {
                    Thread.sleep(interval * 1000L)
                    if (SimklApi.pollPin(this, deviceCode)) { ok = true; break }
                }
                runOnUiThread {
                    codeView?.text = if (ok) "✅ Συνδέθηκες στο Simkl!" else "Ο κωδικός έληξε. Πάτα ξανά Σύνδεση Simkl."
                    refresh()
                }
                LogStore.append(this, if (ok) "✅ Σύνδεση Simkl ολοκληρώθηκε." else "Η σύνδεση Simkl έληξε χωρίς επιβεβαίωση.")
                if (ok) WatchTracker.retryPending(this)
            } catch (e: Throwable) {
                runOnUiThread { codeView?.text = "Σφάλμα σύνδεσης: ${e.message}" }
                LogStore.append(this, "Σφάλμα σύνδεσης Simkl: ${e.message}")
            }
        }.start()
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
        val access = try {
            Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
                ?.contains(packageName) == true
        } catch (_: Throwable) { false }
        statusView?.text = "Οθόνη (προσβασιμότητα): " + (if (access) "ΕΝΕΡΓΗ" else "ΟΧΙ") +
            "  |  Simkl: " + (if (Prefs.loggedIn(this)) "ΣΥΝΔΕΔΕΜΕΝΟ ✅" else "όχι ακόμα") +
            "  |  Magenta: καταγραφή στο 80%  |  Netflix: OCR δοκιμή"
        logView?.text = LogStore.read(this)
    }
}
