package gr.piso.traktstick
import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
object LogStore {
    fun append(context: Context, message: String) {
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val line = "[$time] $message\n"
        try { File(context.filesDir, "trakt-test.log").appendText(line) } catch (_: Exception) {}
    }
    fun read(context: Context): String {
        val f = File(context.filesDir, "trakt-test.log")
        if (!f.exists()) return "Δεν υπάρχει ακόμα καταγραφή.\nΔώσε την άδεια ειδοποιήσεων και άνοιξε Netflix ή Magenta TV."
        val lines = f.readLines()
        return lines.takeLast(300).joinToString("\n")
    }
    fun clear(context: Context) { try { File(context.filesDir, "trakt-test.log").delete() } catch (_: Exception) {} }
    fun labelFor(pkg: String): String = when {
        pkg.contains("netflix", true) -> "NETFLIX"
        pkg.contains("magenta", true) || pkg.contains("cosmote", true) -> "MAGENTA/COSMOTE TV"
        else -> pkg
    }
}
