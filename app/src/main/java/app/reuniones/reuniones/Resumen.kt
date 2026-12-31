package app.reuniones.reuniones

import app.reuniones.conversaciones.Conversacion
import app.reuniones.conversaciones.PALABRA_AUTOR
import app.reuniones.conversaciones.representanteDe
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * El lugar de la Grabación donde se dijo algo. [inicio] es dónde empieza el Segmento de la Transcripción.
 * Al tocarla, la Grabación suena desde [inicioAudio].
 */
data class Mencion(val inicio: Duration) {
    /** Desde dónde suena la Grabación: [ANTES] antes del Segmento, y nunca antes del principio. */
    val inicioAudio: Duration get() = (inicio - ANTES).coerceAtLeast(Duration.ZERO)

    /**
     * Si el audio que suena en [posicion] es el de esta Mención: desde [inicioAudio] hasta que termina su Segmento.
     * [sonando] es falso con el audio en pausa.
     */
    fun suenaEn(posicion: Duration, sonando: Boolean, segmentos: List<Segmento>): Boolean {
        if (!sonando) return false
        val fin = segmentos.getOrNull(indiceEn(segmentos) ?: -1)?.fin ?: inicio
        return posicion >= inicioAudio && posicion < fin
    }

    /**
     * El lugar en la [segmentos] de la Transcripción donde se dijo esto: el primer Segmento que empieza en el segundo de [inicio].
     * Es el único criterio para unir una Mención con un Segmento. Null si no hay.
     */
    fun indiceEn(segmentos: List<Segmento>): Int? = segmentos.indexOfFirst { it.inicio.seconds == inicio.seconds }.takeIf { it >= 0 }

    /** El número del mensaje de una Mención de Conversación (ver [deMensaje]). */
    val numeroDeMensaje: Int get() = inicio.toMillis().toInt()

    companion object {
        val ANTES: Duration = Duration.ofSeconds(3)

        /**
         * La Mención de una Conversación: el número de un mensaje. Se guarda en el mismo campo que el inicio de un Segmento,
         * con el número como milisegundos; por eso hay que leerla con [numeroDeMensaje] y nunca como un lugar de una Grabación.
         */
        fun deMensaje(numero: Int): Mencion = Mencion(Duration.ofMillis(numero.toLong()))

        private val HORA = Regex("""\[?\s*(\d+):(\d{2}):(\d{2})\s*]?""")

        /** La Mención de una hora de la Transcripción, tal cual está entre corchetes ("[0:12:05]"). Null si no es una hora. */
        fun desdeHora(hora: String?): Mencion? {
            val m = HORA.matchEntire(hora?.trim() ?: return null) ?: return null
            val (h, min, seg) = m.destructured
            return Mencion(Duration.ofSeconds(h.toLong() * 3600 + min.toLong() * 60 + seg.toLong()))
        }
    }
}

/** Una Decisión o un Pendiente del Resumen, con el lugar de la Grabación donde se dijo, si se encontró. */
data class Punto(val texto: String, val mencion: Mencion? = null)

/**
 * Algo que alguien tiene que hacer después de la Reunión. [responsable] y [fecha] solo si se dijeron.
 * Está abierta hasta que el usuario la marca como [hecha].
 */
data class Tarea(
    val descripcion: String,
    val responsable: String?,
    val fecha: String?,
    val hecha: Boolean = false,
    val mencion: Mencion? = null,
)

/**
 * Los puntos más importantes de una Reunión, escritos a partir de su Transcripción.
 * [titulo] es el título que sugiere el Resumidor para la Reunión.
 */
data class Resumen(
    val titulo: String,
    val temas: List<String>,
    val decisiones: List<Punto>,
    val tareas: List<Tarea>,
    val pendientes: List<Punto>,
)

/**
 * Una Tarea abierta, con la Reunión de donde salió. [indice] es su lugar en las Tareas del Resumen.
 * [tarea] es la Tarea guardada, con "Hablante N"; [conNombres], la misma con los nombres de los Hablantes.
 */
sealed interface TareaAbierta {
    /** El lugar de la Tarea en el Resumen de su origen. */
    val indice: Int
    val tarea: Tarea

    /** La misma Tarea con los nombres puestos en lugar de «Hablante N» o «Autor N». */
    val conNombres: Tarea

    /** Cómo se escribe quien es responsable en el Resumen guardado: «Hablante» en una Reunión, «Autor» en una Conversación. */
    val palabraDeResponsable: String

    /** El número de quien es responsable, que da el color de su imán. Vacío (null) si es un nombre suelto o no hay. */
    val numeroDeResponsable: Int? get() = hablanteDeResponsable(tarea.responsable, palabraDeResponsable)

    /** Cuándo pasó su origen, para ordenar: el inicio de la Reunión o el último mensaje de la Conversación. */
    fun momento(zona: ZoneId): LocalDateTime
}

/** Una Tarea sin hacer del Resumen de una Reunión. */
data class TareaAbiertaDeReunion(
    val reunion: Reunion,
    override val indice: Int,
    override val tarea: Tarea,
    override val conNombres: Tarea,
) : TareaAbierta {
    override val palabraDeResponsable get() = "Hablante"
    override fun momento(zona: ZoneId): LocalDateTime = reunion.inicio.atZone(zona).toLocalDateTime()
}

/** Una Tarea sin hacer del Resumen de una Conversación. */
data class TareaAbiertaDeConversacion(
    val conversacion: Conversacion,
    override val indice: Int,
    override val tarea: Tarea,
    override val conNombres: Tarea,
) : TareaAbierta {
    override val palabraDeResponsable get() = PALABRA_AUTOR

    /** Dos Autores con el mismo nombre son una persona: vale el que la representa. */
    override val numeroDeResponsable get() = super.numeroDeResponsable?.let { conversacion.autores.representanteDe(it) }
    override fun momento(zona: ZoneId): LocalDateTime = conversacion.ultimoMensaje
}

/** Las Tareas abiertas de las Reuniones y de las Conversaciones en un solo bloque: las de lo más nuevo primero, cada una en el orden de su Resumen. */
fun juntarTareas(reuniones: List<TareaAbierta>, conversaciones: List<TareaAbierta>, zona: ZoneId): List<TareaAbierta> =
    (reuniones + conversaciones).sortedByDescending { it.momento(zona) }

/** Escribe el Resumen de una Transcripción. La implementación usa Claude. */
interface Resumidor {
    /**
     * Resume la Transcripción, en el formato de [textoTranscripcion].
     * [conHablantes] es falso con una Transcripción en el teléfono: sus líneas no tienen Hablante y el Resumen no inventa responsables.
     * @throws FalloDeServicio si el servicio no pudo resumir. Si igual informó el uso, va en [FalloDeServicio.costo].
     */
    suspend fun resumir(transcripcion: String, conHablantes: Boolean = true): Resumida
}

/** Lo que devuelve el Resumidor: el [resumen] y los tokens que costó escribirlo. */
data class Resumida(val resumen: Resumen, val tokensEntrada: Long?, val tokensSalida: Long?)

/**
 * El Resumen de una Conversación con las Menciones que no llevan a un mensaje descartadas: [numeros] son los mensajes que hay.
 * Esa parte queda sin Mención.
 */
fun Resumen.conMencionesAMensajes(numeros: Set<Int>): Resumen {
    fun Mencion?.existente(): Mencion? = this?.takeIf { it.numeroDeMensaje in numeros }
    return copy(
        decisiones = decisiones.map { it.copy(mencion = it.mencion.existente()) },
        tareas = tareas.map { it.copy(mencion = it.mencion.existente()) },
        pendientes = pendientes.map { it.copy(mencion = it.mencion.existente()) },
    )
}

/**
 * El Resumen con cada Mención puesta en el primer Segmento que empieza en ese segundo.
 * Una Mención sin Segmento en ese segundo se descarta: esa parte queda sin Mención.
 */
fun Resumen.conMencionesEn(segmentos: List<Segmento>): Resumen {
    fun Mencion?.enSegmento(): Mencion? =
        this?.let { m -> m.indiceEn(segmentos)?.let { Mencion(segmentos[it].inicio) } }
    return copy(
        decisiones = decisiones.map { it.copy(mencion = it.mencion.enSegmento()) },
        tareas = tareas.map { it.copy(mencion = it.mencion.enSegmento()) },
        pendientes = pendientes.map { it.copy(mencion = it.mencion.enSegmento()) },
    )
}
