package com.hubclub.iosgallery.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import com.hubclub.iosgallery.model.MediaItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * La regla estricta de Toby: la indexacion automatica corre SOLO con el cargador
 * conectado y se corta en el acto al desconectarlo. La manual la lanza el cuando
 * quiera, con o sin cargador.
 *
 * Cada tanda lleva un numero (token). Solo la tanda duena del token puede
 * limpiar la referencia del trabajo, asi que arrancar una nueva mientras la
 * anterior muere no deja a nadie huerfano.
 */
class FaceIndexer(
    private val context: Context,
    private val index: FaceIndex,
    private val scope: CoroutineScope
) {

    data class Progress(
        val running: Boolean = false,
        val done: Int = 0,
        val total: Int = 0,
        val people: Int = 0,
        val message: String = "",
        /** Cambia cada vez que avanza una tanda, para que la pantalla se rehaga. */
        val version: Int = 0
    )

    private val _progress = MutableStateFlow(Progress())
    val progress: StateFlow<Progress> = _progress.asStateFlow()

    private val gate = Mutex()
    private var job: Job? = null
    private var token: Int = 0
    private var receiver: BroadcastReceiver? = null

    fun isPlugged(): Boolean {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        return status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
    }

    fun startAutomatic(items: List<MediaItem>) {
        if (!isPlugged()) {
            _progress.value = _progress.value.copy(
                running = false,
                message = "Conecta el cargador para indexar, o usa Indexar ahora"
            )
            return
        }
        start(items, manual = false)
    }

    fun startManual(items: List<MediaItem>) = start(items, manual = true)

    private fun start(items: List<MediaItem>, manual: Boolean) {
        if (job?.isActive == true) return
        if (!FaceModels.ready(context)) {
            _progress.value = _progress.value.copy(message = "Falta el paquete del modelo")
            return
        }
        val pending = items.filter { it.isImage && !index.has(it.id) }
        if (pending.isEmpty()) {
            _progress.value = _progress.value.copy(
                running = false,
                done = index.processedCount(),
                total = index.processedCount(),
                people = index.groups().size,
                message = "Todo indexado"
            )
            return
        }
        if (!manual) watchCharger()

        val myToken = ++token
        job = scope.launch(Dispatchers.Default) {
            gate.withLock {
                val engine = FaceEngine(context)
                try {
                    _progress.value = Progress(
                        running = true, done = 0, total = pending.size,
                        people = index.groups().size, message = "Buscando caras"
                    )
                    var done = 0
                    for (item in pending) {
                        // Se corta ENTRE fotos: nunca a mitad de una inferencia.
                        ensureActive()
                        if (!manual && !isPlugged()) {
                            _progress.value = _progress.value.copy(
                                running = false,
                                message = "Se desconecto el cargador: indexacion en pausa"
                            )
                            return@withLock
                        }
                        val faces = engine.facesOf(context, item.uri)
                        val vectors = ArrayList<FloatArray>(faces.size)
                        for (face in faces) {
                            // Si esto se cancela a mitad, la foto NO se marca hecha
                            ensureActive()
                            engine.embeddingOf(context, item.uri, face)?.let { vectors.add(it) }
                        }
                        index.commitPhoto(item.id, vectors)
                        done++
                        if (done % 5 == 0) {
                            index.save()
                            _progress.value = _progress.value.copy(
                                done = done,
                                people = index.groups().size,
                                version = _progress.value.version + 1
                            )
                        }
                    }
                    index.save()
                    _progress.value = Progress(
                        running = false,
                        done = pending.size,
                        total = pending.size,
                        people = index.groups().size,
                        message = "Listo",
                        version = _progress.value.version + 1
                    )
                } catch (cancelled: CancellationException) {
                    index.save()
                    _progress.value = _progress.value.copy(
                        running = false,
                        message = "Indexacion detenida",
                        version = _progress.value.version + 1
                    )
                    throw cancelled
                } finally {
                    // Aqui ya no hay ninguna inferencia en curso.
                    engine.close()
                    if (myToken == token) {
                        unwatchCharger()
                        job = null
                    }
                }
            }
        }
    }

    /** Corta la tanda en curso. La referencia la limpia el finally de ESA tanda. */
    fun stop(message: String = "Indexacion detenida") {
        token++
        job?.cancel()
        unwatchCharger()
        _progress.value = _progress.value.copy(running = false, message = message)
    }

    /**
     * Apagar Personas: se para la tanda, se ESPERA a que muera (para que no
     * vuelva a guardar despues), y solo entonces se borra el indice.
     */
    fun shutdown(onDone: () -> Unit = {}) {
        token++
        val dying = job
        job = null
        dying?.cancel()
        unwatchCharger()
        _progress.value = Progress(message = "Personas esta apagado")
        scope.launch {
            runCatching { dying?.join() }
            index.clear()
            index.save()
            onDone()
        }
    }

    private fun watchCharger() {
        if (receiver != null) return
        val watcher = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (!isPlugged()) stop("Se desconecto el cargador: indexacion en pausa")
            }
        }
        receiver = watcher
        val filter = IntentFilter(Intent.ACTION_POWER_DISCONNECTED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(watcher, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(watcher, filter)
        }
    }

    private fun unwatchCharger() {
        receiver?.let { runCatching { context.unregisterReceiver(it) } }
        receiver = null
    }
}
