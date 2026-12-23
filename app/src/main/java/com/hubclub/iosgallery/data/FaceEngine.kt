package com.hubclub.iosgallery.data

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.FloatBuffer
import kotlin.math.exp
import kotlin.math.sqrt

/** Una cara: caja en coordenadas de la foto y los dos ojos ya ordenados. */
data class FaceBox(
    val x: Float, val y: Float, val w: Float, val h: Float,
    val leftEyeX: Float, val leftEyeY: Float,
    val rightEyeX: Float, val rightEyeY: Float,
    val score: Float
)

/**
 * Los dos modelos corriendo en el teléfono con ONNX Runtime.
 *
 * Las sesiones se crean una vez y se cierran solo cuando el indexador terminó.
 * `close()` no crea sesiones que no existan y no se llama nunca mientras haya
 * una inferencia en curso: el indexador lo hace en su bloque finally.
 */
class FaceEngine(context: Context) {

    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val dir: File = FaceModels.directory(context)
    private val lock = Any()

    private var detector: OrtSession? = null
    private var embedder: OrtSession? = null
    private var closed = false

    private fun detectorSession(): OrtSession = synchronized(lock) {
        check(!closed) { "El motor ya se cerró" }
        detector ?: env.createSession(
            File(dir, FaceModels.YUNET).absolutePath,
            OrtSession.SessionOptions()
        ).also { detector = it }
    }

    private fun embedderSession(): OrtSession = synchronized(lock) {
        check(!closed) { "El motor ya se cerró" }
        embedder ?: env.createSession(
            File(dir, FaceModels.MOBILEFACENET).absolutePath,
            OrtSession.SessionOptions()
        ).also { embedder = it }
    }

    /** Solo cierra lo que existe. Llamar dos veces no hace nada. */
    fun close() = synchronized(lock) {
        closed = true
        detector?.let { runCatching { it.close() } }
        embedder?.let { runCatching { it.close() } }
        detector = null
        embedder = null
    }

    // ------------------------------------------------------------------ lectura

    /** Abre la foto reducida y ya girada según el EXIF. */
    private fun load(context: Context, uri: Uri, max: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > max || bounds.outHeight / sample > max) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bitmap = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return null
        val rotation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                when (ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        }.getOrDefault(0f)
        if (rotation == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(rotation) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated != bitmap) bitmap.recycle()
        return rotated
    }

    // --------------------------------------------------------------- detección

    /**
     * Caras de una foto. Entrada 640x640 con el aspecto conservado (letterbox),
     * canales en BGR y valores 0..255, que es como se entrenó YuNet.
     */
    suspend fun facesOf(context: Context, uri: Uri): List<FaceBox> = withContext(Dispatchers.Default) {
        val original = load(context, uri, 1600) ?: return@withContext emptyList()
        try {
            val scale = minOf(640f / original.width, 640f / original.height)
            val scaledWidth = (original.width * scale).toInt().coerceAtLeast(1)
            val scaledHeight = (original.height * scale).toInt().coerceAtLeast(1)
            val padX = (640 - scaledWidth) / 2f
            val padY = (640 - scaledHeight) / 2f

            val scaled = Bitmap.createScaledBitmap(original, scaledWidth, scaledHeight, true)
            val canvasBitmap = Bitmap.createBitmap(640, 640, Bitmap.Config.ARGB_8888)
            Canvas(canvasBitmap).apply {
                drawColor(android.graphics.Color.BLACK)
                drawBitmap(scaled, padX, padY, Paint(Paint.FILTER_BITMAP_FLAG))
            }
            if (scaled != original) scaled.recycle()

            val argb = IntArray(640 * 640)
            canvasBitmap.getPixels(argb, 0, 640, 0, 0, 640, 640)
            canvasBitmap.recycle()
            original.recycle()

            val plane = 640 * 640
            val pixels = FloatArray(3 * plane)
            for (i in argb.indices) {
                val p = argb[i]
                // BGR: el modelo se entrenó con el orden de OpenCV
                pixels[i] = (p and 0xFF).toFloat()
                pixels[plane + i] = ((p shr 8) and 0xFF).toFloat()
                pixels[2 * plane + i] = ((p shr 16) and 0xFF).toFloat()
            }

            OnnxTensor.createTensor(
                env, FloatBuffer.wrap(pixels), longArrayOf(1, 3, 640, 640)
            ).use { tensor ->
                detectorSession().run(mapOf("input" to tensor)).use { output ->
                    decodeYunet(output, scale, padX, padY)
                }
            }
        } finally {
            if (!original.isRecycled) original.recycle()
        }
    }

    /**
     * Decodificado por escalas, como la referencia de OpenCV.
     *   cls_N/obj_N: [1, rejilla*rejilla, 1]   bbox_N: [1, rejilla*rejilla, 4]
     *   kps_N: [1, rejilla*rejilla, 10]
     * puntuación = sqrt(cls * obj); centro = (col + dx) * stride;
     * tamaño = exp(dw) * stride; puntos = (col + px) * stride.
     */
    private fun decodeYunet(
        output: OrtSession.Result,
        scale: Float,
        padX: Float,
        padY: Float
    ): List<FaceBox> {
        val candidates = ArrayList<FaceBox>()
        for (stride in STRIDES) {
            val grid = 640 / stride
            val cells = grid * grid
            val cls = floats(output, "cls_$stride", cells)
            val obj = floats(output, "obj_$stride", cells)
            val bbox = floats(output, "bbox_$stride", cells * 4)
            val kps = floats(output, "kps_$stride", cells * 10)
            if (cls == null || obj == null || bbox == null || kps == null) continue

            for (i in 0 until cells) {
                val score = sqrt(cls[i].coerceIn(0f, 1f) * obj[i].coerceIn(0f, 1f))
                if (score < SCORE_THRESHOLD) continue

                val col = (i % grid).toFloat()
                val row = (i / grid).toFloat()
                val centerX = (col + bbox[i * 4]) * stride
                val centerY = (row + bbox[i * 4 + 1]) * stride
                val width = exp(bbox[i * 4 + 2]) * stride
                val height = exp(bbox[i * 4 + 3]) * stride

                fun toImageX(value: Float) = (value - padX) / scale
                fun toImageY(value: Float) = (value - padY) / scale

                // orden del modelo: ojo derecho, ojo izquierdo, nariz, boca derecha, boca izquierda
                val rightEyeX = toImageX((col + kps[i * 10 + 0]) * stride)
                val rightEyeY = toImageY((row + kps[i * 10 + 1]) * stride)
                val leftEyeX = toImageX((col + kps[i * 10 + 2]) * stride)
                val leftEyeY = toImageY((row + kps[i * 10 + 3]) * stride)

                candidates.add(
                    FaceBox(
                        x = toImageX(centerX - width / 2f),
                        y = toImageY(centerY - height / 2f),
                        w = width / scale,
                        h = height / scale,
                        leftEyeX = leftEyeX,
                        leftEyeY = leftEyeY,
                        rightEyeX = rightEyeX,
                        rightEyeY = rightEyeY,
                        score = score
                    )
                )
            }
        }
        return nonMaximumSuppression(candidates, NMS_THRESHOLD)
    }

    /** Saca el valor de una salida por su nombre, sin depender de si hay Optional. */
    private fun valueOf(output: OrtSession.Result, name: String): Any? {
        for (entry in output) {
            if (entry.key == name) return entry.value.value
        }
        return null
    }

    /** Aplana una salida [1, N, C] a un FloatArray de N*C. */
    private fun floats(output: OrtSession.Result, name: String, expected: Int): FloatArray? {
        val value = valueOf(output, name) ?: return null
        val flat = ArrayList<Float>(expected)
        flatten(value, flat)
        if (flat.size < expected) return null
        val result = FloatArray(expected)
        for (i in 0 until expected) result[i] = flat[i]
        return result
    }

    /** Vale para FloatArray plano y para arrays anidados de cualquier forma. */
    private fun flatten(value: Any?, out: MutableList<Float>) {
        when (value) {
            is FloatArray -> for (v in value) out.add(v)
            is Float -> out.add(value)
            is Array<*> -> for (item in value) flatten(item, out)
            else -> Unit
        }
    }

    /** NMS por puntuación, con tope de candidatos como la referencia. */
    private fun nonMaximumSuppression(boxes: List<FaceBox>, threshold: Float): List<FaceBox> {
        val sorted = boxes.sortedByDescending { it.score }.take(TOP_K)
        val kept = ArrayList<FaceBox>()
        for (candidate in sorted) {
            val overlaps = kept.any { keptBox ->
                val x1 = maxOf(candidate.x, keptBox.x)
                val y1 = maxOf(candidate.y, keptBox.y)
                val x2 = minOf(candidate.x + candidate.w, keptBox.x + keptBox.w)
                val y2 = minOf(candidate.y + candidate.h, keptBox.y + keptBox.h)
                val inter = maxOf(0f, x2 - x1) * maxOf(0f, y2 - y1)
                val union = candidate.w * candidate.h + keptBox.w * keptBox.h - inter
                union > 0f && inter / union > threshold
            }
            if (!overlaps) kept.add(candidate)
        }
        return kept
    }

    // ------------------------------------------------------------------ huella

    /**
     * Huella de una cara: recorte alineado a 112x112 y 128 números normalizados.
     * El modelo que se distribuye es de verificación (dos entradas): se le pasa
     * el mismo recorte en las dos y se toma la primera fila.
     */
    suspend fun embeddingOf(context: Context, uri: Uri, box: FaceBox): FloatArray? =
        withContext(Dispatchers.Default) {
            val bitmap = load(context, uri, 1600) ?: return@withContext null
            try {
                val aligned = align(bitmap, box) ?: return@withContext null
                val argb = IntArray(112 * 112)
                aligned.getPixels(argb, 0, 112, 0, 0, 112, 112)
                aligned.recycle()

                val plane = 112 * 112
                val pixels = FloatArray(3 * plane)
                for (i in argb.indices) {
                    val p = argb[i]
                    pixels[i] = (((p shr 16) and 0xFF) - 127.5f) / 128f
                    pixels[plane + i] = (((p shr 8) and 0xFF) - 127.5f) / 128f
                    pixels[2 * plane + i] = ((p and 0xFF) - 127.5f) / 128f
                }

                OnnxTensor.createTensor(
                    env, FloatBuffer.wrap(pixels), longArrayOf(1, 3, 112, 112)
                ).use { tensor ->
                    embedderSession().run(mapOf("img1" to tensor, "img2" to tensor)).use { output ->
                        val value = valueOf(output, "embeddings")
                            ?: return@withContext null
                        val flat = ArrayList<Float>(256)
                        flatten(value, flat)
                        if (flat.size < 128) return@withContext null
                        val vector = FloatArray(128) { flat[it] }
                        normalize(vector)
                    }
                }
            } finally {
                bitmap.recycle()
            }
        }

    private fun normalize(vector: FloatArray): FloatArray {
        var norm = 0.0
        for (v in vector) norm += v.toDouble() * v
        norm = sqrt(norm)
        if (norm == 0.0) return vector
        for (i in vector.indices) vector[i] = (vector[i] / norm).toFloat()
        return vector
    }

    /**
     * Recorte alineado: se gira y se escala alrededor del CENTRO DE LOS OJOS y
     * se deja ese centro en el punto donde lo espera el modelo (56, 51.7), con
     * los ojos a 38.3 px.
     */
    private fun align(bitmap: Bitmap, box: FaceBox): Bitmap? = runCatching {
        // YuNet devuelve primero el ojo derecho del sujeto, que en la imagen
        // suele quedar a la izquierda. Se ordenan los dos por su x para que el
        // recorte salga siempre derecho, aunque la foto venga girada.
        val leftEye: Pair<Float, Float>
        val rightEye: Pair<Float, Float>
        if (box.leftEyeX <= box.rightEyeX) {
            leftEye = box.leftEyeX to box.leftEyeY
            rightEye = box.rightEyeX to box.rightEyeY
        } else {
            leftEye = box.rightEyeX to box.rightEyeY
            rightEye = box.leftEyeX to box.leftEyeY
        }

        val dx = rightEye.first - leftEye.first
        val dy = rightEye.second - leftEye.second
        val eyeDistance = sqrt(dx * dx + dy * dy)
        if (eyeDistance < 1f) return@runCatching null

        val angle = Math.toDegrees(kotlin.math.atan2(dy.toDouble(), dx.toDouble())).toFloat()
        val scale = 38.3f / eyeDistance
        val eyeCenterX = (leftEye.first + rightEye.first) / 2f
        val eyeCenterY = (leftEye.second + rightEye.second) / 2f

        val matrix = Matrix()
        matrix.postTranslate(-eyeCenterX, -eyeCenterY)
        matrix.postRotate(-angle)
        matrix.postScale(scale, scale)
        matrix.postTranslate(56f, 51.7f)

        val out = Bitmap.createBitmap(112, 112, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(bitmap, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
        out
    }.getOrNull()

    companion object {
        private val STRIDES = intArrayOf(8, 16, 32)
        private const val SCORE_THRESHOLD = 0.6f
        private const val NMS_THRESHOLD = 0.3f
        private const val TOP_K = 5000
    }
}
