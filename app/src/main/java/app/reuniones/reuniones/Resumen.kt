package app.reuniones.reuniones

/** Algo que alguien tiene que hacer después de la Reunión. [responsable] y [fecha] solo si se dijeron. */
data class Tarea(
    val descripcion: String,
    val responsable: String?,
    val fecha: String?,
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

/** Escribe el Resumen de una Transcripción. La implementación usa Claude. */
interface Resumidor {
    /**
     * Resume la Transcripción, en el formato de [textoTranscripcion].
     * @throws FalloDeServicio si el servicio no pudo resumir.
     */
    suspend fun resumir(transcripcion: String): Resumen
}
