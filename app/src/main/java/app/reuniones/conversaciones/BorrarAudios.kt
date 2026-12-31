package app.reuniones.conversaciones

import app.reuniones.reuniones.EstadoReunion
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Lo que el usuario pierde al borrar los audios de una Conversación: cuántos audios guardados hay y cuántos de ellos
 * no se pudieron transcribir (esos ya no se van a poder reintentar). Los mensajes, las Transcripciones y el Resumen se quedan.
 */
data class AvisoDeBorrarAudios(val audios: Int, val sinTranscribir: Int)

/**
 * Borrar solo los audios de una Conversación, todos juntos. Solo se puede cuando la transcripción terminó: la Conversación está
 * Lista y ningún audio espera su turno. Comparte el [mutex] del procesador, para no pisarse con un trabajo en curso.
 */
internal class BorrarAudiosDeConversaciones(
    private val repositorio: RepositorioDeConversaciones,
    private val archivos: ArchivosDeChats,
    private val mutex: Mutex,
) {
    /** Vacío (null) si ahora no se puede: no está Lista, falta transcribir algún audio o ya no queda ninguno guardado. */
    fun aviso(conversacion: Conversacion?, mensajes: List<Mensaje>): AvisoDeBorrarAudios? {
        if (conversacion == null || conversacion.estado != EstadoReunion.LISTA) return null
        if (mensajes.audiosPendientes().isNotEmpty()) return null
        val guardados = mensajes.mapNotNull { it.audio }.filter { it.ruta != null }
        if (guardados.isEmpty()) return null
        return AvisoDeBorrarAudios(guardados.size, guardados.count { it.estado == EstadoDeAudio.FALLO })
    }

    /**
     * Borra los archivos y deja cada audio sin ruta, con su duración y su Transcripción. Primero los archivos: si se corta en el medio,
     * los audios siguen con su ruta y se puede volver a borrar. No hace nada si ahora no se puede.
     */
    suspend fun borrar(id: Long): Unit = mutex.withLock {
        val conversacion = repositorio.buscar(id) ?: return
        if (aviso(conversacion, repositorio.mensajes(id)) == null) return
        archivos.borrar(conversacion.carpeta)
        repositorio.quitarLasRutasDeLosAudios(id)
    }
}
