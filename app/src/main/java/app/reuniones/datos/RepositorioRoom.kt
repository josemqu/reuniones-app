package app.reuniones.datos

import app.reuniones.reuniones.ErrorProcesamiento
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.PasoProcesamiento
import app.reuniones.reuniones.RepositorioReuniones
import app.reuniones.reuniones.Reunion
import app.reuniones.reuniones.Segmento
import app.reuniones.reuniones.TipoFallo
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Guarda las Reuniones y sus Transcripciones en la base local (Room). */
class RepositorioRoom(
    private val dao: ReunionesDao,
    private val transcripciones: TranscripcionesDao,
) : RepositorioReuniones {

    override fun observarTodas(): Flow<List<Reunion>> =
        dao.observarTodas().map { lista -> lista.map { it.aReunion() } }

    override suspend fun guardar(reunion: Reunion): Long =
        if (reunion.id == 0L) {
            dao.insertar(reunion.aEntidad())
        } else {
            dao.actualizar(reunion.aEntidad())
            reunion.id
        }

    override suspend fun buscar(id: Long): Reunion? = dao.buscar(id)?.aReunion()

    override suspend fun borrar(id: Long) {
        transcripciones.borrar(id)
        dao.borrar(id)
    }

    override fun observarTranscripcion(reunionId: Long): Flow<List<Segmento>?> =
        transcripciones.observar(reunionId).map { it?.aSegmentos() }

    override suspend fun transcripcion(reunionId: Long): List<Segmento>? =
        transcripciones.buscar(reunionId)?.aSegmentos()

    override suspend fun guardarTranscripcion(reunionId: Long, segmentos: List<Segmento>) {
        transcripciones.guardar(
            reunionId,
            segmentos.mapIndexed { orden, s ->
                SegmentoEntidad(reunionId, orden, s.hablante, s.inicio.toMillis(), s.fin.toMillis(), s.texto)
            },
        )
    }
}

private fun TranscripcionConSegmentos.aSegmentos(): List<Segmento> =
    segmentos.sortedBy { it.orden }.map {
        Segmento(it.hablante, Duration.ofMillis(it.inicioMs), Duration.ofMillis(it.finMs), it.texto)
    }

private fun ReunionEntidad.aReunion() = Reunion(
    id = id,
    titulo = titulo,
    inicio = Instant.ofEpochMilli(inicioMs),
    duracion = Duration.ofMillis(duracionMs),
    estado = EstadoReunion.valueOf(estado),
    rutaGrabacion = rutaGrabacion,
    error = if (errorPaso != null && errorTipo != null) {
        ErrorProcesamiento(PasoProcesamiento.valueOf(errorPaso), TipoFallo.valueOf(errorTipo))
    } else {
        null
    },
)

private fun Reunion.aEntidad() = ReunionEntidad(
    id = id,
    titulo = titulo,
    inicioMs = inicio.toEpochMilli(),
    duracionMs = duracion.toMillis(),
    estado = estado.name,
    rutaGrabacion = rutaGrabacion,
    errorPaso = error?.paso?.name,
    errorTipo = error?.tipo?.name,
)
