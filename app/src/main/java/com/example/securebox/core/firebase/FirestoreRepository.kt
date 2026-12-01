package tn.securebox.core.firebase

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import tn.securebox.data.model.Enrollment

data class TrackingPoint(
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val timeMs: Long = 0L
)

class FirestoreRepository(private val uid: String) {

    private val db = FirebaseFirestore.getInstance()
    private val meta get() = db.collection("users").document(uid).collection("meta")
    private val tracking get() = db.collection("users").document(uid).collection("tracking")

    suspend fun loadEnrollment(): Enrollment? =
        meta.document("enrollment").get().await()
            .toObject(Enrollment::class.java)

    suspend fun saveEnrollment(e: Enrollment) {
        meta.document("enrollment").set(e).await()
    }

    suspend fun saveEncryptedSettings(cipher: String) {
        meta.document("settings").set(mapOf("cipher" to cipher)).await()
    }

    suspend fun loadEncryptedSettings(): String? =
        meta.document("settings").get().await().getString("cipher")

    /** Enregistre un point de localisation lors d'un suivi en temps réel. */
    suspend fun saveTrackingPoint(lat: Double, lng: Double) {
        tracking.add(
            mapOf(
                "lat" to lat,
                "lng" to lng,
                "time" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    /**
     * Écoute en temps réel les points de suivi (du plus récent au plus ancien).
     * Le Flow émet une nouvelle liste à chaque nouveau point ajouté.
     */
    fun observeTracking(limit: Long = 100): Flow<List<TrackingPoint>> = callbackFlow {
        val registration = tracking
            .orderBy("time", Query.Direction.DESCENDING)
            .limit(limit)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val points = snapshot?.documents?.mapNotNull { doc ->
                    val lat = doc.getDouble("lat") ?: return@mapNotNull null
                    val lng = doc.getDouble("lng") ?: return@mapNotNull null
                    val time = doc.getTimestamp("time")?.toDate()?.time ?: 0L
                    TrackingPoint(lat, lng, time)
                } ?: emptyList()
                trySend(points)
            }
        awaitClose { registration.remove() }
    }

    /** Supprime tous les points de suivi (ex: après consultation ou réinitialisation). */
    suspend fun clearTracking() {
        val docs = tracking.get().await()
        docs.documents.forEach { it.reference.delete() }
    }
}