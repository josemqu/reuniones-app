package app.reuniones.datos

import app.reuniones.reuniones.ErrorProcesamiento
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.PasoProcesamiento
import app.reuniones.reuniones.RepositorioReuniones
import app.reuniones.reuniones.Resumen
import app.reuniones.reuniones.Reunion
import app.reuniones.reuniones.Segmento
import app.reuniones.reuniones.Tarea
import app.reuniones.reuniones.TipoFallo
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Guarda las Reuniones, sus Transcripciones, sus Resúmenes y los nombres de sus Hablantes en la base local (Room). */
class RepositorioRoom(
    private val dao: ReunionesDao,
    private val transcripciones: TranscripcionesDao,
    private val resumenes: ResumenesDao,
    private val hablantes: HablantesDao,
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
        resumenes.borrar(id)
        hablantes.borrarTodos(id)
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

    override fun observarResumen(reunionId: Long): Flow<Resumen?> =
        resumenes.observar(reunionId).map { it?.aResumen() }

    override suspend fun resumen(reunionId: Long): Resumen? = resumenes.buscar(reunionId)?.aResumen()

    override suspend fun guardarResumen(reunionId: Long, resumen: Resumen) {
        resumenes.guardar(resumen.aEntidad(reunionId))
    }

    override fun observarNombresHablantes(reunionId: Long): Flow<Map<Int, String>> =
        hablantes.observar(reunionId).map { lista -> lista.associate { it.numero to it.nombre } }

    override suspend fun guardarNombreHablante(reunionId: Long, hablante: Int, nombre: String?) {
        if (nombre == null) {
            hablantes.borrar(reunionId, hablante)
        } else {
            hablantes.guardar(HablanteEntidad(reunionId, hablante, nombre))
        }
    }
}

private fun Resumen.aEntidad(reunionId: Long) = ResumenEntidad(
    reunionId = reunionId,
    titulo = titulo,
    temas = textos(temas),
    decisiones = textos(decisiones),
    tareas = JsonArray(
        tareas.map {
            JsonObject(
                mapOf(
                    "descripcion" to JsonPrimitive(it.descripcion),
                    "responsable" to JsonPrimitive(it.responsable),
                    "fecha" to JsonPrimitive(it.fecha),
                ),
            )
        },
    ).toString(),
    pendientes = textos(pendientes),
)

private fun ResumenEntidad.aResumen() = Resumen(
    titulo = titulo,
    temas = textos(temas),
    decisiones = textos(decisiones),
    tareas = Json.parseToJsonElement(tareas).jsonArray.map {
        val tarea = it.jsonObject
        Tarea(
            descripcion = tarea["descripcion"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            responsable = (tarea["responsable"] as? JsonPrimitive)?.takeIf { p -> p !is JsonNull }?.contentOrNull,
            fecha = (tarea["fecha"] as? JsonPrimitive)?.takeIf { p -> p !is JsonNull }?.contentOrNull,
        )
    },
    pendientes = textos(pendientes),
)

private fun textos(lista: List<String>): String = JsonArray(lista.map(::JsonPrimitive)).toString()

private fun textos(json: String): List<String> =
    Json.parseToJsonElement(json).jsonArray.mapNotNull { it.jsonPrimitive.contentOrNull }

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
