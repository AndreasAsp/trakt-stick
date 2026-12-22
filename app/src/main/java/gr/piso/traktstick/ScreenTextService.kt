package gr.piso.traktstick
import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.Executors
class ScreenTextService : AccessibilityService() {
    companion object {
        // True only while Android has actually bound this service in this process.
        // MainActivity uses it to tell "enabled in settings" apart from "running".
        @Volatile var running: Boolean = false
    }
    private var lastPkg = ""
    private var lastSnapshot = ""
    private var lastTime = 0L
    private var lastOcrAt = 0L
    private var lastOcrText = ""
    private var ocrBusy = false
    private val ocrExecutor = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            try { WatchTracker.tick(this@ScreenTextService) } catch (_: Throwable) {}
            try { handler.postDelayed(this, 20000) } catch (_: Throwable) {}
        }
    }
    override fun onServiceConnected() {
        running = true
        try { LogStore.append(this, "ΠΡΟΣΒΑΣΙΜΟΤΗΤΑ: η υπηρεσία οθόνης συνδέθηκε.") } catch (_: Throwable) {}
        try { handler.removeCallbacks(ticker); handler.post(ticker) } catch (_: Throwable) {}
    }
    override fun onUnbind(intent: Intent?): Boolean {
        running = false
        try { LogStore.append(this, "ΠΡΟΣΒΑΣΙΜΟΤΗΤΑ: η υπηρεσία οθόνης αποσυνδέθηκε.") } catch (_: Throwable) {}
        return try { super.onUnbind(intent) } catch (_: Throwable) { false }
    }
    override fun onDestroy() {
        running = false
        try { handler.removeCallbacks(ticker) } catch (_: Throwable) {}
        try { super.onDestroy() } catch (_: Throwable) {}
    }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        try {
            val pkg = event?.packageName?.toString() ?: return
            val label = LogStore.labelFor(pkg)
            if (label == pkg) return
            val now = System.currentTimeMillis()
            if (pkg == lastPkg && now - lastTime < 2000) return
            val texts = LinkedHashSet<String>()
            val root = try { rootInActiveWindow } catch (_: Throwable) { null }
            if (root != null) collect(root, texts, 0)
            try { event.text?.forEach { val t = it?.toString()?.trim(); if (!t.isNullOrEmpty()) texts.add(t) } } catch (_: Throwable) {}
            try { val cd = event.contentDescription?.toString()?.trim(); if (!cd.isNullOrEmpty()) texts.add(cd) } catch (_: Throwable) {}
            val clean = texts.map { it.replace("\n", " ").trim() }.filter { it.isNotEmpty() }.take(60)
            if (clean.isEmpty()) return
            lastTime = now
            if (label.startsWith("MAGENTA")) {
                try { WatchTracker.onMagentaTexts(this, clean) } catch (_: Throwable) {}
            }
            if (label == "NETFLIX") maybeOcr(clean)
            val snapshot = clean.joinToString(" | ")
            if (snapshot == lastSnapshot && pkg == lastPkg) return
            lastPkg = pkg; lastSnapshot = snapshot
            LogStore.append(this, "ΟΘΟΝΗ $label ($pkg): $snapshot")
        } catch (_: Throwable) {}
    }
    private fun maybeOcr(texts: List<String>) {
        // Every step is guarded: a screenshot/OCR failure must only log a Greek
        // line, never crash the service (a crash makes Android disable it).
        try {
            if (Build.VERSION.SDK_INT < 30) {
                LogStore.append(this, "NETFLIX OCR: το Android είναι παλιό για screenshot.")
                return
            }
            if (ocrBusy) return
            val joined = texts.joinToString(" ")
            val detail = joined.contains("Προβολή") || joined.contains("Play") ||
                joined.contains("Συνέχεια") || joined.contains("Resume")
            // Netflix exposes almost no text (build 6 saw only the word «Netflix»),
            // so the detail words above may never appear. Do not gate OCR on them:
            // try on the description screen quickly, and otherwise at a slower
            // rate while Netflix is in front, so the test always produces a line.
            val minGap = if (detail) 15000L else 45000L
            val now = System.currentTimeMillis()
            if (now - lastOcrAt < minGap) return
            lastOcrAt = now
            ocrBusy = true
            LogStore.append(this, "NETFLIX OCR: δοκιμή ανάγνωσης οθόνης…")
            takeScreenshot(Display.DEFAULT_DISPLAY, ocrExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(result: ScreenshotResult) {
                        var copy: Bitmap? = null
                        try {
                            val bmp = Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
                            copy = bmp?.copy(Bitmap.Config.ARGB_8888, false)
                            if (copy == null) {
                                LogStore.append(this@ScreenTextService, "NETFLIX OCR σφάλμα: άδεια εικόνα οθόνης.")
                                ocrBusy = false
                                return
                            }
                            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                            val image = InputImage.fromBitmap(copy, 0)
                            recognizer.process(image)
                                .addOnSuccessListener { visionText ->
                                    try {
                                        val lines = visionText.textBlocks.flatMap { it.lines }
                                            .map { it.text.trim() }.filter { it.isNotEmpty() }
                                        val joinedOcr = lines.joinToString(" | ")
                                        when {
                                            joinedOcr.isEmpty() ->
                                                LogStore.append(this@ScreenTextService,
                                                    "NETFLIX OCR: δεν διαβάστηκε κείμενο από την οθόνη.")
                                            joinedOcr != lastOcrText -> {
                                                lastOcrText = joinedOcr
                                                LogStore.append(this@ScreenTextService,
                                                    "NETFLIX OCR (περιγραφή): $joinedOcr")
                                            }
                                            else ->
                                                LogStore.append(this@ScreenTextService,
                                                    "NETFLIX OCR: ίδιο κείμενο με πριν.")
                                        }
                                    } catch (e: Throwable) {
                                        try { LogStore.append(this@ScreenTextService, "NETFLIX OCR σφάλμα: ${e.message}") } catch (_: Throwable) {}
                                    }
                                }
                                .addOnFailureListener { e ->
                                    try { LogStore.append(this@ScreenTextService, "NETFLIX OCR σφάλμα: ${e.message}") } catch (_: Throwable) {}
                                }
                                .addOnCompleteListener {
                                    try { recognizer.close() } catch (_: Throwable) {}
                                    try { copy?.recycle() } catch (_: Throwable) {}
                                    ocrBusy = false
                                }
                        } catch (e: Throwable) {
                            try { LogStore.append(this@ScreenTextService, "NETFLIX screenshot σφάλμα: ${e.message}") } catch (_: Throwable) {}
                            try { copy?.recycle() } catch (_: Throwable) {}
                            ocrBusy = false
                        } finally {
                            try { result.hardwareBuffer.close() } catch (_: Throwable) {}
                        }
                    }
                    override fun onFailure(errorCode: Int) {
                        try {
                            LogStore.append(this@ScreenTextService,
                                "NETFLIX screenshot απέτυχε (κωδικός $errorCode).")
                        } catch (_: Throwable) {}
                        ocrBusy = false
                    }
                })
        } catch (e: Throwable) {
            ocrBusy = false
            try { LogStore.append(this, "NETFLIX OCR σφάλμα: ${e.message}") } catch (_: Throwable) {}
        }
    }
    private fun collect(node: AccessibilityNodeInfo, out: LinkedHashSet<String>, depth: Int) {
        if (depth > 25 || out.size >= 80) return
        try {
            val t = node.text?.toString()?.trim()
            if (!t.isNullOrEmpty()) out.add(t)
            val cd = node.contentDescription?.toString()?.trim()
            if (!cd.isNullOrEmpty()) out.add(cd)
        } catch (_: Throwable) {}
        try {
            for (i in 0 until node.childCount) {
                val child = try { node.getChild(i) } catch (_: Throwable) { null } ?: continue
                collect(child, out, depth + 1)
                try { child.recycle() } catch (_: Throwable) {}
            }
        } catch (_: Throwable) {}
    }
    override fun onInterrupt() {}
}
