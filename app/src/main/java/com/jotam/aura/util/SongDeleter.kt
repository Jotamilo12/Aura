package com.jotam.aura.util

import android.Manifest
import android.app.RecoverableSecurityException
import android.content.Context
import android.content.IntentSender
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.jotam.aura.data.Song
import java.io.File

/** Lo que falta para terminar de borrar una canción del teléfono. */
sealed interface DeleteStep {
    /** El archivo ya no existe. */
    data object Done : DeleteStep

    /** Android muestra su propio aviso y el usuario decide. */
    class AskSystem(val sender: IntentSender) : DeleteStep

    /** Android 9 o anterior: hace falta el permiso de escritura. */
    data object NeedsPermission : DeleteStep

    data object Failed : DeleteStep
}

/**
 * Borra el archivo de audio del almacenamiento del teléfono, no solo de la biblioteca.
 *
 * Cada versión de Android lo pide a su manera:
 * - 11 o superior: `createDeleteRequest`, con el aviso del sistema («¿Permitir que Aura
 *   elimine este audio?»). No hace falta ningún permiso extra.
 * - 10: se intenta y Android responde con una excepción que trae su propio aviso;
 *   aceptado, se vuelve a intentar.
 * - 9 o anterior: permiso clásico de escritura y borrado directo. Aquí el sistema no
 *   pregunta nada, así que la confirmación la pone Aura.
 */
object SongDeleter {

    const val LEGACY_PERMISSION = Manifest.permission.WRITE_EXTERNAL_STORAGE

    /** Desde Android 10 el sistema pregunta; antes, la confirmación es cosa de Aura. */
    val systemConfirms: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    fun start(context: Context, song: Song): DeleteStep {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return runCatching {
                val request = MediaStore.createDeleteRequest(context.contentResolver, listOf(song.uri))
                DeleteStep.AskSystem(request.intentSender)
            }.getOrDefault(DeleteStep.Failed)
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, LEGACY_PERMISSION) != PackageManager.PERMISSION_GRANTED
        ) {
            return DeleteStep.NeedsPermission
        }
        return deleteDirect(context, song)
    }

    /**
     * Borrado directo. Sirve en Android 9 y anteriores con permiso, y en Android 10
     * después de que el usuario aceptara el aviso del sistema.
     */
    fun deleteDirect(context: Context, song: Song): DeleteStep {
        val rows = try {
            context.contentResolver.delete(song.uri, null, null)
        } catch (error: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && error is RecoverableSecurityException) {
                return DeleteStep.AskSystem(error.userAction.actionIntent.intentSender)
            }
            return DeleteStep.Failed
        } catch (_: Exception) {
            return DeleteStep.Failed
        }
        // En versiones viejas, quitar la fila de MediaStore no siempre se lleva el
        // archivo; si sigue ahí y hay permiso, se borra a mano.
        val file = song.path.takeIf { it.isNotBlank() }?.let(::File)
        if (file != null && runCatching { file.exists() }.getOrDefault(false)) {
            runCatching { file.delete() }
        }
        val gone = if (file != null) !runCatching { file.exists() }.getOrDefault(true) else rows > 0
        return if (gone) DeleteStep.Done else DeleteStep.Failed
    }
}
