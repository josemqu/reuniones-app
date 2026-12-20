package app.reuniones.datos

import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.RepositorioReuniones
import app.reuniones.reuniones.Reunion
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Guarda las Reuniones en la base local (Room). */
class RepositorioRoom(private val dao: ReunionesDao) : RepositorioReuniones {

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

    override suspend fun borrar(id: Long) = dao.borrar(id)
}

private fun ReunionEntidad.aReunion() = Reunion(
    id = id,
    titulo = titulo,
    inicio = Instant.ofEpochMilli(inicioMs),
    duracion = Duration.ofMillis(duracionMs),
    estado = EstadoReunion.valueOf(estado),
    rutaGrabacion = rutaGrabacion,
)

private fun Reunion.aEntidad() = ReunionEntidad(
    id = id,
    titulo = titulo,
    inicioMs = inicio.toEpochMilli(),
    duracionMs = duracion.toMillis(),
    estado = estado.name,
    rutaGrabacion = rutaGrabacion,
)
