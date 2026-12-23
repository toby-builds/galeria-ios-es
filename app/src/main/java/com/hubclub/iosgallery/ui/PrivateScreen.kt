package com.hubclub.iosgallery.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hubclub.iosgallery.model.MediaItem
import com.hubclub.iosgallery.model.TrashEntry
import com.hubclub.iosgallery.ui.theme.GalleryTheme
import com.hubclub.iosgallery.util.DateGroup
import java.io.File

/**
 * The private folder. Its contents live in app storage, so they never appear in
 * the library, the albums, favourites or search. Nothing leaves the phone.
 */
@Composable
fun PrivateScreen(
    entries: List<TrashEntry>,
    privateDir: File,
    vm: GalleryViewModel,
    onBack: () -> Unit,
    onMessage: (String) -> Unit
) {
    val palette = GalleryTheme.palette
    var selected by remember { mutableStateOf<Set<Long>>(emptySet()) }

    val items = remember(entries) {
        entries.map { entry ->
            MediaItem(
                id = entry.id.hashCode().toLong(),
                uri = Uri.fromFile(File(privateDir, entry.fileName)),
                name = entry.name,
                mimeType = entry.mimeType,
                isVideo = entry.isVideo,
                dateMillis = entry.dateMillis,
                sizeBytes = entry.sizeBytes,
                width = entry.width,
                height = entry.height,
                bucketId = 0L,
                bucketName = "Carpeta privada",
                durationMs = 0L
            )
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(palette.background)) {
        DetailTopBar(title = "Carpeta privada", onBack = onBack) {
            if (items.isNotEmpty()) {
                Text(
                    text = if (selected.size == items.size) "Quitar selección" else "Seleccionar todo",
                    color = palette.accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .glassClickable(pressedScale = 0.94f, onClick = {
                            selected = if (selected.size == items.size) {
                                emptySet()
                            } else {
                                items.map { it.id }.toSet()
                            }
                        })
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            if (items.isEmpty()) {
                EmptyState(
                    icon = GalleryIcons.Shield,
                    title = "La carpeta privada está vacía",
                    message = "Lo que muevas aquí no aparece en Fotos, ni en Álbumes, ni en Favoritos, ni en la búsqueda. Se queda en este teléfono."
                )
            } else {
                MediaGrid(
                    groups = remember(items) { listOf(DateGroup("", items)) },
                    favorites = emptySet(),
                    selectionMode = true,
                    selectedIds = selected,
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    bottomPadding = 96.dp,
                    showHeaders = false,
                    onItemClick = { item ->
                        selected = if (item.id in selected) selected - item.id else selected + item.id
                    },
                    onItemLongClick = { item ->
                        selected = if (item.id in selected) selected - item.id else selected + item.id
                    }
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.background)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start
        ) {
            Text(
                text = when (selected.size) {
                    0 -> "Sacar de privada"
                    1 -> "Sacar 1 elemento"
                    else -> "Sacar ${selected.size} elementos"
                },
                color = if (selected.isEmpty()) palette.tertiaryText else palette.accent,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .glassClickable(enabled = selected.isNotEmpty(), pressedScale = 0.94f, onClick = {
                        val targets = entries.filter { it.id.hashCode().toLong() in selected }
                        selected = emptySet()
                        vm.restoreFromPrivate(targets) { restored ->
                            onMessage(
                                if (restored == 1) "Sacado de la carpeta privada"
                                else "Sacados $restored elementos"
                            )
                        }
                    })
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = if (selected.isEmpty()) "Nada seleccionado" else "${selected.size} seleccionados",
                color = palette.secondaryText,
                fontSize = 13.sp
            )
        }
    }
}
