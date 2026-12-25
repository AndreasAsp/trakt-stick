package gr.piso.traktstick
import android.app.Activity
import android.content.ComponentName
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
    private var helpView: TextView? = null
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
            val ver = try {
                val pi = packageManager.getPackageInfo(packageName, 0)
                " (έκδοση ${pi.versionName}, build ${pi.versionCode})"
            } catch (_: Throwable) { "" }
            root.addView(TextView(this).apply {
                text = "Trakt Stick$ver"; textSize = 28f; setTextColor(Color.WHITE)
            })
            statusView = TextView(this).apply {
                textSize = 17f; setTextColor(Color.rgb(255, 204, 0)); setPadding(0, 8, 0, 8)
            }
            root.addView(statusView)
            helpView = TextView(this).apply {
                textSize = 15f; setTextColor(Color.rgb(255, 120, 120)); setPadding(0, 0, 0, 8)
            }
            root.addView(helpView)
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
    @Volatile private var loginRunning = false
    private fun startDeviceLogin() {
        if (loginRunning) return
        if (Prefs.clientId(this).isEmpty()) {
            codeView?.text = "Βάλε πρώτα το Client ID και πάτα Αποθήκευση."
            return
        }
        loginRunning = true
        codeView?.text = "Ζητάω κωδικό από το Simkl…"
        Thread {
            try {
                val j = SimklApi.deviceCode(this)
                val userCode = j.optString("user_code")
                val deviceCode = j.optString("device_code")
                val url = j.optString("verification_uri",
                    j.optString("verification_url", "https://simkl.com/pin"))
                var interval = maxOf(5, j.optInt("interval", 5))
                val expires = j.optInt("expires_in", 900)
                runOnUiThread {
                    codeView?.text = "Άνοιξε στο κινητό: $url\nκαι βάλε κωδικό: $userCode"
                }
                LogStore.append(this, "Simkl κωδικός σύνδεσης: $userCode στο $url")
                val deadline = System.currentTimeMillis() + expires * 1000L
                var ok = false
                while (System.currentTimeMillis() < deadline) {
                    Thread.sleep(interval * 1000L)
                    when (SimklApi.pollDevice(this, deviceCode)) {
                        "ok" -> { ok = true; break }
                        "slow_down" -> interval += 5
                        "expired" -> break
                    }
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
            } finally {
                loginRunning = false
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
        // Parse the enabled-services list properly: entries are flattened
        // component names separated by ':', in either long
        // (pkg/gr.piso.traktstick.ScreenTextService) or short (pkg/.ScreenTextService)
        // form. A plain contains(packageName) cannot tell the states apart.
        var enabledInSettings = false
        var masterSwitch = false
        try {
            val raw = Settings.Secure.getString(
                contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
            for (entry in raw.split(':')) {
                val cn = ComponentName.unflattenFromString(entry.trim()) ?: continue
                if (cn.packageName == packageName &&
                    cn.className == "gr.piso.traktstick.ScreenTextService") {
                    enabledInSettings = true
                }
            }
            masterSwitch = Settings.Secure.getInt(
                contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0) == 1
        } catch (_: Throwable) {}
        val running = ScreenTextService.running
        val accessText: String
        val helpText: String
        when {
            running -> {
                accessText = "ΕΝΕΡΓΗ ✅"
                helpText = ""
            }
            enabledInSettings && masterSwitch -> {
                accessText = "ΕΝΕΡΓΗ στις ρυθμίσεις, αλλά η υπηρεσία δεν τρέχει ακόμα"
                helpText = "Η οθόνη είναι ενεργοποιημένη στις ρυθμίσεις αλλά η υπηρεσία " +
                    "δεν έχει ξεκινήσει. Κλείσε και ξανάνοιξε την εφαρμογή. Αν μείνει έτσι, " +
                    "τρέξε ξανά με adb τις τρεις εντολές με αυτή τη σειρά: " +
                    "1) appops, 2) enabled_accessibility_services, 3) accessibility_enabled."
            }
            else -> {
                accessText = "ΟΧΙ"
                helpText = "Η οθόνη (προσβασιμότητα) δεν είναι ενεργοποιημένη. " +
                    "Μετά από κάθε αναβάθμιση πρέπει να τρέξεις ξανά με adb τις τρεις " +
                    "εντολές, με αυτή ακριβώς τη σειρά: " +
                    "1) appops set … ACCESS_RESTRICTED_SETTINGS allow, " +
                    "2) settings put secure enabled_accessibility_services …, " +
                    "3) settings put secure accessibility_enabled 1. " +
                    "Χωρίς την πρώτη εντολή οι άλλες δύο μπορεί να μη πιάσουν."
            }
        }
        statusView?.text = "Οθόνη (προσβασιμότητα): " + accessText +
            "  |  Simkl: " + (if (Prefs.loggedIn(this)) "ΣΥΝΔΕΔΕΜΕΝΟ ✅" else "όχι ακόμα") +
            "  |  Magenta: καταγραφή στο 80%  |  Netflix: OCR δοκιμή"
        helpView?.text = helpText
        logView?.text = LogStore.read(this)
    }
}
