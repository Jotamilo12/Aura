package com.jotam.aura.ui

import android.app.Activity
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.jotam.aura.data.Song
import com.jotam.aura.util.DeleteStep
import com.jotam.aura.util.SongDeleter

/**
 * Devuelve la orden de borrar una canción del teléfono. Se encarga de los avisos del
 * sistema y del permiso según la versión de Android; al final llama a [onDeleted] si
 * el archivo ya no existe o a [onFailed] si Android no dejó borrarlo. Si el usuario
 * cancela el aviso del sistema no se llama a ninguno: no hay nada que contar.
 */
@Composable
fun rememberSongDeleter(
    onDeleted: (Song) -> Unit,
    onFailed: () -> Unit,
): (Song) -> Unit {
    val context = LocalContext.current
    val deleted by rememberUpdatedState(onDeleted)
    val failed by rememberUpdatedState(onFailed)
    var pending by remember { mutableStateOf<Song?>(null) }

    fun finish(song: Song, step: DeleteStep) {
        if (step == DeleteStep.Done) deleted(song) else failed()
    }

    val systemLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val song = pending ?: return@rememberLauncherForActivityResult
        pending = null
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // En Android 11+ aceptar el aviso ya borra el archivo.
            deleted(song)
        } else {
            // En Android 10 el aviso solo concede el permiso: ahora sí se borra.
            finish(song, SongDeleter.deleteDirect(context, song))
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val song = pending ?: return@rememberLauncherForActivityResult
        pending = null
        if (granted) finish(song, SongDeleter.deleteDirect(context, song)) else failed()
    }

    return remember<(Song) -> Unit>(context, systemLauncher, permissionLauncher) {
        { song: Song ->
            when (val step = SongDeleter.start(context, song)) {
                is DeleteStep.AskSystem -> {
                    pending = song
                    val launched = runCatching {
                        systemLauncher.launch(IntentSenderRequest.Builder(step.sender).build())
                    }.isSuccess
                    if (!launched) {
                        pending = null
                        failed()
                    }
                }
                DeleteStep.NeedsPermission -> {
                    pending = song
                    permissionLauncher.launch(SongDeleter.LEGACY_PERMISSION)
                }
                else -> finish(song, step)
            }
        }
    }
}
