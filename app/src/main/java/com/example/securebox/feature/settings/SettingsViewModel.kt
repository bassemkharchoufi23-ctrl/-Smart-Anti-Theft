package tn.securebox.feature.settings

import android.app.Application
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import tn.securebox.core.alert.AlertLifecycleOwner
import tn.securebox.core.alert.EmailSender
import tn.securebox.core.alert.LocationHelper
import tn.securebox.core.alert.LocationTrackingService
import tn.securebox.core.alert.RecordedVideo
import tn.securebox.core.alert.VideoRecorder
import tn.securebox.core.crypto.BiometricVault
import tn.securebox.core.crypto.CryptoManager
import tn.securebox.core.crypto.EnvelopeEncryption
import tn.securebox.core.firebase.AuthRepository
import tn.securebox.core.firebase.FirestoreRepository
import tn.securebox.core.firebase.TrackingPoint
import tn.securebox.core.local.CustomApp
import tn.securebox.core.local.Incident
import tn.securebox.core.local.InstalledApp
import tn.securebox.core.local.InstalledApps
import tn.securebox.core.local.LocalStore
import tn.securebox.data.model.Enrollment
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

enum class AuthMethod(val label: String) {
    PIN("🔢 Code PIN"),
    PATTERN("🔷 Schéma"),
    PASSWORD("🔑 Mot de passe"),
    BIOMETRIC("👆 Empreinte / Visage")
}

enum class Tab { SETTINGS, VAULT }

/** Adresse de la page de suivi (Firebase Hosting). */
const val TRACK_PAGE_URL = "https://healthy-booth-511615-r0.web.app/tracking.html"

const val MAX_FAILS = 3
const val LOCK_MS = 60_000L

/** Options de verrouillage automatique (en secondes). -1 = jamais, 0 = immédiat. */
val AUTO_LOCK_OPTIONS: List<Int> = listOf(-1, 0, 30, 60, 300)

data class UiState(
    val loading: Boolean = true,
    val uid: String? = null,
    val initError: String? = null,
    val enrolledMethod: AuthMethod? = null,
    val chosen: AuthMethod? = null,
    val locked: Boolean = true,
    val secret: String = "",
    val confirm: String = "",
    val tab: Tab = Tab.SETTINGS,
    val email1: String = "",
    val email2: String = "",
    val email3: String = "",
    val optLoc: Boolean = true,
    val optVideo: Boolean = true,
    val verified: Boolean = false,
    val lockRemainingSec: Int = 0,
    val attemptsLeft: Int = MAX_FAILS,
    val autoLockSec: Int = -1,
    val appQuery: String = "",
    val incidents: List<Incident> = emptyList(),
    val customApps: List<CustomApp> = emptyList(),
    val customAppName: String = "",
    val customAppUrl: String = "",
    val showAppPicker: Boolean = false,
    val installedApps: List<InstalledApp> = emptyList(),
    val trackingPoints: List<TrackingPoint> = emptyList(),
    val trackingActive: Boolean = false,
    val status: String = "Initialisation…"
)

class SettingsViewModel(app: Application) : AndroidViewModel(app) {

    private val envelope = EnvelopeEncryption(app.applicationContext)
    private val auth = AuthRepository()
    private val localStore = LocalStore(app.applicationContext)

    private val _state = MutableStateFlow(UiState())
    val state = _state.asStateFlow()

    private var repo: FirestoreRepository? = null
    private var dataKey: ByteArray? = null
    private var enrollment: Enrollment? = null
    private var countdownJob: kotlinx.coroutines.Job? = null
    private var trackingJob: kotlinx.coroutines.Job? = null
    private var backgroundedAt: Long = 0L

    private var captureJob: kotlinx.coroutines.Job? = null
    private var pendingVideo: RecordedVideo? = null
    private var pendingLat: Double? = null
    private var pendingLng: Double? = null
    private var pendingAcc: Float? = null

    private var captureStartedForAttempt: Boolean = false

    init {
        viewModelScope.launch { bootstrap() }
        startCountdown()
    }

    private fun set(block: UiState.() -> UiState) { _state.value = _state.value.block() }
    private fun status(msg: String) = set { copy(status = msg) }

    // ---------- Connexion Firebase ----------

    fun retry() {
        set { copy(loading = true, initError = null, status = "Connexion…") }
        viewModelScope.launch { bootstrap() }
    }

    private suspend fun bootstrap() {
        try {
            val uid = auth.ensureSignedIn()
            val r = FirestoreRepository(uid)
            repo = r
            val enr = r.loadEnrollment()
            enrollment = enr
            val method = enr?.let {
                runCatching { AuthMethod.valueOf(it.method) }.getOrDefault(AuthMethod.PIN)
            }
            set {
                copy(
                    loading = false, uid = uid, initError = null,
                    enrolledMethod = method, locked = method != null,
                    attemptsLeft = (MAX_FAILS - localStore.getFails()).coerceAtLeast(0),
                    autoLockSec = localStore.getAutoLockSec(),
                    incidents = localStore.getIncidents(),
                    customApps = localStore.getCustomApps(),
                    status = if (method != null) "Déverrouillez avec : ${method.label}"
                    else "Choisissez votre méthode de sécurité."
                )
            }
            startTrackingObserver(r)
        } catch (e: Exception) {
            Log.e("SecureBox", "bootstrap failed", e)
            set { copy(loading = false, initError = "${e::class.java.simpleName}: ${e.message}") }
        }
    }

    // ---------- Suivi en direct ----------

    private fun startTrackingObserver(r: FirestoreRepository) {
        trackingJob?.cancel()
        trackingJob = viewModelScope.launch {
            r.observeTracking().collect { points ->
                set { copy(trackingPoints = points) }
            }
        }
    }

    fun startManualTracking() {
        val ctx = getApplication<Application>().applicationContext
        try {
            val intent = Intent(ctx, LocationTrackingService::class.java)
            ContextCompat.startForegroundService(ctx, intent)
            set { copy(trackingActive = true, status = "📍 Suivi en direct démarré.") }
        } catch (e: Exception) {
            Log.e("SecureBox", "startManualTracking failed", e)
            status("⚠️ Impossible de démarrer le suivi.")
        }
    }

    fun stopManualTracking() {
        val ctx = getApplication<Application>().applicationContext
        try {
            val intent = Intent(ctx, LocationTrackingService::class.java)
                .setAction(LocationTrackingService.ACTION_STOP)
            ctx.startService(intent)
            set { copy(trackingActive = false, status = "⏹️ Suivi arrêté.") }
        } catch (e: Exception) {
            Log.e("SecureBox", "stopManualTracking failed", e)
        }
    }

    // ---------- Cycle de vie / verrouillage automatique ----------

    fun onAppBackground() {
        backgroundedAt = System.currentTimeMillis()
    }

    fun onAppForeground() {
        val bg = backgroundedAt
        backgroundedAt = 0L
        if (bg == 0L) return
        val s = _state.value
        if (s.enrolledMethod == null || s.locked) return
        if (s.autoLockSec < 0) return   // -1 = ne jamais reverrouiller automatiquement
        val elapsed = System.currentTimeMillis() - bg
        val thresholdMs = s.autoLockSec * 1000L
        if (elapsed >= thresholdMs) {
            dataKey = null
            set { copy(locked = true, tab = Tab.SETTINGS, status = "🔒 Coffre verrouillé.") }
        }
    }

    fun onAutoLock(sec: Int) {
        localStore.setAutoLockSec(sec)
        set { copy(autoLockSec = sec) }
    }

    // ---------- Onglets ----------

    fun selectTab(t: Tab) = set { copy(tab = t) }

    // ---------- Emails & options ----------

    private fun emailsList(s: UiState) =
        listOf(s.email1, s.email2, s.email3).map { it.trim() }.filter { it.isNotEmpty() }

    private fun sha(text: String): String {
        val d = MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
        return d.joinToString("") { "%02x".format(it) }
    }

    private fun emailSignature(s: UiState) = sha(emailsList(s).joinToString(","))

    fun onEmailChange(index: Int, v: String) = set {
        val t = v.trim()
        val n = when (index) { 0 -> copy(email1 = t); 1 -> copy(email2 = t); else -> copy(email3 = t) }
        n.copy(verified = localStore.getVerifiedSignature() == emailSignature(n))
    }

    fun onOptLoc(v: Boolean) = set { copy(optLoc = v) }
    fun onOptVideo(v: Boolean) = set { copy(optVideo = v) }

    private fun isEmail(e: String) = android.util.Patterns.EMAIL_ADDRESS.matcher(e).matches()

    fun sendVerificationEmail() {
        val s = _state.value
        val emails = emailsList(s)
        if (emails.isEmpty() || emails.any { !isEmail(it) }) {
            status("⚠️ Entrez au moins un email valide.")
            return
        }
        viewModelScope.launch {
            status("📧 Envoi de l'email de test…")
            val result = EmailSender.send(emails, "Test", null, null, test = true)
            if (result.isSuccess) {
                status("✅ Email de test envoyé. Vérifiez votre boîte (et Spam), puis cochez la case.")
            } else {
                status("❌ Échec: ${result.exceptionOrNull()?.message}")
            }
        }
    }

    fun setVerified(v: Boolean) {
        val s = _state.value
        if (v) {
            if (emailsList(s).isEmpty()) return
            localStore.setVerifiedSignature(emailSignature(s))
            localStore.setCachedEmails(emailsList(s))
        } else {
            localStore.setVerifiedSignature(null)
        }
        set { copy(verified = v) }
    }

    // ---------- Saisie du verrou ----------

    fun chooseMethod(m: AuthMethod?) = set { copy(chosen = m, secret = "", confirm = "") }

    private fun clean(m: AuthMethod?, v: String) = when (m) {
        AuthMethod.PIN -> v.filter { it.isDigit() }.take(8)
        else -> v
    }

    private fun currentMethod() = _state.value.enrolledMethod ?: _state.value.chosen

    fun onSecretChange(v: String) {
        val old = _state.value
        val cleaned = clean(currentMethod(), v)

        set { copy(secret = cleaned) }

        val newState = _state.value

        if (
            newState.locked &&
            newState.enrolledMethod != null &&
            old.secret.isEmpty() &&
            cleaned.isNotEmpty() &&
            !captureStartedForAttempt
        ) {
            captureStartedForAttempt = true
            viewModelScope.launch {
                captureEvidence()
            }
        }
    }

    fun onConfirmChange(v: String) = set { copy(confirm = clean(currentMethod(), v)) }

    private fun validate(m: AuthMethod, s: String): String? = when (m) {
        AuthMethod.PIN -> if (s.length !in 4..8) "PIN : 4 à 8 chiffres." else null
        AuthMethod.PATTERN -> if (s.split("-").size < 4) "Schéma : minimum 4 points." else null
        AuthMethod.PASSWORD -> if (s.length < 6) "Mot de passe : 6 caractères minimum." else null
        AuthMethod.BIOMETRIC -> null
    }

    private fun requireVerifiedEmail(): Boolean {
        val s = _state.value
        if (emailsList(s).isEmpty()) { status("⚠️ Entrez au moins un email valide."); return false }
        if (!s.verified) { status("⚠️ Vérifiez vos emails avant de continuer."); return false }
        return true
    }

    // ---------- Création du verrou ----------

    fun setup(activity: FragmentActivity) {
        if (!requireVerifiedEmail()) return
        val m = _state.value.chosen ?: return
        if (m == AuthMethod.BIOMETRIC) setupBiometric(activity) else setupSecret(m)
    }

    private fun setupSecret(m: AuthMethod) {
        val s = _state.value.secret
        validate(m, s)?.let { status(it); return }
        if (s != _state.value.confirm) { status("⚠️ Les deux saisies ne correspondent pas."); return }
        val r = repo ?: run { status("⚠️ Firebase non connecté."); return }
        viewModelScope.launch {
            try {
                val (enr, key) = withContext(Dispatchers.Default) { envelope.enroll(s, m.name) }
                r.saveEnrollment(enr)
                enrollment = enr
                dataKey = key
                saveSettingsInternal()
                set {
                    copy(
                        enrolledMethod = m, locked = false, secret = "", confirm = "",
                        attemptsLeft = MAX_FAILS,
                        status = "✅ ${m.label} enregistré."
                    )
                }
            } catch (e: Exception) {
                Log.e("SecureBox", "setupSecret failed", e)
                status("Erreur: ${e::class.java.simpleName}: ${e.message}")
            }
        }
    }

    private fun setupBiometric(activity: FragmentActivity) {
        val r = repo ?: run { status("⚠️ Firebase non connecté."); return }
        if (!BiometricVault.isAvailable(activity)) {
            status("⚠️ Aucune biométrie forte configurée sur ce téléphone.")
            return
        }
        val key = CryptoManager.newDataKey()
        try {
            val cipher = BiometricVault.encryptCipher()
            BiometricVault.authenticate(activity, "Activer la biométrie", cipher,
                onSuccess = { c ->
                    viewModelScope.launch {
                        try {
                            val wrapped = BiometricVault.wrap(c, key)
                            val enr = Enrollment(method = AuthMethod.BIOMETRIC.name, wrappedDataKey = wrapped)
                            r.saveEnrollment(enr)
                            enrollment = enr
                            dataKey = key
                            saveSettingsInternal()
                            set {
                                copy(
                                    enrolledMethod = AuthMethod.BIOMETRIC, locked = false,
                                    attemptsLeft = MAX_FAILS,
                                    status = "✅ Biométrie activée."
                                )
                            }
                        } catch (e: Exception) {
                            Log.e("SecureBox", "setupBiometric failed", e)
                            status("Erreur: ${e::class.java.simpleName}: ${e.message}")
                        }
                    }
                },
                onError = { status("❌ $it") })
        } catch (e: Exception) {
            status("Erreur: ${e::class.java.simpleName}: ${e.message}")
        }
    }

    // ---------- Déverrouillage + tentatives ----------

    fun unlock(activity: FragmentActivity) {
        if (remainingLockMs() > 0) return
        val m = _state.value.enrolledMethod ?: return
        if (m == AuthMethod.BIOMETRIC) unlockBiometric(activity) else unlockSecret(activity)
    }

    private fun unlockSecret(lifecycleOwner: LifecycleOwner) {
        val s = _state.value.secret
        val enr = enrollment ?: return
        viewModelScope.launch {
            try {
                val key = withContext(Dispatchers.Default) { envelope.unlock(s, enr) }
                if (key == null) {
                    onWrongAttempt(lifecycleOwner)
                } else {
                    dataKey = key
                    clearPendingCapture()
                    set { copy(locked = false, secret = "", attemptsLeft = MAX_FAILS, status = "✅ Déverrouillé.") }
                    localStore.clearAttempts()
                    loadSettings()
                }
            } catch (e: Exception) {
                status("Erreur: ${e::class.java.simpleName}: ${e.message}")
            }
        }
    }

    private fun unlockBiometric(activity: FragmentActivity) {
        val enr = enrollment ?: return
        try {
            val cipher = BiometricVault.decryptCipher(enr.wrappedDataKey)
            BiometricVault.authenticate(activity, "Déverrouiller SecureBox", cipher,
                onSuccess = { c ->
                    try {
                        dataKey = BiometricVault.unwrap(c, enr.wrappedDataKey)
                        clearPendingCapture()
                        set { copy(locked = false, attemptsLeft = MAX_FAILS, status = "✅ Déverrouillé.") }
                        localStore.clearAttempts()
                        loadSettings()
                    } catch (e: Exception) {
                        status("Erreur: ${e::class.java.simpleName}: ${e.message}")
                    }
                },
                onError = { viewModelScope.launch { onWrongAttempt(activity) } })
        } catch (e: Exception) {
            status("⚠️ Clé biométrique invalide. ${e.message}")
        }
    }

    private fun remainingLockMs() = (localStore.getLockUntil() - System.currentTimeMillis()).coerceAtLeast(0)

    private fun startCountdown() {
        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            while (true) {
                val sec = (remainingLockMs() / 1000).toInt()
                set { copy(lockRemainingSec = sec) }
                delay(1000)
            }
        }
    }

    private suspend fun onWrongAttempt(lifecycleOwner: LifecycleOwner) {
        val fails = localStore.getFails() + 1
        localStore.setFails(fails)
        set {
            copy(
                secret = "",
                attemptsLeft = (MAX_FAILS - fails).coerceAtLeast(0)
            )
        }

        if (fails == 1) {
            if (!captureStartedForAttempt) {
                captureStartedForAttempt = true
                captureEvidence()
            }

            captureJob?.cancel()
            captureJob = viewModelScope.launch {
                delay(60_000L)
                val label = "Code non ressaisi après 1 tentative (${_state.value.enrolledMethod?.label ?: ""})"
                sendPendingAlert(label)
            }
            return
        }

        if (fails >= MAX_FAILS) {
            captureJob?.cancel()
            captureJob = null
            localStore.setFails(0)
            set { copy(attemptsLeft = MAX_FAILS) }
            val label = "$MAX_FAILS tentatives échouées (${_state.value.enrolledMethod?.label ?: ""})"
            sendPendingAlert(label)
            localStore.setLockUntil(System.currentTimeMillis() + LOCK_MS)
        }
    }

    private suspend fun captureEvidence() {
        val s = _state.value
        val ctx = getApplication<Application>().applicationContext

        if (s.optLoc) {
            try {
                val intent = Intent(ctx, LocationTrackingService::class.java)
                ContextCompat.startForegroundService(ctx, intent)
                set { copy(trackingActive = true) }
            } catch (e: Exception) {
                Log.e("SecureBox", "startForegroundService failed", e)
            }
        }

        val owner = AlertLifecycleOwner()
        try {
            owner.start()
            coroutineScope {
                val locJob = async {
                    if (s.optLoc) LocationHelper.getLocationFull(ctx) else null
                }
                val videoJob = async {
                    if (s.optVideo) VideoRecorder.record(ctx, owner, durationMs = 6000) else null
                }
                val loc = locJob.await()
                pendingLat = loc?.latitude
                pendingLng = loc?.longitude
                pendingAcc = loc?.accuracy
                Log.d("SecureBox", "capture loc: lat=$pendingLat lng=$pendingLng acc=$pendingAcc")
                pendingVideo = videoJob.await()
            }
        } catch (e: Exception) {
            Log.e("SecureBox", "capture failed", e)
        } finally {
            owner.destroy()
        }
    }

    private suspend fun sendPendingAlert(typeLabel: String) {
        val s = _state.value
        val emails = localStore.getCachedEmails().ifEmpty { emailsList(s) }

        if (emails.isEmpty()) {
            localStore.addIncident(
                Incident(System.currentTimeMillis(), false, "Aucun email enregistré sur cet appareil.")
            )
            set { copy(incidents = localStore.getIncidents()) }
            clearPendingCapture()
            return
        }

        val result = EmailSender.send(
            emails = emails,
            type = typeLabel,
            lat = pendingLat,
            lng = pendingLng,
            acc = pendingAcc,
            video = pendingVideo,
            trackUrl = if (s.optLoc) s.uid?.let { "$TRACK_PAGE_URL?u=$it" } else null
        )
        localStore.addIncident(
            Incident(System.currentTimeMillis(), result.isSuccess, result.exceptionOrNull()?.message)
        )
        set { copy(incidents = localStore.getIncidents()) }
        clearPendingCapture()
    }

    private fun clearPendingCapture() {
        captureJob?.cancel()
        captureJob = null
        pendingVideo = null
        pendingLat = null
        pendingLng = null
        pendingAcc = null
        captureStartedForAttempt = false
        localStore.setFails(0)
    }

    fun changeLock() {
        enrollment = null
        dataKey = null
        localStore.clearAttempts()
        captureStartedForAttempt = false
        set {
            copy(
                enrolledMethod = null, chosen = null, locked = true, attemptsLeft = MAX_FAILS,
                status = "Choisissez une nouvelle méthode."
            )
        }
    }

    // ---------- Paramètres chiffrés ----------

    private fun saveSettingsInternal() {
        val key = dataKey ?: return
        val r = repo ?: return
        val s = _state.value
        val emails = emailsList(s)

        localStore.setCachedEmails(emails)

        val json = JSONObject().apply {
            put("emails", JSONArray(emails))
            put("loc", s.optLoc)
            put("video", s.optVideo)
        }.toString()
        viewModelScope.launch {
            try { r.saveEncryptedSettings(envelope.encryptWithDataKey(json, key)) }
            catch (e: Exception) { Log.e("SecureBox", "saveSettingsInternal failed", e) }
        }
    }

    fun saveSettings() {
        if (!requireVerifiedEmail()) return
        saveSettingsInternal()
        status("✅ Paramètres chiffrés sauvegardés.")
    }

    private fun loadSettings() {
        val key = dataKey ?: return
        val r = repo ?: return
        viewModelScope.launch {
            try {
                val cipher = r.loadEncryptedSettings() ?: return@launch
                val obj = JSONObject(envelope.decryptWithDataKey(cipher, key))
                val arr = obj.optJSONArray("emails") ?: JSONArray()
                set {
                    val n = copy(
                        email1 = arr.optString(0, ""), email2 = arr.optString(1, ""), email3 = arr.optString(2, ""),
                        optLoc = obj.optBoolean("loc", true), optVideo = obj.optBoolean("video", true)
                    )
                    n.copy(verified = localStore.getVerifiedSignature() == emailSignature(n))
                }
            } catch (e: Exception) {
                Log.e("SecureBox", "loadSettings failed", e)
            }
        }
    }

    // ---------- Coffre : raccourcis web ----------

    fun onCustomAppName(v: String) = set { copy(customAppName = v) }
    fun onCustomAppUrl(v: String) = set { copy(customAppUrl = v) }

    fun addCustomApp() {
        val current = _state.value
        val enteredName = current.customAppName.trim()
        val enteredUrl = current.customAppUrl.trim()

        if (enteredUrl.isBlank()) {
            status("⚠️ Entrez l'adresse du site.")
            return
        }

        // Ajoute https:// si l'utilisateur saisit un domaine sans protocole.
        val normalizedUrl = if (
            enteredUrl.startsWith("https://", ignoreCase = true) ||
            enteredUrl.startsWith("http://", ignoreCase = true)
        ) {
            enteredUrl
        } else {
            "https://$enteredUrl"
        }

        val parsedUri = runCatching {
            android.net.Uri.parse(normalizedUrl)
        }.getOrNull()

        val scheme = parsedUri?.scheme?.lowercase()
        val host = parsedUri?.host

        if (scheme !in listOf("http", "https") || host.isNullOrBlank()) {
            status("⚠️ Adresse URL invalide. Exemple : https://example.com")
            return
        }

        // Évite les doublons d'URL.
        if (_state.value.customApps.any {
                it.url.equals(normalizedUrl, ignoreCase = true)
            }
        ) {
            status("ℹ️ Ce site est déjà dans le coffre.")
            return
        }

        if (enteredName.isNotBlank()) {
            saveCustomWebApp(enteredName, normalizedUrl)
            return
        }

        status("🔎 Récupération du nom du site…")
        viewModelScope.launch {
            val fetchedName = withContext(Dispatchers.IO) {
                fetchPageTitle(normalizedUrl)
            }

            val finalName = fetchedName
                ?.takeIf { it.isNotBlank() }
                ?: host.removePrefix("www.")
                    .substringBefore(".")
                    .replaceFirstChar { it.uppercase() }

            saveCustomWebApp(finalName, normalizedUrl)
        }
    }

    private fun saveCustomWebApp(name: String, url: String) {
        localStore.addCustomApp(CustomApp(name, url))
        set {
            copy(
                customApps = localStore.getCustomApps(),
                customAppName = "",
                customAppUrl = ""
            )
        }
        status("✅ $name ajouté.")
    }

    /**
     * Récupère le <title> d'une page web et ne garde que la première partie
     * (avant un séparateur du type « – », « - », « | », « : », « • »),
     * car de nombreux sites ajoutent un suffixe (ex. "Facebook – log in or sign up").
     * Retourne null en cas d'échec.
     */
    private fun fetchPageTitle(url: String): String? {
        var connection: HttpURLConnection? = null

        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 5000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android) SecureBox")
            }

            if (connection.responseCode !in 200..299) {
                return null
            }

            connection.inputStream.bufferedReader().use { reader ->
                val buffer = CharArray(4096)
                val html = StringBuilder()
                var totalRead = 0

                while (totalRead < 65536) {
                    val count = reader.read(buffer)
                    if (count == -1) break

                    html.append(buffer, 0, count)
                    totalRead += count

                    if (html.contains("</title>", ignoreCase = true)) break
                }

                val rawTitle = Regex(
                    "<title[^>]*>(.*?)</title>",
                    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
                )
                    .find(html.toString())
                    ?.groupValues
                    ?.getOrNull(1)
                    ?.replace(Regex("\\s+"), " ")
                    ?.replace("&amp;", "&")
                    ?.replace("&quot;", "\"")
                    ?.replace("&#039;", "'")
                    ?.replace("&apos;", "'")
                    ?.trim()

                // Ne garde que la première partie avant un séparateur courant :
                // "Facebook – log in or sign up"  -> "Facebook"
                // "Instagram • Photos and Videos" -> "Instagram"
                // "YouTube"                       -> "YouTube" (inchangé)
                rawTitle
                    ?.split(Regex("\\s*[–\\-|:•]\\s*"))
                    ?.firstOrNull { it.isNotBlank() }
                    ?.trim()
                    ?.take(60)
                    ?.ifBlank { null }
            }
        } catch (e: Exception) {
            Log.e("SecureBox", "fetchPageTitle failed for $url", e)
            null
        } finally {
            connection?.disconnect()
        }
    }

    // ---------- Coffre : applications installées sur le téléphone ----------

    fun onAppQuery(v: String) = set { copy(appQuery = v) }

    fun openAppPicker() {
        viewModelScope.launch {
            val list = withContext(Dispatchers.Default) {
                InstalledApps.list(getApplication<Application>().applicationContext)
            }
            set { copy(installedApps = list, showAppPicker = true, appQuery = "") }
        }
    }

    fun closeAppPicker() = set { copy(showAppPicker = false) }

    fun addInstalledApp(app: InstalledApp) {
        if (_state.value.customApps.any { it.packageName == app.packageName }) {
            set { copy(showAppPicker = false) }
            status("ℹ️ ${app.name} est déjà dans le coffre.")
            return
        }
        localStore.addCustomApp(CustomApp(app.name, "", app.packageName))
        set { copy(customApps = localStore.getCustomApps(), showAppPicker = false) }
        status("✅ ${app.name} ajouté au coffre.")
    }

    fun removeCustomApp(app: CustomApp) {
        localStore.removeCustomApp(app)
        set { copy(customApps = localStore.getCustomApps()) }
    }

    fun launchApp(app: CustomApp) {
        val ctx = getApplication<Application>().applicationContext
        if (app.packageName != null) {
            val ok = InstalledApps.launch(ctx, app.packageName)
            if (!ok) status("⚠️ Impossible d'ouvrir ${app.name}.")
            return
        }
        if (app.url.isNotBlank()) {
            try {
                val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(app.url))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ctx.startActivity(intent)
            } catch (e: Exception) {
                Log.e("SecureBox", "launchApp (web) failed", e)
                status("⚠️ Impossible d'ouvrir ${app.name}.")
            }
        }
    }

    fun relock() {
        dataKey = null
        captureStartedForAttempt = false
        set { copy(locked = true, tab = Tab.SETTINGS, status = "🔒 Coffre verrouillé.") }
    }
}