package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant

data class Reunion(
    val id: Long,
    val titulo: String?,
    val inicio: Instant,
    val duracion: Duration,
    val estado: EstadoReunion,
    /** Dónde quedó la Grabación. Vacío mientras graba o si se borró. */
    val rutaGrabacion: String? = null,
    /** Qué falló al procesarla. Solo cuando el estado es [EstadoReunion.CON_ERROR]. */
    val error: ErrorProcesamiento? = null,
    /**
     * Cuántas veces seguidas falló el servicio en el paso actual (sin contar la falta de internet).
     * Al llegar a [Reuniones.INTENTOS_AUTOMATICOS], la Reunión queda con error.
     */
    val fallosSeguidos: Int = 0,
    /** Si su Grabación es un audio que el usuario cargó, en vez de grabarlo con la app. */
    val cargada: Boolean = false,
    /** Cuánto tardó el último Transcribir que salió bien. Vacío si no se midió (Reuniones viejas). */
    val tiempoTranscribir: Duration? = null,
    /** Cuánto tardó el último Resumir que salió bien. Vacío si no se midió (Reuniones viejas). */
    val tiempoResumir: Duration? = null,
)

private val DIA_DEL_TITULO = java.time.format.DateTimeFormatter.ofPattern("d 'de' MMMM", java.util.Locale.forLanguageTag("es-AR"))

/** El título que se ofrece cuando la Reunión no tiene: "Reunión del 18 de diciembre". */
fun tituloPropuesto(reunion: Reunion, zona: java.time.ZoneId = java.time.ZoneId.systemDefault()): String =
    "Reunión del " + DIA_DEL_TITULO.format(reunion.inicio.atZone(zona))

/**
 * La pregunta de si transcribir una Reunión recién grabada o cargada.
 * [dolares]: el Costo estimado de la Transcripción (sin el Resumen, que no se puede saber antes).
 * [sePuedeDescartar]: la Grabación es tan corta que también se ofrece descartarla.
 */
data class PreguntaDeTranscripcion(val reunion: Reunion, val dolares: Double, val sePuedeDescartar: Boolean)

/** Los pasos del procesamiento, en orden. Cada uno guarda su resultado antes de seguir. */
enum class PasoProcesamiento {
    UNIR_PEDAZOS,
    TRANSCRIBIR,
    RESUMIR,
}

/** En qué paso falló el procesamiento y por qué. */
data class ErrorProcesamiento(val paso: PasoProcesamiento, val tipo: TipoFallo, val detalle: String? = null)

/** Qué tiene que hacer quien corre el procesamiento después de [Reuniones.procesar]. */
enum class ResultadoProcesamiento {
    /** No hay más que hacer: la Reunión quedó lista, con error, o ya no existe. */
    TERMINADO,

    /** Falló algo pasajero (red, límite, servidor). Hay que volver a llamar más tarde. */
    REINTENTAR_MAS_TARDE,
}

enum class EstadoReunion {
    GRABANDO,
    PAUSADA,

    /** Tiene su Grabación, pero el usuario todavía no pidió transcribirla. */
    SIN_TRANSCRIBIR,
    ESPERANDO_PROCESAMIENTO,
    TRANSCRIBIENDO,
    RESUMIENDO,
    LISTA,
    CON_ERROR,
}
