package tn.securebox.core.alert

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.util.Base64
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume

data class RecordedVideo(val base64: String, val mime: String)

object VideoRecorder {

    /**
     * Poignée sur un enregistrement en cours.
     * Permet de l'arrêter à tout moment (sur une tentative ratée, un timeout, ou
     * un déverrouillage réussi) et de récupérer le résultat via [await].
     */
    class Session internal constructor(
        private val recording: Recording,
        private val resultDeferred: CompletableDeferred<RecordedVideo?>,
        private val mainHandler: android.os.Handler,
        private val maxDurationRunnable: Runnable
    ) {
        private var stopped = false

        /** Arrête l'enregistrement maintenant (idempotent). Le résultat arrive via [await]. */
        fun stop() {
            if (stopped) return
            stopped = true
            mainHandler.removeCallbacks(maxDurationRunnable)
            try {
                recording.stop()
            } catch (e: Exception) {
                Log.e("VideoRecorder", "stop() a échoué", e)
                if (!resultDeferred.isCompleted) resultDeferred.complete(null)
            }
        }

        /** Arrête l'enregistrement sans avoir besoin du résultat (vidéo jetée). */
        fun cancel() = stop()

        /** Suspend jusqu'à ce que le fichier soit finalisé (après [stop] ou l'expiration de la durée max). */
        suspend fun await(): RecordedVideo? = resultDeferred.await()
    }

    /**
     * Démarre un enregistrement (caméra frontale, sans aperçu affiché) qui continue
     * jusqu'à [maxDurationMs] ou jusqu'à l'appel de [Session.stop]/[Session.cancel].
     * Retourne null si la caméra est indisponible, si la permission CAMERA manque,
     * ou en cas d'erreur de liaison caméra.
     * L'audio n'est enregistré que si la permission RECORD_AUDIO est accordée.
     */
    @SuppressLint("MissingPermission")
    suspend fun start(
        context: Context,
        lifecycleOwner: LifecycleOwner,
        maxDurationMs: Long = 70_000
    ): Session? = suspendCancellableCoroutine { cont ->
        try {
            val hasCamera = ContextCompat.checkSelfPermission(
                context, Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
            val hasAudio = ContextCompat.checkSelfPermission(
                context, Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED

            if (!hasCamera) {
                Log.e("VideoRecorder", "Permission CAMERA non accordée")
                cont.resume(null)
                return@suspendCancellableCoroutine
            }

            val providerFuture = ProcessCameraProvider.getInstance(context)
            providerFuture.addListener({
                try {
                    val provider = providerFuture.get()
                    val recorder = Recorder.Builder()
                        .setQualitySelector(QualitySelector.from(Quality.LOWEST))
                        .build()
                    val videoCapture = VideoCapture.withOutput(recorder)

                    provider.unbindAll()
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_FRONT_CAMERA,
                        videoCapture
                    )

                    val outFile = File.createTempFile("alert_", ".mp4", context.cacheDir)
                    val outputOptions = FileOutputOptions.Builder(outFile).build()

                    var pending = videoCapture.output.prepareRecording(context, outputOptions)
                    if (hasAudio) pending = pending.withAudioEnabled()

                    val resultDeferred = CompletableDeferred<RecordedVideo?>()
                    val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

                    val recording: Recording = pending
                        .start(ContextCompat.getMainExecutor(context)) { event ->
                            if (event is VideoRecordEvent.Finalize) {
                                provider.unbindAll()
                                if (event.hasError()) {
                                    Log.e("VideoRecorder", "Erreur: ${event.error}")
                                    outFile.delete()
                                    if (!resultDeferred.isCompleted) resultDeferred.complete(null)
                                } else {
                                    try {
                                        val bytes = outFile.readBytes()
                                        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                                        outFile.delete()
                                        if (!resultDeferred.isCompleted) {
                                            resultDeferred.complete(
                                                RecordedVideo("data:video/mp4;base64,$b64", "video/mp4")
                                            )
                                        }
                                    } catch (e: Exception) {
                                        Log.e("VideoRecorder", "Lecture échouée", e)
                                        if (!resultDeferred.isCompleted) resultDeferred.complete(null)
                                    }
                                }
                            }
                        }

                    lateinit var session: Session
                    val maxDurationRunnable = Runnable { session.stop() }
                    session = Session(recording, resultDeferred, mainHandler, maxDurationRunnable)
                    mainHandler.postDelayed(maxDurationRunnable, maxDurationMs)

                    if (cont.isActive) cont.resume(session)

                    cont.invokeOnCancellation { session.stop() }
                } catch (e: Exception) {
                    Log.e("VideoRecorder", "Bind échoué", e)
                    if (cont.isActive) cont.resume(null)
                }
            }, ContextCompat.getMainExecutor(context))
        } catch (e: Exception) {
            Log.e("VideoRecorder", "Init échouée", e)
            if (cont.isActive) cont.resume(null)
        }
    }

    /**
     * Compat : enregistre une courte vidéo à durée fixe en un seul appel suspendu.
     * Conservé pour tout appelant existant qui n'a pas besoin de contrôler l'arrêt manuellement.
     */
    suspend fun record(
        context: Context,
        lifecycleOwner: LifecycleOwner,
        durationMs: Long = 6000
    ): RecordedVideo? {
        val session = start(context, lifecycleOwner, maxDurationMs = durationMs) ?: return null
        return session.await()
    }
}