package tn.securebox.core.alert

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetAddress
import java.time.Instant
import java.util.Locale
import java.util.concurrent.TimeUnit

object EmailSender {
    // Le secret doit être IDENTIQUE à `const SECRET` dans Apps Script (Code.gs).
    private const val SCRIPT_URL = "https://script.google.com/macros/s/AKfycbzTzamfGXfrHNOc9547FAsjtkmwsnVaoMYRPIG1d0DmcSMr_ozcFpBD3qPybTCjL3tutA/exec"
    private const val SCRIPT_SECRET = "de3b6795f64af500d5a0396277453843"

    // Force IPv4 : certains réseaux ont une connectivité IPv6 défaillante vers Google.
    private val ipv4OnlyDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val all = Dns.SYSTEM.lookup(hostname)
            val ipv4 = all.filterIsInstance<java.net.Inet4Address>()
            return ipv4.ifEmpty { all }
        }
    }

    private val client = OkHttpClient.Builder()
        .dns(ipv4OnlyDns)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    /**
     * @param acc précision de la position en mètres (Location.accuracy), optionnelle.
     */
    suspend fun send(
        emails: List<String>,
        type: String,
        lat: Double?,
        lng: Double?,
        acc: Float? = null,
        test: Boolean = false,
        video: RecordedVideo? = null,
        trackUrl: String? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (emails.isEmpty()) return@withContext Result.failure(Exception("Aucun email."))

            // Locale.US => toujours un point décimal (jamais une virgule)
            val mapsLink = if (lat != null && lng != null) {
                "https://www.google.com/maps/search/?api=1&query=" +
                        "${"%.6f".format(Locale.US, lat)},${"%.6f".format(Locale.US, lng)}"
            } else null

            val payload = JSONObject().apply {
                put("secret", SCRIPT_SECRET)
                put("emails", JSONArray(emails))
                put("email", emails[0])
                put("type", type)
                put("time", Instant.now().toString())
                put(
                    "loc",
                    if (lat != null && lng != null)
                        JSONObject().apply {
                            put("lat", lat)
                            put("lng", lng)
                            if (acc != null) put("acc", acc.toDouble())
                        }
                    else JSONObject.NULL
                )
                put("mapsLink", mapsLink ?: JSONObject.NULL)
                put("test", test)
                put("video", video?.base64 ?: JSONObject.NULL)
                put("videoMime", video?.mime ?: JSONObject.NULL)
                put("trackUrl", trackUrl ?: JSONObject.NULL)
            }

            val body = payload.toString()
                .toRequestBody("text/plain;charset=UTF-8".toMediaType())
            val req = Request.Builder().url(SCRIPT_URL.trim()).post(body).build()

            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()

                if (raw.trimStart().startsWith("<")) {
                    return@withContext Result.failure(
                        Exception(
                            "Le script n'est pas accessible publiquement. " +
                                    "Vérifiez le déploiement Apps Script (Who has access = Anyone)."
                        )
                    )
                }

                val json = try {
                    JSONObject(raw)
                } catch (e: Exception) {
                    return@withContext Result.failure(
                        Exception("Réponse inattendue du serveur: ${raw.take(100)}")
                    )
                }

                if (!json.optBoolean("ok", false)) {
                    return@withContext Result.failure(
                        Exception(json.optString("error", "Échec d'envoi."))
                    )
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}