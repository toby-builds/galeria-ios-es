package com.hubclub.iosgallery

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import android.content.BroadcastReceiver
import android.content.IntentFilter
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hubclub.iosgallery.ui.AlbumDetailScreen
import com.hubclub.iosgallery.ui.AlbumsScreen
import com.hubclub.iosgallery.ui.BlurryScreen
import com.hubclub.iosgallery.ui.DuplicatesScreen
import com.hubclub.iosgallery.ui.CustomizeScreen
import com.hubclub.iosgallery.ui.EmptyState
import com.hubclub.iosgallery.ui.FavoritesScreen
import com.hubclub.iosgallery.ui.GalleryActionSheet
import com.hubclub.iosgallery.ui.SheetAction
import com.hubclub.iosgallery.ui.GalleryBottomBar
import com.hubclub.iosgallery.ui.GalleryIcons
import com.hubclub.iosgallery.ui.GalleryTab
import com.hubclub.iosgallery.ui.GalleryViewModel
import com.hubclub.iosgallery.ui.GlassPanel
import com.hubclub.iosgallery.ui.LaunchAnimation
import com.hubclub.iosgallery.ui.LibraryScreen
import com.hubclub.iosgallery.ui.PrimaryButton
import com.hubclub.iosgallery.ui.PrivateScreen
import com.hubclub.iosgallery.ui.SearchScreen
import com.hubclub.iosgallery.ui.TrashScreen
import com.hubclub.iosgallery.ui.ViewerRequest
import com.hubclub.iosgallery.ui.ViewerScreen
import com.hubclub.iosgallery.ui.glassClickable
import com.hubclub.iosgallery.ui.rememberPrivateFlow
import com.hubclub.iosgallery.ui.theme.GalleryTheme
import com.hubclub.iosgallery.ui.theme.IOSGalleryTheme
import com.hubclub.iosgallery.util.groupByDate
import com.hubclub.iosgallery.data.FaceModels
import com.hubclub.iosgallery.ui.FacesScreen
import com.hubclub.iosgallery.util.hasAllFilesAccess
import com.hubclub.iosgallery.util.requestAllFilesAccess
import com.hubclub.iosgallery.util.hasMediaPermission
import com.hubclub.iosgallery.util.openAppSettings
import com.hubclub.iosgallery.util.requiredMediaPermissions
import com.hubclub.iosgallery.util.shouldExplainAgain
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // iOS-style zoom: the window grows out of the icon and shrinks back into it.
            overrideActivityTransition(
                OVERRIDE_TRANSITION_OPEN,
                R.anim.app_open_enter,
                R.anim.app_open_exit
            )
            overrideActivityTransition(
                OVERRIDE_TRANSITION_CLOSE,
                R.anim.app_close_enter,
                R.anim.app_close_exit
            )
        }
        setContent {
            val vm: GalleryViewModel = viewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()
            IOSGalleryTheme(
                darkTheme = settings.darkOverride ?: isSystemInDarkTheme(),
                glassOpacity = settings.glassOpacity
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = GalleryTheme.palette.background
                ) {
                    androidx.compose.runtime.CompositionLocalProvider(
                        com.hubclub.iosgallery.ui.LocalGridColumns provides settings.gridColumns
                    ) {
                        GalleryRoot(vm = vm)
                    }
                }
            }
        }
    }
}

private sealed interface Screen {
    data object Tabs : Screen
    data object Trash : Screen
    data object Private : Screen
    data object Customize : Screen
    data object Blurry : Screen
    data object Duplicates : Screen
    data object Faces : Screen
    data class DayAlbum(val label: String) : Screen
    data class DeviceAlbumDetail(val bucketId: Long) : Screen
    data class ManagedAlbumDetail(val albumId: String) : Screen
}

/** Height reserved for the floating glass tab bar (scrim + pill + system inset). */
private val BottomBarHeight = 108.dp

@Composable
fun GalleryRoot(vm: GalleryViewModel = viewModel()) {
    val context = LocalContext.current
    // ChatGPT: el estado de la rejilla vive fuera de los AnimatedContent, asi no
    // desaparece al abrir el visor ni al cambiar de pestana.
    val libraryGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val activity = context as? Activity
    val palette = GalleryTheme.palette

    val items by vm.items.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val meta by vm.meta.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()

    var granted by remember { mutableStateOf(hasMediaPermission(context)) }
    var asked by remember { mutableStateOf(false) }
    var blocked by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(GalleryTab.Library) }
    var screen by remember { mutableStateOf<Screen>(Screen.Tabs) }
    var viewer by remember { mutableStateOf<ViewerRequest?>(null) }
    var librarySelection by remember { mutableStateOf(false) }
    // El menu vive aqui, no en LibraryScreen: asi se abre igual desde las cuatro
    // pestanas y el toque no depende de que otra pantalla este compuesta.
    var showMenu by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    var newestFirst by rememberSaveable { mutableStateOf(true) }
    var showLaunch by rememberSaveable { mutableStateOf(true) }
    var closing by remember { mutableStateOf(false) }
    // The content only carries a graphics layer while it is actually animating: a
    // permanent layer costs a full-screen buffer and breaks SurfaceView (video).
    var animating by remember { mutableStateOf(true) }

    // The content starts small and transparent, then grows out of the launch mark.
    val contentScale = remember { Animatable(0.90f) }
    val contentAlpha = remember { Animatable(0f) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val message: (String) -> Unit = { text ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(text)
        }
    }

    val privateFlow = rememberPrivateFlow(vm, message)

    // ---- caras: descarga unica del paquete, con la pregunta de datos moviles ----
    var showMeteredDialog by remember { mutableStateOf(false) }
    val requestFaceModels: (() -> Unit) -> Unit = { onReady ->
        if (!settings.facesEnabled) {
            message("Personas está apagado")
        } else if (FaceModels.ready(context)) {
            onReady()
        } else {
            vm.downloadFaceModels(
                allowMetered = !settings.facesWifiOnlyDownload,
                onReady = onReady,
                onNeedsConsent = { showMeteredDialog = true },
                onError = { message(it) }
            )
        }
    }

    // Al conectar el cargador: si está encendido y la preferencia lo pide, arranca.
    DisposableEffect(settings.facesEnabled, settings.facesIndexOnlyCharging) {
        val filter = IntentFilter(android.content.Intent.ACTION_POWER_CONNECTED)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: android.content.Context?, intent: android.content.Intent?) {
                vm.startFaceIndexingIfEnabled()
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, android.content.Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(receiver, filter)
        }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    // Si el interruptor se apaga, la pantalla de Personas no puede quedarse abierta.
    LaunchedEffect(settings.facesEnabled) {
        if (!settings.facesEnabled && screen == Screen.Faces) screen = Screen.Tabs
    }

    val credentialLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) screen = Screen.Private
    }

    // The private folder only opens after the phone's own lock says yes.
    val openPrivate: () -> Unit = openPrivate@{
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (keyguard == null || !keyguard.isDeviceSecure) {
            message("Configura la huella o el bloqueo del teléfono para usar la carpeta privada")
            return@openPrivate
        }
        val askLock: () -> Unit = {
            val intent = keyguard.createConfirmDeviceCredentialIntent(
                "Carpeta privada",
                "Confirma el bloqueo del teléfono"
            )
            if (intent != null) credentialLauncher.launch(intent)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && activity != null) {
            val executor = context.mainExecutor
            runCatching {
                val prompt = BiometricPrompt.Builder(context)
                    .setTitle("Carpeta privada")
                    .setSubtitle("Confirma tu huella para entrar")
                    .setNegativeButton("Cancelar", executor) { _, _ -> }
                    .build()
                prompt.authenticate(
                    CancellationSignal(),
                    executor,
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(
                            result: BiometricPrompt.AuthenticationResult?
                        ) {
                            screen = Screen.Private
                        }

                        override fun onAuthenticationError(
                            errorCode: Int,
                            errString: CharSequence?
                        ) {
                            // No fingerprint enrolled or not available: the phone's lock is enough.
                            askLock()
                        }
                    }
                )
            }.onFailure { askLock() }
        } else {
            askLock()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        asked = true
        val now = hasMediaPermission(context)
        granted = now
        blocked = !now && result.values.isNotEmpty() && result.values.none { it } &&
            !shouldExplainAgain(activity)
        if (now) vm.refresh()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    // El efecto de ciclo de vida se crea una sola vez: lee el visor a traves de un estado
    // actualizado para no quedarse con el valor del primer dibujado.
    val viewerOpen by rememberUpdatedState(viewer != null)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val now = hasMediaPermission(context)
                if (now != granted) granted = now
                // ChatGPT: no recargar la biblioteca mientras el visor esta abierto.
                if (now && !viewerOpen) vm.refresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = viewer == null && screen != Screen.Tabs) {
        screen = Screen.Tabs
    }

    BackHandler(enabled = viewer == null && screen == Screen.Tabs && !closing) {
        closing = true
    }

    // Opening: once the icon has bloomed, the gallery zooms and fades in.
    LaunchedEffect(showLaunch) {
        if (!showLaunch) {
            coroutineScope {
                launch {
                    contentScale.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = 0.88f,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                }
                launch {
                    contentAlpha.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
                    )
                }
            }
            animating = false
        }
    }

    // Safety net: whatever happens to the launch mark (animation turned off in system
    // settings, an early config change, the overlay being skipped), the gallery must
    // never be left invisible.
    LaunchedEffect(Unit) {
        delay(2600)
        if (contentAlpha.value < 1f && !closing) {
            contentScale.snapTo(1f)
            contentAlpha.snapTo(1f)
            animating = false
        }
    }

    // Closing: shrink back towards the icon, then hand over to the system transition.
    LaunchedEffect(closing) {
        if (closing) {
            animating = true
            coroutineScope {
                launch {
                    contentScale.animateTo(
                        targetValue = 0.90f,
                        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
                    )
                }
                launch {
                    contentAlpha.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 200)
                    )
                }
            }
            activity?.finish()
        }
    }

    val deviceAlbums = remember(items) { vm.deviceAlbums(items) }
    // El nombre de cada carpeta del dispositivo se recuerda: al mover la ultima
    // foto a la privada la carpeta desaparece de la lista y antes la app decia
    // "Album no disponible". Ahora se queda abierta y vacia, como en iOS.
    val albumNames = remember { androidx.compose.runtime.mutableStateMapOf<Long, String>() }
    // Una sola vez: pedir "Todos los archivos" para que Android no pregunte en cada borrado.
    var askAllFiles by remember { mutableStateOf(false) }
    // El permiso de fotos se concede despues del primer dibujo: el aviso se decide
    // aqui, cuando ya se sabe si hay acceso y si ya se pregunto antes.
    LaunchedEffect(granted, settings.allFilesAsked) {
        if (granted && !settings.allFilesAsked && !hasAllFilesAccess(context)) askAllFiles = true
    }

    // Una sola vez en la vida de la app: explicar el permiso que quita el
    // "¿Deseas permitir que iOS Gallery borre esta foto?" de cada borrado.
    if (showMeteredDialog) {
        AlertDialog(
            onDismissRequest = { showMeteredDialog = false },
            title = { Text("No estás en Wi-Fi") },
            text = {
                Text(
                    "Bajar el paquete de caras con datos móviles consume más datos. " +
                        "¿Quieres hacerlo igual?"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showMeteredDialog = false
                    vm.downloadFaceModels(
                        allowMetered = true,
                        onReady = { vm.indexFacesNow() },
                        onNeedsConsent = { showMeteredDialog = true },
                        onError = { message(it) }
                    )
                }) { Text("Bajar igual") }
            },
            dismissButton = {
                TextButton(onClick = { showMeteredDialog = false }) { Text("Ahora no") }
            }
        )
    }

    if (askAllFiles) {
        AlertDialog(
            onDismissRequest = {
                askAllFiles = false
                vm.setAllFilesAsked()
            },
            title = { Text("Borrar sin preguntar cada vez") },
            text = {
                Text(
                    "Android pide permiso cada vez que la app borra una foto que no creó ella. " +
                        "Con \"Permitir acceso a todos los archivos\", iOS Gallery borra directo, como " +
                        "la app Fotos del iPhone. Se pide una sola vez y solo lo usa para eso."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    askAllFiles = false
                    vm.setAllFilesAsked()
                    requestAllFilesAccess(context)
                }) { Text("Permitir") }
            },
            dismissButton = {
                TextButton(onClick = {
                    askAllFiles = false
                    vm.setAllFilesAsked()
                }) { Text("Ahora no") }
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize().background(palette.background)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (animating) {
                        Modifier.graphicsLayer {
                            scaleX = contentScale.value
                            scaleY = contentScale.value
                            alpha = contentAlpha.value
                        }
                    } else {
                        Modifier
                    }
                )
        ) {
        if (!granted) {
            PermissionGate(
                asked = asked,
                blocked = blocked,
                onRequest = { permissionLauncher.launch(requiredMediaPermissions()) },
                onOpenSettings = { openAppSettings(context) }
            )
        } else {
            AnimatedContent(
                targetState = screen,
                transitionSpec = {
                    if (targetState !is Screen.Tabs) {
                        // push: the new screen settles forward, the old one drifts back
                        (fadeIn(tween(240)) + scaleIn(
                            initialScale = 0.965f,
                            animationSpec = spring(
                                dampingRatio = 0.9f,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ) + slideInHorizontally { it / 16 }) togetherWith
                            (fadeOut(tween(150)) + scaleOut(
                                targetScale = 1.015f,
                                animationSpec = tween(200)
                            ))
                    } else {
                        // pop: mirrored, so going back feels like the same movement reversed
                        (fadeIn(tween(220)) + scaleIn(
                            initialScale = 1.02f,
                            animationSpec = spring(
                                dampingRatio = 0.9f,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        )) togetherWith
                            (fadeOut(tween(180)) + scaleOut(
                                targetScale = 0.97f,
                                animationSpec = tween(220)
                            ))
                    }
                },
                label = "screen"
            ) { current ->
                when (current) {
                    Screen.Tabs -> AnimatedContent(
                        targetState = tab,
                        transitionSpec = {
                            // The content travels the same way the glass capsule does.
                            val direction =
                                if (targetState.ordinal > initialState.ordinal) 1 else -1
                            (slideInHorizontally(
                                animationSpec = spring(
                                    dampingRatio = 0.92f,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            ) { width -> direction * width / 7 } +
                                fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                                scaleIn(
                                    initialScale = 0.985f,
                                    animationSpec = tween(
                                        durationMillis = 280,
                                        easing = FastOutSlowInEasing
                                    )
                                )) togetherWith
                                (slideOutHorizontally(
                                    animationSpec = tween(
                                        durationMillis = 240,
                                        easing = FastOutSlowInEasing
                                    )
                                ) { width -> -direction * width / 11 } +
                                    fadeOut(tween(180)) +
                                    scaleOut(targetScale = 0.995f, animationSpec = tween(200)))
                        },
                        label = "tab"
                    ) { currentTab ->
                        when (currentTab) {
                            GalleryTab.Library -> LibraryScreen(
                                items = items,
                                favorites = meta.favorites,
                                loading = loading,
                                albums = meta.albums,
                                bottomBarHeight = BottomBarHeight,
                                gridState = libraryGridState,
                                favoritesOnly = favoritesOnly,
                                onFavoritesOnlyChange = { favoritesOnly = it },
                                newestFirst = newestFirst,
                                onNewestFirstChange = { newestFirst = it },
                                vm = vm,
                                onOpenViewer = { list, index -> viewer = ViewerRequest(list, index) },
                                onSelectionActive = { librarySelection = it },
                                onOpenCustomize = { screen = Screen.Customize },
                                onOpenTrash = { screen = Screen.Trash },
                                onOpenPrivate = openPrivate,
                                onMoveToPrivate = privateFlow,
                                onMessage = message
                            )

                            GalleryTab.Albums -> AlbumsScreen(
                                items = items,
                                favorites = meta.favorites,
                                deviceAlbums = deviceAlbums,
                                managedAlbums = meta.albums,
                                trashCount = meta.trash.size,
                                bottomBarHeight = BottomBarHeight,
                                vm = vm,
                                onOpenDeviceAlbum = { album ->
                                    screen = Screen.DeviceAlbumDetail(album.bucketId)
                                },
                                onOpenManagedAlbum = { album ->
                                    screen = Screen.ManagedAlbumDetail(album.id)
                                },
                                onOpenDayAlbum = { label -> screen = Screen.DayAlbum(label) },
                                onOpenTrash = { screen = Screen.Trash },
                                hiddenAlbums = settings.hiddenAlbums,
                                onHideAlbums = { vm.hideAlbums(it) },
                                onMessage = message
                            )

                            GalleryTab.Favorites -> FavoritesScreen(
                                items = items,
                                favorites = meta.favorites,
                                bottomBarHeight = BottomBarHeight,
                                onOpenViewer = { list, index -> viewer = ViewerRequest(list, index) }
                            )

                            GalleryTab.Search -> SearchScreen(
                                items = items,
                                favorites = meta.favorites,
                                deviceAlbums = deviceAlbums,
                                managedAlbums = meta.albums,
                                bottomBarHeight = BottomBarHeight,
                                onOpenViewer = { list, index -> viewer = ViewerRequest(list, index) },
                                onOpenDeviceAlbum = { album ->
                                    screen = Screen.DeviceAlbumDetail(album.bucketId)
                                },
                                onOpenManagedAlbum = { album ->
                                    screen = Screen.ManagedAlbumDetail(album.id)
                                }
                            )
                        }
                    }

                    Screen.Customize -> CustomizeScreen(
                        settings = settings,
                        onDockScale = { vm.setDockScale(it) },
                        onGlassOpacity = { vm.setGlassOpacity(it) },
                        onThemeMode = { vm.setThemeMode(it) },
                        onGridColumns = { vm.setGridColumns(it) },
                        onFacesEnabled = { vm.setFacesEnabled(it) },
                        onFacesOnlyCharging = { vm.setFacesIndexOnlyCharging(it) },
                        onFacesWifiOnly = { vm.setFacesWifiOnlyDownload(it) },
                        onShowAlbum = { vm.showAlbum(it) },
                        onShowAllAlbums = { vm.showAllAlbums() },
                        onReset = { vm.resetSettings() },
                        onBack = { screen = Screen.Tabs }
                    )

                    is Screen.DayAlbum -> {
                        val group = groupByDate(items).firstOrNull { it.label == current.label }
                        run {
                            AlbumDetailScreen(
                                title = current.label,
                                items = group?.items ?: emptyList(),
                                allItems = items,
                                favorites = meta.favorites,
                                managedAlbum = null,
                                bottomBarHeight = BottomBarHeight,
                                vm = vm,
                                onBack = { screen = Screen.Tabs },
                                onOpenViewer = { list, index -> viewer = ViewerRequest(list, index) },
                                onMessage = message,
                                onMoveToPrivate = privateFlow
                            )
                        }
                    }

                    Screen.Duplicates -> DuplicatesScreen(
                        items = items,
                        vm = vm,
                        onOpenViewer = { list, index -> viewer = ViewerRequest(list, index) },
                        onBack = { screen = Screen.Tabs },
                        onMessage = message
                    )

                    Screen.Faces -> {
                        val facesProgress by vm.faceIndexer.progress.collectAsStateWithLifecycle()
                        val people = remember(items, meta, facesProgress.version) { vm.faceGroups() }
                        FacesScreen(
                            items = items,
                            groups = people,
                            progress = facesProgress.message,
                            indexing = facesProgress.running,
                            onOpenPerson = { group ->
                                val album = meta.albums.firstOrNull { it.name == "Persona ${group.id}" }
                                if (album != null) screen = Screen.ManagedAlbumDetail(album.id)
                                else message("Persona con ${group.photoIds.size} fotos")
                            },
                            onIndexNow = { requestFaceModels { vm.indexFacesNow() } },
                            onBack = { screen = Screen.Tabs }
                        )
                    }

                    Screen.Blurry -> BlurryScreen(
                        items = items,
                        onOpenViewer = { list, index -> viewer = ViewerRequest(list, index) },
                        onBack = { screen = Screen.Tabs }
                    )

                    Screen.Private -> PrivateScreen(
                        entries = meta.privateItems,
                        privateDir = File(context.filesDir, "privada"),
                        vm = vm,
                        onBack = { screen = Screen.Tabs },
                        onMessage = message
                    )

                    Screen.Trash -> TrashScreen(
                        entries = meta.trash,
                        trashDir = File(context.filesDir, "trash"),
                        vm = vm,
                        onBack = { screen = Screen.Tabs },
                        onMessage = message
                    )

                    is Screen.DeviceAlbumDetail -> {
                        val album = deviceAlbums.firstOrNull { it.bucketId == current.bucketId }
                        if (album != null) albumNames[current.bucketId] = album.name
                        val albumName = album?.name ?: albumNames[current.bucketId]
                        if (albumName == null) {
                            MissingAlbum(onBack = { screen = Screen.Tabs })
                        } else {
                            AlbumDetailScreen(
                                title = albumName,
                                items = album?.items ?: emptyList(),
                                allItems = items,
                                favorites = meta.favorites,
                                managedAlbum = null,
                                bottomBarHeight = BottomBarHeight,
                                vm = vm,
                                onBack = { screen = Screen.Tabs },
                                onOpenViewer = { list, index -> viewer = ViewerRequest(list, index) },
                                onMessage = message,
                                onMoveToPrivate = privateFlow
                            )
                        }
                    }

                    is Screen.ManagedAlbumDetail -> {
                        val album = meta.albums.firstOrNull { it.id == current.albumId }
                        if (album == null) {
                            MissingAlbum(onBack = { screen = Screen.Tabs })
                        } else {
                            val albumItems = remember(album.itemIds, items) {
                                val byId = items.associateBy { it.id }
                                album.itemIds.mapNotNull { byId[it] }
                            }
                            AlbumDetailScreen(
                                title = album.name,
                                items = albumItems,
                                allItems = items,
                                favorites = meta.favorites,
                                managedAlbum = album,
                                bottomBarHeight = BottomBarHeight,
                                vm = vm,
                                onBack = { screen = Screen.Tabs },
                                onOpenViewer = { list, index -> viewer = ViewerRequest(list, index) },
                                onMessage = message,
                                onMoveToPrivate = privateFlow
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = screen == Screen.Tabs && !librarySelection && viewer == null,
                enter = fadeIn(tween(200)) + slideInVertically(tween(240)) { it / 4 },
                exit = fadeOut(tween(140)) + slideOutVertically(tween(170)) { it / 4 },
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                GalleryBottomBar(
                    current = tab,
                    onSelect = { tab = it },
                    scale = settings.dockScale,
                    onMenu = if (tab == GalleryTab.Library) {
                        { showMenu = true }
                    } else {
                        null
                    }
                )
            }

            GalleryActionSheet(
                visible = showMenu,
                title = "iOS Gallery",
                actions = listOfNotNull(
                    SheetAction(
                        if (favoritesOnly) "Mostrar todas las fotos" else "Mostrar solo favoritos",
                        GalleryIcons.Heart
                    ) { favoritesOnly = !favoritesOnly },
                    SheetAction(
                        if (newestFirst) "Orden: más antiguos primero" else "Orden: más recientes primero",
                        GalleryIcons.Restore
                    ) { newestFirst = !newestFirst },
                    SheetAction("Fotos borrosas", GalleryIcons.Search) {
                        screen = Screen.Blurry
                    },
                    SheetAction("Fotos repetidas", GalleryIcons.Copy) {
                        screen = Screen.Duplicates
                    },
                    if (settings.facesEnabled) {
                        SheetAction("Personas", GalleryIcons.Albums) { screen = Screen.Faces }
                    } else null,
                    SheetAction("Carpeta privada", GalleryIcons.Shield) { openPrivate() },
                    SheetAction("Personalizar apariencia", GalleryIcons.Grid) {
                        screen = Screen.Customize
                    },
                    SheetAction("Eliminados recientemente", GalleryIcons.Trash) {
                        screen = Screen.Trash
                    },
                    SheetAction("Actualizar biblioteca", GalleryIcons.Restore) {
                        vm.refresh()
                        message("Biblioteca actualizada")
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

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 108.dp, start = 12.dp, end = 12.dp)
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = if (palette.isDark) Color(0xFF2C2C33) else Color(0xFF1B1D24),
                    contentColor = Color.White,
                    shape = RoundedCornerShape(16.dp)
                )
            }
        }

        // ---- full-screen viewer, with a soft glass zoom transition -------------
        val request = viewer
        var lastRequest by remember { mutableStateOf<ViewerRequest?>(null) }
        // SideEffect (not an assignment in the composition body) so the first frame
        // already composes the viewer instead of flashing an empty overlay.
        SideEffect { if (request != null) lastRequest = request }
        AnimatedVisibility(
            visible = request != null,
            enter = fadeIn(tween(180)) + scaleIn(
                initialScale = 0.94f,
                animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)
            ),
            exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.96f, animationSpec = tween(160))
        ) {
            (request ?: lastRequest)?.let { safe ->
                ViewerScreen(
                    request = safe,
                    favorites = meta.favorites,
                    vm = vm,
                    onClose = { viewer = null },
                    onMessage = message
                )
            }
        }

        }

        // ---- animated app icon on launch --------------------------------------
        AnimatedVisibility(
            visible = showLaunch,
            enter = fadeIn(tween(1)),
            exit = fadeOut(tween(280))
        ) {
            LaunchAnimation(onFinished = { showLaunch = false })
        }
    }
}

@Composable
private fun MissingAlbum(onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.statusBarsPadding().fillMaxWidth().padding(12.dp)) {
            com.hubclub.iosgallery.ui.GlassIconButton(
                icon = GalleryIcons.Back,
                contentDescription = "Atrás",
                onClick = onBack,
                tint = GalleryTheme.palette.primaryText,
                size = 38.dp
            )
        }
        EmptyState(
            icon = GalleryIcons.Albums,
            title = "Álbum no disponible",
            message = "Este álbum ya no existe."
        )
    }
}

// ---------------------------------------------------------------- permissions

@Composable
private fun PermissionGate(
    asked: Boolean,
    blocked: Boolean,
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val palette = GalleryTheme.palette
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        GlassPanel(
            shape = RoundedCornerShape(32.dp),
            elevation = 26.dp,
            contentPadding = PaddingValues(horizontal = 26.dp, vertical = 30.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                com.hubclub.iosgallery.ui.FlowerMark(size = 76.dp)
                Spacer(Modifier.height(24.dp))
                Text(
                    text = if (asked) "El acceso a fotos está desactivado" else "Bienvenido a iOS Gallery",
                    color = palette.primaryText,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = if (asked)
                        "iOS Gallery necesita acceso a las fotos y los videos de este dispositivo para mostrarlos. Puedes dar el acceso otra vez abajo, o permitirlo en los ajustes del sistema."
                    else
                        "Una galería simple y privada para las fotos y los videos que ya están en tu dispositivo. Da el acceso y todo aparece en un solo lugar.",
                    color = palette.secondaryText,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Sin cuenta · Sin internet · Sin rastreo",
                    color = palette.tertiaryText,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(26.dp))
                PrimaryButton(
                    label = if (asked) "Permitir acceso" else "Continuar",
                    onClick = onRequest
                )
                if (blocked) {
                    Spacer(Modifier.height(10.dp))
                    PrimaryButton(
                        label = "Abrir ajustes",
                        onClick = onOpenSettings,
                        filled = false
                    )
                }
                Spacer(Modifier.height(26.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = GalleryIcons.Shield,
                        contentDescription = null,
                        tint = palette.tertiaryText,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Esta aplicación no tiene permiso de internet",
                        color = palette.tertiaryText,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}
