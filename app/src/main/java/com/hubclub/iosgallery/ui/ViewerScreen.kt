package com.hubclub.iosgallery.ui

import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.border
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.PaddingValues
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.view.View
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.MediaItem as Media3Item
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.hubclub.iosgallery.data.FileOps
import com.hubclub.iosgallery.model.MediaItem
import com.hubclub.iosgallery.ui.theme.GalleryTheme
import com.hubclub.iosgallery.util.formatDateTime
import com.hubclub.iosgallery.util.formatDuration
import com.hubclub.iosgallery.util.formatResolution
import com.hubclub.iosgallery.util.formatSize
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class ViewerRequest(val items: List<MediaItem>, val index: Int)

// Tiempo que el chrome del visor se queda a la vista antes de esconderse solo.
private const val CHROME_AUTO_HIDE_MS = 2600L

private fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewerScreen(
    request: ViewerRequest,
    favorites: Set<Long>,
    vm: GalleryViewModel,
    onClose: () -> Unit,
    onMessage: (String) -> Unit
) {
    val palette = GalleryTheme.palette
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    if (request.items.isEmpty()) {
        LaunchedEffect(Unit) { onClose() }
        return
    }

    val pagerState = rememberPagerState(
        initialPage = request.index.coerceIn(0, request.items.lastIndex)
    ) { request.items.size }

    var zoomed by remember { mutableStateOf(false) }
    // A stale zoom flag used to leave the pager scroll-locked after a page change.
    LaunchedEffect(pagerState.currentPage) { zoomed = false }
    var chromeVisible by remember { mutableStateOf(true) }
    var showInfo by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var pendingCopy by remember { mutableStateOf<Pair<MediaItem, Boolean>?>(null) }
    var moveUri by remember { mutableStateOf<Uri?>(null) }

    val current = request.items.getOrNull(pagerState.currentPage) ?: request.items.first()
    val isFavorite = current.id in favorites
    val trash = rememberTrashFlow(vm, onMessage)

    BackHandler { onClose() }

    // ---- el chrome se esconde solo a los 2,6 s y vuelve con un toque ---------
    LaunchedEffect(chromeVisible, pagerState.currentPage) {
        if (chromeVisible) {
            delay(CHROME_AUTO_HIDE_MS)
            chromeVisible = false
        }
    }

    // Las barras del sistema acompanan al chrome: se van y vuelven con el.
    val view = LocalView.current
    val window = view.context.findActivity()?.window
    DisposableEffect(Unit) {
        onDispose {
            window?.let { WindowCompat.getInsetsController(it, view) }
                ?.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    LaunchedEffect(chromeVisible) {
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
            ?: return@LaunchedEffect
        if (chromeVisible) {
            controller.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    // ---- copy / move into a folder the user picks ----------------------------
    val moveConsent = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val uri = moveUri
        moveUri = null
        if (result.resultCode == Activity.RESULT_OK && uri != null) {
            scope.launch {
                FileOps.deleteNow(context, listOf(uri))
                vm.refresh()
                onMessage("Movido")
            }
        } else {
            onMessage("Copiado: el original se mantuvo")
        }
    }

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        val job = pendingCopy
        pendingCopy = null
        if (treeUri == null || job == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            val dir = DocumentFile.fromTreeUri(context, treeUri)
            if (dir == null || !dir.canWrite()) {
                onMessage("No se puede escribir en esa carpeta")
                return@launch
            }
            val copied = FileOps.copyInto(context, job.first, dir)
            if (copied == null) {
                onMessage("No se pudo copiar ese elemento")
                return@launch
            }
            if (job.second) {
                val deleted = FileOps.deleteNow(context, listOf(job.first.uri))
                if (deleted > 0) {
                    vm.refresh()
                    onMessage("Movido")
                } else {
                    val sender = FileOps.deleteConsent(context, listOf(job.first.uri))
                    if (sender != null) {
                        moveUri = job.first.uri
                        runCatching {
                            moveConsent.launch(IntentSenderRequest.Builder(sender).build())
                        }.onFailure { onMessage("Copiado: el original se mantuvo") }
                    } else {
                        onMessage("Copiado: el original se mantuvo")
                    }
                }
            } else {
                onMessage("Copiado a la carpeta elegida")
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .pointerInput(Unit) {
                // Un toque en cualquier parte del visor devuelve la barra. Se mira en la
                // pasada final: si un boton o el video ya se comieron el toque, no cuenta.
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
                    var moved = false
                    var lifted = false
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if ((change.position - down.position).getDistance() > 8f) moved = true
                        if (!change.pressed) {
                            lifted = true
                            break
                        }
                    }
                    // Solo devuelve la barra cuando esta escondida: asi tocar un boton
                    // de la barra nunca se confunde con pedir que vuelva.
                    if (lifted && !moved && !chromeVisible) {
                        android.util.Log.i("GALLERY_TAP", "devuelve la barra")
                        chromeVisible = true
                    }
                }
            }
    ) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = !zoomed,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val item = request.items[page]
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                if (item.isVideo) {
                    VideoPage(
                        item = item,
                        active = page == pagerState.currentPage,
                        chromeVisible = chromeVisible,
                        onChromeVisibleChange = { chromeVisible = it }
                    )
                } else {
                    ZoomableImage(
                        item = item,
                        onZoomChanged = { zoomed = it }
                    )
                }
            }
        }

        // ---- bottom chrome: dark glass action bar ----------------------------
        AnimatedVisibility(
            visible = chromeVisible,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(160)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 17.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(74.dp)
                        .shadow(
                            elevation = 22.dp,
                            shape = RoundedCornerShape(28.dp),
                            clip = false,
                            ambientColor = Color.Black.copy(alpha = 0.45f),
                            spotColor = Color.Black.copy(alpha = 0.5f)
                        )
                        .clip(RoundedCornerShape(28.dp))
                        .background(Color(0xFF26262C)),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ViewerAction(GalleryIcons.Share, "Compartir", modifier = Modifier.weight(1f)) {
                        context.startActivity(FileOps.shareIntent(listOf(current)))
                    }
                    ViewerAction(
                        icon = if (isFavorite) GalleryIcons.HeartFilled else GalleryIcons.Heart,
                        label = if (isFavorite) "En favoritos" else "Favorito",
                        modifier = Modifier.weight(1f),
                        tint = if (isFavorite) Color(0xFFFF375F) else null
                    ) {
                        vm.toggleFavorite(current.id)
                    }
                    ViewerAction(GalleryIcons.Info, "Detalles", modifier = Modifier.weight(1f)) { showInfo = true }
                    ViewerAction(GalleryIcons.More, "Más", modifier = Modifier.weight(1f)) { showMenu = true }
                    ViewerAction(GalleryIcons.Trash, "Eliminar", destructive = true, modifier = Modifier.weight(1f)) {
                        trash(listOf(current))
                        onClose()
                    }
                }
            }
        }
    }

    GalleryActionSheet(
        visible = showMenu,
        title = current.name,
        actions = listOf(
            SheetAction("Compartir", GalleryIcons.Share) {
                context.startActivity(FileOps.shareIntent(listOf(current)))
            },
            SheetAction("Copiar a carpeta…", GalleryIcons.Copy) {
                pendingCopy = current to false
                folderPicker.launch(null)
            },
            SheetAction("Mover a carpeta…", GalleryIcons.Move) {
                pendingCopy = current to true
                folderPicker.launch(null)
            },
            SheetAction("Renombrar", GalleryIcons.Pencil) { showRename = true },
            SheetAction("Detalles", GalleryIcons.Info) { showInfo = true },
            SheetAction("Eliminar", GalleryIcons.Trash, destructive = true) {
                trash(listOf(current))
                onClose()
            }
        ),
        onDismiss = { showMenu = false }
    )

    if (showRename) {
        TextInputDialog(
            title = "Renombrar",
            initial = current.name,
            placeholder = "Nombre del archivo",
            confirmLabel = "Guardar",
            onDismiss = { showRename = false },
            onConfirm = { name ->
                vm.renameMedia(current, name) { ok ->
                    onMessage(if (ok) "Renombrado" else "Android no permitió renombrar este archivo")
                }
                showRename = false
            }
        )
    }

    if (showInfo) {
        InfoSheet(item = current, onDismiss = { showInfo = false })
    }
}

/** Dark translucent circle used on the light viewer bar. */
@Composable
private fun ViewerCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    tint: Color = Color.White
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(Color(0xFF4A4A52).copy(alpha = 0.55f))
            .border(0.8.dp, Color.White.copy(alpha = 0.28f), CircleShape)
            .glassClickable(pressedScale = 0.9f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(17.dp)
        )
    }
}

@Composable
private fun ViewerAction(
    icon: ImageVector,
    label: String,
    tint: Color? = null,
    destructive: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = GalleryTheme.palette
    val color = when {
        tint != null -> tint
        destructive -> Color(0xFFFF453A)
        else -> Color.White
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = color,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.height(5.dp))
        Text(
            text = label,
            color = color,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun ZoomableImage(
    item: MediaItem,
    onZoomChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    var scale by remember(item.id) { mutableStateOf(1f) }
    var offset by remember(item.id) { mutableStateOf(Offset.Zero) }
    var container by remember(item.id) { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(scale) { onZoomChanged(scale > 1.02f) }

    fun clampOffset(candidate: Offset, currentScale: Float): Offset {
        val maxX = (container.width * (currentScale - 1f)) / 2f
        val maxY = (container.height * (currentScale - 1f)) / 2f
        return Offset(
            x = candidate.x.coerceIn(-maxX.coerceAtLeast(0f), maxX.coerceAtLeast(0f)),
            y = candidate.y.coerceIn(-maxY.coerceAtLeast(0f), maxY.coerceAtLeast(0f))
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { container = it }
            // Solo se queda con el arrastre cuando la foto esta ampliada. Sin
            // ampliar, el gesto tiene que llegar al paginador para pasar de foto;
            // antes se lo comia este detector y habia que salir y volver a entrar.
            .pointerInput(item.id, scale > 1.001f) {
                if (scale <= 1.001f) return@pointerInput
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(1f, 6f)
                    scale = newScale
                    offset = if (newScale <= 1.001f) Offset.Zero
                    else clampOffset(offset + pan, newScale)
                }
            }
            .pointerInput(item.id) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.02f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.6f
                        }
                    }
                )
            }
    ) {
        CircularProgressIndicator(
            color = GalleryTheme.palette.tertiaryText,
            strokeWidth = 2.dp,
            modifier = Modifier
                .align(Alignment.Center)
                .size(24.dp)
        )
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(item.uri)
                .crossfade(true)
                .build(),
            contentDescription = item.name,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                )
        )
    }
}

@Composable
private fun VideoPage(
    item: MediaItem,
    active: Boolean,
    chromeVisible: Boolean,
    onChromeVisibleChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var player by remember(item.id) { mutableStateOf<ExoPlayer?>(null) }
    var playerView by remember(item.id) { mutableStateOf<PlayerView?>(null) }

    // Los controles del video siguen al chrome del visor.
    LaunchedEffect(chromeVisible, playerView) {
        val view = playerView ?: return@LaunchedEffect
        if (chromeVisible) view.showController() else view.hideController()
    }

    DisposableEffect(item.id, active) {
        if (active) {
            val exo = ExoPlayer.Builder(context).build()
            exo.setMediaItem(Media3Item.fromUri(item.uri))
            exo.prepare()
            exo.playWhenReady = true
            player = exo
        }
        onDispose {
            player?.release()
            player = null
        }
    }

    DisposableEffect(lifecycleOwner, item.id) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) player?.pause()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = true
                    controllerAutoShow = true
                    controllerShowTimeoutMs = CHROME_AUTO_HIDE_MS.toInt()
                    setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                }
            },
            update = { view ->
                view.player = player
                view.setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { visibility ->
                    onChromeVisibleChange(visibility == View.VISIBLE)
                })
                if (playerView !== view) playerView = view
            },
            modifier = Modifier.fillMaxSize()
        )
        if (player == null) {
            CircularProgressIndicator(
                color = GalleryTheme.palette.tertiaryText,
                strokeWidth = 2.dp,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InfoSheet(item: MediaItem, onDismiss: () -> Unit) {
    val palette = GalleryTheme.palette
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.card.copy(alpha = 0.94f),
        scrimColor = palette.scrim,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .padding(bottom = 12.dp)
        ) {
            Text(
                text = item.name,
                color = palette.primaryText,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(14.dp))
            Hairline()
            Spacer(Modifier.height(10.dp))
            InfoRow("Nombre del archivo", item.name)
            InfoRow("Tipo", if (item.isVideo) "Video · ${item.mimeType}" else "Foto · ${item.mimeType}")
            InfoRow("Fecha", formatDateTime(item.dateMillis))
            InfoRow("Resolución", formatResolution(item.width, item.height))
            InfoRow("Tamaño", formatSize(item.sizeBytes))
            if (item.isVideo) {
                InfoRow("Duración", formatDuration(item.durationMs))
            }
            InfoRow("Carpeta", item.bucketName)
            Spacer(Modifier.height(10.dp))
            Hairline()
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = GalleryIcons.Shield,
                    contentDescription = null,
                    tint = palette.secondaryText,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Guardado solo en este dispositivo",
                    color = palette.secondaryText,
                    fontSize = 11.sp
                )
            }
            Spacer(
                Modifier
                    .height(10.dp)
                    .windowInsetsPadding(WindowInsets.navigationBars)
            )
        }
    }
}
