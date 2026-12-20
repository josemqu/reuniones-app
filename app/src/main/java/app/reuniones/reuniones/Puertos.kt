package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Dónde se guardan las Reuniones. En la app es Room; en los tests, memoria. */
interface RepositorioReuniones {
    fun observarTodas(): Flow<List<Reunion>>

    /** Guarda la Reunión. Si su id es 0, crea una nueva. Devuelve el id. */
    suspend fun guardar(reunion: Reunion): Long

    suspend fun buscar(id: Long): Reunion?

    suspend fun borrar(id: Long)

    /** La Transcripción de una Reunión. Vacío (null) si todavía no se transcribió. */
    fun observarTranscripcion(reunionId: Long): Flow<List<Segmento>?>

    suspend fun transcripcion(reunionId: Long): List<Segmento>?

    /** Guarda la Transcripción, aunque esté vacía: así se sabe que ese paso ya se hizo. */
    suspend fun guardarTranscripcion(reunionId: Long, segmentos: List<Segmento>)

    /** El Resumen de una Reunión. Vacío (null) si todavía no se resumió. */
    fun observarResumen(reunionId: Long): Flow<Resumen?>

    suspend fun resumen(reunionId: Long): Resumen?

    suspend fun guardarResumen(reunionId: Long, resumen: Resumen)

    /** Los nombres que el usuario les puso a los Hablantes de una Reunión, por número de Hablante. */
    fun observarNombresHablantes(reunionId: Long): Flow<Map<Int, String>>

    /** Guarda el nombre de un Hablante. Sin nombre (null), el Hablante vuelve a "Hablante N". */
    suspend fun guardarNombreHablante(reunionId: Long, hablante: Int, nombre: String?)
}

/**
 * Corre [Reuniones.procesar] en segundo plano, con internet y aunque se cierre la app.
 * En la app es WorkManager.
 */
interface ColaDeProcesamiento {
    /** Pide procesar la Reunión. [deNuevo] reemplaza un procesamiento anterior (reintento a mano). */
    fun programar(reunionId: Long, deNuevo: Boolean = false)

    /** Deja de procesar la Reunión: saca de la cola lo pendiente y frena lo que esté corriendo. */
    fun cancelar(reunionId: Long)
}

/**
 * Graba el audio de una Reunión con el micrófono.
 *
 * Graba una Reunión por vez, en pedazos de pocos minutos: si la app se cierra de golpe,
 * solo se pierde el pedazo que se estaba escribiendo. Al procesar, [unir] junta los pedazos
 * en un solo archivo, sin las pausas.
 */
interface Grabador {
    /** Empieza a grabar la Reunión [reunionId]. */
    fun iniciar(reunionId: Long)

    /** Deja de grabar sin cerrar la Grabación. Lo que se diga en la pausa no queda. */
    fun pausar()

    /** Sigue grabando en la misma Grabación. */
    fun reanudar()

    /**
     * Termina la Grabación en curso (grabando o en pausa) y devuelve la ruta del archivo final.
     * El archivo existe recién después de [unir].
     */
    fun terminar(): String

    /**
     * Lo que quedó en disco de una Grabación que se cortó de golpe (la app se cerró sin terminarla).
     * Descarta el último pedazo si quedó a medio escribir. Vacío si no quedó ningún pedazo sano.
     */
    fun recuperar(reunionId: Long): GrabacionRecuperada?

    /** Si la Grabación en [ruta] todavía está en pedazos. */
    fun faltaUnir(ruta: String): Boolean

    /** Une los pedazos en un solo archivo en [ruta] y borra los pedazos. */
    fun unir(ruta: String)

    /** Borra una Grabación ya terminada. */
    fun borrar(ruta: String)

    /** Borra todos los archivos de una Reunión (Grabación, pedazos, lo que haya). */
    fun borrarArchivos(reunionId: Long)
}

/** Una Grabación cortada de golpe: dónde quedará unida y cuánto audio sano tiene. */
data class GrabacionRecuperada(val ruta: String, val duracion: Duration)

/** La hora del teléfono, separada para poder probar el tiempo. */
interface Reloj {
    /** La fecha y hora actual. */
    fun ahora(): Instant

    /** Un tiempo que solo avanza (no cambia si el usuario cambia la hora). Sirve para medir duraciones. */
    fun marca(): Duration
}

class RepositorioEnMemoria(iniciales: List<Reunion> = emptyList()) : RepositorioReuniones {
    private val reuniones = MutableStateFlow(iniciales.associateBy { it.id })
    private var ultimoId = iniciales.maxOfOrNull { it.id } ?: 0

    override fun observarTodas(): Flow<List<Reunion>> = reuniones.map { it.values.toList() }

    override suspend fun guardar(reunion: Reunion): Long {
        val id = if (reunion.id == 0L) ++ultimoId else reunion.id
        reuniones.update { it + (id to reunion.copy(id = id)) }
        return id
    }

    override suspend fun buscar(id: Long): Reunion? = reuniones.value[id]

    override suspend fun borrar(id: Long) {
        reuniones.update { it - id }
        transcripciones.update { it - id }
        resumenes.update { it - id }
        nombres.update { it - id }
    }

    private val transcripciones = MutableStateFlow<Map<Long, List<Segmento>>>(emptyMap())

    override fun observarTranscripcion(reunionId: Long): Flow<List<Segmento>?> =
        transcripciones.map { it[reunionId] }

    override suspend fun transcripcion(reunionId: Long): List<Segmento>? = transcripciones.value[reunionId]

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
