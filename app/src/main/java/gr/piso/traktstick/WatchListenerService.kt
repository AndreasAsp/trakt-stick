package gr.piso.traktstick
import android.content.ComponentName
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
class WatchListenerService : NotificationListenerService() {
    private val callbacks = mutableMapOf<String, Pair<MediaController, MediaController.Callback>>()
    // Last line logged per package, so identical state updates (Netflix sends
    // one every ~2 seconds with an empty title) do not flood the log.
    private val lastLogged = mutableMapOf<String, Pair<String, Long>>()
    override fun onListenerConnected() {
        try { super.onListenerConnected() } catch (_: Throwable) {}
        try {
            LogStore.append(this, "Η υπηρεσία συνδέθηκε. Περιμένω αναπαραγωγή από Netflix / Magenta TV.")
            val manager = getSystemService(MediaSessionManager::class.java)
            val component = ComponentName(this, WatchListenerService::class.java)
            manager.addOnActiveSessionsChangedListener({ controllers ->
                try { watchAll(controllers ?: emptyList()) } catch (_: Throwable) {}
            }, component)
            watchAll(manager.getActiveSessions(component))
        } catch (e: Throwable) { LogStore.append(this, "Σφάλμα MediaSession: ${e.message}") }
    }
    override fun onListenerDisconnected() {
        try { LogStore.append(this, "Η υπηρεσία αποσυνδέθηκε.") } catch (_: Throwable) {}
        try { super.onListenerDisconnected() } catch (_: Throwable) {}
    }
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        try {
            sbn ?: return
            val extras = sbn.notification.extras
            val title = extras.getCharSequence("android.title")?.toString().orEmpty()
            val text = extras.getCharSequence("android.text")?.toString().orEmpty()
            if (title.isNotBlank() || text.isNotBlank()) {
                LogStore.append(this, "ΕΙΔΟΠΟΙΗΣΗ ${LogStore.labelFor(sbn.packageName)} (${sbn.packageName}) τίτλος=«$title» κείμενο=«$text»")
            }
        } catch (_: Throwable) {}
    }
    private fun watchAll(controllers: List<MediaController>) {
        for (controller in controllers) {
            try {
                val pkg = controller.packageName ?: continue
                logController(controller, "ενεργή συνεδρία")
                val existing = callbacks[pkg]
                // A new session for the same package replaces the old callback,
                // otherwise it keeps reading the dead controller.
                if (existing != null && existing.first.sessionToken == controller.sessionToken) continue
                if (existing != null) {
                    try { existing.first.unregisterCallback(existing.second) } catch (_: Throwable) {}
                }
                val callback = object : MediaController.Callback() {
                    override fun onMetadataChanged(metadata: MediaMetadata?) {
                        try { logController(controller, "αλλαγή τίτλου") } catch (_: Throwable) {}
                    }
                    override fun onPlaybackStateChanged(state: PlaybackState?) {
                        try { logController(controller, "αλλαγή κατάστασης") } catch (_: Throwable) {}
                    }
                }
                callbacks[pkg] = controller to callback
                try { controller.registerCallback(callback) } catch (_: Throwable) {}
            } catch (_: Throwable) {}
        }
    }
    private fun logController(controller: MediaController, why: String) {
        val pkg = controller.packageName ?: "?"
        val m = try { controller.metadata } catch (_: Throwable) { null }
        val title = m?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: m?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: ""
        val artist = m?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: ""
        val album = m?.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: ""
        val state = when (try { controller.playbackState?.state } catch (_: Throwable) { null }) {
            PlaybackState.STATE_PLAYING -> "ΠΑΙΖΕΙ"
            PlaybackState.STATE_PAUSED -> "ΠΑΥΣΗ"
            PlaybackState.STATE_STOPPED -> "ΣΤΑΜΑΤΗΣΕ"
            PlaybackState.STATE_BUFFERING -> "ΦΟΡΤΩΝΕΙ"
            else -> "κατάσταση ${try { controller.playbackState?.state } catch (_: Throwable) { null }}"
        }
        // Dedupe on the actual content, not on why we were called: log only on
        // a real state/title change, or once a minute as a heartbeat.
        val key = "$pkg|$state|$title|$artist|$album"
        val now = System.currentTimeMillis()
        val prev = lastLogged[pkg]
        if (prev != null && prev.first == key && now - prev.second < 60000) return
        lastLogged[pkg] = key to now
        LogStore.append(this, "$why ${LogStore.labelFor(pkg)} ($pkg) $state τίτλος=«$title» καλλιτέχνης=«$artist» άλμπουμ=«$album»")
    }
}
