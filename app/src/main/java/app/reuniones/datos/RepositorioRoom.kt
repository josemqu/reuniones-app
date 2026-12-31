package app.reuniones.datos

import app.reuniones.reuniones.Costo
import app.reuniones.reuniones.ErrorProcesamiento
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.FormaDeTranscripcion
import app.reuniones.reuniones.PasoProcesamiento
import app.reuniones.reuniones.RepositorioReuniones
import app.reuniones.reuniones.Resumen
import app.reuniones.reuniones.Reunion
import app.reuniones.reuniones.Segmento
import app.reuniones.reuniones.TipoFallo
import app.reuniones.servicios.puntosAJson
import app.reuniones.servicios.puntosDesdeJson
import app.reuniones.servicios.tareasAJson
import app.reuniones.servicios.tareasDesdeJson
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

/** Guarda las Reuniones, sus Transcripciones, sus Resúmenes, los nombres de sus Hablantes y su Costo en la base local (Room). */
class RepositorioRoom(
    private val dao: ReunionesDao,
    private val transcripciones: TranscripcionesDao,
    private val resumenes: ResumenesDao,
    private val hablantes: HablantesDao,
    private val costos: CostosDao,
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

    override suspend fun borrar(id: Long) = dao.borrarConTodo(id)

    override fun observarTranscripcion(reunionId: Long): Flow<List<Segmento>?> =
        transcripciones.observar(reunionId).map { it?.aSegmentos() }

    override suspend fun transcripcion(reunionId: Long): List<Segmento>? =
        transcripciones.buscar(reunionId)?.aSegmentos()

    override suspend fun borrarTranscripcion(reunionId: Long) = transcripciones.borrar(reunionId)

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

    override fun observarCosto(reunionId: Long): Flow<Costo?> = costos.observar(reunionId).map { it?.aCosto() }

    override suspend fun costo(reunionId: Long): Costo? = costos.buscar(reunionId)?.aCosto()

    override suspend fun guardarCosto(reunionId: Long, costo: Costo) {
        costos.guardar(
            CostoEntidad(
                reunionId, costo.segundosAudio, costo.tokensEntrada, costo.tokensSalida,
                costo.tokensEntradaUltimoResumen, costo.tokensSalidaUltimoResumen,
            ),
        )
    }
}

private fun CostoEntidad.aCosto() = Costo(segundosAudio, tokensEntrada, tokensSalida, tokensEntradaUltimoResumen, tokensSalidaUltimoResumen)

private fun Resumen.aEntidad(reunionId: Long) = ResumenEntidad(
    reunionId = reunionId,
    titulo = titulo,
    temas = textos(temas),
    decisiones = puntosAJson(decisiones).toString(),
    tareas = tareasAJson(tareas).toString(),
    pendientes = puntosAJson(pendientes).toString(),
    tareasHechas = JsonArray(tareas.indices.filter { tareas[it].hecha }.map(::JsonPrimitive)).toString(),
)

private fun ResumenEntidad.aResumen(): Resumen {
    val hechas = Json.parseToJsonElement(tareasHechas).jsonArray.mapNotNull { it.jsonPrimitive.intOrNull }.toSet()
    return Resumen(
        titulo = titulo,
        temas = textos(temas),
        decisiones = puntosDesdeJson(Json.parseToJsonElement(decisiones)),
        tareas = tareasDesdeJson(Json.parseToJsonElement(tareas)).mapIndexed { i, tarea -> tarea.copy(hecha = i in hechas) },
        pendientes = puntosDesdeJson(Json.parseToJsonElement(pendientes)),
    )
}

internal fun textos(lista: List<String>): String = JsonArray(lista.map(::JsonPrimitive)).toString()

internal fun textos(json: String): List<String> =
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
        ErrorProcesamiento(PasoProcesamiento.valueOf(errorPaso), TipoFallo.valueOf(errorTipo), errorDetalle)
    } else {
        null
    },
    fallosSeguidos = fallosSeguidos,
    cargada = cargada,
    tiempoTranscribir = tiempoTranscribirMs?.let(Duration::ofMillis),
    tiempoResumir = tiempoResumirMs?.let(Duration::ofMillis),
    forma = forma?.let(FormaDeTranscripcion::valueOf),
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
    errorDetalle = error?.detalle,
    fallosSeguidos = fallosSeguidos,
    cargada = cargada,
    tiempoTranscribirMs = tiempoTranscribir?.toMillis(),
    tiempoResumirMs = tiempoResumir?.toMillis(),
    forma = forma?.name,
)
