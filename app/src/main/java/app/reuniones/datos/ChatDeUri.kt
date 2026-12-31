package app.reuniones.datos

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import app.reuniones.conversaciones.ChatCompartido
import app.reuniones.grabacion.AudioDeUri
import java.io.File
import java.io.InputStream
import java.time.Duration

/** El ZIP que otra app compartió. Al crearlo le pregunta el nombre y el tamaño a esa app: no va en el hilo principal. */
class ChatDeUri(context: Context, uri: Uri) : ChatCompartido {
    private val archivo = AudioDeUri(context, uri)
    override val nombre: String get() = archivo.nombre
    override val bytes: Long? get() = archivo.bytes
    override fun abrir(): InputStream = archivo.abrir()
}

/** Cuánto dura un audio. Vacío si Android no lo puede leer. */
internal fun duracionDeAudio(audio: File): Duration? {
    val lector = MediaMetadataRetriever()
    return try {
        lector.setDataSource(audio.path)
        lector.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let(Duration::ofMillis)
    } catch (e: RuntimeException) {
        null
    } finally {
        lector.release()
    }
}
