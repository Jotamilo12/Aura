package com.jotam.aura.data

/**
 * Los audios que llegan por mensajería no son música: notas de voz, reenvíos y
 * cualquier cosa que la app de turno guarde en su propia carpeta de medios. Ahí no
 * hay etiquetas —ni artista, ni álbum, ni año—, así que aparecían todos amontonados
 * en "Desconocido" y ensuciaban la biblioteca entera, el aleatorio y las estadísticas.
 *
 * Se reconocen por la ruta, que es lo único fiable: ninguna de estas apps marca sus
 * ficheros de otra manera, y por eso MediaStore los da por música.
 */
private val MESSAGING_PATHS = listOf(
    // WhatsApp y WhatsApp Business, en las dos ubicaciones que ha usado: la de
    // Android 11 en adelante y la carpeta suelta de las versiones anteriores.
    "/android/media/com.whatsapp/",
    "/android/media/com.whatsapp.w4b/",
    "/whatsapp/media/",
    "/whatsapp business/media/",
    // Nombres de carpeta que valen por sí solos, esté donde esté la carpeta.
    "/whatsapp audio/",
    "/whatsapp voice notes/",
    "/whatsapp business audio/",
    "/whatsapp business voice notes/",
    "/voice notes/",
    "/notas de voz/",
    // Otras mensajerías que guardan igual lo que te envían.
    "/android/media/org.thoughtcrime.securesms/",
    "/android/media/com.viber.voip/",
    "/viber/media/",
    "/android/media/com.facebook.orca/",
    "/android/media/com.google.android.apps.messaging/",
)

/**
 * Cierto si la ruta cae dentro de la carpeta de medios de una app de mensajería.
 * Se compara en minúsculas porque el nombre real varía en mayúsculas según la
 * versión de la app y el sistema de ficheros del teléfono.
 */
fun isMessagingAudio(path: String): Boolean {
    if (path.isEmpty()) return false
    val lower = path.lowercase()
    return MESSAGING_PATHS.any { it in lower }
}
