package gr.piso.traktstick
import android.content.ComponentName
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
class WatchListenerService : NotificationListenerService() {
    private val callbacks = mutableMapOf<String, MediaController.Callback>()
    override fun onListenerConnected() {
        try { super.onListenerConnected() } catch (_: Throwable) {}
        LogStore.append(this, "Η υπηρεσία συνδέθηκε. Περιμένω αναπαραγωγή από Netflix / Magenta TV.")
        val manager = getSystemService(MediaSessionManager::class.java)
        val component = ComponentName(this, WatchListenerService::class.java)
        try {
            manager.addOnActiveSessionsChangedListener({ controllers -> watchAll(controllers ?: emptyList()) }, component)
            watchAll(manager.getActiveSessions(component))
        } catch (e: Throwable) { LogStore.append(this, "Σφάλμα MediaSession: ${e.message}") }
    }
    override fun onListenerDisconnected() { LogStore.append(this, "Η υπηρεσία αποσυνδέθηκε."); super.onListenerDisconnected() }
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val extras = sbn.notification.extras
        val title = extras.getCharSequence("android.title")?.toString().orEmpty()
        val text = extras.getCharSequence("android.text")?.toString().orEmpty()
        if (title.isNotBlank() || text.isNotBlank()) {
            LogStore.append(this, "ΕΙΔΟΠΟΙΗΣΗ ${LogStore.labelFor(sbn.packageName)} (${sbn.packageName}) τίτλος=«$title» κείμενο=«$text»")
        }
    }
    private fun watchAll(controllers: List<MediaController>) {
        for (controller in controllers) {
            val pkg = controller.packageName ?: continue
            logController(controller, "ενεργή συνεδρία")
            if (!callbacks.containsKey(pkg)) {
                val callback = object : MediaController.Callback() {
                    override fun onMetadataChanged(metadata: MediaMetadata?) { logController(controller, "αλλαγή τίτλου") }
                    override fun onPlaybackStateChanged(state: PlaybackState?) { logController(controller, "αλλαγή κατάστασης") }
                }
                callbacks[pkg] = callback
                try { controller.registerCallback(callback) } catch (_: Throwable) {}
            }
        }
    }
    private fun logController(controller: MediaController, why: String) {
        val pkg = controller.packageName ?: "?"
        val m = controller.metadata
        val title = m?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: m?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: ""
        val artist = m?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: ""
        val album = m?.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: ""
        val state = when (controller.playbackState?.state) {
            PlaybackState.STATE_PLAYING -> "ΠΑΙΖΕΙ"
            PlaybackState.STATE_PAUSED -> "ΠΑΥΣΗ"
            PlaybackState.STATE_STOPPED -> "ΣΤΑΜΑΤΗΣΕ"
            PlaybackState.STATE_BUFFERING -> "ΦΟΡΤΩΝΕΙ"
            else -> "κατάσταση ${controller.playbackState?.state}"
        }
        LogStore.append(this, "$why ${LogStore.labelFor(pkg)} ($pkg) $state τίτλος=«$title» καλλιτέχνης=«$artist» άλμπουμ=«$album»")
    }
}
