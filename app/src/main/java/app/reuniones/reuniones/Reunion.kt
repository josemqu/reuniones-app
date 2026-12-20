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
)

enum class EstadoReunion {
    GRABANDO,
    PAUSADA,
    ESPERANDO_PROCESAMIENTO,
    TRANSCRIBIENDO,
    RESUMIENDO,
    LISTA,
    CON_ERROR,
}
