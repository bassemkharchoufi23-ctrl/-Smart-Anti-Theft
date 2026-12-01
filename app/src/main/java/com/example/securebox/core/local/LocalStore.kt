package tn.securebox.core.local

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Incident(val time: Long, val ok: Boolean, val error: String? = null)

/** iconUrl : URL du favicon (pour les raccourcis web). Pour une app installée, l'icône est lue
 *  directement depuis le système via packageName, iconUrl reste alors null. */
data class CustomApp(
    val name: String,
    val url: String = "",
    val packageName: String? = null,
    val iconUrl: String? = null
)

class LocalStore(context: Context) {
    private val prefs = context.getSharedPreferences("securebox_local", Context.MODE_PRIVATE)

    fun getFails(): Int = prefs.getInt("fails", 0)
    fun setFails(v: Int) = prefs.edit().putInt("fails", v).apply()
    fun getLockUntil(): Long = prefs.getLong("lockUntil", 0L)
    fun setLockUntil(v: Long) = prefs.edit().putLong("lockUntil", v).apply()
    fun clearAttempts() { setFails(0); setLockUntil(0) }

    fun getVerifiedSignature(): String? = prefs.getString("verifiedSig", null)
    fun setVerifiedSignature(sig: String?) = prefs.edit().putString("verifiedSig", sig).apply()

    fun getCachedEmails(): List<String> {
        val raw = prefs.getString("cachedEmails", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.getString(it) }.filter { it.isNotBlank() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun setCachedEmails(emails: List<String>) {
        prefs.edit().putString("cachedEmails", JSONArray(emails).toString()).apply()
    }

    /** Délai (en secondes) avant verrouillage automatique du coffre. -1 = jamais, 0 = immédiat. */
    fun getAutoLockSec(): Int = prefs.getInt("autoLockSec", -1)
    fun setAutoLockSec(sec: Int) = prefs.edit().putInt("autoLockSec", sec).apply()

    fun getIncidents(): List<Incident> {
        val arr = JSONArray(prefs.getString("incidents", "[]") ?: "[]")
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Incident(o.optLong("time"), o.optBoolean("ok"), o.optString("error").ifEmpty { null })
        }
    }

    fun addIncident(i: Incident) {
        val list = (listOf(i) + getIncidents()).take(10)
        val arr = JSONArray()
        list.forEach { inc ->
            arr.put(JSONObject().apply {
                put("time", inc.time); put("ok", inc.ok); put("error", inc.error ?: "")
            })
        }
        prefs.edit().putString("incidents", arr.toString()).apply()
    }

    fun getCustomApps(): List<CustomApp> {
        val arr = JSONArray(prefs.getString("customApps", "[]") ?: "[]")
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            CustomApp(
                name = o.optString("name"),
                url = o.optString("url"),
                packageName = o.optString("package").ifEmpty { null },
                iconUrl = o.optString("icon").ifEmpty { null }
            )
        }
    }

    private fun saveCustomApps(list: List<CustomApp>) {
        val arr = JSONArray()
        list.forEach { a ->
            arr.put(JSONObject().apply {
                put("name", a.name)
                put("url", a.url)
                put("package", a.packageName ?: "")
                put("icon", a.iconUrl ?: "")
            })
        }
        prefs.edit().putString("customApps", arr.toString()).apply()
    }

    fun addCustomApp(app: CustomApp) = saveCustomApps(getCustomApps() + app)

    fun removeCustomApp(app: CustomApp) = saveCustomApps(
        getCustomApps().filterNot { it.name == app.name && it.url == app.url && it.packageName == app.packageName }
    )
}