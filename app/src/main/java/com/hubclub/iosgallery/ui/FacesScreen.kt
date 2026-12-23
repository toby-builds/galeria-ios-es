package com.hubclub.iosgallery.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hubclub.iosgallery.data.PersonGroup
import com.hubclub.iosgallery.model.MediaItem
import com.hubclub.iosgallery.ui.theme.GalleryTheme

/**
 * "Personas": un album por persona. No calcula nada; recibe los grupos ya
 * armados. `version` cambia cuando el indexador avanza, y eso rehace la lista.
 */
@Composable
fun FacesScreen(
    items: List<MediaItem>,
    groups: List<PersonGroup>,
    progress: String,
    indexing: Boolean,
    onOpenPerson: (PersonGroup) -> Unit,
    onIndexNow: () -> Unit,
    onBack: () -> Unit
) {
    val palette = GalleryTheme.palette
    val byId = remember(items) { items.associateBy { it.id } }

    Column(modifier = Modifier.fillMaxSize()) {
        DetailTopBar(title = "Personas", onBack = onBack) {
            Text(
                text = if (indexing) "Indexando..." else "Indexar ahora",
                color = if (indexing) palette.tertiaryText else palette.accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = !indexing) { onIndexNow() }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }

        if (groups.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (progress.isBlank()) "Todavia no hay personas" else progress,
                        color = palette.secondaryText,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 40.dp)
                    )
                    Text(
                        text = "La busqueda corre sola con el cargador conectado. " +
                            "Con \"Indexar ahora\" la puedes lanzar cuando quieras.",
                        color = palette.tertiaryText,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 40.dp, vertical = 10.dp)
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f)
            ) {
                item(span = { GridItemSpan(3) }) {
                    Text(
                        text = if (groups.size == 1) "1 persona" else "${groups.size} personas",
                        color = palette.secondaryText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 8.dp)
                    )
                }
                items(groups, key = { it.id }) { group ->
                    AlbumCard(
                        name = "Persona",
                        count = group.photoIds.size,
                        cover = byId[group.coverPhotoId],
                        onClick = { onOpenPerson(group) },
                        onLongClick = { onOpenPerson(group) }
                    )
                }
            }
        }
    }
}
