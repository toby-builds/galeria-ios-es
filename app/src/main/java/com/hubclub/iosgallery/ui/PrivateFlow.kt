package com.hubclub.iosgallery.ui

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.hubclub.iosgallery.model.MediaItem
import com.hubclub.iosgallery.model.TrashEntry
import kotlinx.coroutines.launch

/**
 * Shared "mover a la carpeta privada" flow.
 *
 * The bytes are copied into app storage first, then Android is asked to remove
 * the original. If the system's own confirmation is declined, the copies are
 * rolled back so nothing is left behind and nothing disappears.
 */
@Composable
fun rememberPrivateFlow(
    vm: GalleryViewModel,
    onMessage: (String) -> Unit
): (List<MediaItem>) -> Unit {
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<List<TrashEntry>>(emptyList()) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            onMessage("Movido a la carpeta privada")
        } else {
            vm.discardPrivate(pending)
            onMessage("No se movió nada")
        }
        pending = emptyList()
        vm.refresh()
    }

    return remember(vm) {
        { targets: List<MediaItem> ->
            if (targets.isNotEmpty()) {
                scope.launch {
                    val outcome = vm.moveToPrivate(targets)
                    pending = outcome.entries
                    val consent = outcome.consent
                    if (consent != null) {
                        runCatching {
                            launcher.launch(IntentSenderRequest.Builder(consent).build())
                        }.onFailure {
                            vm.discardPrivate(outcome.entries)
                            onMessage("No se movió nada")
                        }
                    } else if (outcome.entries.isEmpty()) {
                        onMessage("No se pudo mover ese elemento")
                    } else {
                        onMessage("Movido a la carpeta privada")
                        vm.refresh()
                    }
                }
            }
        }
    }
}
