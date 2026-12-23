package com.hubclub.iosgallery.data

import android.content.Context
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Una cara concreta de una foto. Una foto puede tener varias. */
data class FaceRecord(
    val id: String,
    val photoId: Long,
    val embedding: FloatArray
)

/** Un grupo de caras que se parecen: una persona. */
data class PersonGroup(
    /** Estable: sale de la foto mas antigua del grupo, no del orden de la lista. */
    val id: Long,
    val coverPhotoId: Long,
    val photoIds: List<Long>,
    val faceCount: Int
)

/**
 * Guarda las huellas y arma los grupos.
 *
 * Archivo: filesDir/caras/indice.json. Se escribe a un temporal y se renombra
 * encima (renameTo reemplaza de forma atomica en Android), asi que un corte a
 * mitad no pierde el indice que ya habia.
 *
 * Todo el estado va bajo `lock`: lo escribe el indexador en un hilo de trabajo y
 * lo lee la pantalla en el hilo principal.
 */
class FaceIndex(context: Context) {

    private val file = File(context.filesDir, "caras/indice.json").apply { parentFile?.mkdirs() }
    private val saveGate = Mutex()
    private val lock = Any()

    private val records = LinkedHashMap<String, FaceRecord>()
    /** Fotos ya terminadas: con caras guardadas o revisadas sin ninguna. */
    private val processedPhotos = LinkedHashSet<Long>()

    init {
        load()
    }

    fun faceCount(): Int = synchronized(lock) { records.size }

    fun processedCount(): Int = synchronized(lock) { processedPhotos.size }

    /** Una foto a medias NO cuenta como hecha: si se corto, se vuelve a intentar. */
    fun has(photoId: Long): Boolean = synchronized(lock) { processedPhotos.contains(photoId) }

    /**
     * Guarda las caras de una foto y la marca terminada, todo de una vez. Si la
     * foto tenia cuatro caras y se corto en la segunda, no se guarda nada de ella.
     */
    fun commitPhoto(photoId: Long, faces: List<FloatArray>) {
        synchronized(lock) {
            for (vector in faces) {
                val record = FaceRecord(UUID.randomUUID().toString(), photoId, vector)
                records[record.id] = record
            }
            processedPhotos.add(photoId)
        }
    }

    /** Quita las huellas de fotos que ya no existen en la biblioteca. */
    fun prune(validPhotoIds: Set<Long>) {
        synchronized(lock) {
            val toRemove = records.values.filter { it.photoId !in validPhotoIds }.map { it.id }
            toRemove.forEach { records.remove(it) }
            processedPhotos.retainAll(validPhotoIds)
        }
    }

    fun clear() {
        synchronized(lock) {
            records.clear()
            processedPhotos.clear()
        }
    }

    suspend fun save() = saveGate.withLock {
        val root = synchronized(lock) {
            val faces = JSONArray()
            for (record in records.values) {
                val item = JSONObject()
                item.put("id", record.id)
                item.put("photoId", record.photoId)
                val vector = JSONArray()
                for (value in record.embedding) vector.put(value.toDouble())
                item.put("embedding", vector)
                faces.put(item)
            }
            val done = JSONArray()
            for (photoId in processedPhotos) done.put(photoId)
            JSONObject()
                .put("version", 3)
                .put("faces", faces)
                .put("processedPhotos", done)
        }

        val temporary = File(file.parentFile, file.name + ".tmp")
        temporary.writeText(root.toString())
        // renameTo reemplaza el destino; NO se borra antes, para no quedarse sin nada
        if (!temporary.renameTo(file)) {
            temporary.copyTo(file, overwrite = true)
            temporary.delete()
        }
    }

    private fun load() {
        if (!file.exists()) return
        runCatching {
            val root = JSONObject(file.readText())
            val faces = root.optJSONArray("faces") ?: JSONArray()
            for (i in 0 until faces.length()) {
                val item = faces.getJSONObject(i)
                val vector = item.getJSONArray("embedding")
                val embedding = FloatArray(vector.length()) { vector.getDouble(it).toFloat() }
                val record = FaceRecord(
                    id = item.optString("id").ifBlank { UUID.randomUUID().toString() },
                    photoId = item.getLong("photoId"),
                    embedding = embedding
                )
                records[record.id] = record
            }
            val done = root.optJSONArray("processedPhotos")
                ?: root.optJSONArray("emptyPhotos")
                ?: JSONArray()
            for (i in 0 until done.length()) processedPhotos.add(done.getLong(i))
            // version 2 no guardaba las fotos con caras como terminadas
            if (root.optInt("version", 2) < 3) {
                for (record in records.values) processedPhotos.add(record.photoId)
            }
        }
    }

    /**
     * Agrupa por parecido. Cada cara se compara con el centro del grupo al que
     * mas se parece; si no llega al umbral, empieza un grupo nuevo. Despues se
     * tiran los grupos con menos de `minimumPhotos` fotos distintas.
     *
     * 0.62 y 2 fotos son PROVISIONALES: medidos con fotos de prueba, no con la
     * biblioteca de Toby.
     */
    fun groups(similarity: Float = 0.62f, minimumPhotos: Int = 2): List<PersonGroup> {
        class Cluster(val members: MutableList<FaceRecord>, var centroid: FloatArray)

        val snapshot = synchronized(lock) { records.values.toList() }

        val clusters = ArrayList<Cluster>()
        for (record in snapshot) {
            var best: Cluster? = null
            var bestScore = -1f
            for (cluster in clusters) {
                val score = cosine(cluster.centroid, record.embedding)
                if (score > bestScore) {
                    bestScore = score
                    best = cluster
                }
            }
            if (best != null && bestScore >= similarity) {
                best.members.add(record)
                best.centroid = centroidOf(best.members)
            } else {
                clusters.add(Cluster(mutableListOf(record), record.embedding.copyOf()))
            }
        }

        return clusters
            .map { cluster -> cluster.members.map { it.photoId }.distinct() }
            .filter { photoIds -> photoIds.size >= minimumPhotos }
            .map { photoIds ->
                val sorted = photoIds.sorted()
                PersonGroup(
                    id = sorted.first(),
                    coverPhotoId = sorted.first(),
                    photoIds = sorted,
                    faceCount = photoIds.size
                )
            }
            .sortedByDescending { it.photoIds.size }
    }

    private fun cosine(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size) return -1f
        var dot = 0f
        for (i in a.indices) dot += a[i] * b[i]
        return dot
    }

    private fun centroidOf(members: List<FaceRecord>): FloatArray {
        if (members.isEmpty()) return FloatArray(0)
        val size = members.first().embedding.size
        val sum = FloatArray(size)
        for (member in members) {
            for (i in 0 until size) sum[i] += member.embedding[i]
        }
        var norm = 0.0
        for (v in sum) norm += v.toDouble() * v
        norm = kotlin.math.sqrt(norm)
        if (norm == 0.0) return sum
        return FloatArray(size) { (sum[it] / norm).toFloat() }
    }
}
