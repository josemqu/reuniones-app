package app.reuniones.reuniones

/**
 * Algo que alguien tiene que hacer después de la Reunión. [responsable] y [fecha] solo si se dijeron.
 * Está abierta hasta que el usuario la marca como [hecha].
 */
data class Tarea(
    val descripcion: String,
    val responsable: String?,
    val fecha: String?,
    val hecha: Boolean = false,
)

/**
 * Los puntos más importantes de una Reunión, escritos a partir de su Transcripción.
 * [titulo] es el título que sugiere el Resumidor para la Reunión.
 */
data class Resumen(
    val titulo: String,
    val temas: List<String>,
    val decisiones: List<String>,
    val tareas: List<Tarea>,
    val pendientes: List<String>,
)

/**
 * Una Tarea abierta, con la Reunión de donde salió. [indice] es su lugar en las Tareas del Resumen.
 * [tarea] es la Tarea guardada, con "Hablante N"; [conNombres], la misma con los nombres de los Hablantes.
 */
data class TareaAbierta(
    val reunion: Reunion,
    val indice: Int,
    val tarea: Tarea,
    val conNombres: Tarea,
)

/** Escribe el Resumen de una Transcripción. La implementación usa Claude. */
interface Resumidor {
    /**
     * Resume la Transcripción, en el formato de [textoTranscripcion].
     * @throws FalloDeServicio si el servicio no pudo resumir. Si igual informó el uso, va en [FalloDeServicio.costo].
     */
    suspend fun resumir(transcripcion: String): Resumida
}

/** Lo que devuelve el Resumidor: el [resumen] y los tokens que costó escribirlo. */
data class Resumida(val resumen: Resumen, val tokensEntrada: Long?, val tokensSalida: Long?)
