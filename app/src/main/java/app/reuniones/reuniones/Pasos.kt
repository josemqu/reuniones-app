package app.reuniones.reuniones

/** Los tres pasos que el usuario ve mientras se procesa una Reunión. */
enum class PasoVisible { GRABACION, TRANSCRIPCION, RESUMEN }

enum class EstadoPaso { HECHO, EN_CURSO, PENDIENTE, FALLO }

data class PasoConEstado(val paso: PasoVisible, val estado: EstadoPaso)

/**
 * Siempre los tres pasos. El que está corriendo va EN_CURSO; si la Reunión espera internet, ninguno lo está.
 * [transcrita]: la Transcripción ya está guardada (importa al esperar internet para el Resumen).
 */
fun pasosDeProcesamiento(estado: EstadoReunion, error: ErrorProcesamiento?, transcrita: Boolean): List<PasoConEstado> {
    val (grabacion, transcripcion, resumen) = when (estado) {
        EstadoReunion.TRANSCRIBIENDO -> Triple(EstadoPaso.HECHO, EstadoPaso.EN_CURSO, EstadoPaso.PENDIENTE)
        EstadoReunion.RESUMIENDO -> Triple(EstadoPaso.HECHO, EstadoPaso.HECHO, EstadoPaso.EN_CURSO)
        EstadoReunion.LISTA -> Triple(EstadoPaso.HECHO, EstadoPaso.HECHO, EstadoPaso.HECHO)
        EstadoReunion.CON_ERROR -> when (error?.paso) {
            PasoProcesamiento.UNIR_PEDAZOS -> Triple(EstadoPaso.FALLO, EstadoPaso.PENDIENTE, EstadoPaso.PENDIENTE)
            PasoProcesamiento.TRANSCRIBIR -> Triple(EstadoPaso.HECHO, EstadoPaso.FALLO, EstadoPaso.PENDIENTE)
            PasoProcesamiento.RESUMIR -> Triple(EstadoPaso.HECHO, EstadoPaso.HECHO, EstadoPaso.FALLO)
            null -> Triple(EstadoPaso.HECHO, if (transcrita) EstadoPaso.HECHO else EstadoPaso.PENDIENTE, EstadoPaso.PENDIENTE)
        }
        else -> Triple(
            EstadoPaso.HECHO,
            if (transcrita) EstadoPaso.HECHO else EstadoPaso.PENDIENTE,
            EstadoPaso.PENDIENTE,
        )
    }
    return listOf(
        PasoConEstado(PasoVisible.GRABACION, grabacion),
        PasoConEstado(PasoVisible.TRANSCRIPCION, transcripcion),
        PasoConEstado(PasoVisible.RESUMEN, resumen),
    )
}

/** Cuántos Hablantes distintos hay en la Transcripción. */
fun cantidadHablantes(segmentos: List<Segmento>): Int = segmentos.map { it.hablante }.distinct().size

/** Lo que puede hacer el usuario ante un error. */
enum class AccionDeError { IR_A_AJUSTES, REINTENTAR, TRANSCRIBIR_EN_LA_NUBE }

/**
 * Las acciones útiles, en orden. Sin clave, reintentar fallaría igual: solo Ajustes.
 * Un audio demasiado grande no ofrece ninguna.
 * Si falla el teléfono (la Transcripción o la descarga del modelo), además de reintentar se ofrece pasar a la nube.
 */
fun ErrorProcesamiento.acciones(): List<AccionDeError> = when (tipo) {
    TipoFallo.FALTA_CLAVE -> listOf(AccionDeError.IR_A_AJUSTES)
    TipoFallo.CLAVE_INVALIDA, TipoFallo.SIN_CREDITOS, TipoFallo.SIN_PERMISO -> listOf(AccionDeError.IR_A_AJUSTES, AccionDeError.REINTENTAR)
    TipoFallo.AUDIO_MUY_GRANDE -> emptyList()
    TipoFallo.FALLO_EN_EL_TELEFONO, TipoFallo.FALLO_LA_DESCARGA -> listOf(AccionDeError.REINTENTAR, AccionDeError.TRANSCRIBIR_EN_LA_NUBE)
    else -> listOf(AccionDeError.REINTENTAR)
}
