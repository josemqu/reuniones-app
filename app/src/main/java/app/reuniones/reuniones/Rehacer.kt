package app.reuniones.reuniones

/**
 * Lo que el usuario tiene que saber antes de pedir un Resumen nuevo.
 * [tareasHechas] son las Tareas que marcó como hechas: el Resumen nuevo las pierde.
 * [dolares] es lo que se estima que cuesta, igual a lo que costó el Resumen anterior. Vacío si no hay datos.
 */
data class AvisoDeRehacer(val tareasHechas: Int, val dolares: Double?)

/**
 * Lo que el usuario tiene que saber antes de rehacer en la nube una Reunión transcrita en el teléfono.
 * [tareasHechas]: las Tareas marcadas como hechas que se pierden con el Resumen nuevo.
 * [dolares]: lo que se estima que cuesta, la Transcripción en ElevenLabs más el Resumen en Claude.
 */
data class AvisoDeTranscribirEnLaNube(
    val tareasHechas: Int,
    val dolares: Double,
    /** Solo se transcriben los audios que faltan: lo ya transcrito se queda. */
    val conservaLoTranscrito: Boolean = false,
)

/**
 * Si Claude está escribiendo un Resumen nuevo (o espera para hacerlo) mientras la Reunión sigue con el [resumen] viejo.
 * Un Resumen guardado solo convive con un procesamiento sin terminar en ese caso.
 */
fun Reunion.rehaceElResumen(resumen: Resumen?): Boolean =
    resumen != null && (estado == EstadoReunion.ESPERANDO_PROCESAMIENTO || estado == EstadoReunion.RESUMIENDO)
