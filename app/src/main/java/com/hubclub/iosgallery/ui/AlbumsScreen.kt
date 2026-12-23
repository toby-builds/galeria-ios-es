package com.hubclub.iosgallery.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.hubclub.iosgallery.model.DeviceAlbum
import com.hubclub.iosgallery.model.ManagedAlbum
import com.hubclub.iosgallery.model.MediaItem
import com.hubclub.iosgallery.ui.theme.GalleryTheme
import com.hubclub.iosgallery.util.formatCount
import com.hubclub.iosgallery.util.groupByDate
import com.hubclub.iosgallery.util.groupByDate

@Composable
fun AlbumsScreen(
    items: List<MediaItem>,
    favorites: Set<Long>,
    deviceAlbums: List<DeviceAlbum>,
    managedAlbums: List<ManagedAlbum>,
    trashCount: Int,
    bottomBarHeight: Dp,
    vm: GalleryViewModel,
    onOpenDeviceAlbum: (DeviceAlbum) -> Unit,
    onOpenManagedAlbum: (ManagedAlbum) -> Unit,
    onOpenDayAlbum: (String) -> Unit,
    onOpenTrash: () -> Unit,
    hiddenAlbums: Set<String> = emptySet(),
    onHideAlbums: (Set<String>) -> Unit = {},
    onMessage: (String) -> Unit
) {
    val palette = GalleryTheme.palette
    // Álbumes automáticos: un grupo por día, solo con los días que tienen varias fotos.
    val dayGroups = remember(items, hiddenAlbums) {
        groupByDate(items)
            .filter { it.items.size >= 3 }
            .filter { "dia|${it.label}" !in hiddenAlbums }
            .take(12)
    }

    var showNewAlbum by remember { mutableStateOf(false) }
    var menuAlbum by remember { mutableStateOf<ManagedAlbum?>(null) }
    var renameAlbum by remember { mutableStateOf<ManagedAlbum?>(null) }
    var confirmDelete by remember { mutableStateOf<ManagedAlbum?>(null) }
    // Seleccion de varios albumes a la vez, igual que se seleccionan fotos.
    var selecting by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<Set<String>>(emptySet()) }
    var confirmBulk by remember { mutableStateOf(false) }
    /** Claves de los álbumes que no son suyos (fecha y carpetas): se ocultan. */
    var pickedOther by remember { mutableStateOf<Set<String>>(emptySet()) }

    Column(modifier = Modifier.fillMaxSize().background(palette.background)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.background)
                .statusBarsPadding()
                .padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (selecting) {
                    val total = picked.size + pickedOther.size
                    if (total == 1) "1 álbum" else "$total álbumes"
                } else "Álbumes",
                color = palette.primaryText,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.3).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (selecting) {
                Text(
                    text = "Todas",
                    color = palette.accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .combinedClickable(onClick = {
                            // todo lo que se ve: los suyos se borran, los demas se ocultan
                            val mine = managedAlbums.map { it.id }.toSet()
                            val others = dayGroups.map { "dia|${it.label}" }.toSet() +
                                deviceAlbums.map { "carpeta|${it.bucketId}" }.toSet()
                            val all = mine + others
                            val todo = all.isNotEmpty() && picked.size + pickedOther.size == all.size
                            picked = if (todo) emptySet() else mine
                            pickedOther = if (todo) emptySet() else others
                        })
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
                Text(
                    text = "Listo",
                    color = palette.accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .combinedClickable(onClick = {
                            selecting = false
                            picked = emptySet()
                            pickedOther = emptySet()
                        })
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            } else {
                if (managedAlbums.isNotEmpty()) {
                    Text(
                        text = "Seleccionar",
                        color = palette.accent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .combinedClickable(onClick = { selecting = true })
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                CircleIconButton(
                    icon = GalleryIcons.Plus,
                    contentDescription = "Nuevo álbum",
                    onClick = { showNewAlbum = true },
                    tint = palette.accent,
                    background = palette.groupedBackground,
                    size = 34.dp,
                    iconSize = 17.dp
                )
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = bottomBarHeight + 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.weight(1f)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                RecentlyDeletedRow(count = trashCount, onClick = onOpenTrash)
            }

            // Álbumes automáticos: un álbum por día, armado solo con la fecha de cada foto.
            if (dayGroups.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        Text(
                            text = "Automáticos",
                            color = palette.primaryText,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                        Text(
                            text = "Se arman solos con la fecha de tus fotos",
                            color = palette.secondaryText,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
                items(count = dayGroups.size, key = { "day-${dayGroups[it].label}" }) { index ->
                    val group = dayGroups[index]
                    AlbumCard(
                        name = group.label,
                        count = group.items.size,
                        cover = group.items.firstOrNull(),
                        selectionMode = selecting,
                        selected = ("dia|" + group.label) in pickedOther,
                        onClick = {
                            if (selecting) {
                                val key = "dia|" + group.label
                                pickedOther = if (key in pickedOther) pickedOther - key else pickedOther + key
                            } else {
                                onOpenDayAlbum(group.label)
                            }
                        },
                        onLongClick = {
                            val key = "dia|" + group.label
                            if (selecting) {
                                pickedOther = if (key in pickedOther) pickedOther - key else pickedOther + key
                            } else {
                                selecting = true
                                pickedOther = setOf(key)
                            }
                        }
                    )
                }
            }

            if (managedAlbums.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        text = "Mis álbumes",
                        color = palette.primaryText,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                items(count = managedAlbums.size, key = { managedAlbums[it].id }) { index ->
                    val album = managedAlbums[index]
                    val albumItems = remember(album.itemIds, items) {
                        val byId = items.associateBy { it.id }
                        album.itemIds.mapNotNull { byId[it] }
                    }
                    AlbumCard(
                        name = album.name,
                        count = albumItems.size,
                        cover = albumItems.firstOrNull(),
                        selectionMode = selecting,
                        selected = album.id in picked,
                        onClick = {
                            if (selecting) {
                                picked = if (album.id in picked) picked - album.id else picked + album.id
                            } else {
                                onOpenManagedAlbum(album)
                            }
                        },
                        onLongClick = {
                            if (selecting) {
                                picked = if (album.id in picked) picked - album.id else picked + album.id
                            } else {
                                selecting = true
                                picked = setOf(album.id)
                            }
                        }
                    )
                }
            }

            if (deviceAlbums.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        text = "Del dispositivo",
                        color = palette.primaryText,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                items(count = deviceAlbums.size, key = { "d-${deviceAlbums[it].bucketId}" }) { index ->
                    val album = deviceAlbums[index]
                    AlbumCard(
                        name = album.name,
                        count = album.count,
                        cover = album.cover,
                        selectionMode = selecting,
                        selected = ("carpeta|" + album.bucketId) in pickedOther,
                        onClick = {
                            if (selecting) {
                                val key = "carpeta|" + album.bucketId
                                pickedOther = if (key in pickedOther) pickedOther - key else pickedOther + key
                            } else {
                                onOpenDeviceAlbum(album)
                            }
                        },
                        onLongClick = {
                            val key = "carpeta|" + album.bucketId
                            if (selecting) {
                                pickedOther = if (key in pickedOther) pickedOther - key else pickedOther + key
                            } else {
                                selecting = true
                                pickedOther = setOf(key)
                            }
                        }
                    )
                }
            }

            if (managedAlbums.isEmpty() && deviceAlbums.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyState(
                        icon = GalleryIcons.Albums,
                        title = "Aún no hay álbumes",
                        message = "Las carpetas de tu dispositivo aparecen aquí solas. También puedes crear tus propios álbumes.",
                        actionLabel = "Crear álbum",
                        onAction = { showNewAlbum = true },
                        modifier = Modifier.height(360.dp)
                    )
                }
            }
        }

    if (selecting) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.background)
                // encima de la barra flotante, no debajo
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = bottomBarHeight + 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Cancelar",
                color = palette.secondaryText,
                fontSize = 15.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .combinedClickable(onClick = {
                        selecting = false
                        picked = emptySet()
                    })
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = when (pickedOther.size) {
                    0 -> "Ocultar álbumes"
                    1 -> "Ocultar 1 álbum"
                    else -> "Ocultar ${pickedOther.size} álbumes"
                },
                color = if (pickedOther.isEmpty()) palette.tertiaryText else palette.accent,
                fontSize = 14.sp,
                maxLines = 1,
                softWrap = false,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .combinedClickable(enabled = pickedOther.isNotEmpty()) {
                            onHideAlbums(pickedOther)
                            onMessage(
                                if (pickedOther.size == 1) "Álbum oculto. Las fotos siguen en tu biblioteca"
                                else "${pickedOther.size} álbumes ocultos. Las fotos siguen en tu biblioteca"
                            )
                    pickedOther = emptySet()
                    selecting = false
                }
                .padding(horizontal = 10.dp, vertical = 8.dp)
            )
            Text(
                text = when (picked.size) {
                    0 -> "Borrar álbumes"
                    1 -> "Borrar 1 álbum"
                    else -> "Borrar ${picked.size} álbumes"
                },
                color = if (picked.isEmpty()) palette.tertiaryText else Color(0xFFFF3B30),
                fontSize = 14.sp,
                maxLines = 1,
                softWrap = false,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .combinedClickable(enabled = picked.isNotEmpty()) { confirmBulk = true }
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            )
            }
        }
    }

    }

    if (confirmBulk) {
        val total = picked.size
        ConfirmDialog(
            title = if (total == 1) "¿Eliminar 1 álbum?" else "¿Eliminar $total álbumes?",
            message = "Los álbumes se quitan de iOS Gallery. Tus fotos y videos siguen en el dispositivo: " +
                "no se borra ninguna foto.",
            confirmLabel = if (total == 1) "Eliminar álbum" else "Eliminar $total álbumes",
            destructive = true,
            onDismiss = { confirmBulk = false },
            onConfirm = {
                val ids = picked.toList()
                ids.forEach { vm.deleteAlbum(it) }
                confirmBulk = false
                selecting = false
                picked = emptySet()
                pickedOther = emptySet()
                onMessage(if (total == 1) "Álbum eliminado" else "$total álbumes eliminados")
            }
        )
    }

    if (showNewAlbum) {
        TextInputDialog(
            title = "Nuevo álbum",
            initial = "",
            placeholder = "Nombre del álbum",
            confirmLabel = "Crear",
            onDismiss = { showNewAlbum = false },
            onConfirm = { name ->
                vm.createAlbum(name) { onMessage("Se creó “${it.name}”") }
                showNewAlbum = false
            }
        )
    }

    val menuTarget = menuAlbum
    GalleryActionSheet(
        visible = menuTarget != null,
        title = menuTarget?.name,
        actions = listOf(
            SheetAction("Renombrar álbum", GalleryIcons.Pencil) { renameAlbum = menuTarget },
            SheetAction("Eliminar álbum", GalleryIcons.Trash, destructive = true) {
                confirmDelete = menuTarget
            }
        ),
        onDismiss = { menuAlbum = null }
    )

    val renameTarget = renameAlbum
    if (renameTarget != null) {
        TextInputDialog(
            title = "Renombrar álbum",
            initial = renameTarget.name,
            placeholder = "Nombre del álbum",
            confirmLabel = "Guardar",
            onDismiss = { renameAlbum = null },
            onConfirm = { name ->
                vm.renameAlbum(renameTarget.id, name)
                renameAlbum = null
            }
        )
    }

    val deleteTarget = confirmDelete
    if (deleteTarget != null) {
        ConfirmDialog(
            title = "¿Eliminar “${deleteTarget.name}”?",
            message = "El álbum se quita de iOS Gallery. Tus fotos y videos siguen en el dispositivo.",
            confirmLabel = "Eliminar álbum",
            destructive = true,
            onDismiss = { confirmDelete = null },
            onConfirm = {
                vm.deleteAlbum(deleteTarget.id)
                onMessage("Álbum eliminado")
                confirmDelete = null
            }
        )
    }
}

@Composable
private fun RecentlyDeletedRow(count: Int, onClick: () -> Unit) {
    val palette = GalleryTheme.palette
    GlassPanel(
        modifier = Modifier
            .fillMaxWidth()
            .glassClickable(pressedScale = 0.97f, onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        elevation = 14.dp,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp)
    ) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(34.dp).clip(CircleShape).background(palette.card),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = GalleryIcons.Trash,
                contentDescription = null,
                tint = palette.secondaryText,
                modifier = Modifier.size(17.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = "Eliminados recientemente",
                color = palette.primaryText,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = if (count == 0) "Vacío" else formatCount(count, "elemento", "elementos"),
                color = palette.secondaryText,
                fontSize = 12.sp
            )
        }
        Icon(
            imageVector = GalleryIcons.ChevronRight,
            contentDescription = null,
            tint = palette.tertiaryText,
            modifier = Modifier.size(16.dp)
        )
    }
    }
}

@Composable
fun AlbumCard(
    name: String,
    count: Int,
    cover: MediaItem?,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val palette = GalleryTheme.palette
    val context = LocalContext.current
    GlassPanel(
        modifier = Modifier
            .fillMaxWidth()
            .glassClickable(pressedScale = 0.96f, onClick = onClick, onLongClick = onLongClick),
        shape = RoundedCornerShape(18.dp),
        elevation = 16.dp,
        contentPadding = PaddingValues(5.dp)
    ) {
        Column {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(if (palette.isDark) Color(0xFF1C1C1E) else Color(0xFFE4E8F2))
        ) {
            if (cover != null) {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(cover.uri).crossfade(true).build(),
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = GalleryIcons.Albums,
                        contentDescription = null,
                        tint = palette.tertiaryText,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            if (cover != null && cover.isVideo) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(7.dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color(0x73000000)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = GalleryIcons.VideoBadge,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        if (selectionMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (selected) palette.accent.copy(alpha = 0.18f) else Color.Transparent)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(if (selected) palette.accent else Color.Black.copy(alpha = 0.28f))
                    .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Icon(
                        imageVector = GalleryIcons.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
        }
        Column(Modifier.padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 5.dp)) {
            Text(
                text = name,
                color = palette.primaryText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formatCount(count, "elemento", "elementos"),
                color = palette.secondaryText,
                fontSize = 10.sp
            )
        }
        }
    }
}

// ---------------------------------------------------------------- album detail

@Composable
fun AlbumDetailScreen(
    title: String,
    items: List<MediaItem>,
    allItems: List<MediaItem>,
    favorites: Set<Long>,
    managedAlbum: ManagedAlbum?,
    bottomBarHeight: Dp,
    vm: GalleryViewModel,
    onBack: () -> Unit,
    onOpenViewer: (List<MediaItem>, Int) -> Unit,
    onMessage: (String) -> Unit,
    onMoveToPrivate: (List<MediaItem>) -> Unit = {}
) {
    val palette = GalleryTheme.palette
    var showMenu by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var pickerSelection by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var removeTarget by remember { mutableStateOf<MediaItem?>(null) }
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var confirmDelete by remember { mutableStateOf(false) }

    val albumId = managedAlbum?.id
    val trash = rememberTrashFlow(vm, onMessage)

    BackHandler(enabled = selecting) {
        selecting = false
        selected = emptySet()
    }

    Column(modifier = Modifier.fillMaxSize().background(palette.background)) {
        DetailTopBar(
            title = if (selecting) {
                if (selected.size == 1) "1 seleccionado" else "${selected.size} seleccionados"
            } else title,
            onBack = {
                if (selecting) {
                    selecting = false
                    selected = emptySet()
                } else {
                    onBack()
                }
            }
        ) {
            if (selecting) {
                Text(
                    text = if (items.isNotEmpty() && selected.size == items.size) "Quitar selección" else "Seleccionar todo",
                    color = palette.accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .combinedClickable(onClick = {
                            selected = if (items.isNotEmpty() && selected.size == items.size) {
                                emptySet()
                            } else {
                                items.map { it.id }.toSet()
                            }
                        })
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            } else if (albumId != null) {
                CircleIconButton(
                    icon = GalleryIcons.More,
                    contentDescription = "Opciones del álbum",
                    onClick = { showMenu = true },
                    tint = palette.primaryText,
                    size = 36.dp
                )
            } else {
                Text(
                    text = formatCount(items.size, "elemento", "elementos"),
                    color = palette.secondaryText,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(end = 10.dp)
                )
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            if (items.isEmpty()) {
                EmptyState(
                    icon = GalleryIcons.Albums,
                    title = "Aquí todavía no hay nada",
                    message = if (albumId != null)
                        "Agrega fotos de tu biblioteca para llenar este álbum."
                    else "Esta carpeta está vacía.",
                    actionLabel = if (albumId != null) "Agregar fotos" else null,
                    onAction = if (albumId != null) {
                        { picking = true; pickerSelection = emptySet() }
                    } else null
                )
            } else {
                MediaGrid(
                    groups = remember(items) { listOf(com.hubclub.iosgallery.util.DateGroup("", items)) },
                    favorites = favorites,
                    selectionMode = selecting,
                    selectedIds = selected,
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    bottomPadding = bottomBarHeight + if (selecting) 92.dp else 16.dp,
                    showHeaders = false,
                    onItemClick = { item ->
                        if (selecting) {
                            selected = if (item.id in selected) selected - item.id else selected + item.id
                        } else {
                            val index = items.indexOfFirst { it.id == item.id }
                            onOpenViewer(items, if (index >= 0) index else 0)
                        }
                    },
                    onItemLongClick = { item ->
                        if (selecting) {
                            selected = if (item.id in selected) selected - item.id else selected + item.id
                        } else {
                            selecting = true
                            selected = setOf(item.id)
                        }
                    }
                )
            }
        }

        if (selecting) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.background)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (selected.size == 1) "Borrar 1 elemento" else "Borrar ${selected.size} elementos",
                    color = Color(0xFFFF3B30),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .combinedClickable(enabled = selected.isNotEmpty()) { confirmDelete = true }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
                Text(
                    text = "Mover a privada",
                    color = palette.accent,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .combinedClickable(enabled = selected.isNotEmpty()) {
                            val targets = items.filter { it.id in selected }
                            selecting = false
                            selected = emptySet()
                            onMoveToPrivate(targets)
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "Listo",
                    color = palette.accent,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .combinedClickable {
                            selecting = false
                            selected = emptySet()
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = if (selected.size == 1) "¿Borrar 1 elemento?" else "¿Borrar ${selected.size} elementos?",
            message = "Se moverán a Eliminados recientemente. Puedes recuperarlos desde ahí.",
            confirmLabel = "Borrar",
            destructive = true,
            onDismiss = { confirmDelete = false },
            onConfirm = {
                val targets = items.filter { it.id in selected }
                confirmDelete = false
                selecting = false
                selected = emptySet()
                trash(targets)
            }
        )
    }

    GalleryActionSheet(
        visible = showMenu,
        title = managedAlbum?.name,
        actions = listOf(
            SheetAction("Agregar fotos", GalleryIcons.Plus) {
                picking = true
                pickerSelection = emptySet()
            },
            SheetAction("Renombrar álbum", GalleryIcons.Pencil) { showRename = true },
            SheetAction("Eliminar álbum", GalleryIcons.Trash, destructive = true) { showDelete = true }
        ),
        onDismiss = { showMenu = false }
    )

    if (showRename && managedAlbum != null) {
        TextInputDialog(
            title = "Renombrar álbum",
            initial = managedAlbum.name,
            placeholder = "Nombre del álbum",
            confirmLabel = "Guardar",
            onDismiss = { showRename = false },
            onConfirm = { name ->
                vm.renameAlbum(managedAlbum.id, name)
                showRename = false
            }
        )
    }

    if (showDelete && managedAlbum != null) {
        ConfirmDialog(
            title = "¿Eliminar “${managedAlbum.name}”?",
            message = "El álbum se quita. Tus fotos y videos siguen en el dispositivo.",
            confirmLabel = "Eliminar álbum",
            destructive = true,
            onDismiss = { showDelete = false },
            onConfirm = {
                vm.deleteAlbum(managedAlbum.id)
                showDelete = false
                onMessage("Álbum eliminado")
                onBack()
            }
        )
    }

    val target = removeTarget
    if (target != null && albumId != null) {
        ConfirmDialog(
            title = "¿Quitar del álbum?",
            message = "“${target.name}” se quita de este álbum. El archivo original sigue en tu dispositivo.",
            confirmLabel = "Quitar",
            destructive = true,
            onDismiss = { removeTarget = null },
            onConfirm = {
                vm.removeFromAlbum(albumId, listOf(target.id))
                removeTarget = null
            }
        )
    }

    // ---- photo picker for managed albums -------------------------------------
    if (picking && albumId != null) {
        BackHandler { picking = false }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.background)
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Cancelar",
                        color = palette.accent,
                        fontSize = 15.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .combinedClickable { picking = false }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                    Text(
                        text = "Agregar fotos",
                        color = palette.primaryText,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Text(
                        text = if (pickerSelection.isEmpty()) "Agregar" else "Agregar (${pickerSelection.size})",
                        color = if (pickerSelection.isEmpty()) palette.tertiaryText else palette.accent,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .combinedClickable(enabled = pickerSelection.isNotEmpty()) {
                                vm.addToAlbum(albumId, pickerSelection)
                                onMessage("Agregado al álbum")
                                picking = false
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                Hairline()
                MediaGrid(
                    groups = remember(allItems) { listOf(com.hubclub.iosgallery.util.DateGroup("", allItems)) },
                    favorites = favorites,
                    selectionMode = true,
                    selectedIds = pickerSelection,
                    contentPadding = PaddingValues(horizontal = 2.dp),
                    bottomPadding = 24.dp,
                    showHeaders = false,
                    onItemClick = { item ->
                        pickerSelection = if (item.id in pickerSelection) pickerSelection - item.id
                        else pickerSelection + item.id
                    },
                    onItemLongClick = { item ->
                        pickerSelection = if (item.id in pickerSelection) pickerSelection - item.id
                        else pickerSelection + item.id
                    }
                )
            }
        }
    }
}

// ------------------------------------------------------------------- dialogs

@Composable
fun AlbumPickerSheet(
    visible: Boolean,
    albums: List<ManagedAlbum>,
    selectionCount: Int,
    onDismiss: () -> Unit,
    onPick: (ManagedAlbum) -> Unit,
    onCreateNew: () -> Unit
) {
    val palette = GalleryTheme.palette
    if (!visible) return
    GalleryActionSheet(
        visible = true,
        title = if (selectionCount == 1) "Agregar 1 elemento a" else "Agregar $selectionCount elementos a",
        actions = albums.map { album ->
            SheetAction(album.name, GalleryIcons.Folder) { onPick(album) }
        } + SheetAction("Nuevo álbum…", GalleryIcons.Plus) { onCreateNew() },
        onDismiss = onDismiss
    )
}

@Composable
fun TextInputDialog(
    title: String,
    initial: String,
    placeholder: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val palette = GalleryTheme.palette
    var text by remember(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text(text = title, color = palette.primaryText, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        },
        text = {
            TextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text(placeholder, color = palette.tertiaryText, fontSize = 15.sp) },
                singleLine = true,
                shape = RoundedCornerShape(11.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = palette.groupedBackground,
                    unfocusedContainerColor = palette.groupedBackground,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    cursorColor = palette.accent,
                    focusedTextColor = palette.primaryText,
                    unfocusedTextColor = palette.primaryText
                )
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (text.isNotBlank()) onConfirm(text.trim()) },
                enabled = text.isNotBlank()
            ) {
                Text(confirmLabel, color = if (text.isNotBlank()) palette.accent else palette.tertiaryText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar", color = palette.accent) }
        }
    )
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    destructive: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val palette = GalleryTheme.palette
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text(text = title, color = palette.primaryText, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        },
        text = {
            Text(text = message, color = palette.secondaryText, fontSize = 14.sp, lineHeight = 20.sp)
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = confirmLabel,
                    color = if (destructive) Color(0xFFFF3B30) else palette.accent,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar", color = palette.accent) }
        }
    )
}
