package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * El núcleo de la app. No sabe de Android ni de HTTP.
 * Graba Reuniones con un [Grabador] y las guarda en un [RepositorioReuniones].
 */
class Reuniones(
    private val repositorio: RepositorioReuniones,
    private val grabador: Grabador,
    private val reloj: Reloj,
) {

    /** Las Reuniones, de la más nueva a la más vieja. */
    fun lista(): Flow<List<Reunion>> =
        repositorio.observarTodas().map { todas -> todas.sortedByDescending { it.inicio } }

    /** Una Reunión por su id. Vacío si no existe (por ejemplo, si se descartó). */
    fun reunion(id: Long): Flow<Reunion?> =
        repositorio.observarTodas().map { todas -> todas.firstOrNull { it.id == id } }

    /** Empieza una Reunión nueva y su Grabación. */
    suspend fun iniciar(): Reunion = mutex.withLock {
        enCurso.value?.let { return it }
        val nueva = Reunion(
            id = 0,
            titulo = null,
            inicio = reloj.ahora(),
            duracion = Duration.ZERO,
            estado = EstadoReunion.GRABANDO,
        )
        val reunion = nueva.copy(id = repositorio.guardar(nueva))
        try {
            grabador.iniciar(reunion.id)
        } catch (e: Exception) {
            repositorio.borrar(reunion.id)
            throw e
        }
        acumulado = Duration.ZERO
        marcaTramo = reloj.marca()
        _enCurso.value = reunion
        reunion
    }

    /** Termina la Grabación en curso. La Reunión queda esperando su procesamiento. */
    suspend fun terminar(): Unit = mutex.withLock {
        val actual = enCurso.value ?: return
        val duracion = tiempoGrabado()
        val ruta = grabador.terminar()
        _enCurso.value = null
        _pausadaPorLlamada.value = false
        val terminada = actual.copy(
            duracion = duracion,
            estado = EstadoReunion.ESPERANDO_PROCESAMIENTO,
            rutaGrabacion = ruta,
        )
        repositorio.guardar(terminada)
        if (terminada.duracion < DURACION_MINIMA) _porConfirmarDescarte.value = terminada
    }

    /** Pausa la Grabación en curso. El tiempo en pausa no cuenta en la duración. */
    suspend fun pausar(): Unit = mutex.withLock { pausarSinBloquear() }

    /** Sigue la Grabación en pausa, en el mismo audio. */
    suspend fun reanudar(): Unit = mutex.withLock { reanudarSinBloquear() }

    /**
     * Entró o salió una llamada: pausa la Grabación y recuerda que fue por la llamada.
     * Si ya estaba en pausa, no hace nada: al cortar, sigue en pausa.
     */
    suspend fun pausarPorLlamada(): Unit = mutex.withLock {
        if (enCurso.value?.estado != EstadoReunion.GRABANDO) return
        pausarSinBloquear()
        _pausadaPorLlamada.value = true
    }

    /** Se cortó la llamada: sigue la Grabación solo si se pausó por ella. */
    suspend fun reanudarTrasLlamada(): Unit = mutex.withLock {
        if (!_pausadaPorLlamada.value) return
        reanudarSinBloquear()
    }

    private val _pausadaPorLlamada = MutableStateFlow(false)

    /** La Grabación en curso está en pausa por una llamada y sigue sola al cortar. */
    val pausadaPorLlamada: StateFlow<Boolean> = _pausadaPorLlamada.asStateFlow()

    private suspend fun pausarSinBloquear() {
        val actual = enCurso.value ?: return
        if (actual.estado != EstadoReunion.GRABANDO) return
        grabador.pausar()
        acumulado = tiempoGrabado()
        marcaTramo = null
        val pausada = actual.copy(estado = EstadoReunion.PAUSADA, duracion = acumulado)
        repositorio.guardar(pausada)
        _enCurso.value = pausada
    }

    private suspend fun reanudarSinBloquear() {
        _pausadaPorLlamada.value = false
        val actual = enCurso.value ?: return
        if (actual.estado != EstadoReunion.PAUSADA) return
        grabador.reanudar()
        marcaTramo = reloj.marca()
        val grabando = actual.copy(estado = EstadoReunion.GRABANDO)
        repositorio.guardar(grabando)
        _enCurso.value = grabando
    }

    /** Borra la Reunión y su Grabación. */
    suspend fun descartar(id: Long) {
        repositorio.buscar(id)?.rutaGrabacion?.let(grabador::borrar)
        repositorio.borrar(id)
        olvidarPregunta(id)
    }

    /** El usuario quiere quedarse con una Grabación corta. */
    fun conservar(id: Long) = olvidarPregunta(id)

    private fun olvidarPregunta(id: Long) {
        _porConfirmarDescarte.update { if (it?.id == id) null else it }
    }

    private val _porConfirmarDescarte = MutableStateFlow<Reunion?>(null)

    /** Una Reunión que se grabó tan poco que hay que preguntar si se descarta. */
    val porConfirmarDescarte: StateFlow<Reunion?> = _porConfirmarDescarte.asStateFlow()

    /** Cuánto lleva la Grabación en curso. Cero si no se está grabando. */
    fun tiempoGrabado(): Duration {
        if (enCurso.value == null) return Duration.ZERO
        val tramo = marcaTramo?.let { reloj.marca() - it } ?: Duration.ZERO
        return acumulado + tramo
    }

    private val mutex = Mutex()
    /** Tiempo grabado antes del tramo actual (los tramos se separan por pausas). */
    private var acumulado: Duration = Duration.ZERO

    /** Cuándo empezó el tramo que se está grabando. Vacío en pausa. */
    private var marcaTramo: Duration? = null
    private val _enCurso = MutableStateFlow<Reunion?>(null)

    /** La Reunión que se está grabando, o vacío. */
    val enCurso: StateFlow<Reunion?> = _enCurso.asStateFlow()

    private companion object {
        /** Una Grabación más corta que esto probablemente se hizo sin querer. */
        val DURACION_MINIMA: Duration = Duration.ofSeconds(30)
    }
}
