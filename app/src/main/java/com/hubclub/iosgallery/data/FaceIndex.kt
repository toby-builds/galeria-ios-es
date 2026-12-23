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
 * Archivo: filesDir/caras/indice.json. Se escribe a un temporal y se renombra,
 * asi un corte a mitad no deja el indice roto.
 */
class FaceIndex(context: Context) {

    private val file = File(context.filesDir, "caras/indice.json").apply { parentFile?.mkdirs() }
    private val saveGate = Mutex()

    private val records = LinkedHashMap<String, FaceRecord>()
    /** Fotos ya revisadas en las que no habia ninguna cara. */
    private val emptyPhotos = LinkedHashSet<Long>()

    init {
        load()
    }

    fun faceCount(): Int = records.size

    fun processedCount(): Int = records.values.map { it.photoId }.distinct().size + emptyPhotos.size

    fun has(photoId: Long): Boolean =
        emptyPhotos.contains(photoId) || records.values.any { it.photoId == photoId }

    fun add(record: FaceRecord) {
        records[record.id] = record
        emptyPhotos.remove(record.photoId)
    }

    fun markEmpty(photoId: Long) {
        if (records.values.none { it.photoId == photoId }) emptyPhotos.add(photoId)
    }

    /** Quita las huellas de fotos que ya no existen en la biblioteca. */
    fun prune(validPhotoIds: Set<Long>) {
        val toRemove = records.values.filter { it.photoId !in validPhotoIds }.map { it.id }
        toRemove.forEach { records.remove(it) }
        emptyPhotos.retainAll(validPhotoIds)
    }

    fun clear() {
        records.clear()
        emptyPhotos.clear()
    }

    suspend fun save() = saveGate.withLock {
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
        val empty = JSONArray()
        for (photoId in emptyPhotos) empty.put(photoId)
        val root = JSONObject()
            .put("version", 2)
            .put("faces", faces)
            .put("emptyPhotos", empty)

        val temporary = File(file.parentFile, file.name + ".tmp")
        temporary.writeText(root.toString())
        if (file.exists()) file.delete()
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
            val empty = root.optJSONArray("emptyPhotos") ?: JSONArray()
            for (i in 0 until empty.length()) emptyPhotos.add(empty.getLong(i))
        }
    }

    /**
     * Agrupa por parecido. Cada cara se compara con el centro del grupo al que
     * mas se parece; si no llega al umbral, empieza un grupo nuevo. Despues se
     * tiran los grupos con menos de `minimumPhotos` fotos distintas.
     */
    fun groups(similarity: Float = 0.62f, minimumPhotos: Int = 3): List<PersonGroup> {
        class Cluster(val members: MutableList<FaceRecord>, var centroid: FloatArray)

        val clusters = ArrayList<Cluster>()
        for (record in records.values) {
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
