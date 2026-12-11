package com.jotam.aura.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import com.jotam.aura.data.Song

/** Qué queremos que suene con esta canción. */
enum class RingtoneKind(val managerType: Int) {
    RINGTONE(RingtoneManager.TYPE_RINGTONE),
    ALARM(RingtoneManager.TYPE_ALARM),
    NOTIFICATION(RingtoneManager.TYPE_NOTIFICATION),
}

object RingtoneSetter {

    /** Android exige permiso explícito para escribir en los ajustes del sistema. */
    fun canWriteSettings(context: Context): Boolean = Settings.System.canWrite(context)

    fun requestWriteSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_WRITE_SETTINGS,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    /**
     * Marca el fichero como apto para el uso pedido y lo fija como tono por defecto.
     * Devuelve false si el sistema no dejó hacerlo.
     */
    fun apply(context: Context, song: Song, kind: RingtoneKind): Boolean {
        if (!canWriteSettings(context)) return false
        val uri = song.uri
        // MediaStore guarda por separado si un audio puede usarse como tono, alarma o notificación.
        runCatching {
            val values = ContentValues().apply {
                when (kind) {
                    RingtoneKind.RINGTONE -> put(MediaStore.Audio.Media.IS_RINGTONE, true)
                    RingtoneKind.ALARM -> put(MediaStore.Audio.Media.IS_ALARM, true)
                    RingtoneKind.NOTIFICATION -> put(MediaStore.Audio.Media.IS_NOTIFICATION, true)
                }
            }
            context.contentResolver.update(uri, values, null, null)
        }
        return runCatching {
            RingtoneManager.setActualDefaultRingtoneUri(context, kind.managerType, uri)
            true
        }.getOrDefault(false)
    }
}
