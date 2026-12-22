package app.reuniones.reuniones

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.yield

/** Repositorio de Reuniones en memoria, para los tests. */
class RepositorioEnMemoria(iniciales: List<Reunion> = emptyList()) : RepositorioReuniones {
    private val reuniones = MutableStateFlow(iniciales.associateBy { it.id })
    private var ultimoId = iniciales.maxOfOrNull { it.id } ?: 0

    override fun observarTodas(): Flow<List<Reunion>> = reuniones.map { it.values.toList() }

    override suspend fun guardar(reunion: Reunion): Long {
        val id = if (reunion.id == 0L) ++ultimoId else reunion.id
        reuniones.update { it + (id to reunion.copy(id = id)) }
        return id
    }

    /**
     * Si está prendido, cada lectura de una Reunión cede el turno antes de devolverla, como una base real.
     * Sirve para probar dos cambios al mismo tiempo sobre la misma Reunión.
     */
    var cederAlLeer = false

    override suspend fun buscar(id: Long): Reunion? {
        val reunion = reuniones.value[id]
        if (cederAlLeer) yield()
        return reunion
    }

    override suspend fun borrar(id: Long) {
        reuniones.update { it - id }
        transcripciones.update { it - id }
        resumenes.update { it - id }
        nombres.update { it - id }
        costos.update { it - id }
    }

    private val costos = MutableStateFlow<Map<Long, Costo>>(emptyMap())

    override fun observarCosto(reunionId: Long): Flow<Costo?> = costos.map { it[reunionId] }

    override suspend fun costo(reunionId: Long): Costo? = costos.value[reunionId]

    override suspend fun guardarCosto(reunionId: Long, costo: Costo) {
        costos.update { it + (reunionId to costo) }
    }

    private val transcripciones = MutableStateFlow<Map<Long, List<Segmento>>>(emptyMap())

    override fun observarTranscripcion(reunionId: Long): Flow<List<Segmento>?> =
        transcripciones.map { it[reunionId] }

    override suspend fun transcripcion(reunionId: Long): List<Segmento>? = transcripciones.value[reunionId]

    override suspend fun borrarTranscripcion(reunionId: Long) {
        transcripciones.update { it - reunionId }
    }

    override suspend fun guardarTranscripcion(reunionId: Long, segmentos: List<Segmento>) {
        transcripciones.update { it + (reunionId to segmentos) }
    }

    private val resumenes = MutableStateFlow<Map<Long, Resumen>>(emptyMap())

    override fun observarResumen(reunionId: Long): Flow<Resumen?> = resumenes.map { it[reunionId] }

    override suspend fun resumen(reunionId: Long): Resumen? = resumenes.value[reunionId]

    override suspend fun guardarResumen(reunionId: Long, resumen: Resumen) {
        resumenes.update { it + (reunionId to resumen) }
    }

    private val nombres = MutableStateFlow<Map<Long, Map<Int, String>>>(emptyMap())

    override fun observarNombresHablantes(reunionId: Long): Flow<Map<Int, String>> =
        nombres.map { it[reunionId].orEmpty() }

    override suspend fun guardarNombreHablante(reunionId: Long, hablante: Int, nombre: String?) {
        nombres.update {
            val deLaReunion = it[reunionId].orEmpty()
            it + (reunionId to if (nombre == null) deLaReunion - hablante else deLaReunion + (hablante to nombre))
        }
    }
}
