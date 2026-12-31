package app.reuniones.conversaciones

import app.reuniones.reuniones.AvisoDeRehacer
import app.reuniones.reuniones.AvisoDeTranscribirEnLaNube
import app.reuniones.reuniones.ColaDeProcesamiento
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.Estadisticas
import app.reuniones.reuniones.FormaDeTranscripcion
import app.reuniones.reuniones.PasoProcesamiento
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
 * Volver a hacer el trabajo de una Conversación: rehacer el Resumen, o pasar a la nube la Transcripción que se hizo
 * (o falló) en el teléfono. Las dos cosas las pide el usuario, con su aviso, y nunca borran el Costo:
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
        val mensajes = repositorio.mensajes(id)
        if (conversacion.fallaronTodosLosAudios) {
            // Sin ningún audio, el Resumen es de solo textos: si no, volvería a parar en el mismo error.
            repositorio.dejarParaResumirSoloLosTextos(conversacion, mensajes)
        } else {
            // Los audios de un reintento que falló quedan sin transcribir: el usuario eligió seguir sin ellos.
            repositorio.guardarConAudios(
                conversacion.copy(estado = EstadoReunion.ESPERANDO_PROCESAMIENTO, error = null, fallosSeguidos = 0),
                if (conversacion.falloUnReintento) mensajes.pendientesComoFallidos() else emptyMap(),
            )
        }
        cola.programar(id, deNuevo = true, necesitaInternet = true)
    }

    private suspend fun sePuedeRehacer(id: Long): Boolean {
        val conversacion = repositorio.buscar(id) ?: return false
        if (conversacion.estado != EstadoReunion.LISTA && conversacion.estado != EstadoReunion.CON_ERROR) return false
        val mensajes = repositorio.mensajes(id)
        if (conversacion.forma != null && !conversacion.falloUnReintento && mensajes.audiosPendientes().isNotEmpty()) return false
        return pedidoDeResumen(conversacion.autores, mensajes).hayTexto
    }

    /**
     * Qué perdería y cuánto gastaría el usuario al transcribir de nuevo en la nube una Conversación transcrita en el teléfono.
     * Vacío si no se puede: solo si se hizo en el teléfono, está lista o parada por un error, y sus audios siguen guardados.
     */
    suspend fun avisoDeTranscribirEnLaNube(id: Long): AvisoDeTranscribirEnLaNube? {
        val conversacion = repositorio.buscar(id) ?: return null
        val audios = audiosParaLaNube(conversacion)
        if (audios.isEmpty()) return null
        return AvisoDeTranscribirEnLaNube(
            tareasHechas = repositorio.resumen(id)?.tareas?.count { it.hecha } ?: 0,
            dolares = Precios.dolaresDeTranscribir(audios.duracion()) +
                (Estadisticas.dolaresDelUltimoResumen(repositorio.costo(id)) ?: 0.0),
            conservaLoTranscrito = conversacion.noTerminoDeTranscribir,
        )
    }

    /**
     * Transcribe en la nube (ElevenLabs) los audios guardados, uno por uno, y rehace el Resumen. Si la Transcripción había terminado,
     * reemplaza todas las Transcripciones; si falló antes de terminar, solo hace los audios que faltan. El Resumen viejo queda hasta que llegue el nuevo. Si se corta, sigue por el audio que faltaba, como siempre.
     * Solo la pide el usuario. Si no se puede, no hace nada.
     */
    suspend fun transcribirEnLaNube(id: Long): Unit = mutex.withLock {
        val conversacion = repositorio.buscar(id) ?: return
        val audios = audiosParaLaNube(conversacion)
        if (audios.isEmpty()) return
        // La forma, el estado y los audios van juntos: un corte no deja un audio del teléfono sin rehacer.
        repositorio.guardarConAudios(
            conversacion.copy(
                estado = EstadoReunion.ESPERANDO_PROCESAMIENTO,
                error = null,
                fallosSeguidos = 0,
                forma = FormaDeTranscripcion.EN_LA_NUBE,
                // El tiempo de transcribir suma en cada audio: si se rehace todo, el de ahora empieza de cero.
                tiempoTranscribir = conversacion.tiempoTranscribir.takeIf { conversacion.noTerminoDeTranscribir },
            ),
            audios.associate { it.numero to checkNotNull(it.audio).copy(estado = EstadoDeAudio.PENDIENTE, transcripcion = null) },
        )
        cola.programar(id, deNuevo = true, necesitaInternet = true)
    }

    /**
     * Los audios que irían a la nube. Vacío si no se puede: la Conversación tiene que ser del teléfono y estar lista o parada por un
     * error. Estando lista, un audio pendiente es un reintento en curso: hay que esperar a que termine, salvo que ya haya fallado.
     */
    private suspend fun audiosParaLaNube(conversacion: Conversacion): List<Mensaje> {
        if (!conversacion.enElTelefono) return emptyList()
        if (conversacion.estado != EstadoReunion.LISTA && conversacion.estado != EstadoReunion.CON_ERROR) return emptyList()
        val mensajes = repositorio.mensajes(conversacion.id)
        if (conversacion.estado == EstadoReunion.LISTA && !conversacion.falloUnReintento && mensajes.audiosPendientes().isNotEmpty()) return emptyList()
        val guardados = mensajes.conAudioGuardado()
        if (!conversacion.noTerminoDeTranscribir) return guardados
        return guardados.filter { it.audio?.estado == EstadoDeAudio.PENDIENTE || it.audio?.estado == EstadoDeAudio.FALLO }
    }

    private val Conversacion.noTerminoDeTranscribir: Boolean
        get() = estado == EstadoReunion.CON_ERROR && error?.paso == PasoProcesamiento.TRANSCRIBIR

    /** Los mensajes cuyo audio sigue guardado (no llegó, o se borró: no tienen ruta). */
    private fun List<Mensaje>.conAudioGuardado(): List<Mensaje> = filter { it.audio?.ruta != null }

    private fun List<Mensaje>.duracion(): Duration = fold(Duration.ZERO) { suma, m -> suma + (m.audio?.duracion ?: Duration.ZERO) }
}
