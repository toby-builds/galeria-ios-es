package com.hubclub.iosgallery.ui

import android.app.Application
import android.content.IntentSender
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hubclub.iosgallery.data.FaceIndex
import com.hubclub.iosgallery.data.FaceModels
import com.hubclub.iosgallery.data.FaceIndexer
import com.hubclub.iosgallery.data.FileOps
import com.hubclub.iosgallery.data.MediaRepository
import com.hubclub.iosgallery.data.MetaStore
import com.hubclub.iosgallery.data.AppSettings
import com.hubclub.iosgallery.data.SettingsStore
import com.hubclub.iosgallery.model.DeviceAlbum
import com.hubclub.iosgallery.model.ManagedAlbum
import com.hubclub.iosgallery.model.MediaItem
import com.hubclub.iosgallery.data.PersonGroup
import com.hubclub.iosgallery.model.MetaState
import com.hubclub.iosgallery.model.TrashEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

data class TrashOutcome(
    val entries: List<TrashEntry>,
    val consent: IntentSender?
)

class GalleryViewModel(app: Application) : AndroidViewModel(app) {

    private val repository = MediaRepository(app)
    private val metaStore = MetaStore(app)
    private val settingsStore = SettingsStore(app)

    val settings: StateFlow<AppSettings> = settingsStore.state

    val meta: StateFlow<MetaState> = metaStore.state

    private val _items = MutableStateFlow<List<MediaItem>>(emptyList())
    val items: StateFlow<List<MediaItem>> = _items.asStateFlow()

    /** Where the library grid was left, so the viewer can never reset it. */
    var gridIndex: Int = 0
    var gridOffset: Int = 0
    /** Id of the photo that was at the top of the grid (ChatGPT). */
    var gridAnchorId: Long? = null

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    init {
        viewModelScope.launch {
            purgeExpiredTrash()
            load(showSpinner = true)
            startFaceIndexingIfEnabled()
        }
    }

    fun refresh() {
        viewModelScope.launch { load(showSpinner = false) }
    }

    private suspend fun load(showSpinner: Boolean) {
        if (showSpinner) _loading.value = true
        val loaded = repository.loadLibrary()
        // Gemini: if the phone still holds the same photos, do not replace the list.
        // A new list instance makes the grid re-measure and can lose its place.
        if (!sameMediaList(_items.value, loaded)) {
            _items.value = loaded
        }
        _loading.value = false
    }

    private fun sameMediaList(a: List<MediaItem>, b: List<MediaItem>): Boolean {
        if (a.size != b.size) return false
        for (i in a.indices) {
            val x = a[i]
            val y = b[i]
            if (x.id != y.id || x.dateMillis != y.dateMillis || x.name != y.name || x.isVideo != y.isVideo) {
                return false
            }
        }
        return true
    }

    private suspend fun purgeExpiredTrash() {
        val cutoff = System.currentTimeMillis() - 30L * 24L * 60L * 60L * 1000L
        val expired = metaStore.state.value.trash.filter { it.deletedAt < cutoff }.map { it.id }
        if (expired.isNotEmpty()) metaStore.purgeTrash(expired)
    }

    // ------------------------------------------------------------ appearance

    fun setDockScale(value: Float) = settingsStore.setDockScale(value)

    fun setGlassOpacity(value: Float) = settingsStore.setGlassOpacity(value)

    fun setThemeMode(value: String) = settingsStore.setThemeMode(value)

    fun setGridColumns(value: Int) = settingsStore.setGridColumns(value)

    fun setAllFilesAsked() = settingsStore.setAllFilesAsked()

    // ------------------------------------------------------------------ caras

    private val faceIndex by lazy { FaceIndex(getApplication()) }
    val faceIndexer by lazy { FaceIndexer(getApplication(), faceIndex, viewModelScope) }
    /** La descarga del paquete, para poder cortarla si se apaga el interruptor. */
    private var faceDownload: Job? = null

    fun downloadFaceModels(allowMetered: Boolean, onReady: () -> Unit, onNeedsConsent: () -> Unit, onError: (String) -> Unit) {
        if (!settings.value.facesEnabled) return
        if (FaceModels.ready(getApplication())) {
            onReady()
            return
        }
        faceDownload?.cancel()
        faceDownload = viewModelScope.launch {
            when (val result = FaceModels.ensure(getApplication(), allowMetered)) {
                is FaceModels.Result.Ready -> onReady()
                is FaceModels.Result.NeedsMeteredConsent -> onNeedsConsent()
                is FaceModels.Result.Failed -> onError(result.message)
            }
        }
    }

    fun startFaceIndexingIfEnabled() {
        if (!settings.value.facesEnabled) return
        val current = _items.value
        faceIndex.prune(current.map { it.id }.toSet())
        if (settings.value.facesIndexOnlyCharging) faceIndexer.startAutomatic(current)
        else faceIndexer.startManual(current)
    }

    fun indexFacesNow() {
        if (!settings.value.facesEnabled) return
        faceIndexer.startManual(_items.value)
    }

    fun faceGroups(): List<PersonGroup> =
        if (settings.value.facesEnabled) faceIndex.groups() else emptyList()

    /** Al apagarlo: se corta la descarga, se para la indexacion y se borra el indice. */
    fun setFacesEnabled(value: Boolean) {
        settingsStore.setFacesEnabled(value)
        if (value) {
            startFaceIndexingIfEnabled()
        } else {
            faceDownload?.cancel()
            faceDownload = null
            faceIndexer.shutdown()
        }
    }

    fun setFacesIndexOnlyCharging(value: Boolean) {
        settingsStore.setFacesIndexOnlyCharging(value)
        if (value) faceIndexer.stop("Solo se indexa con el cargador conectado")
    }

    fun setFacesWifiOnlyDownload(value: Boolean) = settingsStore.setFacesWifiOnlyDownload(value)

    // --------------------------------------------------------- álbumes ocultos

    fun hideAlbums(keys: Set<String>) {
        if (keys.isEmpty()) return
        settingsStore.setHiddenAlbums(settings.value.hiddenAlbums + keys)
    }

    fun showAlbum(key: String) {
        settingsStore.setHiddenAlbums(settings.value.hiddenAlbums - key)
    }

    fun showAllAlbums() = settingsStore.setHiddenAlbums(emptySet())

    fun resetSettings() = settingsStore.reset()

    /** Device folders, derived from the media index. */
    fun deviceAlbums(items: List<MediaItem>): List<DeviceAlbum> = repository.buildDeviceAlbums(items)

    // ------------------------------------------------------------- favourites

    fun toggleFavorite(id: Long) {
        viewModelScope.launch { metaStore.toggleFavorite(id) }
    }

    fun setFavorite(ids: Collection<Long>, favorite: Boolean) {
        viewModelScope.launch { metaStore.setFavorites(ids, favorite) }
    }

    // ----------------------------------------------------------------- albums

    fun createAlbum(name: String, onCreated: (ManagedAlbum) -> Unit) {
        viewModelScope.launch { onCreated(metaStore.createAlbum(name)) }
    }

    fun renameAlbum(albumId: String, name: String) {
        viewModelScope.launch { metaStore.renameAlbum(albumId, name) }
    }

    fun deleteAlbum(albumId: String) {
        viewModelScope.launch { metaStore.deleteAlbum(albumId) }
    }

    fun addToAlbum(albumId: String, ids: Collection<Long>) {
        viewModelScope.launch { metaStore.addToAlbum(albumId, ids) }
    }

    fun removeFromAlbum(albumId: String, ids: Collection<Long>) {
        viewModelScope.launch { metaStore.removeFromAlbum(albumId, ids) }
    }

    // ------------------------------------------------------------------ trash

    /**
     * Soft delete: copies the bytes into the app's private trash first, then asks
     * Android to remove the original. If the system needs confirmation, the
     * returned IntentSender must be launched by the UI.
     */
    suspend fun moveToTrash(targets: List<MediaItem>): TrashOutcome {
        val context = getApplication<Application>()
        val trashDir = metaStore.trashDirectory()
        val entries = mutableListOf<TrashEntry>()
        for (item in targets) {
            val entry = FileOps.copyIntoTrash(context, item, trashDir) ?: continue
            entries.add(entry)
            metaStore.addTrashEntry(entry)
        }
        val uris = targets.map { it.uri }
        val deleted = FileOps.deleteNow(context, uris)
        val consent = if (deleted < uris.size) FileOps.deleteConsent(context, uris) else null
        return TrashOutcome(entries, consent)
    }

    /**
     * Hides items in the private folder: the bytes move into app storage, out of
     * MediaStore, so they disappear from the library, albums, favourites and search.
     */
    suspend fun moveToPrivate(targets: List<MediaItem>): TrashOutcome {
        val context = getApplication<Application>()
        val dir = metaStore.privateDirectory()
        val entries = mutableListOf<TrashEntry>()
        for (item in targets) {
            val entry = FileOps.copyIntoTrash(context, item, dir) ?: continue
            entries.add(entry)
            metaStore.addPrivateEntry(entry)
        }
        val uris = targets.map { it.uri }
        val deleted = FileOps.deleteNow(context, uris)
        val consent = if (deleted < uris.size) FileOps.deleteConsent(context, uris) else null
        return TrashOutcome(entries, consent)
    }

    fun discardPrivate(entries: List<TrashEntry>) {
        viewModelScope.launch {
            val dir = metaStore.privateDirectory()
            entries.forEach {
                FileOps.deleteTrashFile(dir, it)
                metaStore.removePrivateEntry(it.id)
            }
        }
    }

    fun restoreFromPrivate(entries: List<TrashEntry>, onDone: (Int) -> Unit = {}) {
        viewModelScope.launch {
            val context = getApplication<Application>()
            val dir = metaStore.privateDirectory()
            var restored = 0
            for (entry in entries) {
                val ok = FileOps.restore(context, entry, dir)
                if (ok) {
                    metaStore.removePrivateEntry(entry.id)
                    restored++
                }
            }
            onDone(restored)
            if (restored > 0) load(showSpinner = false)
        }
    }

    fun discardTrash(entries: List<TrashEntry>) {
        viewModelScope.launch {
            val dir = metaStore.trashDirectory()
            entries.forEach { FileOps.deleteTrashFile(dir, it) }
            metaStore.purgeTrash(entries.map { it.id })
        }
    }

    fun restoreFromTrash(entry: TrashEntry, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val context = getApplication<Application>()
            val ok = FileOps.restore(context, entry, metaStore.trashDirectory())
            if (ok) metaStore.removeTrashEntry(entry.id)
            onDone(ok)
            if (ok) load(showSpinner = false)
        }
    }

    fun deletePermanently(entries: List<TrashEntry>, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            val dir = metaStore.trashDirectory()
            entries.forEach { FileOps.deleteTrashFile(dir, it) }
            metaStore.purgeTrash(entries.map { it.id })
            onDone()
        }
    }

    // ------------------------------------------------------------- file ops

    fun renameMedia(item: MediaItem, newName: String, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = FileOps.rename(getApplication<Application>(), item, newName)
            if (ok) load(showSpinner = false)
            onDone(ok)
        }
    }
}
