package gr.piso.traktstick
import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
object LogStore {
    fun append(context: Context, message: String) {
        try {
            val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            File(context.filesDir, "trakt-test.log").appendText("[$time] $message\n")
        } catch (_: Throwable) {}
    }
    fun read(context: Context): String {
        return try {
            val f = File(context.filesDir, "trakt-test.log")
            if (!f.exists()) "Δεν υπάρχει ακόμα καταγραφή.\nΆνοιξε Netflix ή Magenta TV, βάλε κάτι να παίζει για 1 λεπτό και γύρνα εδώ."
            else f.readLines().takeLast(300).joinToString("\n").ifBlank { "Η καταγραφή είναι άδεια." }
        } catch (e: Throwable) { "Δεν μπόρεσα να διαβάσω την καταγραφή: ${e.message}" }
    }
    fun clear(context: Context) { try { File(context.filesDir, "trakt-test.log").delete() } catch (_: Throwable) {} }
    fun labelFor(pkg: String): String = when {
        pkg.contains("netflix", true) -> "NETFLIX"
        pkg.contains("magenta", true) || pkg.contains("cosmote", true) -> "MAGENTA/COSMOTE TV"
        else -> pkg
    }
}
