package com.hubclub.iosgallery.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
 * Medida de nitidez de una foto: se achica a 1024 px de lado mayor, se pasa a
 * gris y se mira cuánto salta cada píxel respecto a sus vecinos (laplaciano).
 * Una foto nítida salta mucho; una movida o desenfocada apenas cambia.
 *
 * A 256 px (lo que hacía antes) la medida no sirve: al achicar tanto se pierde
 * justo el detalle que distingue una foto movida. Medido con fotos reales de
 * 3000x2250, a 256 px una foto con desenfoque fuerte todavía daba 150-2700,
 * igual que una nítida (279-3707). A 1024 px sí separa.
 */
private const val ANALYSIS_PX = 1024

private suspend fun sharpnessOf(context: Context, uri: Uri): Double? = withContext(Dispatchers.IO) {
    runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        var sample = 1
        while (bounds.outWidth / sample > ANALYSIS_PX || bounds.outHeight / sample > ANALYSIS_PX) sample *= 2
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
        val lapVar = sumSq / count - mean * mean

        // El salto del laplaciano depende del contraste de la foto: una pared
        // lisa salta poco aunque este nitida. Se divide por el contraste (la
        // varianza del gris) y queda un numero comparable entre fotos distintas.
        var grayMean = 0.0
        for (v in gray) grayMean += v
        grayMean /= gray.size
        var grayVar = 0.0
        for (v in gray) {
            val d = v - grayMean
            grayVar += d * d
        }
        grayVar /= gray.size
        lapVar / maxOf(grayVar, 1e-6)
    }.getOrNull()
}

/**
 * Por debajo de este número la foto se considera movida. Es la nitidez dividida
 * por el contraste de la foto, así el número sirve para fotos de cualquier tema.
 * Medido a 1024 px con fotos reales de 3000x2250: nítidas 0,013-1,35; con
 * desenfoque de 4 px 0,002-0,060; movidas de verdad 0,004-0,224. Las de prueba
 * (bloques nítidos / manchas) dan 0,12 y 0,001.
 */
private const val BLUR_THRESHOLD = 0.08

@Composable
fun BlurryScreen(
    items: List<MediaItem>,
    onOpenViewer: (List<MediaItem>, Int) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val photos = remember(items) { items.filter { it.isImage } }
    var result by remember(items) { mutableStateOf<List<Pair<MediaItem, Double>>?>(null) }
    var unreadable by remember(items) { mutableStateOf(0) }
    var done by remember(items) { mutableStateOf(0) }

    LaunchedEffect(photos) {
        val found = mutableListOf<Pair<MediaItem, Double>>()
        var i = 0
        var bad = 0
        for (photo in photos) {
            val score = sharpnessOf(context, photo.uri)
            if (score == null) {
                bad++
            } else if (score < BLUR_THRESHOLD) {
                found.add(photo to score)
            }
            i++
            if (i % 4 == 0) {
                done = i
                unreadable = bad
            }
        }
        done = photos.size
        unreadable = bad
        result = found.sortedBy { it.second }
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
                    text = "No hay fotos movidas.\nSe revisaron ${photos.size} fotos." +
                        if (unreadable > 0) "\n$unreadable no se pudieron leer." else "",
                    color = palette.secondaryText,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 40.dp)
                )
            }
        } else {
            val shown = list.map { it.first }
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(span = { GridItemSpan(3) }) {
                    Column(modifier = Modifier.fillMaxWidth().padding(start = 6.dp, top = 4.dp, bottom = 8.dp)) {
                        Text(
                            text = if (list.size == 1) "1 foto movida" else "${list.size} fotos movidas",
                            color = palette.secondaryText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "De ${photos.size} revisadas · el número es la nitidez (bajo 80 = movida)" +
                                if (unreadable > 0) " · $unreadable sin leer" else "",
                            color = palette.tertiaryText,
                            fontSize = 11.sp
                        )
                    }
                }
                items(shown, key = { it.id }) { item ->
                    val index = shown.indexOf(item)
                    val score = list.getOrNull(index)?.second ?: 0.0
                    Box {
                        MediaThumbnail(
                            item = item,
                            onClick = { onOpenViewer(shown, index) },
                            onLongClick = { onOpenViewer(shown, index) }
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(4.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0x99000000))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = (score * 1000).toInt().toString(),
                                color = Color.White,
                                fontSize = 9.sp
                            )
                        }
                    }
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
    vm: GalleryViewModel,
    onOpenViewer: (List<MediaItem>, Int) -> Unit,
    onBack: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val photos = remember(items) { items.filter { it.isImage } }
    var groups by remember(items) { mutableStateOf<List<DuplicateGroup>?>(null) }
    var done by remember(items) { mutableStateOf(0) }
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val trash = rememberTrashFlow(vm, onMessage)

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
    val list = groups
    val selectedItems = remember(selected, photos) { photos.filter { it.id in selected } }

    Column(modifier = Modifier.fillMaxSize()) {
        DetailTopBar(title = "Fotos repetidas", onBack = onBack) {
            if (list != null && list.isNotEmpty()) {
                Text(
                    text = if (selecting) "Todas" else "Seleccionar",
                    color = palette.accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            if (selecting) {
                                // Todas menos la primera de cada grupo: una copia siempre se queda.
                                selected = list.flatMap { group -> group.items.drop(1).map { it.id } }.toSet()
                            } else {
                                selecting = true
                                selected = emptySet()
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
                if (selecting) {
                    Text(
                        text = "Listo",
                        color = palette.accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                selecting = false
                                selected = emptySet()
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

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
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(
                    start = 12.dp,
                    end = 12.dp,
                    top = 4.dp,
                    bottom = if (selecting) 96.dp else 24.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                // weight y no fillMaxSize: si no, la barra de "Borrar" queda
                // debajo del borde de la pantalla y no se puede tocar.
                modifier = Modifier.weight(1f)
            ) {
                item(span = { GridItemSpan(3) }) {
                    Text(
                        text = (if (list.size == 1) "1 grupo de fotos repetidas" else "${list.size} grupos de fotos repetidas") +
                            if (selecting) " · toca para escoger" else "",
                        color = palette.secondaryText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 6.dp, top = 4.dp, bottom = 8.dp)
                    )
                }
                list.forEachIndexed { index, group ->
                    item(span = { GridItemSpan(3) }, key = "h-$index") {
                        Text(
                            text = if (group.items.size == 2) "2 parecidas" else "${group.items.size} parecidas",
                            color = palette.primaryText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 6.dp, top = 8.dp, bottom = 2.dp)
                        )
                    }
                    items(group.items, key = { "g$index-${it.id}" }) { item ->
                        val itemIndex = group.items.indexOfFirst { it.id == item.id }
                        MediaThumbnail(
                            item = item,
                            selectionMode = selecting,
                            selected = item.id in selected,
                            onClick = {
                                if (selecting) {
                                    selected = if (item.id in selected) selected - item.id else selected + item.id
                                } else {
                                    onOpenViewer(group.items, if (itemIndex >= 0) itemIndex else 0)
                                }
                            },
                            onLongClick = {
                                selecting = true
                                selected = selected + item.id
                            }
                        )
                    }
                }
            }
        }

        if (selecting && list != null && list.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.background)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Cancelar",
                    color = palette.secondaryText,
                    fontSize = 15.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            selecting = false
                            selected = emptySet()
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
                Text(
                    text = when (selected.size) {
                        0 -> "Elige las que sobran"
                        1 -> "Borrar 1 elemento"
                        else -> "Borrar ${selected.size} elementos"
                    },
                    color = if (selected.isEmpty()) palette.tertiaryText else Color(0xFFFF3B30),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = selected.isNotEmpty()) {
                            val targets = selectedItems
                            selecting = false
                            selected = emptySet()
                            trash(targets)
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}
