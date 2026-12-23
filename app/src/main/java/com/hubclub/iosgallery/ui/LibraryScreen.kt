package com.hubclub.iosgallery.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hubclub.iosgallery.data.FileOps
import com.hubclub.iosgallery.model.ManagedAlbum
import com.hubclub.iosgallery.model.MediaItem
import com.hubclub.iosgallery.ui.theme.GalleryTheme
import com.hubclub.iosgallery.util.formatNumber
import com.hubclub.iosgallery.util.groupByDate
import com.hubclub.iosgallery.util.groupByPattern

@Composable
fun LibraryScreen(
    items: List<MediaItem>,
    favorites: Set<Long>,
    loading: Boolean,
    albums: List<ManagedAlbum>,
    bottomBarHeight: Dp,
    menuTick: Int,
    vm: GalleryViewModel,
    onOpenViewer: (List<MediaItem>, Int) -> Unit,
    onSelectionActive: (Boolean) -> Unit,
    onOpenTrash: () -> Unit,
    onOpenPrivate: () -> Unit,
    onMoveToPrivate: (List<MediaItem>) -> Unit,
    onOpenCustomize: () -> Unit,
    onMessage: (String) -> Unit
) {
    val palette = GalleryTheme.palette
    val context = LocalContext.current

    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showMenu by remember { mutableStateOf(false) }
    var showAlbumPicker by remember { mutableStateOf(false) }
    var showNewAlbum by remember { mutableStateOf(false) }
    var pendingAlbumName by remember { mutableStateOf("") }
    var showAbout by remember { mutableStateOf(false) }
    // Years / Months / All, like the iOS Photos library switch
    var mode by rememberSaveable { mutableStateOf(2) }
    // The position lives in the view model, so opening the viewer (or anything that
    // rebuilds this screen) can never send the grid back to the top.
    val gridState = rememberLazyGridState(vm.gridIndex, vm.gridOffset)
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset }
            .collect { (index, offset) ->
                vm.gridIndex = index
                vm.gridOffset = offset
            }
    }
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    var newestFirst by rememberSaveable { mutableStateOf(true) }

    val trash = rememberTrashFlow(vm, onMessage)

    fun exitSelection() {
        selectionMode = false
        selectedIds = emptySet()
        onSelectionActive(false)
    }

    fun enterSelection(item: MediaItem) {
        selectionMode = true
        selectedIds = setOf(item.id)
        onSelectionActive(true)
    }

    BackHandler(enabled = selectionMode) { exitSelection() }

    // The dock's menu tile lives in the bottom bar, so it asks this screen to open its sheet.
    LaunchedEffect(menuTick) {
        if (menuTick > 0 && !selectionMode) showMenu = true
    }

    val visible = remember(items, favoritesOnly, newestFirst) {
        val base = if (favoritesOnly) items.filter { it.id in favorites } else items
        if (newestFirst) base else base.reversed()
    }
    val groups = remember(visible, mode) {
        when (mode) {
            0 -> groupByPattern(visible, "yyyy")
            1 -> groupByPattern(visible, "MMMM yyyy")
            else -> groupByDate(visible)
        }
    }
    val videoCount = remember(items) { items.count { it.isVideo } }
    val selectedItems = remember(selectedIds, items) { items.filter { it.id in selectedIds } }
    val gridColumns = if (mode == 0) 5 else if (mode == 1) 4 else LocalGridColumns.current

    Box(modifier = Modifier.fillMaxSize().background(palette.background)) {
    Column(modifier = Modifier.fillMaxSize()) {
        if (selectionMode) {
            SelectionTopBar(
                count = selectedIds.size,
                onClose = { exitSelection() },
                onSelectAll = { selectedIds = items.map { it.id }.toSet() }
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.background)
                    .statusBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp)
            ) {
                Text(
                    text = "Fotos",
                    color = palette.primaryText,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp
                )
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            when {
                loading && items.isEmpty() -> LoadingState()
                items.isEmpty() -> EmptyState(
                    icon = GalleryIcons.Camera,
                    title = "Sin fotos ni videos",
                    message = "Todo lo que captures o copies a este dispositivo aparecerá aquí automáticamente."
                )
                else -> androidx.compose.runtime.CompositionLocalProvider(
                    LocalGridColumns provides gridColumns
                ) {
                MediaGrid(
                    groups = groups,
                    favorites = favorites,
                    selectionMode = selectionMode,
                    selectedIds = selectedIds,
                    state = gridState,
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    bottomPadding = bottomBarHeight + 66.dp,
                    showHeaders = true,
                    onItemClick = { item ->
                        if (selectionMode) {
                            selectedIds = if (item.id in selectedIds) selectedIds - item.id
                            else selectedIds + item.id
                        } else {
                            val index = visible.indexOfFirst { it.id == item.id }
                            onOpenViewer(visible, if (index >= 0) index else 0)
                        }
                    },
                    onItemLongClick = { item ->
                        if (selectionMode) {
                            selectedIds = if (item.id in selectedIds) selectedIds - item.id
                            else selectedIds + item.id
                        } else {
                            enterSelection(item)
                        }
                    }
                )
                }
            }
        }
    }

    if (!selectionMode) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottomBarHeight + 4.dp)
        ) {
            GlassSegmented(
                options = listOf("Años", "Meses", "Todo"),
                selectedIndex = mode,
                onSelect = { mode = it }
            )
        }
    }

    // ---- selection action bar (replaces the tab bar while selecting) ----------
    AnimatedVisibility(
        visible = selectionMode,
        modifier = Modifier.align(Alignment.BottomCenter),
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            GlassPanel(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                elevation = 26.dp
            ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SelectionAction(
                    icon = GalleryIcons.Share,
                    label = "Compartir",
                    enabled = selectedIds.isNotEmpty()
                ) {
                    context.startActivity(FileOps.shareIntent(selectedItems))
                    exitSelection()
                }
                SelectionAction(
                    icon = GalleryIcons.Heart,
                    label = "Favorito",
                    enabled = selectedIds.isNotEmpty()
                ) {
                    vm.setFavorite(selectedIds, true)
                    onMessage(if (selectedIds.size == 1) "Añadido a Favoritos" else "Añadidos a Favoritos")
                    exitSelection()
                }
                SelectionAction(
                    icon = GalleryIcons.Plus,
                    label = "Añadir a álbum",
                    enabled = selectedIds.isNotEmpty()
                ) { showAlbumPicker = true }
                SelectionAction(
                    icon = GalleryIcons.Shield,
                    label = "Mover a privada",
                    enabled = selectedIds.isNotEmpty()
                ) {
                    onMoveToPrivate(selectedItems)
                    exitSelection()
                }
                SelectionAction(
                    icon = GalleryIcons.Trash,
                    label = "Eliminar",
                    enabled = selectedIds.isNotEmpty(),
                    destructive = true
                ) {
                    trash(selectedItems)
                    exitSelection()
                }
            }
            }
        }
    }

    }

    // ---- overflow menu -------------------------------------------------------
    GalleryActionSheet(
        visible = showMenu,
        title = "iOS Gallery",
        actions = listOf(
            SheetAction(
                if (favoritesOnly) "Mostrar todas las fotos" else "Mostrar solo favoritos",
                GalleryIcons.Heart
            ) { favoritesOnly = !favoritesOnly },
            SheetAction(
                if (newestFirst) "Orden: más antiguos primero" else "Orden: más recientes primero",
                GalleryIcons.Restore
            ) { newestFirst = !newestFirst },
            SheetAction("Carpeta privada", GalleryIcons.Shield) { onOpenPrivate() },
            SheetAction("Personalizar apariencia", GalleryIcons.Grid) { onOpenCustomize() },
            SheetAction("Eliminados recientemente", GalleryIcons.Trash) { onOpenTrash() },
            SheetAction("Actualizar biblioteca", GalleryIcons.Restore) {
                vm.refresh()
                onMessage("Biblioteca actualizada")
            },
            SheetAction("Acerca de y privacidad", GalleryIcons.Shield) { showAbout = true }
        ),
        onDismiss = { showMenu = false }
    )

    GalleryActionSheet(
        visible = showAbout,
        title = "iOS Gallery",
        actions = listOf(
            SheetAction("Totalmente sin conexión · sin permiso de internet", GalleryIcons.Shield) {},
            SheetAction("Sin cuentas, anuncios, rastreadores ni sincronización", GalleryIcons.Shield) {},
            SheetAction("Tus archivos nunca salen de este dispositivo", GalleryIcons.Shield) {}
        ),
        onDismiss = { showAbout = false }
    )

    // ---- add-to-album picker -------------------------------------------------
    AlbumPickerSheet(
        visible = showAlbumPicker,
        albums = albums,
        selectionCount = selectedIds.size,
        onDismiss = { showAlbumPicker = false },
        onPick = { album ->
            vm.addToAlbum(album.id, selectedIds)
            onMessage("Añadido a “${album.name}”")
            showAlbumPicker = false
            exitSelection()
        },
        onCreateNew = {
            showAlbumPicker = false
            pendingAlbumName = ""
            showNewAlbum = true
        }
    )

    if (showNewAlbum) {
        TextInputDialog(
            title = "Nuevo álbum",
            initial = "",
            placeholder = "Nombre del álbum",
            confirmLabel = "Crear",
            onDismiss = { showNewAlbum = false },
            onConfirm = { name ->
                vm.createAlbum(name) { album ->
                    vm.addToAlbum(album.id, selectedIds)
                }
                onMessage("Se creó “$name”")
                showNewAlbum = false
                exitSelection()
            }
        )
    }
}

@Composable
private fun SelectionTopBar(
    count: Int,
    onClose: () -> Unit,
    onSelectAll: () -> Unit
) {
    val palette = GalleryTheme.palette
    Column(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp)
    ) {
        GlassPanel(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            elevation = 16.dp,
            contentPadding = PaddingValues(start = 6.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)
        ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircleIconButton(
                icon = GalleryIcons.Close,
                contentDescription = "Cancelar selección",
                onClick = onClose,
                tint = palette.primaryText,
                size = 38.dp,
                iconSize = 17.dp
            )
            Text(
                text = if (count == 1) "1 seleccionado" else "${formatNumber(count)} seleccionados",
                color = palette.primaryText,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
            )
            Text(
                text = "Seleccionar todo",
                color = palette.accent,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .glassClickable(pressedScale = 0.92f, onClick = onSelectAll)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
        }
    }
}

@Composable
private fun SelectionAction(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    val palette = GalleryTheme.palette
    val tint = when {
        !enabled -> palette.tertiaryText
        destructive -> Color(0xFFFF3B30)
        else -> palette.accent
    }
    Column(
        modifier = Modifier
            .width(78.dp)
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(21.dp)
        )
        Spacer(Modifier.height(4.dp))
        Text(text = label, color = tint, fontSize = 10.sp, fontWeight = FontWeight.Medium)
    }
}
