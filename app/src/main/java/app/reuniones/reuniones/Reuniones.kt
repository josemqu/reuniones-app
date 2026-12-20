package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant

/**
 * El núcleo de la app. No sabe de Android ni de HTTP.
 * Por ahora solo lista Reuniones; grabar, procesar y editar llegan en los próximos issues.
 */
class Reuniones(private val repositorio: RepositorioReuniones) {

    /** Las Reuniones, de la más nueva a la más vieja. */
    fun lista(): List<Reunion> = repositorio.todas().sortedByDescending { it.inicio }
}

data class Reunion(
    val id: Long,
    val titulo: String?,
    val inicio: Instant,
    val duracion: Duration,
    val estado: EstadoReunion,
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

interface RepositorioReuniones {
    fun todas(): List<Reunion>
}

class RepositorioEnMemoria(iniciales: List<Reunion> = emptyList()) : RepositorioReuniones {
    private val reuniones = iniciales.toMutableList()
    override fun todas(): List<Reunion> = reuniones.toList()
}
