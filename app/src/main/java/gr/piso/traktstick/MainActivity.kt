package gr.piso.traktstick
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
class MainActivity : Activity() {
    private lateinit var logView: TextView
    private lateinit var statusView: TextView
    private val handler = Handler(Looper.getMainLooper())
    private val refresher = object : Runnable { override fun run() { refresh(); handler.postDelayed(this, 2000) } }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 32, 48, 32); setBackgroundColor(Color.rgb(17,17,17)) }
        root.addView(TextView(this).apply { text = "Trakt Stick — Δοκιμή ανίχνευσης"; textSize = 28f; setTextColor(Color.WHITE) })
        statusView = TextView(this).apply { textSize = 18f; setTextColor(Color.rgb(255,204,0)); setPadding(0,12,0,12) }
        root.addView(statusView)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.START }
        fun btn(label: String, action: () -> Unit) = Button(this).apply { text = label; textSize = 18f; isFocusable = true; setOnClickListener { action() } }
        row.addView(btn("1. Άδεια ειδοποιήσεων") { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) })
        row.addView(btn("2. Ανανέωση") { refresh() })
        row.addView(btn("Καθαρισμός") { LogStore.clear(this); refresh() })
        root.addView(row)
        root.addView(TextView(this).apply { text = "Μετά την άδεια: άνοιξε Netflix ή Magenta TV, βάλε κάτι να παίζει για 1 λεπτό, γύρνα εδώ και δες αν γράφτηκε ο τίτλος."; textSize = 17f; setTextColor(Color.LTGRAY); setPadding(0,12,0,12) })
        logView = TextView(this).apply { textSize = 16f; setTextColor(Color.WHITE); setTextIsSelectable(true) }
        root.addView(ScrollView(this).apply { addView(logView); layoutParams = LinearLayout.LayoutParams(-1, 0, 1f) })
        setContentView(root)
    }
    override fun onResume() { super.onResume(); handler.post(refresher) }
    override fun onPause() { handler.removeCallbacks(refresher); super.onPause() }
    private fun refresh() {
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")?.contains(packageName) == true
        statusView.text = if (enabled) "Η άδεια είναι ενεργή. Άνοιξε Netflix ή Magenta TV και βάλε κάτι να παίζει." else "Η άδεια ΔΕΝ είναι ενεργή. Πάτα το κουμπί 1 και ενεργοποίησε το «Trakt Stick Δοκιμή»."
        logView.text = LogStore.read(this)
    }
}
