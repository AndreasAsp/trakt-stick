package gr.piso.traktstick
import android.accessibilityservice.AccessibilityService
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
    private var lastPkg = ""
    private var lastSnapshot = ""
    private var lastTime = 0L
    private var lastOcrAt = 0L
    private var lastOcrText = ""
    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            try { WatchTracker.tick(this@ScreenTextService) } catch (_: Throwable) {}
            try { handler.postDelayed(this, 20000) } catch (_: Throwable) {}
        }
    }
    override fun onServiceConnected() {
        try { LogStore.append(this, "ΠΡΟΣΒΑΣΙΜΟΤΗΤΑ: η υπηρεσία οθόνης συνδέθηκε.") } catch (_: Throwable) {}
        try { handler.removeCallbacks(ticker); handler.post(ticker) } catch (_: Throwable) {}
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
        try {
            if (Build.VERSION.SDK_INT < 30) return
            val joined = texts.joinToString(" ")
            val detail = joined.contains("Προβολή") || joined.contains("Play") ||
                joined.contains("Συνέχεια") || joined.contains("Resume")
            if (!detail) return
            val now = System.currentTimeMillis()
            if (now - lastOcrAt < 20000) return
            lastOcrAt = now
            takeScreenshot(Display.DEFAULT_DISPLAY, Executors.newSingleThreadExecutor(),
                object : TakeScreenshotCallback {
                    override fun onSuccess(result: ScreenshotResult) {
                        try {
                            val bmp = Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
                            val copy = bmp?.copy(Bitmap.Config.ARGB_8888, false)
                            try { result.hardwareBuffer.close() } catch (_: Throwable) {}
                            if (copy == null) return
                            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                            recognizer.process(InputImage.fromBitmap(copy, 0))
                                .addOnSuccessListener { visionText ->
                                    try {
                                        val lines = visionText.textBlocks.flatMap { it.lines }
                                            .map { it.text.trim() }.filter { it.isNotEmpty() }
                                        val joinedOcr = lines.joinToString(" | ")
                                        if (joinedOcr.isNotEmpty() && joinedOcr != lastOcrText) {
                                            lastOcrText = joinedOcr
                                            LogStore.append(this@ScreenTextService,
                                                "NETFLIX OCR (περιγραφή): $joinedOcr")
                                        }
                                    } catch (_: Throwable) {}
                                }
                                .addOnFailureListener { e ->
                                    LogStore.append(this@ScreenTextService, "NETFLIX OCR σφάλμα: ${e.message}")
                                }
                        } catch (e: Throwable) {
                            LogStore.append(this@ScreenTextService, "NETFLIX screenshot σφάλμα: ${e.message}")
                        }
                    }
                    override fun onFailure(errorCode: Int) {
                        LogStore.append(this@ScreenTextService, "NETFLIX screenshot απέτυχε (κωδικός $errorCode).")
                    }
                })
        } catch (_: Throwable) {}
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
