package gr.piso.traktstick
import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
class ScreenTextService : AccessibilityService() {
    private var lastPkg = ""
    private var lastSnapshot = ""
    private var lastTime = 0L
    override fun onServiceConnected() {
        try { LogStore.append(this, "ΠΡΟΣΒΑΣΙΜΟΤΗΤΑ: η υπηρεσία οθόνης συνδέθηκε.") } catch (_: Throwable) {}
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
            val snapshot = clean.joinToString(" | ")
            if (snapshot == lastSnapshot && pkg == lastPkg) return
            lastPkg = pkg; lastSnapshot = snapshot; lastTime = now
            LogStore.append(this, "ΟΘΟΝΗ $label ($pkg): $snapshot")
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
