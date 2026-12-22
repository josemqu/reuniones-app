package app.reuniones.reuniones

import java.time.Duration
import java.io.InputStream
import java.time.Instant
import kotlinx.coroutines.flow.Flow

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

    /** Borra la Transcripción: vuelve a ser "todavía no se transcribió". El Resumen no se toca. */
    suspend fun borrarTranscripcion(reunionId: Long)

    /** El Resumen de una Reunión. Vacío (null) si todavía no se resumió. */
    fun observarResumen(reunionId: Long): Flow<Resumen?>

    suspend fun resumen(reunionId: Long): Resumen?

    suspend fun guardarResumen(reunionId: Long, resumen: Resumen)

    /** Los nombres que el usuario les puso a los Hablantes de una Reunión, por número de Hablante. */
    fun observarNombresHablantes(reunionId: Long): Flow<Map<Int, String>>

    /** Guarda el nombre de un Hablante. Sin nombre (null), el Hablante vuelve a "Hablante N". */
    suspend fun guardarNombreHablante(reunionId: Long, hablante: Int, nombre: String?)

    /** El Costo acumulado de una Reunión. Vacío (null) si no hay datos, como en las Reuniones viejas. */
    fun observarCosto(reunionId: Long): Flow<Costo?>

    suspend fun costo(reunionId: Long): Costo?

    /** Reemplaza el Costo de la Reunión. Se borra solo al borrar la Reunión entera. */
    suspend fun guardarCosto(reunionId: Long, costo: Costo)
}

/**
 * Corre [Reuniones.procesar] en segundo plano, con internet y aunque se cierre la app.
 * En la app es WorkManager.
 */
interface ColaDeProcesamiento {
    /**
     * Pide procesar la Reunión. [deNuevo] reemplaza un procesamiento anterior (reintento a mano).
     * [necesitaInternet] es false para una Transcripción en el teléfono: corre sin conexión.
     * El Resumen sí necesita internet; si falta, [Reuniones] vuelve a pedir la Reunión con [necesitaInternet] en true.
     * Quien corre el trabajo le pasa ese mismo valor a [Reuniones.procesar].
     */
    fun programar(reunionId: Long, deNuevo: Boolean = false, necesitaInternet: Boolean = true)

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

    /** Qué tan fuerte suena lo que capta el micrófono ahora, de 0 (silencio) a 1. 0 si no graba. */
    fun nivel(): Float

    /**
     * La marca del [Reloj] en que se cerró el último pedazo de la Grabación en curso.
     * Vacío si todavía no se cerró ninguno. Un pedazo cerrado ya está a salvo en disco.
     */
    fun ultimoGuardado(): Duration?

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

    /**
     * Copia un audio cargado como la Grabación de la Reunión [reunionId], con sus demás archivos.
     * La Grabación cargada no tiene pedazos: queda lista para transcribir.
     * @throws java.io.IOException si el audio no se puede leer o copiar.
     */
    suspend fun cargar(reunionId: Long, audio: AudioACargar): GrabacionCargada
}

/** Un audio que ya estaba en el teléfono y que el usuario eligió cargar. */
interface AudioACargar {
    /** El nombre del archivo, con su extensión. */
    val nombre: String

    /** Cuándo se modificó el archivo. Vacío si quien lo guarda no lo dice. */
    val fecha: Instant?

    /** Cuánto pesa, en bytes. Vacío si no se sabe. */
    val bytes: Long?

    /** Abre el audio para leerlo. Quien lo abre lo cierra. */
    fun abrir(): InputStream
}

/** Una Grabación cargada: dónde quedó la copia y cuánto dura. */
data class GrabacionCargada(val ruta: String, val duracion: Duration)

/** Una Grabación cortada de golpe: dónde quedará unida y cuánto audio sano tiene. */
data class GrabacionRecuperada(val ruta: String, val duracion: Duration)

/** La hora del teléfono, separada para poder probar el tiempo. */
interface Reloj {
    /** La fecha y hora actual. */
    fun ahora(): Instant

    /** Un tiempo que solo avanza (no cambia si el usuario cambia la hora). Sirve para medir duraciones. */
    fun marca(): Duration
}
