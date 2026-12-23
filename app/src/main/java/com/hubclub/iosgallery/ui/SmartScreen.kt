package com.hubclub.iosgallery.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hubclub.iosgallery.model.MediaItem
import com.hubclub.iosgallery.ui.theme.GalleryTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Medida de nitidez de una foto: se achica a 256 px, se pasa a gris y se mira
 * cuánto salta cada píxel respecto a sus vecinos (laplaciano). Una foto nítida
 * salta mucho; una movida o desenfocada apenas cambia y da un número bajo.
 * Devuelve null si la foto no se puede leer.
 */
private suspend fun sharpnessOf(context: Context, uri: Uri): Double? = withContext(Dispatchers.IO) {
    runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        var sample = 1
        while (bounds.outWidth / sample > 256 || bounds.outHeight / sample > 256) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bmp = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return@runCatching null

        val w = bmp.width
        val h = bmp.height
        if (w < 8 || h < 8) return@runCatching null
        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)
        bmp.recycle()

        val gray = FloatArray(w * h)
        for (i in pixels.indices) {
            val p = pixels[i]
            gray[i] = 0.299f * ((p shr 16) and 0xFF) + 0.587f * ((p shr 8) and 0xFF) + 0.114f * (p and 0xFF)
        }
        var sum = 0.0
        var sumSq = 0.0
        var count = 0
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val i = row + x
                val lap = 4f * gray[i] - gray[i - 1] - gray[i + 1] - gray[i - w] - gray[i + w]
                sum += lap
                sumSq += lap.toDouble() * lap
                count++
            }
        }
        if (count == 0) return@runCatching null
        val mean = sum / count
        sumSq / count - mean * mean
    }.getOrNull()
}

/** Por debajo de este número la foto se considera movida. */
private const val BLUR_THRESHOLD = 14.0

@Composable
fun BlurryScreen(
    items: List<MediaItem>,
    onOpenViewer: (List<MediaItem>, Int) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val photos = remember(items) { items.filter { it.isImage } }
    var result by remember(items) { mutableStateOf<List<MediaItem>?>(null) }
    var done by remember(items) { mutableStateOf(0) }

    LaunchedEffect(photos) {
        val found = mutableListOf<MediaItem>()
        var i = 0
        for (photo in photos) {
            val score = sharpnessOf(context, photo.uri)
            if (score != null && score < BLUR_THRESHOLD) found.add(photo)
            i++
            if (i % 4 == 0) done = i
        }
        done = photos.size
        result = found
    }

    val palette = GalleryTheme.palette
    Column(modifier = Modifier.fillMaxSize()) {
        DetailTopBar(title = "Fotos borrosas", onBack = onBack)
        val list = result
        if (list == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(
                        color = palette.tertiaryText,
                        strokeWidth = 2.dp,
                        modifier = Modifier.padding(bottom = 14.dp)
                    )
                    Text(
                        text = "Revisando $done de ${photos.size}",
                        color = palette.secondaryText,
                        fontSize = 14.sp
                    )
                }
            }
        } else if (list.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "No hay fotos movidas.\nSe revisaron ${photos.size} fotos.",
                    color = palette.secondaryText,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 40.dp)
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(3) }) {
                    Text(
                        text = if (list.size == 1) "1 foto movida" else "${list.size} fotos movidas",
                        color = palette.secondaryText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 6.dp, top = 4.dp, bottom = 8.dp)
                    )
                }
                items(list, key = { it.id }) { item ->
                    val index = list.indexOf(item)
                    MediaThumbnail(
                        item = item,
                        onClick = { onOpenViewer(list, index) },
                        onLongClick = { onOpenViewer(list, index) }
                    )
                }
            }
        }
    }
}

/**
 * Huella de la foto (dHash): se achica a 9x8 en gris y se apunta, para cada
 * punto, si es más claro que el de al lado. Dos fotos iguales dan la misma
 * huella; dos parecidas se diferencian en pocos puntos.
 */
private suspend fun hashOf(context: Context, uri: Uri): Long? = withContext(Dispatchers.IO) {
    runCatching {
        val opts = BitmapFactory.Options().apply {
            inSampleSize = 8
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bmp = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return@runCatching null
        val small = Bitmap.createScaledBitmap(bmp, 9, 8, true)
        bmp.recycle()
        val pixels = IntArray(9 * 8)
        small.getPixels(pixels, 0, 9, 0, 0, 9, 8)
        small.recycle()
        var hash = 0L
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val left = pixels[y * 9 + x]
                val right = pixels[y * 9 + x + 1]
                val l = 0.299f * ((left shr 16) and 0xFF) + 0.587f * ((left shr 8) and 0xFF) + 0.114f * (left and 0xFF)
                val r = 0.299f * ((right shr 16) and 0xFF) + 0.587f * ((right shr 8) and 0xFF) + 0.114f * (right and 0xFF)
                hash = (hash shl 1) or (if (l > r) 1L else 0L)
            }
        }
        hash
    }.getOrNull()
}

/** Cuántos puntos de la huella pueden diferir y seguir siendo "la misma foto". */
private const val SAME_PHOTO_BITS = 6

private fun distance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

data class DuplicateGroup(val items: List<MediaItem>)

@Composable
fun DuplicatesScreen(
    items: List<MediaItem>,
    onOpenViewer: (List<MediaItem>, Int) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val photos = remember(items) { items.filter { it.isImage } }
    var groups by remember(items) { mutableStateOf<List<DuplicateGroup>?>(null) }
    var done by remember(items) { mutableStateOf(0) }

    LaunchedEffect(photos) {
        val hashes = ArrayList<Pair<MediaItem, Long>>(photos.size)
        var i = 0
        for (photo in photos) {
            val h = hashOf(context, photo.uri)
            if (h != null) hashes.add(photo to h)
            i++
            if (i % 4 == 0) done = i
        }
        done = photos.size
        val clusters = mutableListOf<MutableList<Pair<MediaItem, Long>>>()
        for (entry in hashes) {
            val target = clusters.firstOrNull { cluster ->
                distance(cluster.first().second, entry.second) <= SAME_PHOTO_BITS
            }
            if (target != null) target.add(entry) else clusters.add(mutableListOf(entry))
        }
        groups = clusters
            .filter { it.size > 1 }
            .map { cluster -> DuplicateGroup(cluster.map { it.first }) }
            .sortedByDescending { it.items.size }
    }

    val palette = GalleryTheme.palette
    Column(modifier = Modifier.fillMaxSize()) {
        DetailTopBar(title = "Fotos repetidas", onBack = onBack)
        val list = groups
        if (list == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(
                        color = palette.tertiaryText,
                        strokeWidth = 2.dp,
                        modifier = Modifier.padding(bottom = 14.dp)
                    )
                    Text(
                        text = "Comparando $done de ${photos.size}",
                        color = palette.secondaryText,
                        fontSize = 14.sp
                    )
                }
            }
        } else if (list.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "No hay fotos repetidas.\nSe compararon ${photos.size} fotos.",
                    color = palette.secondaryText,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 40.dp)
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }) {
                    Text(
                        text = if (list.size == 1) "1 grupo de fotos repetidas" else "${list.size} grupos de fotos repetidas",
                        color = palette.secondaryText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 2.dp, top = 4.dp, bottom = 8.dp)
                    )
                }
                items(count = list.size, key = { list[it].items.first().id }) { index ->
                    val group = list[index]
                    AlbumCard(
                        name = if (group.items.size == 2) "2 parecidas" else "${group.items.size} parecidas",
                        count = group.items.size,
                        cover = group.items.firstOrNull(),
                        onClick = { onOpenViewer(group.items, 0) },
                        onLongClick = { onOpenViewer(group.items, 0) }
                    )
                }
            }
        }
    }
}
