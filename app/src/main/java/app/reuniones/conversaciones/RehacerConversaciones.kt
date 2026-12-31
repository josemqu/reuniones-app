package app.reuniones.conversaciones

import app.reuniones.reuniones.AvisoDeRehacer
import app.reuniones.reuniones.AvisoDeTranscribirEnLaNube
import app.reuniones.reuniones.ColaDeProcesamiento
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.Estadisticas
import app.reuniones.reuniones.FormaDeTranscripcion
import app.reuniones.reuniones.Precios
import app.reuniones.reuniones.Resumen
import java.time.Duration
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Si Claude está escribiendo un Resumen nuevo (o espera para hacerlo) mientras la Conversación sigue con el [resumen] viejo.
 * Es lo mismo que en una Reunión: el Resumen viejo se queda hasta que llega el nuevo.
 */
fun Conversacion.rehaceElResumen(resumen: Resumen?): Boolean =
    resumen != null && (estado == EstadoReunion.ESPERANDO_PROCESAMIENTO || estado == EstadoReunion.RESUMIENDO)

/**
 * Volver a hacer el trabajo de una Conversación que ya estaba hecha: rehacer el Resumen, o transcribir de nuevo en la nube
 * los audios que se transcribieron en el teléfono. Las dos cosas las pide el usuario, con su aviso, y nunca borran el Costo:
 * cada intento suma al que ya había. Comparte el [mutex] del procesador, para no pisarse con un trabajo en curso.
 */
internal class RehacerConversaciones(
    private val repositorio: RepositorioDeConversaciones,
    private val cola: ColaDeProcesamiento,
    private val mutex: Mutex,
) {
    /**
     * Qué perdería y cuánto gastaría el usuario al rehacer el Resumen. Vacío si no se puede: la Conversación tiene que estar lista
     * o parada por un error, tener algún texto que resumir y no deber audios que pidió transcribir (esos se reintentan).
     */
    suspend fun avisoDeRehacer(id: Long): AvisoDeRehacer? {
        if (!sePuedeRehacer(id)) return null
        return AvisoDeRehacer(
            tareasHechas = repositorio.resumen(id)?.tareas?.count { it.hecha } ?: 0,
            dolares = Estadisticas.dolaresDelUltimoResumen(repositorio.costo(id)),
        )
    }

    /** Le pide a Claude un Resumen nuevo. El viejo queda hasta que llegue el nuevo: si algo falla, no se pierde. */
    suspend fun rehacerResumen(id: Long): Unit = mutex.withLock {
        if (!sePuedeRehacer(id)) return
        val conversacion = repositorio.buscar(id) ?: return
        repositorio.guardar(conversacion.copy(estado = EstadoReunion.ESPERANDO_PROCESAMIENTO, error = null, fallosSeguidos = 0))
        cola.programar(id, deNuevo = true, necesitaInternet = true)
    }

    private suspend fun sePuedeRehacer(id: Long): Boolean {
        val conversacion = repositorio.buscar(id) ?: return false
        if (conversacion.estado != EstadoReunion.LISTA && conversacion.estado != EstadoReunion.CON_ERROR) return false
        val mensajes = repositorio.mensajes(id)
        if (conversacion.forma != null && mensajes.audiosPendientes().isNotEmpty()) return false
        return pedidoDeResumen(conversacion.autores, mensajes).hayTexto
    }

    /**
     * Qué perdería y cuánto gastaría el usuario al transcribir de nuevo en la nube una Conversación transcrita en el teléfono.
     * Vacío si no se puede: solo si se hizo en el teléfono, está lista o parada por un error, y sus audios siguen guardados.
     */
    suspend fun avisoDeTranscribirEnLaNube(id: Long): AvisoDeTranscribirEnLaNube? {
        val conversacion = repositorio.buscar(id)?.takeIf { sePuedeTranscribirEnLaNube(it) } ?: return null
        val guardados = repositorio.mensajes(conversacion.id).conAudioGuardado()
        return AvisoDeTranscribirEnLaNube(
            tareasHechas = repositorio.resumen(id)?.tareas?.count { it.hecha } ?: 0,
            dolares = Precios.dolaresDeTranscribir(guardados.duracion()) +
                (Estadisticas.dolaresDelUltimoResumen(repositorio.costo(id)) ?: 0.0),
        )
    }

    /**
     * Transcribe de nuevo en la nube (ElevenLabs) los audios guardados, uno por uno, y rehace el Resumen. Reemplaza las Transcripciones;
     * el Resumen viejo queda hasta que llegue el nuevo. Si se corta, sigue por el audio que faltaba, como siempre.
     * Solo la pide el usuario. Si no se puede, no hace nada.
     */
    suspend fun transcribirEnLaNube(id: Long): Unit = mutex.withLock {
        val conversacion = repositorio.buscar(id)?.takeIf { sePuedeTranscribirEnLaNube(it) } ?: return
        // Primero la forma y el estado: si se corta a mitad, la Conversación sigue su camino en la nube y no queda a medias en el teléfono.
        repositorio.guardar(
            conversacion.copy(
                estado = EstadoReunion.ESPERANDO_PROCESAMIENTO,
                error = null,
                fallosSeguidos = 0,
                forma = FormaDeTranscripcion.EN_LA_NUBE,
                // El tiempo de transcribir suma en cada audio: el de ahora empieza de cero.
                tiempoTranscribir = null,
            ),
        )
        repositorio.mensajes(id).conAudioGuardado().forEach { mensaje ->
            repositorio.guardarAudio(id, mensaje.numero, checkNotNull(mensaje.audio).copy(estado = EstadoDeAudio.PENDIENTE, transcripcion = null))
        }
        cola.programar(id, deNuevo = true, necesitaInternet = true)
    }

    private suspend fun sePuedeTranscribirEnLaNube(conversacion: Conversacion): Boolean =
        conversacion.enElTelefono &&
            (conversacion.estado == EstadoReunion.LISTA || conversacion.estado == EstadoReunion.CON_ERROR) &&
            repositorio.mensajes(conversacion.id).conAudioGuardado().isNotEmpty()

    /** Los mensajes cuyo audio sigue guardado (no llegó, o se borró: no tienen ruta). */
    private fun List<Mensaje>.conAudioGuardado(): List<Mensaje> = filter { it.audio?.ruta != null }

    private fun List<Mensaje>.duracion(): Duration = fold(Duration.ZERO) { suma, m -> suma + (m.audio?.duracion ?: Duration.ZERO) }
}
