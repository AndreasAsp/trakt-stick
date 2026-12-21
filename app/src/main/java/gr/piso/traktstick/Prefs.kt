package gr.piso.traktstick
import android.content.Context
object Prefs {
    private fun p(c: Context) = c.getSharedPreferences("trakt", Context.MODE_PRIVATE)
    fun get(c: Context, k: String): String = try { p(c).getString(k, "") ?: "" } catch (_: Throwable) { "" }
    fun put(c: Context, k: String, v: String) { try { p(c).edit().putString(k, v).apply() } catch (_: Throwable) {} }
    fun clientId(c: Context) = get(c, "client_id").trim()
    fun clientSecret(c: Context) = get(c, "client_secret").trim()
    fun accessToken(c: Context) = get(c, "access_token").trim()
    fun loggedIn(c: Context) = clientId(c).isNotEmpty() && accessToken(c).isNotEmpty()
}
