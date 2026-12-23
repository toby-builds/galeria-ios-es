package com.hubclub.iosgallery.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * El paquete del modelo: dos archivos .onnx que se bajan UNA sola vez y quedan
 * en el almacenamiento privado de la app (filesDir/caras/modelos). Es el único
 * código de la app que abre una conexión.
 */
object FaceModels {

    const val YUNET = "yunet.onnx"
    const val MOBILEFACENET = "mobilefacenet.onnx"

    private const val YUNET_URL =
        "https://github.com/opencv/opencv_zoo/raw/main/models/face_detection_yunet/face_detection_yunet_2023mar.onnx"
    private const val YUNET_SHA = "8f2383e4dd3cfbb4553ea8718107fc0423210dc964f9f4280604804ed2552fa4"
    private const val YUNET_BYTES = 232_589L

    private const val MOBILEFACENET_URL =
        "https://huggingface.co/sangwan001/findly-mobilefacenet/resolve/main/mobilefacenet.onnx"
    private const val MOBILEFACENET_SHA = "de7150c674bf0102a5dd35967beec8c69b784051fed4de0ff0b685354dbd5b52"
    private const val MOBILEFACENET_BYTES = 4_319_820L

    private val gate = Mutex()

    fun directory(context: Context): File =
        File(context.filesDir, "caras/modelos").apply { mkdirs() }

    private data class Spec(
        val name: String,
        val url: String,
        val sha: String,
        val bytes: Long
    )

    private val specs = listOf(
        Spec(YUNET, YUNET_URL, YUNET_SHA, YUNET_BYTES),
        Spec(MOBILEFACENET, MOBILEFACENET_URL, MOBILEFACENET_SHA, MOBILEFACENET_BYTES)
    )

    /** Los dos archivos están y coinciden en tamaño y huella. */
    fun ready(context: Context): Boolean {
        val dir = directory(context)
        return specs.all { spec ->
            val file = File(dir, spec.name)
            file.exists() && file.length() == spec.bytes && sha256(file).equals(spec.sha, true)
        }
    }

    sealed class Result {
        object Ready : Result()
        /** Está con datos móviles y no dio permiso: hay que preguntarle. */
        object NeedsMeteredConsent : Result()
        data class Failed(val message: String) : Result()
    }

    fun onWifi(context: Context): Boolean {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = manager.activeNetwork ?: return false
        val caps = manager.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    /**
     * Deja los dos modelos listos. `allowMetered` viene de la pregunta de la app:
     * "no estás en Wi-Fi, esto consume más datos, ¿quieres hacerlo?".
     * Un solo candado: dos llamadas a la vez no bajan el mismo archivo dos veces.
     */
    suspend fun ensure(
        context: Context,
        allowMetered: Boolean,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result = gate.withLock {
        withContext(Dispatchers.IO) {
            if (ready(context)) return@withContext Result.Ready
            if (!onWifi(context) && !allowMetered) return@withContext Result.NeedsMeteredConsent

            val dir = directory(context)
            for ((index, spec) in specs.withIndex()) {
                val target = File(dir, spec.name)
                if (target.exists() && target.length() == spec.bytes &&
                    sha256(target).equals(spec.sha, true)
                ) continue

                val part = File(dir, "${spec.name}.part")
                try {
                    download(spec.url, part) { done, total ->
                        val slice = if (total > 0) done.toFloat() / total else 0f
                        onProgress(
                            (index + slice) / specs.size,
                            "Bajando ${spec.name}"
                        )
                    }
                    if (part.length() != spec.bytes) error("El archivo llegó incompleto")
                    if (!sha256(part).equals(spec.sha, true)) error("El archivo llegó dañado")
                    if (target.exists()) target.delete()
                    if (!part.renameTo(target)) error("No se pudo guardar el modelo")
                } catch (cancelled: CancellationException) {
                    // Cancelar no es fallar: se limpia y se propaga.
                    part.delete()
                    throw cancelled
                } catch (failure: Throwable) {
                    part.delete()
                    return@withContext Result.Failed(
                        "No se pudo bajar el paquete de caras: " +
                            (failure.message ?: "sin conexión") +
                            ". Puedes reintentar cuando quieras."
                    )
                }
            }
            onProgress(1f, "Modelo listo")
            if (ready(context)) Result.Ready
            else Result.Failed("El paquete quedó incompleto. Reintenta la descarga.")
        }
    }

    private fun download(url: String, target: File, onProgress: (Long, Long) -> Unit) {
        // El hilo se interrumpe cuando la corrutina se cancela: se corta la lectura.
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            requestMethod = "GET"
        }
        try {
            connection.connect()
            if (connection.responseCode !in 200..299) {
                error("El servidor respondió ${connection.responseCode}")
            }
            val total = connection.contentLengthLong
            connection.inputStream.use { input ->
                FileOutputStream(target).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        if (Thread.currentThread().isInterrupted) break
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        done += read
                        onProgress(done, total)
                    }
                    output.flush()
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun sha256(file: File): String {
        if (!file.exists()) return ""
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
